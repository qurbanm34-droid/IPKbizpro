package com.example.ui.theme

import android.content.Context
import android.content.SharedPreferences

data class ThemeColorPreset(
    val id: String,
    val nameEn: String,
    val nameUr: String,
    val primaryColor: Long,
    val secondaryColor: Long
)

val THEME_PRESETS = listOf(
    ThemeColorPreset("DEFAULT", "Emerald & Navy", "سبز و نیوی (ڈیفالٹ)", 0xFF1E3A8AL, 0xFF059669L),
    ThemeColorPreset("OCEAN_BLUE", "Ocean Blue", "سمندری نیلا", 0xFF0284C7L, 0xFF0D9488L),
    ThemeColorPreset("ROYAL_PURPLE", "Royal Purple", "شاہی جامنی", 0xFF7C3AEDL, 0xFFEC4899L),
    ThemeColorPreset("AMBER_SUNSET", "Sunset Amber", "سنہری عنبری", 0xFFD97706L, 0xFFEA580CL),
    ThemeColorPreset("ROSE_CRIMSON", "Ruby Crimson", "سرخ یاقوتی", 0xFFE11D48L, 0xFFBE123CL),
    ThemeColorPreset("FOREST_GREEN", "Forest Green", "گہرا سبز", 0xFF15803DL, 0xFF047857L),
    ThemeColorPreset("MIDNIGHT", "Midnight Slate", "تاریک سلیٹ", 0xFF334155L, 0xFF0284C7L)
)

data class AppThemeConfig(
    val preset: String = "DEFAULT",
    val customPrimaryColor: Long = 0xFF1E3A8AL,
    val darkThemeMode: String = "SYSTEM", // "LIGHT", "DARK", "SYSTEM"
    val fontStyle: String = "DEFAULT",     // "DEFAULT", "URDU_SERIF", "SANS_CLEAN", "MONO_LEDGER"
    val fontScale: Float = 1.0f,           // 0.85f, 1.0f, 1.15f, 1.30f
    val displayDensity: String = "COMPACT" // "COMPACT", "MEDIUM", "LARGE"
) {
    val activePrimaryColor: Long
        get() = if (preset == "CUSTOM") {
            customPrimaryColor
        } else {
            THEME_PRESETS.find { it.id == preset }?.primaryColor ?: 0xFF1E3A8AL
        }

    val activeSecondaryColor: Long
        get() = if (preset == "CUSTOM") {
            0xFF059669L
        } else {
            THEME_PRESETS.find { it.id == preset }?.secondaryColor ?: 0xFF059669L
        }
}

object ThemePreferencesManager {
    private const val PREFS_NAME = "israr_theme_prefs"
    private const val KEY_PRESET = "theme_preset"
    private const val KEY_CUSTOM_COLOR = "theme_custom_color"
    private const val KEY_DARK_MODE = "theme_dark_mode"
    private const val KEY_FONT_STYLE = "theme_font_style"
    private const val KEY_FONT_SCALE = "theme_font_scale"
    private const val KEY_DISPLAY_DENSITY = "theme_display_density"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getThemeConfig(context: Context): AppThemeConfig {
        val prefs = getPrefs(context)
        return AppThemeConfig(
            preset = prefs.getString(KEY_PRESET, "DEFAULT") ?: "DEFAULT",
            customPrimaryColor = prefs.getLong(KEY_CUSTOM_COLOR, 0xFF1E3A8AL),
            darkThemeMode = prefs.getString(KEY_DARK_MODE, "SYSTEM") ?: "SYSTEM",
            fontStyle = prefs.getString(KEY_FONT_STYLE, "DEFAULT") ?: "DEFAULT",
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f),
            displayDensity = prefs.getString(KEY_DISPLAY_DENSITY, "COMPACT") ?: "COMPACT"
        )
    }

    fun saveThemeConfig(context: Context, config: AppThemeConfig) {
        getPrefs(context).edit()
            .putString(KEY_PRESET, config.preset)
            .putLong(KEY_CUSTOM_COLOR, config.customPrimaryColor)
            .putString(KEY_DARK_MODE, config.darkThemeMode)
            .putString(KEY_FONT_STYLE, config.fontStyle)
            .putFloat(KEY_FONT_SCALE, config.fontScale)
            .putString(KEY_DISPLAY_DENSITY, config.displayDensity)
            .apply()
    }
}
