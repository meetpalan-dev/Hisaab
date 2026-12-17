package com.palan.hisaab.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.palan.hisaab.HisaabApplication
import com.palan.hisaab.MainActivity
import com.palan.hisaab.R
import com.palan.hisaab.data.ReminderFrequency
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Schedules the pending-balance reminder: a notification on this phone, once a day / week / month
 * at about 10 in the morning, listing the accounts that still have a balance. Nothing is ever sent
 * to anyone else.
 */
object ReminderScheduler {
    private const val WORK_NAME = "pending_balance_reminder"
    private const val HOUR_OF_DAY = 10

    /** [replace] restarts the schedule (used when the setting changes); otherwise an existing schedule is left alone. */
    fun apply(context: Context, frequency: ReminderFrequency, replace: Boolean) {
        // If WorkManager isn't available (e.g. in unit tests), skip quietly rather than crash the app.
        val work = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (frequency == ReminderFrequency.OFF) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(frequency.days, TimeUnit.DAYS)
            .setInitialDelay(millisUntilNext(HOUR_OF_DAY), TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniquePeriodicWork(
            WORK_NAME,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun millisUntilNext(hour: Int): Long {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        return next.timeInMillis - now.timeInMillis
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as HisaabApplication
        val pending = app.repository.getPendingBalances()
        if (pending.isEmpty()) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val channelId = "pending_balances"
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(channelId, "Pending balances", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val lines = pending.take(6).map { (account, balance) -> "${account.name}: ${Money.format(kotlin.math.abs(balance))}" }
        val extra = pending.size - lines.size
        val summary = if (pending.size == 1) "1 account has a pending balance" else "${pending.size} accounts have a pending balance"
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(summary)
            .setContentText(lines.joinToString("  •  "))
            .setStyle(NotificationCompat.BigTextStyle().bigText((lines + listOfNotNull(if (extra > 0) "and $extra more" else null)).joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(1001, notification)
        return Result.success()
    }
}
