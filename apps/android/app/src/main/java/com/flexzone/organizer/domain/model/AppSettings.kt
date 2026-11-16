package com.flexzone.organizer.domain.model

/** Basic application settings stored in DataStore. Extend with new fields + defaults. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
)
