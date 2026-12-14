package gamalsolutions.gamalprojects.autosavecontactscrm.managers

import android.content.ContentProviderOperation
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

data class NativePhoneContact(
    val rawContactId: Long,
    val contactId: Long,
    val displayName: String,
    val phoneNumber: String
)

interface NativeContactsGateway {
    fun hasContactsPermissions(context: Context): Boolean
    fun findNativeContactsByNumber(context: Context, phoneNumber: String): List<NativePhoneContact>
    fun getAllNativePhoneContacts(context: Context): List<NativePhoneContact>
    fun saveToNativeContacts(context: Context, name: String, phoneNumber: String): Boolean
    fun saveToGoogleContacts(context: Context, name: String, phoneNumber: String, gmailAccount: String): Boolean
    fun renameNativeContact(context: Context, rawContactId: Long, newName: String): Boolean
}

object ContactsManager : NativeContactsGateway {

    private const val TAG = "ContactsManager"

    override fun hasContactsPermissions(context: Context): Boolean {
        val readGranted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val writeGranted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        return readGranted && writeGranted
    }

    /**
     * Checks if a phone number exists in the device's native contacts list.
     */
    fun isNumberInNativeContacts(context: Context, phoneNumber: String): Boolean {
        return findNativeContactsByNumber(context, phoneNumber).isNotEmpty()
    }

