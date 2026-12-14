package gamalsolutions.gamalprojects.autosavecontactscrm

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import gamalsolutions.gamalprojects.autosavecontactscrm.database.AppDatabase
import gamalsolutions.gamalprojects.autosavecontactscrm.database.Contact
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.AppPreferences
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.ExistingContactsNamingMode
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.NativeContactsGateway
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.NativePhoneContact
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.PhoneNumberUtils
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.ContactsRepository
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.RenameMismatchedStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeNativeContactsGateway : NativeContactsGateway {
    var permissionsGranted: Boolean = true
    val contacts = mutableListOf<NativePhoneContact>()
    val renamedEvents = mutableListOf<Pair<Long, String>>()
    val insertedContacts = mutableListOf<Pair<String, String>>()

    override fun hasContactsPermissions(context: Context): Boolean = permissionsGranted

    override fun findNativeContactsByNumber(context: Context, phoneNumber: String): List<NativePhoneContact> {
        return contacts.filter { PhoneNumberUtils.areNumbersEqual(it.phoneNumber, phoneNumber) }
    }

    override fun getAllNativePhoneContacts(context: Context): List<NativePhoneContact> = contacts.toList()

    override fun saveToNativeContacts(context: Context, name: String, phoneNumber: String): Boolean {
        insertedContacts.add(name to phoneNumber)
        return true
    }

    override fun saveToGoogleContacts(context: Context, name: String, phoneNumber: String, gmailAccount: String): Boolean {
        insertedContacts.add(name to phoneNumber)
        return true
    }

    override fun renameNativeContact(context: Context, rawContactId: Long, newName: String): Boolean {
        if (!permissionsGranted) return false
        val idx = contacts.indexOfFirst { it.rawContactId == rawContactId }
        if (idx == -1) return false
        contacts[idx] = contacts[idx].copy(displayName = newName)
        renamedEvents.add(rawContactId to newName)
        return true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExistingContactsNamingPolicyTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("crm_app_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("free_quota_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppPreferences.setLanguageCode(context, AppPreferences.LANG_AR)
        AppPreferences.setContactNamePrefix(context, "عميل")
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun newOnlyMode_ignoresAlreadySavedNativeContacts() = runTest {
        val gateway = FakeNativeContactsGateway()
        gateway.contacts.add(
            NativePhoneContact(
                rawContactId = 101L,
                contactId = 11L,
                displayName = "أحمد التاجر",
                phoneNumber = "+967771112233"
            )
        )
        AppPreferences.setExistingContactsNamingMode(context, ExistingContactsNamingMode.NEW_ONLY)
        val repo = ContactsRepository(db, gateway)

        val processed = repo.processNewConnection(context, "+967771112233", "واتساب")

        assertFalse(processed)
        assertEquals("أحمد التاجر", gateway.contacts.first().displayName)
        assertTrue(gateway.renamedEvents.isEmpty())
        assertTrue(db.contactDao().getAllContactsSync().isEmpty())
    }

    @Test
    fun renameMismatchedMode_renamesNonCompliantSavedContact_andSkipsCompliantOnes() = runTest {
        val gateway = FakeNativeContactsGateway()
        gateway.contacts.add(
            NativePhoneContact(
                rawContactId = 101L,
                contactId = 11L,
                displayName = "أحمد التاجر",
                phoneNumber = "+967771112233"
            )
        )
        gateway.contacts.add(
            NativePhoneContact(
                rawContactId = 102L,
                contactId = 12L,
                displayName = "عميل 8",
                phoneNumber = "+967774445566"
            )
        )
        AppPreferences.setExistingContactsNamingMode(context, ExistingContactsNamingMode.RENAME_MISMATCHED)
        val repo = ContactsRepository(db, gateway)

        // Mismatched contact gets renamed to "عميل 1" and saved to CRM
        val renamedMismatched = repo.processNewConnection(context, "+967771112233", "واتساب")
        assertTrue(renamedMismatched)
        assertEquals("عميل 1", gateway.contacts.first { it.rawContactId == 101L }.displayName)
        assertEquals(1, gateway.renamedEvents.size)
        val crmContacts = db.contactDao().getAllContactsSync()
        assertEquals(1, crmContacts.size)
        assertEquals("عميل 1", crmContacts[0].name)

        // Already-compliant native contact ("عميل 8") is NOT renamed or duplicated
        val skippedCompliant = repo.processNewConnection(context, "+967774445566", "واتساب")
        assertFalse(skippedCompliant)
        assertEquals("عميل 8", gateway.contacts.first { it.rawContactId == 102L }.displayName)
        assertEquals(1, gateway.renamedEvents.size)
    }

    @Test
    fun renameMismatchedSavedContacts_checksPermissions_andBatchRenamesOnlyMismatched() = runTest {
        val gateway = FakeNativeContactsGateway().apply {
            permissionsGranted = false
            contacts.add(NativePhoneContact(1L, 10L, "عميل 5", "+967770001111"))
            contacts.add(NativePhoneContact(2L, 20L, "محمد العتيبي", "+967770002222"))
            contacts.add(NativePhoneContact(3L, 30L, "Client 4", "+967770003333"))
        }
        val repo = ContactsRepository(db, gateway)

        val missingPermsResult = repo.renameMismatchedSavedContacts(context)
        assertEquals(RenameMismatchedStatus.MISSING_PERMISSIONS, missingPermsResult.status)
        assertEquals(0, missingPermsResult.renamedCount)

        gateway.permissionsGranted = true
        val batchResult = repo.renameMismatchedSavedContacts(context)
        assertEquals(RenameMismatchedStatus.SUCCESS, batchResult.status)
        assertEquals(2, batchResult.renamedCount)
        assertEquals(1, batchResult.skippedMatchingCount)
        assertEquals(0, batchResult.failedCount)

        assertEquals("عميل 5", gateway.contacts.first { it.rawContactId == 1L }.displayName)
        assertEquals("عميل 1", gateway.contacts.first { it.rawContactId == 2L }.displayName)
        assertEquals("عميل 2", gateway.contacts.first { it.rawContactId == 3L }.displayName)
        assertEquals(2, db.contactDao().getAllContactsSync().size)
    }

    @Test
    fun updateContactName_updatesExistingNativeContactWithoutCreatingDuplicate() = runTest {
        val gateway = FakeNativeContactsGateway()
        gateway.contacts.add(
            NativePhoneContact(
                rawContactId = 201L,
                contactId = 21L,
                displayName = "عميل 1",
                phoneNumber = "+967779998877"
            )
        )
        val repo = ContactsRepository(db, gateway)
        val insertedId = db.contactDao().insertContactIfAbsent(
            Contact(
                name = "عميل 1",
                phone = "967779998877",
                originalPhone = "+967779998877",
                source = "واتساب",
                isSyncedToPhone = true
            )
        )
        val saved = db.contactDao().getAllContactsSync().first { it.id == insertedId.toInt() }

        val updated = repo.updateContactName(context, saved, "عميل مميز 1")

        assertTrue(updated)
        assertTrue(gateway.insertedContacts.isEmpty())
        assertEquals(listOf(201L to "عميل مميز 1"), gateway.renamedEvents)
        assertEquals("عميل مميز 1", gateway.contacts.first().displayName)
    }
}
