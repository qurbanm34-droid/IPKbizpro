package com.example.data.cloud

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.util.Log
import com.example.data.BackupContent
import com.example.data.BackupIntegrityException
import com.example.data.BackupIntegrityHelper
import com.example.data.BackupManager
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DriveAuthExpiredException(message: String) : IllegalStateException(message)

sealed class DriveTokenResult {
    data class Success(val accessToken: String) : DriveTokenResult()
    data class NeedsConsent(val intentSender: IntentSender) : DriveTokenResult()
    data class Error(val message: String, val isAuthExpired: Boolean = false) : DriveTokenResult()
}

/**
 * Manages real automatic Google Drive v3 backup & restore using Google Play Services
 * AuthorizationClient (narrow `drive.file` scope) + OkHttp REST v3 endpoints.
 *
 * Role separation:
 * - Main Admin (`PRIMARY_ADMIN`): saves timestamped verified `Israr_Business_Master_Backup_<wsId>_<ts>.json`
 *   snapshots (retaining latest 5 after upload verification) and is permitted to perform Master Drive Restore.
 * - Linked Device (`SECONDARY_DEVICE`): saves only its own `Israr_Linked_SaveOnly_<deviceId>_<ts>.json`
 *   backup on its own Gmail Drive so it never overwrites the Original Admin's master backup.
 */
