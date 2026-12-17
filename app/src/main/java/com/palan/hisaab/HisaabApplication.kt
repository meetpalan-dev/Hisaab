package com.palan.hisaab

import android.app.Application
import com.palan.hisaab.data.AppDatabase
import com.palan.hisaab.data.HisaabRepository
import com.palan.hisaab.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HisaabApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Make sure the reminder schedule matches the saved setting (a no-op if it already does).
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            runCatching {
                val frequency = settingsRepository.settings.first().reminderFrequency
                com.palan.hisaab.util.ReminderScheduler.apply(this@HisaabApplication, frequency, replace = false)
            }
        }
    }

    val repository: HisaabRepository by lazy {
        HisaabRepository(AppDatabase.getInstance(this))
    }
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(this)
    }
}
