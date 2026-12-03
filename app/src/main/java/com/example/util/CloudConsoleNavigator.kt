package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.google.firebase.FirebaseApp
import java.security.MessageDigest

/**
 * Provides pre-targeted Google Cloud Console & Firebase Console deep-links for this app's
 * configured Firebase/GCP project so the owner/developer can jump straight to the OAuth Consent
 * Screen ("Publish App" / Add Testers), Drive API Enable page, or Firebase Auth Providers
 * in a single tap.
 */
object CloudConsoleNavigator {
    const val FALLBACK_PROJECT_ID = "gen-lang-client-0449223607"

    fun resolveProjectId(context: Context?): String {
        if (context == null) return FALLBACK_PROJECT_ID
        val fromApp = runCatching {
            FirebaseApp.getInstance().options.projectId?.trim().orEmpty()
        }.getOrDefault("")
        return fromApp.ifBlank { FALLBACK_PROJECT_ID }
    }

    fun oauthConsentScreenUrl(projectId: String = FALLBACK_PROJECT_ID): String {
        val clean = projectId.trim().ifBlank { FALLBACK_PROJECT_ID }
        return "https://console.cloud.google.com/apis/credentials/consent?project=$clean"
    }

    fun oauthCredentialsUrl(projectId: String = FALLBACK_PROJECT_ID): String {
        val clean = projectId.trim().ifBlank { FALLBACK_PROJECT_ID }
        return "https://console.cloud.google.com/apis/credentials?project=$clean"
    }

    fun driveApiLibraryUrl(projectId: String = FALLBACK_PROJECT_ID): String {
        val clean = projectId.trim().ifBlank { FALLBACK_PROJECT_ID }
        return "https://console.cloud.google.com/apis/library/drive.googleapis.com?project=$clean"
    }

    fun firebaseAuthProvidersUrl(projectId: String = FALLBACK_PROJECT_ID): String {
        val clean = projectId.trim().ifBlank { FALLBACK_PROJECT_ID }
        return "https://console.firebase.google.com/project/$clean/authentication/providers"
    }

    fun openUrlInBrowser(context: Context, url: String, fallbackToastLabel: String = "Console"): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            copyText(context, url, "$fallbackToastLabel URL")
            false
        }
    }

    fun openOAuthConsentScreen(context: Context): Boolean =
        openUrlInBrowser(context, oauthConsentScreenUrl(resolveProjectId(context)), "OAuth Consent Screen")

    fun openDriveApiLibrary(context: Context): Boolean =
        openUrlInBrowser(context, driveApiLibraryUrl(resolveProjectId(context)), "Google Drive API")

    fun openFirebaseAuthProviders(context: Context): Boolean =
        openUrlInBrowser(context, firebaseAuthProvidersUrl(resolveProjectId(context)), "Firebase Auth Providers")

    fun openOAuthCredentials(context: Context): Boolean =
        openUrlInBrowser(context, oauthCredentialsUrl(resolveProjectId(context)), "OAuth Credentials")

    @Suppress("DEPRECATION")
    fun getAppSigningSha1(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkg = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val info = pkg.signingInfo
                val sigs = if (info?.hasMultipleSigners() == true) info.apkContentsSigners else info?.signingCertificateHistory
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val pkg = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                pkg.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching "Unavailable"
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrDefault("Unavailable")
    }

    fun buildTesterSetupSummary(context: Context): String {
        val projectId = resolveProjectId(context)
        val sha1 = getAppSigningSha1(context)
        return buildString {
            appendLine("IPKbizpro Cloud & OAuth Setup Summary")
            appendLine("Package Name: ${context.packageName}")
            appendLine("GCP / Firebase Project: $projectId")
            appendLine("Signing SHA-1: $sha1")
            appendLine("OAuth Consent Screen (Publish App -> Production): ${oauthConsentScreenUrl(projectId)}")
            appendLine("Enable Google Drive API: ${driveApiLibraryUrl(projectId)}")
            appendLine("Firebase Auth Providers (Google + Email/Password): ${firebaseAuthProvidersUrl(projectId)}")
        }.trim()
    }

    fun copyText(context: Context, value: String, label: String = "Details") {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            Toast.makeText(context, "✅ $label copied", Toast.LENGTH_SHORT).show()
        }
    }
}
