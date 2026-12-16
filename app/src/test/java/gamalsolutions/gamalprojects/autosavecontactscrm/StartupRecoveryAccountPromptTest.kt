package gamalsolutions.gamalprojects.autosavecontactscrm

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import gamalsolutions.gamalprojects.autosavecontactscrm.database.AppDatabase
import gamalsolutions.gamalprojects.autosavecontactscrm.database.UserDeviceProfileEntity
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.AppPreferences
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.SecureRecoveryStore
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.SubscriptionConstants
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.UserIdentityManager
import gamalsolutions.gamalprojects.autosavecontactscrm.network.ClientSyncBatchRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.ConfirmRecoverIdentityRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.ConfirmRecoverIdentityResponse
import gamalsolutions.gamalprojects.autosavecontactscrm.network.RecoverIdentityRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.RecoverIdentityResponse
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionActivateRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionApiResponse
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionApiService
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionConnectRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionReviewRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionUsageRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.network.SubscriptionVerifyRequest
import gamalsolutions.gamalprojects.autosavecontactscrm.presentation.AccountRecoveryContactSettingsCard
import gamalsolutions.gamalprojects.autosavecontactscrm.presentation.StartupRecoveryAccountDialog
import gamalsolutions.gamalprojects.autosavecontactscrm.presentation.SubscriptionViewModel
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.StartupAccountBindingResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.SubscriptionRepository
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupRecoveryAccountPromptTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: Application
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        context.getSharedPreferences("crm_app_preferences", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("subscription_identity_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("secure_recovery_vault", Context.MODE_PRIVATE)
            .edit().clear().commit()
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, "startup_test_device_01")
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun normalizePhoneWithCountryCode_requiresValidCountryCodeAndDigits() {
        assertEquals("+967777123456", SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("+967", "777123456"))
        assertEquals("+967777123456", SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("00967", "0777123456"))
        assertEquals("+966501234567", SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("+٩٦٦", "٠٥٠١٢٣٤٥٦٧"))
        assertEquals("+14155550199", SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("+1", "4155550199"))

        assertNull(SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("", "777123456"))
        assertNull(SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("000", "777123456"))
        assertNull(SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("+967", "1234"))
        assertNull(SubscriptionConstants.normalizePhoneWithCountryCodeOrNull("+96789", "777123456"))
    }

    @Test
    fun appPreferences_tracksBoundContactAndDismissForeverFlag() {
        assertFalse(AppPreferences.hasBoundRecoveryContact(context))
        assertFalse(AppPreferences.isStartupAccountPromptDismissed(context))

        // Rejects pending or USR- device identifiers
        assertNull(AppPreferences.setBoundRecoveryContact(context, "pending", "pending"))
        assertNull(AppPreferences.setBoundRecoveryContact(context, "USR-1234567890", "pending"))
        assertFalse(AppPreferences.hasBoundRecoveryContact(context))

        assertEquals(
            "owner@example.com",
            AppPreferences.setBoundRecoveryContact(context, "owner@example.com", SubscriptionConstants.ACCOUNT_TYPE_EMAIL)
        )
        assertTrue(AppPreferences.hasBoundRecoveryContact(context))
        assertEquals("owner@example.com", AppPreferences.getBoundRecoveryContact(context))

        AppPreferences.setStartupAccountPromptDismissed(context, true)
        assertTrue(AppPreferences.isStartupAccountPromptDismissed(context))
    }

    @Test
    fun bindStartupRecoveryAccount_savesPhoneWithCountryCode_locksEditing_andSyncsWhenOnline() = runTest {
        var lastConnectRequest: SubscriptionConnectRequest? = null
        val api = stubConnectApi { req ->
            lastConnectRequest = req
            Response.success(SubscriptionApiResponse(valid = false, isSubscribed = false, isActive = false, success = true))
        }
        val repo = SubscriptionRepository(db, apiServiceOverride = api)

        val result = repo.bindStartupRecoveryAccount(
            context = context,
            isEmailMode = false,
            emailInput = "",
            countryCodeInput = "+967",
            phoneInput = "777123456"
        )
        assertTrue(result is StartupAccountBindingResult.Success)
        val success = result as StartupAccountBindingResult.Success
        assertEquals("+967777123456", success.accountId)
        assertEquals(SubscriptionConstants.ACCOUNT_TYPE_PHONE, success.accountType)
        assertTrue(success.syncedToServer)
        assertNotNull(success.generatedRecoverySecret)

        assertEquals("+967777123456", lastConnectRequest?.phone)
        assertEquals("+967777123456", lastConnectRequest?.accountId)
        assertEquals("+967777123456", AppPreferences.getBoundRecoveryContact(context))

        val userId = UserIdentityManager.getStableUserId(context)
        val profile = db.userDeviceProfileDao().findByCurrentOrOriginalUserId(userId)
        assertNotNull(profile)
        assertEquals("+967777123456", profile!!.accountId)
        assertEquals(SubscriptionConstants.ACCOUNT_TYPE_PHONE, profile.accountType)
        assertEquals(
            SubscriptionConstants.hashRecoverySecret(success.generatedRecoverySecret!!),
            SecureRecoveryStore.loadRecoveryHash(context, userId, "+967777123456")
        )

        // Second edit attempt is rejected (immutable once saved)
        val secondAttempt = repo.bindStartupRecoveryAccount(
            context = context,
            isEmailMode = true,
            emailInput = "other@example.com",
            countryCodeInput = "",
            phoneInput = ""
        )
        assertTrue(secondAttempt is StartupAccountBindingResult.Failed)
        assertEquals("+967777123456", AppPreferences.getBoundRecoveryContact(context))
    }

    @Test
    fun bindStartupRecoveryAccount_offlineSavesLocally_andRejectsServerConflict() = runTest {
        val offlineApi = stubConnectApi { throw IOException("No network") }
        val offlineRepo = SubscriptionRepository(db, apiServiceOverride = offlineApi)

        val offlineRes = offlineRepo.bindStartupRecoveryAccount(
            context = context,
            isEmailMode = true,
            emailInput = "  User@Domain.COM ",
            countryCodeInput = "",
            phoneInput = ""
        )
        assertTrue(offlineRes is StartupAccountBindingResult.Success)
        val offlineSuccess = offlineRes as StartupAccountBindingResult.Success
        assertEquals("user@domain.com", offlineSuccess.accountId)
        assertFalse(offlineSuccess.syncedToServer)
        assertEquals("user@domain.com", AppPreferences.getBoundRecoveryContact(context))

        // Reset local state and test explicit server conflict (409)
        AppPreferences.clearBoundRecoveryContact(context)
        db.userDeviceProfileDao().upsertProfile(
            UserDeviceProfileEntity(
                userId = UserIdentityManager.getStableUserId(context),
                androidId = "startup_test_device_01",
                installUuid = "uuid-1",
                deviceModel = "Pixel",
                osVersion = "16",
                firstSeenAt = 1000L,
                lastSeenAt = 1000L,
                accountId = UserIdentityManager.getStableUserId(context),
                accountType = SubscriptionConstants.ACCOUNT_TYPE_PENDING
            )
        )
        val conflictApi = stubConnectApi {
            Response.error(
                409,
                "{\"message\":\"هذا البريد مرتبط بحساب آخر\"}".toResponseBody("application/json".toMediaTypeOrNull())
            )
        }
        val conflictRepo = SubscriptionRepository(db, apiServiceOverride = conflictApi)
        val conflictRes = conflictRepo.bindStartupRecoveryAccount(
            context = context,
            isEmailMode = true,
            emailInput = "taken@domain.com",
            countryCodeInput = "",
            phoneInput = ""
        )
        assertTrue(conflictRes is StartupAccountBindingResult.Failed)
        assertNull(AppPreferences.getBoundRecoveryContact(context))
    }

    @Test
    fun subscriptionViewModel_promptVisibility_respectsDismissalAndStoredAccount() {
        val vm1 = SubscriptionViewModel(app)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(vm1.shouldShowStartupAccountPrompt.value)
        assertNull(vm1.boundRecoveryContact.value)

        // User clicks "لا أريد رؤية هذه النافذة مرة أخرى"
        vm1.dismissStartupAccountPromptForever()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(vm1.shouldShowStartupAccountPrompt.value)
        assertTrue(vm1.startupAccountPromptDismissed.value)

        // New ViewModel launch stays dismissed
        val vm2 = SubscriptionViewModel(app)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(vm2.shouldShowStartupAccountPrompt.value)
        assertTrue(vm2.startupAccountPromptDismissed.value)

        // Reset dismissal & set local bound contact -> prompt remains hidden
        AppPreferences.setStartupAccountPromptDismissed(context, false)
        AppPreferences.setBoundRecoveryContact(context, "saved@example.com", SubscriptionConstants.ACCOUNT_TYPE_EMAIL)
        val vm3 = SubscriptionViewModel(app)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(vm3.shouldShowStartupAccountPrompt.value)
        assertEquals("saved@example.com", vm3.boundRecoveryContact.value)
    }

    @Test
    fun startupDialog_andSettingsCard_uiStates_workAndEnforceReadOnlyWhenSaved() {
        var dismissedForever = false
        var submittedModeIsEmail: Boolean? = null
        var submittedEmail = ""
        var submittedCode = ""
        var submittedPhone = ""

        composeRule.setContent {
            MaterialTheme {
                StartupRecoveryAccountDialog(
                    errorMessage = null,
                    isSubmitting = false,
                    onInputChanged = {},
                    onSubmit = { isEmail, email, code, phone ->
                        submittedModeIsEmail = isEmail
                        submittedEmail = email
                        submittedCode = code
                        submittedPhone = phone
                    },
                    onDismissForever = { dismissedForever = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("startup_recovery_account_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("startup_account_phone_input").performTextInput("777123456")
        composeRule.onNodeWithTag("startup_account_save_button").performClick()
        assertEquals(false, submittedModeIsEmail)
        assertEquals("+967", submittedCode)
        assertEquals("777123456", submittedPhone)

        composeRule.onNodeWithTag("startup_account_mode_email").performClick()
        composeRule.onNodeWithTag("startup_account_email_input").performTextInput("user@test.com")
        composeRule.onNodeWithTag("startup_account_save_button").performClick()
        assertEquals(true, submittedModeIsEmail)
        assertEquals("user@test.com", submittedEmail)

        composeRule.onNodeWithTag("startup_account_dismiss_forever_button").performClick()
        assertTrue(dismissedForever)
    }

    @Test
    fun settingsCard_showsInputWhenDismissedAndUnbound_thenBecomesVisibleAndReadOnlyWhenBound() {
        val boundState = androidx.compose.runtime.mutableStateOf<String?>(null)
        composeRule.setContent {
            MaterialTheme {
                AccountRecoveryContactSettingsCard(
                    boundRecoveryContact = boundState.value,
                    startupPromptDismissed = true,
                    errorMessage = null,
                    isSubmitting = false,
                    onInputChanged = {},
                    onSubmit = { _, _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_bind_account_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_dismissed_notice_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_bind_account_save_button").assertIsDisplayed()

        // Simulate saving bound contact -> switches cleanly to visible, read-only locked display
        boundState.value = "+967777123456"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_bound_contact_card").assertIsDisplayed()
        val readOnlyField = composeRule.onNodeWithTag("settings_bound_contact_readonly")
        readOnlyField.assertIsDisplayed()
        readOnlyField.assertTextContains("+967777123456")
    }

    private fun stubConnectApi(
        onConnect: suspend (SubscriptionConnectRequest) -> Response<SubscriptionApiResponse>
    ): SubscriptionApiService = object : SubscriptionApiService {
        override suspend fun activateCode(
            authorization: String?,
            apiKey: String?,
            request: SubscriptionActivateRequest
        ): Response<SubscriptionApiResponse> = error("unused")

        override suspend fun verifySession(
            authorization: String?,
            apiKey: String?,
            request: SubscriptionVerifyRequest
        ): Response<SubscriptionApiResponse> = error("unused")

        override suspend fun reportUsage(
            authorization: String?,
            apiKey: String?,
            request: SubscriptionUsageRequest
        ): Response<SubscriptionApiResponse> = error("unused")

        override suspend fun connectAndSyncUser(
            authorization: String?,
            apiKey: String?,
            request: SubscriptionConnectRequest
        ): Response<SubscriptionApiResponse> = onConnect(request)

        override suspend fun submitReviewRequest(
            authorization: String?,
            apiKey: String?,
            request: SubscriptionReviewRequest
        ): Response<SubscriptionApiResponse> = error("unused")

        override suspend fun syncClients(
            authorization: String?,
            apiKey: String?,
            request: ClientSyncBatchRequest
        ): Response<SubscriptionApiResponse> =
            Response.success(SubscriptionApiResponse(valid = true, isActive = true))

        override suspend fun recoverIdentity(
            authorization: String?,
            apiKey: String?,
            request: RecoverIdentityRequest
        ): Response<RecoverIdentityResponse> = error("unused")

        override suspend fun confirmRecoverIdentity(
            authorization: String?,
            apiKey: String?,
            request: ConfirmRecoverIdentityRequest
        ): Response<ConfirmRecoverIdentityResponse> = error("unused")
    }
}
