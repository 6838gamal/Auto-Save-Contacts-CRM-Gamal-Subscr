package gamalsolutions.gamalprojects.autosavecontactscrm.managers

import android.content.Context

object AppPreferences {
    private const val PREFS_NAME = "crm_app_preferences"
    private const val KEY_DARK_MODE = "app_theme_dark"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_CONTACT_PREFIX = "contact_name_prefix"

    const val DEFAULT_CONTACT_PREFIX = "عميل"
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

    fun hasLanguagePreference(context: Context): Boolean =
        prefs(context).contains(KEY_LANGUAGE)

    fun getLanguageCode(context: Context): String {
        val code = prefs(context).getString(KEY_LANGUAGE, LANG_AR) ?: LANG_AR
        return if (code == LANG_EN) LANG_EN else LANG_AR
    }

    fun setLanguageCode(context: Context, code: String): String {
        val normalized = if (code == LANG_EN) LANG_EN else LANG_AR
        prefs(context).edit().putString(KEY_LANGUAGE, normalized).apply()
        return normalized
    }

    fun hasContactPrefixPreference(context: Context): Boolean =
        prefs(context).contains(KEY_CONTACT_PREFIX)

    fun getContactNamePrefix(context: Context): String {
        val saved = prefs(context).getString(KEY_CONTACT_PREFIX, DEFAULT_CONTACT_PREFIX)
        return saved?.trim()?.takeIf { it.isNotBlank() } ?: DEFAULT_CONTACT_PREFIX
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
}
