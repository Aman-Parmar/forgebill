package com.singhsec.forgebill.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("hammerbill_settings")

data class AppSettings(
    val onboarded: Boolean = false,
    val themeMode: String = "system", // system | light | dark
    val timerIncrementMinutes: Int = 15,
    val hourlyRateCents: Long = 7500,
    val mileageRateCents: Long = 70,
    val reminderDaysBeforeDue: Int = 3,
    val remindersEnabled: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val theme = stringPreferencesKey("theme")
        val increment = intPreferencesKey("timer_increment")
        val hourly = longPreferencesKey("hourly_rate")
        val mileage = longPreferencesKey("mileage_rate")
        val reminderDays = intPreferencesKey("reminder_days")
        val reminders = booleanPreferencesKey("reminders")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            onboarded = p[K.onboarded] ?: false,
            themeMode = p[K.theme] ?: "system",
            timerIncrementMinutes = p[K.increment] ?: 15,
            hourlyRateCents = p[K.hourly] ?: 7500,
            mileageRateCents = p[K.mileage] ?: 70,
            reminderDaysBeforeDue = p[K.reminderDays] ?: 3,
            remindersEnabled = p[K.reminders] ?: false,
        )
    }

    suspend fun update(s: AppSettings) {
        context.dataStore.edit { p ->
            p[K.onboarded] = s.onboarded
            p[K.theme] = s.themeMode
            p[K.increment] = s.timerIncrementMinutes
            p[K.hourly] = s.hourlyRateCents
            p[K.mileage] = s.mileageRateCents
            p[K.reminderDays] = s.reminderDaysBeforeDue
            p[K.reminders] = s.remindersEnabled
        }
    }
}
