package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

data class DeviceAuthInfo(
    val isRegistered: Boolean = false,
    val phoneNumber: String = "",
    val ownerName: String = "",
    val businessName: String = "",
    val deviceRole: String = ROLE_PRIMARY, // ROLE_PRIMARY or ROLE_SECONDARY
    val permissionMode: String = PERMISSION_ADMIN, // ADMIN, READ_WRITE, READ_ONLY
    val workspaceId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val registeredAt: Long = 0L,
    val registeredGmail: String = "",
    val originalAdminGmail: String = "",
    val userName: String = "",
    val deviceModel: String = "",
    val canRestoreDeleted: Boolean = false,
    val hasOwnMainAccount: Boolean = false,
    val ownDeviceId: String = "",
    val ownWorkspaceId: String = "",
    val linkedBusinessSyncIds: Set<String> = emptySet(),
    val canPermanentDelete: Boolean = false,
    val pendingCloudVerification: Boolean = false
) {
    companion object {
        const val ROLE_PRIMARY = "PRIMARY_ADMIN"      // مین اکاؤنٹ (ایڈمن موبائل)
        const val ROLE_SECONDARY = "SECONDARY_DEVICE"  // سیکنڈری کاؤنٹر ڈیوائس

        const val PERMISSION_ADMIN = "ADMIN"
        const val PERMISSION_READ_WRITE = "READ_WRITE"
        const val PERMISSION_READ_ONLY = "READ_ONLY"
    }

    val isPrimaryAdmin: Boolean
        get() = deviceRole == ROLE_PRIMARY

    val isPrimary: Boolean
        get() = isPrimaryAdmin

    fun shouldExposeAdminDetails(): Boolean = isPrimaryAdmin

    val effectiveUserName: String
        get() = userName.trim()
            .ifBlank { if (isPrimaryAdmin) ownerName.trim() else "" }
            .ifBlank { deviceName.trim() }
            .ifBlank { if (isPrimaryAdmin) "Main Admin" else "Staff User" }

    val effectiveModel: String
        get() = deviceModel.trim().ifBlank { DeviceRegistrationManager.getDeviceHardwareModel() }

    val canWriteData: Boolean
        get() = isPrimaryAdmin || permissionMode == PERMISSION_READ_WRITE || permissionMode == PERMISSION_ADMIN

    val isReadOnly: Boolean
        get() = !isPrimaryAdmin && permissionMode == PERMISSION_READ_ONLY

    val canRecoverDeleted: Boolean
        get() = isPrimaryAdmin || canRestoreDeleted

    val canPermanentDeleteItems: Boolean
        get() = isPrimaryAdmin || (canWriteData && canPermanentDelete)

    val registeredPhoneNumber: String
        get() = if (isPrimaryAdmin) phoneNumber else ""

    val roleDisplayLabel: String
        get() = when {
            isPrimaryAdmin -> "Main Admin"
            permissionMode == PERMISSION_READ_ONLY -> "$deviceName (Read-Only)"
            else -> "$deviceName (Full Control)"
        }

    val driveRoleDescription: String
        get() = if (isPrimaryAdmin) {
            "Original Master Gmail (Full Data + Restore)"
        } else {
            "Linked Device Gmail (Save-Only Copy)"
        }
}

data class LinkedDeviceInfo(
    val deviceId: String,
    val deviceName: String,
    val deviceRole: String,
    val phoneNumber: String,
    val linkedAt: Long,
    val lastActive: Long,
    val isCurrentDevice: Boolean = false,
    val model: String = "Android Mobile",
    val permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE,
    val ownerUid: String = "",
    val active: Boolean = true,
    val userName: String = "",
    val userGmail: String = "",
    val canRestoreDeleted: Boolean = false,
    val canPermanentDelete: Boolean = false
) {
    val role: String get() = deviceRole
    val isReadOnly: Boolean get() = permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY
}

data class PairingRequest(
    val requestId: String,
    val requestingDeviceName: String,
    val phoneNumber: String,
    val otpCode: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = STATUS_PENDING, // PENDING, OTP_READY, APPROVED, REJECTED
    val deviceModel: String = "Android Mobile",
    val requestedRole: String = "Counter 2",
    val businessName: String = "Active Business",
    val requesterUid: String = "",
    val requesterDeviceId: String = "",
    val workspaceId: String = "",
    val grantedPermission: String = DeviceAuthInfo.PERMISSION_READ_WRITE
) {
    val deviceName: String get() = requestingDeviceName

    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_OTP_READY = "OTP_READY"
        const val STATUS_APPROVED = "APPROVED"
        const val STATUS_REJECTED = "REJECTED"
    }
}

object DeleterAuditFormatter {
    fun resolveUserLabel(auth: DeviceAuthInfo?, activeStaffRole: String = "Owner"): String {
        val role = activeStaffRole.trim().ifBlank { "Owner" }
        val ownerOrUser = auth?.effectiveUserName?.trim().orEmpty()
        val device = auth?.deviceName?.trim().orEmpty().ifBlank { "Main Phone" }
        return when {
            auth == null || auth.isPrimaryAdmin -> {
                val ownerTag = ownerOrUser.takeIf { it.isNotBlank() && !it.equals("Main Admin", ignoreCase = true) }
                if (ownerTag != null) "Main Device ($ownerTag • $role)" else "Main Device ($role)"
            }
            ownerOrUser.isNotBlank() && !ownerOrUser.equals(device, ignoreCase = true) ->
                "$ownerOrUser ($role) • $device"
            else ->
                "$device ($role)"
        }
    }

    fun resolveRoleLabel(auth: DeviceAuthInfo?, activeStaffRole: String = "Owner"): String {
        val role = activeStaffRole.trim().ifBlank { "Owner" }
        return if (auth == null || auth.isPrimaryAdmin) {
            "Main Device • $role"
        } else {
            "$role • ${auth.roleDisplayLabel}"
        }
    }

    fun resolveUserNameOnly(auth: DeviceAuthInfo?, activeStaffRole: String = "Owner"): String {
        val explicit = auth?.userName?.trim().orEmpty()
        if (explicit.isNotBlank()) return explicit
        if (auth == null || auth.isPrimaryAdmin) {
            return auth?.ownerName?.trim().orEmpty().ifBlank { "Main Device" }
        }
        val dev = auth.deviceName.trim()
        if (dev.isNotBlank()) return dev
        return activeStaffRole.trim().ifBlank { "Staff User" }
    }

    fun resolveGmail(auth: DeviceAuthInfo?, fallbackFirebaseEmail: String = ""): String {
        return auth?.registeredGmail?.trim().orEmpty()
            .ifBlank { fallbackFirebaseEmail.trim() }
    }

    fun resolveDeviceModel(auth: DeviceAuthInfo?): String {
        return auth?.deviceModel?.trim().orEmpty()
            .ifBlank { DeviceRegistrationManager.getDeviceHardwareModel() }
    }

