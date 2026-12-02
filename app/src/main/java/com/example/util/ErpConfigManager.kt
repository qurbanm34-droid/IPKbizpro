package com.example.util

import android.content.Context

data class ErpConfig(
    val language: String = LANG_EN,
    val allowNegativeStock: Boolean = false,
    val costingMethod: String = COST_WEIGHTED_AVG,
    val activeStaffRole: String = ROLE_OWNER,
    val notifyLowStock: Boolean = true,
    val notifyOverdueUdhar: Boolean = true,
    val notifySupplierPayables: Boolean = true,
    val notifyFailedSync: Boolean = true,
    val notifyBackupReminder: Boolean = true,
    val aiPdfPhotoEntryEnabled: Boolean = true
) {
    val isUrdu: Boolean get() = language == LANG_UR

    companion object {
        const val LANG_EN = "en"
        const val LANG_UR = "ur"
        const val COST_WEIGHTED_AVG = "WEIGHTED_AVG"
        const val COST_FIFO = "FIFO"

        const val ROLE_OWNER = "Owner"
        const val ROLE_MANAGER = "Manager"
        const val ROLE_SALESPERSON = "Salesperson"
        const val ROLE_STOCK_MANAGER = "Stock Manager"
        const val ROLE_ACCOUNTANT = "Accountant"
    }
}

object ErpConfigManager {
    private const val PREFS_NAME = "israr_erp_config_prefs"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_ALLOW_NEG_STOCK = "allow_negative_stock"
    private const val KEY_COSTING_METHOD = "costing_method"
    private const val KEY_ACTIVE_STAFF_ROLE = "active_staff_role"
    private const val KEY_NOTIFY_LOW_STOCK = "notify_low_stock"
    private const val KEY_NOTIFY_OVERDUE_UDHAR = "notify_overdue_udhar"
    private const val KEY_NOTIFY_SUPPLIER_PAYABLES = "notify_supplier_payables"
    private const val KEY_NOTIFY_FAILED_SYNC = "notify_failed_sync"
    private const val KEY_NOTIFY_BACKUP_REMINDER = "notify_backup_reminder"
    private const val KEY_AI_PDF_PHOTO_ENTRY_ENABLED = "ai_pdf_photo_entry_enabled"

    fun getConfig(context: Context): ErpConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ErpConfig(
            language = prefs.getString(KEY_LANGUAGE, ErpConfig.LANG_EN) ?: ErpConfig.LANG_EN,
            allowNegativeStock = prefs.getBoolean(KEY_ALLOW_NEG_STOCK, false),
            costingMethod = prefs.getString(KEY_COSTING_METHOD, ErpConfig.COST_WEIGHTED_AVG) ?: ErpConfig.COST_WEIGHTED_AVG,
            activeStaffRole = prefs.getString(KEY_ACTIVE_STAFF_ROLE, ErpConfig.ROLE_OWNER) ?: ErpConfig.ROLE_OWNER,
            notifyLowStock = prefs.getBoolean(KEY_NOTIFY_LOW_STOCK, true),
            notifyOverdueUdhar = prefs.getBoolean(KEY_NOTIFY_OVERDUE_UDHAR, true),
            notifySupplierPayables = prefs.getBoolean(KEY_NOTIFY_SUPPLIER_PAYABLES, true),
            notifyFailedSync = prefs.getBoolean(KEY_NOTIFY_FAILED_SYNC, true),
            notifyBackupReminder = prefs.getBoolean(KEY_NOTIFY_BACKUP_REMINDER, true),
            aiPdfPhotoEntryEnabled = prefs.getBoolean(KEY_AI_PDF_PHOTO_ENTRY_ENABLED, true)
        )
    }

    fun saveConfig(context: Context, config: ErpConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_LANGUAGE, config.language)
            .putBoolean(KEY_ALLOW_NEG_STOCK, config.allowNegativeStock)
            .putString(KEY_COSTING_METHOD, config.costingMethod)
            .putString(KEY_ACTIVE_STAFF_ROLE, config.activeStaffRole)
            .putBoolean(KEY_NOTIFY_LOW_STOCK, config.notifyLowStock)
            .putBoolean(KEY_NOTIFY_OVERDUE_UDHAR, config.notifyOverdueUdhar)
            .putBoolean(KEY_NOTIFY_SUPPLIER_PAYABLES, config.notifySupplierPayables)
            .putBoolean(KEY_NOTIFY_FAILED_SYNC, config.notifyFailedSync)
            .putBoolean(KEY_NOTIFY_BACKUP_REMINDER, config.notifyBackupReminder)
            .putBoolean(KEY_AI_PDF_PHOTO_ENTRY_ENABLED, config.aiPdfPhotoEntryEnabled)
            .apply()
    }
}
