package com.example.util

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import com.example.data.BackupManager
import com.example.data.DeviceAuthInfo
import com.example.data.VyaparRepository
import com.example.data.entity.BusinessProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

data class LanSyncUiState(
    val isRunning: Boolean = false,
    val discoveredPeersCount: Int = 0,
    val lastLanSyncAt: Long = 0L,
    val isSyncingNow: Boolean = false,
    val lastMergedRecords: Int = 0,
    val statusMessage: String = "Cloud & Local Storage Sync Active"
)

data class LanFallbackResult(
    val peersDiscovered: Int,
    val peersSynced: Int,
    val mergedRecords: Int,
    val syncedAllMatched: Boolean,
    val statusMessage: String
)

/**
 * Computes strictly authorized business syncIds eligible for local LAN sync on this device.
 * - Main Admin: owns all active non-counter-owned businesses not in linkedBusinessSyncIds.
 * - Linked Secondary Device: syncs strictly its authorized linked business(es) (+ legacy shared fallback when linkedBusinessSyncIds is empty),
 *   never exposing private counter profiles across unrelated shops.
 */
fun computeAuthorizedLanBusinessSyncIds(
    allBusinesses: List<BusinessProfile>,
    auth: DeviceAuthInfo
): Set<String> {
    if (!auth.isRegistered) return emptySet()
    val active = allBusinesses.filter { !it.isDeleted && it.syncId.isNotBlank() }
    if (auth.isPrimaryAdmin) {
        return active.filter { biz ->
            val creator = biz.createdByDeviceId.trim()
            val isLinkedExternal = biz.syncId in auth.linkedBusinessSyncIds
            val isCounterPrivate = creator.startsWith("dev_counter") && creator != auth.deviceId.trim()
            !isLinkedExternal && !isCounterPrivate
        }.map { it.syncId }.toSet()
    }

    val result = mutableSetOf<String>()
    val myDevId = auth.deviceId.trim()
    val ownDevId = auth.ownDeviceId.trim()
    if (auth.linkedBusinessSyncIds.isNotEmpty()) {
        active.filter { it.syncId in auth.linkedBusinessSyncIds }.forEach { result.add(it.syncId) }
    } else {
        // Legacy secondary pairing fallback: include non-deleted businesses not exclusively owned by this counter device
        active.filter { biz ->
            val creator = biz.createdByDeviceId.trim()
            val isPrivateCounter = (ownDevId.isNotBlank() && creator == ownDevId) ||
                (myDevId.isNotBlank() && creator == myDevId)
            !isPrivateCounter
        }.forEach { result.add(it.syncId) }
    }
    // Also allow syncing Case 1's own created business ONLY if peer shares that exact businessSyncId
    if (auth.hasOwnMainAccount && ownDevId.isNotBlank()) {
        active.filter { it.createdByDeviceId.trim() == ownDevId }.forEach { result.add(it.syncId) }
    }
    return result
}

fun intersectAuthorizedLanBusinesses(
    localAuthorizedIds: Set<String>,
    peerAuthorizedIds: Set<String>
): Set<String> {
    if (localAuthorizedIds.isEmpty() || peerAuthorizedIds.isEmpty()) return emptySet()
    return localAuthorizedIds.intersect(peerAuthorizedIds)
}

/**
 * Local Wi-Fi / LAN Auto-Connect & Bidirectional Offline Sync Engine.
 * Discovers peers running IPKbizpro on the same Wi-Fi/Hotspot via NsdManager (`_ipkbizpro._tcp.`),
 * compares per-business digests across all authorized businesses (even when switched to another profile),
 * and exchanges scoped deltas directly over TCP without requiring Internet or Gmail backup.
 */