    fun formatProvenanceSummary(
        userName: String,
        gmail: String,
        deviceModel: String,
        fallbackLabel: String = "",
        isViewerPrimaryAdmin: Boolean = true,
        actorIsPrimaryAdmin: Boolean = false
    ): String {
        val rawUser = userName.trim().ifBlank { fallbackLabel.trim() }
        val safeUser = when {
            actorIsPrimaryAdmin && rawUser.isBlank() -> "Main Device"
            actorIsPrimaryAdmin && !rawUser.contains("Main", ignoreCase = true) -> "Main Device ($rawUser)"
            rawUser.isBlank() -> "Main Device"
            else -> rawUser
        }
        val safeModel = deviceModel.trim()
        val showGmail = isViewerPrimaryAdmin || !actorIsPrimaryAdmin
        val safeGmail = if (showGmail) gmail.trim() else ""
        return listOf(safeUser, safeGmail, safeModel)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")
    }
}

object DeviceRegistrationManager {
    private const val PREFS_NAME = "israr_device_auth_prefs"
    private const val KEY_IS_REGISTERED = "is_registered"
    private const val KEY_PHONE = "registered_phone"
    private const val KEY_OWNER_NAME = "registered_owner_name"
    private const val KEY_BIZ_NAME = "registered_business_name"
    private const val KEY_DEVICE_ROLE = "device_role"
    private const val KEY_PERMISSION_MODE = "permission_mode"
    private const val KEY_WORKSPACE_ID = "workspace_id"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_REGISTERED_AT = "registered_at"
    private const val KEY_LINKED_DEVICES = "linked_devices_json"
    private const val KEY_PENDING_REQUEST = "pending_pairing_request_json"
    private const val KEY_REGISTERED_GMAIL = "registered_gmail"
    private const val KEY_ORIGINAL_ADMIN_GMAIL = "original_admin_gmail"
    private const val KEY_DRIVE_AUTHORIZED = "drive_authorized"
    private const val KEY_DRIVE_MASTER_FILE_ID = "drive_master_file_id"
    private const val KEY_LAST_DRIVE_SYNC_TIME = "last_drive_sync_time"
    private const val KEY_LAST_DRIVE_SYNC_ERROR = "last_drive_sync_error"
    private const val KEY_LAST_DRIVE_HASH = "last_drive_uploaded_hash"
    private const val KEY_AUTO_DRIVE_SYNC_ENABLED = "auto_drive_sync_enabled"
    private const val KEY_PREFER_FREE_LOCAL_MODE = "prefer_free_local_mode"
    private const val KEY_USER_NAME = "registered_user_name"
    private const val KEY_CAN_RESTORE_DELETED = "can_restore_deleted"
    private const val KEY_HAS_OWN_MAIN_ACCOUNT = "has_own_main_account"
    private const val KEY_OWN_DEVICE_ID = "own_device_id"
    private const val KEY_OWN_WORKSPACE_ID = "own_workspace_id"
    private const val KEY_LINKED_BUSINESS_SYNC_IDS = "linked_business_sync_ids"
    private const val KEY_CAN_PERMANENT_DELETE = "can_permanent_delete"
    private const val KEY_PENDING_CLOUD_VERIFICATION = "pending_cloud_verification"
    private const val KEY_OWN_PHONE = "own_registered_phone"
    private const val KEY_OWN_OWNER_NAME = "own_registered_owner_name"
    private const val KEY_LINKED_BUSINESS_WORKSPACE_MAP = "linked_business_workspace_map_json"
    private const val KEY_LINKED_BUSINESS_OWNER_MAP = "linked_business_owner_map_json"
    private const val KEY_LINKED_DEVICES_WS_PREFIX = "linked_devices_ws_"

    fun canDeviceManageBusiness(
        business: com.example.data.entity.BusinessProfile?,
        auth: DeviceAuthInfo
    ): Boolean {
        if (!auth.isRegistered) return false
        if (business == null) return auth.isPrimaryAdmin || auth.hasOwnMainAccount
        val syncId = business.syncId.trim()
        if (syncId.isNotBlank() && syncId in auth.linkedBusinessSyncIds) {
            return false
        }
        val creatorDevId = business.createdByDeviceId.trim()
        val ownDevId = auth.ownDeviceId.trim()
        if (ownDevId.isNotBlank() && creatorDevId == ownDevId) {
            return true
        }
        if (auth.hasOwnMainAccount && creatorDevId.isBlank()) {
            return true
        }
        if (auth.isPrimaryAdmin) {
            val isCounterOwned = creatorDevId.startsWith("dev_counter") && creatorDevId != auth.deviceId.trim()
            return !isCounterOwned
        }
        return creatorDevId.isNotBlank() && creatorDevId == auth.deviceId.trim()
    }

    fun isBusinessLinkedFromAnotherDevice(
        business: com.example.data.entity.BusinessProfile?,
        auth: DeviceAuthInfo
    ): Boolean {
        if (!auth.isRegistered || business == null) return false
        if (canDeviceManageBusiness(business, auth)) return false
        if (business.syncId.isNotBlank() && business.syncId in auth.linkedBusinessSyncIds) return true
        return !auth.isPrimaryAdmin
    }

    fun shouldBlockAsTrueSelfPairing(
        currentAuth: DeviceAuthInfo,
        targetWorkspaceId: String = "",
        targetAdminDeviceId: String = "",
        targetPhoneNumber: String = "",
        ownActivePhoneFallback: String = ""
    ): Boolean {
        val ownDev = currentAuth.ownDeviceId.trim()
        val curDev = currentAuth.deviceId.trim()
        val targetDev = targetAdminDeviceId.trim()
        if (targetDev.isNotBlank() && (targetDev == curDev || (ownDev.isNotBlank() && targetDev == ownDev))) {
            return true
        }
        val targetWs = targetWorkspaceId.trim()
        if (targetWs.isNotBlank()) {
            val ownWs = currentAuth.ownWorkspaceId.trim()
            if (ownWs.isNotBlank() && targetWs == ownWs) {
                return true
            }
            if (currentAuth.isPrimaryAdmin && ownWs.isBlank() && targetWs == currentAuth.workspaceId.trim()) {
                return true
            }
        }
        val normTargetPhone = targetPhoneNumber.filter { it.isDigit() }.takeLast(10)
        if (normTargetPhone.length >= 7 && (currentAuth.isPrimaryAdmin || currentAuth.hasOwnMainAccount)) {
            val ownPhone = (ownActivePhoneFallback.ifBlank { currentAuth.phoneNumber }).filter { it.isDigit() }.takeLast(10)
            if (ownPhone.length >= 7 && normTargetPhone == ownPhone) {
                return true
            }
        }
        return false
    }

