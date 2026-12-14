@file:OptIn(ExperimentalMaterial3Api::class)

package gamalsolutions.gamalprojects.autosavecontactscrm.presentation

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import gamalsolutions.gamalprojects.autosavecontactscrm.database.SubscriptionAuditLogEntity
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.SubscriptionConstants
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.ReactivationResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.RestoreAccountResult
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.StorageCheckState
import gamalsolutions.gamalprojects.autosavecontactscrm.repositories.StorageIntegrityReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecoverySecretOneTimeDialog(
    secret: String,
    onConfirmSaved: () -> Unit
) {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    var copiedOnce by remember(secret) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recovery_secret_one_time_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = tr("رمز الاستعادة", "Recovery Secret"),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = tr("رمز الاستعادة الخاص بك (يُعرض مرة واحدة)", "Your Recovery Secret (Shown Once)"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = tr(
                        "احفظ هذا الرمز في مكان آمن فوراً! لن يتم عرضه مرة أخرى، وستحتاجه لنقل اشتراكك عند تغيير الهاتف أو إعادة تثبيت التطبيق.",
                        "Save this recovery secret immediately! It will NOT be shown again and is required to restore your subscription on a new phone."
                    ),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = Color(0xFFF59E0B),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = secret,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary,
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                                modifier = Modifier.testTag("recovery_secret_value_text")
                            )
                        }
                        IconButton(
                            onClick = {
                                copyToClipboard(context, trText(appLanguage, "رمز الاستعادة", "Recovery Secret"), secret, appLanguage)
                                copiedOnce = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("copy_recovery_secret_button")
                        ) {
                            Icon(
                                imageVector = if (copiedOnce) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                contentDescription = tr("نسخ رمز الاستعادة", "Copy recovery secret"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (!copiedOnce) {
                            copyToClipboard(context, trText(appLanguage, "رمز الاستعادة", "Recovery Secret"), secret, appLanguage)
                        }
                        onConfirmSaved()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("recovery_secret_confirm_button")
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("تم حفظ الرمز — متابعة", "I Saved the Secret — Continue"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ExistingAccountMigrationDialog(
    errorMessage: String?,
    isSubmitting: Boolean,
    onInputChanged: () -> Unit = {},
    onSubmit: (String) -> Unit
) {
    var accountInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("existing_user_migration_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = tr("حماية الاشتراك", "Protect Subscription"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = tr("أضف إيميلك/رقمك لحماية اشتراكك", "Add your email/phone to protect your subscription"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = tr(
                        "لترقية أمان اشتراكك وتمكينك من استعادته عند تغيير الهاتف، يرجى ربط بريدك الإلكتروني أو رقم هاتفك الآن.",
                        "To upgrade your subscription security and enable cross-device recovery, please link your email or phone number now."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = accountInput,
                    onValueChange = {
                        accountInput = it
                        if (!errorMessage.isNullOrBlank()) onInputChanged()
                    },
                    label = { Text(tr("البريد الإلكتروني أو رقم الهاتف", "Email or Phone Number")) },
                    placeholder = { Text("name@example.com / 9677XXXXXXXX") },
                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    isError = !errorMessage.isNullOrBlank(),
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (!isSubmitting) onSubmit(accountInput)
                    }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("migration_account_input")
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("migration_error_text")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { onSubmit(accountInput) },
                    enabled = !isSubmitting && accountInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("migration_submit_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = tr("ربط الحساب وإنشاء رمز الاستعادة", "Bind Account & Generate Secret"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SubscriptionDetailsScreen(
    subscriptionViewModel: SubscriptionViewModel,
    onOpenRecovery: () -> Unit,
    onOpenIdentityRecovery: (() -> Unit)? = null,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val profile by subscriptionViewModel.currentProfile.collectAsStateWithLifecycle()
    val activeSub by subscriptionViewModel.activeSubscription.collectAsStateWithLifecycle()
    val freeState by subscriptionViewModel.freeAccessState.collectAsStateWithLifecycle()
    val auditLogs by subscriptionViewModel.auditHistory.collectAsStateWithLifecycle()
    val nowMillis by subscriptionViewModel.nowMillis.collectAsStateWithLifecycle()
    val isCheckingStorage by subscriptionViewModel.isCheckingStorageIntegrity.collectAsStateWithLifecycle()
    val storageReport by subscriptionViewModel.storageIntegrityReport.collectAsStateWithLifecycle()

    val dateFormatter = remember(appLanguage) {
        SimpleDateFormat(
            "yyyy/MM/dd HH:mm",
            if (appLanguage == AppLanguage.ARABIC) Locale("ar") else Locale.ENGLISH
        )
    }

    val statusText = when (profile?.accountStatus) {
        SubscriptionConstants.ACCOUNT_STATUS_SUSPENDED -> tr("موقوف مؤقتاً بانتظار المراجعة", "Suspended Pending Review")
        SubscriptionConstants.ACCOUNT_STATUS_EXPIRED -> tr("منتهي الصلاحية", "Expired")
        SubscriptionConstants.ACCOUNT_STATUS_ACTIVE -> if (activeSub != null && !activeSub!!.isExpired(nowMillis)) {
            tr("فعّال", "Active")
        } else {
            tr("الخطة المجانية", "Free Tier")
        }
        else -> tr("الخطة المجانية", "Free Tier")
    }

    val statusColor = when (profile?.accountStatus) {
        SubscriptionConstants.ACCOUNT_STATUS_SUSPENDED -> Color(0xFFF59E0B)
        SubscriptionConstants.ACCOUNT_STATUS_EXPIRED -> Color(0xFFEF4444)
        else -> if (activeSub != null) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .testTag("subscription_details_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr("ملخص الحساب والاشتراك", "Account & Subscription Summary"),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                        }
                        Surface(
                            color = statusColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = Color.Gray.copy(alpha = 0.15f))
                    Spacer(modifier = Modifier.height(10.dp))

                    DetailRow(
                        label = tr("معرف الحساب المرتبط:", "Bound Account:"),
                        value = profile?.accountId ?: profile?.userId ?: tr("غير مربوط", "Unbound"),
                        monospace = true
                    )
                    DetailRow(
                        label = tr("نوع الربط:", "Binding Type:"),
                        value = when (profile?.accountType) {
                            SubscriptionConstants.ACCOUNT_TYPE_EMAIL -> tr("بريد إلكتروني", "Email")
                            SubscriptionConstants.ACCOUNT_TYPE_PHONE -> tr("رقم هاتف", "Phone")
                            SubscriptionConstants.ACCOUNT_TYPE_BOTH -> tr("بريد وهاتف", "Email & Phone")
                            else -> tr("بانتظار الربط (pending)", "Pending")
                        }
                    )
                    DetailRow(
                        label = tr("كود التفعيل:", "Active Code:"),
                        value = activeSub?.code ?: profile?.activeCode ?: tr("لا يوجد", "None"),
                        monospace = true
                    )
                    DetailRow(
                        label = tr("تاريخ البدء:", "Started At:"),
                        value = (activeSub?.activatedAt ?: profile?.subscriptionStartedAt)?.let {
                            dateFormatter.format(Date(it))
                        } ?: tr("غير متوفر", "N/A")
                    )
                    DetailRow(
                        label = tr("تاريخ الانتهاء:", "Expires At:"),
                        value = (activeSub?.expiresAt ?: profile?.subscriptionExpiresAt)?.let {
                            dateFormatter.format(Date(it))
                        } ?: tr("غير محدد", "N/A")
                    )
                    DetailRow(
                        label = tr("المدة المستغرقة:", "Elapsed Duration:"),
                        value = formatElapsedDuration(
                            activeSub?.activatedAt ?: profile?.subscriptionStartedAt,
                            nowMillis
                        )
                    )
                    val remainingLabel = (activeSub?.expiresAt ?: profile?.subscriptionExpiresAt)?.let { exp ->
                        formatRemainingDuration(exp, false, nowMillis)
                    } ?: tr(
                        "${freeState.remainingContacts} جهة اتصال مجانية متبقية",
                        "${freeState.remainingContacts} free contacts remaining"
                    )
                    DetailRow(
                        label = tr("الوقت / الرصيد المتبقي:", "Remaining:"),
                        value = remainingLabel
                    )
                    DetailRow(
                        label = tr("عدد مرات الاستعادة:", "Restore Count:"),
                        value = "${profile?.restoreCount ?: 0}"
                    )
                    DetailRow(
                        label = tr("الجهاز الحالي (currentUserId):", "Current Device ID:"),
                        value = profile?.currentUserId?.ifBlank { profile?.userId.orEmpty() } ?: tr("غير متوفر", "N/A"),
                        monospace = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenRecovery,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("details_open_recovery_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("استعادة الحساب", "Recover Account"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                subscriptionViewModel.backupDatabaseNow { files ->
                                    val msg = if (files.isNotEmpty()) {
                                        trText(
                                            appLanguage,
                                            "تم أخذ نسخة احتياطية كاملة (${files.size} ملفات)",
                                            "Database backup saved (${files.size} files)"
                                        )
                                    } else {
                                        trText(appLanguage, "تعذر إنشاء النسخة الاحتياطية", "Backup failed")
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("details_backup_db_button")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("نسخ احتياطي DB", "Backup DB"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { subscriptionViewModel.verifyStorageIntegrity() },
                        enabled = !isCheckingStorage,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("details_verify_storage_button")
                    ) {
                        if (isCheckingStorage) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr("جاري فحص سلامة التخزين...", "Verifying Storage..."),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr("التحقق من سلامة التخزين (محلي + الخادم)", "Verify Storage Integrity (Local + Server)"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (onOpenIdentityRecovery != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenIdentityRecovery,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("details_open_identity_recovery_button")
                        ) {
                            Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr("استعادة الهوية بعد الفورمات", "Recover Identity After Format"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        storageReport?.let { report ->
            item {
                StorageIntegrityReportCard(
                    report = report,
                    dateFormatter = dateFormatter
                )
            }
        }

        item {
            Text(
                text = tr("سجل أحداث الحساب (آخر 20 حدثاً)", "Account Audit Timeline (Last 20 Events)"),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        if (auditLogs.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr("لا توجد أحداث مسجلة لهذا الحساب بعد.", "No audit events recorded for this account yet."),
                        fontSize = 13.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(auditLogs, key = { it.id }) { event ->
                AuditEventRowCard(event = event, dateFormatter = dateFormatter)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, color = Color.Gray)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun StorageIntegrityReportCard(
    report: StorageIntegrityReport,
    dateFormatter: SimpleDateFormat
) {
    val headerColor = when {
        !report.overallHealthy -> Color(0xFFEF4444)
        report.items.any { it.state == StorageCheckState.WARNING } -> Color(0xFFF59E0B)
        else -> Color(0xFF10B981)
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, headerColor.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .testTag("storage_integrity_report_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (report.overallHealthy) Icons.Filled.VerifiedUser else Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = headerColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("تقرير فحص سلامة التخزين", "Storage Integrity Report"),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }
                Text(
                    text = dateFormatter.format(Date(report.checkedAtMillis)),
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.15f))

            report.items.forEach { item ->
                val (badgeColor, icon) = when (item.state) {
                    StorageCheckState.VERIFIED -> Color(0xFF10B981) to Icons.Filled.CheckCircle
                    StorageCheckState.WARNING -> Color(0xFFF59E0B) to Icons.Filled.WarningAmber
                    StorageCheckState.FAILED -> Color(0xFFEF4444) to Icons.Filled.ErrorOutline
                    StorageCheckState.UNAVAILABLE -> Color.Gray to Icons.Filled.CloudOff
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tr("محلياً: ${item.localSummary}", "Local: ${item.localSummary}"),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                            )
                            Text(
                                text = tr("الخادم: ${item.remoteSummary}", "Server: ${item.remoteSummary}"),
                                fontSize = 11.sp,
                                color = badgeColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            report.serverDiagnosticSummary?.takeIf { it.isNotBlank() }?.let { diag ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("storage_integrity_diagnostic_box")
                ) {
                    SelectionContainer {
                        Text(
                            text = diag,
                            fontSize = 10.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditEventRowCard(
    event: SubscriptionAuditLogEntity,
    dateFormatter: SimpleDateFormat
) {
    val type = event.eventType.ifBlank { event.status }
    val (title, color) = when (type) {
        "CODE_ACTIVATED" -> tr("تفعيل كود اشتراك", "Code Activated") to Color(0xFF10B981)
        "ACCOUNT_CREATED" -> tr("إنشاء وربط الحساب", "Account Bound") to Color(0xFF059669)
        "SUBSCRIPTION_EXPIRED" -> tr("انتهاء الاشتراك", "Subscription Expired") to Color(0xFFEF4444)
        "RESTORE_SUCCESS" -> tr("استعادة حساب ناجحة", "Account Restored") to Color(0xFF3B82F6)
        "RESTORE_FAILED" -> tr("فشل محاولة استعادة", "Restore Failed") to Color(0xFFEF4444)
        "RESTORE_ALREADY_ACTIVE" -> tr("التحقق من سلامة الحساب", "Account Active Check") to Color(0xFF10B981)
        "ACCOUNT_SUSPENDED" -> tr("إيقاف مؤقت للمراجعة", "Suspended for Review") to Color(0xFFF59E0B)
        "ACCOUNT_REACTIVATED" -> tr("إعادة تفعيل الحساب", "Account Reactivated") to Color(0xFF10B981)
        "CLOCK_TAMPERING" -> tr("تحذير تلاعب بالوقت", "Clock Tamper Detected") to Color(0xFFDC2626)
        "NETWORK_CHANGED" -> tr("تغيير اتصال الشبكة", "Network Changed") to Color(0xFF6366F1)
        else -> type to MaterialTheme.colorScheme.secondary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audit_event_item_${event.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = title,
                        color = color,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = dateFormatter.format(Date(event.timestamp)),
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
            if (event.message.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = event.message,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (event.deviceModel.isNotBlank() || event.userId.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${event.deviceModel} • ${event.userId}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
fun AccountRecoveryScreen(
    subscriptionViewModel: SubscriptionViewModel,
    canNavigateBack: Boolean = true,
    onBack: () -> Unit,
    onReactivated: () -> Unit = onBack
) {
    BackHandler(enabled = canNavigateBack) { onBack() }
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val isRestoring by subscriptionViewModel.isRestoringAccount.collectAsStateWithLifecycle()
    val restoreResult by subscriptionViewModel.restoreResult.collectAsStateWithLifecycle()
    val isSuspended by subscriptionViewModel.isAccountSuspended.collectAsStateWithLifecycle()
    val profile by subscriptionViewModel.currentProfile.collectAsStateWithLifecycle()
    val snapshot by subscriptionViewModel.identitySnapshot.collectAsStateWithLifecycle()

    var secretInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("account_recovery_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (canNavigateBack) {
            TextButton(
                onClick = onBack,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("recovery_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("العودة", "Back"), fontWeight = FontWeight.Bold)
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Restore,
                            contentDescription = tr("استعادة الحساب", "Recover Account"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = tr("استعادة الحساب عبر رمز الاستعادة", "Recover Account via Secret"),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = tr(
                                "أدخل رمز الاستعادة بصيغة RCV-XXXX-XXXX لنقل الاشتراك إلى هذا الجهاز.",
                                "Enter your RCV-XXXX-XXXX secret to transfer subscription ownership to this device."
                            ),
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = secretInput,
                    onValueChange = {
                        secretInput = it.uppercase()
                        if (restoreResult != null) subscriptionViewModel.clearRestoreResult()
                    },
                    label = { Text(tr("رمز الاستعادة", "Recovery Secret")) },
                    placeholder = { Text("RCV-XXXX-XXXX") },
                    leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                    trailingIcon = {
                        if (secretInput.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    secretInput = ""
                                    subscriptionViewModel.clearRestoreResult()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = tr("مسح", "Clear"))
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                                    if (!clip.isNullOrBlank()) {
                                        secretInput = clip.uppercase()
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = tr("لصق", "Paste"))
                            }
                        }
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        textDirection = TextDirection.Ltr
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (!isRestoring) subscriptionViewModel.restoreAccountBySecret(secretInput)
                    }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_secret_input")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = { subscriptionViewModel.restoreAccountBySecret(secretInput) },
                    enabled = !isRestoring && secretInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("restore_account_submit_button")
                ) {
                    if (isRestoring) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("استعادة الحساب الآن", "Restore Account Now"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Result Rendering
        when (val result = restoreResult) {
            is RestoreAccountResult.Failed -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEF4444).copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .testTag("restore_failed_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = Color(0xFFEF4444))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = result.reason,
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            is RestoreAccountResult.AlreadyActive -> {
                val accent = if (result.isSuspended) Color(0xFFF59E0B) else Color(0xFF10B981)
                Card(
                    colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .testTag("restore_already_active_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (result.isSuspended) Icons.Filled.HourglassTop else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = accent
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = result.message,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        if (result.isSuspended && !result.whatsappMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { SubscriptionConstants.openWhatsApp(context, message = result.whatsappMessage) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("restore_whatsapp_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(tr("إرسال طلب التأكيد عبر واتساب", "Send Verification via WhatsApp"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            is RestoreAccountResult.SuspendedPendingVerification -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF59E0B).copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .testTag("restore_suspended_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = tr(
                                "تم استبدال ملكية الجهاز وإيقاف الحساب مؤقتاً لحمايته",
                                "Device Ownership Transferred — Account Suspended Pending Verification"
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = Color(0xFFF59E0B)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tr(
                                "أرسل رسالة التأكيد الجاهزة أدناه إلى دعم الواتساب (${SubscriptionConstants.SUPPORT_WHATSAPP_DISPLAY}) لإعادة تفعيل الاشتراك فوراً:",
                                "Send the generated confirmation message below to WhatsApp support (${SubscriptionConstants.SUPPORT_WHATSAPP_DISPLAY}) to reactivate immediately:"
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = result.whatsappMessage,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { SubscriptionConstants.openWhatsApp(context, message = result.whatsappMessage) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("restore_whatsapp_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("فتح واتساب الدعم وإرسال الطلب", "Open WhatsApp Support"), fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, trText(appLanguage, "رسالة التأكيد", "Verification Message"), result.whatsappMessage, appLanguage)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("نسخ نص الرسالة", "Copy Message Text"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            null -> Unit
        }

        if (isSuspended) {
            val activeProf = profile
            val remainingMins = activeProf?.subscriptionExpiresAt?.let {
                ((it - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
            } ?: activeProf?.remainingMinutes ?: 0L
            val waPayload = SubscriptionConstants.buildWhatsAppMessage(
                accountId = activeProf?.accountId ?: snapshot.userId,
                accountType = activeProf?.accountType ?: SubscriptionConstants.ACCOUNT_TYPE_PENDING,
                oldUserId = activeProf?.userId ?: snapshot.userId,
                newUserId = snapshot.userId,
                deviceModel = snapshot.deviceModel,
                requestedAtMillis = activeProf?.restoreRequestedAt ?: System.currentTimeMillis(),
                remainingMinutes = remainingMins
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .testTag("suspended_reactivation_panel")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = tr("الحساب موقوف مؤقتاً بانتظار موافقة الإدارة", "Account Suspended Pending Admin Confirmation"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFFF59E0B)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tr(
                            "بعد مراسلة الدعم على واتساب وتأكيد هويتك، يمكنك فحص حالة إعادة التفعيل مع الخادم:",
                            "After messaging WhatsApp support and confirming ownership, check reactivation status:"
                        ),
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { SubscriptionConstants.openWhatsApp(context, message = waPayload) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("suspended_send_whatsapp_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("مراسلة واتساب الدعم (${SubscriptionConstants.SUPPORT_WHATSAPP_DISPLAY})", "Message WhatsApp Support"), fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            subscriptionViewModel.syncConnectionAndUserData(onAutoUnlocked = {
                                Toast.makeText(
                                    context,
                                    trText(appLanguage, "تمت إعادة تفعيل الحساب بنجاح!", "Account reactivated!"),
                                    Toast.LENGTH_SHORT
                                ).show()
                                onReactivated()
                            })
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("check_admin_reactivation_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("التحقق من إعادة التفعيل الآن", "Check Reactivation Status"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
