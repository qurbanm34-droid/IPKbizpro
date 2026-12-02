package com.example.util

import android.util.Log
import com.example.data.DeviceAuthInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Collections

/**
 * Bidirectional Wi-Fi / LAN & Barcode Pairing Helper for IPKbizpro.
 * Supports:
 * 1) Main Phone shows Barcode (IPKLAN|...) <-> New Phone Camera scans & links over local Wi-Fi/Hotspot without Google Sign-In blocker.
 * 2) New Phone switches to Barcode (IPKLAN_REQ|...) <-> Main Phone switches to Camera Scanner, scans New Phone's QR, and pushes link grant over local Wi-Fi!
 */
object WifiPairingManager {

    private const val TAG = "WifiPairingManager"
    const val PREFIX_MAIN_LAN = "IPKLAN|"
    const val PREFIX_NEW_DEV_LAN = "IPKLAN_REQ|"
    const val PREFIX_NEW_DEV_OFFLINE = "IPKREQ|"

    data class MainLanInvite(
        val ip: String,
        val port: Int,
        val pin: String,
        val permissionMode: String,
        val workspaceId: String,
        val businessName: String,
        val ownerName: String,
        val ownerPhone: String,
        val cloudInviteToken: String = "",
        val businessSyncId: String = "",
        val senderDeviceId: String = ""
    )

    data class NewDeviceBarcodeRequest(
        val ip: String,
        val port: Int,
        val pin: String,
        val deviceName: String,
        val senderDeviceId: String = ""
    )

    data class LinkGrantPayload(
        val workspaceId: String,
        val businessName: String,
        val ownerName: String,
        val ownerPhone: String,
        val permissionMode: String,
        val cloudInviteToken: String = "",
        val mainDeviceName: String = "Main Phone (Admin)",
        val businessSyncId: String = "",
        val senderDeviceId: String = ""
    )

    private val random = SecureRandom()

    fun generateSixDigitPin(): String = (100000 + random.nextInt(900000)).toString()

    fun sanitizeField(raw: String, maxLen: Int): String =
        raw.replace("|", " ").replace("\n", " ").replace("\r", " ").trim().take(maxLen)

    /**
     * Compact QR string for Main Phone (supported up to 367 bytes by QrCodeGenerator V1..V12).
     */
    fun buildMainBarcodePayload(invite: MainLanInvite): String {
        val permCode = if (invite.permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) "RO" else "RW"
        val biz = sanitizeField(invite.businessName.ifBlank { "IPKbizpro" }, 28)
        val owner = sanitizeField(invite.ownerName.ifBlank { "Owner" }, 20)
        val phone = sanitizeField(invite.ownerPhone, 20)
        val ws = sanitizeField(invite.workspaceId, 48)
        val cloudToken = sanitizeField(invite.cloudInviteToken, 40)
        val bizSync = sanitizeField(invite.businessSyncId, 48)
        val senderDev = sanitizeField(invite.senderDeviceId, 48)
        val base = "${PREFIX_MAIN_LAN}${invite.ip}:${invite.port}|${invite.pin}|$permCode|$ws|$biz|$owner|$phone"
        return when {
            senderDev.isNotBlank() -> "$base|$cloudToken|$bizSync|$senderDev"
            bizSync.isNotBlank() -> "$base|$cloudToken|$bizSync"
            cloudToken.isNotBlank() -> "$base|$cloudToken"
            else -> base
        }
    }

