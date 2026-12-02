package com.example.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.ui.VyaparTab
import java.util.concurrent.TimeUnit

class DiaryReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entryId = inputData.getLong(KEY_ENTRY_ID, 0L)
        if (entryId <= 0L) return Result.success()

        return try {
            val db = AppDatabase.getDatabase(applicationContext)
            val entry = db.vyaparDao().getDiaryEntryById(entryId)
            if (entry != null && !entry.isDeleted && !entry.isCompleted && entry.isReminderEnabled) {
                val amountPart = if (entry.amount > 0.0) " (Rs ${entry.amount.toLong()})" else ""
                val partyPart = if (entry.partyName.isNotBlank()) "${entry.partyName}: " else ""
                val msg = buildString {
                    append(partyPart)
                    append(entry.content.ifBlank { entry.title })
                    append(amountPart)
                }
                AppNotificationHelper.notifyAlert(
                    context = applicationContext,
                    id = 4000 + (entry.id % 1000).toInt(),
                    title = "📓 یاددہانی (Reminder): ${entry.title}",
                    message = msg,
                    target = NotificationRouteTarget(
                        tab = VyaparTab.DIARY,
                        diaryEntryId = entry.id
                    )
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }

    companion object {
        const val KEY_ENTRY_ID = "diary_entry_id"
    }
}

object DiaryReminderScheduler {
    fun scheduleReminder(context: Context, entryId: Long, reminderTimestamp: Long) {
        if (entryId <= 0L) return
        val delayMs = (reminderTimestamp - System.currentTimeMillis()).coerceAtLeast(1000L)
        val data = Data.Builder()
            .putLong(DiaryReminderWorker.KEY_ENTRY_ID, entryId)
            .build()

        val request = OneTimeWorkRequestBuilder<DiaryReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()

        try {
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("diary_rem_$entryId", ExistingWorkPolicy.REPLACE, request)
        } catch (_: Exception) {
        }
    }

    fun cancelReminder(context: Context, entryId: Long) {
        if (entryId <= 0L) return
        try {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork("diary_rem_$entryId")
        } catch (_: Exception) {
        }
    }
}