    fun effectiveAuthForBusiness(
        business: com.example.data.entity.BusinessProfile?,
        auth: DeviceAuthInfo,
        context: Context? = null
    ): DeviceAuthInfo {
        if (!auth.isRegistered) return auth
        val canManage = canDeviceManageBusiness(business, auth)
        if (canManage) {
            if (auth.isPrimaryAdmin) {
                return if (auth.ownWorkspaceId.isBlank() && auth.workspaceId.isNotBlank()) {
                    auth.copy(ownWorkspaceId = auth.workspaceId)
                } else {
                    auth
                }
            }
            val prefs = context?.let { getPrefs(it) }
            val ownPhone = (prefs?.getString(KEY_OWN_PHONE, "") ?: "")
                .ifBlank { business?.phone.orEmpty() }
                .ifBlank { auth.phoneNumber }
            val ownOwner = (prefs?.getString(KEY_OWN_OWNER_NAME, "") ?: "")
                .ifBlank { business?.ownerName.orEmpty() }
                .ifBlank { auth.userName }
                .ifBlank { "Main Admin" }
            val ownDevId = auth.ownDeviceId.ifBlank { auth.deviceId }
            val ownWsId = auth.ownWorkspaceId
            return auth.copy(
                phoneNumber = ownPhone,
                ownerName = ownOwner,
                businessName = business?.name?.ifBlank { auth.businessName } ?: auth.businessName,
                deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
                permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
                workspaceId = ownWsId,
                deviceId = ownDevId,
                deviceName = "Main Phone (Admin)",
                originalAdminGmail = auth.registeredGmail.ifBlank { auth.originalAdminGmail },
                userName = ownOwner,
                canRestoreDeleted = true,
                canPermanentDelete = true,
                pendingCloudVerification = false
            )
        }
        val bSync = business?.syncId?.trim().orEmpty()
        val mappedWs = if (context != null && bSync.isNotBlank()) getLinkedWorkspaceForBusiness(context, bSync) else ""
        val mappedOwner = if (context != null && bSync.isNotBlank()) getLinkedOwnerForBusiness(context, bSync) else ""
        return auth.copy(
            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
            workspaceId = mappedWs.ifBlank { auth.workspaceId },
            ownerName = mappedOwner.ifBlank { auth.ownerName },
            businessName = business?.name?.ifBlank { auth.businessName } ?: auth.businessName
        )
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun derivePermanentPrimaryDeviceId(gmail: String, phone: String): String {
        val normMail = gmail.trim().lowercase()
        val normDigits = phone.filter { it.isDigit() }.takeLast(10)
        val seed = listOf(normMail, normDigits).filter { it.isNotBlank() }.joinToString("|")
        if (seed.isBlank()) {
            return "dev_primary_" + UUID.randomUUID().toString().replace("-", "").take(10)
        }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest("IPK_PRIMARY|$seed".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "dev_primary_${hash.take(12)}"
    }

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = getPrefs(context)
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val savedGmail = prefs.getString(KEY_REGISTERED_GMAIL, "") ?: ""
        val savedPhone = prefs.getString(KEY_PHONE, "") ?: ""
        val fresh = if (savedGmail.isNotBlank() || savedPhone.isNotBlank()) {
            derivePermanentPrimaryDeviceId(savedGmail, savedPhone)
        } else {
            "dev_" + UUID.randomUUID().toString().replace("-", "").take(12)
        }
        prefs.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    fun getDeviceHardwareModel(): String {
        val manuf = Build.MANUFACTURER?.trim().orEmpty()
        val modelName = Build.MODEL?.trim().orEmpty()
        val combined = if (modelName.startsWith(manuf, ignoreCase = true)) {
            modelName
        } else {
            "$manuf $modelName".trim()
        }
        return combined.ifBlank { "Android Mobile" }
    }

    fun getAuthInfo(context: Context): DeviceAuthInfo {
        val prefs = getPrefs(context)
        val isReg = prefs.getBoolean(KEY_IS_REGISTERED, false)
        val deviceId = getOrCreateDeviceId(context)
        val role = prefs.getString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_PRIMARY) ?: DeviceAuthInfo.ROLE_PRIMARY
        val defaultPerm = if (role == DeviceAuthInfo.ROLE_PRIMARY) {
            DeviceAuthInfo.PERMISSION_ADMIN
        } else {
            DeviceAuthInfo.PERMISSION_READ_WRITE
        }
        val regGmail = prefs.getString(KEY_REGISTERED_GMAIL, "") ?: ""
        val origAdminGmail = prefs.getString(KEY_ORIGINAL_ADMIN_GMAIL, "") ?: ""
        val ownerName = prefs.getString(KEY_OWNER_NAME, "") ?: ""
        val deviceName = prefs.getString(KEY_DEVICE_NAME, "Main Phone (Admin)") ?: "Main Phone (Admin)"
        val savedUserName = (prefs.getString(KEY_USER_NAME, "") ?: "").ifBlank {
            if (role == DeviceAuthInfo.ROLE_PRIMARY) ownerName else deviceName
        }

        val hasOwnMain = prefs.getBoolean(KEY_HAS_OWN_MAIN_ACCOUNT, isReg && role == DeviceAuthInfo.ROLE_PRIMARY)
        val ownDevId = (prefs.getString(KEY_OWN_DEVICE_ID, "") ?: "").ifBlank {
            if (isReg && role == DeviceAuthInfo.ROLE_PRIMARY) deviceId else ""
        }
        val ownWsId = (prefs.getString(KEY_OWN_WORKSPACE_ID, "") ?: "").ifBlank {
            if (isReg && role == DeviceAuthInfo.ROLE_PRIMARY) (prefs.getString(KEY_WORKSPACE_ID, "") ?: "") else ""
        }
        val linkedBizIds = prefs.getStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, emptySet())
            ?.map { it.trim() }?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

        return DeviceAuthInfo(
            isRegistered = isReg,
            phoneNumber = prefs.getString(KEY_PHONE, "") ?: "",
            ownerName = ownerName,
            businessName = prefs.getString(KEY_BIZ_NAME, "") ?: "",
            deviceRole = role,
            permissionMode = prefs.getString(KEY_PERMISSION_MODE, defaultPerm) ?: defaultPerm,
            workspaceId = prefs.getString(KEY_WORKSPACE_ID, "") ?: "",
            deviceId = deviceId,
            deviceName = deviceName,
            registeredAt = prefs.getLong(KEY_REGISTERED_AT, System.currentTimeMillis()),
            registeredGmail = regGmail,
            originalAdminGmail = if (role == DeviceAuthInfo.ROLE_PRIMARY) origAdminGmail.ifBlank { regGmail } else origAdminGmail,
            userName = savedUserName,
            deviceModel = getDeviceHardwareModel(),
            canRestoreDeleted = (role == DeviceAuthInfo.ROLE_PRIMARY) || prefs.getBoolean(KEY_CAN_RESTORE_DELETED, false),
            hasOwnMainAccount = hasOwnMain,
            ownDeviceId = ownDevId,
            ownWorkspaceId = ownWsId,
            linkedBusinessSyncIds = linkedBizIds,
            canPermanentDelete = (role == DeviceAuthInfo.ROLE_PRIMARY) || prefs.getBoolean(KEY_CAN_PERMANENT_DELETE, false),
            pendingCloudVerification = prefs.getBoolean(KEY_PENDING_CLOUD_VERIFICATION, false)
        )
    }

