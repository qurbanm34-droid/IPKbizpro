package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.entity.CustomerParty
import com.example.ui.VyaparTab

data class NotificationRouteTarget(
    val tab: VyaparTab,
    val khataPartyTypeIndex: Int? = null,
    val stockLowOnly: Boolean = false,
    val diaryEntryId: Long? = null
)

object NotificationDeepLink {
    const val ACTION_OPEN_TARGET = "com.example.ACTION_OPEN_NOTIFICATION_TARGET"
    const val EXTRA_NAV_TAB = "ipk_extra_nav_tab"
    const val EXTRA_KHATA_PARTY_TYPE = "ipk_extra_khata_party_type"
    const val EXTRA_STOCK_LOW_ONLY = "ipk_extra_stock_low_only"
    const val EXTRA_DIARY_ENTRY_ID = "ipk_extra_diary_entry_id"

    fun parseRoute(
        tabName: String?,
        khataPartyType: String?,
        stockLowOnly: Boolean,
        diaryEntryId: Long
    ): NotificationRouteTarget? {
        if (tabName.isNullOrBlank()) return null
        val tab = VyaparTab.entries.firstOrNull { it.name.equals(tabName.trim(), ignoreCase = true) }
            ?: return null
        val khataIndex = when (khataPartyType?.trim()?.uppercase()) {
            CustomerParty.PARTY_TYPE_SUPPLIER -> 1
            CustomerParty.PARTY_TYPE_CUSTOMER -> 0
            else -> null
        }
        return NotificationRouteTarget(
            tab = tab,
            khataPartyTypeIndex = khataIndex,
            stockLowOnly = stockLowOnly,
            diaryEntryId = diaryEntryId.takeIf { it > 0L }
        )
    }

    fun fromIntent(intent: Intent?): NotificationRouteTarget? {
        if (intent == null) return null
        return parseRoute(
            tabName = intent.getStringExtra(EXTRA_NAV_TAB),
            khataPartyType = intent.getStringExtra(EXTRA_KHATA_PARTY_TYPE),
            stockLowOnly = intent.getBooleanExtra(EXTRA_STOCK_LOW_ONLY, false),
            diaryEntryId = intent.getLongExtra(EXTRA_DIARY_ENTRY_ID, 0L)
        )
    }

    fun buildLaunchIntent(context: Context, target: NotificationRouteTarget): Intent {
        val partyTypeExtra = when (target.khataPartyTypeIndex) {
            1 -> CustomerParty.PARTY_TYPE_SUPPLIER
            0 -> CustomerParty.PARTY_TYPE_CUSTOMER
            else -> null
        }
        val uriString = buildString {
            append("ipkbizpro://notification/")
            append(target.tab.name.lowercase())
            if (partyTypeExtra != null) append("?partyType=$partyTypeExtra")
            if (target.stockLowOnly) append("?lowStock=true")
            if (target.diaryEntryId != null) append("?diaryId=${target.diaryEntryId}")
        }
        return Intent(context.applicationContext, MainActivity::class.java).apply {
            action = ACTION_OPEN_TARGET
            data = Uri.parse(uriString)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_TAB, target.tab.name)
            if (partyTypeExtra != null) putExtra(EXTRA_KHATA_PARTY_TYPE, partyTypeExtra)
            putExtra(EXTRA_STOCK_LOW_ONLY, target.stockLowOnly)
            target.diaryEntryId?.let { putExtra(EXTRA_DIARY_ENTRY_ID, it) }
        }
    }
}

object AppNotificationHelper {
    private const val CHANNEL_ID = "israr_erp_alerts"
    private const val CHANNEL_NAME = "IPKbizpro Alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Low stock, overdue Khata, supplier payables, and cloud sync alerts"
                    }
                    nm.createNotificationChannel(channel)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyAlert(
        context: Context,
        id: Int,
        title: String,
        message: String,
        target: NotificationRouteTarget? = NotificationRouteTarget(tab = VyaparTab.DASHBOARD)
    ) {
        if (!hasNotificationPermission(context)) return
        try {
            ensureChannel(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)

            if (target != null) {
                val launchIntent = NotificationDeepLink.buildLaunchIntent(context, target)
                val pendingIntent = PendingIntent.getActivity(
                    context.applicationContext,
                    id,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.setContentIntent(pendingIntent)
            }

            nm.notify(id, builder.build())
        } catch (_: Exception) {
        }
    }

    fun notifyLowStockIfEnabled(context: Context, lowStockCount: Int, sampleName: String) {
        val cfg = ErpConfigManager.getConfig(context)
        if (!cfg.notifyLowStock || lowStockCount <= 0) return
        notifyAlert(
            context = context,
            id = 1001,
            title = "Low Stock Alert ($lowStockCount items)",
            message = "$sampleName and ${lowStockCount - 1} other items need restocking.",
            target = NotificationRouteTarget(tab = VyaparTab.STOCK, stockLowOnly = true)
        )
    }

    fun notifyFailedSyncIfEnabled(context: Context, failedCount: Int) {
        val cfg = ErpConfigManager.getConfig(context)
        if (!cfg.notifyFailedSync || failedCount <= 0) return
        notifyAlert(
            context = context,
            id = 1002,
            title = "Cloud Sync Attention Needed",
            message = "$failedCount record(s) failed to sync. Tap to open Sync & Backup.",
            target = NotificationRouteTarget(tab = VyaparTab.SYNC_BACKUP)
        )
    }

    fun notifyOverdueUdharIfEnabled(context: Context, partyCount: Int, totalDue: Double) {
        val cfg = ErpConfigManager.getConfig(context)
        if (!cfg.notifyOverdueUdhar || partyCount <= 0 || totalDue <= 0.0) return
        notifyAlert(
            context = context,
            id = 1003,
            title = "Pending Customer Udhar",
            message = "$partyCount customer(s) owe Rs ${totalDue.toLong()}. Tap to open Customers Khata.",
            target = NotificationRouteTarget(tab = VyaparTab.KHATA, khataPartyTypeIndex = 0)
        )
    }

    fun notifySupplierPayablesIfEnabled(context: Context, supplierCount: Int, totalPayable: Double) {
        val cfg = ErpConfigManager.getConfig(context)
        if (!cfg.notifySupplierPayables || supplierCount <= 0 || totalPayable <= 0.0) return
        notifyAlert(
            context = context,
            id = 1004,
            title = "Supplier Payables Reminder",
            message = "Rs ${totalPayable.toLong()} payable to $supplierCount supplier(s). Tap to open Suppliers Khata.",
            target = NotificationRouteTarget(tab = VyaparTab.KHATA, khataPartyTypeIndex = 1)
        )
    }
}
