package gamalsolutions.gamalprojects.autosavecontactscrm.network

import android.os.Build
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.lang.reflect.Type
import java.net.URI
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class FlexibleLongAdapterFactory : JsonAdapter.Factory {
    override fun create(type: Type, annotations: MutableSet<out Annotation>, moshi: Moshi): JsonAdapter<*>? {
        if (annotations.isNotEmpty()) return null
        val raw = Types.getRawType(type)
        if (raw == Long::class.javaPrimitiveType) {
            return object : JsonAdapter<Long>() {
                override fun fromJson(reader: JsonReader): Long = readFlexibleLong(reader) ?: 0L
                override fun toJson(writer: JsonWriter, value: Long?) {
                    writer.value(value ?: 0L)
                }
            }
        }
        if (raw == Long::class.javaObjectType) {
            return object : JsonAdapter<Long?>() {
                override fun fromJson(reader: JsonReader): Long? = readFlexibleLong(reader)
                override fun toJson(writer: JsonWriter, value: Long?) {
                    if (value == null) writer.nullValue() else writer.value(value)
                }
            }
        }
        return null
    }

    private fun readFlexibleLong(reader: JsonReader): Long? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> reader.nextNull<Long?>()
            JsonReader.Token.NUMBER -> {
                val raw = reader.nextString().trim()
                raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
            }
            JsonReader.Token.STRING -> parseTimestampString(reader.nextString())
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun parseTimestampString(rawValue: String?): Long? {
        val raw = rawValue?.trim().orEmpty()
        if (raw.isEmpty()) return null
        raw.toLongOrNull()?.let { return it }
        raw.toDoubleOrNull()?.let { return it.toLong() }

        val normalizedFractional = raw
            .replace(Regex("\\.(\\d{3})\\d+"), ".$1")
            .replace(Regex("\\.(\\d{1,2})(?=[^\\d]|$)")) { mr ->
                "." + mr.groupValues[1].padEnd(3, '0')
            }
        val normalizedOffsets = listOf(raw, normalizedFractional).distinct().flatMap { candidate ->
            val withColonOffset = candidate
                .replace(Regex("([+-]\\d{2})(\\d{2})$"), "$1:$2")
                .replace(Regex("([+-]\\d{2})$"), "$1:00")
            val isoWithT = withColonOffset.replace(Regex("^(\\d{4}-\\d{2}-\\d{2}) (\\d{2}:\\d{2})"), "$1T$2")
            listOf(candidate, withColonOffset, isoWithT).distinct()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            for (candidate in normalizedOffsets) {
                try {
                    return Instant.parse(candidate).toEpochMilli()
                } catch (_: Exception) {
                }
                try {
                    return OffsetDateTime.parse(candidate).toInstant().toEpochMilli()
                } catch (_: Exception) {
                }
                try {
                    return LocalDateTime.parse(candidate).toInstant(ZoneOffset.UTC).toEpochMilli()
                } catch (_: Exception) {
                }
                try {
                    return LocalDate.parse(candidate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                } catch (_: Exception) {
                }
            }
        }

        val utcTz = TimeZone.getTimeZone("UTC")
        val utcPatterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss.SSSXXX",
            "yyyy-MM-dd HH:mm:ssXXX",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
            "yyyy/MM/dd HH:mm:ss",
            "yyyy/MM/dd",
            "EEE, dd MMM yyyy HH:mm:ss z"
        )
        for (pattern in utcPatterns) {
            for (candidate in normalizedOffsets) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = utcTz
                        isLenient = false
                    }
                    val parsed = sdf.parse(candidate)
                    if (parsed != null) return parsed.time
                } catch (_: Exception) {
                }
            }
        }
        return null
    }
}