    fun setRegisteredUserName(context: Context, userName: String) {
        val clean = userName.trim()
        if (clean.isNotBlank()) {
            getPrefs(context).edit().putString(KEY_USER_NAME, clean).apply()
        }
    }

    fun setWorkspaceId(context: Context, workspaceId: String) {
        val prefs = getPrefs(context)
        val editor = prefs.edit().putString(KEY_WORKSPACE_ID, workspaceId)
        val role = prefs.getString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_PRIMARY) ?: DeviceAuthInfo.ROLE_PRIMARY
        if (role == DeviceAuthInfo.ROLE_PRIMARY && workspaceId.isNotBlank()) {
            editor.putString(KEY_OWN_WORKSPACE_ID, workspaceId)
        }
        editor.apply()
    }

    fun setOwnWorkspaceId(context: Context, ownWorkspaceId: String) {
        val clean = ownWorkspaceId.trim()
        if (clean.isBlank()) return
        val prefs = getPrefs(context)
        val role = prefs.getString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_PRIMARY) ?: DeviceAuthInfo.ROLE_PRIMARY
        val editor = prefs.edit()
            .putString(KEY_OWN_WORKSPACE_ID, clean)
            .putBoolean(KEY_HAS_OWN_MAIN_ACCOUNT, true)
        if (role == DeviceAuthInfo.ROLE_PRIMARY || (prefs.getString(KEY_WORKSPACE_ID, "") ?: "").isBlank()) {
            editor.putString(KEY_WORKSPACE_ID, clean)
        }
        editor.apply()
    }

    fun recordLinkedBusinessWorkspace(
        context: Context,
        businessSyncId: String,
        workspaceId: String,
        ownerName: String = ""
    ) {
        val cleanSync = businessSyncId.trim()
        val cleanWs = workspaceId.trim()
        if (cleanSync.isBlank()) return
        val prefs = getPrefs(context)
        val set = (prefs.getStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, emptySet()) ?: emptySet()).toMutableSet()
        set.add(cleanSync)
        val editor = prefs.edit().putStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, set)
        if (cleanWs.isNotBlank()) {
            val wsJson = try {
                JSONObject(prefs.getString(KEY_LINKED_BUSINESS_WORKSPACE_MAP, "{}") ?: "{}")
            } catch (_: Exception) {
                JSONObject()
            }
            wsJson.put(cleanSync, cleanWs)
            editor.putString(KEY_LINKED_BUSINESS_WORKSPACE_MAP, wsJson.toString())
        }
        val cleanOwner = ownerName.trim()
        if (cleanOwner.isNotBlank()) {
            val ownerJson = try {
                JSONObject(prefs.getString(KEY_LINKED_BUSINESS_OWNER_MAP, "{}") ?: "{}")
            } catch (_: Exception) {
                JSONObject()
            }
            ownerJson.put(cleanSync, cleanOwner)
            editor.putString(KEY_LINKED_BUSINESS_OWNER_MAP, ownerJson.toString())
        }
        editor.apply()
    }

    fun getLinkedWorkspaceForBusiness(context: Context, businessSyncId: String): String {
        val cleanSync = businessSyncId.trim()
        if (cleanSync.isBlank()) return ""
        return try {
            val json = JSONObject(getPrefs(context).getString(KEY_LINKED_BUSINESS_WORKSPACE_MAP, "{}") ?: "{}")
            json.optString(cleanSync, "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun getLinkedOwnerForBusiness(context: Context, businessSyncId: String): String {
        val cleanSync = businessSyncId.trim()
        if (cleanSync.isBlank()) return ""
        return try {
            val json = JSONObject(getPrefs(context).getString(KEY_LINKED_BUSINESS_OWNER_MAP, "{}") ?: "{}")
            json.optString(cleanSync, "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun updateCurrentDevicePermission(context: Context, permissionMode: String) {
        val editor = getPrefs(context).edit().putString(KEY_PERMISSION_MODE, permissionMode)
        if (permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) {
            editor.putBoolean(KEY_CAN_RESTORE_DELETED, false)
            editor.putBoolean(KEY_CAN_PERMANENT_DELETE, false)
        }
        editor.apply()
    }

    fun updateCurrentDeviceRestorePermission(context: Context, allowed: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CAN_RESTORE_DELETED, allowed).apply()
    }

    fun updateCurrentDevicePermanentDeletePermission(context: Context, allowed: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CAN_PERMANENT_DELETE, allowed).apply()
    }

    fun setPendingCloudVerification(context: Context, pending: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_PENDING_CLOUD_VERIFICATION, pending).apply()
    }

    fun setRegisteredGmail(context: Context, email: String) {
        val clean = email.trim()
        if (clean.isBlank()) return
        val prefs = getPrefs(context)
        val prev = prefs.getString(KEY_REGISTERED_GMAIL, "") ?: ""
        val role = prefs.getString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_PRIMARY) ?: DeviceAuthInfo.ROLE_PRIMARY
        val editor = prefs.edit().putString(KEY_REGISTERED_GMAIL, clean)
        if (role == DeviceAuthInfo.ROLE_PRIMARY) {
            editor.putString(KEY_ORIGINAL_ADMIN_GMAIL, clean)
        }
        // Reset file ID / hash if the signed-in Gmail changed on this device so it backs up to the new Gmail's Drive cleanly
        if (prev.isNotBlank() && !prev.equals(clean, ignoreCase = true)) {
            editor.remove(KEY_DRIVE_MASTER_FILE_ID)
                .remove(KEY_LAST_DRIVE_HASH)
                .putBoolean(KEY_DRIVE_AUTHORIZED, false)
        }
        editor.apply()
    }

    fun setOriginalAdminGmail(context: Context, email: String) {
        val clean = email.trim()
        if (clean.isBlank()) return
        getPrefs(context).edit().putString(KEY_ORIGINAL_ADMIN_GMAIL, clean).apply()
    }

    fun isDriveAuthorized(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_DRIVE_AUTHORIZED, false)

    fun setDriveAuthorized(context: Context, authorized: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_DRIVE_AUTHORIZED, authorized).apply()
    }

    fun getDriveFileId(context: Context): String =
        getPrefs(context).getString(KEY_DRIVE_MASTER_FILE_ID, "") ?: ""

    fun setDriveFileId(context: Context, fileId: String) {
        getPrefs(context).edit().putString(KEY_DRIVE_MASTER_FILE_ID, fileId.trim()).apply()
    }

    fun getLastDriveSyncTime(context: Context): Long =
        getPrefs(context).getLong(KEY_LAST_DRIVE_SYNC_TIME, 0L)

    fun getLastDriveSyncError(context: Context): String? =
        getPrefs(context).getString(KEY_LAST_DRIVE_SYNC_ERROR, null)?.takeIf { it.isNotBlank() }

    fun setLastDriveSync(context: Context, timestamp: Long, error: String? = null) {
        val editor = getPrefs(context).edit()
        if (timestamp > 0L) {
            editor.putLong(KEY_LAST_DRIVE_SYNC_TIME, timestamp)
        }
        if (error.isNullOrBlank()) {
            editor.remove(KEY_LAST_DRIVE_SYNC_ERROR)
        } else {
            editor.putString(KEY_LAST_DRIVE_SYNC_ERROR, error)
        }
        editor.apply()
    }

    fun getLastDriveUploadedHash(context: Context): String =
        getPrefs(context).getString(KEY_LAST_DRIVE_HASH, "") ?: ""

    fun setLastDriveUploadedHash(context: Context, hash: String) {
        getPrefs(context).edit().putString(KEY_LAST_DRIVE_HASH, hash).apply()
    }

    fun isAutoDriveSyncEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_AUTO_DRIVE_SYNC_ENABLED, true)

    fun setAutoDriveSyncEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_DRIVE_SYNC_ENABLED, enabled).apply()
    }

    fun isFreeLocalModePreferred(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_PREFER_FREE_LOCAL_MODE, false)

    fun setFreeLocalModePreferred(context: Context, preferred: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_PREFER_FREE_LOCAL_MODE, preferred).apply()
    }

    fun registerPrimaryDevice(
        context: Context,
        phone: String,
        ownerName: String,
        businessName: String,
        workspaceId: String = "",
        ownerUid: String = "",
        registeredGmail: String = "",
        overrideDeviceId: String = ""
    ): DeviceAuthInfo {
        val prefs = getPrefs(context)
        val existingId = prefs.getString(KEY_DEVICE_ID, null)
        val now = System.currentTimeMillis()
        val wsId = workspaceId.ifBlank { prefs.getString(KEY_WORKSPACE_ID, "") ?: "" }
        val finalGmail = registeredGmail.trim().ifBlank { prefs.getString(KEY_REGISTERED_GMAIL, "") ?: "" }
        val cleanOverride = overrideDeviceId.trim()
        val deviceId = when {
            cleanOverride.isNotBlank() -> cleanOverride
            !existingId.isNullOrBlank() && existingId.startsWith("dev_primary") -> existingId
            else -> derivePermanentPrimaryDeviceId(finalGmail, phone)
        }

        val editor = prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .putString(KEY_PHONE, phone.trim())
            .putString(KEY_OWN_PHONE, phone.trim())
            .putString(KEY_OWNER_NAME, ownerName.trim())
            .putString(KEY_OWN_OWNER_NAME, ownerName.trim().ifBlank { "Main Admin" })
            .putString(KEY_USER_NAME, ownerName.trim().ifBlank { "Main Admin" })
            .putString(KEY_BIZ_NAME, businessName.trim())
            .putString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_PRIMARY)
            .putString(KEY_PERMISSION_MODE, DeviceAuthInfo.PERMISSION_ADMIN)
            .putString(KEY_WORKSPACE_ID, wsId)
            .putString(KEY_DEVICE_ID, deviceId)
            .putString(KEY_DEVICE_NAME, "Main Phone (Admin)")
            .putLong(KEY_REGISTERED_AT, now)
            .putBoolean(KEY_CAN_RESTORE_DELETED, true)
            .putBoolean(KEY_CAN_PERMANENT_DELETE, true)
            .putBoolean(KEY_PENDING_CLOUD_VERIFICATION, false)
            .putBoolean(KEY_HAS_OWN_MAIN_ACCOUNT, true)
            .putString(KEY_OWN_DEVICE_ID, deviceId)
            .putString(KEY_OWN_WORKSPACE_ID, wsId)
        if (finalGmail.isNotBlank()) {
            editor.putString(KEY_REGISTERED_GMAIL, finalGmail)
            editor.putString(KEY_ORIGINAL_ADMIN_GMAIL, finalGmail)
        }
        editor.apply()

        val primaryDevice = LinkedDeviceInfo(
            deviceId = deviceId,
            deviceName = "Main Phone (Admin)",
            deviceRole = "Admin / Master Device",
            phoneNumber = phone.trim(),
            linkedAt = now,
            lastActive = now,
            isCurrentDevice = true,
            model = getDeviceHardwareModel(),
            permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
            ownerUid = ownerUid,
            active = true,
            userName = ownerName.trim().ifBlank { "Main Admin" },
            userGmail = finalGmail,
            canRestoreDeleted = true,
            canPermanentDelete = true
        )
        addLinkedDevice(context, primaryDevice)

        return getAuthInfo(context)
    }

    fun loginExistingAccount(
        context: Context,
        phone: String,
        workspaceId: String = "",
        ownerUid: String = "",
        ownerName: String = "",
        businessName: String = "",
        registeredGmail: String = "",
        overrideDeviceId: String = ""
    ): DeviceAuthInfo {
        val prefs = getPrefs(context)
        val savedOwner = ownerName.ifBlank { prefs.getString(KEY_OWNER_NAME, "") ?: "" }
        val savedBiz = businessName.ifBlank { prefs.getString(KEY_BIZ_NAME, "") ?: "" }
        val now = System.currentTimeMillis()

        val finalOwner = if (savedOwner.isNotBlank()) savedOwner else "Business Owner"
        val finalBiz = if (savedBiz.isNotBlank()) savedBiz else "IPKbizpro"
        val wsId = workspaceId.ifBlank { prefs.getString(KEY_WORKSPACE_ID, "") ?: "" }
        val finalGmail = registeredGmail.trim().ifBlank { prefs.getString(KEY_REGISTERED_GMAIL, "") ?: "" }
        val existingId = prefs.getString(KEY_DEVICE_ID, null)
        val cleanOverride = overrideDeviceId.trim()
        val deviceId = when {
            cleanOverride.isNotBlank() -> cleanOverride
            !existingId.isNullOrBlank() && existingId.startsWith("dev_primary") -> existingId
            else -> derivePermanentPrimaryDeviceId(finalGmail, phone)
        }

        val editor = prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .putString(KEY_PHONE, phone.trim())
            .putString(KEY_OWN_PHONE, phone.trim())
            .putString(KEY_OWNER_NAME, finalOwner)
            .putString(KEY_OWN_OWNER_NAME, finalOwner)
            .putString(KEY_USER_NAME, finalOwner)
            .putString(KEY_BIZ_NAME, finalBiz)
            .putString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_PRIMARY)
            .putString(KEY_PERMISSION_MODE, DeviceAuthInfo.PERMISSION_ADMIN)
            .putString(KEY_WORKSPACE_ID, wsId)
            .putString(KEY_DEVICE_ID, deviceId)
            .putString(KEY_DEVICE_NAME, "Main Phone (Admin)")
            .putLong(KEY_REGISTERED_AT, now)
            .putBoolean(KEY_CAN_RESTORE_DELETED, true)
            .putBoolean(KEY_CAN_PERMANENT_DELETE, true)
            .putBoolean(KEY_PENDING_CLOUD_VERIFICATION, false)
            .putBoolean(KEY_HAS_OWN_MAIN_ACCOUNT, true)
            .putString(KEY_OWN_DEVICE_ID, deviceId)
            .putString(KEY_OWN_WORKSPACE_ID, wsId)
        if (finalGmail.isNotBlank()) {
            editor.putString(KEY_REGISTERED_GMAIL, finalGmail)
            editor.putString(KEY_ORIGINAL_ADMIN_GMAIL, finalGmail)
        }
        editor.apply()

        val primaryDevice = LinkedDeviceInfo(
            deviceId = deviceId,
            deviceName = "Main Phone (Admin)",
            deviceRole = "Admin / Master Device",
            phoneNumber = phone.trim(),
            linkedAt = now,
            lastActive = now,
            isCurrentDevice = true,
            model = getDeviceHardwareModel(),
            permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
            ownerUid = ownerUid,
            active = true,
            userName = finalOwner,
            userGmail = finalGmail,
            canRestoreDeleted = true,
            canPermanentDelete = true
        )
        addLinkedDevice(context, primaryDevice)

        return getAuthInfo(context)
    }

    fun registerSecondaryDevice(
        context: Context,
        phone: String,
        deviceName: String,
        ownerName: String,
        businessName: String,
        workspaceId: String = "",
        permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE,
        registeredGmail: String = "",
        originalAdminGmail: String = "",
        staffUserName: String = "",
        linkedBusinessSyncId: String = "",
        overrideDeviceId: String = "",
        pendingCloudVerification: Boolean = false
    ): DeviceAuthInfo {
        val prefs = getPrefs(context)
        val wasOwnPrimary = prefs.getBoolean(KEY_IS_REGISTERED, false) &&
            (prefs.getString(KEY_DEVICE_ROLE, null) == DeviceAuthInfo.ROLE_PRIMARY ||
                prefs.getBoolean(KEY_HAS_OWN_MAIN_ACCOUNT, false))
        val existingId = prefs.getString(KEY_DEVICE_ID, null)
        val preservedOwnDevId = (prefs.getString(KEY_OWN_DEVICE_ID, "") ?: "").ifBlank {
            if (wasOwnPrimary && !existingId.isNullOrBlank()) existingId else ""
        }
        val preservedOwnWsId = (prefs.getString(KEY_OWN_WORKSPACE_ID, "") ?: "").ifBlank {
            if (wasOwnPrimary) (prefs.getString(KEY_WORKSPACE_ID, "") ?: "") else ""
        }
        val preservedOwnPhone = (prefs.getString(KEY_OWN_PHONE, "") ?: "").ifBlank {
            if (wasOwnPrimary) (prefs.getString(KEY_PHONE, "") ?: "") else ""
        }
        val preservedOwnOwnerName = (prefs.getString(KEY_OWN_OWNER_NAME, "") ?: "").ifBlank {
            if (wasOwnPrimary) (prefs.getString(KEY_OWNER_NAME, "") ?: "") else ""
        }
        // Prevent self-overwriting the device's own Main Admin workspace into a secondary device
        if (wasOwnPrimary && workspaceId.isNotBlank() && workspaceId == preservedOwnWsId) {
            return getAuthInfo(context)
        }
        val cleanOverride = overrideDeviceId.trim()
        val deviceId = when {
            cleanOverride.isNotBlank() -> cleanOverride
            !existingId.isNullOrBlank() && existingId.startsWith("dev_counter") -> existingId
            else -> "dev_counter_" + UUID.randomUUID().toString().replace("-", "").take(10)
        }
        val now = System.currentTimeMillis()
        val dName = deviceName.trim().ifEmpty { "Counter 2" }
        val uName = staffUserName.trim().ifBlank { dName }
        val finalGmail = registeredGmail.trim().ifBlank { prefs.getString(KEY_REGISTERED_GMAIL, "") ?: "" }
        val updatedLinkedIds = (prefs.getStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, emptySet()) ?: emptySet())
            .toMutableSet()
            .apply {
                if (linkedBusinessSyncId.isNotBlank()) add(linkedBusinessSyncId.trim())
            }

        val editor = prefs.edit()
            .putBoolean(KEY_IS_REGISTERED, true)
            .putString(KEY_PHONE, phone.trim())
            .putString(KEY_OWNER_NAME, ownerName.trim())
            .putString(KEY_USER_NAME, uName)
            .putString(KEY_BIZ_NAME, businessName.trim())
            .putString(KEY_DEVICE_ROLE, DeviceAuthInfo.ROLE_SECONDARY)
            .putString(KEY_PERMISSION_MODE, permissionMode)
            .putString(KEY_WORKSPACE_ID, workspaceId)
            .putString(KEY_DEVICE_ID, deviceId)
            .putString(KEY_DEVICE_NAME, dName)
            .putLong(KEY_REGISTERED_AT, now)
            .putBoolean(KEY_CAN_RESTORE_DELETED, false)
            .putBoolean(KEY_CAN_PERMANENT_DELETE, false)
            .putBoolean(KEY_PENDING_CLOUD_VERIFICATION, pendingCloudVerification)
            .putBoolean(KEY_HAS_OWN_MAIN_ACCOUNT, wasOwnPrimary)
            .putString(KEY_OWN_DEVICE_ID, preservedOwnDevId)
            .putString(KEY_OWN_WORKSPACE_ID, preservedOwnWsId)
            .putString(KEY_OWN_PHONE, preservedOwnPhone)
            .putString(KEY_OWN_OWNER_NAME, preservedOwnOwnerName)
            .putStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, updatedLinkedIds)
            // Keep Main Admin Gmail hidden from secondary device preferences
            .remove(KEY_ORIGINAL_ADMIN_GMAIL)
        if (finalGmail.isNotBlank()) {
            editor.putString(KEY_REGISTERED_GMAIL, finalGmail)
        }
        editor.apply()

        if (linkedBusinessSyncId.isNotBlank() && workspaceId.isNotBlank()) {
            recordLinkedBusinessWorkspace(
                context = context,
                businessSyncId = linkedBusinessSyncId,
                workspaceId = workspaceId,
                ownerName = ownerName
            )
        }

        return getAuthInfo(context)
    }

    fun addLinkedBusinessSyncId(context: Context, businessSyncId: String) {
        val clean = businessSyncId.trim()
        if (clean.isBlank()) return
        val prefs = getPrefs(context)
        val set = (prefs.getStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, emptySet()) ?: emptySet()).toMutableSet()
        set.add(clean)
        prefs.edit().putStringSet(KEY_LINKED_BUSINESS_SYNC_IDS, set).apply()
    }

    fun getLinkedDevices(context: Context): List<LinkedDeviceInfo> {
        val prefs = getPrefs(context)
        val json = prefs.getString(KEY_LINKED_DEVICES, null) ?: return emptyList()
        return parseLinkedDevicesJson(json, prefs)
    }

    fun getLinkedDevicesForWorkspace(context: Context, workspaceId: String): List<LinkedDeviceInfo> {
        val cleanWs = workspaceId.trim()
        if (cleanWs.isBlank()) return getLinkedDevices(context)
        val prefs = getPrefs(context)
        val wsJson = prefs.getString("$KEY_LINKED_DEVICES_WS_PREFIX$cleanWs", null)
        if (!wsJson.isNullOrBlank()) {
            return parseLinkedDevicesJson(wsJson, prefs)
        }
        val activeGlobalWs = prefs.getString(KEY_WORKSPACE_ID, "") ?: ""
        return if (activeGlobalWs == cleanWs) getLinkedDevices(context) else emptyList()
    }

    private fun parseLinkedDevicesJson(json: String, prefs: SharedPreferences): List<LinkedDeviceInfo> {
        val list = mutableListOf<LinkedDeviceInfo>()
        val currentDeviceId = prefs.getString(KEY_DEVICE_ID, "") ?: ""
        val ownDeviceId = prefs.getString(KEY_OWN_DEVICE_ID, "") ?: ""

        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val devId = obj.getString("deviceId")
                list.add(
                    LinkedDeviceInfo(
                        deviceId = devId,
                        deviceName = obj.getString("deviceName"),
                        deviceRole = obj.getString("deviceRole"),
                        phoneNumber = obj.optString("phoneNumber", ""),
                        linkedAt = obj.optLong("linkedAt", System.currentTimeMillis()),
                        lastActive = obj.optLong("lastActive", System.currentTimeMillis()),
                        isCurrentDevice = (devId == currentDeviceId || (ownDeviceId.isNotBlank() && devId == ownDeviceId)),
                        model = obj.optString("model", "Android Mobile"),
                        permissionMode = obj.optString("permissionMode", DeviceAuthInfo.PERMISSION_READ_WRITE),
                        ownerUid = obj.optString("ownerUid", ""),
                        active = obj.optBoolean("active", true),
                        userName = obj.optString("userName", ""),
                        userGmail = obj.optString("userGmail", ""),
                        canRestoreDeleted = obj.optBoolean("canRestoreDeleted", false),
                        canPermanentDelete = obj.optBoolean("canPermanentDelete", false)
                    )
                )
            }
        } catch (_: Exception) {}

        return list.distinctBy { it.deviceId }
    }

    private fun serializeLinkedDevices(list: List<LinkedDeviceInfo>): String {
        val deduplicated = list
            .sortedByDescending { it.lastActive }
            .distinctBy { it.deviceId }
        val arr = JSONArray()
        for (item in deduplicated) {
            val obj = JSONObject().apply {
                put("deviceId", item.deviceId)
                put("deviceName", item.deviceName)
                put("deviceRole", item.deviceRole)
                put("phoneNumber", item.phoneNumber)
                put("linkedAt", item.linkedAt)
                put("lastActive", item.lastActive)
                put("model", item.model)
                put("permissionMode", item.permissionMode)
                put("ownerUid", item.ownerUid)
                put("active", item.active)
                put("userName", item.userName)
                put("userGmail", item.userGmail)
                put("canRestoreDeleted", item.canRestoreDeleted)
                put("canPermanentDelete", item.canPermanentDelete)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun saveLinkedDevices(context: Context, list: List<LinkedDeviceInfo>) {
        val encoded = serializeLinkedDevices(list)
        val prefs = getPrefs(context)
        val editor = prefs.edit().putString(KEY_LINKED_DEVICES, encoded)
        val globalWs = (prefs.getString(KEY_WORKSPACE_ID, "") ?: "").trim()
        if (globalWs.isNotBlank()) {
            editor.putString("$KEY_LINKED_DEVICES_WS_PREFIX$globalWs", encoded)
        }
        editor.apply()
    }

    fun saveLinkedDevicesForWorkspace(context: Context, workspaceId: String, list: List<LinkedDeviceInfo>) {
        val cleanWs = workspaceId.trim()
        val encoded = serializeLinkedDevices(list)
        val prefs = getPrefs(context)
        val editor = prefs.edit()
        if (cleanWs.isNotBlank()) {
            editor.putString("$KEY_LINKED_DEVICES_WS_PREFIX$cleanWs", encoded)
        }
        val activeGlobalWs = (prefs.getString(KEY_WORKSPACE_ID, "") ?: "").trim()
        if (cleanWs.isBlank() || activeGlobalWs == cleanWs) {
            editor.putString(KEY_LINKED_DEVICES, encoded)
        }
        editor.apply()
    }

    fun addLinkedDevice(context: Context, device: LinkedDeviceInfo, workspaceId: String = "") {
        val cleanWs = workspaceId.trim()
        val current = (if (cleanWs.isNotBlank()) getLinkedDevicesForWorkspace(context, cleanWs) else getLinkedDevices(context)).toMutableList()
        current.removeAll { it.deviceId == device.deviceId }
        current.add(device)
        if (cleanWs.isNotBlank()) {
            saveLinkedDevicesForWorkspace(context, cleanWs, current)
        } else {
            saveLinkedDevices(context, current)
        }
    }

    fun updateLinkedDevicePermission(context: Context, deviceId: String, permissionMode: String, workspaceId: String = "") {
        val cleanWs = workspaceId.trim()
        val source = if (cleanWs.isNotBlank()) getLinkedDevicesForWorkspace(context, cleanWs) else getLinkedDevices(context)
        val current = source.map {
            if (it.deviceId == deviceId) {
                val isRo = permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY
                val keepRestore = if (isRo) false else it.canRestoreDeleted
                val keepPermDelete = if (isRo) false else it.canPermanentDelete
                it.copy(
                    permissionMode = permissionMode,
                    canRestoreDeleted = keepRestore,
                    canPermanentDelete = keepPermDelete
                )
            } else it
        }
        if (cleanWs.isNotBlank()) {
            saveLinkedDevicesForWorkspace(context, cleanWs, current)
        } else {
            saveLinkedDevices(context, current)
        }
    }

    fun updateLinkedDeviceRestorePermission(context: Context, deviceId: String, allowed: Boolean, workspaceId: String = "") {
        val cleanWs = workspaceId.trim()
        val source = if (cleanWs.isNotBlank()) getLinkedDevicesForWorkspace(context, cleanWs) else getLinkedDevices(context)
        val current = source.map {
            if (it.deviceId == deviceId) it.copy(canRestoreDeleted = allowed) else it
        }
        if (cleanWs.isNotBlank()) {
            saveLinkedDevicesForWorkspace(context, cleanWs, current)
        } else {
            saveLinkedDevices(context, current)
        }
    }

    fun updateLinkedDevicePermanentDeletePermission(context: Context, deviceId: String, allowed: Boolean, workspaceId: String = "") {
        val cleanWs = workspaceId.trim()
        val source = if (cleanWs.isNotBlank()) getLinkedDevicesForWorkspace(context, cleanWs) else getLinkedDevices(context)
        val current = source.map {
            if (it.deviceId == deviceId) it.copy(canPermanentDelete = allowed) else it
        }
        if (cleanWs.isNotBlank()) {
            saveLinkedDevicesForWorkspace(context, cleanWs, current)
        } else {
            saveLinkedDevices(context, current)
        }
    }

    fun removeLinkedDevice(context: Context, deviceId: String, workspaceId: String = "") {
        val cleanWs = workspaceId.trim()
        val current = (if (cleanWs.isNotBlank()) getLinkedDevicesForWorkspace(context, cleanWs) else getLinkedDevices(context)).toMutableList()
        current.removeAll { it.deviceId == deviceId }
        if (cleanWs.isNotBlank()) {
            saveLinkedDevicesForWorkspace(context, cleanWs, current)
        } else {
            saveLinkedDevices(context, current)
        }
    }

    fun cleanupDuplicateSelfDevices(context: Context): List<LinkedDeviceInfo> {
        val current = getLinkedDevices(context)
        if (current.isEmpty()) return current
        val auth = getAuthInfo(context)
        val selfIds = setOf(auth.deviceId.trim(), auth.ownDeviceId.trim())
            .filter { it.isNotBlank() }
            .toSet()
        var keptCurrentSelf = false
        val cleaned = current
            .sortedByDescending {
                when {
                    it.deviceId == auth.deviceId -> Long.MAX_VALUE
                    else -> it.lastActive
                }
            }
            .filter { dev ->
                val cleanId = dev.deviceId.trim()
                if (cleanId.isBlank()) return@filter false
                if (cleanId in selfIds) {
                    if (keptCurrentSelf) return@filter false
                    keptCurrentSelf = true
                    true
                } else {
                    true
                }
            }
        if (cleaned.size != current.size) {
            saveLinkedDevices(context, cleaned)
        }
        return getLinkedDevices(context)
    }

    // Pairing Requests & Live In-App Approval
    fun createPairingRequest(
        context: Context,
        requestingDeviceName: String,
        phone: String,
        fixedOtp: String? = null,
        grantedPermission: String = DeviceAuthInfo.PERMISSION_READ_WRITE
    ): PairingRequest {
        val otp = fixedOtp?.trim()?.takeIf { it.length == 6 }
            ?: (100000 + (Math.random() * 900000).toInt()).toString()
        val requesterDevId = getOrCreateDeviceId(context)
        val request = PairingRequest(
            requestId = "req_" + UUID.randomUUID().toString().replace("-", "").take(10),
            requestingDeviceName = requestingDeviceName.ifEmpty { "Counter Mobile 2" },
            phoneNumber = phone,
            otpCode = otp,
            timestamp = System.currentTimeMillis(),
            status = if (fixedOtp != null) PairingRequest.STATUS_APPROVED else PairingRequest.STATUS_PENDING,
            deviceModel = getDeviceHardwareModel(),
            requesterDeviceId = requesterDevId,
            grantedPermission = grantedPermission
        )

        val obj = JSONObject().apply {
            put("requestId", request.requestId)
            put("requestingDeviceName", request.requestingDeviceName)
            put("phoneNumber", request.phoneNumber)
            put("otpCode", request.otpCode)
            put("timestamp", request.timestamp)
            put("status", request.status)
            put("deviceModel", request.deviceModel)
            put("requesterDeviceId", request.requesterDeviceId)
            put("grantedPermission", request.grantedPermission)
        }

        getPrefs(context).edit().putString(KEY_PENDING_REQUEST, obj.toString()).apply()
        return request
    }

    fun getPendingPairingRequest(context: Context): PairingRequest? {
        val json = getPrefs(context).getString(KEY_PENDING_REQUEST, null) ?: return null
        return try {
            val obj = JSONObject(json)
            PairingRequest(
                requestId = obj.getString("requestId"),
                requestingDeviceName = obj.getString("requestingDeviceName"),
                phoneNumber = obj.getString("phoneNumber"),
                otpCode = obj.getString("otpCode"),
                timestamp = obj.getLong("timestamp"),
                status = obj.getString("status"),
                deviceModel = obj.optString("deviceModel", "Android Mobile"),
                requesterDeviceId = obj.optString("requesterDeviceId", ""),
                grantedPermission = obj.optString("grantedPermission", DeviceAuthInfo.PERMISSION_READ_WRITE)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun approvePairingRequest(
        context: Context,
        requestId: String,
        permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE
    ): Boolean {
        val current = getPendingPairingRequest(context) ?: return false
        if (current.requestId == requestId) {
            val newDevice = LinkedDeviceInfo(
                deviceId = "dev_counter_" + UUID.randomUUID().toString().replace("-", "").take(10),
                deviceName = current.requestingDeviceName,
                deviceRole = if (permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) "Viewer (Read-Only)" else "Counter Staff (Read & Write)",
                phoneNumber = current.phoneNumber,
                linkedAt = System.currentTimeMillis(),
                lastActive = System.currentTimeMillis(),
                isCurrentDevice = false,
                model = current.deviceModel,
                permissionMode = permissionMode,
                active = true
            )
            addLinkedDevice(context, newDevice)

            val approved = current.copy(status = PairingRequest.STATUS_APPROVED, grantedPermission = permissionMode)
            val obj = JSONObject().apply {
                put("requestId", approved.requestId)
                put("requestingDeviceName", approved.requestingDeviceName)
                put("phoneNumber", approved.phoneNumber)
                put("otpCode", approved.otpCode)
                put("timestamp", approved.timestamp)
                put("status", approved.status)
                put("deviceModel", approved.deviceModel)
                put("requesterDeviceId", approved.requesterDeviceId)
                put("grantedPermission", approved.grantedPermission)
            }
            getPrefs(context).edit().putString(KEY_PENDING_REQUEST, obj.toString()).apply()
            return true
        }
        return false
    }

    fun rejectPairingRequest(context: Context) {
        getPrefs(context).edit().remove(KEY_PENDING_REQUEST).apply()
    }

    fun clearRegistration(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}