class LanAutoSyncManager(
    private val context: Context,
    private val repository: VyaparRepository,
    private val authProvider: () -> DeviceAuthInfo,
    private val scope: CoroutineScope,
    private val onRemoteMerged: () -> Unit = {}
) {
    companion object {
        private const val TAG = "LanAutoSyncManager"
        const val IS_LAN_AUTO_SYNC_ENABLED = false
        const val DEFAULT_LAN_PORT = 43251
        private const val SERVICE_TYPE = "_ipkbizpro._tcp."
        private const val PREFIX_HELLO = "HELLO|"
        private const val PREFIX_RESP = "DIGEST_RESP|"
        private const val PREFIX_PUSH = "PUSH_DELTA|"
    }

    private data class PeerEndpoint(
        val serviceName: String,
        val host: String,
        val port: Int,
        var lastSyncedAt: Long = 0L,
        var consecutiveFailures: Int = 0
    )

    private val _state = MutableStateFlow(LanSyncUiState())
    val state: StateFlow<LanSyncUiState> = _state.asStateFlow()

    private val peers = ConcurrentHashMap<String, PeerEndpoint>()
    private val syncMutex = Mutex()
    private val resolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val isResolvingService = AtomicBoolean(false)

    private var nsdManager: NsdManager? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var sweepJob: Job? = null
    @Volatile
    private var started = false
    @Volatile
    private var registeredServiceName = ""

    private fun acquireMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) return
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            val lock = wifi.createMulticastLock("ipkbizpro_lan_sync").apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        } catch (_: Exception) {
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {
        } finally {
            multicastLock = null
        }
    }

    fun start() {
        if (!IS_LAN_AUTO_SYNC_ENABLED) {
            started = false
            _state.value = LanSyncUiState(isRunning = false, statusMessage = "Cloud & Local Storage Sync Active")
            return
        }
        if (started) return
        val auth = authProvider()
        if (!auth.isRegistered) return
        started = true
        acquireMulticastLock()

        acceptJob = scope.launch(Dispatchers.IO) {
            runTcpServer()
        }

        sweepJob = scope.launch(Dispatchers.IO) {
            while (started) {
                delay(12_000L)
                if (discoveryListener == null && nsdManager != null) {
                    startNsdDiscovery()
                }
                if (peers.isNotEmpty()) {
                    syncWithAllPeers(force = false)
                }
            }
        }
    }

    fun stop() {
        started = false
        try {
            acceptJob?.cancel()
            sweepJob?.cancel()
            acceptJob = null
            sweepJob = null
        } catch (_: Exception) {}

        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null

        val mgr = nsdManager
        if (mgr != null) {
            registrationListener?.let { listener ->
                try { mgr.unregisterService(listener) } catch (_: Exception) {}
            }
            discoveryListener?.let { listener ->
                try { mgr.stopServiceDiscovery(listener) } catch (_: Exception) {}
            }
        }
        registrationListener = null
        discoveryListener = null
        peers.clear()
        releaseMulticastLock()
        _state.value = LanSyncUiState(isRunning = false, statusMessage = "Cloud & Local Storage Sync Active")
    }

    fun notifyLocalMutation() {
        if (!IS_LAN_AUTO_SYNC_ENABLED) return
        if (!started && authProvider().isRegistered) {
            start()
        }
        if (peers.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            delay(500L)
            syncWithAllPeers(force = true)
        }
    }

    fun triggerManualSync() {
        if (!IS_LAN_AUTO_SYNC_ENABLED) return
        if (!started && authProvider().isRegistered) {
            start()
        }
        scope.launch(Dispatchers.IO) {
            discoverAndSyncOnce(discoveryWaitMs = 3_500L, force = true)
        }
    }

    suspend fun discoverAndSyncOnce(
        discoveryWaitMs: Long = 3_500L,
        force: Boolean = true
    ): LanFallbackResult = withContext(Dispatchers.IO) {
        if (!IS_LAN_AUTO_SYNC_ENABLED) {
            _state.value = LanSyncUiState(
                isRunning = false,
                discoveredPeersCount = 0,
                isSyncingNow = false,
                statusMessage = "Cloud & Local Storage Sync Active"
            )
            return@withContext LanFallbackResult(
                peersDiscovered = 0,
                peersSynced = 0,
                mergedRecords = 0,
                syncedAllMatched = false,
                statusMessage = "Cloud & Local Storage Sync Active"
            )
        }
        val auth = authProvider()
        if (!auth.isRegistered) {
            return@withContext LanFallbackResult(
                peersDiscovered = 0,
                peersSynced = 0,
                mergedRecords = 0,
                syncedAllMatched = false,
                statusMessage = "Local Wi-Fi LAN Ready (Complete Setup First)"
            )
        }

        if (!started) {
            start()
        } else {
            val socketDead = serverSocket == null || serverSocket?.isClosed == true
            if (socketDead) {
                acceptJob?.cancel()
                acceptJob = scope.launch(Dispatchers.IO) { runTcpServer() }
            } else {
                val port = serverSocket?.localPort ?: 0
                if (port > 0) {
                    if (registrationListener == null) registerNsdService(port)
                    if (discoveryListener == null) startNsdDiscovery()
                }
            }
        }

        _state.value = _state.value.copy(
            isSyncingNow = true,
            statusMessage = "Local Wi-Fi / LAN Par Device Search Ho Rahi Hai (Port $DEFAULT_LAN_PORT)..."
        )
        try {
            if (peers.isEmpty() && discoveryWaitMs > 0L) {
                val deadline = System.currentTimeMillis() + discoveryWaitMs
                while (peers.isEmpty() && System.currentTimeMillis() < deadline) {
                    delay(250L)
                }
            }

            if (peers.isEmpty()) {
                val msg = "No 2nd IPKbizpro device found on local Wi-Fi (Port $DEFAULT_LAN_PORT)"
                _state.value = _state.value.copy(
                    discoveredPeersCount = 0,
                    isSyncingNow = false,
                    statusMessage = msg
                )
                return@withContext LanFallbackResult(
                    peersDiscovered = 0,
                    peersSynced = 0,
                    mergedRecords = 0,
                    syncedAllMatched = false,
                    statusMessage = msg
                )
            }

            var syncedPeers = 0
            var totalMerged = 0
            val snapshot = peers.values.toList()
            for (peer in snapshot) {
                val res = syncWithPeer(peer, force = force)
                if (res.first) syncedPeers++
                totalMerged += res.second
            }

            val remainingPeers = peers.size
            val finalMsg = when {
                syncedPeers > 0 && totalMerged > 0 -> "✅ Wi-Fi LAN Synced ($totalMerged updates across $syncedPeers peer)"
                syncedPeers > 0 -> "✅ Wi-Fi LAN Data Matched ($syncedPeers Peer)"
                remainingPeers > 0 -> "⚠️ Wi-Fi Peer found ($remainingPeers), sync retry pending"
                else -> "No 2nd IPKbizpro device found on local Wi-Fi (Port $DEFAULT_LAN_PORT)"
            }
            _state.value = _state.value.copy(
                discoveredPeersCount = remainingPeers,
                isSyncingNow = false,
                statusMessage = finalMsg
            )
            LanFallbackResult(
                peersDiscovered = remainingPeers,
                peersSynced = syncedPeers,
                mergedRecords = totalMerged,
                syncedAllMatched = syncedPeers > 0 && totalMerged == 0,
                statusMessage = finalMsg
            )
        } finally {
            _state.value = _state.value.copy(isSyncingNow = false)
        }
    }

    fun onNetworkChanged() {
        if (!IS_LAN_AUTO_SYNC_ENABLED) return
        val auth = authProvider()
        if (!auth.isRegistered) return
        acquireMulticastLock()
        if (!started) {
            start()
            return
        }
        val socketDead = serverSocket == null || serverSocket?.isClosed == true
        if (socketDead) {
            acceptJob?.cancel()
            acceptJob = scope.launch(Dispatchers.IO) { runTcpServer() }
        } else {
            val port = serverSocket?.localPort ?: 0
            if (port > 0) {
                if (registrationListener == null) registerNsdService(port)
                if (discoveryListener == null) startNsdDiscovery()
            }
        }
        triggerManualSync()
    }

    private suspend fun runTcpServer() {
        try {
            val ss = try {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(DEFAULT_LAN_PORT), 16)
                }
            } catch (_: Exception) {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(0), 16)
                }
            }
            serverSocket = ss
            val port = ss.localPort
            registerNsdService(port)
            startNsdDiscovery()
            _state.value = _state.value.copy(
                isRunning = true,
                statusMessage = "Wi-Fi LAN Sync Active (Port $port)"
            )
            while (started && !ss.isClosed) {
                val client = try {
                    ss.accept()
                } catch (_: Exception) {
                    null
                } ?: break
                scope.launch(Dispatchers.IO) {
                    handleIncomingClient(client)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "LAN server stopped: ${e.message}")
            _state.value = _state.value.copy(
                isRunning = false,
                statusMessage = "Wi-Fi / LAN Idle"
            )
        }
    }

    private fun registerNsdService(port: Int) {
        try {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val auth = authProvider()
            val suffix = auth.deviceId.takeLast(6).ifBlank { (1000..9999).random().toString() }
            val svcName = "IPKBizPro_$suffix"
            registeredServiceName = svcName

            val info = NsdServiceInfo().apply {
                serviceName = svcName
                serviceType = SERVICE_TYPE
                setPort(port)
            }

            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(nsdServiceInfo: NsdServiceInfo) {
                    registeredServiceName = nsdServiceInfo.serviceName
                }
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    registrationListener = null
                }
                override fun onServiceUnregistered(arg0: NsdServiceInfo) {
                    registrationListener = null
                }
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(TAG, "NSD registration skipped: ${e.message}")
            registrationListener = null
        }
    }

    private fun startNsdDiscovery() {
        try {
            val mgr = nsdManager ?: (context.getSystemService(Context.NSD_SERVICE) as? NsdManager) ?: return
            nsdManager = mgr
            acquireMulticastLock()
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!started) return
                    if (!service.serviceType.contains("_ipkbizpro")) return
                    if (service.serviceName == registeredServiceName) return
                    resolveQueue.offer(service)
                    drainResolveQueue(mgr)
                }

                override fun onServiceLost(service: NsdServiceInfo) {
                    peers.remove(service.serviceName)
                    _state.value = _state.value.copy(
                        discoveredPeersCount = peers.size,
                        statusMessage = if (peers.isEmpty()) "Wi-Fi LAN Ready (No Nearby Peers)" else "${peers.size} Wi-Fi Peer(s) Connected"
                    )
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    discoveryListener = null
                }
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    discoveryListener = null
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    discoveryListener = null
                }
            }
            discoveryListener = listener
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (t: Throwable) {
            Log.w(TAG, "NSD discovery skipped: ${t.message}")
            discoveryListener = null
        }
    }

    private fun drainResolveQueue(mgr: NsdManager) {
        if (!started) {
            resolveQueue.clear()
            return
        }
        if (!isResolvingService.compareAndSet(false, true)) return
        val next = resolveQueue.poll()
        if (next == null) {
            isResolvingService.set(false)
            return
        }
        try {
            @Suppress("DEPRECATION")
            mgr.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    isResolvingService.set(false)
                    drainResolveQueue(mgr)
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    try {
                        @Suppress("DEPRECATION")
                        val host = resolved.host?.hostAddress
                        val port = resolved.port
                        if (host != null && port > 0) {
                            val myIp = WifiPairingManager.getLocalWifiIpv4Address()
                            if (!(myIp == host && port == (serverSocket?.localPort ?: -1))) {
                                val key = resolved.serviceName
                                val endpoint = PeerEndpoint(key, host, port)
                                peers[key] = endpoint
                                _state.value = _state.value.copy(
                                    discoveredPeersCount = peers.size,
                                    statusMessage = "Found ${peers.size} Wi-Fi Peer(s) — Auto-Checking"
                                )
                                scope.launch(Dispatchers.IO) {
                                    syncWithPeer(endpoint, force = true)
                                }
                            }
                        }
                    } finally {
                        isResolvingService.set(false)
                        drainResolveQueue(mgr)
                    }
                }
            })
        } catch (t: Throwable) {
            Log.w(TAG, "NSD resolve skipped: ${t.message}")
            isResolvingService.set(false)
            drainResolveQueue(mgr)
        }
    }

    private suspend fun syncWithAllPeers(force: Boolean) {
        val snapshot = peers.values.toList()
        for (peer in snapshot) {
            syncWithPeer(peer, force)
        }
    }

    private suspend fun getLocalAuthorizedDigests(): Pair<Set<String>, Map<String, String>> {
        val auth = authProvider()
        val allBusinesses = repository.getAllBusinessesSnapshot()
        val authIds = computeAuthorizedLanBusinessSyncIds(allBusinesses, auth)
        val digests = repository.getLanSyncDigestMap(authIds)
        return authIds to digests
    }

    private suspend fun handleIncomingClient(socket: Socket) {
        try {
            socket.soTimeout = 8_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            val helloLine = reader.readLine() ?: return
            if (!helloLine.startsWith(PREFIX_HELLO)) return
            val helloJson = JSONObject(helloLine.removePrefix(PREFIX_HELLO))
            val peerDeviceId = helloJson.optString("deviceId", "")
            val myDeviceId = authProvider().deviceId
            if (peerDeviceId.isNotBlank() && peerDeviceId == myDeviceId) return

            val peerDigestObj = helloJson.optJSONObject("digests") ?: JSONObject()
            val peerDigests = mutableMapOf<String, String>()
            peerDigestObj.keys().forEach { k ->
                peerDigests[k] = peerDigestObj.optString(k, "")
            }

            val (localAuthIds, localDigests) = getLocalAuthorizedDigests()
            val sharedIds = intersectAuthorizedLanBusinesses(localAuthIds, peerDigests.keys)
            val diffIds = sharedIds.filter { id -> localDigests[id] != peerDigests[id] }.toSet()

            val serverPayload = if (diffIds.isNotEmpty()) {
                val scoped = repository.createScopedBackupContent(diffIds)
                BackupManager.generateBackupJson(scoped)
            } else {
                ""
            }

            val respJson = JSONObject().apply {
                put("deviceId", myDeviceId)
                put("digests", JSONObject(localDigests.filterKeys { it in sharedIds }))
                put("payload", serverPayload)
            }
            writer.write("$PREFIX_RESP$respJson\n")
            writer.flush()

            if (diffIds.isNotEmpty()) {
                val pushLine = reader.readLine()
                if (pushLine != null && pushLine.startsWith(PREFIX_PUSH)) {
                    val pushObj = JSONObject(pushLine.removePrefix(PREFIX_PUSH))
                    val clientPayload = pushObj.optString("payload", "")
                    if (clientPayload.isNotBlank()) {
                        val merged = syncMutex.withLock {
                            val parsed = BackupManager.parseBackupJson(clientPayload)
                            repository.mergeLanDeltaBackup(parsed, diffIds)
                        }
                        if (merged > 0) {
                            _state.value = _state.value.copy(
                                lastLanSyncAt = System.currentTimeMillis(),
                                lastMergedRecords = merged,
                                statusMessage = "✅ LAN Synced ($merged records)"
                            )
                            onRemoteMerged()
                        }
                    }
                    writer.write("ACK|OK\n")
                    writer.flush()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Incoming LAN sync error: ${e.message}")
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private suspend fun syncWithPeer(peer: PeerEndpoint, force: Boolean): Pair<Boolean, Int> {
        val now = System.currentTimeMillis()
        if (!force && (now - peer.lastSyncedAt) < 4_000L) return Pair(false, 0)
        peer.lastSyncedAt = now

        val auth = authProvider()
        if (!auth.isRegistered) return Pair(false, 0)

        return syncMutex.withLock {
            _state.value = _state.value.copy(isSyncingNow = true)
            try {
                withContext(Dispatchers.IO) {
                    var socket: Socket? = null
                    try {
                        val (localAuthIds, localDigests) = getLocalAuthorizedDigests()
                        if (localAuthIds.isEmpty()) return@withContext Pair(false, 0)

                        socket = Socket()
                        socket.connect(InetSocketAddress(peer.host, peer.port), 4_000)
                        socket.soTimeout = 8_000

                        val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))

                        val helloJson = JSONObject().apply {
                            put("deviceId", auth.deviceId)
                            put("digests", JSONObject(localDigests))
                        }
                        writer.write("$PREFIX_HELLO$helloJson\n")
                        writer.flush()

                        val respLine = reader.readLine() ?: return@withContext Pair(false, 0)
                        if (!respLine.startsWith(PREFIX_RESP)) return@withContext Pair(false, 0)
                        val respObj = JSONObject(respLine.removePrefix(PREFIX_RESP))
                        val serverDeviceId = respObj.optString("deviceId", "")
                        if (serverDeviceId.isNotBlank() && serverDeviceId == auth.deviceId) return@withContext Pair(false, 0)

                        peer.consecutiveFailures = 0

                        val serverDigestsObj = respObj.optJSONObject("digests") ?: JSONObject()
                        val serverDigests = mutableMapOf<String, String>()
                        serverDigestsObj.keys().forEach { k ->
                            serverDigests[k] = serverDigestsObj.optString(k, "")
                        }

                        val sharedIds = intersectAuthorizedLanBusinesses(localAuthIds, serverDigests.keys)
                        val diffIds = sharedIds.filter { id -> localDigests[id] != serverDigests[id] }.toSet()

                        if (diffIds.isEmpty()) {
                            _state.value = _state.value.copy(
                                lastLanSyncAt = System.currentTimeMillis(),
                                statusMessage = "✅ Wi-Fi LAN Data Matched (${peers.size} Peer)"
                            )
                            return@withContext Pair(true, 0)
                        }

                        var mergedCount = 0
                        val serverPayload = respObj.optString("payload", "")
                        if (serverPayload.isNotBlank()) {
                            val parsed = BackupManager.parseBackupJson(serverPayload)
                            mergedCount = repository.mergeLanDeltaBackup(parsed, diffIds)
                        }

                        val clientScoped = repository.createScopedBackupContent(diffIds)
                        val clientPayload = BackupManager.generateBackupJson(clientScoped)
                        val pushObj = JSONObject().apply {
                            put("payload", clientPayload)
                        }
                        writer.write("$PREFIX_PUSH$pushObj\n")
                        writer.flush()
                        reader.readLine() // wait ACK

                        if (mergedCount > 0) {
                            onRemoteMerged()
                        }
                        _state.value = _state.value.copy(
                            lastLanSyncAt = System.currentTimeMillis(),
                            lastMergedRecords = mergedCount,
                            statusMessage = "✅ Wi-Fi LAN Synced ($mergedCount updates)"
                        )
                        Pair(true, mergedCount)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        peer.consecutiveFailures++
                        if (peer.consecutiveFailures >= 2) {
                            peers.remove(peer.serviceName)
                            _state.value = _state.value.copy(
                                discoveredPeersCount = peers.size,
                                statusMessage = if (peers.isEmpty()) "Wi-Fi LAN Ready (No Nearby Peers)" else "${peers.size} Wi-Fi Peer(s) Connected"
                            )
                        }
                        Log.w(TAG, "Peer sync failed (${peer.host}:${peer.port}): ${e.message}")
                        Pair(false, 0)
                    } finally {
                        try { socket?.close() } catch (_: Exception) {}
                    }
                }
            } finally {
                _state.value = _state.value.copy(isSyncingNow = false)
            }
        }
    }
}