data class ServerEndpointConfig(
    val baseUrl: String,
    val authParamName: String?,
    val authToken: String?
) {
    companion object {
        private val AUTH_PARAM_KEYS = listOf(
            "mobile_api",
            "api_key",
            "apikey",
            "token",
            "secret",
            "key",
            "auth"
        )

        private fun normalizeRaw(rawUrl: String): String {
            var s = rawUrl.trim()
            if ((s.startsWith("\"") && s.endsWith("\"") && s.length >= 2) ||
                (s.startsWith("'") && s.endsWith("'") && s.length >= 2)
            ) {
                s = s.substring(1, s.length - 1).trim()
            }
            return s
        }

        fun isPlaceholderOrInvalidScheme(rawUrl: String): String? {
            val trimmed = normalizeRaw(rawUrl)
            if (trimmed.isBlank()) return "رابط الخادم فارغ"
            if (trimmed == "MY_POSTGRES_DATABASE_URL" || trimmed == "MY_SERVER_URL") {
                return "لا يزال الرابط يحمل القيمة الافتراضية ($trimmed)"
            }
            if (trimmed.contains("api.example.com", ignoreCase = true) ||
                trimmed.contains("YOUR_TOKEN", ignoreCase = true) ||
                trimmed.contains("YOUR_SECRET", ignoreCase = true)
            ) {
                return "الرابط يحتوي على قيمة تجريبية"
            }
            if (trimmed.startsWith("postgresql://", ignoreCase = true) ||
                trimmed.startsWith("postgres://", ignoreCase = true) ||
                trimmed.startsWith("jdbc:", ignoreCase = true)
            ) {
                return "تم إيقاف الاتصال المباشر بـ PostgreSQL؛ يرجى وضع رابط خادم HTTP/HTTPS"
            }
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return "الرابط يجب أن يبدأ بـ https:// أو http://"
            }
            return null
        }

        fun parse(rawUrl: String): ServerEndpointConfig? {
            val trimmed = normalizeRaw(rawUrl)
            if (isPlaceholderOrInvalidScheme(trimmed) != null) return null

            return try {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase() ?: return null
                val authority = uri.rawAuthority?.takeIf { it.isNotBlank() } ?: return null

                var authParamName: String? = null
                var authToken: String? = null

                // 1. Check query string first (e.g. ?mobile_api=vale or ?api_key=vale)
                val rawQuery = uri.rawQuery
                if (!rawQuery.isNullOrBlank()) {
                    val pairs = rawQuery.split('&').mapNotNull { pair ->
                        val idx = pair.indexOf('=')
                        if (idx > 0) {
                            val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8").trim()
                            val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8").trim()
                            k to v
                        } else null
                    }
                    for (priorityKey in AUTH_PARAM_KEYS) {
                        val match = pairs.firstOrNull { (k, v) ->
                            k.equals(priorityKey, ignoreCase = true) && v.isNotBlank()
                        }
                        if (match != null) {
                            authParamName = match.first
                            authToken = match.second
                            break
                        }
                    }
                    if (authToken == null) {
                        val firstNonBlank = pairs.firstOrNull { (k, v) -> k.isNotBlank() && v.isNotBlank() }
                        if (firstNonBlank != null) {
                            authParamName = firstNonBlank.first
                            authToken = firstNonBlank.second
                        }
                    }
                }

                // 2. Inspect path segments for trailing key=value style (e.g. .../mobile_api=vale)
                val segments = uri.rawPath.orEmpty()
                    .split('/')
                    .filter { it.isNotBlank() }
                    .toMutableList()

                if (segments.isNotEmpty()) {
                    val last = segments.last()
                    val eqIdx = last.indexOf('=')
                    if (eqIdx > 0) {
                        val decodedKey = URLDecoder.decode(last.substring(0, eqIdx), "UTF-8").trim()
                        val decodedVal = URLDecoder.decode(last.substring(eqIdx + 1), "UTF-8").trim()
                        if (decodedKey.isNotBlank() && decodedVal.isNotBlank()) {
                            segments.removeAt(segments.lastIndex)
                            if (authToken == null) {
                                authParamName = decodedKey
                                authToken = decodedVal
                            }
                        }
                    }
                }

                val pathPart = if (segments.isEmpty()) {
                    "/"
                } else {
                    "/" + segments.joinToString("/") + "/"
                }
                val cleanBase = "$scheme://$authority$pathPart"

                ServerEndpointConfig(
                    baseUrl = cleanBase,
                    authParamName = authParamName,
                    authToken = authToken
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

@JsonClass(generateAdapter = true)
data class SubscriptionConnectRequest(
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "android_id") val androidId: String,
    @Json(name = "install_uuid") val installUuid: String,
    @Json(name = "public_ip") val publicIp: String,
    @Json(name = "local_ip") val localIp: String,
    @Json(name = "location_info") val locationInfo: String,
    @Json(name = "device_model") val deviceModel: String,
    @Json(name = "os_version") val osVersion: String,
    @Json(name = "network_type") val networkType: String,
    @Json(name = "saved_contacts_count") val savedContactsCount: Int = 0,
    @Json(name = "currently_saved_count") val currentlySavedCount: Int = 0,
    @Json(name = "deleted_contacts_count") val deletedContactsCount: Int = 0,
    @Json(name = "free_contacts_used") val freeContactsUsed: Int = 0,
    @Json(name = "free_contacts_limit") val freeContactsLimit: Int = 100,
    @Json(name = "free_tier_exhausted") val freeTierExhausted: Boolean = false,
    @Json(name = "plan_type") val planType: String = "FREE",
    @Json(name = "active_code") val activeCode: String? = null,
    @Json(name = "app_version") val appVersion: String = "1.0"
)

@JsonClass(generateAdapter = true)
data class SubscriptionActivateRequest(
    @Json(name = "code") val code: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "android_id") val androidId: String,
    @Json(name = "install_uuid") val installUuid: String,
    @Json(name = "public_ip") val publicIp: String,
    @Json(name = "local_ip") val localIp: String,
    @Json(name = "location_info") val locationInfo: String,
    @Json(name = "device_model") val deviceModel: String,
    @Json(name = "os_version") val osVersion: String,
    @Json(name = "network_type") val networkType: String,
    @Json(name = "saved_contacts_count") val savedContactsCount: Int = 0,
    @Json(name = "app_version") val appVersion: String = "1.0"
)

@JsonClass(generateAdapter = true)
data class SubscriptionVerifyRequest(
    @Json(name = "code") val code: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "android_id") val androidId: String,
    @Json(name = "public_ip") val publicIp: String,
    @Json(name = "local_ip") val localIp: String,
    @Json(name = "device_model") val deviceModel: String,
    @Json(name = "saved_contacts_count") val savedContactsCount: Int = 0,
    @Json(name = "used_quota_count") val usedQuotaCount: Int = 0,
    @Json(name = "deleted_contacts_count") val deletedContactsCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class SubscriptionUsageRequest(
    @Json(name = "code") val code: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "public_ip") val publicIp: String,
    @Json(name = "used_contacts") val usedContacts: Int,
    @Json(name = "total_contacts") val totalContacts: Int,
    @Json(name = "deleted_contacts_count") val deletedContactsCount: Int = 0,
    @Json(name = "plan_type") val planType: String = "SUBSCRIBED"
)

@JsonClass(generateAdapter = true)
data class SubscriptionReviewRequest(
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "requested_code") val requestedCode: String = "",
    @Json(name = "public_ip") val publicIp: String,
    @Json(name = "local_ip") val localIp: String,
    @Json(name = "device_model") val deviceModel: String,
    @Json(name = "location_info") val locationInfo: String,
    @Json(name = "saved_contacts_count") val savedContactsCount: Int = 0,
    @Json(name = "notes") val notes: String = ""
)

