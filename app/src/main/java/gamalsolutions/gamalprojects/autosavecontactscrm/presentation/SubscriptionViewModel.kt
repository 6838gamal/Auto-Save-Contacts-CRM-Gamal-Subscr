package gamalsolutions.gamalprojects.autosavecontactscrm.presentation

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import gamalsolutions.gamalprojects.autosavecontactscrm.database.AppDatabase
import gamalsolutions.gamalprojects.autosavecontactscrm.database.DatabaseBackupHelper
import gamalsolutions.gamalprojects.autosavecontactscrm.database.SubscriptionAuditLogEntity
import gamalsolutions.gamalprojects.autosavecontactscrm.database.UserDeviceProfileEntity
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.AppPreferences
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.SubscriptionConstants
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.UserIdentityManager
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.UserNetworkSnapshot
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.ActivationResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.ActiveSubscriptionInfo
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.DbConnectionStatus
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.FreeAccessState
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.MigrationBindingResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.ReactivationResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.RestoreAccountResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.ReviewRequestResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.StartupAccountBindingResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.StorageIntegrityReport
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.SubscriptionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repo = SubscriptionRepository(db)
    private val syncMutex = Mutex()

    private val _identitySnapshot = MutableStateFlow(UserIdentityManager.getCachedSnapshot(application))
    val identitySnapshot: StateFlow<UserNetworkSnapshot> = _identitySnapshot.asStateFlow()

    private val _isRefreshingIdentity = MutableStateFlow(false)
    val isRefreshingIdentity: StateFlow<Boolean> = _isRefreshingIdentity.asStateFlow()

    private val _isVerifying = MutableStateFlow(false)
    val isVerifying: StateFlow<Boolean> = _isVerifying.asStateFlow()

    private val _isSubmittingReview = MutableStateFlow(false)
    val isSubmittingReview: StateFlow<Boolean> = _isSubmittingReview.asStateFlow()

    private val _gateError = MutableStateFlow<String?>(null)
    val gateError: StateFlow<String?> = _gateError.asStateFlow()

    private val _reviewNotice = MutableStateFlow<String?>(null)
    val reviewNotice: StateFlow<String?> = _reviewNotice.asStateFlow()

    private val _isConnectionError = MutableStateFlow(false)
    val isConnectionError: StateFlow<Boolean> = _isConnectionError.asStateFlow()

    private val _dbConnectionStatus = MutableStateFlow<DbConnectionStatus>(DbConnectionStatus.Checking)
    val dbConnectionStatus: StateFlow<DbConnectionStatus> = _dbConnectionStatus.asStateFlow()

    private val _activeSubscription = MutableStateFlow<ActiveSubscriptionInfo?>(null)
    val activeSubscription: StateFlow<ActiveSubscriptionInfo?> = _activeSubscription.asStateFlow()

    private val _freeAccessState = MutableStateFlow(FreeAccessState())
    val freeAccessState: StateFlow<FreeAccessState> = _freeAccessState.asStateFlow()

    private val _isExplicitlyLocked = MutableStateFlow(false)

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    val currentProfile: StateFlow<UserDeviceProfileEntity?> = _identitySnapshot
        .map { it.userId }
        .distinctUntilChanged()
        .flatMapLatest { uid -> repo.observeProfileForUser(uid) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val auditHistory: StateFlow<List<SubscriptionAuditLogEntity>> = combine(
        currentProfile,
        _identitySnapshot
    ) { prof, snap ->
        (prof?.accountId?.takeIf { it.isNotBlank() } ?: snap.userId) to snap.userId
    }
        .distinctUntilChanged()
        .flatMapLatest { (acctId, uid) ->
            repo.observeAccountAuditHistory(accountId = acctId, userId = uid, limit = 20)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isAccountSuspended: StateFlow<Boolean> = currentProfile
        .map { it?.accountStatus == SubscriptionConstants.ACCOUNT_STATUS_SUSPENDED }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val needsAccountMigrationPrompt: StateFlow<Boolean> = combine(
        currentProfile,
        _activeSubscription
    ) { prof, activeSub ->
        prof != null &&
            prof.accountType == SubscriptionConstants.ACCOUNT_TYPE_PENDING &&
            prof.accountStatus == SubscriptionConstants.ACCOUNT_STATUS_ACTIVE &&
            (!prof.activeCode.isNullOrBlank() || prof.subscriptionExpiresAt != null || activeSub != null)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _pendingRecoverySecretDialog = MutableStateFlow<String?>(null)
    val pendingRecoverySecretDialog: StateFlow<String?> = _pendingRecoverySecretDialog.asStateFlow()
    private var pendingAfterSecretConfirmed: (() -> Unit)? = null

    private val _isRestoringAccount = MutableStateFlow(false)
    val isRestoringAccount: StateFlow<Boolean> = _isRestoringAccount.asStateFlow()

    private val _restoreResult = MutableStateFlow<RestoreAccountResult?>(null)
    val restoreResult: StateFlow<RestoreAccountResult?> = _restoreResult.asStateFlow()

    private val _isSubmittingMigration = MutableStateFlow(false)
    val isSubmittingMigration: StateFlow<Boolean> = _isSubmittingMigration.asStateFlow()

    private val _migrationError = MutableStateFlow<String?>(null)
    val migrationError: StateFlow<String?> = _migrationError.asStateFlow()

    private val _localBoundContact = MutableStateFlow(AppPreferences.getBoundRecoveryContact(application))
    private val _startupAccountPromptDismissed = MutableStateFlow(
        AppPreferences.isStartupAccountPromptDismissed(application)
    )
    val startupAccountPromptDismissed: StateFlow<Boolean> = _startupAccountPromptDismissed.asStateFlow()

    val boundRecoveryContact: StateFlow<String?> = combine(
        _localBoundContact,
        currentProfile
    ) { localSaved, profile ->
        localSaved?.takeIf { SubscriptionConstants.isValidBoundAccountId(it) }
            ?: profile?.accountId?.takeIf {
                SubscriptionConstants.isValidBoundAccountId(it, profile.accountType)
            }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppPreferences.getBoundRecoveryContact(application)
    )

    val shouldShowStartupAccountPrompt: StateFlow<Boolean> = combine(
        boundRecoveryContact,
        _startupAccountPromptDismissed,
        needsAccountMigrationPrompt,
        _pendingRecoverySecretDialog
    ) { boundContact, dismissed, needsMigration, pendingSecret ->
        boundContact == null &&
            !dismissed &&
            !needsMigration &&
            pendingSecret == null
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppPreferences.getBoundRecoveryContact(application) == null &&
            !AppPreferences.isStartupAccountPromptDismissed(application)
    )

    private val _isSubmittingStartupAccount = MutableStateFlow(false)
    val isSubmittingStartupAccount: StateFlow<Boolean> = _isSubmittingStartupAccount.asStateFlow()

    private val _startupAccountError = MutableStateFlow<String?>(null)
    val startupAccountError: StateFlow<String?> = _startupAccountError.asStateFlow()

    private val _isCheckingStorageIntegrity = MutableStateFlow(false)
    val isCheckingStorageIntegrity: StateFlow<Boolean> = _isCheckingStorageIntegrity.asStateFlow()

    private val _storageIntegrityReport = MutableStateFlow<StorageIntegrityReport?>(null)
    val storageIntegrityReport: StateFlow<StorageIntegrityReport?> = _storageIntegrityReport.asStateFlow()

    val hasAppAccess: StateFlow<Boolean> = combine(
        _activeSubscription,
        _freeAccessState,
        currentProfile,
        _nowMillis
    ) { active, free, prof, now ->
        val suspended = prof?.accountStatus == SubscriptionConstants.ACCOUNT_STATUS_SUSPENDED
        val clockTampered = prof != null &&
            now < (prof.lastSeenAt - SubscriptionConstants.CLOCK_TAMPER_TOLERANCE_MS)
        if (suspended || clockTampered) {
            false
        } else {
            val validActive = active != null && !active.isExpired(now) && !active.isQuotaReached()
            validActive || !free.isExhausted
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _initialSyncCompleted = MutableStateFlow(false)

    val isBackendConfigured: Boolean = repo.isDatabaseConfigured()

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        refreshIdentity()
        // Immediately verify Server API connection and send telemetry + client sync on app open
        syncConnectionAndUserData()
        registerNetworkReconnectCallback()

        // Reactively observe free tier counter (0..100 contacts strictly)
        viewModelScope.launch {
            repo.observeFreeAccessState().collect { state ->
                _freeAccessState.value = state
            }
        }

        // Reactively observe explicit lock flag
        viewModelScope.launch {
            repo.observeSubscriptionLockedFlag().collect { locked ->
                _isExplicitlyLocked.value = locked
            }
        }

        // Reactively observe active subscription & quota changes
        viewModelScope.launch {
            repo.observeActiveSubscription().collect { liveInfo ->
                if (_activeSubscription.value != null && liveInfo == null) {
                    _activeSubscription.value = null
                } else if (liveInfo != null) {
                    _activeSubscription.value = liveInfo
                }
            }
        }

        viewModelScope.launch {
            repo.observeLockReason().collect { reason ->
                if (!reason.isNullOrBlank()) {
                    _gateError.value = reason
                    _isConnectionError.value = false
                } else {
                    val currentErr = _gateError.value.orEmpty()
                    if (currentErr.contains("انته") || currentErr.contains("الحد المجاني") || currentErr.contains("الحد الأقصى")) {
                        _gateError.value = null
                        _isConnectionError.value = false
                    }
                }
            }
        }

        // Background reconnect & periodic subscription verification loop
        viewModelScope.launch {
            var cycle = 0
            while (isActive) {
                delay(10_000L)
                cycle++
                val isDisconnected = _dbConnectionStatus.value !is DbConnectionStatus.Connected
                if (repo.isDatabaseConfigured() && (isDisconnected || cycle % 6 == 0)) {
                    performConnectionAndClientSync(showCheckingState = false)
                }
            }
        }

        // Live 1-second countdown, per-minute DB remainingMinutes persistence, and strict expiration guard
        viewModelScope.launch {
            var lastPersistedMinuteBucket = -1L
            while (isActive) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                _nowMillis.value = now
                val current = _activeSubscription.value
                val uid = _identitySnapshot.value.userId
                if (current != null && current.isExpired(now)) {
                    _activeSubscription.value = null
                    val freeExhausted = _freeAccessState.value.isExhausted
                    repo.isSubscriptionActive(uid, getApplication(), now)
                    if (freeExhausted) {
                        _isExplicitlyLocked.value = true
                        _isConnectionError.value = false
                        _gateError.value =
                            "انتهت مدة اشتراكك الحالية. يرجى إدخال كود جديد لتجديد الباقة أو التواصل مع الإدارة على الرقم ${SubscriptionRepository.ADMIN_PHONE_DISPLAY}"
                        repo.lockSession(explicitLock = true)
                    } else {
                        _isExplicitlyLocked.value = false
                        _isConnectionError.value = false
                        _gateError.value = null
                        repo.lockSession(explicitLock = false)
                        repo.clearLockReason()
                    }
                } else if (current != null) {
                    val minuteBucket = now / 60_000L
                    if (minuteBucket != lastPersistedMinuteBucket) {
                        lastPersistedMinuteBucket = minuteBucket
                        repo.refreshStoredRemainingMinutes(uid, now)
                    }
                }
            }
        }
    }

    private fun registerNetworkReconnectCallback() {
        try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    viewModelScope.launch {
                        _identitySnapshot.value = repo.captureIdentity(getApplication())
                        if (repo.isDatabaseConfigured()) {
                            if (_dbConnectionStatus.value !is DbConnectionStatus.Connected) {
                                performConnectionAndClientSync(showCheckingState = false)
                            } else {
                                repo.syncAllClientsToDatabase(getApplication())
                            }
                        }
                    }
                }
            }
            cm.registerNetworkCallback(request, callback)
            connectivityManager = cm
            networkCallback = callback
        } catch (_: Throwable) {
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            val cm = connectivityManager
            val cb = networkCallback
            if (cm != null && cb != null) {
                cm.unregisterNetworkCallback(cb)
            }
        } catch (_: Throwable) {
        }
    }

    fun refreshIdentity() {
        viewModelScope.launch {
            _isRefreshingIdentity.value = true
            try {
                _identitySnapshot.value = repo.captureIdentity(getApplication())
            } finally {
                _isRefreshingIdentity.value = false
            }
        }
    }

    fun syncConnectionAndUserData(
        accountInput: String = "",
        onAutoUnlocked: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            performConnectionAndClientSync(
                showCheckingState = true,
                accountInput = accountInput,
                onAutoUnlocked = onAutoUnlocked
            )
        }
    }

    fun onIdentityRecovered(
        oldUserId: String,
        onCompleted: (() -> Unit)? = null
    ) {
        UserIdentityManager.saveUserIdentity(getApplication(), oldUserId)
        _identitySnapshot.value = UserIdentityManager.getCachedSnapshot(getApplication())
        viewModelScope.launch {
            performConnectionAndClientSync(
                showCheckingState = true,
                accountInput = "",
                onAutoUnlocked = null
            )
            onCompleted?.invoke()
        }
    }

    private suspend fun performConnectionAndClientSync(
        showCheckingState: Boolean,
        accountInput: String = "",
        onAutoUnlocked: (() -> Unit)? = null
    ) {
        syncMutex.withLock {
            val explicitAccount = accountInput.trim().takeIf { it.isNotBlank() }
            if (showCheckingState) {
                _isRefreshingIdentity.value = true
                _dbConnectionStatus.value = DbConnectionStatus.Checking
                if (explicitAccount != null) {
                    _gateError.value = null
                    _reviewNotice.value = null
                    _isConnectionError.value = false
                }
            }
            try {
                val outcome = repo.verifyCurrentSession(
                    context = getApplication(),
                    rawAccountInput = explicitAccount
                )
                _identitySnapshot.value = UserIdentityManager.getCachedSnapshot(getApplication())
                val syncedBound = repo.syncBoundAccountPrefFromProfile(getApplication())
                if (syncedBound != null) {
                    _localBoundContact.value = syncedBound
                }
                _activeSubscription.value = outcome.activeInfo
                _freeAccessState.value = outcome.freeAccessState
                _dbConnectionStatus.value = outcome.dbStatus
                _isExplicitlyLocked.value =
                    !outcome.isAllowed && outcome.activeInfo == null && outcome.freeAccessState.isExhausted
                if (!outcome.errorMessage.isNullOrBlank()) {
                    _gateError.value = outcome.errorMessage
                    _isConnectionError.value = outcome.isConnectionError
                } else if (outcome.activeInfo != null) {
                    _gateError.value = null
                    _isConnectionError.value = false
                    onAutoUnlocked?.invoke()
                } else if (outcome.isAllowed && !outcome.freeAccessState.isExhausted) {
                    if (explicitAccount != null) {
                        _gateError.value = null
                        _isConnectionError.value = false
                        if (!outcome.isConnectionError && outcome.dbStatus is DbConnectionStatus.Connected) {
                            _reviewNotice.value = "تم العثور على الحساب في قاعدة البيانات، ولا يوجد اشتراك مدفوع نشط حالياً."
                        }
                    } else {
                        val currentErr = _gateError.value.orEmpty()
                        if (currentErr.contains("انته") || currentErr.contains("الحد المجاني") || currentErr.contains("الحد الأقصى") || currentErr.contains("موقوف")) {
                            _gateError.value = null
                            _isConnectionError.value = false
                        }
                    }
                }
            } catch (_: Throwable) {
                if (repo.isDatabaseConfigured() && _dbConnectionStatus.value !is DbConnectionStatus.Connected) {
                    _dbConnectionStatus.value = DbConnectionStatus.Disconnected(SubscriptionRepository.MSG_CONTACT_OWNER_OFFLINE)
                }
            } finally {
                _initialSyncCompleted.value = true
                if (showCheckingState) {
                    _isRefreshingIdentity.value = false
                }
            }
        }
    }

    fun clearGateError() {
        _gateError.value = null
        _isConnectionError.value = false
        _reviewNotice.value = null
    }

    fun verifySessionOnLaunch(onResult: (isAllowed: Boolean) -> Unit) {
        viewModelScope.launch {
            _isVerifying.value = true
            try {
                // Initial sync already started in init {}; wait briefly (max 600ms) so Splash never hangs if offline/stalled.
                if (!_initialSyncCompleted.value) {
                    withTimeoutOrNull(600L) {
                        _initialSyncCompleted.first { it }
                    }
                }
                val syncedBound = repo.syncBoundAccountPrefFromProfile(getApplication())
                if (syncedBound != null) {
                    _localBoundContact.value = syncedBound
                }
                val quick = repo.checkLocalAccessQuick(getApplication())
                _activeSubscription.value = quick.activeInfo
                _freeAccessState.value = quick.freeAccessState
                _isExplicitlyLocked.value =
                    !quick.isAllowed && quick.activeInfo == null && quick.freeAccessState.isExhausted
                if (quick.isAllowed) {
                    _gateError.value = null
                    _isConnectionError.value = false
                } else {
                    _gateError.value = quick.errorMessage
                }
                onResult(quick.isAllowed)
            } catch (_: Throwable) {
                onResult(true)
            } finally {
                _isVerifying.value = false
            }
        }
    }

    fun submitSubscriptionCode(
        code: String,
        accountInput: String = "",
        requireAccountBinding: Boolean = true,
        onUnlocked: () -> Unit
    ) {
        val currentActive = _activeSubscription.value
        val now = System.currentTimeMillis()
        if (currentActive != null && !currentActive.isExpired(now) && !currentActive.isQuotaReached()) {
            _gateError.value = "أنت بالفعل مشترك واشتراكك الحالي لا يزال ساري المفعول."
            return
        }
        viewModelScope.launch {
            _isVerifying.value = true
            _gateError.value = null
            _reviewNotice.value = null
            _isConnectionError.value = false
            try {
                val result = repo.activateSubscriptionCode(
                    context = getApplication(),
                    rawCode = code,
                    rawAccountInput = accountInput.trim().takeIf { it.isNotBlank() },
                    requireAccountBinding = requireAccountBinding
                )
                when (result) {
                    is ActivationResult.Success -> {
                        _identitySnapshot.value = result.snapshot
                        _activeSubscription.value = result.info
                        _isExplicitlyLocked.value = false
                        _gateError.value = null
                        _isConnectionError.value = false
                        if (!result.accountId.isNullOrBlank() &&
                            SubscriptionConstants.isValidBoundAccountId(result.accountId, result.accountType)
                        ) {
                            _localBoundContact.value = result.accountId
                        }
                        if (repo.isDatabaseConfigured()) {
                            _dbConnectionStatus.value = DbConnectionStatus.Connected("متصل")
                        }
                        repo.syncAllClientsToDatabase(getApplication())
                        if (!result.generatedRecoverySecret.isNullOrBlank()) {
                            pendingAfterSecretConfirmed = onUnlocked
                            _pendingRecoverySecretDialog.value = result.generatedRecoverySecret
                        } else {
                            onUnlocked()
                        }
                    }
                    is ActivationResult.Failure -> {
                        _identitySnapshot.value = UserIdentityManager.getCachedSnapshot(getApplication())
                        _gateError.value = result.reason
                        _isConnectionError.value = result.isConnectionError
                        if (result.isConnectionError && repo.isDatabaseConfigured()) {
                            _dbConnectionStatus.value = DbConnectionStatus.Disconnected(result.reason)
                        } else if (!result.isConnectionError && repo.isDatabaseConfigured()) {
                            _dbConnectionStatus.value = DbConnectionStatus.Connected("متصل")
                        }
                    }
                }
            } finally {
                _isVerifying.value = false
            }
        }
    }

    fun confirmRecoverySecretSaved() {
        _pendingRecoverySecretDialog.value = null
        val pending = pendingAfterSecretConfirmed
        pendingAfterSecretConfirmed = null
        pending?.invoke()
    }

    fun clearMigrationError() {
        _migrationError.value = null
    }

    fun submitExistingUserMigration(accountInput: String) {
        viewModelScope.launch {
            _isSubmittingMigration.value = true
            _migrationError.value = null
            try {
                when (val result = repo.completeExistingUserMigration(getApplication(), accountInput)) {
                    is MigrationBindingResult.Success -> {
                        _migrationError.value = null
                        _localBoundContact.value = result.accountId
                        _pendingRecoverySecretDialog.value = result.generatedRecoverySecret
                    }
                    is MigrationBindingResult.Failed -> {
                        _migrationError.value = result.reason
                    }
                }
            } finally {
                _isSubmittingMigration.value = false
            }
        }
    }

    fun clearStartupAccountError() {
        _startupAccountError.value = null
    }

    fun dismissStartupAccountPromptForever() {
        AppPreferences.setStartupAccountPromptDismissed(getApplication(), true)
        _startupAccountPromptDismissed.value = true
        _startupAccountError.value = null
    }

    fun submitStartupRecoveryAccount(
        isEmailMode: Boolean,
        emailInput: String,
        countryCodeInput: String,
        phoneInput: String,
        onSaved: ((syncedToServer: Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isSubmittingStartupAccount.value = true
            _startupAccountError.value = null
            try {
                when (
                    val result = repo.bindStartupRecoveryAccount(
                        context = getApplication(),
                        isEmailMode = isEmailMode,
                        emailInput = emailInput,
                        countryCodeInput = countryCodeInput,
                        phoneInput = phoneInput
                    )
                ) {
                    is StartupAccountBindingResult.Success -> {
                        _startupAccountError.value = null
                        _localBoundContact.value = result.accountId
                        if (!result.generatedRecoverySecret.isNullOrBlank()) {
                            _pendingRecoverySecretDialog.value = result.generatedRecoverySecret
                        }
                        onSaved?.invoke(result.syncedToServer)
                    }
                    is StartupAccountBindingResult.Failed -> {
                        _startupAccountError.value = result.reason
                    }
                }
            } finally {
                _isSubmittingStartupAccount.value = false
            }
        }
    }

    fun restoreAccountBySecret(secret: String) {
        viewModelScope.launch {
            _isRestoringAccount.value = true
            try {
                val result = repo.restoreAccountBySecret(getApplication(), secret)
                _restoreResult.value = result
                val quick = repo.checkLocalAccessQuick(getApplication())
                _activeSubscription.value = quick.activeInfo
                _freeAccessState.value = quick.freeAccessState
                if (!quick.isAllowed) {
                    _gateError.value = quick.errorMessage
                }
            } finally {
                _isRestoringAccount.value = false
            }
        }
    }

    fun clearRestoreResult() {
        _restoreResult.value = null
    }

    fun adminReactivateCurrentAccount(
        accountIdOrUserId: String? = null,
        onResult: (ReactivationResult) -> Unit
    ) {
        viewModelScope.launch {
            _isVerifying.value = true
            try {
                val targetKey = accountIdOrUserId?.takeIf { it.isNotBlank() }
                    ?: currentProfile.value?.accountId
                    ?: _identitySnapshot.value.userId
                val res = repo.reactivateAccount(getApplication(), targetKey, reactivatedBy = "ADMIN")
                if (res is ReactivationResult.Success) {
                    val quick = repo.checkLocalAccessQuick(getApplication())
                    _activeSubscription.value = quick.activeInfo
                    _freeAccessState.value = quick.freeAccessState
                    _gateError.value = null
                    _isConnectionError.value = false
                    _restoreResult.value = null
                }
                onResult(res)
            } finally {
                _isVerifying.value = false
            }
        }
    }

    fun backupDatabaseNow(onResult: (List<String>) -> Unit) {
        viewModelScope.launch {
            val backup = withContext(Dispatchers.IO) {
                DatabaseBackupHelper.backupDatabaseFiles(getApplication(), tag = "manual")
            }
            onResult(backup.copiedFiles.map { it.absolutePath })
        }
    }

    fun verifyStorageIntegrity() {
        if (_isCheckingStorageIntegrity.value) return
        viewModelScope.launch {
            _isCheckingStorageIntegrity.value = true
            try {
                val report = repo.verifyStorageIntegrity(getApplication())
                _storageIntegrityReport.value = report
            } finally {
                _isCheckingStorageIntegrity.value = false
            }
        }
    }

    fun requestCodeReview(code: String, accountInput: String = "") {
        viewModelScope.launch {
            _isSubmittingReview.value = true
            _gateError.value = null
            _reviewNotice.value = null
            _isConnectionError.value = false
            try {
                when (
                    val result = repo.submitReviewRequest(
                        context = getApplication(),
                        rawCode = code,
                        rawAccountInput = accountInput.trim().takeIf { it.isNotBlank() }
                    )
                ) {
                    is ReviewRequestResult.Success -> {
                        _identitySnapshot.value = UserIdentityManager.getCachedSnapshot(getApplication())
                        _reviewNotice.value = result.message
                        _dbConnectionStatus.value = DbConnectionStatus.Connected("متصل")
                    }
                    is ReviewRequestResult.Failure -> {
                        _gateError.value = result.reason
                        _isConnectionError.value = result.isConnectionError
                        if (result.isConnectionError && repo.isDatabaseConfigured()) {
                            _dbConnectionStatus.value = DbConnectionStatus.Disconnected(result.reason)
                        }
                    }
                }
            } finally {
                _isSubmittingReview.value = false
            }
        }
    }
}

