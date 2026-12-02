package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.themePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sorting_helper_theme_preferences"
)

class ThemePreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_AMOLED_DARK_MODE = booleanPreferencesKey("is_amoled_dark_mode")
    }

    val isDarkMode: Flow<Boolean> = context.themePreferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[Keys.IS_AMOLED_DARK_MODE] ?: false
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.themePreferencesDataStore.edit { preferences ->
            preferences[Keys.IS_AMOLED_DARK_MODE] = enabled
        }
    }
}