@JsonClass(generateAdapter = true)
data class ClientSyncItem(
    @Json(name = "phone") val phone: String,
    @Json(name = "original_phone") val originalPhone: String,
    @Json(name = "name") val name: String,
    @Json(name = "source") val source: String,
    @Json(name = "created_at") val createdAt: Long,
    @Json(name = "last_activity") val lastActivity: Long,
    @Json(name = "interaction_count") val interactionCount: Int,
    @Json(name = "is_synced_to_phone") val isSyncedToPhone: Boolean,
    @Json(name = "is_deleted") val isDeleted: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ClientSyncBatchRequest(
    @Json(name = "user_id") val userId: String,
    @Json(name = "device_id") val deviceId: String = "",
    @Json(name = "public_ip") val publicIp: String,
    @Json(name = "plan_type") val planType: String = "FREE",
    @Json(name = "clients") val clients: List<ClientSyncItem>
)

@JsonClass(generateAdapter = true)
data class SubscriptionApiResponse(
    @Json(name = "valid") val valid: Boolean = false,
    @Json(name = "is_subscribed") val isSubscribed: Boolean = false,
    @Json(name = "is_active") val isActive: Boolean = false,
    @Json(name = "is_trial") val isTrial: Boolean = false,
    @Json(name = "status") val status: String = "",
    @Json(name = "message") val message: String = "",
    @Json(name = "code") val code: String = "",
    @Json(name = "active_code") val activeCode: String? = null,
    @Json(name = "subscription_code") val subscriptionCode: String? = null,
    @Json(name = "activeCode") val activeCodeCamel: String? = null,
    @Json(name = "subscriptionCode") val subscriptionCodeCamel: String? = null,
    @Json(name = "plan_label") val planLabel: String = "",
    @Json(name = "planLabel") val planLabelCamel: String? = null,
    @Json(name = "plan_name") val planName: String? = null,
    @Json(name = "package_name") val packageName: String? = null,
    @Json(name = "package_label") val packageLabel: String? = null,
    @Json(name = "packageLabel") val packageLabelCamel: String? = null,
    @Json(name = "plan_type") val planType: String? = null,
    @Json(name = "planType") val planTypeCamel: String? = null,
    @Json(name = "package_type") val packageType: String? = null,
    @Json(name = "packageType") val packageTypeCamel: String? = null,
    @Json(name = "code_type") val codeType: String? = null,
    @Json(name = "subscription_type") val subscriptionType: String? = null,
    @Json(name = "plan") val plan: String? = null,
    @Json(name = "tier") val tier: String? = null,
    @Json(name = "period") val period: String? = null,
    @Json(name = "subscription_period") val subscriptionPeriod: String? = null,
    @Json(name = "subscriptionPeriod") val subscriptionPeriodCamel: String? = null,
    @Json(name = "billing_cycle") val billingCycle: String? = null,
    @Json(name = "subscription_plan") val subscriptionPlan: String? = null,
    @Json(name = "subscription_duration") val subscriptionDuration: String? = null,
    @Json(name = "subscriptionDuration") val subscriptionDurationCamel: String? = null,
    @Json(name = "plan_duration") val planDuration: String? = null,
    @Json(name = "planDuration") val planDurationCamel: String? = null,
    @Json(name = "duration_type") val durationType: String? = null,
    @Json(name = "duration_unit") val durationUnit: String? = null,
    @Json(name = "durationUnit") val durationUnitCamel: String? = null,
    @Json(name = "duration_value") val durationValue: Int = 0,
    @Json(name = "durationValue") val durationValueCamel: Int = 0,
    @Json(name = "interval") val interval: String? = null,
    @Json(name = "interval_count") val intervalCount: Int = 0,
    @Json(name = "intervalCount") val intervalCountCamel: Int = 0,
    @Json(name = "duration") val duration: Any? = null,
    @Json(name = "duration_months") val durationMonths: Int = 0,
    @Json(name = "months") val months: Int = 0,
    @Json(name = "durationMonths") val durationMonthsCamel: Int = 0,
    @Json(name = "plan_months") val planMonths: Int = 0,
    @Json(name = "subscription_months") val subscriptionMonths: Int = 0,
    @Json(name = "duration_days") val durationDays: Int = 0,
    @Json(name = "durationDays") val durationDaysCamel: Int = 0,
    @Json(name = "days") val days: Int = 0,
    @Json(name = "plan_days") val planDays: Int = 0,
    @Json(name = "duration_minutes") val durationMinutes: Long = 0L,
    @Json(name = "durationMinutes") val durationMinutesCamel: Long = 0L,
    @Json(name = "minutes") val minutes: Long = 0L,
    @Json(name = "remaining_seconds") val remainingSeconds: Long? = null,
    @Json(name = "remainingSeconds") val remainingSecondsCamel: Long? = null,
    @Json(name = "expires_in_seconds") val expiresInSeconds: Long? = null,
    @Json(name = "expiresInSeconds") val expiresInSecondsCamel: Long? = null,
    @Json(name = "remaining_minutes") val remainingMinutes: Long? = null,
    @Json(name = "remainingMinutes") val remainingMinutesCamel: Long? = null,
    @Json(name = "expires_in_minutes") val expiresInMinutes: Long? = null,
    @Json(name = "expiresInMinutes") val expiresInMinutesCamel: Long? = null,
    @Json(name = "remaining_days") val remainingDays: Int? = null,
    @Json(name = "remainingDays") val remainingDaysCamel: Int? = null,
    @Json(name = "expires_in_days") val expiresInDays: Int? = null,
    @Json(name = "expiresInDays") val expiresInDaysCamel: Int? = null,
    @Json(name = "is_lifetime") val isLifetime: Boolean = false,
    @Json(name = "max_contacts") val maxContacts: Int? = null,
    @Json(name = "used_contacts") val usedContacts: Int = 0,
    @Json(name = "deleted_contacts_count") val deletedContactsCount: Int = 0,
    @Json(name = "free_contacts_used") val freeContactsUsed: Int = 0,
    @Json(name = "free_contacts_limit") val freeContactsLimit: Int? = null,
    @Json(name = "free_tier_exhausted") val freeTierExhausted: Boolean = false,
    @Json(name = "activated_at") val activatedAt: Long? = null,
    @Json(name = "activatedAt") val activatedAtCamel: Long? = null,
    @Json(name = "started_at") val startedAt: Long? = null,
    @Json(name = "start_date") val startDate: Long? = null,
    @Json(name = "subscription_started_at") val subscriptionStartedAt: Long? = null,
    @Json(name = "expires_at") val expiresAt: Long? = null,
    @Json(name = "end_date") val endDate: Long? = null,
    @Json(name = "expiresAt") val expiresAtCamel: Long? = null,
    @Json(name = "endDate") val endDateCamel: Long? = null,
    @Json(name = "expiry_date") val expiryDate: Long? = null,
    @Json(name = "expiration_date") val expirationDate: Long? = null,
    @Json(name = "expired_at") val expiredAt: Long? = null,
    @Json(name = "valid_until") val validUntil: Long? = null,
    @Json(name = "subscription_expires_at") val subscriptionExpiresAt: Long? = null,
    @Json(name = "subscription_end_date") val subscriptionEndDate: Long? = null,
    @Json(name = "bound_user_id") val boundUserId: String? = null,
    @Json(name = "bound_ip") val boundIp: String? = null,
    @Json(name = "device_id") val deviceId: String? = null,
    @Json(name = "enforce_ip_lock") val enforceIpLock: Boolean? = null,
    @Json(name = "prevent_duplicate_per_device") val preventDuplicatePerDevice: Boolean? = null,
    @Json(name = "account_id") val accountId: String? = null,
    @Json(name = "account_type") val accountType: String? = null,
    @Json(name = "account_status") val accountStatus: String? = null
) {
    fun resolvedCode(): String = listOfNotNull(
        code,
        activeCode,
        subscriptionCode,
        activeCodeCamel,
        subscriptionCodeCamel
    ).firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    fun resolvedActivatedAt(): Long? = activatedAt
        ?: activatedAtCamel
        ?: startedAt
        ?: startDate
        ?: subscriptionStartedAt

    fun resolvedExpiresAt(): Long? = expiresAt
        ?: endDate
        ?: expiresAtCamel
        ?: endDateCamel
        ?: expiryDate
        ?: expirationDate
        ?: expiredAt
        ?: validUntil
        ?: subscriptionExpiresAt
        ?: subscriptionEndDate

    fun resolvedPlanLabel(): String = listOfNotNull(
        planLabel,
        planLabelCamel,
        planName,
        packageName,
        packageLabel,
        packageLabelCamel
    ).firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    private fun durationText(): String? = when (val raw = duration) {
        null -> null
        is Number -> {
            val d = raw.toDouble()
            if (d.isFinite() && d % 1.0 == 0.0) d.toLong().toString() else raw.toString()
        }
        is Map<*, *> -> raw.entries.joinToString(" ") { (k, v) ->
            val vText = if (v is Number && v.toDouble() % 1.0 == 0.0) v.toLong().toString() else v?.toString().orEmpty()
            "${k?.toString().orEmpty()} $vText".trim()
        }.trim().takeIf { it.isNotEmpty() }
        else -> raw.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun mapIntField(vararg keys: String): Int {
        val m = duration as? Map<*, *> ?: return 0
        for (key in keys) {
            val v = m[key]
            when (v) {
                is Number -> if (v.toInt() > 0) return v.toInt()
                is String -> v.trim().toIntOrNull()?.takeIf { it > 0 }?.let { return it }
            }
        }
        return 0
    }

    private fun mapStringField(vararg keys: String): String? {
        val m = duration as? Map<*, *> ?: return null
        for (key in keys) {
            val v = m[key]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            if (v != null) return v
        }
        return null
    }

    fun resolvedPlanDescriptor(): String = listOfNotNull(
        planType,
        planTypeCamel,
        packageType,
        packageTypeCamel,
        codeType,
        subscriptionType,
        plan,
        tier,
        period,
        subscriptionPeriod,
        subscriptionPeriodCamel,
        billingCycle,
        subscriptionPlan,
        subscriptionDuration,
        subscriptionDurationCamel,
        planDuration,
        planDurationCamel,
        durationType,
        durationUnit,
        durationUnitCamel,
        interval,
        durationText()
    ).filter { it.isNotBlank() }.joinToString(" ")

    fun resolvedDurationMonths(): Int {
        val explicit = maxOf(durationMonths, months, durationMonthsCamel, planMonths, subscriptionMonths, mapIntField("months", "duration_months", "durationMonths"))
        if (explicit > 0) return explicit
        val unitHint = "${durationType.orEmpty()} ${durationUnit.orEmpty()} ${durationUnitCamel.orEmpty()} ${period.orEmpty()} ${subscriptionPeriod.orEmpty()} ${subscriptionPeriodCamel.orEmpty()} ${billingCycle.orEmpty()} ${interval.orEmpty()} ${mapStringField("unit", "type", "interval").orEmpty()}".uppercase()
        val unitCount = maxOf(durationValue, durationValueCamel, intervalCount, intervalCountCamel, mapIntField("value", "count", "amount"))
        if (unitCount > 0 && (unitHint.contains("MONTH") || unitHint.contains("شهر"))) {
            return unitCount
        }
        val rawDur = durationText()?.trim()?.uppercase().orEmpty()
        if (rawDur.isBlank()) return 0
        Regex("^(\\d+)\\s*[\\-_]*\\s*(MONTHS?|M|شهر|أشهر|شهور|شهراً)$").find(rawDur)?.let { mr ->
            return mr.groupValues[1].toIntOrNull() ?: 0
        }
        val numOnly = rawDur.toIntOrNull()
        if (numOnly != null && numOnly > 0) {
            if (unitHint.contains("MONTH") || unitHint.contains("شهر")) {
                return numOnly
            }
        }
        return 0
    }

    fun resolvedDurationDays(): Int {
        val explicit = maxOf(durationDays, durationDaysCamel, days, planDays, mapIntField("days", "duration_days", "durationDays"))
        if (explicit > 0) return explicit
        val unitHint = "${durationType.orEmpty()} ${durationUnit.orEmpty()} ${durationUnitCamel.orEmpty()} ${period.orEmpty()} ${subscriptionPeriod.orEmpty()} ${subscriptionPeriodCamel.orEmpty()} ${billingCycle.orEmpty()} ${interval.orEmpty()} ${mapStringField("unit", "type", "interval").orEmpty()}".uppercase()
        val unitCount = maxOf(durationValue, durationValueCamel, intervalCount, intervalCountCamel, mapIntField("value", "count", "amount"))
        if (unitCount > 0 && (unitHint.contains("DAY") || unitHint.contains("يوم"))) {
            return unitCount
        }
        val rawDur = durationText()?.trim()?.uppercase().orEmpty()
        if (rawDur.isBlank()) return 0
        Regex("^(\\d+)\\s*[\\-_]*\\s*(DAYS?|D|يوم|أيام|يوماً)$").find(rawDur)?.let { mr ->
            return mr.groupValues[1].toIntOrNull() ?: 0
        }
        val numOnly = rawDur.toIntOrNull()
        if (numOnly != null && numOnly > 0) {
            if (unitHint.contains("DAY") || unitHint.contains("يوم")) {
                return numOnly
            }
        }
        return 0
    }

    fun resolvedDurationMinutes(): Long {
        val explicit = maxOf(durationMinutes, durationMinutesCamel, minutes, mapIntField("minutes", "duration_minutes", "durationMinutes").toLong())
        if (explicit > 0L) return explicit
        val unitHint = "${durationType.orEmpty()} ${durationUnit.orEmpty()} ${durationUnitCamel.orEmpty()} ${period.orEmpty()} ${interval.orEmpty()} ${mapStringField("unit", "type", "interval").orEmpty()}".uppercase()
        val unitCount = maxOf(durationValue, durationValueCamel, intervalCount, intervalCountCamel, mapIntField("value", "count", "amount"))
        if (unitCount > 0 && (unitHint.contains("MIN") || unitHint.contains("دقيق"))) {
            return unitCount.toLong()
        }
        val rawDur = durationText()?.trim()?.uppercase().orEmpty()
        if (rawDur.isBlank()) return 0L
        Regex("^(\\d+)\\s*[\\-_]*\\s*(MINUTES?|MINS?|MINT|دقيقة|دقائق)$").find(rawDur)?.let { mr ->
            return mr.groupValues[1].toLongOrNull() ?: 0L
        }
        return 0L
    }

    fun resolvedRemainingMillis(): Long? {
        val secs = remainingSeconds ?: remainingSecondsCamel ?: expiresInSeconds ?: expiresInSecondsCamel
        if (secs != null && secs > 0L) return secs * 1000L
        val remMins = remainingMinutes ?: remainingMinutesCamel ?: expiresInMinutes ?: expiresInMinutesCamel
        if (remMins != null && remMins > 0L) return remMins * 60_000L
        val remDays = remainingDays ?: remainingDaysCamel ?: expiresInDays ?: expiresInDaysCamel
        if (remDays != null && remDays > 0) return remDays * 86_400_000L
        return null
    }
}

interface SubscriptionApiService {

    @POST("api/subscription/connect")
    suspend fun connectAndSyncUser(
        @Header("Authorization") authorization: String?,
        @Header("X-API-Key") apiKey: String?,
        @Body request: SubscriptionConnectRequest
    ): Response<SubscriptionApiResponse>

    @POST("api/subscription/activate")
    suspend fun activateCode(
        @Header("Authorization") authorization: String?,
        @Header("X-API-Key") apiKey: String?,
        @Body request: SubscriptionActivateRequest
    ): Response<SubscriptionApiResponse>

    @POST("api/subscription/verify")
    suspend fun verifySession(
        @Header("Authorization") authorization: String?,
        @Header("X-API-Key") apiKey: String?,
        @Body request: SubscriptionVerifyRequest
    ): Response<SubscriptionApiResponse>

    @POST("api/subscription/usage")
    suspend fun reportUsage(
        @Header("Authorization") authorization: String?,
        @Header("X-API-Key") apiKey: String?,
        @Body request: SubscriptionUsageRequest
    ): Response<SubscriptionApiResponse>

    @POST("api/subscription/review-request")
    suspend fun submitReviewRequest(
        @Header("Authorization") authorization: String?,
        @Header("X-API-Key") apiKey: String?,
        @Body request: SubscriptionReviewRequest
    ): Response<SubscriptionApiResponse>

    @POST("api/clients/sync")
    suspend fun syncClients(
        @Header("Authorization") authorization: String?,
        @Header("X-API-Key") apiKey: String?,
        @Body request: ClientSyncBatchRequest
    ): Response<SubscriptionApiResponse>

    companion object {
        @Volatile
        private var cachedKey: String? = null

        @Volatile
        private var cachedService: SubscriptionApiService? = null

        fun extractApiKey(databaseUrl: String): String? {
            return ServerEndpointConfig.parse(databaseUrl)?.authToken
        }

        fun create(databaseUrl: String): SubscriptionApiService? {
            val trimmed = databaseUrl.trim()
            synchronized(this) {
                if (cachedKey == trimmed && cachedService != null) {
                    return cachedService
                }
            }

            val invalidReason = ServerEndpointConfig.isPlaceholderOrInvalidScheme(trimmed)
            if (invalidReason != null) {
                return null
            }

            val endpoint = ServerEndpointConfig.parse(trimmed) ?: return null

            return try {
                // Inject extracted server token on every request (headers + original query param if present)
                val authInterceptor = Interceptor { chain ->
                    val original = chain.request()
                    val builder = original.newBuilder()

                    val token = endpoint.authToken
                    val paramName = endpoint.authParamName
                    if (!token.isNullOrBlank()) {
                        if (original.header("Authorization").isNullOrBlank()) {
                            builder.header("Authorization", "Bearer $token")
                        }
                        if (original.header("X-API-Key").isNullOrBlank()) {
                            builder.header("X-API-Key", token)
                        }
                        if (original.header("X-Mobile-API").isNullOrBlank()) {
                            builder.header("X-Mobile-API", token)
                        }
                        if (!paramName.isNullOrBlank() && original.url.queryParameter(paramName) == null) {
                            val newUrl = original.url.newBuilder()
                                .addQueryParameter(paramName, token)
                                .build()
                            builder.url(newUrl)
                        }
                    }

                    chain.proceed(builder.build())
                }

                // Generous timeouts to support Render cold-start wakeups without blocking UI
                val client = OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .callTimeout(45, TimeUnit.SECONDS)
                    .addInterceptor(authInterceptor)
                    .build()

                val moshi = Moshi.Builder()
                    .add(FlexibleLongAdapterFactory())
                    .build()

                val service = Retrofit.Builder()
                    .baseUrl(endpoint.baseUrl)
                    .client(client)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()
                    .create(SubscriptionApiService::class.java)

                synchronized(this) {
                    cachedKey = trimmed
                    cachedService = service
                }

                service
            } catch (_: Exception) {
                null
            }
        }
    }
}