    fun parseMainBarcodePayload(raw: String): MainLanInvite? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(PREFIX_MAIN_LAN)) return null
        val parts = trimmed.removePrefix(PREFIX_MAIN_LAN).split("|")
        if (parts.size < 3) return null
        val hostPort = parts[0].split(":")
        if (hostPort.size != 2) return null
        val ip = hostPort[0].trim()
        val port = hostPort[1].trim().toIntOrNull() ?: return null
        if (ip.isBlank() || port <= 0) return null
        val pin = parts[1].trim()
        val permCode = parts.getOrNull(2)?.trim().orEmpty()
        val perm = if (permCode == "RO" || permCode == DeviceAuthInfo.PERMISSION_READ_ONLY) {
            DeviceAuthInfo.PERMISSION_READ_ONLY
        } else {
            DeviceAuthInfo.PERMISSION_READ_WRITE
        }
        val ws = parts.getOrNull(3)?.trim().orEmpty()
        val biz = parts.getOrNull(4)?.trim().orEmpty().ifBlank { "IPKbizpro" }
        val owner = parts.getOrNull(5)?.trim().orEmpty().ifBlank { "Owner" }
        val phone = parts.getOrNull(6)?.trim().orEmpty()
        val cloudToken = parts.getOrNull(7)?.trim().orEmpty()
        val bizSync = parts.getOrNull(8)?.trim().orEmpty()
        val senderDev = parts.getOrNull(9)?.trim().orEmpty()
        return MainLanInvite(
            ip = ip,
            port = port,
            pin = pin,
            permissionMode = perm,
            workspaceId = ws,
            businessName = biz,
            ownerName = owner,
            ownerPhone = phone,
            cloudInviteToken = cloudToken,
            businessSyncId = bizSync,
            senderDeviceId = senderDev
        )
    }

    /**
     * Compact QR string for New Phone when switched to "Show My Barcode" mode.
     */
    fun buildNewDeviceBarcodePayload(
        ip: String?,
        port: Int,
        pin: String,
        deviceName: String,
        senderDeviceId: String = ""
    ): String {
        val cleanName = sanitizeField(deviceName.ifBlank { "Counter Phone" }, 24)
        val cleanDev = sanitizeField(senderDeviceId, 48)
        return if (!ip.isNullOrBlank() && port > 0) {
            if (cleanDev.isNotBlank()) "${PREFIX_NEW_DEV_LAN}$ip:$port|$pin|$cleanName|$cleanDev"
            else "${PREFIX_NEW_DEV_LAN}$ip:$port|$pin|$cleanName"
        } else {
            if (cleanDev.isNotBlank()) "${PREFIX_NEW_DEV_OFFLINE}$pin|$cleanName|$cleanDev"
            else "${PREFIX_NEW_DEV_OFFLINE}$pin|$cleanName"
        }
    }

    fun parseNewDeviceBarcodePayload(raw: String): NewDeviceBarcodeRequest? {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith(PREFIX_NEW_DEV_LAN) -> {
                val parts = trimmed.removePrefix(PREFIX_NEW_DEV_LAN).split("|")
                if (parts.size < 2) return null
                val hostPort = parts[0].split(":")
                if (hostPort.size != 2) return null
                val ip = hostPort[0].trim()
                val port = hostPort[1].trim().toIntOrNull() ?: return null
                if (ip.isBlank() || port <= 0) return null
                NewDeviceBarcodeRequest(
                    ip = ip,
                    port = port,
                    pin = parts[1].trim(),
                    deviceName = parts.getOrNull(2)?.trim().orEmpty().ifBlank { "Counter Phone" },
                    senderDeviceId = parts.getOrNull(3)?.trim().orEmpty()
                )
            }
            trimmed.startsWith(PREFIX_NEW_DEV_OFFLINE) -> {
                val parts = trimmed.removePrefix(PREFIX_NEW_DEV_OFFLINE).split("|")
                if (parts.isEmpty()) return null
                NewDeviceBarcodeRequest(
                    ip = "",
                    port = 0,
                    pin = parts[0].trim(),
                    deviceName = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "Counter Phone" },
                    senderDeviceId = parts.getOrNull(2)?.trim().orEmpty()
                )
            }
            else -> null
        }
    }

    /**
     * Detects local Wi-Fi / Hotspot IPv4 address via NetworkInterface (works with zero runtime permission).
     */
    fun getLocalWifiIpv4Address(): String? {
        return try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            // Prefer wlan / ap interfaces first, then any active site-local IPv4
            val candidates = mutableListOf<Pair<Int, String>>()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val priority = when {
                    intf.name.startsWith("wlan", ignoreCase = true) -> 1
                    intf.name.startsWith("ap", ignoreCase = true) -> 2
                    intf.name.startsWith("swlan", ignoreCase = true) -> 2
                    else -> 3
                }
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress ?: continue
                        if (addr.isSiteLocalAddress || ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                            candidates.add(priority to ip)
                        }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        } catch (e: Exception) {
            Log.w(TAG, "Failed to detect local IPv4: ${e.message}")
            null
        }
    }

    class HostServerHandle(private val serverSocket: ServerSocket) {
        val port: Int get() = serverSocket.localPort
        @Volatile
        private var closed = false

        fun stop() {
            closed = true
            try {
                serverSocket.close()
            } catch (_: Exception) {
            }
        }

        fun isActive(): Boolean = !closed && !serverSocket.isClosed
    }

    /**
     * Starts a background TCP listener on Main Phone so any New Phone on the same Wi-Fi/Hotspot
     * can scan Main Phone's QR (IPKLAN|...) and receive the workspace grant automatically.
     */
    fun startMainHostServer(
        expectedPin: String,
        grantPayload: LinkGrantPayload,
        onClientLinked: (deviceName: String, permissionMode: String) -> Unit
    ): HostServerHandle? {
        return try {
            val server = ServerSocket(0)
            server.soTimeout = 10 * 60 * 1000 // 10 min active window
            val handle = HostServerHandle(server)
            Thread {
                while (handle.isActive()) {
                    try {
                        val client = server.accept()
                        client.soTimeout = 8000
                        handleMainClient(client, expectedPin, grantPayload, onClientLinked)
                    } catch (_: Exception) {
                        if (!handle.isActive()) break
                    }
                }
            }.apply {
                isDaemon = true
                name = "IPKbizpro-LanHost"
                start()
            }
            handle
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open LAN host socket: ${e.message}")
            null
        }
    }

    private fun handleMainClient(
        socket: Socket,
        expectedPin: String,
        grantPayload: LinkGrantPayload,
        onClientLinked: (String, String) -> Unit
    ) {
        try {
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                val line = reader.readLine()?.trim() ?: return
                val reqJson = JSONObject(line)
                val pin = reqJson.optString("pin", "")
                val requesterDevId = reqJson.optString("deviceId", "").trim()
                val devName = reqJson.optString("deviceName", "Counter Phone").ifBlank { "Counter Phone" }
                if (grantPayload.senderDeviceId.isNotBlank() && requesterDevId == grantPayload.senderDeviceId) {
                    val err = JSONObject().put("ok", false).put("error", "Self-pairing blocked: cannot pair device with itself.")
                    writer.write(err.toString() + "\n")
                    writer.flush()
                    return
                }
                if (pin != expectedPin) {
                    val err = JSONObject().put("ok", false).put("error", "Invalid PIN")
                    writer.write(err.toString() + "\n")
                    writer.flush()
                    return
                }
                val resp = JSONObject()
                    .put("ok", true)
                    .put("workspaceId", grantPayload.workspaceId)
                    .put("businessName", grantPayload.businessName)
                    .put("ownerName", grantPayload.ownerName)
                    .put("ownerPhone", grantPayload.ownerPhone)
                    .put("permissionMode", grantPayload.permissionMode)
                    .put("cloudInviteToken", grantPayload.cloudInviteToken)
                    .put("mainDeviceName", grantPayload.mainDeviceName)
                    .put("businessSyncId", grantPayload.businessSyncId)
                    .put("senderDeviceId", grantPayload.senderDeviceId)
                writer.write(resp.toString() + "\n")
                writer.flush()
                onClientLinked(devName, grantPayload.permissionMode)
            }
        } catch (e: Exception) {
            Log.w(TAG, "handleMainClient error: ${e.message}")
        }
    }

    /**
     * Called on New Phone after scanning Main Phone's IPKLAN|... QR barcode.
     */
    suspend fun connectToMainHost(
        invite: MainLanInvite,
        myDeviceName: String,
        myDeviceId: String = ""
    ): Result<LinkGrantPayload> =
        withContext(Dispatchers.IO) {
            if (myDeviceId.isNotBlank() && invite.senderDeviceId.isNotBlank() && myDeviceId == invite.senderDeviceId) {
                return@withContext Result.failure(
                    IllegalStateException("Self-pairing blocked: you cannot scan your own Main Device QR code.")
                )
            }
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(invite.ip, invite.port), 5000)
                    socket.soTimeout = 7000
                    val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    val req = JSONObject()
                        .put("pin", invite.pin)
                        .put("deviceName", myDeviceName.ifBlank { "Counter Phone" })
                        .put("deviceId", myDeviceId)
                    writer.write(req.toString() + "\n")
                    writer.flush()

                    val respLine = reader.readLine()?.trim()
                        ?: return@withContext Result.failure(IllegalStateException("مین موبائل سے جواب نہیں ملا (No LAN response)"))
                    val resp = JSONObject(respLine)
                    if (!resp.optBoolean("ok", false)) {
                        return@withContext Result.failure(IllegalStateException(resp.optString("error", "Pairing rejected")))
                    }
                    Result.success(
                        LinkGrantPayload(
                            workspaceId = resp.optString("workspaceId", invite.workspaceId),
                            businessName = resp.optString("businessName", invite.businessName),
                            ownerName = resp.optString("ownerName", invite.ownerName),
                            ownerPhone = resp.optString("ownerPhone", invite.ownerPhone),
                            permissionMode = resp.optString("permissionMode", invite.permissionMode),
                            cloudInviteToken = resp.optString("cloudInviteToken", ""),
                            mainDeviceName = resp.optString("mainDeviceName", "Main Phone"),
                            businessSyncId = resp.optString("businessSyncId", invite.businessSyncId),
                            senderDeviceId = resp.optString("senderDeviceId", invite.senderDeviceId)
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException(
                        "دونوں فون ایک ہی Wi-Fi/Hotspot پر ہونے چاہئیں (${e.localizedMessage ?: "LAN timeout"})"
                    )
                )
            }
        }

    /**
     * Starts a TCP listener on New Phone when switched to "Show My Barcode" mode (IPKLAN_REQ|...),
     * waiting for Main Phone's Camera Scanner to scan and push the LinkGrantPayload!
     */
    fun startNewDeviceReceiverServer(
        expectedPin: String,
        onGrantReceived: (LinkGrantPayload) -> Unit
    ): HostServerHandle? {
        return try {
            val server = ServerSocket(0)
            server.soTimeout = 10 * 60 * 1000
            val handle = HostServerHandle(server)
            Thread {
                while (handle.isActive()) {
                    try {
                        val client = server.accept()
                        client.soTimeout = 8000
                        client.use { s ->
                            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                            val writer = BufferedWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8))
                            val line = reader.readLine()?.trim() ?: return@use
                            val json = JSONObject(line)
                            if (json.optString("pin", "") != expectedPin) {
                                writer.write(JSONObject().put("ok", false).put("error", "PIN mismatch").toString() + "\n")
                                writer.flush()
                                return@use
                            }
                            val payload = LinkGrantPayload(
                                workspaceId = json.optString("workspaceId", ""),
                                businessName = json.optString("businessName", "IPKbizpro"),
                                ownerName = json.optString("ownerName", "Owner"),
                                ownerPhone = json.optString("ownerPhone", ""),
                                permissionMode = json.optString("permissionMode", DeviceAuthInfo.PERMISSION_READ_WRITE),
                                cloudInviteToken = json.optString("cloudInviteToken", ""),
                                mainDeviceName = json.optString("mainDeviceName", "Main Phone"),
                                businessSyncId = json.optString("businessSyncId", ""),
                                senderDeviceId = json.optString("senderDeviceId", "")
                            )
                            writer.write(JSONObject().put("ok", true).toString() + "\n")
                            writer.flush()
                            handle.stop()
                            onGrantReceived(payload)
                        }
                    } catch (_: Exception) {
                        if (!handle.isActive()) break
                    }
                }
            }.apply {
                isDaemon = true
                name = "IPKbizpro-NewDevReceiver"
                start()
            }
            handle
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open New Device receiver socket: ${e.message}")
            null
        }
    }

    /**
     * Called on Main Phone when Admin switches to Camera Scanner & scans New Phone's IPKLAN_REQ|... barcode.
     */
    suspend fun pushGrantToNewDevice(
        req: NewDeviceBarcodeRequest,
        grant: LinkGrantPayload
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (grant.senderDeviceId.isNotBlank() && req.senderDeviceId.isNotBlank() && grant.senderDeviceId == req.senderDeviceId) {
            return@withContext Result.failure(
                IllegalStateException("Self-pairing blocked: cannot scan this device's own barcode.")
            )
        }
        if (req.ip.isBlank() || req.port <= 0) {
            return@withContext Result.failure(
                IllegalStateException("2nd فون Wi-Fi سے منسلک نہیں ہے۔ Online 6-digit PIN (${req.pin}) یا SIM SMS استعمال کریں۔")
            )
        }
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(req.ip, req.port), 5000)
                socket.soTimeout = 7000
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val msg = JSONObject()
                    .put("pin", req.pin)
                    .put("workspaceId", grant.workspaceId)
                    .put("businessName", grant.businessName)
                    .put("ownerName", grant.ownerName)
                    .put("ownerPhone", grant.ownerPhone)
                    .put("permissionMode", grant.permissionMode)
                    .put("cloudInviteToken", grant.cloudInviteToken)
                    .put("mainDeviceName", grant.mainDeviceName)
                    .put("businessSyncId", grant.businessSyncId)
                    .put("senderDeviceId", grant.senderDeviceId)
                writer.write(msg.toString() + "\n")
                writer.flush()
                val ackLine = reader.readLine()?.trim()
                    ?: return@withContext Result.failure(IllegalStateException("2nd فون سے تصدیق موصول نہیں ہوئی"))
                val ack = JSONObject(ackLine)
                if (!ack.optBoolean("ok", false)) {
                    return@withContext Result.failure(IllegalStateException(ack.optString("error", "Rejected")))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Wi-Fi رابطہ نہ ہو سکا (${e.localizedMessage ?: "Socket error"}) — برائے مہربانی دونوں فون ایک Wi-Fi/Hotspot پر رکھیں یا Online PIN استعمال کریں"
                )
            )
        }
    }
}