    override fun findNativeContactsByNumber(context: Context, phoneNumber: String): List<NativePhoneContact> {
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "READ_CONTACTS permission not granted, cannot check native contacts")
            return emptyList()
        }

        val cleaned = PhoneNumberUtils.cleanNumber(phoneNumber)
        if (cleaned.isEmpty()) return emptyList()

        val matches = ArrayList<NativePhoneContact>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER
        )

        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val rawIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID)
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normalizedIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)

                while (cursor.moveToNext()) {
                    val rawNum = if (numberIndex != -1) cursor.getString(numberIndex) else null
                    val normNum = if (normalizedIndex != -1) cursor.getString(normalizedIndex) else null

                    val matched = (rawNum != null && PhoneNumberUtils.areNumbersEqual(rawNum, phoneNumber)) ||
                        (normNum != null && PhoneNumberUtils.areNumbersEqual(normNum, phoneNumber))

                    if (matched) {
                        val rawContactId = if (rawIdIdx != -1) cursor.getLong(rawIdIdx) else -1L
                        val contactId = if (contactIdIdx != -1) cursor.getLong(contactIdIdx) else -1L
                        val displayName = if (nameIdx != -1) cursor.getString(nameIdx) ?: "" else ""
                        val bestPhone = rawNum?.takeIf { it.isNotBlank() } ?: normNum ?: phoneNumber
                        if (rawContactId > 0L) {
                            matches.add(
                                NativePhoneContact(
                                    rawContactId = rawContactId,
                                    contactId = contactId,
                                    displayName = displayName,
                                    phoneNumber = bestPhone
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking native contacts", e)
        }

        return matches.distinctBy { it.rawContactId }
    }

    override fun getAllNativePhoneContacts(context: Context): List<NativePhoneContact> {
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }

        val results = ArrayList<NativePhoneContact>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER
        )

        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val rawIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.RAW_CONTACT_ID)
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normalizedIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)

                while (cursor.moveToNext()) {
                    val rawContactId = if (rawIdIdx != -1) cursor.getLong(rawIdIdx) else -1L
                    val contactId = if (contactIdIdx != -1) cursor.getLong(contactIdIdx) else -1L
                    val displayName = if (nameIdx != -1) cursor.getString(nameIdx) ?: "" else ""
                    val rawNum = if (numberIndex != -1) cursor.getString(numberIndex) else null
                    val normNum = if (normalizedIndex != -1) cursor.getString(normalizedIndex) else null
                    val bestPhone = rawNum?.takeIf { it.isNotBlank() } ?: normNum?.takeIf { it.isNotBlank() } ?: continue
                    if (rawContactId > 0L) {
                        results.add(
                            NativePhoneContact(
                                rawContactId = rawContactId,
                                contactId = contactId,
                                displayName = displayName,
                                phoneNumber = bestPhone
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading all native phone contacts", e)
        }

        return results.distinctBy { "${it.rawContactId}:${PhoneNumberUtils.normalize(it.phoneNumber)}" }
    }

    /**
     * Resolves a unique phone number from the phonebook given an exact display name.
     * Used only when renaming mismatched WhatsApp/Phone contacts and only if unambiguous.
     */
    fun findUniquePhoneByDisplayName(context: Context, displayName: String): String? {
        val targetName = displayName.trim()
        if (targetName.isEmpty()) return null
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} = ?"
        val matchedNumbers = LinkedHashSet<String>()
        var representativeRawNumber: String? = null

        try {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                arrayOf(targetName),
                null
            )?.use { cursor ->
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val normalizedIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                while (cursor.moveToNext()) {
                    val rawNum = if (numberIdx != -1) cursor.getString(numberIdx) else null
                    val normNum = if (normalizedIdx != -1) cursor.getString(normalizedIdx) else null
                    val best = rawNum?.takeIf { it.isNotBlank() } ?: normNum?.takeIf { it.isNotBlank() } ?: continue
                    val normalized = PhoneNumberUtils.normalize(best)
                    if (normalized.length >= 7) {
                        matchedNumbers.add(normalized)
                        if (representativeRawNumber == null) {
                            representativeRawNumber = best
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving phone by display name", e)
            return null
        }

        return if (matchedNumbers.size == 1) representativeRawNumber else null
    }

    override fun renameNativeContact(context: Context, rawContactId: Long, newName: String): Boolean {
        if (rawContactId <= 0L || newName.isBlank()) return false
        if (!hasContactsPermissions(context)) {
            Log.w(TAG, "READ_CONTACTS/WRITE_CONTACTS permission not granted, cannot rename contact")
            return false
        }

        return try {
            val hasNameRow = hasStructuredNameRow(context, rawContactId)
            val ops = ArrayList<ContentProviderOperation>()
            if (hasNameRow) {
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                            arrayOf(
                                rawContactId.toString(),
                                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                            )
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, newName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, newName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, null)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, null)
                        .build()
                )
            } else {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, newName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, newName)
                        .build()
                )
            }
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Log.i(TAG, "Successfully renamed rawContactId=$rawContactId to '$newName'")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to rename native contact rawContactId=$rawContactId", e)
            false
        }
    }

    private fun hasStructuredNameRow(context: Context, rawContactId: Long): Boolean {
        val projection = arrayOf(ContactsContract.Data._ID)
        val selection = "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?"
        val args = arrayOf(
            rawContactId.toString(),
            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
        )
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            args,
            null
        )?.use { cursor ->
            return cursor.count > 0
        }
        return false
    }

    /**
     * Inserts a new contact into the device's native contacts database.
     * Returns true if successful.
     */
    override fun saveToNativeContacts(context: Context, name: String, phoneNumber: String): Boolean {
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "WRITE_CONTACTS permission not granted, cannot save to native contacts")
            return false
        }

        try {
            val ops = ArrayList<ContentProviderOperation>()

            // Step 1: Add empty RawContact
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                    .build()
            )

            // Step 2: Add Contact Name
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build()
            )

            // Step 3: Add Contact Phone
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phoneNumber)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )

            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Log.i(TAG, "Successfully saved $name ($phoneNumber) to native contacts")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save contact to native contacts", e)
            return false
        }
    }

    /**
     * Inserts a new contact specifically linked to a Google/Gmail account.
     * This triggers automatic synchronization to Google Contacts on Android.
     */
    override fun saveToGoogleContacts(context: Context, name: String, phoneNumber: String, gmailAccount: String): Boolean {
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "WRITE_CONTACTS permission not granted, cannot save to Google Contacts")
            return false
        }

        try {
            val ops = ArrayList<ContentProviderOperation>()

            // Step 1: Add RawContact with Google account details
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, "com.google")
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, gmailAccount.trim())
                    .build()
            )

            // Step 2: Add Contact Name
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                    .build()
            )

            // Step 3: Add Contact Phone
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phoneNumber)
                    .withValue(
                        ContactsContract.CommonDataKinds.Phone.TYPE,
                        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                    )
                    .build()
            )

            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Log.i(TAG, "Successfully saved $name ($phoneNumber) to Google account: $gmailAccount")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save contact to Google account", e)
            return false
        }
    }

    /**
     * Imports contacts associated with any Google/Gmail account or a specific one.
     * Returns a list of Pair(Name, Phone).
     */
    fun importFromGoogleContacts(context: Context, gmailAccount: String?): List<Pair<String, String>> {
        val importedList = ArrayList<Pair<String, String>>()
        if (ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "READ_CONTACTS permission not granted, cannot import from Google")
            return importedList
        }

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            "account_type",
            "account_name"
        )

        var selection = "account_type = ?"
        val selectionArgs = ArrayList<String>()
        selectionArgs.add("com.google")

        if (!gmailAccount.isNullOrBlank()) {
            selection += " AND account_name = ?"
            selectionArgs.add(gmailAccount.trim())
        }

        try {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs.toTypedArray(),
                null
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (cursor.moveToNext()) {
                    val name = if (nameIndex != -1) cursor.getString(nameIndex) else ""
                    val rawNum = if (numberIndex != -1) cursor.getString(numberIndex) else ""

                    if (name.isNotBlank() && rawNum.isNotBlank()) {
                        importedList.add(Pair(name, rawNum))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import from Google Contacts", e)
        }

        return importedList.distinctBy { it.second }
    }
}
