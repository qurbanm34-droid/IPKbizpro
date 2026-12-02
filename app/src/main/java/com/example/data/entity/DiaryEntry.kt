package com.example.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "diary_entries")
data class DiaryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val title: String,
    val content: String = "",
    val category: String = CATEGORY_REMINDER,
    val partyId: Long? = null,
    val partyName: String = "",
    val amount: Double = 0.0,
    val entryTimestamp: Long = System.currentTimeMillis(),
    val reminderTimestamp: Long? = null,
    val isReminderEnabled: Boolean = false,
    val isCompleted: Boolean = false,
    val priority: String = PRIORITY_NORMAL,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncId: String = "dry_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Owner",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val isDeleted: Boolean = false,
    val deletedByDeviceId: String = "",
    val deletedByDeviceName: String = "",
    val deletedByRole: String = "",
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = "",
    val deletedAt: Long = 0L,
    val attachmentUri: String = ""
) {
    companion object {
        const val CATEGORY_REMINDER = "REMINDER"
        const val CATEGORY_RECOVERY = "RECOVERY"
        const val CATEGORY_ORDER = "ORDER"
        const val CATEGORY_NOTE = "NOTE"

        const val PRIORITY_NORMAL = "NORMAL"
        const val PRIORITY_HIGH = "HIGH"
    }
}
