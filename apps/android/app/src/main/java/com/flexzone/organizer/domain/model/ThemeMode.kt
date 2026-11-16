package com.flexzone.organizer.domain.model

/** User-selected appearance. Persisted by its [storageKey], never by ordinal. */
enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    /** Resolves whether dark colors must be used, given the current system setting. */
    fun isDark(systemInDarkTheme: Boolean): Boolean = when (this) {
        SYSTEM -> systemInDarkTheme
        LIGHT -> false
        DARK -> true
    }

    companion object {
        val DEFAULT = SYSTEM

        /** Unknown or missing values fall back to [DEFAULT] instead of crashing. */
        fun fromStorageKey(value: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: DEFAULT
    }
}
