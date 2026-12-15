package com.outflow.finance.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.outflowDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "outflow_user_preferences"
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val userName: String = "",
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColorHex: String = DEFAULT_ACCENT_HEX,
    val privateMode: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockTimeoutSeconds: Int = 60,
    val screenshotProtection: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val smsTrackingEnabled: Boolean = false,
    val notificationTrackingEnabled: Boolean = false,
    val enabledNotificationPackages: Set<String> = DEFAULT_NOTIFICATION_PACKAGES,
    val budgetAlertsEnabled: Boolean = true,
    val dailyStoryEnabled: Boolean = true,
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 8,
    val financialMonthStartDay: Int = 1,
    val pinHash: String = "",
    val pinSalt: String = ""
) {
    val hasPinConfigured: Boolean
        get() = pinHash.isNotBlank() && pinSalt.isNotBlank()

    companion object {
        const val DEFAULT_ACCENT_HEX = "#FF710D"
        val DEFAULT_NOTIFICATION_PACKAGES: Set<String> = setOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp"
        )
    }
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR_HEX = stringPreferencesKey("accent_color_hex")
        val PRIVATE_MODE = booleanPreferencesKey("private_mode")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK_TIMEOUT_SECONDS = intPreferencesKey("auto_lock_timeout_seconds")
        val SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val SMS_TRACKING_ENABLED = booleanPreferencesKey("sms_tracking_enabled")
        val NOTIFICATION_TRACKING_ENABLED = booleanPreferencesKey("notification_tracking_enabled")
        val ENABLED_NOTIFICATION_PACKAGES = stringSetPreferencesKey("enabled_notification_packages")
        val BUDGET_ALERTS_ENABLED = booleanPreferencesKey("budget_alerts_enabled")
        val DAILY_STORY_ENABLED = booleanPreferencesKey("daily_story_enabled")
        val QUIET_HOURS_START = intPreferencesKey("quiet_hours_start")
        val QUIET_HOURS_END = intPreferencesKey("quiet_hours_end")
        val FINANCIAL_MONTH_START_DAY = intPreferencesKey("financial_month_start_day")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
    }

    val preferences: Flow<UserPreferences> = context.outflowDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                userName = prefs[Keys.USER_NAME] ?: "",
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                accentColorHex = prefs[Keys.ACCENT_COLOR_HEX] ?: UserPreferences.DEFAULT_ACCENT_HEX,
                privateMode = prefs[Keys.PRIVATE_MODE] ?: false,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
                autoLockTimeoutSeconds = prefs[Keys.AUTO_LOCK_TIMEOUT_SECONDS] ?: 60,
                screenshotProtection = prefs[Keys.SCREENSHOT_PROTECTION] ?: true,
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
                smsTrackingEnabled = prefs[Keys.SMS_TRACKING_ENABLED] ?: false,
                notificationTrackingEnabled = prefs[Keys.NOTIFICATION_TRACKING_ENABLED] ?: false,
                enabledNotificationPackages = prefs[Keys.ENABLED_NOTIFICATION_PACKAGES]
                    ?: UserPreferences.DEFAULT_NOTIFICATION_PACKAGES,
                budgetAlertsEnabled = prefs[Keys.BUDGET_ALERTS_ENABLED] ?: true,
                dailyStoryEnabled = prefs[Keys.DAILY_STORY_ENABLED] ?: true,
                quietHoursStart = prefs[Keys.QUIET_HOURS_START] ?: 22,
                quietHoursEnd = prefs[Keys.QUIET_HOURS_END] ?: 8,
                financialMonthStartDay = (prefs[Keys.FINANCIAL_MONTH_START_DAY] ?: 1).coerceIn(1, 28),
                pinHash = prefs[Keys.PIN_HASH] ?: "",
                pinSalt = prefs[Keys.PIN_SALT] ?: ""
            )
        }

    suspend fun getSnapshot(): UserPreferences = preferences.first()

    suspend fun setUserName(name: String) {
        context.outflowDataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.outflowDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.outflowDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentColorHex(hex: String) {
        context.outflowDataStore.edit { it[Keys.ACCENT_COLOR_HEX] = hex }
    }

    suspend fun setPrivateMode(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.PRIVATE_MODE] = enabled }
    }

    suspend fun togglePrivateMode() {
        context.outflowDataStore.edit { prefs ->
            prefs[Keys.PRIVATE_MODE] = !(prefs[Keys.PRIVATE_MODE] ?: false)
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoLockTimeoutSeconds(seconds: Int) {
        context.outflowDataStore.edit { it[Keys.AUTO_LOCK_TIMEOUT_SECONDS] = seconds.coerceAtLeast(0) }
    }

    suspend fun setScreenshotProtection(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.SCREENSHOT_PROTECTION] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setSmsTrackingEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.SMS_TRACKING_ENABLED] = enabled }
    }

    suspend fun setNotificationTrackingEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.NOTIFICATION_TRACKING_ENABLED] = enabled }
    }

    suspend fun setEnabledNotificationPackages(packages: Set<String>) {
        context.outflowDataStore.edit { it[Keys.ENABLED_NOTIFICATION_PACKAGES] = packages }
    }

    suspend fun setBudgetAlertsEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.BUDGET_ALERTS_ENABLED] = enabled }
    }

    suspend fun setDailyStoryEnabled(enabled: Boolean) {
        context.outflowDataStore.edit { it[Keys.DAILY_STORY_ENABLED] = enabled }
    }

    suspend fun setQuietHours(startHour: Int, endHour: Int) {
        context.outflowDataStore.edit {
            it[Keys.QUIET_HOURS_START] = startHour.coerceIn(0, 23)
            it[Keys.QUIET_HOURS_END] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setFinancialMonthStartDay(day: Int) {
        context.outflowDataStore.edit { it[Keys.FINANCIAL_MONTH_START_DAY] = day.coerceIn(1, 28) }
    }

    suspend fun setPinCredentials(hashBase64: String, saltBase64: String) {
        context.outflowDataStore.edit {
            it[Keys.PIN_HASH] = hashBase64
            it[Keys.PIN_SALT] = saltBase64
        }
    }

    suspend fun clearPinCredentials() {
        context.outflowDataStore.edit {
            it.remove(Keys.PIN_HASH)
            it.remove(Keys.PIN_SALT)
            it[Keys.APP_LOCK_ENABLED] = false
        }
    }

    suspend fun clearAll() {
        context.outflowDataStore.edit { it.clear() }
    }
}
