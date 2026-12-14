package gamalsolutions.gamalprojects.autosavecontactscrm.managers

import android.content.Context
import android.os.Build
import java.util.Locale

enum class ExistingContactsNamingMode(val key: String) {
    NEW_ONLY("new_only"),
    RENAME_MISMATCHED("rename_mismatched");

    companion object {
        fun fromKey(raw: String?): ExistingContactsNamingMode {
            return if (raw?.trim().equals(RENAME_MISMATCHED.key, ignoreCase = true)) {
                RENAME_MISMATCHED
            } else {
                NEW_ONLY
            }
        }
    }
}

object AppPreferences {
    private const val PREFS_NAME = "crm_app_preferences"
    private const val KEY_DARK_MODE = "app_theme_dark"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_CONTACT_PREFIX = "contact_name_prefix"
    private const val KEY_EXISTING_CONTACTS_NAMING_MODE = "existing_contacts_naming_mode"

    const val DEFAULT_CONTACT_PREFIX = "عميل"
    const val DEFAULT_CONTACT_PREFIX_EN = "Client"
    const val LANG_AR = "ar"
    const val LANG_EN = "en"

    val PRESET_CONTACT_PREFIXES = listOf(
        "عميل",
        "عميل جديد",
        "Client",
        "New Client",
        "زبون"
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasThemePreference(context: Context): Boolean =
        prefs(context).contains(KEY_DARK_MODE)

    fun isDarkMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_MODE, true)

    fun setDarkMode(context: Context, isDark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_MODE, isDark).apply()
    }

    fun getDeviceDefaultLanguageCode(context: Context? = null): String {
        val locale = if (context != null) {
            val config = context.resources.configuration
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (!config.locales.isEmpty) config.locales[0] else Locale.getDefault()
            } else {
                @Suppress("DEPRECATION")
                config.locale ?: Locale.getDefault()
            }
        } else {
            Locale.getDefault()
        }
        return if (locale.language.equals(LANG_AR, ignoreCase = true)) LANG_AR else LANG_EN
    }

    fun hasLanguagePreference(context: Context): Boolean =
        prefs(context).contains(KEY_LANGUAGE)

    fun getLanguageCode(context: Context): String {
        val p = prefs(context)
        if (!p.contains(KEY_LANGUAGE)) {
            return getDeviceDefaultLanguageCode(context)
        }
        val code = p.getString(KEY_LANGUAGE, null) ?: return getDeviceDefaultLanguageCode(context)
        return if (code == LANG_EN) LANG_EN else LANG_AR
    }

    fun setLanguageCode(context: Context, code: String): String {
        val normalized = if (code == LANG_EN) LANG_EN else LANG_AR
        prefs(context).edit().putString(KEY_LANGUAGE, normalized).apply()
        return normalized
    }

    fun clearLanguagePreference(context: Context): String {
        prefs(context).edit().remove(KEY_LANGUAGE).apply()
        return getDeviceDefaultLanguageCode(context)
    }

    fun hasContactPrefixPreference(context: Context): Boolean =
        prefs(context).contains(KEY_CONTACT_PREFIX)

    fun getContactNamePrefix(context: Context): String {
        val fallbackPrefix = if (getLanguageCode(context) == LANG_EN) {
            DEFAULT_CONTACT_PREFIX_EN
        } else {
            DEFAULT_CONTACT_PREFIX
        }
        val saved = prefs(context).getString(KEY_CONTACT_PREFIX, null)
        return saved?.trim()?.takeIf { it.isNotBlank() } ?: fallbackPrefix
    }

    fun setContactNamePrefix(context: Context, rawPrefix: String): String {
        val cleaned = rawPrefix.trim().takeIf { it.isNotBlank() } ?: DEFAULT_CONTACT_PREFIX
        prefs(context).edit().putString(KEY_CONTACT_PREFIX, cleaned).apply()
        return cleaned
    }

    fun formatContactName(prefix: String, sequenceId: Int): String {
        val safePrefix = prefix.trim().takeIf { it.isNotBlank() } ?: DEFAULT_CONTACT_PREFIX
        return "$safePrefix $sequenceId"
    }

    fun matchesAppNamingFormat(displayName: String?, prefix: String): Boolean {
        val trimmedName = displayName?.trim()?.takeIf { it.isNotBlank() } ?: return false
        val safePrefix = prefix.trim().takeIf { it.isNotBlank() } ?: DEFAULT_CONTACT_PREFIX
        val regex = Regex("^${Regex.escape(safePrefix)}\\s+\\d+$")
        return regex.matches(trimmedName)
    }

    fun hasExistingContactsNamingModePreference(context: Context): Boolean =
        prefs(context).contains(KEY_EXISTING_CONTACTS_NAMING_MODE)

    fun getExistingContactsNamingMode(context: Context): ExistingContactsNamingMode {
        val raw = prefs(context).getString(KEY_EXISTING_CONTACTS_NAMING_MODE, null)
        return ExistingContactsNamingMode.fromKey(raw)
    }

    fun setExistingContactsNamingMode(
        context: Context,
        mode: ExistingContactsNamingMode
    ): ExistingContactsNamingMode {
        prefs(context).edit().putString(KEY_EXISTING_CONTACTS_NAMING_MODE, mode.key).apply()
        return mode
    }
}
