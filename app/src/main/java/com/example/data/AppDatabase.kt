package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.BuildConfig
import java.io.File
import com.example.data.dao.VyaparDao
import com.example.data.entity.AuditLog
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CashBankTransaction
import com.example.data.entity.CustomerParty
import com.example.data.entity.DeletionTombstone
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.PurchaseInvoiceItem
import com.example.data.entity.PurchaseReturn
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.data.entity.SaleReturn
import com.example.data.entity.StaffRoleProfile
import com.example.data.entity.StockMovement
import com.example.data.entity.SyncConflict

@Database(
    entities = [
        BusinessProfile::class,
        BusinessSettings::class,
        ProductItem::class,
        CustomerParty::class,
        SaleInvoice::class,
        SaleInvoiceItem::class,
        KhataTransaction::class,
        BusinessExpense::class,
        SyncConflict::class,
        PurchaseInvoice::class,
        PurchaseInvoiceItem::class,
        SaleReturn::class,
        PurchaseReturn::class,
        StockMovement::class,
        CashBankAccount::class,
        CashBankTransaction::class,
        AuditLog::class,
        StaffRoleProfile::class,
        DiaryEntry::class,
        DeletionTombstone::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vyaparDao(): VyaparDao

    companion object {
        private const val DB_NAME = "vyapar_pos_khata.db"
        private const val DB_GUARD_PREFS = "ipk_db_upgrade_guard_prefs"
        private const val KEY_LAST_DB_APP_VERSION = "last_db_app_version"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Non-destructive v1 -> v2 safety bridge preserving existing user data
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE businesses ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE businesses ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE businesses ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE businesses ADD COLUMN deletedByDeviceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE items ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN businessSyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE items ADD COLUMN createdByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN createdByDeviceName TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE items ADD COLUMN createdByRole TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE items ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE items ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN deletedByDeviceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE customers ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN businessSyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE customers ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByDeviceName TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByRole TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE customers ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE customers ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN deletedByDeviceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE sales ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN businessSyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN customerSyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE sales ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sales ADD COLUMN createdByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN createdByDeviceName TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE sales ADD COLUMN createdByRole TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE sales ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sales ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN deletedByDeviceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE sale_items ADD COLUMN saleSyncId TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN businessSyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN partySyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN createdByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN createdByDeviceName TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN createdByRole TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN collectedByLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN deletedByDeviceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE expenses ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN businessSyncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE expenses ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE expenses ADD COLUMN createdByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN createdByDeviceName TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE expenses ADD COLUMN createdByRole TEXT NOT NULL DEFAULT 'Main Admin'")
                db.execSQL("ALTER TABLE expenses ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE expenses ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN deletedByDeviceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN deletedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE businesses ADD COLUMN revision INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE businesses ADD COLUMN createdByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN lastSyncError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE items ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE items ADD COLUMN revision INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE items ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN lastSyncError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE customers ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE customers ADD COLUMN revision INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN lastSyncError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE sales ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sales ADD COLUMN revision INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE sales ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN lastSyncError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN revision INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN lastSyncError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE expenses ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE expenses ADD COLUMN revision INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE expenses ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN lastSyncError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_conflicts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        entityType TEXT NOT NULL,
                        localEntityId INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        recordLabel TEXT NOT NULL,
                        localSummary TEXT NOT NULL,
                        cloudSummary TEXT NOT NULL,
                        cloudPayloadJson TEXT NOT NULL,
                        localUpdatedAt INTEGER NOT NULL,
                        cloudUpdatedAt INTEGER NOT NULL,
                        localRevision INTEGER NOT NULL,
                        cloudRevision INTEGER NOT NULL,
                        cloudUpdatedByDevice TEXT NOT NULL,
                        detectedAt INTEGER NOT NULL,
                        isResolved INTEGER NOT NULL DEFAULT 0,
                        resolutionChoice TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE businesses ADD COLUMN openingDate INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE businesses ADD COLUMN logoUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE items ADD COLUMN skuCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN supplierName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN supplierId INTEGER")
                db.execSQL("ALTER TABLE items ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE items ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE customers ADD COLUMN creditLimit REAL NOT NULL DEFAULT 0.0")

                db.execSQL("ALTER TABLE sales ADD COLUMN idempotencyKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN cogsMethod TEXT NOT NULL DEFAULT 'WEIGHTED_AVG'")

                db.execSQL("ALTER TABLE expenses ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'Cash'")
                db.execSQL("ALTER TABLE expenses ADD COLUMN referenceNote TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchases (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        invoiceNumber TEXT NOT NULL,
                        supplierId INTEGER,
                        supplierName TEXT NOT NULL,
                        subtotal REAL NOT NULL,
                        discountAmount REAL NOT NULL,
                        taxAmount REAL NOT NULL,
                        grandTotal REAL NOT NULL,
                        paymentStatus TEXT NOT NULL,
                        paidAmount REAL NOT NULL,
                        dueAmount REAL NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        idempotencyKey TEXT NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        supplierSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByDeviceName TEXT NOT NULL,
                        createdByRole TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL,
                        deletedByDeviceId TEXT NOT NULL,
                        deletedByDeviceName TEXT NOT NULL,
                        deletedByRole TEXT NOT NULL,
                        deletedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        purchaseId INTEGER NOT NULL,
                        productId INTEGER,
                        productName TEXT NOT NULL,
                        quantity INTEGER NOT NULL,
                        remainingQtyForFifo INTEGER NOT NULL,
                        purchasePrice REAL NOT NULL,
                        totalPrice REAL NOT NULL,
                        purchaseSyncId TEXT NOT NULL,
                        businessId INTEGER NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sale_returns (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        returnNumber TEXT NOT NULL,
                        originalSaleId INTEGER NOT NULL,
                        originalInvoiceNumber TEXT NOT NULL,
                        customerId INTEGER,
                        customerName TEXT NOT NULL,
                        refundAmount REAL NOT NULL,
                        refundMode TEXT NOT NULL,
                        reason TEXT NOT NULL,
                        itemsSummaryJson TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        originalSaleSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByDeviceName TEXT NOT NULL,
                        createdByRole TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_returns (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        returnNumber TEXT NOT NULL,
                        originalPurchaseId INTEGER NOT NULL,
                        originalInvoiceNumber TEXT NOT NULL,
                        supplierId INTEGER,
                        supplierName TEXT NOT NULL,
                        refundAmount REAL NOT NULL,
                        refundMode TEXT NOT NULL,
                        reason TEXT NOT NULL,
                        itemsSummaryJson TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        originalPurchaseSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByDeviceName TEXT NOT NULL,
                        createdByRole TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stock_movements (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productName TEXT NOT NULL,
                        movementType TEXT NOT NULL,
                        previousQty INTEGER NOT NULL,
                        addedQty INTEGER NOT NULL,
                        deductedQty INTEGER NOT NULL,
                        newQty INTEGER NOT NULL,
                        unitCost REAL NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        productSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByDeviceName TEXT NOT NULL,
                        createdByRole TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cash_bank_accounts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        accountName TEXT NOT NULL,
                        accountType TEXT NOT NULL,
                        bankName TEXT NOT NULL,
                        accountNumber TEXT NOT NULL,
                        openingBalance REAL NOT NULL,
                        currentBalance REAL NOT NULL,
                        isDefault INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cash_bank_transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        accountId INTEGER NOT NULL,
                        accountName TEXT NOT NULL,
                        txType TEXT NOT NULL,
                        amount REAL NOT NULL,
                        balanceAfter REAL NOT NULL,
                        isInternalTransfer INTEGER NOT NULL,
                        counterAccountId INTEGER,
                        referenceType TEXT NOT NULL,
                        referenceId INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        accountSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByDeviceName TEXT NOT NULL,
                        createdByRole TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS audit_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        actorName TEXT NOT NULL,
                        actorRole TEXT NOT NULL,
                        deviceId TEXT NOT NULL,
                        action TEXT NOT NULL,
                        recordType TEXT NOT NULL,
                        recordId INTEGER NOT NULL,
                        previousValue TEXT NOT NULL,
                        newValue TEXT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        lastSyncError TEXT NOT NULL,
                        retryCount INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS staff_roles (
                        roleName TEXT PRIMARY KEY NOT NULL,
                        canSell INTEGER NOT NULL,
                        canPurchase INTEGER NOT NULL,
                        canEditStock INTEGER NOT NULL,
                        canAdjustKhata INTEGER NOT NULL,
                        canEditExpense INTEGER NOT NULL,
                        canViewProfitReports INTEGER NOT NULL,
                        canManageSettings INTEGER NOT NULL,
                        canRecoverDeleted INTEGER NOT NULL,
                        canTransferBusinessStock INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS diary_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        businessId INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        category TEXT NOT NULL,
                        partyId INTEGER,
                        partyName TEXT NOT NULL,
                        amount REAL NOT NULL,
                        entryTimestamp INTEGER NOT NULL,
                        reminderTimestamp INTEGER,
                        isReminderEnabled INTEGER NOT NULL DEFAULT 0,
                        isCompleted INTEGER NOT NULL DEFAULT 0,
                        priority TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        syncId TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        revision INTEGER NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        createdByDeviceName TEXT NOT NULL,
                        createdByRole TEXT NOT NULL,
                        createdByUserId TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL DEFAULT 0,
                        deletedByDeviceName TEXT NOT NULL DEFAULT '',
                        deletedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN attachmentUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN attachmentUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE diary_entries ADD COLUMN attachmentUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sales ADD COLUMN attachmentUri TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE purchases ADD COLUMN attachmentUri TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val tables = listOf(
                    "businesses", "items", "customers", "sales",
                    "khata_transactions", "expenses", "diary_entries",
                    "purchases", "sale_returns", "purchase_returns",
                    "stock_movements", "cash_bank_accounts", "cash_bank_transactions", "audit_logs"
                )
                for (table in tables) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN createdByUserName TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN createdByGmail TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN createdByDeviceModel TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN deletedByUserName TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN deletedByGmail TEXT NOT NULL DEFAULT ''")
                    db.execSQL("ALTER TABLE $table ADD COLUMN deletedByDeviceModel TEXT NOT NULL DEFAULT ''")
                }
                db.execSQL("ALTER TABLE businesses ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE diary_entries ADD COLUMN deletedByDeviceId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE diary_entries ADD COLUMN deletedByRole TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN stockListName TEXT NOT NULL DEFAULT 'Main Stock'")
                db.execSQL("ALTER TABLE khata_transactions ADD COLUMN voiceNoteUri TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS deletion_tombstones (
                        syncId TEXT PRIMARY KEY NOT NULL,
                        entityType TEXT NOT NULL,
                        businessSyncId TEXT NOT NULL DEFAULT '',
                        deletedByDeviceId TEXT NOT NULL DEFAULT '',
                        deletedByUserId TEXT NOT NULL DEFAULT '',
                        deletedByName TEXT NOT NULL DEFAULT '',
                        deletedAt INTEGER NOT NULL DEFAULT 0,
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        expiresAt INTEGER NOT NULL DEFAULT 0,
                        syncStatus TEXT NOT NULL DEFAULT 'PENDING',
                        lastSyncError TEXT NOT NULL DEFAULT '',
                        retryCount INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private fun createPreUpgradeSafetyBackupIfNeeded(context: Context) {
            try {
                val appCtx = context.applicationContext
                val prefs = appCtx.getSharedPreferences(DB_GUARD_PREFS, Context.MODE_PRIVATE)
                val lastVersion = prefs.getInt(KEY_LAST_DB_APP_VERSION, 0)
                val currentVersion = BuildConfig.VERSION_CODE
                if (lastVersion == currentVersion) return

                val dbFile = appCtx.getDatabasePath(DB_NAME)
                if (dbFile.exists() && dbFile.length() > 0L) {
                    val backupDir = File(appCtx.filesDir, "migration_safety_backups").apply {
                        if (!exists()) mkdirs()
                    }
                    val tag = "pre_v${currentVersion}_${System.currentTimeMillis()}"
                    val destDb = File(backupDir, "${tag}_$DB_NAME")
                    dbFile.copyTo(destDb, overwrite = true)
                    listOf("-wal", "-shm").forEach { suffix ->
                        val aux = File("${dbFile.absolutePath}$suffix")
                        if (aux.exists() && aux.length() > 0L) {
                            aux.copyTo(File("${destDb.absolutePath}$suffix"), overwrite = true)
                        }
                    }
                    // Retain up to 3 most recent pre-upgrade safety snapshots to avoid unbounded storage use
                    val oldSnapshots = backupDir.listFiles { f -> f.name.endsWith("_$DB_NAME") }
                        ?.sortedByDescending { it.lastModified() }
                        .orEmpty()
                    if (oldSnapshots.size > 3) {
                        oldSnapshots.drop(3).forEach { oldFile ->
                            oldFile.delete()
                            File("${oldFile.absolutePath}-wal").delete()
                            File("${oldFile.absolutePath}-shm").delete()
                        }
                    }
                }
                prefs.edit().putInt(KEY_LAST_DB_APP_VERSION, currentVersion).apply()
            } catch (_: Exception) {
                // Best-effort safety snapshot; never block database opening
            }
        }

        private fun preUpgradeOpenHelperFactory(appCtx: Context): SupportSQLiteOpenHelper.Factory {
            val baseFactory = FrameworkSQLiteOpenHelperFactory()
            return SupportSQLiteOpenHelper.Factory { configuration ->
                val delegate = baseFactory.create(configuration)
                object : SupportSQLiteOpenHelper by delegate {
                    @Volatile
                    private var backupChecked = false

                    override val writableDatabase: SupportSQLiteDatabase
                        get() {
                            if (!backupChecked) {
                                backupChecked = true
                                createPreUpgradeSafetyBackupIfNeeded(appCtx)
                            }
                            return delegate.writableDatabase
                        }

                    override val readableDatabase: SupportSQLiteDatabase
                        get() {
                            if (!backupChecked) {
                                backupChecked = true
                                createPreUpgradeSafetyBackupIfNeeded(appCtx)
                            }
                            return delegate.readableDatabase
                        }
                }
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appCtx = context.applicationContext
                val instance = Room.databaseBuilder(
                    appCtx,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .openHelperFactory(preUpgradeOpenHelperFactory(appCtx))
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
