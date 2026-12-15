package com.example.core.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.juthooriDataStore: DataStore<Preferences> by preferencesDataStore(name = "juthoori_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("preferred_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SELECTED_FAMILY_ID = stringPreferencesKey("selected_family_id")
    }

    val languageFlow: Flow<AppLanguage> = context.juthooriDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.LANGUAGE])
    }

    val themeModeFlow: Flow<AppThemeMode> = context.juthooriDataStore.data.map { prefs ->
        AppThemeMode.fromCode(prefs[Keys.THEME_MODE])
    }

    val onboardingDoneFlow: Flow<Boolean> = context.juthooriDataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DONE] ?: false
    }

    val selectedFamilyIdFlow: Flow<String?> = context.juthooriDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_FAMILY_ID]
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.juthooriDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.juthooriDataStore.edit { it[Keys.THEME_MODE] = mode.code }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.juthooriDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setSelectedFamilyId(familyId: String?) {
        context.juthooriDataStore.edit {
            if (familyId == null) it.remove(Keys.SELECTED_FAMILY_ID)
            else it[Keys.SELECTED_FAMILY_ID] = familyId
        }
    }
}