class GoogleDriveSyncManager(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val driveApiBaseUrl: String = DEFAULT_DRIVE_API_BASE_URL,
    private val driveUploadBaseUrl: String = DEFAULT_DRIVE_UPLOAD_BASE_URL
) {
    companion object {
        private const val TAG = "GoogleDriveSyncMgr"
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val DEFAULT_DRIVE_API_BASE_URL = "https://www.googleapis.com/drive/v3"
        const val DEFAULT_DRIVE_UPLOAD_BASE_URL = "https://www.googleapis.com/upload/drive/v3"
        const val MAX_VERSIONED_DRIVE_BACKUPS = 5

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        fun resolveBackupPrefix(auth: DeviceAuthInfo): String {
            return if (auth.isPrimaryAdmin) {
                val wsPart = auth.workspaceId.ifBlank { "local" }
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                "Israr_Business_Master_Backup_${wsPart}"
            } else {
                val devPart = auth.deviceId.ifBlank { "linked" }
                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                "Israr_Linked_SaveOnly_${devPart}"
            }
        }

        fun resolveBackupFileName(auth: DeviceAuthInfo, versionSuffix: String = ""): String {
            val prefix = resolveBackupPrefix(auth)
            return if (versionSuffix.isBlank()) {
                "${prefix}.json"
            } else {
                val cleanSuffix = versionSuffix.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
                "${prefix}_${cleanSuffix}.json"
            }
        }

        fun resolveVersionedBackupFileName(auth: DeviceAuthInfo, timestampMillis: Long = System.currentTimeMillis()): String {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMillis))
            return resolveBackupFileName(auth, stamp)
        }

        fun resolveRoleDescription(auth: DeviceAuthInfo): String {
            return if (auth.isPrimaryAdmin) {
                "Israr Business Master Backup (Original Admin: ${auth.registeredGmail.ifBlank { auth.ownerName }})"
            } else {
                "Israr Linked Device Save-Only Backup (${auth.deviceName})"
            }
        }

        /**
         * Stable SHA-256 fingerprint of business backup content EXCLUDING dynamic timestamps
         * (`backupTimestamp` and `formattedDate`), so unchanged data never triggers redundant uploads.
         */
        fun computeContentFingerprint(content: BackupContent): String {
            val json = BackupManager.generateBackupJson(content.copy(timestamp = 0L))
            return sha256Hex(json)
        }

        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    internal fun classifyDriveTokenException(t: Throwable): DriveTokenResult.Error {
        val raw = (t.localizedMessage ?: t.message ?: "").trim()
        val msg = raw.lowercase()
        val isTestingOr403 = msg.contains("403") ||
            msg.contains("access_denied") ||
            msg.contains("unverified") ||
            msg.contains("testing") ||
            msg.contains("developer_error")
        val authExpired = !isTestingOr403 && (
            msg.contains("sign_in") ||
                msg.contains("consent") ||
                msg.contains("401") ||
                msg.contains("revoked") ||
                msg.contains("invalid_grant")
            )
        val friendlyMsg = when {
            isTestingOr403 -> "Google OAuth Testing Mode / 403 access_denied: App requires OAuth Publishing ('In Production') or test-user email approval in Google Cloud Console."
            else -> raw.ifBlank { "Google Drive authorization failed" }
        }
        return DriveTokenResult.Error(friendlyMsg, isAuthExpired = authExpired)
    }

    suspend fun requestDriveAccessToken(context: Context): DriveTokenResult {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val authResult = Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()

            when {
                authResult.hasResolution() && authResult.pendingIntent != null -> {
                    DriveTokenResult.NeedsConsent(authResult.pendingIntent!!.intentSender)
                }
                !authResult.accessToken.isNullOrBlank() -> {
                    DeviceRegistrationManager.setDriveAuthorized(context, true)
                    DriveTokenResult.Success(authResult.accessToken!!)
                }
                else -> {
                    DriveTokenResult.Error("Google Drive access token unavailable", isAuthExpired = true)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "requestDriveAccessToken failed: ${e.message}")
            classifyDriveTokenException(e)
        }
    }

    fun extractTokenFromActivityResult(context: Context, data: Intent?): DriveTokenResult {
        return try {
            if (data == null) {
                return DriveTokenResult.Error("Google Drive consent cancelled", isAuthExpired = false)
            }
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (!token.isNullOrBlank()) {
                DeviceRegistrationManager.setDriveAuthorized(context, true)
                DriveTokenResult.Success(token)
            } else {
                DriveTokenResult.Error("No Drive access token granted", isAuthExpired = true)
            }
        } catch (e: Exception) {
            Log.w(TAG, "extractTokenFromActivityResult failed: ${e.message}")
            classifyDriveTokenException(e)
        }
    }

    /**
     * Uploads a new versioned backup file, verifies via Drive GET metadata that size > 0 bytes,
     * and ONLY AFTER verified upload prunes older files beyond [retainCount] for [prunePrefix].
     */
    suspend fun uploadVersionedVerifiedBackup(
        accessToken: String,
        auth: DeviceAuthInfo,
        jsonContent: String,
        description: String = resolveRoleDescription(auth),
        retainCount: Int = MAX_VERSIONED_DRIVE_BACKUPS
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveVersionedBackupFileName(auth)
            val createdId = uploadMultipart(
                accessToken = accessToken,
                method = "POST",
                url = "$driveUploadBaseUrl/files?uploadType=multipart&fields=id,name,modifiedTime",
                fileName = fileName,
                jsonContent = jsonContent,
                description = description,
                includeNameInMetadata = true
            ).getOrElse { return@withContext Result.failure(it) }

            val verified = verifyUploadedFile(accessToken, createdId)
            if (verified.isFailure) {
                return@withContext Result.failure(verified.exceptionOrNull() ?: IllegalStateException("Drive upload verification failed"))
            }

            if (retainCount > 0) {
                runCatching {
                    pruneOldVersionedBackups(
                        accessToken = accessToken,
                        namePrefix = resolveBackupPrefix(auth),
                        retainCount = retainCount,
                        keepFileId = createdId
                    )
                }
            }
            Result.success(createdId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "uploadVersionedVerifiedBackup failed", e)
            Result.failure(e)
        }
    }

    suspend fun uploadOrUpdateBackup(
        accessToken: String,
        fileName: String,
        jsonContent: String,
        existingFileId: String = "",
        description: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            var targetFileId = existingFileId.trim()
            if (targetFileId.isBlank()) {
                targetFileId = findFileIdByName(accessToken, fileName) ?: ""
            }

            val uploadedId = if (targetFileId.isNotBlank()) {
                val patchRes = uploadMultipart(
                    accessToken = accessToken,
                    method = "PATCH",
                    url = "$driveUploadBaseUrl/files/$targetFileId?uploadType=multipart&fields=id,name,modifiedTime",
                    fileName = fileName,
                    jsonContent = jsonContent,
                    description = description,
                    includeNameInMetadata = false
                )
                if (patchRes.isSuccess) {
                    patchRes.getOrThrow()
                } else {
                    val err = patchRes.exceptionOrNull()
                    if (err is DriveAuthExpiredException) return@withContext Result.failure(err)
                    val msg = err?.message.orEmpty()
                    if (!msg.contains("404")) {
                        return@withContext patchRes
                    }
                    uploadMultipart(
                        accessToken = accessToken,
                        method = "POST",
                        url = "$driveUploadBaseUrl/files?uploadType=multipart&fields=id,name,modifiedTime",
                        fileName = fileName,
                        jsonContent = jsonContent,
                        description = description,
                        includeNameInMetadata = true
                    ).getOrElse { return@withContext Result.failure(it) }
                }
            } else {
                uploadMultipart(
                    accessToken = accessToken,
                    method = "POST",
                    url = "$driveUploadBaseUrl/files?uploadType=multipart&fields=id,name,modifiedTime",
                    fileName = fileName,
                    jsonContent = jsonContent,
                    description = description,
                    includeNameInMetadata = true
                ).getOrElse { return@withContext Result.failure(it) }
            }

            verifyUploadedFile(accessToken, uploadedId).getOrElse {
                return@withContext Result.failure(it)
            }
            Result.success(uploadedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "uploadOrUpdateBackup failed", e)
            Result.failure(e)
        }
    }

    internal fun verifyUploadedFile(accessToken: String, fileId: String): Result<Long> {
        val verifyReq = Request.Builder()
            .url("$driveApiBaseUrl/files/$fileId?fields=id,name,size,md5Checksum")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return httpClient.newCall(verifyReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 401) {
                return@use Result.failure(DriveAuthExpiredException("Google Drive authorization expired (HTTP 401)"))
            }
            if (!resp.isSuccessful) {
                return@use Result.failure(IllegalStateException("Drive verification failed (${resp.code}): $body"))
            }
            val json = JSONObject(body)
            val returnedId = json.optString("id", "")
            val size = json.optString("size", "0").toLongOrNull() ?: json.optLong("size", 0L)
            if (returnedId.isBlank() || size <= 0L) {
                return@use Result.failure(IllegalStateException("Uploaded Drive backup is empty or missing metadata verification (size=$size)"))
            }
            Result.success(size)
        }
    }

    private fun pruneOldVersionedBackups(
        accessToken: String,
        namePrefix: String,
        retainCount: Int,
        keepFileId: String
    ) {
        val safePrefix = namePrefix.replace("'", "\\'")
        val query = "name contains '$safePrefix' and trashed = false"
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val listUrl = "$driveApiBaseUrl/files?q=$encodedQ&orderBy=modifiedTime%20desc&pageSize=30&spaces=drive&fields=files(id,name,modifiedTime)"
        val listReq = Request.Builder()
            .url(listUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val filesArr: JSONArray = httpClient.newCall(listReq).execute().use { resp ->
            if (resp.code == 401 || !resp.isSuccessful) return
            val body = resp.body?.string().orEmpty()
            JSONObject(body).optJSONArray("files") ?: return
        }
        if (filesArr.length() <= retainCount) return

        var kept = 0
        for (i in 0 until filesArr.length()) {
            val obj = filesArr.optJSONObject(i) ?: continue
            val fid = obj.optString("id", "")
            if (fid.isBlank()) continue
            if (fid == keepFileId || kept < retainCount) {
                kept++
                continue
            }
            val delReq = Request.Builder()
                .url("$driveApiBaseUrl/files/$fid")
                .addHeader("Authorization", "Bearer $accessToken")
                .delete()
                .build()
            runCatching { httpClient.newCall(delReq).execute().close() }
        }
    }

    suspend fun findAndDownloadLatestMasterBackup(
        accessToken: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val query = "name contains 'Israr_Business_Master_Backup' and trashed = false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val listUrl = "$driveApiBaseUrl/files?q=$encodedQ&orderBy=modifiedTime%20desc&pageSize=5&spaces=drive&fields=files(id,name,modifiedTime)"
            val listReq = Request.Builder()
                .url(listUrl)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val filesArr: JSONArray = httpClient.newCall(listReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 401) {
                    return@withContext Result.failure(DriveAuthExpiredException("Google Drive authorization expired (HTTP 401)"))
                }
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Drive list failed (${resp.code}): $body"))
                }
                JSONObject(body).optJSONArray("files") ?: JSONArray()
            }

            if (filesArr.length() == 0) {
                return@withContext Result.failure(IllegalStateException("Google Drive پر کوئی Master Backup فائل نہیں ملی۔"))
            }

            var lastVerificationFailure: Throwable? = null
            for (idx in 0 until filesArr.length()) {
                val item = filesArr.getJSONObject(idx)
                val fileId = item.getString("id")
                val fileName = item.optString("name", "Israr_Business_Master_Backup.json")

                val dlReq = Request.Builder()
                    .url("$driveApiBaseUrl/files/$fileId?alt=media")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                val rawContent = httpClient.newCall(dlReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.code == 401) {
                        return@withContext Result.failure(DriveAuthExpiredException("Google Drive authorization expired (HTTP 401)"))
                    }
                    if (!resp.isSuccessful) {
                        lastVerificationFailure = IllegalStateException("Drive download failed (${resp.code}): $body")
                        null
                    } else {
                        body
                    }
                } ?: continue

                try {
                    val verifiedPayload = BackupIntegrityHelper.unwrapAndVerifyBackupJson(rawContent).getOrThrow()
                    BackupManager.parseBackupJson(verifiedPayload)
                    return@withContext Result.success(fileName to verifiedPayload)
                } catch (e: BackupIntegrityException) {
                    lastVerificationFailure = e
                } catch (e: Exception) {
                    lastVerificationFailure = IllegalStateException("Downloaded Drive backup failed structure validation: ${e.message}")
                }
            }

            Result.failure(lastVerificationFailure ?: IllegalStateException("Downloaded Drive backup could not be verified"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "findAndDownloadLatestMasterBackup failed", e)
            Result.failure(e)
        }
    }

    private fun findFileIdByName(accessToken: String, fileName: String): String? {
        val safeName = fileName.replace("'", "\\'")
        val query = "name = '$safeName' and trashed = false"
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val url = "$driveApiBaseUrl/files?q=$encodedQ&spaces=drive&pageSize=1&fields=files(id,name)"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        return httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) {
                throw DriveAuthExpiredException("Google Drive authorization expired (HTTP 401)")
            }
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            val files = JSONObject(body).optJSONArray("files") ?: return@use null
            if (files.length() > 0) files.getJSONObject(0).optString("id", "").takeIf { it.isNotBlank() } else null
        }
    }

    private fun uploadMultipart(
        accessToken: String,
        method: String,
        url: String,
        fileName: String,
        jsonContent: String,
        description: String,
        includeNameInMetadata: Boolean
    ): Result<String> {
        val boundary = "israr_drive_boundary_${System.currentTimeMillis()}"
        val metaObj = JSONObject().apply {
            if (includeNameInMetadata) put("name", fileName)
            put("mimeType", "application/json")
            if (description.isNotBlank()) put("description", description.take(500))
        }

        val multipartBody = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metaObj.toString()).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(jsonContent).append("\r\n")
            append("--").append(boundary).append("--")
        }

        val mediaType = "multipart/related; boundary=$boundary".toMediaType()
        val reqBody = multipartBody.toRequestBody(mediaType)
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $accessToken")

        if (method.equals("PATCH", ignoreCase = true)) {
            reqBuilder.patch(reqBody)
        } else {
            reqBuilder.post(reqBody)
        }

        return httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 401) {
                Result.failure(DriveAuthExpiredException("Google Drive authorization expired (HTTP 401)"))
            } else if (!resp.isSuccessful) {
                Result.failure(IllegalStateException("Google Drive upload failed (${resp.code}): $body"))
            } else {
                val id = JSONObject(body).optString("id", "")
                if (id.isBlank()) {
                    Result.failure(IllegalStateException("Google Drive did not return file ID"))
                } else {
                    Result.success(id)
                }
            }
        }
    }
}
