package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.umpetinDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "umpetin_secure_prefs",
)

data class StoredSettings(
    val hasPin: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val guideCompleted: Boolean = false,
    val hiddenPackages: Set<String> = emptySet(),
    val defaultLauncherBannerDismissed: Boolean = false,
    val showDoubleTapHint: Boolean = false,
)

class UmpetinPreferences(private val context: Context) {

    private object Keys {
        val PIN_HASH = stringPreferencesKey("pin_hash_protected")
        val PIN_SALT = stringPreferencesKey("pin_salt_b64")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val GUIDE_COMPLETED = booleanPreferencesKey("initial_guide_completed")
        val HIDDEN_PACKAGES = stringSetPreferencesKey("hidden_packages")
        val BANNER_DISMISSED = booleanPreferencesKey("default_launcher_banner_dismissed")
        val SHOW_DOUBLE_TAP_HINT = booleanPreferencesKey("show_double_tap_hint")
    }

    val settingsFlow: Flow<StoredSettings> = context.umpetinDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            StoredSettings(
                hasPin = !prefs[Keys.PIN_HASH].isNullOrBlank() && !prefs[Keys.PIN_SALT].isNullOrBlank(),
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                guideCompleted = prefs[Keys.GUIDE_COMPLETED] ?: false,
                hiddenPackages = prefs[Keys.HIDDEN_PACKAGES] ?: emptySet(),
                defaultLauncherBannerDismissed = prefs[Keys.BANNER_DISMISSED] ?: false,
                showDoubleTapHint = prefs[Keys.SHOW_DOUBLE_TAP_HINT] ?: false,
            )
        }

    suspend fun savePin(pin: String) {
        val salt = PinSecurity.generateSalt()
        val rawHash = PinSecurity.hashPin(pin, salt)
        val protectedHash = PinSecurity.protectHash(rawHash)
        context.umpetinDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_HASH] = protectedHash
        }
    }

    suspend fun verifyPin(candidatePin: String): Boolean {
        val prefs = context.umpetinDataStore.data.first()
        val salt = prefs[Keys.PIN_SALT] ?: return false
        val protectedHash = prefs[Keys.PIN_HASH] ?: return false
        return PinSecurity.verifyPin(candidatePin, salt, protectedHash)
    }

    suspend fun saveHiddenPackages(packages: Set<String>, markOnboardingComplete: Boolean = false) {
        context.umpetinDataStore.edit { prefs ->
            prefs[Keys.HIDDEN_PACKAGES] = packages
            if (markOnboardingComplete) {
                prefs[Keys.ONBOARDING_COMPLETED] = true
            }
        }
    }

    suspend fun setGuideCompleted(completed: Boolean) {
        context.umpetinDataStore.edit { prefs ->
            prefs[Keys.GUIDE_COMPLETED] = completed
        }
    }

    suspend fun setBannerDismissed(dismissed: Boolean) {
        context.umpetinDataStore.edit { prefs ->
            prefs[Keys.BANNER_DISMISSED] = dismissed
        }
    }

    suspend fun setShowDoubleTapHint(show: Boolean) {
        context.umpetinDataStore.edit { prefs ->
            prefs[Keys.SHOW_DOUBLE_TAP_HINT] = show
        }
    }
}
