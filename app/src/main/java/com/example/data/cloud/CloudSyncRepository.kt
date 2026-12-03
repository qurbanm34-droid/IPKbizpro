package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.BackupContent
import com.example.data.BackupManager
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.LinkedDeviceInfo
import com.example.data.PairingRequest
import com.example.data.VyaparRepository
import com.example.data.entity.DeletionTombstone
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.net.SocketTimeoutException
import java.util.UUID

class CloudSyncRepository(
    private val context: Context,
    private val localRepository: VyaparRepository
) {
    companion object {
        private const val TAG = "CloudSyncRepo"

        fun normalizePhoneKey(rawPhone: String): String {
            var digits = rawPhone.filter { it.isDigit() }
            if (digits.startsWith("92") && digits.length == 12) {
                digits = "0" + digits.substring(2)
            }
            if (digits.startsWith("0092") && digits.length >= 13) {
                digits = "0" + digits.substring(4)
            }
            val safe = digits.takeIf { it.isNotBlank() } ?: sanitizeFirestoreId(rawPhone, "ph")
            return sanitizeFirestoreId("ph_$safe", "ph")
        }

        /**
         * Ensures Cloud Vault & Escrow Vault JSON snapshots strictly fit under Firestore's
         * 950,000-byte security rule cap without failing on multi-byte (Urdu/Arabic) text.
         * Full historical ledgers remain 100% synced in individual Firestore collections.
         */
        fun generateCompactedVaultBackupJson(
            content: BackupContent,
            maxUtf8Bytes: Int = 850_000
        ): String {
            val tombIds = content.deletionTombstones.map { it.syncId }.toSet()
            val sanitizedContent = if (tombIds.isEmpty()) {
                content
            } else {
                val allowedSales = content.sales.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds }
                val allowedSaleIds = allowedSales.map { it.id }.toSet()
                val allowedPurchases = content.purchases.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds }
                val allowedPurIds = allowedPurchases.map { it.id }.toSet()
                content.copy(
                    businessProfile = content.businessProfile?.takeIf { it.syncId !in tombIds },
                    allBusinesses = content.allBusinesses.filter { it.syncId !in tombIds },
                    products = content.products.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    parties = content.parties.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    sales = allowedSales,
                    saleItems = content.saleItems.filter { it.saleId in allowedSaleIds },
                    transactions = content.transactions.filter {
                        it.syncId !in tombIds && it.businessSyncId !in tombIds && it.partySyncId !in tombIds
                    },
                    expenses = content.expenses.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    diaryEntries = content.diaryEntries.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    purchases = allowedPurchases,
                    purchaseItems = content.purchaseItems.filter { it.purchaseId in allowedPurIds },
                    saleReturns = content.saleReturns.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    purchaseReturns = content.purchaseReturns.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    stockMovements = content.stockMovements.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    cashBankAccounts = content.cashBankAccounts.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds },
                    cashBankTransactions = content.cashBankTransactions.filter { it.syncId !in tombIds && it.businessSyncId !in tombIds }
                )
            }
            val fullJson = BackupManager.generateBackupJson(sanitizedContent)
            if (fullJson.toByteArray(Charsets.UTF_8).size <= maxUtf8Bytes) {
                return fullJson
            }

            // Stage 1: Trim verbose audit stock movements & oldest cash-bank history
            val stage1 = sanitizedContent.copy(
                stockMovements = sanitizedContent.stockMovements.takeLast(150),
                cashBankTransactions = sanitizedContent.cashBankTransactions.takeLast(250)
            )
            val s1Json = BackupManager.generateBackupJson(stage1)
            if (s1Json.toByteArray(Charsets.UTF_8).size <= maxUtf8Bytes) {
                return s1Json
            }

            // Stage 2: Trim secondary logs while keeping all parties, products, businesses & recent invoices
            val recentSales2 = sanitizedContent.sales.takeLast(300)
            val recentSaleIds2 = recentSales2.map { it.id }.toSet()
            val recentPurchases2 = sanitizedContent.purchases.takeLast(200)
            val recentPurchaseIds2 = recentPurchases2.map { it.id }.toSet()
            val stage2 = stage1.copy(
                stockMovements = emptyList(),
                cashBankTransactions = sanitizedContent.cashBankTransactions.takeLast(120),
                diaryEntries = sanitizedContent.diaryEntries.takeLast(120),
                expenses = sanitizedContent.expenses.takeLast(250),
                sales = recentSales2,
                saleItems = sanitizedContent.saleItems.filter { it.saleId in recentSaleIds2 },
                purchases = recentPurchases2,
                purchaseItems = sanitizedContent.purchaseItems.filter { it.purchaseId in recentPurchaseIds2 },
                transactions = sanitizedContent.transactions.takeLast(400)
            )
            val s2Json = BackupManager.generateBackupJson(stage2)
            if (s2Json.toByteArray(Charsets.UTF_8).size <= maxUtf8Bytes) {
                return s2Json
            }

            // Stage 3: Ultra-compact core snapshot preserving 100% of businesses, products, parties & accounts
            val recentSales3 = sanitizedContent.sales.takeLast(100)
            val recentSaleIds3 = recentSales3.map { it.id }.toSet()
            val stage3 = stage2.copy(
                purchases = sanitizedContent.purchases.takeLast(60),
                purchaseItems = emptyList(),
                saleReturns = sanitizedContent.saleReturns.takeLast(50),
                purchaseReturns = sanitizedContent.purchaseReturns.takeLast(50),
                expenses = sanitizedContent.expenses.takeLast(100),
                diaryEntries = sanitizedContent.diaryEntries.takeLast(50),
                cashBankTransactions = emptyList(),
                sales = recentSales3,
                saleItems = sanitizedContent.saleItems.filter { it.saleId in recentSaleIds3 },
                transactions = sanitizedContent.transactions.takeLast(120)
            )
            val s3Json = BackupManager.generateBackupJson(stage3)
            if (s3Json.toByteArray(Charsets.UTF_8).size <= maxUtf8Bytes) {
                return s3Json
            }

            // Stage 4: Core businesses, parties & products trimmed progressively so snapshot NEVER hits Firestore 1MB cap
            var stage4 = stage3.copy(
                sales = emptyList(),
                saleItems = emptyList(),
                purchases = emptyList(),
                saleReturns = emptyList(),
                purchaseReturns = emptyList(),
                expenses = emptyList(),
                diaryEntries = emptyList(),
                transactions = sanitizedContent.transactions.takeLast(50)
            )
            var s4Json = BackupManager.generateBackupJson(stage4)
            if (s4Json.toByteArray(Charsets.UTF_8).size <= maxUtf8Bytes) {
                return s4Json
            }

            var limit = minOf(maxOf(sanitizedContent.products.size, sanitizedContent.parties.size), 400).coerceAtLeast(1)
            while (limit >= 10) {
                s4Json = BackupManager.generateBackupJson(
                    stage4.copy(
                        transactions = emptyList(),
                        products = sanitizedContent.products.take(limit),
                        parties = sanitizedContent.parties.take(limit),
                        cashBankAccounts = sanitizedContent.cashBankAccounts.take(minOf(limit, 50))
                    )
                )
                if (s4Json.toByteArray(Charsets.UTF_8).size <= maxUtf8Bytes) {
                    return s4Json
                }
                limit /= 2
            }

            return BackupManager.generateBackupJson(
                stage4.copy(
                    transactions = emptyList(),
                    products = emptyList(),
                    parties = emptyList(),
                    cashBankAccounts = emptyList()
                )
            )
        }
    }

    private val firestore: FirebaseFirestore by lazy {
        val dbId = context.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(dbId)
        try {
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(50L * 1024L * 1024L)
                        .build()
                )
                .build()
            db.firestoreSettings = settings
        } catch (_: Exception) {
            // Already initialized in this process
        }
        db
    }

    private val syncPrefs = context.getSharedPreferences("ipk_sync_meta_prefs", Context.MODE_PRIVATE)

    private val _syncState = MutableStateFlow(CloudSyncState.LOCAL_ONLY)
    val syncState: StateFlow<CloudSyncState> = _syncState.asStateFlow()

    private val _lastSyncTimestamp = MutableStateFlow(syncPrefs.getLong("last_sync_ts", 0L))
    val lastSyncTimestamp: StateFlow<Long> = _lastSyncTimestamp.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private var cachedWorkspace: CloudWorkspace? = null
    private var cachedWorkspaceId: String = ""
    private val workspaceCache = java.util.concurrent.ConcurrentHashMap<String, CloudWorkspace>()
    @Volatile
    private var serverVerifiedWorkspaceId: String = ""

    private fun cacheWorkspace(wsId: String, ws: CloudWorkspace) {
        cachedWorkspace = ws
        cachedWorkspaceId = wsId
        workspaceCache[wsId] = ws
    }

    private fun getCachedWorkspaceFor(wsId: String): CloudWorkspace? {
        return workspaceCache[wsId] ?: cachedWorkspace.takeIf { cachedWorkspaceId == wsId }
    }

    private val activeListeners = mutableListOf<ListenerRegistration>()
    private var realtimeHandshakeWatchdogJob: Job? = null

    private fun cancelHandshakeWatchdog() {
        realtimeHandshakeWatchdogJob?.cancel()
        realtimeHandshakeWatchdogJob = null
    }

    private fun recordLastSyncSuccess() {
        cancelHandshakeWatchdog()
        val now = System.currentTimeMillis()
        _lastSyncTimestamp.value = now
        syncPrefs.edit().putLong("last_sync_ts", now).apply()
    }

    fun clearSyncError() {
        cancelHandshakeWatchdog()
        _syncError.value = null
        if (_syncState.value == CloudSyncState.FAILED) {
            _syncState.value = CloudSyncState.SYNCING
        }
    }

    fun markOffline() {
        cancelHandshakeWatchdog()
        _syncState.value = CloudSyncState.OFFLINE
        _syncError.value = null
    }

    fun markLocalOnly() {
        cancelHandshakeWatchdog()
        serverVerifiedWorkspaceId = ""
        _syncState.value = CloudSyncState.LOCAL_ONLY
        _syncError.value = null
    }

    fun markSyncedIfClean() {
        cancelHandshakeWatchdog()
        _syncState.value = CloudSyncState.SYNCED
        _syncError.value = null
    }

    fun reportSyncFailure(message: String) {
        cancelHandshakeWatchdog()
        _syncState.value = CloudSyncState.FAILED
        _syncError.value = message
    }

    fun clearStaleCache() {
        cachedWorkspace = null
        cachedWorkspaceId = ""
        serverVerifiedWorkspaceId = ""
        _syncError.value = null
        syncPrefs.edit().remove("vault_backup_hash").apply()
    }

    fun isWorkspaceVerifiedOnServer(workspaceId: String): Boolean {
        return workspaceId.isNotBlank() && serverVerifiedWorkspaceId == workspaceId
    }

    private suspend fun ensureFirestoreNetworkEnabled() {
        try {
            withTimeoutOrNull(1_500L) {
                firestore.enableNetwork().await()
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Wraps a Firestore/network operation with a strict timeout using `withTimeoutOrNull`
     * so timeouts raise [SocketTimeoutException] instead of `TimeoutCancellationException`,
     * preventing coroutine cancellation leakage and guaranteeing fallback/cleanup executes.
     */
    private suspend fun <T> withNetworkTimeout(
        timeoutMs: Long = 9_000L,
        block: suspend () -> T
    ): T {
        return withTimeoutOrNull(timeoutMs) {
            block()
        } ?: throw SocketTimeoutException("Network request timed out after ${timeoutMs}ms")
    }

    private suspend fun <T> retryTransientOp(
        maxAttempts: Int = 2,
        initialDelayMs: Long = 350L,
        attemptTimeoutMs: Long = 5_500L,
        totalTimeoutMs: Long = 9_500L,
        block: suspend () -> T
    ): T {
        return withNetworkTimeout(totalTimeoutMs) {
            var attempt = 0
            var delayMs = initialDelayMs
            while (true) {
                try {
                    return@withNetworkTimeout withNetworkTimeout(attemptTimeoutMs) { block() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    attempt++
                    if (attempt >= maxAttempts || !CloudSyncErrorClassifier.isRetryableException(e)) {
                        throw e
                    }
                    delay(delayMs)
                    delayMs = (delayMs * 2L).coerceAtMost(1_500L)
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("Unreachable")
        }
    }

    fun hasActiveListeners(): Boolean = activeListeners.isNotEmpty()

    fun stopAllListeners() {
        cancelHandshakeWatchdog()
        activeListeners.forEach { reg ->
            try {
                reg.remove()
            } catch (_: Exception) {
            }
        }
        activeListeners.clear()
    }

    // =========================================================================
    // WORKSPACE BOOTSTRAP (ADMIN) & PHONE DIRECTORY
    // =========================================================================

    suspend fun ensureAdminWorkspace(
        user: FirebaseUser,
        phone: String,
        ownerName: String,
        businessName: String,
        deviceId: String,
        deviceName: String
    ): Result<String> {
        return try {
            ensureFirestoreNetworkEnabled()
            withNetworkTimeout(18_000L) {
                user.email?.takeIf { it.isNotBlank() }?.let { email ->
                    DeviceRegistrationManager.setRegisteredGmail(context, email)
                    DeviceRegistrationManager.setOriginalAdminGmail(context, email)
                }
                val currentAuth = DeviceRegistrationManager.getAuthInfo(context)
                val isCurrentlySecondary = (currentAuth.deviceRole == DeviceAuthInfo.ROLE_SECONDARY)
                fun persistOwnWs(id: String) {
                    if (isCurrentlySecondary) {
                        DeviceRegistrationManager.setOwnWorkspaceId(context, id)
                    } else {
                        DeviceRegistrationManager.setWorkspaceId(context, id)
                    }
                }
                val existingWsId = currentAuth.ownWorkspaceId.ifBlank {
                    if (currentAuth.isPrimaryAdmin) currentAuth.workspaceId else ""
                }
                if (existingWsId.isNotBlank()) {
                    var serverReadSucceeded = false
                    val snap = try {
                        withNetworkTimeout(5_500L) {
                            firestore.collection("workspaces").document(existingWsId).get(Source.SERVER).await()
                        }.also { serverReadSucceeded = true }
                    } catch (_: Exception) {
                        null
                    }
                    if (snap != null && snap.exists()) {
                        val snapOwnerUid = snap.getString("ownerUid") ?: ""
                        val snapOwnerEmail = snap.getString("ownerEmail") ?: ""
                        if (snapOwnerUid == user.uid) {
                            val ws = snap.toObject(CloudWorkspace::class.java)
                            if (ws != null) {
                                cacheWorkspace(existingWsId, ws)
                                serverVerifiedWorkspaceId = existingWsId
                                persistOwnWs(existingWsId)
                                withTimeoutOrNull(4_000L) {
                                    try {
                                        upsertPhoneDirectory(phone, existingWsId, user.uid, businessName, ownerName)
                                        upsertCurrentDeviceDoc(
                                            wsId = existingWsId,
                                            ws = ws,
                                            user = user,
                                            deviceId = deviceId,
                                            deviceName = deviceName,
                                            deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
                                            permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
                                            phone = phone
                                        )
                                    } catch (_: Exception) {
                                    }
                                }
                                _syncError.value = null
                                return@withNetworkTimeout Result.success(existingWsId)
                            }
                        } else if (!isCurrentlySecondary && !user.email.isNullOrBlank() && snapOwnerEmail.equals(user.email, ignoreCase = true)) {
                            val recoveredId = withTimeoutOrNull(5_000L) {
                                findWorkspaceForRecovery(user, phone).getOrNull()
                            }
                            if (!recoveredId.isNullOrBlank()) {
                                serverVerifiedWorkspaceId = recoveredId
                                return@withNetworkTimeout Result.success(recoveredId)
                            }
                        }
                    } else if (!serverReadSucceeded) {
                        // SDK server read stalled (e.g. cold gRPC / congested cache queue): verify directly via Firestore REST
                        val restOwnerRes = FirestoreInviteRestHelper.getWorkspaceOwnerUidViaRest(context, user, existingWsId)
                        val restOwnerUid = restOwnerRes.getOrNull()
                        if (restOwnerUid == user.uid) {
                            serverVerifiedWorkspaceId = existingWsId
                            cachedWorkspaceId = existingWsId
                            persistOwnWs(existingWsId)
                            _syncError.value = null
                            return@withNetworkTimeout Result.success(existingWsId)
                        }
                    }
                }

                // Check if this UID already owns a workspace via scoped memberUids query (best-effort with tight timeout)
                val existingQuery = withTimeoutOrNull(5_000L) {
                    try {
                        firestore.collection("workspaces")
                            .whereArrayContains("memberUids", user.uid)
                            .get(Source.SERVER)
                            .await()
                    } catch (_: Exception) {
                        null
                    }
                }
                val ownedDoc = existingQuery?.documents?.firstOrNull {
                    it.getString("ownerUid") == user.uid &&
                        (!isCurrentlySecondary || it.id != currentAuth.workspaceId)
                }
                if (ownedDoc != null) {
                    val wsId = ownedDoc.id
                    val ws = ownedDoc.toObject(CloudWorkspace::class.java)
                    if (ws != null) {
                        cacheWorkspace(wsId, ws)
                        serverVerifiedWorkspaceId = wsId
                        persistOwnWs(wsId)
                        withTimeoutOrNull(4_000L) {
                            try {
                                upsertPhoneDirectory(phone.ifBlank { ws.ownerPhone }, wsId, user.uid, businessName.ifBlank { ws.businessName }, ownerName.ifBlank { ws.ownerName })
                                upsertCurrentDeviceDoc(
                                    wsId = wsId,
                                    ws = ws,
                                    user = user,
                                    deviceId = deviceId,
                                    deviceName = deviceName,
                                    deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
                                    permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
                                    phone = phone.ifBlank { ws.ownerPhone }
                                )
                            } catch (_: Exception) {
                            }
                        }
                        _syncError.value = null
                        return@withNetworkTimeout Result.success(wsId)
                    }
                }

                // Also check by verified ownerEmail before creating a new workspace (reinstall protection)
                val normalizedEmail = (user.email ?: "").trim().lowercase()
                if (!isCurrentlySecondary && normalizedEmail.isNotBlank() && existingWsId.isBlank()) {
                    val recoveredId = withTimeoutOrNull(4_500L) {
                        findWorkspaceForRecovery(user, phone).getOrNull()
                    }
                    if (!recoveredId.isNullOrBlank()) {
                        serverVerifiedWorkspaceId = recoveredId
                        return@withNetworkTimeout Result.success(recoveredId)
                    }
                }

                // Create brand new workspace on server (SDK first, direct REST fallback if SDK queue is congested)
                val newWsId = sanitizeFirestoreId("ws_" + UUID.randomUUID().toString().replace("-", "").take(16), "ws")
                val safeOwnerName = ownerName.trim().ifBlank { user.displayName?.takeIf { it.isNotBlank() } ?: "Owner" }.take(120)
                val safeBusinessName = businessName.trim().ifBlank { "My Business" }.take(150)
                val safeAdminDevId = sanitizeFirestoreId(deviceId, "dev")
                val memberUids = listOf(user.uid)
                val memberRoles = mapOf(user.uid to DeviceAuthInfo.PERMISSION_ADMIN)
                val wsData = mutableMapOf<String, Any>(
                    "ownerUid" to user.uid,
                    "ownerEmail" to (user.email ?: "").trim().lowercase().take(200),
                    "ownerPhone" to phone.trim().take(40),
                    "ownerName" to safeOwnerName,
                    "adminDeviceId" to safeAdminDevId,
                    "businessName" to safeBusinessName,
                    "memberUids" to memberUids,
                    "memberRoles" to memberRoles,
                    "minRequiredVersionCode" to BuildConfig.VERSION_CODE,
                    "latestVersionCode" to BuildConfig.VERSION_CODE,
                    "latestVersionName" to BuildConfig.VERSION_NAME.take(40),
                    "forceUpdate" to true,
                    "updateMessage" to "برائے مہربانی ایپ کا تازہ ترین ورژن انسٹال کریں۔",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    withNetworkTimeout(5_500L) {
                        firestore.collection("workspaces").document(newWsId).set(wsData).await()
                    }
                } catch (sdkErr: Exception) {
                    if (sdkErr is CancellationException) throw sdkErr
                    Log.w(TAG, "ensureAdminWorkspace SDK set stalled/failed (${sdkErr.message}), falling back to Firestore REST")
                    val restCreate = FirestoreInviteRestHelper.createWorkspaceViaRest(
                        context = context,
                        user = user,
                        workspaceId = newWsId,
                        phone = phone,
                        ownerName = safeOwnerName,
                        businessName = safeBusinessName,
                        deviceId = safeAdminDevId
                    )
                    if (restCreate.isFailure) {
                        throw restCreate.exceptionOrNull() ?: sdkErr
                    }
                }

                val createdWs = CloudWorkspace(
                    ownerUid = user.uid,
                    ownerEmail = user.email ?: "",
                    ownerPhone = phone.trim(),
                    ownerName = safeOwnerName,
                    adminDeviceId = safeAdminDevId,
                    businessName = safeBusinessName,
                    memberUids = memberUids,
                    memberRoles = memberRoles,
                    minRequiredVersionCode = BuildConfig.VERSION_CODE,
                    latestVersionCode = BuildConfig.VERSION_CODE,
                    latestVersionName = BuildConfig.VERSION_NAME,
                    forceUpdate = true,
                    updateMessage = "برائے مہربانی ایپ کا تازہ ترین ورژن انسٹال کریں۔"
                )
                cacheWorkspace(newWsId, createdWs)
                serverVerifiedWorkspaceId = newWsId
                persistOwnWs(newWsId)

                withTimeoutOrNull(4_000L) {
                    try {
                        upsertPhoneDirectory(phone, newWsId, user.uid, safeBusinessName, safeOwnerName)
                        upsertCurrentDeviceDoc(
                            wsId = newWsId,
                            ws = createdWs,
                            user = user,
                            deviceId = deviceId,
                            deviceName = deviceName,
                            deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
                            permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
                            phone = phone
                        )
                    } catch (_: Exception) {
                    }
                }
                _syncError.value = null
                Result.success(newWsId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "ensureAdminWorkspace failed", e)
            val classified = CloudSyncErrorClassifier.classify(e)
            _syncState.value = if (classified.isOfflineOrTransient) CloudSyncState.OFFLINE else CloudSyncState.FAILED
            _syncError.value = classified.userFriendlyMessage
            Result.failure(e)
        }
    }

    private suspend fun upsertPhoneDirectory(
        phone: String,
        workspaceId: String,
        ownerUid: String,
        businessName: String,
        ownerName: String
    ) {
        if (phone.filter { it.isDigit() }.length < 7) return
        val phoneKey = normalizePhoneKey(phone)
        val docRef = firestore.collection("phone_directory").document(phoneKey)
        val existing = try {
            docRef.get().await()
        } catch (_: Exception) {
            null
        }
        val payload = mutableMapOf<String, Any>(
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "ownerUid" to ownerUid,
            "businessName" to businessName.ifBlank { "IPK Bizpro Store" }.take(150),
            "ownerName" to ownerName.take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existing == null || !existing.exists()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(payload).await()
        } else if (existing.getString("ownerUid") == ownerUid) {
            docRef.update(payload).await()
        }
    }

    suspend fun lookupWorkspaceByPhone(phone: String): Result<CloudPhoneDirectoryEntry> {
        return try {
            val phoneKey = normalizePhoneKey(phone)
            val snap = firestore.collection("phone_directory").document(phoneKey).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Is mobile number par koi active cloud business nahi mila."))
            }
            val entry = snap.toObject(CloudPhoneDirectoryEntry::class.java)
                ?: return Result.failure(IllegalStateException("Invalid workspace directory entry."))
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class AccountLookupOutcome(
        val exists: Boolean,
        val serverChecked: Boolean,
        val businessName: String = "",
        val ownerName: String = "",
        val workspaceId: String = "",
        val matchedBy: String = ""
    )

    suspend fun checkDuplicateAccountOnline(
        email: String,
        phone: String,
        user: FirebaseUser? = try { Firebase.auth.currentUser } catch (_: Exception) { null }
    ): AccountLookupOutcome {
        if (user == null) {
            return AccountLookupOutcome(exists = false, serverChecked = false)
        }
        return try {
            ensureFirestoreNetworkEnabled()
            var serverChecked = false
            val cleanPhoneDigits = phone.filter { it.isDigit() }
            if (cleanPhoneDigits.length >= 7) {
                val phoneKey = normalizePhoneKey(phone)
                val phoneSnap = try {
                    withNetworkTimeout(4_500L) {
                        firestore.collection("phone_directory").document(phoneKey).get(Source.SERVER).await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (phoneSnap != null) {
                    serverChecked = true
                    if (phoneSnap.exists()) {
                        return AccountLookupOutcome(
                            exists = true,
                            serverChecked = true,
                            businessName = phoneSnap.getString("businessName").orEmpty(),
                            ownerName = phoneSnap.getString("ownerName").orEmpty(),
                            workspaceId = phoneSnap.getString("workspaceId").orEmpty(),
                            matchedBy = "MOBILE"
                        )
                    }
                }
            }
            val normEmail = com.example.util.AccountLookupValidator.normalizeEmail(email)
            if (normEmail.isNotBlank() && normEmail.equals(user.email, ignoreCase = true)) {
                val wsQuery = try {
                    withNetworkTimeout(4_500L) {
                        firestore.collection("workspaces")
                            .whereEqualTo("ownerEmail", normEmail)
                            .get(Source.SERVER)
                            .await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (wsQuery != null) {
                    serverChecked = true
                    val doc = wsQuery.documents.firstOrNull()
                    if (doc != null && doc.exists()) {
                        return AccountLookupOutcome(
                            exists = true,
                            serverChecked = true,
                            businessName = doc.getString("businessName").orEmpty(),
                            ownerName = doc.getString("ownerName").orEmpty(),
                            workspaceId = doc.id,
                            matchedBy = "EMAIL"
                        )
                    }
                }
                val vaultKey = com.example.util.EscrowVaultHelper.deriveVaultKey(normEmail)
                val vaultSnap = try {
                    withNetworkTimeout(4_000L) {
                        firestore.collection("recovery_vault").document(vaultKey).get(Source.SERVER).await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (vaultSnap != null) {
                    serverChecked = true
                    if (vaultSnap.exists()) {
                        return AccountLookupOutcome(
                            exists = true,
                            serverChecked = true,
                            businessName = vaultSnap.getString("businessName").orEmpty(),
                            workspaceId = vaultSnap.getString("workspaceId").orEmpty(),
                            matchedBy = "EMAIL"
                        )
                    }
                }
            }
            AccountLookupOutcome(exists = false, serverChecked = serverChecked)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            AccountLookupOutcome(exists = false, serverChecked = false)
        }
    }

    suspend fun checkMobileRegisteredOnline(
        phone: String,
        user: FirebaseUser? = try { Firebase.auth.currentUser } catch (_: Exception) { null }
    ): AccountLookupOutcome {
        val cleanDigits = phone.filter { it.isDigit() }
        if (user == null || cleanDigits.length < 7) {
            return AccountLookupOutcome(exists = false, serverChecked = false)
        }
        return try {
            ensureFirestoreNetworkEnabled()
            val phoneKey = normalizePhoneKey(phone)
            val snap = withNetworkTimeout(4_500L) {
                firestore.collection("phone_directory").document(phoneKey).get(Source.SERVER).await()
            }
            if (snap.exists()) {
                AccountLookupOutcome(
                    exists = true,
                    serverChecked = true,
                    businessName = snap.getString("businessName").orEmpty(),
                    ownerName = snap.getString("ownerName").orEmpty(),
                    workspaceId = snap.getString("workspaceId").orEmpty(),
                    matchedBy = "MOBILE"
                )
            } else {
                AccountLookupOutcome(exists = false, serverChecked = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            AccountLookupOutcome(exists = false, serverChecked = false)
        }
    }

    private suspend fun upsertCurrentDeviceDoc(
        wsId: String,
        ws: CloudWorkspace,
        user: FirebaseUser,
        deviceId: String,
        deviceName: String,
        deviceRole: String,
        permissionMode: String,
        phone: String
    ) {
        val cleanDevId = sanitizeFirestoreId(deviceId, "dev")
        val docRef = firestore.collection("workspaces").document(wsId)
            .collection("devices").document(cleanDevId)
        val snap = try {
            docRef.get().await()
        } catch (_: Exception) {
            null
        }
        val auth = DeviceRegistrationManager.getAuthInfo(context)
        val effectiveUser = auth.effectiveUserName.take(120)
        val effectiveGmail = (user.email ?: auth.registeredGmail).trim().take(200)
        val now = System.currentTimeMillis()
        if (snap == null || !snap.exists()) {
            val createMap = mapOf(
                "deviceId" to cleanDevId,
                "deviceName" to deviceName.ifBlank { "Android Mobile" }.take(120),
                "deviceRole" to deviceRole,
                "permissionMode" to permissionMode,
                "phoneNumber" to phone.take(40),
                "model" to DeviceRegistrationManager.getDeviceHardwareModel().take(120),
                "userName" to effectiveUser,
                "userGmail" to effectiveGmail,
                "ownerUid" to user.uid,
                "active" to true,
                "canRestoreDeleted" to (ws.ownerUid == user.uid),
                "canPermanentDelete" to (ws.ownerUid == user.uid),
                "linkedAtMillis" to now,
                "lastActiveAtMillis" to now,
                "adminUid" to ws.ownerUid,
                "memberUids" to ws.memberUids.ifEmpty { listOf(ws.ownerUid, user.uid).distinct() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(createMap).await()
        } else {
            val updateMap = if (ws.ownerUid == user.uid) {
                mapOf(
                    "deviceName" to deviceName.ifBlank { "Android Mobile" }.take(120),
                    "model" to DeviceRegistrationManager.getDeviceHardwareModel().take(120),
                    "userName" to effectiveUser,
                    "userGmail" to effectiveGmail,
                    "canRestoreDeleted" to true,
                    "canPermanentDelete" to true,
                    "lastActiveAtMillis" to now,
                    "memberUids" to ws.memberUids.ifEmpty { listOf(ws.ownerUid) },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "deviceName" to deviceName.ifBlank { "Counter Phone" }.take(120),
                    "model" to DeviceRegistrationManager.getDeviceHardwareModel().take(120),
                    "userName" to effectiveUser,
                    "userGmail" to effectiveGmail,
                    "lastActiveAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            docRef.update(updateMap).await()
        }
    }

    suspend fun findWorkspaceForRecovery(user: FirebaseUser, phone: String): Result<String?> {
        return try {
            val normalizedEmail = (user.email ?: "").trim().lowercase()
            var targetDoc: DocumentSnapshot? = null

            // 1. Direct lookup by verified owner Gmail (handles reinstalls & new Firebase UID!)
            if (normalizedEmail.isNotBlank()) {
                val byEmail = try {
                    firestore.collection("workspaces")
                        .whereEqualTo("ownerEmail", normalizedEmail)
                        .get()
                        .await()
                } catch (_: Exception) {
                    null
                }
                targetDoc = byEmail?.documents?.firstOrNull()
            }

            // 2. Fallback lookup by phone_directory
            if (targetDoc == null && phone.filter { it.isDigit() }.length >= 7) {
                val dir = lookupWorkspaceByPhone(phone).getOrNull()
                if (dir != null && dir.workspaceId.isNotBlank()) {
                    val wsSnap = try {
                        firestore.collection("workspaces").document(dir.workspaceId).get().await()
                    } catch (_: Exception) {
                        null
                    }
                    if (wsSnap != null && wsSnap.exists()) {
                        targetDoc = wsSnap
                    }
                }
            }

            // 3. Fallback lookup by current memberUids
            if (targetDoc == null) {
                val byMember = try {
                    firestore.collection("workspaces")
                        .whereArrayContains("memberUids", user.uid)
                        .get()
                        .await()
                } catch (_: Exception) {
                    null
                }
                targetDoc = byMember?.documents?.firstOrNull { it.getString("ownerUid") == user.uid }
                    ?: byMember?.documents?.firstOrNull()
            }

            if (targetDoc == null || !targetDoc.exists()) {
                return Result.success(null)
            }

            val wsId = targetDoc.id
            val ws = targetDoc.toObject(CloudWorkspace::class.java) ?: return Result.success(null)
            val recoveredPhone = phone.trim().ifBlank { ws.ownerPhone }
            val effectiveEmail = normalizedEmail.ifBlank { ws.ownerEmail }
            val permanentDeviceId = ws.adminDeviceId.trim()
                .takeIf { it.startsWith("dev_primary") }
                ?: DeviceRegistrationManager.derivePermanentPrimaryDeviceId(effectiveEmail, recoveredPhone)
            var effectiveWs = ws

            // Reclaim workspace ownership when the original admin reinstalled on a new Firebase UID
            if ((ws.ownerUid != user.uid && normalizedEmail.isNotBlank() && ws.ownerEmail.equals(normalizedEmail, ignoreCase = true)) ||
                ws.adminDeviceId != permanentDeviceId
            ) {
                val updatedMembers = (ws.memberUids + user.uid).distinct()
                val updatedRoles = ws.memberRoles.toMutableMap().apply {
                    put(user.uid, DeviceAuthInfo.PERMISSION_ADMIN)
                }
                val patch = mutableMapOf<String, Any>(
                    "adminDeviceId" to permanentDeviceId,
                    "memberUids" to updatedMembers,
                    "memberRoles" to updatedRoles,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (normalizedEmail.isNotBlank() && ws.ownerEmail.equals(normalizedEmail, ignoreCase = true)) {
                    patch["ownerUid"] = user.uid
                }
                firestore.collection("workspaces").document(wsId).update(patch).await()
                effectiveWs = ws.copy(
                    ownerUid = if (normalizedEmail.isNotBlank() && ws.ownerEmail.equals(normalizedEmail, ignoreCase = true)) user.uid else ws.ownerUid,
                    adminDeviceId = permanentDeviceId,
                    memberUids = updatedMembers,
                    memberRoles = updatedRoles
                )
            }

            cachedWorkspace = effectiveWs
            cachedWorkspaceId = wsId

            DeviceRegistrationManager.loginExistingAccount(
                context = context,
                phone = recoveredPhone,
                workspaceId = wsId,
                ownerUid = user.uid,
                ownerName = effectiveWs.ownerName,
                businessName = effectiveWs.businessName,
                registeredGmail = effectiveEmail,
                overrideDeviceId = permanentDeviceId
            )
            upsertCurrentDeviceDoc(
                wsId = wsId,
                ws = effectiveWs,
                user = user,
                deviceId = permanentDeviceId,
                deviceName = "Main Phone (Admin)",
                deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
                permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
                phone = recoveredPhone
            )
            upsertPhoneDirectory(
                phone = recoveredPhone,
                workspaceId = wsId,
                ownerUid = effectiveWs.ownerUid.ifBlank { user.uid },
                businessName = effectiveWs.businessName,
                ownerName = effectiveWs.ownerName
            )
            if (effectiveWs.ownerUid == user.uid) {
                propagateMemberUids(wsId, effectiveWs.ownerUid, effectiveWs.memberUids)
            }

            Result.success(wsId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "findWorkspaceForRecovery failed", e)
            Result.failure(e)
        }
    }

    suspend fun downloadAndMergeAllWorkspaceBackups(workspaceId: String): Result<List<Pair<String, String>>> {
        if (workspaceId.isBlank()) {
            return Result.failure(IllegalStateException("Workspace ID missing"))
        }
        return try {
            val wsRef = firestore.collection("workspaces").document(workspaceId)
            val snap = wsRef.collection("cloud_backups").get().await()
            val backups = snap.documents
                .mapNotNull { doc ->
                    val json = doc.getString("payloadJson").orEmpty()
                    if (json.isBlank()) return@mapNotNull null
                    val updatedAt = doc.getLong("updatedAtMillis") ?: 0L
                    val roleType = doc.getString("roleType") ?: ""
                    val devName = doc.getString("deviceName") ?: doc.id
                    val email = doc.getString("ownerEmail") ?: ""
                    val label = if (roleType == "MASTER") {
                        if (email.isNotBlank()) "Master ($email)" else "Master Backup"
                    } else {
                        "Linked ($devName${if (email.isNotBlank()) " • $email" else ""})"
                    }
                    Triple(updatedAt, roleType == "MASTER", label to json)
                }
                .sortedWith(compareBy<Triple<Long, Boolean, Pair<String, String>>> { it.first }.thenBy { it.second })
                .map { it.third }
            Result.success(backups)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "downloadAndMergeAllWorkspaceBackups failed", e)
            Result.failure(e)
        }
    }

    // =========================================================================
    // WHATSAPP-STYLE QR INVITE & ATOMIC JOIN FLOW
    // =========================================================================

    data class ShareableInviteResult(
        val otpCode: String,
        val qrPayload: String,
        val grantedPermission: String,
        val expiresAtMillis: Long,
        val maxUses: Int = 50,
        val useCount: Int = 0
    )

    private fun isPermissionDeniedError(t: Throwable): Boolean {
        if (t is FirebaseFirestoreException && t.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return true
        }
        val msg = (t.message ?: "").lowercase()
        return msg.contains("permission_denied") || msg.contains("missing or insufficient permissions")
    }

    suspend fun createShareableLinkOtp(
        workspaceId: String,
        adminUid: String,
        businessName: String,
        grantedPermission: String,
        maxUses: Int = 50,
        businessSyncId: String = "",
        user: FirebaseUser? = try { Firebase.auth.currentUser } catch (_: Exception) { null }
    ): Result<ShareableInviteResult> {
        val safeWsId = sanitizeFirestoreId(workspaceId, "ws")
        if (workspaceId.isBlank() || adminUid.isBlank()) {
            return Result.failure(IllegalStateException("Workspace or user account missing"))
        }
        return try {
            ensureFirestoreNetworkEnabled()
            withNetworkTimeout(16_000L) {
                val safePerm = if (grantedPermission == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                    DeviceAuthInfo.PERMISSION_READ_ONLY
                } else {
                    DeviceAuthInfo.PERMISSION_READ_WRITE
                }
                val safeMaxUses = maxUses.coerceIn(1, 60)
                val safeBizName = businessName.trim().ifBlank { "IPKbizpro" }.take(150)
                val safeBizSyncId = businessSyncId.trim().take(120)
                val expiresAt = com.example.util.InviteExpiryHelper.computeExpiresAtMillis()

                var lastErr: Exception? = null
                for (attempt in 0 until 3) {
                    val candidateOtp = (100000..999999).random().toString()
                    val candidateToken = sanitizeFirestoreId("link_$candidateOtp", "link")
                    val map = mapOf(
                        "workspaceId" to safeWsId,
                        "adminUid" to adminUid,
                        "businessName" to safeBizName,
                        "businessSyncId" to safeBizSyncId,
                        "grantedPermission" to safePerm,
                        "mode" to "OTP",
                        "used" to false,
                        "maxUses" to safeMaxUses,
                        "useCount" to 0,
                        "claimedByUid" to "",
                        "expiresAtMillis" to expiresAt,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )

                    val sdkErr: Exception? = try {
                        withNetworkTimeout(5_500L) {
                            firestore.collection("qr_invites").document(candidateToken).set(map).await()
                        }
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        e
                    }

                    if (sdkErr == null) {
                        serverVerifiedWorkspaceId = safeWsId
                        return@withNetworkTimeout Result.success(
                            ShareableInviteResult(
                                otpCode = candidateOtp,
                                qrPayload = "IPKQR|$candidateToken",
                                grantedPermission = safePerm,
                                expiresAtMillis = expiresAt,
                                maxUses = safeMaxUses,
                                useCount = 0
                            )
                        )
                    }

                    if (isPermissionDeniedError(sdkErr)) {
                        lastErr = sdkErr
                        // Could be rare 6-digit OTP doc collision or missing server workspace; check before retrying
                        if (user != null && attempt == 0 && !isWorkspaceVerifiedOnServer(safeWsId)) {
                            val wsOwner = FirestoreInviteRestHelper.getWorkspaceOwnerUidViaRest(context, user, safeWsId).getOrNull()
                            if (wsOwner != adminUid) {
                                throw sdkErr
                            }
                            serverVerifiedWorkspaceId = safeWsId
                        }
                        continue
                    }

                    // SDK stalled/timed out (e.g. persistent FIFO queue congestion or cold gRPC): bypass directly via REST
                    if (user != null) {
                        Log.w(TAG, "createShareableLinkOtp SDK write failed (${sdkErr.message}), attempting Firestore REST fallback")
                        val restRes = FirestoreInviteRestHelper.writeQrInviteViaRest(
                            context = context,
                            user = user,
                            inviteToken = candidateToken,
                            workspaceId = safeWsId,
                            businessName = safeBizName,
                            businessSyncId = safeBizSyncId,
                            grantedPermission = safePerm,
                            mode = "OTP",
                            maxUses = safeMaxUses,
                            expiresAtMillis = expiresAt
                        )
                        if (restRes.isSuccess) {
                            serverVerifiedWorkspaceId = safeWsId
                            return@withNetworkTimeout Result.success(
                                ShareableInviteResult(
                                    otpCode = candidateOtp,
                                    qrPayload = "IPKQR|$candidateToken",
                                    grantedPermission = safePerm,
                                    expiresAtMillis = expiresAt,
                                    maxUses = safeMaxUses,
                                    useCount = 0
                                )
                            )
                        }
                        val restErr = restRes.exceptionOrNull() as? Exception ?: sdkErr
                        lastErr = restErr
                        if (isPermissionDeniedError(restErr)) {
                            val wsOwner = FirestoreInviteRestHelper.getWorkspaceOwnerUidViaRest(context, user, safeWsId).getOrNull()
                            if (wsOwner != adminUid) {
                                throw restErr
                            }
                            continue
                        }
                        throw restErr
                    }
                    throw sdkErr
                }
                throw lastErr ?: IllegalStateException("Failed to generate unique OTP")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "createShareableLinkOtp failed", e)
            Result.failure(e)
        }
    }

    suspend fun createQrInvite(
        workspaceId: String,
        adminUid: String,
        businessName: String,
        grantedPermission: String,
        maxUses: Int = 50,
        businessSyncId: String = "",
        user: FirebaseUser? = try { Firebase.auth.currentUser } catch (_: Exception) { null }
    ): Result<String> {
        val safeWsId = sanitizeFirestoreId(workspaceId, "ws")
        return try {
            ensureFirestoreNetworkEnabled()
            withNetworkTimeout(15_000L) {
                val safePerm = if (grantedPermission == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                    DeviceAuthInfo.PERMISSION_READ_ONLY
                } else {
                    DeviceAuthInfo.PERMISSION_READ_WRITE
                }
                val safeMaxUses = maxUses.coerceIn(1, 60)
                val safeBizName = businessName.trim().ifBlank { "IPKbizpro" }.take(150)
                val safeBizSyncId = businessSyncId.trim().take(120)
                val token = sanitizeFirestoreId("qr_" + UUID.randomUUID().toString().replace("-", "").take(20), "qr")
                val expiresAt = com.example.util.InviteExpiryHelper.computeExpiresAtMillis() // 5 minutes
                val map = mapOf(
                    "workspaceId" to safeWsId,
                    "adminUid" to adminUid,
                    "businessName" to safeBizName,
                    "businessSyncId" to safeBizSyncId,
                    "grantedPermission" to safePerm,
                    "mode" to "QR",
                    "used" to false,
                    "maxUses" to safeMaxUses,
                    "useCount" to 0,
                    "claimedByUid" to "",
                    "expiresAtMillis" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    withNetworkTimeout(5_500L) {
                        firestore.collection("qr_invites").document(token).set(map).await()
                    }
                } catch (sdkErr: Exception) {
                    if (sdkErr is CancellationException) throw sdkErr
                    if (user == null || isPermissionDeniedError(sdkErr)) throw sdkErr
                    val restRes = FirestoreInviteRestHelper.writeQrInviteViaRest(
                        context = context,
                        user = user,
                        inviteToken = token,
                        workspaceId = safeWsId,
                        businessName = safeBizName,
                        businessSyncId = safeBizSyncId,
                        grantedPermission = safePerm,
                        mode = "QR",
                        maxUses = safeMaxUses,
                        expiresAtMillis = expiresAt
                    )
                    if (restRes.isFailure) {
                        throw restRes.exceptionOrNull() ?: sdkErr
                    }
                }
                Result.success("IPKQR|$token")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "createQrInvite failed", e)
            Result.failure(e)
        }
    }

    suspend fun redeemInviteToken(
        rawQrOrToken: String,
        user: FirebaseUser,
        deviceName: String,
        staffUserName: String = ""
    ): Result<RedeemedInviteInfo> {
        return try {
            ensureFirestoreNetworkEnabled()
            withNetworkTimeout(20_000L) {
                val stripped = rawQrOrToken.trim()
                    .removePrefix("IPKQR|")
                    .trim()
                val token = if (stripped.length == 6 && stripped.all { it.isDigit() }) {
                    "link_$stripped"
                } else {
                    stripped
                }
                if (token.isBlank()) {
                    return@withNetworkTimeout Result.failure(IllegalArgumentException("خالی یا غلط QR / OTP کوڈ۔"))
                }

                val invRef = firestore.collection("qr_invites").document(token)
                var invSnap: DocumentSnapshot? = null
                var sdkServerChecked = false
                try {
                    invSnap = withNetworkTimeout(5_500L) {
                        invRef.get(Source.SERVER).await()
                    }
                    sdkServerChecked = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }

                var restInvite: RestQrInviteDocument? = null
                if (!sdkServerChecked) {
                    val restRes = FirestoreInviteRestHelper.fetchQrInviteViaRest(context, user, token)
                    if (restRes.isSuccess) {
                        restInvite = restRes.getOrNull()
                        if (restInvite == null) {
                            return@withNetworkTimeout Result.failure(IllegalStateException("یہ QR یا OTP کوڈ آن لائن سرور پر موجود نہیں ملا۔"))
                        }
                    } else {
                        invSnap = try {
                            withNetworkTimeout(3_000L) { invRef.get().await() }
                        } catch (_: Exception) {
                            throw restRes.exceptionOrNull() ?: IllegalStateException("انٹرنیٹ یا کلاؤڈ سرور تک رسائی نہیں ہو سکی")
                        }
                    }
                }

                val hasMultiUse: Boolean
                val maxUses: Int
                val currentUses: Int
                val isUsed: Boolean
                val expiresAt: Long
                val wsId: String
                val adminUid: String
                val bizName: String
                val bizSyncId: String
                val grantedPermission: String

                if (restInvite != null) {
                    hasMultiUse = restInvite.hasMultiUse
                    maxUses = restInvite.maxUses
                    currentUses = restInvite.useCount
                    isUsed = restInvite.used
                    expiresAt = restInvite.expiresAtMillis
                    wsId = restInvite.workspaceId
                    adminUid = restInvite.adminUid
                    bizName = restInvite.businessName
                    bizSyncId = restInvite.businessSyncId
                    grantedPermission = restInvite.grantedPermission
                } else {
                    val snap = invSnap
                    if (snap == null || !snap.exists()) {
                        return@withNetworkTimeout Result.failure(IllegalStateException("یہ QR یا OTP کوڈ آن لائن سرور پر موجود نہیں ملا۔"))
                    }
                    hasMultiUse = snap.contains("maxUses") && snap.contains("useCount")
                    maxUses = (snap.getLong("maxUses") ?: 1L).toInt().coerceAtLeast(1)
                    currentUses = (snap.getLong("useCount") ?: 0L).toInt().coerceAtLeast(0)
                    isUsed = snap.getBoolean("used") == true
                    expiresAt = snap.getLong("expiresAtMillis") ?: 0L
                    wsId = snap.getString("workspaceId")
                        ?: return@withNetworkTimeout Result.failure(IllegalStateException("Invalid workspaceId"))
                    adminUid = snap.getString("adminUid") ?: ""
                    bizName = snap.getString("businessName") ?: "Business"
                    bizSyncId = snap.getString("businessSyncId") ?: ""
                    grantedPermission = snap.getString("grantedPermission") ?: DeviceAuthInfo.PERMISSION_READ_WRITE
                }

                if (wsId.isBlank()) {
                    return@withNetworkTimeout Result.failure(IllegalStateException("Invalid workspaceId"))
                }
                if (isUsed || (hasMultiUse && currentUses >= maxUses)) {
                    return@withNetworkTimeout Result.failure(IllegalStateException("یہ QR یا OTP کوڈ کی حد پوری ہو چکی ہے۔ نیا کوڈ بنائیں۔"))
                }
                if (expiresAt > 0L && System.currentTimeMillis() > expiresAt) {
                    return@withNetworkTimeout Result.failure(IllegalStateException("یہ QR یا OTP کوڈ expire ہو گیا ہے۔"))
                }

                val preAuth = DeviceRegistrationManager.getAuthInfo(context)
                if (DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                        currentAuth = preAuth,
                        targetWorkspaceId = wsId
                    )
                ) {
                    return@withNetworkTimeout Result.failure(
                        IllegalStateException("Self-pairing blocked: آپ اپنے ہی کاروبار کو 2nd device کے طور پر لنک نہیں کر سکتے۔")
                    )
                }

                val nextUseCount = currentUses + 1
                val nextUsed = if (hasMultiUse) (nextUseCount >= maxUses) else true
                val inviteUpdateMap = mutableMapOf<String, Any>(
                    "used" to nextUsed,
                    "claimedByUid" to user.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (hasMultiUse) {
                    inviteUpdateMap["useCount"] = nextUseCount
                }

                val wsRef = firestore.collection("workspaces").document(wsId)

                if (user.uid == adminUid) {
                    val preWsSnap = withNetworkTimeout(5_500L) {
                        try {
                            wsRef.get(Source.SERVER).await()
                        } catch (_: Exception) {
                            wsRef.get().await()
                        }
                    }
                    val preAdminDevId = preWsSnap.getString("adminDeviceId").orEmpty().trim()
                    if (DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                            currentAuth = preAuth,
                            targetWorkspaceId = wsId,
                            targetAdminDeviceId = preAdminDevId
                        )
                    ) {
                        return@withNetworkTimeout Result.failure(
                            IllegalStateException("Self-pairing blocked: آپ اپنے ہی Main Admin ڈیوائس پر 2nd device کوڈ استعمال نہیں کر سکتے۔")
                        )
                    }
                    // Same-Google-Account secondary device mode!
                    withNetworkTimeout(5_500L) {
                        invRef.update(inviteUpdateMap).await()
                    }
                } else {
                    // Cross-account atomic batch: consume/increment invite + join workspace in one atomic commit
                    val batch = firestore.batch()
                    batch.update(invRef, inviteUpdateMap)
                    batch.update(
                        wsRef,
                        mapOf(
                            "memberUids" to FieldValue.arrayUnion(user.uid),
                            "memberRoles.${user.uid}" to grantedPermission,
                            "activeInviteToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    withNetworkTimeout(6_500L) {
                        batch.commit().await()
                    }
                }

                // Protect Device B's own Main Businesses BEFORE converting active role / importing Device A's profile
                if (preAuth.isPrimaryAdmin || preAuth.hasOwnMainAccount) {
                    val ownDevId = preAuth.ownDeviceId.ifBlank { preAuth.deviceId }
                    if (ownDevId.isNotBlank()) {
                        localRepository.stampOwnBusinessesWithDeviceId(
                            ownDeviceId = ownDevId,
                            excludedSyncIds = preAuth.linkedBusinessSyncIds
                        )
                    }
                }

                // Now user.uid is guaranteed in memberUids -> safe to read workspace
                val wsSnap = withNetworkTimeout(5_500L) {
                    try {
                        wsRef.get(Source.SERVER).await()
                    } catch (_: Exception) {
                        wsRef.get().await()
                    }
                }
                val ws = wsSnap.toObject(CloudWorkspace::class.java)
                    ?: return@withNetworkTimeout Result.failure(IllegalStateException("Workspace read error after join"))
                cachedWorkspace = ws
                cachedWorkspaceId = wsId

                val cleanDeviceName = deviceName.trim().ifBlank { "Counter Phone" }
                val cleanStaffUser = staffUserName.trim().ifBlank { cleanDeviceName }
                val currentAuth = DeviceRegistrationManager.getAuthInfo(context)
                val canReuseDeviceId = currentAuth.workspaceId == wsId &&
                    currentAuth.deviceId.startsWith("dev_counter") &&
                    try {
                        val existingDev = withTimeoutOrNull(3_000L) {
                            wsRef.collection("devices")
                                .document(sanitizeFirestoreId(currentAuth.deviceId, "dev"))
                                .get().await()
                        }
                        existingDev != null && (!existingDev.exists() || existingDev.getString("ownerUid") == user.uid)
                    } catch (_: Exception) {
                        false
                    }
                val deviceId = if (canReuseDeviceId) {
                    currentAuth.deviceId
                } else {
                    "dev_counter_" + UUID.randomUUID().toString().replace("-", "").take(10)
                }

                // Save local secondary device identity first so upsertCurrentDeviceDoc picks up the latest userName
                val updatedAuth = DeviceRegistrationManager.registerSecondaryDevice(
                    context = context,
                    phone = ws.ownerPhone,
                    deviceName = cleanDeviceName,
                    ownerName = ws.ownerName,
                    businessName = bizName,
                    workspaceId = wsId,
                    permissionMode = grantedPermission,
                    registeredGmail = user.email ?: "",
                    originalAdminGmail = ws.ownerEmail,
                    staffUserName = cleanStaffUser,
                    linkedBusinessSyncId = bizSyncId,
                    overrideDeviceId = deviceId
                )

                withTimeoutOrNull(4_500L) {
                    try {
                        upsertCurrentDeviceDoc(
                            wsId = wsId,
                            ws = ws,
                            user = user,
                            deviceId = deviceId,
                            deviceName = cleanDeviceName,
                            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
                            permissionMode = grantedPermission,
                            phone = ws.ownerPhone
                        )
                    } catch (_: Exception) {
                    }
                }

                Result.success(
                    RedeemedInviteInfo(
                        workspaceId = wsId,
                        adminUid = adminUid,
                        ownerPhone = ws.ownerPhone,
                        ownerName = ws.ownerName,
                        businessName = bizName,
                        grantedPermission = grantedPermission,
                        deviceId = updatedAuth.deviceId,
                        deviceName = cleanDeviceName,
                        businessSyncId = bizSyncId
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "redeemInviteToken failed", e)
            Result.failure(e)
        }
    }

    // =========================================================================
    // INTERNET OTP REMOTE PAIRING REQUESTS
    // =========================================================================

    suspend fun createRemotePairingRequest(
        adminPhone: String,
        requesterUser: FirebaseUser,
        deviceName: String,
        deviceId: String
    ): Result<PairingRequest> {
        return try {
            withNetworkTimeout(10_000L) {
                val dirEntry = lookupWorkspaceByPhone(adminPhone).getOrElse { return@withNetworkTimeout Result.failure(it) }
                val requestId = sanitizeFirestoreId("req_" + UUID.randomUUID().toString().replace("-", "").take(12), "req")
                val cleanDevName = deviceName.trim().ifBlank { "Counter Phone" }
                val cleanDevId = sanitizeFirestoreId(deviceId, "dev")
                val localAuth = DeviceRegistrationManager.getAuthInfo(context)
                val ownPhoneCheck = if (localAuth.isPrimaryAdmin) localAuth.phoneNumber else ""
                if (DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                        currentAuth = localAuth,
                        targetWorkspaceId = dirEntry.workspaceId,
                        targetPhoneNumber = adminPhone,
                        ownActivePhoneFallback = ownPhoneCheck
                    ) || (dirEntry.ownerUid == requesterUser.uid && cleanDevId == localAuth.deviceId.trim())
                ) {
                    return@withNetworkTimeout Result.failure(
                        IllegalStateException("Self-pairing blocked: آپ اپنے ہی Main Admin اکاؤنٹ کو لنک درخواست نہیں بھیج سکتے۔")
                    )
                }

                val reqMap = mapOf(
                    "requestId" to requestId,
                    "workspaceId" to dirEntry.workspaceId,
                    "adminUid" to dirEntry.ownerUid,
                    "requesterUid" to requesterUser.uid,
                    "deviceId" to cleanDevId,
                    "deviceName" to cleanDevName.take(120),
                    "deviceModel" to DeviceRegistrationManager.getDeviceHardwareModel().take(120),
                    "phoneNumber" to adminPhone.trim().take(40),
                    "requestedRole" to "Counter Staff",
                    "status" to PairingRequest.STATUS_PENDING,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                firestore.collection("workspaces").document(dirEntry.workspaceId)
                    .collection("pairing_requests").document(requestId)
                    .set(reqMap)
                    .await()

                Result.success(
                    PairingRequest(
                        requestId = requestId,
                        requestingDeviceName = cleanDevName,
                        phoneNumber = adminPhone.trim(),
                        otpCode = "",
                        status = PairingRequest.STATUS_PENDING,
                        deviceModel = DeviceRegistrationManager.getDeviceHardwareModel(),
                        businessName = dirEntry.businessName,
                        requesterUid = requesterUser.uid,
                        requesterDeviceId = cleanDevId,
                        workspaceId = dirEntry.workspaceId
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "createRemotePairingRequest failed", e)
            Result.failure(e)
        }
    }

    suspend fun approvePairingRequestWithOtp(
        request: PairingRequest,
        adminUid: String,
        businessName: String,
        grantedPermission: String,
        businessSyncId: String = ""
    ): Result<String> {
        return try {
            withNetworkTimeout(10_000L) {
                val safePerm = if (grantedPermission == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                    DeviceAuthInfo.PERMISSION_READ_ONLY
                } else {
                    DeviceAuthInfo.PERMISSION_READ_WRITE
                }
                val otp = (100000..999999).random().toString()
                val inviteToken = sanitizeFirestoreId("otp_${request.requestId}_$otp", "otp")
                val expiresAt = System.currentTimeMillis() + 30L * 60L * 1000L

                val batch = firestore.batch()
                val invRef = firestore.collection("qr_invites").document(inviteToken)
                batch.set(
                    invRef,
                    mapOf(
                        "workspaceId" to sanitizeFirestoreId(request.workspaceId, "ws"),
                        "adminUid" to adminUid,
                        "businessName" to businessName.trim().ifBlank { "IPK Bizpro Store" }.take(150),
                        "businessSyncId" to businessSyncId.trim().take(120),
                        "grantedPermission" to safePerm,
                        "mode" to "OTP",
                        "used" to false,
                        "claimedByUid" to "",
                        "expiresAtMillis" to expiresAt,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val reqRef = firestore.collection("workspaces").document(request.workspaceId)
                    .collection("pairing_requests").document(request.requestId)
                batch.update(
                    reqRef,
                    mapOf(
                        "status" to PairingRequest.STATUS_APPROVED,
                        "grantedPermission" to safePerm,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                Result.success(otp)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "approvePairingRequestWithOtp failed", e)
            Result.failure(e)
        }
    }

    suspend fun rejectRemotePairingRequest(workspaceId: String, requestId: String) {
        try {
            withNetworkTimeout(8_000L) {
                firestore.collection("workspaces").document(workspaceId)
                    .collection("pairing_requests").document(requestId)
                    .update(
                        mapOf(
                            "status" to PairingRequest.STATUS_REJECTED,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "rejectRemotePairingRequest error", e)
        }
    }

    suspend fun completeRemoteOtpPairing(
        requestId: String,
        enteredOtp: String,
        user: FirebaseUser,
        deviceName: String
    ): Result<RedeemedInviteInfo> {
        val cleanOtp = enteredOtp.trim()
        if (cleanOtp.length != 6) {
            return Result.failure(IllegalArgumentException("6 digits ka OTP darj karen."))
        }
        val token = sanitizeFirestoreId("otp_${requestId}_$cleanOtp", "otp")
        return redeemInviteToken(token, user, deviceName)
    }

    fun observeSinglePairingRequest(workspaceId: String, requestId: String): Flow<CloudPairingRequest?> = callbackFlow {
        val reg = firestore.collection("workspaces").document(workspaceId)
            .collection("pairing_requests").document(requestId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(CloudPairingRequest::class.java))
            }
        awaitClose { reg.remove() }
    }

    // =========================================================================
    // ADMIN PER-DEVICE PERMISSION TOGGLE & UNLINK & HISTORICAL PROPAGATION
    // =========================================================================

    suspend fun updateLinkedDevicePermission(
        workspaceId: String,
        device: LinkedDeviceInfo,
        newPermissionMode: String
    ): Result<Unit> {
        return try {
            val safePerm = if (newPermissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                DeviceAuthInfo.PERMISSION_READ_ONLY
            } else {
                DeviceAuthInfo.PERMISSION_READ_WRITE
            }
            val roleLabel = if (safePerm == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                "Viewer (Read-Only)"
            } else {
                "Counter Staff (Full Control)"
            }

            val batch = firestore.batch()
            val devRef = firestore.collection("workspaces").document(workspaceId)
                .collection("devices").document(sanitizeFirestoreId(device.deviceId, "dev"))
            val updatedRestoreFlag = if (safePerm == DeviceAuthInfo.PERMISSION_READ_ONLY) false else device.canRestoreDeleted
            val updatedPermDeleteFlag = if (safePerm == DeviceAuthInfo.PERMISSION_READ_ONLY) false else device.canPermanentDelete
            batch.update(
                devRef,
                mapOf(
                    "permissionMode" to safePerm,
                    "deviceRole" to "SECONDARY_DEVICE",
                    "canRestoreDeleted" to updatedRestoreFlag,
                    "canPermanentDelete" to updatedPermDeleteFlag,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Also update workspace.memberRoles (and restoreUids/permanentDeleteUids if downgraded to READ_ONLY) so firestore.rules enforces immediately
            val ws = getCachedWorkspaceFor(workspaceId) ?: try {
                firestore.collection("workspaces").document(workspaceId).get().await()
                    .toObject(CloudWorkspace::class.java)?.also { cacheWorkspace(workspaceId, it) }
            } catch (_: Exception) { null }
            if (device.ownerUid.isNotBlank() && ws != null && device.ownerUid != ws.ownerUid) {
                val wsRef = firestore.collection("workspaces").document(workspaceId)
                val updatedRoles = ws.memberRoles.toMutableMap()
                updatedRoles[device.ownerUid] = safePerm
                val wsUpdates = mutableMapOf<String, Any>(
                    "memberRoles" to updatedRoles,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safePerm == DeviceAuthInfo.PERMISSION_READ_ONLY && ws.restoreUids.contains(device.ownerUid)) {
                    wsUpdates["restoreUids"] = ws.restoreUids.filterNot { it == device.ownerUid }
                }
                if (safePerm == DeviceAuthInfo.PERMISSION_READ_ONLY && ws.permanentDeleteUids.contains(device.ownerUid)) {
                    wsUpdates["permanentDeleteUids"] = ws.permanentDeleteUids.filterNot { it == device.ownerUid }
                }
                batch.update(wsRef, wsUpdates)
            }
            batch.commit().await()
            DeviceRegistrationManager.updateLinkedDevicePermission(context, device.deviceId, safePerm, workspaceId)
            if (safePerm == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                DeviceRegistrationManager.updateLinkedDevicePermanentDeletePermission(context, device.deviceId, false, workspaceId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateLinkedDevicePermission failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateLinkedDeviceRestorePermission(
        workspaceId: String,
        device: LinkedDeviceInfo,
        canRestoreDeleted: Boolean
    ): Result<Unit> {
        return try {
            val effectiveCanRestore = canRestoreDeleted && device.permissionMode != DeviceAuthInfo.PERMISSION_READ_ONLY
            val batch = firestore.batch()
            val devRef = firestore.collection("workspaces").document(workspaceId)
                .collection("devices").document(sanitizeFirestoreId(device.deviceId, "dev"))
            batch.update(
                devRef,
                mapOf(
                    "canRestoreDeleted" to effectiveCanRestore,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val ws = getCachedWorkspaceFor(workspaceId) ?: try {
                firestore.collection("workspaces").document(workspaceId).get().await()
                    .toObject(CloudWorkspace::class.java)?.also { cacheWorkspace(workspaceId, it) }
            } catch (_: Exception) { null }
            if (device.ownerUid.isNotBlank() && ws != null && device.ownerUid != ws.ownerUid) {
                val wsRef = firestore.collection("workspaces").document(workspaceId)
                val currentRestoreUids = ws.restoreUids.toMutableSet()
                if (effectiveCanRestore) {
                    currentRestoreUids.add(device.ownerUid)
                } else {
                    // Only remove UID from workspace restoreUids if no other active device for this UID still allows restore
                    val otherAllows = try {
                        val q = firestore.collection("workspaces").document(workspaceId)
                            .collection("devices")
                            .whereArrayContains("memberUids", ws.ownerUid)
                            .get()
                            .await()
                        q.documents.any {
                            it.getString("deviceId") != device.deviceId &&
                                it.getString("ownerUid") == device.ownerUid &&
                                it.getBoolean("canRestoreDeleted") == true
                        }
                    } catch (_: Exception) { false }
                    if (!otherAllows) currentRestoreUids.remove(device.ownerUid)
                }
                batch.update(
                    wsRef,
                    mapOf(
                        "restoreUids" to currentRestoreUids.toList().take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            DeviceRegistrationManager.updateLinkedDeviceRestorePermission(context, device.deviceId, effectiveCanRestore, workspaceId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateLinkedDeviceRestorePermission failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateLinkedDevicePermanentDeletePermission(
        workspaceId: String,
        device: LinkedDeviceInfo,
        canPermanentDelete: Boolean
    ): Result<Unit> {
        return try {
            val effectiveCanDelete = canPermanentDelete && device.permissionMode != DeviceAuthInfo.PERMISSION_READ_ONLY
            val batch = firestore.batch()
            val devRef = firestore.collection("workspaces").document(workspaceId)
                .collection("devices").document(sanitizeFirestoreId(device.deviceId, "dev"))
            batch.update(
                devRef,
                mapOf(
                    "canPermanentDelete" to effectiveCanDelete,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val ws = getCachedWorkspaceFor(workspaceId) ?: try {
                firestore.collection("workspaces").document(workspaceId).get().await()
                    .toObject(CloudWorkspace::class.java)?.also { cacheWorkspace(workspaceId, it) }
            } catch (_: Exception) { null }
            if (device.ownerUid.isNotBlank() && ws != null && device.ownerUid != ws.ownerUid) {
                val wsRef = firestore.collection("workspaces").document(workspaceId)
                val currentPermDeleteUids = ws.permanentDeleteUids.toMutableSet()
                if (effectiveCanDelete) {
                    currentPermDeleteUids.add(device.ownerUid)
                } else {
                    val otherAllows = try {
                        val q = firestore.collection("workspaces").document(workspaceId)
                            .collection("devices")
                            .whereArrayContains("memberUids", ws.ownerUid)
                            .get()
                            .await()
                        q.documents.any {
                            it.getString("deviceId") != device.deviceId &&
                                it.getString("ownerUid") == device.ownerUid &&
                                it.getBoolean("canPermanentDelete") == true
                        }
                    } catch (_: Exception) { false }
                    if (!otherAllows) currentPermDeleteUids.remove(device.ownerUid)
                }
                batch.update(
                    wsRef,
                    mapOf(
                        "permanentDeleteUids" to currentPermDeleteUids.toList().take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            DeviceRegistrationManager.updateLinkedDevicePermanentDeletePermission(context, device.deviceId, effectiveCanDelete, workspaceId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "updateLinkedDevicePermanentDeletePermission failed", e)
            Result.failure(e)
        }
    }

    suspend fun removeLinkedDeviceFromCloud(workspaceId: String, device: LinkedDeviceInfo): Result<Unit> {
        return try {
            val wsRef = firestore.collection("workspaces").document(workspaceId)
            val wsSnap = wsRef.get().await()
            val ws = wsSnap.toObject(CloudWorkspace::class.java)

            firestore.collection("workspaces").document(workspaceId)
                .collection("devices").document(sanitizeFirestoreId(device.deviceId, "dev"))
                .delete()
                .await()

            if (ws != null && device.ownerUid.isNotBlank() && device.ownerUid != ws.ownerUid) {
                // Only remove UID from workspace if they have no other active devices
                val devQuery = firestore.collection("workspaces").document(workspaceId)
                    .collection("devices")
                    .whereArrayContains("memberUids", ws.ownerUid)
                    .get()
                    .await()
                val stillHasOtherDevice = devQuery.documents.any { it.getString("ownerUid") == device.ownerUid }
                if (!stillHasOtherDevice) {
                    val updatedMembers = ws.memberUids.filterNot { it == device.ownerUid }
                    val updatedRoles = ws.memberRoles.toMutableMap().apply { remove(device.ownerUid) }
                    wsRef.update(
                        mapOf(
                            "memberUids" to updatedMembers,
                            "memberRoles" to updatedRoles,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            DeviceRegistrationManager.removeLinkedDevice(context, device.deviceId, workspaceId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun propagateMemberUids(workspaceId: String, adminUid: String, memberUids: List<String>): Boolean {
        if (memberUids.isEmpty()) return true
        val collections = listOf(
            "devices", "deleted_tombstones", "businesses", "products", "parties",
            "khata_transactions", "sales", "expenses",
            "purchases", "sale_returns", "purchase_returns",
            "stock_movements", "cash_bank_accounts", "cash_bank_transactions",
            "audit_logs", "diary_entries"
        )
        var allPropagated = true
        for (colName in collections) {
            try {
                withNetworkTimeout(9_000L) {
                    val colRef = firestore.collection("workspaces").document(workspaceId).collection(colName)
                    val snap = colRef.whereArrayContains("memberUids", adminUid).get().await()
                    var batch = firestore.batch()
                    var ops = 0
                    for (doc in snap.documents) {
                        @Suppress("UNCHECKED_CAST")
                        val docMembers = (doc.get("memberUids") as? List<String>) ?: emptyList()
                        if (!docMembers.containsAll(memberUids)) {
                            batch.update(
                                doc.reference,
                                mapOf(
                                    "memberUids" to memberUids,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            ops++
                            if (ops >= 400) {
                                batch.commit().await()
                                batch = firestore.batch()
                                ops = 0
                            }
                        }
                    }
                    if (ops > 0) batch.commit().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                allPropagated = false
                Log.w(TAG, "propagateMemberUids warning for $colName: ${e.message}")
            }
        }
        return allPropagated
    }

    // =========================================================================
    // FORCE APP UPDATE ENFORCEMENT & CLOUD VAULT BACKUP (ZERO OAUTH BLOCK)
    // =========================================================================

    suspend fun fetchGlobalUpdatePolicy(): AppUpdatePolicy? {
        return try {
            val snap = withNetworkTimeout(8_000L) {
                firestore.collection("app_config").document("version_policy").get().await()
            }
            if (!snap.exists()) return null
            val minCode = (snap.getLong("minRequiredVersionCode") ?: 1L).toInt()
            val latestCode = (snap.getLong("latestVersionCode") ?: minCode.toLong()).toInt()
            val latestName = snap.getString("latestVersionName") ?: BuildConfig.VERSION_NAME
            val force = snap.getBoolean("forceUpdate") ?: false
            val msg = snap.getString("updateMessage") ?: ""
            val url = snap.getString("downloadUrl") ?: ""
            AppUpdateManager.recordRemotePolicy(
                context = context,
                installedVersionCode = BuildConfig.VERSION_CODE,
                remotePolicy = AppUpdatePolicy(
                    minRequiredVersionCode = minCode,
                    latestVersionCode = latestCode,
                    latestVersionName = latestName,
                    forceUpdate = force,
                    updateMessage = msg,
                    downloadUrl = url,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchGlobalUpdatePolicy warning: ${e.message}")
            null
        }
    }

    suspend fun publishWorkspaceUpdatePolicy(
        workspaceId: String,
        minRequiredVersionCode: Int,
        latestVersionCode: Int,
        latestVersionName: String,
        forceUpdate: Boolean,
        updateMessage: String,
        downloadUrl: String
    ): Result<Unit> {
        if (workspaceId.isBlank()) {
            return Result.failure(IllegalStateException("Workspace not linked yet"))
        }
        return try {
            val payload = mapOf(
                "minRequiredVersionCode" to minRequiredVersionCode.coerceAtLeast(1),
                "latestVersionCode" to maxOf(latestVersionCode, minRequiredVersionCode).coerceAtLeast(1),
                "latestVersionName" to latestVersionName.trim().ifBlank { BuildConfig.VERSION_NAME }.take(40),
                "forceUpdate" to forceUpdate,
                "updateMessage" to updateMessage.trim().take(500),
                "updateDownloadUrl" to downloadUrl.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            firestore.collection("workspaces").document(workspaceId).update(payload).await()
            AppUpdateManager.recordRemotePolicy(
                context = context,
                installedVersionCode = BuildConfig.VERSION_CODE,
                remotePolicy = AppUpdatePolicy(
                    minRequiredVersionCode = minRequiredVersionCode,
                    latestVersionCode = maxOf(latestVersionCode, minRequiredVersionCode),
                    latestVersionName = latestVersionName.ifBlank { BuildConfig.VERSION_NAME },
                    forceUpdate = forceUpdate,
                    updateMessage = updateMessage,
                    downloadUrl = downloadUrl,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "publishWorkspaceUpdatePolicy failed", e)
            Result.failure(e)
        }
    }

    suspend fun uploadCloudVaultBackup(
        workspaceId: String,
        currentUid: String,
        auth: DeviceAuthInfo,
        content: BackupContent,
        forceUpload: Boolean = false
    ): Result<String> {
        if (workspaceId.isBlank() || currentUid.isBlank() || !auth.canWriteData) {
            return Result.failure(IllegalStateException("Cloud backup skipped (offline or read-only)"))
        }
        return try {
            val fingerprint = GoogleDriveSyncManager.computeContentFingerprint(content)
            val prefs = context.getSharedPreferences("ipk_sync_meta_prefs", Context.MODE_PRIVATE)
            val prevHash = prefs.getString("vault_backup_hash", "") ?: ""
            val lastVaultTs = prefs.getLong("vault_backup_ts", 0L)
            if (!forceUpload && fingerprint == prevHash && lastVaultTs > 0L) {
                return Result.success(prefs.getString("vault_backup_id", "master_latest") ?: "master_latest")
            }

            val currentUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
            var effectiveWsId = workspaceId
            var wsRef = firestore.collection("workspaces").document(effectiveWsId)
            val cached = cachedWorkspace
            var ws = if (cached != null && cachedWorkspaceId == effectiveWsId && cached.memberUids.contains(currentUid)) {
                cached
            } else {
                val sdkWs = try {
                    retryTransientOp { wsRef.get(Source.SERVER).await().toObject(CloudWorkspace::class.java) }
                } catch (_: Exception) {
                    try {
                        retryTransientOp { wsRef.get().await().toObject(CloudWorkspace::class.java) }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (sdkWs != null) {
                    sdkWs
                } else if (currentUser != null) {
                    val restMeta = FirestoreInviteRestHelper.getWorkspaceMetaViaRest(context, currentUser, effectiveWsId).getOrNull()
                    if (restMeta != null && restMeta.ownerUid.isNotBlank()) {
                        CloudWorkspace(
                            ownerUid = restMeta.ownerUid,
                            ownerEmail = restMeta.ownerEmail,
                            memberUids = restMeta.memberUids,
                            memberRoles = restMeta.memberRoles
                        )
                    } else null
                } else null
            }

            // Reclaim/heal workspace ownership or membership if Admin reinstalled or switched UID with same verified Gmail
            if (ws != null && currentUser != null && currentUser.uid == currentUid &&
                ws.ownerUid != currentUid &&
                !ws.ownerEmail.isNullOrBlank() &&
                ws.ownerEmail.equals(currentUser.email, ignoreCase = true)
            ) {
                val recoveredId = findWorkspaceForRecovery(currentUser, auth.phoneNumber).getOrNull()
                if (!recoveredId.isNullOrBlank()) {
                    effectiveWsId = recoveredId
                    wsRef = firestore.collection("workspaces").document(effectiveWsId)
                    ws = cachedWorkspace ?: retryTransientOp { wsRef.get().await().toObject(CloudWorkspace::class.java) }
                }
            }

            if (ws == null) {
                return Result.failure(IllegalStateException("ورک اسپیس ابھی کلاؤڈ پر دستیاب نہیں — انٹرنیٹ چیک کریں۔"))
            }
            cachedWorkspace = ws
            cachedWorkspaceId = effectiveWsId

            if (ws.ownerUid != currentUid && !ws.memberUids.contains(currentUid)) {
                return Result.failure(
                    IllegalStateException("کلاؤڈ ورک اسپیس ممبرشپ مکمل نہیں: مین موبائل سے QR یا OTP لنک دوبارہ کریں۔")
                )
            }

            // If server marks this secondary device as READ_ONLY, sync local role & skip forbidden write cleanly
            val serverRole = ws.memberRoles[currentUid]
            if (ws.ownerUid != currentUid && serverRole == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                DeviceRegistrationManager.updateCurrentDevicePermission(context, DeviceAuthInfo.PERMISSION_READ_ONLY)
                return Result.failure(IllegalStateException("Read-Only رسائی: اس ڈیوائس سے کلاؤڈ پر تبدیلی کی اجازت نہیں ہے۔"))
            }

            val adminUid = ws.ownerUid
            val memberUids = (ws.memberUids + adminUid).distinct().take(60)
            val json = generateCompactedVaultBackupJson(content)
            if (json.toByteArray(Charsets.UTF_8).size > 940_000) {
                return Result.failure(IllegalStateException("Backup JSON exceeds 940KB snapshot cap (records remain synced in Firestore tables)"))
            }

            val isAdminBackup = auth.isPrimaryAdmin && currentUid == adminUid
            val backupDocId = if (isAdminBackup) {
                "master_latest"
            } else {
                sanitizeFirestoreId("linked_${auth.deviceId}", "linked")
            }
            val roleType = if (isAdminBackup) "MASTER" else "LINKED_SAVE_ONLY"
            val now = System.currentTimeMillis()
            val safeDevId = sanitizeFirestoreId(auth.deviceId, "dev")
            val safeDevName = truncateUtf8(auth.deviceName.ifBlank { "Device" }, 120)
            val safeEmail = truncateUtf8(
                (auth.registeredGmail.ifBlank { currentUser?.email.orEmpty() }).trim().lowercase(),
                200
            )
            val safeHash = fingerprint.take(128)

            val data = mapOf(
                "workspaceId" to effectiveWsId,
                "adminUid" to adminUid,
                "memberUids" to memberUids,
                "deviceId" to safeDevId,
                "deviceName" to safeDevName,
                "ownerEmail" to safeEmail,
                "roleType" to roleType,
                "contentHash" to safeHash,
                "payloadJson" to json,
                "updatedAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                retryTransientOp { wsRef.collection("cloud_backups").document(backupDocId).set(data).await() }
            } catch (pe: FirebaseFirestoreException) {
                if (pe.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // Refresh workspace & ID token once and retry
                    try { withNetworkTimeout(6_000L) { currentUser?.getIdToken(true)?.await() } } catch (_: Exception) {}
                    val refreshedWs = try {
                        withNetworkTimeout(8_000L) {
                            wsRef.get(Source.SERVER).await().toObject(CloudWorkspace::class.java)
                        }
                    } catch (_: Exception) { null }
                    if (refreshedWs != null) {
                        cachedWorkspace = refreshedWs
                        cachedWorkspaceId = effectiveWsId
                        val refreshedAdmin = refreshedWs.ownerUid
                        val refreshedMembers = (refreshedWs.memberUids + refreshedAdmin).distinct().take(60)
                        val refreshedIsAdmin = auth.isPrimaryAdmin && currentUid == refreshedAdmin
                        val refreshedDocId = if (refreshedIsAdmin) "master_latest" else sanitizeFirestoreId("linked_${auth.deviceId}", "linked")
                        val refreshedData = data.toMutableMap().apply {
                            put("adminUid", refreshedAdmin)
                            put("memberUids", refreshedMembers)
                            put("roleType", if (refreshedIsAdmin) "MASTER" else "LINKED_SAVE_ONLY")
                        }
                        withNetworkTimeout(9_000L) {
                            wsRef.collection("cloud_backups").document(refreshedDocId).set(refreshedData).await()
                        }
                    } else {
                        throw pe
                    }
                } else if (currentUser != null && CloudSyncErrorClassifier.isRetryableException(pe)) {
                    Log.w(TAG, "uploadCloudVaultBackup SDK transient error (${pe.code}), falling back to Firestore REST")
                    val restUp = FirestoreInviteRestHelper.uploadCloudVaultViaRest(
                        context = context,
                        user = currentUser,
                        workspaceId = effectiveWsId,
                        backupDocId = backupDocId,
                        adminUid = adminUid,
                        memberUids = memberUids,
                        deviceId = safeDevId,
                        deviceName = safeDevName,
                        ownerEmail = safeEmail,
                        roleType = roleType,
                        contentHash = safeHash,
                        payloadJson = json,
                        updatedAtMillis = now
                    )
                    if (restUp.isFailure) throw (restUp.exceptionOrNull() ?: pe)
                } else {
                    throw pe
                }
            } catch (sdkErr: Exception) {
                if (sdkErr is CancellationException) throw sdkErr
                if (currentUser != null) {
                    Log.w(TAG, "uploadCloudVaultBackup SDK stalled/failed (${sdkErr.message}), falling back to Firestore REST")
                    val restUp = FirestoreInviteRestHelper.uploadCloudVaultViaRest(
                        context = context,
                        user = currentUser,
                        workspaceId = effectiveWsId,
                        backupDocId = backupDocId,
                        adminUid = adminUid,
                        memberUids = memberUids,
                        deviceId = safeDevId,
                        deviceName = safeDevName,
                        ownerEmail = safeEmail,
                        roleType = roleType,
                        contentHash = safeHash,
                        payloadJson = json,
                        updatedAtMillis = now
                    )
                    if (restUp.isFailure) {
                        throw (restUp.exceptionOrNull() ?: sdkErr)
                    }
                } else {
                    throw sdkErr
                }
            }
            prefs.edit()
                .putString("vault_backup_hash", fingerprint)
                .putLong("vault_backup_ts", now)
                .putString("vault_backup_id", backupDocId)
                .apply()
            Result.success(backupDocId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val classified = CloudSyncErrorClassifier.classify(e)
            Log.w(TAG, "uploadCloudVaultBackup failed: ${e.message}")
            Result.failure(IllegalStateException(classified.userFriendlyMessage, e))
        }
    }

    suspend fun downloadLatestCloudVaultBackup(workspaceId: String): Result<Pair<String, String>> {
        if (workspaceId.isBlank()) {
            return Result.failure(IllegalStateException("Workspace not linked yet"))
        }
        return try {
            val wsRef = firestore.collection("workspaces").document(workspaceId)
            val masterSnap = retryTransientOp {
                wsRef.collection("cloud_backups").document("master_latest").get().await()
            }
            if (masterSnap.exists()) {
                val json = masterSnap.getString("payloadJson").orEmpty()
                val gmail = masterSnap.getString("ownerEmail").orEmpty()
                if (json.isNotBlank()) {
                    val label = if (gmail.isNotBlank()) "Cloud Master ($gmail)" else "Cloud Master Backup"
                    return Result.success(label to json)
                }
            }
            val currentUid = Firebase.auth.currentUser?.uid.orEmpty()
            val querySnap = retryTransientOp {
                wsRef.collection("cloud_backups")
                    .whereArrayContains("memberUids", currentUid)
                    .get()
                    .await()
            }
            val latestDoc = querySnap.documents
                .maxByOrNull { it.getLong("updatedAtMillis") ?: 0L }
                ?: return Result.failure(IllegalStateException("کلاؤڈ بیک اپ ابھی دستیاب نہیں ہے۔ پہلے مین ڈیوائس پر ایک بار Sync Now دبائیں۔"))
            val json = latestDoc.getString("payloadJson").orEmpty()
            if (json.isBlank()) {
                return Result.failure(IllegalStateException("Cloud backup payload is empty"))
            }
            val label = latestDoc.getString("deviceName")?.let { "Cloud Snapshot ($it)" } ?: "Cloud Snapshot"
            Result.success(label to json)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val classified = CloudSyncErrorClassifier.classify(e)
            Log.e(TAG, "downloadLatestCloudVaultBackup failed", e)
            Result.failure(IllegalStateException(classified.userFriendlyMessage, e))
        }
    }

    /**
     * Explicitly pulls all 14 synced collections for [workspaceId] where [currentUid] is a member
     * and upserts them into local Room storage (reconciling party/business foreign keys afterward).
     */
    suspend fun pullAllWorkspaceCollections(workspaceId: String, currentUid: String): Boolean {
        if (workspaceId.isBlank() || currentUid.isBlank()) return false
        val wsRef = firestore.collection("workspaces").document(workspaceId)
        val authInfo = DeviceRegistrationManager.getAuthInfo(context)
        val isOwnWs = (authInfo.ownWorkspaceId.isNotBlank() && workspaceId == authInfo.ownWorkspaceId) ||
            (authInfo.isPrimaryAdmin && authInfo.ownWorkspaceId.isBlank() && workspaceId == authInfo.workspaceId)
        val currentDevId = if (isOwnWs) authInfo.ownDeviceId.ifBlank { authInfo.deviceId } else authInfo.deviceId
        val isSecondaryDevice = !isOwnWs
        val isLocalPrimaryAdmin = isOwnWs
        val protectedOwnDevId = if (isOwnWs) "" else authInfo.ownDeviceId.trim()
        var anyPulled = false

        suspend fun fetchCol(colName: String, onDocs: suspend (List<DocumentSnapshot>) -> Unit) {
            try {
                val snap = retryTransientOp(maxAttempts = 2, attemptTimeoutMs = 6_000L, totalTimeoutMs = 9_500L) {
                    wsRef.collection(colName)
                        .whereArrayContains("memberUids", currentUid)
                        .get()
                        .await()
                }
                if (!snap.isEmpty) {
                    onDocs(snap.documents)
                    anyPulled = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "pullAllWorkspaceCollections ($colName) notice: ${e.message}")
            }
        }

        fetchCol("deleted_tombstones") { docs ->
            val tombstones = docs.mapNotNull { CloudMapper.docToTombstone(it) }
            if (tombstones.isNotEmpty()) {
                localRepository.applyRemoteTombstones(tombstones)
            }
        }
        fetchCol("businesses") { docs ->
            val wsOwner = getCachedWorkspaceFor(workspaceId)?.ownerName.orEmpty()
            docs.forEach { d ->
                CloudMapper.docToBusiness(d)?.let { biz ->
                    localRepository.upsertBusinessFromCloud(
                        cloud = biz,
                        currentDeviceId = currentDevId,
                        isSecondaryDevice = isSecondaryDevice,
                        isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                        protectedOwnDeviceId = protectedOwnDevId
                    )
                    if (!isOwnWs && (protectedOwnDevId.isBlank() || biz.createdByDeviceId.trim() != protectedOwnDevId)) {
                        DeviceRegistrationManager.recordLinkedBusinessWorkspace(
                            context = context,
                            businessSyncId = biz.syncId,
                            workspaceId = workspaceId,
                            ownerName = wsOwner
                        )
                    }
                }
            }
            localRepository.reconcileSyncRelationships()
        }
        fetchCol("products") { docs ->
            docs.forEach { d -> CloudMapper.docToProduct(d)?.let { localRepository.upsertProductFromCloud(it, currentDevId, isLocalPrimaryAdmin) } }
        }
        fetchCol("parties") { docs ->
            docs.forEach { d -> CloudMapper.docToParty(d)?.let { localRepository.upsertPartyFromCloud(it, currentDevId, isLocalPrimaryAdmin) } }
            localRepository.reconcileSyncRelationships()
        }
        fetchCol("khata_transactions") { docs ->
            docs.forEach { d -> CloudMapper.docToKhataTx(d)?.let { localRepository.upsertKhataTxFromCloud(it, currentDevId, isLocalPrimaryAdmin) } }
        }
        fetchCol("sales") { docs ->
            docs.forEach { d ->
                CloudMapper.docToSaleAndItems(d)?.let { (sale, items) ->
                    localRepository.upsertSaleFromCloud(sale, items, currentDevId, isLocalPrimaryAdmin)
                }
            }
        }
        fetchCol("expenses") { docs ->
            docs.forEach { d -> CloudMapper.docToExpense(d)?.let { localRepository.upsertExpenseFromCloud(it, currentDevId, isLocalPrimaryAdmin) } }
        }
        fetchCol("purchases") { docs ->
            docs.forEach { d ->
                CloudErpMappers.docToPurchaseAndItems(d)?.let { (pur, items) ->
                    localRepository.upsertPurchaseFromCloud(pur, items)
                }
            }
        }
        fetchCol("sale_returns") { docs ->
            docs.forEach { d -> CloudErpMappers.docToSaleReturn(d)?.let { localRepository.upsertSaleReturnFromCloud(it) } }
        }
        fetchCol("purchase_returns") { docs ->
            docs.forEach { d -> CloudErpMappers.docToPurchaseReturn(d)?.let { localRepository.upsertPurchaseReturnFromCloud(it) } }
        }
        fetchCol("stock_movements") { docs ->
            docs.forEach { d -> CloudErpMappers.docToStockMovement(d)?.let { localRepository.upsertStockMovementFromCloud(it) } }
        }
        fetchCol("cash_bank_accounts") { docs ->
            docs.forEach { d -> CloudErpMappers.docToCashBankAccount(d)?.let { localRepository.upsertCashBankAccountFromCloud(it) } }
        }
        fetchCol("cash_bank_transactions") { docs ->
            docs.forEach { d -> CloudErpMappers.docToCashBankTx(d)?.let { localRepository.upsertCashBankTransactionFromCloud(it) } }
        }
        fetchCol("audit_logs") { docs ->
            docs.forEach { d -> CloudErpMappers.docToAuditLog(d)?.let { localRepository.upsertAuditLogFromCloud(it) } }
        }
        fetchCol("diary_entries") { docs ->
            docs.forEach { d -> CloudErpMappers.docToDiaryEntry(d)?.let { localRepository.upsertDiaryEntryFromCloud(it, currentDevId) } }
        }
        if (anyPulled) {
            localRepository.reconcileSyncRelationships()
        }
        return anyPulled
    }

    /**
     * Pulls and safely merges Main Admin's latest Cloud Vault snapshot AND live Firestore collections
     * right after a 2nd device links, refreshing workspace membership & never overwriting newer local records.
     */
    suspend fun syncInitialLinkedWorkspaceBackup(workspaceId: String, currentUid: String): Boolean {
        if (workspaceId.isBlank() || currentUid.isBlank()) return false
        return try {
            val wsRef = firestore.collection("workspaces").document(workspaceId)
            val wsSnap = try {
                retryTransientOp(maxAttempts = 2) { wsRef.get(Source.SERVER).await() }
            } catch (_: Exception) {
                retryTransientOp(maxAttempts = 2) { wsRef.get().await() }
            }
            val ws = wsSnap.toObject(CloudWorkspace::class.java)
            if (ws != null) {
                cacheWorkspace(workspaceId, ws)
            }
            val authInfo = DeviceRegistrationManager.getAuthInfo(context)
            val isOwnWs = (authInfo.ownWorkspaceId.isNotBlank() && workspaceId == authInfo.ownWorkspaceId)
            val protectedOwnDevId = if (isOwnWs) "" else authInfo.ownDeviceId.trim()
            val backupRes = downloadLatestCloudVaultBackup(workspaceId)
            val pair = backupRes.getOrNull()
            if (pair != null) {
                val parsed = BackupManager.parseBackupJson(pair.second)
                if (parsed != null) {
                    localRepository.restoreFromBackup(
                        content = parsed,
                        clearExisting = false,
                        protectedOwnDeviceId = protectedOwnDevId
                    )
                    if (!isOwnWs) {
                        val wsOwner = ws?.ownerName.orEmpty()
                        val pulledBusinesses = (listOfNotNull(parsed.businessProfile) + parsed.allBusinesses).distinctBy { it.syncId }
                        pulledBusinesses.forEach { b ->
                            if (b.syncId.isNotBlank() && (protectedOwnDevId.isBlank() || b.createdByDeviceId.trim() != protectedOwnDevId)) {
                                DeviceRegistrationManager.recordLinkedBusinessWorkspace(
                                    context = context,
                                    businessSyncId = b.syncId,
                                    workspaceId = workspaceId,
                                    ownerName = wsOwner
                                )
                            }
                        }
                    }
                }
            }
            pullAllWorkspaceCollections(workspaceId, currentUid)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "syncInitialLinkedWorkspaceBackup notice: ${e.message}")
            false
        }
    }

    suspend fun uploadEscrowRecoveryVault(
        ownerGmail: String,
        workspaceId: String,
        businessName: String,
        content: BackupContent
    ): Result<String> {
        val currentUser = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("Cloud Sign-In required for Escrow sync"))
        val normEmail = com.example.util.EscrowVaultHelper.normalizeGmail(
            ownerGmail.ifBlank { currentUser.email.orEmpty() }
        )
        if (!com.example.util.EscrowVaultHelper.isValidGmail(normEmail)) {
            return Result.failure(IllegalStateException("Valid Email / Gmail required for Escrow Vault"))
        }
        return try {
            val vaultKey = com.example.util.EscrowVaultHelper.deriveVaultKey(normEmail)
            val json = generateCompactedVaultBackupJson(content)
            if (json.toByteArray(Charsets.UTF_8).size > 940_000) {
                return Result.failure(IllegalStateException("Escrow snapshot cap exceeded; table sync remains active"))
            }
            val safeEmail = truncateUtf8(normEmail, 200)
            val safeWsId = sanitizeFirestoreId(workspaceId.ifBlank { "ws_${currentUser.uid.take(12)}" }, "ws")
            val safeBizName = truncateUtf8(businessName.trim().ifBlank { "IPKbizpro" }, 150)
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "ownerUid" to currentUser.uid,
                "ownerEmail" to safeEmail,
                "workspaceId" to safeWsId,
                "businessName" to safeBizName,
                "snapshotJson" to json,
                "updatedAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                withNetworkTimeout(9_500L) {
                    firestore.collection("recovery_vault").document(vaultKey).set(payload).await()
                }
            } catch (sdkErr: Exception) {
                if (sdkErr is CancellationException) throw sdkErr
                Log.w(TAG, "uploadEscrowRecoveryVault SDK stalled/failed (${sdkErr.message}), falling back to Firestore REST")
                val restRes = FirestoreInviteRestHelper.uploadEscrowVaultViaRest(
                    context = context,
                    user = currentUser,
                    vaultKey = vaultKey,
                    ownerEmail = safeEmail,
                    workspaceId = safeWsId,
                    businessName = safeBizName,
                    snapshotJson = json,
                    updatedAtMillis = now
                )
                if (restRes.isFailure) {
                    throw (restRes.exceptionOrNull() ?: sdkErr)
                }
            }
            Result.success(vaultKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "uploadEscrowRecoveryVault warning: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun downloadEscrowRecoveryVault(ownerGmail: String): Result<Pair<String, String>> {
        val currentUser = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google first to restore via Escrow Vault"))
        val normEmail = com.example.util.EscrowVaultHelper.normalizeGmail(
            ownerGmail.ifBlank { currentUser.email.orEmpty() }
        )
        if (!com.example.util.EscrowVaultHelper.isValidGmail(normEmail)) {
            return Result.failure(IllegalStateException("Valid Gmail required for Escrow recovery"))
        }
        return try {
            val vaultKey = com.example.util.EscrowVaultHelper.deriveVaultKey(normEmail)
            val snap = withNetworkTimeout(9_000L) {
                firestore.collection("recovery_vault").document(vaultKey).get().await()
            }
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("No Escrow backup found for ${com.example.util.EscrowVaultHelper.maskEmailForDisplay(normEmail)}"))
            }
            val json = snap.getString("snapshotJson").orEmpty()
            val bizName = snap.getString("businessName").orEmpty().ifBlank { "Escrow Cloud Vault" }
            if (json.isBlank()) {
                return Result.failure(IllegalStateException("Escrow backup snapshot is empty"))
            }
            Result.success(bizName to json)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "downloadEscrowRecoveryVault failed: ${e.message}")
            Result.failure(e)
        }
    }

    fun startRealtimeSync(
        scope: CoroutineScope,
        workspaceId: String,
        user: FirebaseUser,
        onIncomingPairingRequests: (List<PairingRequest>) -> Unit,
        onDevicesUpdated: (List<LinkedDeviceInfo>) -> Unit,
        onCurrentPermissionChanged: (String) -> Unit,
        onUpdatePolicyReceived: (AppUpdatePolicy) -> Unit = {},
        ownWorkspaceId: String = "",
        onDevicesUpdatedForWorkspace: ((String, List<LinkedDeviceInfo>) -> Unit)? = null
    ) {
        stopAllListeners()
        val cleanOwnWs = ownWorkspaceId.trim()
        if (workspaceId.isBlank() && cleanOwnWs.isBlank()) return
        _syncState.value = CloudSyncState.SYNCING
        if (workspaceId.isNotBlank()) {
            cachedWorkspaceId = workspaceId
        }
        realtimeHandshakeWatchdogJob = scope.launch(Dispatchers.IO) {
            delay(8_500L)
            if (_syncState.value == CloudSyncState.SYNCING) {
                _syncState.value = CloudSyncState.OFFLINE
            }
        }

        val currentUid = user.uid
        val authInfo = DeviceRegistrationManager.getAuthInfo(context)

        fun attachWorkspaceListeners(targetWsId: String, isOwnWs: Boolean) {
            val wsRef = firestore.collection("workspaces").document(targetWsId)

            // 1. Listen to Workspace header (tracks new members, permission roles, and App Force-Update Policy)
            activeListeners += wsRef.addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) {
                    Log.e(TAG, "Workspace listener ($targetWsId) error: ${err.message}")
                    if (err.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE) {
                        _syncState.value = CloudSyncState.OFFLINE
                    } else {
                        _syncState.value = CloudSyncState.FAILED
                        _syncError.value = err.localizedMessage ?: "Cloud listener error"
                    }
                    return@addSnapshotListener
                }
                if (snap != null && snap.exists()) {
                    val ws = snap.toObject(CloudWorkspace::class.java)
                    if (ws != null) {
                        val prevMembers = getCachedWorkspaceFor(targetWsId)?.memberUids ?: emptyList()
                        cacheWorkspace(targetWsId, ws)
                        if (!isOwnWs && ws.ownerEmail.isNotBlank()) {
                            DeviceRegistrationManager.setOriginalAdminGmail(context, ws.ownerEmail)
                        }

                        // Enforce or auto-publish mandatory App Update Policy across all workspace devices
                        if (ws.ownerUid == currentUid && BuildConfig.VERSION_CODE > ws.minRequiredVersionCode) {
                            scope.launch(Dispatchers.IO) {
                                publishWorkspaceUpdatePolicy(
                                    workspaceId = targetWsId,
                                    minRequiredVersionCode = BuildConfig.VERSION_CODE,
                                    latestVersionCode = BuildConfig.VERSION_CODE,
                                    latestVersionName = BuildConfig.VERSION_NAME,
                                    forceUpdate = true,
                                    updateMessage = ws.updateMessage.ifBlank { "برائے مہربانی ایپ کا نیا ورژن (v${BuildConfig.VERSION_NAME}) اپڈیٹ کریں۔" },
                                    downloadUrl = ws.updateDownloadUrl
                                )
                            }
                        } else if (!isOwnWs && (ws.minRequiredVersionCode > 1 || ws.forceUpdate)) {
                            val effective = AppUpdateManager.recordRemotePolicy(
                                context = context,
                                installedVersionCode = BuildConfig.VERSION_CODE,
                                remotePolicy = AppUpdatePolicy(
                                    minRequiredVersionCode = ws.minRequiredVersionCode,
                                    latestVersionCode = maxOf(ws.latestVersionCode, ws.minRequiredVersionCode),
                                    latestVersionName = ws.latestVersionName.ifBlank { BuildConfig.VERSION_NAME },
                                    forceUpdate = ws.forceUpdate,
                                    updateMessage = ws.updateMessage,
                                    downloadUrl = ws.updateDownloadUrl,
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                            )
                            onUpdatePolicyReceived(effective)
                        }

                        // If admin sees new/unpropagated members (even joined while Admin was offline), propagate historical records
                        if (isOwnWs && ws.ownerUid == currentUid && ws.memberUids.isNotEmpty()) {
                            val memberHash = ws.memberUids.sorted().joinToString(",")
                            val prevPropHash = syncPrefs.getString("propagated_members_$targetWsId", "") ?: ""
                            if (ws.memberUids.size > prevMembers.size || memberHash != prevPropHash) {
                                scope.launch(Dispatchers.IO) {
                                    val ok = propagateMemberUids(targetWsId, currentUid, ws.memberUids)
                                    if (ok) {
                                        syncPrefs.edit().putString("propagated_members_$targetWsId", memberHash).apply()
                                    }
                                }
                            }
                        }
                        // If non-admin on linked workspace, reflect workspace role updates
                        if (!isOwnWs && ws.ownerUid != currentUid) {
                            val roleInWs = ws.memberRoles[currentUid]
                            if (roleInWs == DeviceAuthInfo.PERMISSION_READ_ONLY || roleInWs == DeviceAuthInfo.PERMISSION_READ_WRITE) {
                                DeviceRegistrationManager.updateCurrentDevicePermission(context, roleInWs)
                                onCurrentPermissionChanged(roleInWs)
                            }
                        }
                        if (!snap.metadata.isFromCache) {
                            _syncState.value = CloudSyncState.SYNCED
                            _syncError.value = null
                            recordLastSyncSuccess()
                        }
                    }
                }
            }

            val devIdForWs = if (isOwnWs) authInfo.ownDeviceId.ifBlank { authInfo.deviceId } else authInfo.deviceId

            // 2. Listen to Linked Devices subcollection
            activeListeners += wsRef.collection("devices")
                .whereArrayContains("memberUids", currentUid)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "Devices listener ($targetWsId) error: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap != null) {
                        val devList = snap.documents.mapNotNull { d ->
                            val cDev = d.toObject(CloudWorkspaceDevice::class.java) ?: return@mapNotNull null
                            LinkedDeviceInfo(
                                deviceId = cDev.deviceId,
                                deviceName = cDev.deviceName,
                                deviceRole = if (cDev.deviceRole == DeviceAuthInfo.ROLE_PRIMARY) {
                                    "Admin / Master Device"
                                } else if (cDev.permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) {
                                    "Viewer (Read-Only)"
                                } else {
                                    "Counter Staff (Full Control)"
                                },
                                phoneNumber = cDev.phoneNumber,
                                linkedAt = cDev.linkedAtMillis,
                                lastActive = cDev.lastActiveAtMillis,
                                isCurrentDevice = (cDev.deviceId == devIdForWs || cDev.deviceId == authInfo.deviceId),
                                model = cDev.model,
                                permissionMode = cDev.permissionMode,
                                ownerUid = cDev.ownerUid,
                                active = cDev.active,
                                userName = cDev.userName,
                                userGmail = cDev.userGmail,
                                canRestoreDeleted = cDev.canRestoreDeleted || (cDev.deviceRole == DeviceAuthInfo.ROLE_PRIMARY),
                                canPermanentDelete = cDev.canPermanentDelete || (cDev.deviceRole == DeviceAuthInfo.ROLE_PRIMARY)
                            )
                        }
                        DeviceRegistrationManager.saveLinkedDevicesForWorkspace(context, targetWsId, devList)
                        onDevicesUpdatedForWorkspace?.invoke(targetWsId, devList)
                        if (targetWsId == workspaceId) {
                            onDevicesUpdated(devList)
                        }

                        // Track exact per-device permissionMode, canRestoreDeleted & canPermanentDelete on linked workspace
                        val myDeviceDoc = devList.find { it.deviceId == authInfo.deviceId }
                        if (!isOwnWs && myDeviceDoc != null && authInfo.deviceRole == DeviceAuthInfo.ROLE_SECONDARY) {
                            val perm = myDeviceDoc.permissionMode
                            val canRes = myDeviceDoc.canRestoreDeleted && perm != DeviceAuthInfo.PERMISSION_READ_ONLY
                            val canPermDel = myDeviceDoc.canPermanentDelete && perm != DeviceAuthInfo.PERMISSION_READ_ONLY
                            val prevAuth = DeviceRegistrationManager.getAuthInfo(context)
                            DeviceRegistrationManager.updateCurrentDevicePermission(context, perm)
                            DeviceRegistrationManager.updateCurrentDeviceRestorePermission(context, canRes)
                            DeviceRegistrationManager.updateCurrentDevicePermanentDeletePermission(context, canPermDel)
                            if (prevAuth.permissionMode != perm ||
                                prevAuth.canRestoreDeleted != canRes ||
                                prevAuth.canPermanentDelete != canPermDel
                            ) {
                                onCurrentPermissionChanged(perm)
                            }
                        }
                    }
                }

            // 3. Listen to Incoming Remote Pairing Requests on own workspace (even if Device B is also linked to Shop A)
            if (isOwnWs) {
                activeListeners += wsRef.collection("pairing_requests")
                    .whereEqualTo("adminUid", currentUid)
                    .addSnapshotListener { snap, err ->
                        if (err != null) {
                            Log.w(TAG, "Pairing requests listener ($targetWsId) error: ${err.message}")
                            return@addSnapshotListener
                        }
                        if (snap != null) {
                            val pending = snap.documents.mapNotNull { doc ->
                                val req = doc.toObject(CloudPairingRequest::class.java) ?: return@mapNotNull null
                                val reqDevId = req.deviceId.trim()
                                val isSelfDevice = (reqDevId.isNotBlank() && (reqDevId == authInfo.deviceId.trim() || reqDevId == authInfo.ownDeviceId.trim())) ||
                                    (reqDevId.isBlank() && req.requesterUid == currentUid)
                                if (req.status == PairingRequest.STATUS_PENDING && !isSelfDevice) {
                                    PairingRequest(
                                        requestId = req.requestId,
                                        requestingDeviceName = req.deviceName,
                                        phoneNumber = req.phoneNumber,
                                        otpCode = "",
                                        status = req.status,
                                        deviceModel = req.deviceModel,
                                        requestedRole = req.requestedRole,
                                        businessName = getCachedWorkspaceFor(targetWsId)?.businessName ?: authInfo.businessName,
                                        requesterUid = req.requesterUid,
                                        requesterDeviceId = req.deviceId,
                                        workspaceId = req.workspaceId
                                    )
                                } else null
                            }.distinctBy { it.requesterDeviceId.ifBlank { it.requestId } }
                            onIncomingPairingRequests(pending)
                        }
                    }
            }

            // 4. Listen to all 15 synced business data subcollections
            fun listenCollection(colName: String, onDocs: suspend (List<DocumentSnapshot>) -> Unit) {
                activeListeners += wsRef.collection(colName)
                    .whereArrayContains("memberUids", currentUid)
                    .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                        if (err != null) {
                            Log.w(TAG, "Sync listener ($targetWsId/$colName) error: ${err.message}")
                            return@addSnapshotListener
                        }
                        if (snap != null) {
                            scope.launch(Dispatchers.IO) {
                                onDocs(snap.documents)
                                if (!snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()) {
                                    _syncState.value = CloudSyncState.SYNCED
                                    _syncError.value = null
                                    recordLastSyncSuccess()
                                }
                            }
                        }
                    }
            }

            val isSecondaryDevice = !isOwnWs
            val isLocalPrimaryAdmin = isOwnWs
            val protectedOwnDevId = if (isOwnWs) "" else authInfo.ownDeviceId.trim()
            listenCollection("deleted_tombstones") { docs ->
                val tombstones = docs.mapNotNull { CloudMapper.docToTombstone(it) }
                if (tombstones.isNotEmpty()) {
                    localRepository.applyRemoteTombstones(tombstones)
                }
            }
            listenCollection("businesses") { docs ->
                val wsOwner = getCachedWorkspaceFor(targetWsId)?.ownerName.orEmpty()
                docs.forEach { d ->
                    CloudMapper.docToBusiness(d)?.let { biz ->
                        localRepository.upsertBusinessFromCloud(
                            cloud = biz,
                            currentDeviceId = devIdForWs,
                            isSecondaryDevice = isSecondaryDevice,
                            isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                            protectedOwnDeviceId = protectedOwnDevId
                        )
                        if (!isOwnWs && (protectedOwnDevId.isBlank() || biz.createdByDeviceId.trim() != protectedOwnDevId)) {
                            DeviceRegistrationManager.recordLinkedBusinessWorkspace(
                                context = context,
                                businessSyncId = biz.syncId,
                                workspaceId = targetWsId,
                                ownerName = wsOwner
                            )
                        }
                    }
                }
                localRepository.reconcileSyncRelationships()
            }
            listenCollection("products") { docs ->
                docs.forEach { d -> CloudMapper.docToProduct(d)?.let { localRepository.upsertProductFromCloud(it, devIdForWs, isLocalPrimaryAdmin) } }
            }
            listenCollection("parties") { docs ->
                docs.forEach { d -> CloudMapper.docToParty(d)?.let { localRepository.upsertPartyFromCloud(it, devIdForWs, isLocalPrimaryAdmin) } }
                localRepository.reconcileSyncRelationships()
            }
            listenCollection("khata_transactions") { docs ->
                docs.forEach { d -> CloudMapper.docToKhataTx(d)?.let { localRepository.upsertKhataTxFromCloud(it, devIdForWs, isLocalPrimaryAdmin) } }
            }
            listenCollection("sales") { docs ->
                docs.forEach { d ->
                    CloudMapper.docToSaleAndItems(d)?.let { (sale, items) ->
                        localRepository.upsertSaleFromCloud(sale, items, devIdForWs, isLocalPrimaryAdmin)
                    }
                }
            }
            listenCollection("expenses") { docs ->
                docs.forEach { d -> CloudMapper.docToExpense(d)?.let { localRepository.upsertExpenseFromCloud(it, devIdForWs, isLocalPrimaryAdmin) } }
            }
            listenCollection("purchases") { docs ->
                docs.forEach { d ->
                    CloudErpMappers.docToPurchaseAndItems(d)?.let { (pur, items) ->
                        localRepository.upsertPurchaseFromCloud(pur, items)
                    }
                }
            }
            listenCollection("sale_returns") { docs ->
                docs.forEach { d -> CloudErpMappers.docToSaleReturn(d)?.let { localRepository.upsertSaleReturnFromCloud(it) } }
            }
            listenCollection("purchase_returns") { docs ->
                docs.forEach { d -> CloudErpMappers.docToPurchaseReturn(d)?.let { localRepository.upsertPurchaseReturnFromCloud(it) } }
            }
            listenCollection("stock_movements") { docs ->
                docs.forEach { d -> CloudErpMappers.docToStockMovement(d)?.let { localRepository.upsertStockMovementFromCloud(it) } }
            }
            listenCollection("cash_bank_accounts") { docs ->
                docs.forEach { d -> CloudErpMappers.docToCashBankAccount(d)?.let { localRepository.upsertCashBankAccountFromCloud(it) } }
            }
            listenCollection("cash_bank_transactions") { docs ->
                docs.forEach { d -> CloudErpMappers.docToCashBankTx(d)?.let { localRepository.upsertCashBankTransactionFromCloud(it) } }
            }
            listenCollection("audit_logs") { docs ->
                docs.forEach { d -> CloudErpMappers.docToAuditLog(d)?.let { localRepository.upsertAuditLogFromCloud(it) } }
            }
            listenCollection("diary_entries") { docs ->
                docs.forEach { d -> CloudErpMappers.docToDiaryEntry(d)?.let { localRepository.upsertDiaryEntryFromCloud(it, devIdForWs) } }
            }
        }

        if (workspaceId.isNotBlank()) {
            val primaryIsOwn = (cleanOwnWs.isNotBlank() && workspaceId == cleanOwnWs) ||
                (authInfo.isPrimaryAdmin && cleanOwnWs.isBlank())
            attachWorkspaceListeners(workspaceId, isOwnWs = primaryIsOwn)
        }
        if (cleanOwnWs.isNotBlank() && cleanOwnWs != workspaceId) {
            attachWorkspaceListeners(cleanOwnWs, isOwnWs = true)
        }
    }

    // =========================================================================
    // PUSH LOCAL PENDING MUTATIONS TO FIRESTORE (RESPECTS READ-ONLY & CREATEDAT)
    // =========================================================================

    suspend fun pushPendingChanges(
        workspaceId: String,
        currentUid: String,
        forceSecondaryMode: Boolean = false
    ): Boolean {
        if (workspaceId.isBlank()) {
            _syncState.value = CloudSyncState.FAILED
            _syncError.value = "Workspace ID missing — please reconnect your account"
            return false
        }
        val auth = DeviceRegistrationManager.getAuthInfo(context)
        val isOwnWorkspace = !forceSecondaryMode && (
            (auth.hasOwnMainAccount && auth.ownWorkspaceId.isNotBlank() && workspaceId == auth.ownWorkspaceId) ||
                (auth.isPrimaryAdmin && auth.ownWorkspaceId.isBlank() && workspaceId == auth.workspaceId)
            )
        val effectiveCanWrite = isOwnWorkspace || auth.canWriteData
        if (!effectiveCanWrite) {
            Log.i(TAG, "Skipping cloud push ($workspaceId): current device is Read-Only")
            return true
        }

        _syncState.value = CloudSyncState.SYNCING
        var finalSyncState: CloudSyncState? = null
        return try {
            val wsRef = firestore.collection("workspaces").document(workspaceId)
            val wsSnap = retryTransientOp { wsRef.get().await() }
            var ws = wsSnap.toObject(CloudWorkspace::class.java) ?: getCachedWorkspaceFor(workspaceId)
            if ((ws == null || !ws.memberUids.contains(currentUid)) && wsSnap.metadata.isFromCache) {
                try {
                    val serverWsSnap = retryTransientOp(maxAttempts = 2) { wsRef.get(Source.SERVER).await() }
                    serverWsSnap.toObject(CloudWorkspace::class.java)?.let { ws = it }
                } catch (_: Exception) {
                }
            }
            val currentUser = try { com.google.firebase.Firebase.auth.currentUser } catch (_: Exception) { null }
            if (isOwnWorkspace && ws != null && currentUser != null && currentUser.uid == currentUid &&
                ws!!.ownerUid != currentUid &&
                ws!!.ownerEmail.equals(currentUser.email, ignoreCase = true)
            ) {
                val recoveredId = findWorkspaceForRecovery(currentUser, auth.phoneNumber).getOrNull()
                if (!recoveredId.isNullOrBlank()) {
                    ws = getCachedWorkspaceFor(recoveredId) ?: cachedWorkspace ?: ws
                }
            }
            if (ws == null && isOwnWorkspace) {
                if (currentUser != null && currentUser.uid == currentUid) {
                    val ownDev = auth.ownDeviceId.ifBlank { auth.deviceId }
                    val healedId = ensureAdminWorkspace(
                        user = currentUser,
                        phone = auth.phoneNumber,
                        ownerName = auth.ownerName,
                        businessName = auth.businessName.ifBlank { "IPKbizpro" },
                        deviceId = ownDev,
                        deviceName = "Main Phone (Admin)"
                    ).getOrNull()
                    if (!healedId.isNullOrBlank()) {
                        ws = retryTransientOp {
                            firestore.collection("workspaces").document(healedId).get().await()
                                .toObject(CloudWorkspace::class.java)
                        } ?: getCachedWorkspaceFor(healedId) ?: cachedWorkspace
                    }
                }
            }
            if (ws == null) {
                val resolvedOffline = wsSnap.metadata.isFromCache
                finalSyncState = if (resolvedOffline) CloudSyncState.OFFLINE else CloudSyncState.FAILED
                _syncState.value = finalSyncState
                _syncError.value = if (resolvedOffline) {
                    "انٹرنیٹ یا کلاؤڈ سرور تک رسائی نہیں — مقامی بیک اپ اور Wi-Fi LAN چیک دستیاب ہے۔"
                } else {
                    "کلاؤڈ ورک اسپیس ابھی دستیاب نہیں — انٹرنیٹ چیک کریں یا دوبارہ لنک کریں۔"
                }
                return false
            }
            cacheWorkspace(workspaceId, ws!!)

            val adminUid = ws!!.ownerUid
            val memberUids = (ws!!.memberUids + adminUid).distinct().take(60)
            val isMemberOnServer = (currentUid == adminUid) || ws!!.memberUids.contains(currentUid)
            if (!isMemberOnServer) {
                finalSyncState = CloudSyncState.FAILED
                _syncState.value = CloudSyncState.FAILED
                _syncError.value = "کلاؤڈ ورک اسپیس ممبرشپ مکمل نہیں: مین موبائل سے QR یا OTP لنک دوبارہ کریں (مقامی اور Wi-Fi بیک اپ فعال ہے)۔"
                return false
            }

            var allSucceeded = true
            var sawTransientFailure = false
            var consecutiveTransientFailures = 0
            var abortFastForOffline = false
            var firstFailureReason: String? = null

            // Helper to safely set vs update so `createdAt` is never mutated on updates
            // Preserves existing doc memberUids for non-admin updates so `incoming().memberUids == existing().memberUids` in firestore.rules never fails.
            suspend fun pushDoc(
                collection: String,
                syncId: String,
                buildMap: (includeCreatedAt: Boolean, effectiveMembers: List<String>) -> Map<String, Any>
            ): Pair<Boolean, String?> {
                if (abortFastForOffline) {
                    return Pair(false, null)
                }
                val safeId = sanitizeFirestoreId(syncId, collection.take(3))
                val ref = wsRef.collection(collection).document(safeId)
                return try {
                    val existingSnap = retryTransientOp {
                        if (collection == "audit_logs") {
                            try {
                                ref.get(Source.SERVER).await()
                            } catch (_: Exception) {
                                ref.get().await()
                            }
                        } else {
                            ref.get().await()
                        }
                    }
                    if (!existingSnap.exists()) {
                        try {
                            retryTransientOp { ref.set(buildMap(true, memberUids)).await() }
                        } catch (pe: FirebaseFirestoreException) {
                            if (collection == "audit_logs" && pe.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                // Check if already created on server (audit_logs disallows update in rules)
                                val confirmedOnServer = try {
                                    withNetworkTimeout(5_000L) {
                                        ref.get(Source.SERVER).await().exists()
                                    }
                                } catch (_: Exception) {
                                    false
                                }
                                if (confirmedOnServer) {
                                    consecutiveTransientFailures = 0
                                    return Pair(true, null)
                                }
                            }
                            throw pe
                        }
                    } else {
                        // Audit logs are immutable append-only on Firestore (`allow update: if false;`)
                        if (collection == "audit_logs") {
                            consecutiveTransientFailures = 0
                            return Pair(true, null)
                        }
                        @Suppress("UNCHECKED_CAST")
                        val existingDocMembers = (existingSnap.get("memberUids") as? List<String>)?.takeIf { it.isNotEmpty() }
                        val effectiveMembers = if (currentUid != adminUid && existingDocMembers != null) {
                            existingDocMembers
                        } else {
                            memberUids
                        }
                        // Main Admin or admin-authorized devices (canRecoverDeleted) may restore deleted: true -> false
                        val existingDeleted = existingSnap.getBoolean("deleted") == true
                        val map = buildMap(false, effectiveMembers)
                        val incomingDeleted = map["deleted"] == true
                        if (existingDeleted && !incomingDeleted && currentUid != adminUid && !isOwnWorkspace && !auth.canRecoverDeleted) {
                            return Pair(false, "ڈیلیٹ ریکارڈ واپس لانے کے لیے مین ایڈمن کی منظوری ضروری ہے")
                        }
                        try {
                            retryTransientOp { ref.update(map).await() }
                        } catch (nf: FirebaseFirestoreException) {
                            if (nf.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                                retryTransientOp { ref.set(buildMap(true, memberUids)).await() }
                            } else {
                                throw nf
                            }
                        }
                    }
                    consecutiveTransientFailures = 0
                    Pair(true, null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val classified = CloudSyncErrorClassifier.classify(
                        t = e,
                        isMemberInWorkspace = isMemberOnServer,
                        isReadOnly = !effectiveCanWrite
                    )
                    Log.w(TAG, "pushDoc failed ($collection/$safeId): ${e.message}")
                    allSucceeded = false
                    if (classified.isOfflineOrTransient) {
                        sawTransientFailure = true
                        consecutiveTransientFailures++
                        if (consecutiveTransientFailures >= 2) {
                            // Internet is unreachable or timed out repeatedly; keep remaining rows PENDING for fast LAN/retry fallback
                            abortFastForOffline = true
                        }
                    }
                    if (firstFailureReason == null) firstFailureReason = classified.userFriendlyMessage
                    Pair(false, if (classified.isOfflineOrTransient) null else classified.userFriendlyMessage)
                }
            }

            // Dual-Profile Isolation: keep Own Business records in Own Workspace and Linked Business records in Linked Workspace
            val excludedBizSyncIds = localRepository.getAllBusinessesSnapshot()
                .filter { b ->
                    val creatorDevId = b.createdByDeviceId.trim()
                    val canManageLocal = DeviceRegistrationManager.canDeviceManageBusiness(b, auth)
                    if (isOwnWorkspace) {
                        !canManageLocal || (b.syncId.isNotBlank() && b.syncId in auth.linkedBusinessSyncIds)
                    } else {
                        (auth.ownDeviceId.isNotBlank() && creatorDevId == auth.ownDeviceId.trim()) ||
                            (auth.hasOwnMainAccount && b.syncId.isNotBlank() && b.syncId !in auth.linkedBusinessSyncIds)
                    }
                }
                .map { it.syncId }
                .filter { it.isNotBlank() }
                .toSet()

            // 0. Permanent Deletion Tombstones & Target Document Removal (Admin authority)
            fun targetCollectionForTombstone(entityType: String): String? = when (entityType) {
                DeletionTombstone.TYPE_BUSINESS -> "businesses"
                DeletionTombstone.TYPE_PRODUCT -> "products"
                DeletionTombstone.TYPE_PARTY -> "parties"
                DeletionTombstone.TYPE_KHATA -> "khata_transactions"
                DeletionTombstone.TYPE_SALE -> "sales"
                DeletionTombstone.TYPE_EXPENSE -> "expenses"
                DeletionTombstone.TYPE_DIARY -> "diary_entries"
                DeletionTombstone.TYPE_PURCHASE -> "purchases"
                DeletionTombstone.TYPE_SALE_RETURN -> "sale_returns"
                DeletionTombstone.TYPE_PURCHASE_RETURN -> "purchase_returns"
                else -> null
            }

            val canPermanentDeleteInCloud = (isOwnWorkspace && currentUid == adminUid) ||
                (!isOwnWorkspace && effectiveCanWrite && auth.canPermanentDeleteItems && ws!!.permanentDeleteUids.contains(currentUid))

            if (canPermanentDeleteInCloud) {
                for (tomb in localRepository.getPendingSyncTombstones()) {
                    if (abortFastForOffline) break
                    if (tomb.businessSyncId.isNotBlank() && tomb.businessSyncId in excludedBizSyncIds) continue
                    val (tombOk, tombErr) = pushDoc("deleted_tombstones", tomb.syncId) { inc, effMembers ->
                        CloudMapper.tombstoneToMap(tomb, workspaceId, adminUid, effMembers, inc)
                    }
                    if (!tombOk) {
                        if (tombErr != null) localRepository.markTombstoneFailed(tomb.syncId, tombErr)
                        continue
                    }
                    val targetCol = targetCollectionForTombstone(tomb.entityType)
                    var deleteConfirmed = true
                    var deleteErrMsg: String? = null
                    if (targetCol != null) {
                        val safeTargetId = sanitizeFirestoreId(tomb.syncId, targetCol.take(3))
                        try {
                            retryTransientOp {
                                wsRef.collection(targetCol).document(safeTargetId).delete().await()
                            }
                        } catch (fe: FirebaseFirestoreException) {
                            if (fe.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                                // Already absent on server -> treat as clean success
                                deleteConfirmed = true
                            } else {
                                val classified = CloudSyncErrorClassifier.classify(fe, isMemberOnServer, !effectiveCanWrite)
                                deleteConfirmed = false
                                allSucceeded = false
                                if (classified.isOfflineOrTransient) {
                                    sawTransientFailure = true
                                    consecutiveTransientFailures++
                                    if (consecutiveTransientFailures >= 2) abortFastForOffline = true
                                } else {
                                    deleteErrMsg = classified.userFriendlyMessage
                                }
                                if (firstFailureReason == null) firstFailureReason = classified.userFriendlyMessage
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (ex: Exception) {
                            val classified = CloudSyncErrorClassifier.classify(ex, isMemberOnServer, !effectiveCanWrite)
                            deleteConfirmed = false
                            allSucceeded = false
                            if (classified.isOfflineOrTransient) {
                                sawTransientFailure = true
                                consecutiveTransientFailures++
                                if (consecutiveTransientFailures >= 2) abortFastForOffline = true
                            } else {
                                deleteErrMsg = classified.userFriendlyMessage
                            }
                            if (firstFailureReason == null) firstFailureReason = classified.userFriendlyMessage
                        }
                    }
                    if (deleteConfirmed) {
                        localRepository.markTombstoneSynced(tomb.syncId)
                    } else if (deleteErrMsg != null) {
                        localRepository.markTombstoneFailed(tomb.syncId, deleteErrMsg)
                    }
                }
            }

            // 1. Businesses (Secondary devices must NEVER upload default local or private businesses to Admin workspace)
            for (biz in localRepository.getPendingSyncBusinesses()) {
                if (abortFastForOffline) break
                if (biz.syncId in excludedBizSyncIds) continue
                if (!isOwnWorkspace) {
                    localRepository.markBusinessSynced(biz.id)
                    continue
                }
                val (ok, err) = pushDoc("businesses", biz.syncId) { inc, effMembers ->
                    CloudMapper.businessToMap(biz, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markBusinessSynced(biz.id)
                else if (err != null) localRepository.markBusinessFailed(biz.id, err)
            }

            // 2. Products
            for (prod in localRepository.getPendingSyncProducts()) {
                if (abortFastForOffline) break
                if (prod.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("products", prod.syncId) { inc, effMembers ->
                    CloudMapper.productToMap(prod, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markProductSynced(prod.id)
                else if (err != null) localRepository.markProductFailed(prod.id, err)
            }

            // 3. Parties
            for (party in localRepository.getPendingSyncParties()) {
                if (abortFastForOffline) break
                if (party.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("parties", party.syncId) { inc, effMembers ->
                    CloudMapper.partyToMap(party, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markPartySynced(party.id)
                else if (err != null) localRepository.markPartyFailed(party.id, err)
            }

            // 4. Khata Transactions
            for (tx in localRepository.getPendingSyncKhataTransactions()) {
                if (abortFastForOffline) break
                if (tx.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("khata_transactions", tx.syncId) { inc, effMembers ->
                    CloudMapper.khataTxToMap(tx, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markKhataTxSynced(tx.id)
                else if (err != null) localRepository.markKhataTxFailed(tx.id, err)
            }

            // 5. Sales & Items
            for (sale in localRepository.getPendingSyncSales()) {
                if (abortFastForOffline) break
                if (sale.businessSyncId in excludedBizSyncIds) continue
                val items = localRepository.getSaleItemsSync(sale.id)
                val (ok, err) = pushDoc("sales", sale.syncId) { inc, effMembers ->
                    CloudMapper.saleToMap(sale, items, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markSaleSynced(sale.id)
                else if (err != null) localRepository.markSaleFailed(sale.id, err)
            }

            // 6. Expenses
            for (exp in localRepository.getPendingSyncExpenses()) {
                if (abortFastForOffline) break
                if (exp.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("expenses", exp.syncId) { inc, effMembers ->
                    CloudMapper.expenseToMap(exp, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markExpenseSynced(exp.id)
                else if (err != null) localRepository.markExpenseFailed(exp.id, err)
            }

            // 7. Purchases & Items
            for (pur in localRepository.getPendingSyncPurchases()) {
                if (abortFastForOffline) break
                if (pur.businessSyncId in excludedBizSyncIds) continue
                val items = localRepository.getPurchaseItemsSync(pur.id)
                val (ok, err) = pushDoc("purchases", pur.syncId) { inc, effMembers ->
                    CloudErpMappers.purchaseToMap(pur, items, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markPurchaseSynced(pur.id)
                else if (err != null) localRepository.markPurchaseFailed(pur.id, err)
            }

            // 8. Sale Returns
            for (ret in localRepository.getPendingSyncSaleReturns()) {
                if (abortFastForOffline) break
                if (ret.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("sale_returns", ret.syncId) { inc, effMembers ->
                    CloudErpMappers.saleReturnToMap(ret, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markSaleReturnSynced(ret.id)
                else if (err != null) localRepository.markSaleReturnFailed(ret.id, err)
            }

            // 9. Purchase Returns
            for (ret in localRepository.getPendingSyncPurchaseReturns()) {
                if (abortFastForOffline) break
                if (ret.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("purchase_returns", ret.syncId) { inc, effMembers ->
                    CloudErpMappers.purchaseReturnToMap(ret, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markPurchaseReturnSynced(ret.id)
                else if (err != null) localRepository.markPurchaseReturnFailed(ret.id, err)
            }

            // 10. Stock Movements
            for (mv in localRepository.getPendingSyncStockMovements()) {
                if (abortFastForOffline) break
                if (mv.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("stock_movements", mv.syncId) { inc, effMembers ->
                    CloudErpMappers.stockMovementToMap(mv, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markStockMovementSynced(mv.id)
                else if (err != null) localRepository.markStockMovementFailed(mv.id, err)
            }

            // 11. Cash & Bank Accounts
            for (acc in localRepository.getPendingSyncCashBankAccounts()) {
                if (abortFastForOffline) break
                if (acc.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("cash_bank_accounts", acc.syncId) { inc, effMembers ->
                    CloudErpMappers.cashBankAccountToMap(acc, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markCashBankAccountSynced(acc.id)
                else if (err != null) localRepository.markCashBankAccountFailed(acc.id, err)
            }

            // 12. Cash & Bank Transactions
            for (tx in localRepository.getPendingSyncCashBankTransactions()) {
                if (abortFastForOffline) break
                if (tx.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("cash_bank_transactions", tx.syncId) { inc, effMembers ->
                    CloudErpMappers.cashBankTxToMap(tx, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markCashBankTransactionSynced(tx.id)
                else if (err != null) localRepository.markCashBankTransactionFailed(tx.id, err)
            }

            // 13. Audit Logs
            for (log in localRepository.getPendingSyncAuditLogs()) {
                if (abortFastForOffline) break
                if (log.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("audit_logs", log.syncId) { inc, effMembers ->
                    CloudErpMappers.auditLogToMap(log, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markAuditLogSynced(log.id)
                else if (err != null) localRepository.markAuditLogFailed(log.id, err)
            }

            // 14. Business Diary & Reminders
            for (entry in localRepository.getPendingSyncDiaryEntries()) {
                if (abortFastForOffline) break
                if (entry.businessSyncId in excludedBizSyncIds) continue
                val (ok, err) = pushDoc("diary_entries", entry.syncId) { inc, effMembers ->
                    CloudErpMappers.diaryEntryToMap(entry, workspaceId, adminUid, effMembers, inc)
                }
                if (ok) localRepository.markDiaryEntrySynced(entry.id)
                else if (err != null) localRepository.markDiaryEntryFailed(entry.id)
            }

            // If Admin has other linked devices, ensure any newly added members are propagated reliably
            if (isOwnWorkspace && currentUid == adminUid && memberUids.size > 1 && !abortFastForOffline) {
                val memberHash = memberUids.sorted().joinToString(",")
                val prevPropHash = syncPrefs.getString("propagated_members_$workspaceId", "") ?: ""
                if (memberHash != prevPropHash) {
                    val propOk = propagateMemberUids(workspaceId, currentUid, memberUids)
                    if (propOk) {
                        syncPrefs.edit().putString("propagated_members_$workspaceId", memberHash).apply()
                    }
                }
            }

            if (allSucceeded) {
                finalSyncState = CloudSyncState.SYNCED
                _syncState.value = CloudSyncState.SYNCED
                _syncError.value = null
                recordLastSyncSuccess()
            } else {
                finalSyncState = if (sawTransientFailure) CloudSyncState.OFFLINE else CloudSyncState.FAILED
                _syncState.value = finalSyncState
                _syncError.value = if (sawTransientFailure) null else (firstFailureReason ?: "کچھ ریکارڈز سنک نہ ہو سکے — دوبارہ کوشش دستیاب ہے")
            }
            allSucceeded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "pushPendingChanges failed", e)
            val classified = CloudSyncErrorClassifier.classify(
                t = e,
                isMemberInWorkspace = cachedWorkspace?.memberUids?.contains(currentUid) != false,
                isReadOnly = !auth.canWriteData
            )
            finalSyncState = if (classified.isOfflineOrTransient) CloudSyncState.OFFLINE else CloudSyncState.FAILED
            _syncState.value = finalSyncState
            _syncError.value = if (classified.isOfflineOrTransient) null else classified.userFriendlyMessage
            false
        } finally {
            cancelHandshakeWatchdog()
            if (_syncState.value == CloudSyncState.SYNCING) {
                _syncState.value = finalSyncState ?: CloudSyncState.OFFLINE
            }
        }
    }
}
