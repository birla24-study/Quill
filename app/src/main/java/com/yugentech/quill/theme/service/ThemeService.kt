package com.yugentech.quill.theme.service

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yugentech.theme.AppFont
import com.yugentech.theme.models.ColorTheme
import com.yugentech.theme.models.ThemeConfiguration
import com.yugentech.theme.models.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import timber.log.Timber

class ThemeService(
    private val dataStore: DataStore<Preferences>
) {
    companion object {
        private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        private val COLOR_THEME_KEY = stringPreferencesKey("color_theme")
        private val USE_DYNAMIC_COLORS_KEY = booleanPreferencesKey("use_dynamic_colors")
        private val IS_AMOLED_MODE_KEY = booleanPreferencesKey("is_amoled_mode")
        private val APP_FONT_KEY = stringPreferencesKey("app_font")
        private val DISABLE_BLUR_KEY = booleanPreferencesKey("disable_blur")
        private val CORNER_RADIUS_DP_KEY = intPreferencesKey("corner_radius_dp")
    }

    val themeConfiguration: Flow<ThemeConfiguration> = dataStore.data
        .catch {
            Timber.e(it, "Error reading theme preferences")
            emit(emptyPreferences())
        }
        .map { prefs ->
            val savedFontName = prefs[APP_FONT_KEY] ?: AppFont.Google.name
            val appFont = try {
                AppFont.valueOf(savedFontName)
            } catch (_: IllegalArgumentException) {
                AppFont.Google
            }

            val savedThemeMode = prefs[THEME_MODE_KEY]
            val themeMode = try {
                ThemeMode.valueOf(savedThemeMode ?: ThemeMode.SYSTEM.name)
            } catch (_: IllegalArgumentException) {
                ThemeMode.SYSTEM
            }

            val savedColorTheme = prefs[COLOR_THEME_KEY]
            val colorTheme = try {
                ColorTheme.valueOf(savedColorTheme ?: ColorTheme.QUILL.name)
            } catch (_: IllegalArgumentException) {
                ColorTheme.QUILL
            }

            ThemeConfiguration(
                themeMode = themeMode,
                colorTheme = colorTheme,
                useDynamicColors = prefs[USE_DYNAMIC_COLORS_KEY] ?: false,
                isAmoledMode = prefs[IS_AMOLED_MODE_KEY] ?: false,
                appFont = appFont,
                disableBlur = prefs[DISABLE_BLUR_KEY] ?: false,
                cornerRadiusDp = (prefs[CORNER_RADIUS_DP_KEY] ?: 24).coerceIn(0, 36)
            )
        }

    suspend fun updateThemeConfig(config: ThemeConfiguration) {
        dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = config.themeMode.name
            prefs[COLOR_THEME_KEY] = config.colorTheme.name
            prefs[USE_DYNAMIC_COLORS_KEY] = config.useDynamicColors
            prefs[IS_AMOLED_MODE_KEY] = config.isAmoledMode
            prefs[APP_FONT_KEY] = config.appFont.name
            prefs[DISABLE_BLUR_KEY] = config.disableBlur
            prefs[CORNER_RADIUS_DP_KEY] = config.cornerRadiusDp.coerceIn(0, 36)
        }
    }

    suspend fun resetToDefaults() {
        dataStore.edit { it.clear() }
    }
}