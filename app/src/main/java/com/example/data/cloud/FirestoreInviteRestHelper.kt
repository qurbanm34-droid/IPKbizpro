package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.DeviceAuthInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class RestQrInviteDocument(
    val workspaceId: String,
    val adminUid: String,
    val businessName: String,
    val businessSyncId: String,
    val grantedPermission: String,
    val mode: String,
    val used: Boolean,
    val maxUses: Int,
    val useCount: Int,
    val hasMultiUse: Boolean,
    val expiresAtMillis: Long
)

/**
 * Direct authenticated Firestore v1 REST helper for QR/OTP invite & workspace creation.
 * Bypasses Firestore Android SDK's persistent cache FIFO write queue / cold gRPC stalls while
 * still enforcing 100% of Firestore Security Rules via Firebase Auth ID Token.
 */
internal object FirestoreInviteRestHelper {
    private const val TAG = "FirestoreInviteRest"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(9, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .writeTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    private fun resolveProjectAndDb(context: Context): Pair<String, String>? {
        val projectId = try {
            FirebaseApp.getInstance().options.projectId?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val dbId = try {
            context.getString(R.string.firestore_database_id).trim()
        } catch (_: Exception) {
            ""
        }
        if (projectId.isBlank() || dbId.isBlank()) return null
        return projectId to dbId
    }

    private suspend fun fetchTokens(user: FirebaseUser, forceRefresh: Boolean = false): Pair<String, String?> {
        val idToken = withTimeoutOrNull(5_000L) {
            user.getIdToken(forceRefresh).await()?.token
        }.orEmpty()
        val appCheckToken = try {
            withTimeoutOrNull(1_800L) {
                FirebaseAppCheck.getInstance().getAppCheckToken(false).await()?.token
            }
        } catch (_: Exception) {
            null
        }
        return idToken to appCheckToken
    }

    suspend fun getWorkspaceOwnerUidViaRest(
        context: Context,
        user: FirebaseUser,
        workspaceId: String
    ): Result<String?> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents/workspaces/$workspaceId"
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    200 -> {
                        val root = JSONObject(bodyStr)
                        val fields = root.optJSONObject("fields")
                        val ownerUid = fields?.optJSONObject("ownerUid")?.optString("stringValue", "").orEmpty()
                        Result.success(ownerUid.ifBlank { null })
                    }
                    404 -> Result.success(null)
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $bodyStr"))
                    else -> Result.failure(IOException("Firestore REST workspace get HTTP ${resp.code}: $bodyStr"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createWorkspaceViaRest(
        context: Context,
        user: FirebaseUser,
        workspaceId: String,
        phone: String,
        ownerName: String,
        businessName: String,
        deviceId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }
        val docPath = "projects/$projectId/databases/$dbId/documents/workspaces/$workspaceId"
        val fields = JSONObject().apply {
            put("ownerUid", strVal(user.uid))
            put("ownerEmail", strVal((user.email ?: "").trim().lowercase().take(200)))
            put("ownerPhone", strVal(phone.trim().take(40)))
            put("ownerName", strVal(ownerName.trim().ifBlank { user.displayName?.takeIf { it.isNotBlank() } ?: "Owner" }.take(120)))
            put("adminDeviceId", strVal(sanitizeFirestoreId(deviceId, "dev")))
            put("businessName", strVal(businessName.trim().ifBlank { "My Business" }.take(150)))
            put(
                "memberUids",
                JSONObject().put(
                    "arrayValue",
                    JSONObject().put("values", JSONArray().put(strVal(user.uid)))
                )
            )
            put(
                "memberRoles",
                JSONObject().put(
                    "mapValue",
                    JSONObject().put("fields", JSONObject().put(user.uid, strVal(DeviceAuthInfo.PERMISSION_ADMIN)))
                )
            )
            put("minRequiredVersionCode", intVal(BuildConfig.VERSION_CODE.toLong()))
            put("latestVersionCode", intVal(BuildConfig.VERSION_CODE.toLong()))
            put("latestVersionName", strVal(BuildConfig.VERSION_NAME.take(40)))
            put("forceUpdate", boolVal(true))
            put("updateMessage", strVal("برائے مہربانی ایپ کا تازہ ترین ورژن انسٹال کریں۔"))
        }

        val writeObj = JSONObject().apply {
            put("update", JSONObject().apply {
                put("name", docPath)
                put("fields", fields)
            })
            put("updateTransforms", JSONArray().apply {
                put(JSONObject().put("fieldPath", "createdAt").put("setToServerValue", "REQUEST_TIME"))
                put(JSONObject().put("fieldPath", "updatedAt").put("setToServerValue", "REQUEST_TIME"))
            })
            put("currentDocument", JSONObject().put("exists", false))
        }
        val payload = JSONObject().put("writes", JSONArray().put(writeObj)).toString()
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents:commit"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA))
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(workspaceId)
                    409 -> Result.success(workspaceId) // Already exists
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $bodyStr"))
                    else -> Result.failure(IOException("Firestore REST workspace commit HTTP ${resp.code}: $bodyStr"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun writeQrInviteViaRest(
        context: Context,
        user: FirebaseUser,
        inviteToken: String,
        workspaceId: String,
        businessName: String,
        businessSyncId: String,
        grantedPermission: String,
        mode: String,
        maxUses: Int,
        expiresAtMillis: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }

        val docPath = "projects/$projectId/databases/$dbId/documents/qr_invites/$inviteToken"
        val fields = JSONObject().apply {
            put("workspaceId", strVal(workspaceId))
            put("adminUid", strVal(user.uid))
            put("businessName", strVal(businessName.trim().ifBlank { "IPKbizpro" }.take(150)))
            put("businessSyncId", strVal(businessSyncId.trim().take(120)))
            put("grantedPermission", strVal(grantedPermission))
            put("mode", strVal(mode))
            put("used", boolVal(false))
            put("maxUses", intVal(maxUses.toLong()))
            put("useCount", intVal(0L))
            put("claimedByUid", strVal(""))
            put("expiresAtMillis", intVal(expiresAtMillis))
        }
        val writeObj = JSONObject().apply {
            put("update", JSONObject().apply {
                put("name", docPath)
                put("fields", fields)
            })
            put("updateTransforms", JSONArray().apply {
                put(JSONObject().put("fieldPath", "createdAt").put("setToServerValue", "REQUEST_TIME"))
                put(JSONObject().put("fieldPath", "updatedAt").put("setToServerValue", "REQUEST_TIME"))
            })
        }
        val payload = JSONObject().put("writes", JSONArray().put(writeObj)).toString()
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents:commit"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA))
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(Unit)
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $bodyStr"))
                    else -> {
                        Log.w(TAG, "writeQrInviteViaRest failed HTTP ${resp.code}: $bodyStr")
                        Result.failure(IOException("Firestore REST invite HTTP ${resp.code}: $bodyStr"))
                    }
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchQrInviteViaRest(
        context: Context,
        user: FirebaseUser,
        inviteToken: String
    ): Result<RestQrInviteDocument?> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents/qr_invites/$inviteToken"
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    200 -> {
                        val fields = JSONObject(bodyStr).optJSONObject("fields")
                            ?: return@withContext Result.success(null)
                        Result.success(parseQrInviteFields(fields))
                    }
                    404 -> Result.success(null)
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $bodyStr"))
                    else -> Result.failure(IOException("Firestore REST get invite HTTP ${resp.code}: $bodyStr"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun parseQrInviteFields(fields: JSONObject): RestQrInviteDocument {
        val hasMax = fields.has("maxUses") && fields.has("useCount")
        val maxUses = fields.optJSONObject("maxUses")?.optString("integerValue", "1")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val useCount = fields.optJSONObject("useCount")?.optString("integerValue", "0")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val expiresAt = fields.optJSONObject("expiresAtMillis")?.optString("integerValue", "0")?.toLongOrNull() ?: 0L
        return RestQrInviteDocument(
            workspaceId = fields.optJSONObject("workspaceId")?.optString("stringValue", "").orEmpty(),
            adminUid = fields.optJSONObject("adminUid")?.optString("stringValue", "").orEmpty(),
            businessName = fields.optJSONObject("businessName")?.optString("stringValue", "Business").orEmpty().ifBlank { "Business" },
            businessSyncId = fields.optJSONObject("businessSyncId")?.optString("stringValue", "").orEmpty(),
            grantedPermission = fields.optJSONObject("grantedPermission")?.optString("stringValue", DeviceAuthInfo.PERMISSION_READ_WRITE)
                .orEmpty().ifBlank { DeviceAuthInfo.PERMISSION_READ_WRITE },
            mode = fields.optJSONObject("mode")?.optString("stringValue", "OTP").orEmpty(),
            used = fields.optJSONObject("used")?.optBoolean("booleanValue", false) ?: false,
            maxUses = maxUses,
            useCount = useCount,
            hasMultiUse = hasMax,
            expiresAtMillis = expiresAt
        )
    }

    internal data class RestWorkspaceMeta(
        val ownerUid: String,
        val ownerEmail: String,
        val memberUids: List<String>,
        val memberRoles: Map<String, String>
    )

    suspend fun getWorkspaceMetaViaRest(
        context: Context,
        user: FirebaseUser,
        workspaceId: String
    ): Result<RestWorkspaceMeta?> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents/workspaces/$workspaceId"
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    200 -> {
                        val fields = JSONObject(bodyStr).optJSONObject("fields")
                            ?: return@withContext Result.success(null)
                        val ownerUid = fields.optJSONObject("ownerUid")?.optString("stringValue", "").orEmpty()
                        val ownerEmail = fields.optJSONObject("ownerEmail")?.optString("stringValue", "").orEmpty()
                        val memberArr = fields.optJSONObject("memberUids")
                            ?.optJSONObject("arrayValue")
                            ?.optJSONArray("values")
                        val members = mutableListOf<String>()
                        if (memberArr != null) {
                            for (i in 0 until memberArr.length()) {
                                val v = memberArr.optJSONObject(i)?.optString("stringValue", "").orEmpty()
                                if (v.isNotBlank()) members.add(v)
                            }
                        }
                        val rolesFields = fields.optJSONObject("memberRoles")
                            ?.optJSONObject("mapValue")
                            ?.optJSONObject("fields")
                        val roles = mutableMapOf<String, String>()
                        if (rolesFields != null) {
                            val keys = rolesFields.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val roleVal = rolesFields.optJSONObject(k)?.optString("stringValue", "").orEmpty()
                                if (roleVal.isNotBlank()) roles[k] = roleVal
                            }
                        }
                        Result.success(
                            RestWorkspaceMeta(
                                ownerUid = ownerUid,
                                ownerEmail = ownerEmail,
                                memberUids = members,
                                memberRoles = roles
                            )
                        )
                    }
                    404 -> Result.success(null)
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $bodyStr"))
                    else -> Result.failure(IOException("Firestore REST workspace get HTTP ${resp.code}: $bodyStr"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadCloudVaultViaRest(
        context: Context,
        user: FirebaseUser,
        workspaceId: String,
        backupDocId: String,
        adminUid: String,
        memberUids: List<String>,
        deviceId: String,
        deviceName: String,
        ownerEmail: String,
        roleType: String,
        contentHash: String,
        payloadJson: String,
        updatedAtMillis: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }
        val docPath = "projects/$projectId/databases/$dbId/documents/workspaces/$workspaceId/cloud_backups/$backupDocId"
        val memberJsonArr = JSONArray().apply {
            memberUids.distinct().take(60).forEach { uid -> put(strVal(uid)) }
        }
        val fields = JSONObject().apply {
            put("workspaceId", strVal(workspaceId))
            put("adminUid", strVal(adminUid))
            put("memberUids", JSONObject().put("arrayValue", JSONObject().put("values", memberJsonArr)))
            put("deviceId", strVal(deviceId))
            put("deviceName", strVal(deviceName))
            put("ownerEmail", strVal(ownerEmail))
            put("roleType", strVal(roleType))
            put("contentHash", strVal(contentHash))
            put("payloadJson", strVal(payloadJson))
            put("updatedAtMillis", intVal(updatedAtMillis))
        }
        val writeObj = JSONObject().apply {
            put("update", JSONObject().apply {
                put("name", docPath)
                put("fields", fields)
            })
            put("updateTransforms", JSONArray().apply {
                put(JSONObject().put("fieldPath", "createdAt").put("setToServerValue", "REQUEST_TIME"))
                put(JSONObject().put("fieldPath", "updatedAt").put("setToServerValue", "REQUEST_TIME"))
            })
        }
        val body = JSONObject().put("writes", JSONArray().put(writeObj)).toString()
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents:commit"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val respStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(backupDocId)
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $respStr"))
                    else -> Result.failure(IOException("Firestore REST Cloud Vault HTTP ${resp.code}: $respStr"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadEscrowVaultViaRest(
        context: Context,
        user: FirebaseUser,
        vaultKey: String,
        ownerEmail: String,
        workspaceId: String,
        businessName: String,
        snapshotJson: String,
        updatedAtMillis: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        val (projectId, dbId) = resolveProjectAndDb(context)
            ?: return@withContext Result.failure(IllegalStateException("Firebase project config missing"))
        val (idToken, appCheckToken) = fetchTokens(user)
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Firebase Auth token unavailable"))
        }
        val docPath = "projects/$projectId/databases/$dbId/documents/recovery_vault/$vaultKey"
        val fields = JSONObject().apply {
            put("ownerUid", strVal(user.uid))
            put("ownerEmail", strVal(ownerEmail))
            put("workspaceId", strVal(workspaceId))
            put("businessName", strVal(businessName))
            put("snapshotJson", strVal(snapshotJson))
            put("updatedAtMillis", intVal(updatedAtMillis))
        }
        val writeObj = JSONObject().apply {
            put("update", JSONObject().apply {
                put("name", docPath)
                put("fields", fields)
            })
            put("updateTransforms", JSONArray().apply {
                put(JSONObject().put("fieldPath", "createdAt").put("setToServerValue", "REQUEST_TIME"))
                put(JSONObject().put("fieldPath", "updatedAt").put("setToServerValue", "REQUEST_TIME"))
            })
        }
        val body = JSONObject().put("writes", JSONArray().put(writeObj)).toString()
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/$dbId/documents:commit"
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .header("Authorization", "Bearer $idToken")
        if (!appCheckToken.isNullOrBlank()) {
            reqBuilder.header("X-Firebase-AppCheck", appCheckToken)
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val respStr = resp.body?.string().orEmpty()
                when (resp.code) {
                    in 200..299 -> Result.success(vaultKey)
                    401 -> Result.failure(IllegalStateException("UNAUTHENTICATED: HTTP 401"))
                    403 -> Result.failure(IllegalStateException("PERMISSION_DENIED: $respStr"))
                    else -> Result.failure(IOException("Firestore REST Escrow Vault HTTP ${resp.code}: $respStr"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun strVal(v: String) = JSONObject().put("stringValue", v)
    private fun intVal(v: Long) = JSONObject().put("integerValue", v.toString())
    private fun boolVal(v: Boolean) = JSONObject().put("booleanValue", v)
}
