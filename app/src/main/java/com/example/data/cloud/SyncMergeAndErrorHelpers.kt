package com.example.data.cloud

import com.example.data.entity.SyncStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.IOException

object SyncConflictResolutionPolicy {
    /**
     * Determines whether the existing local record is strictly newer or contains unsynced local edits
     * that must NOT be overwritten by an older incoming cloud or backup record.
     */
    fun shouldPreserveLocalRecord(
        localSyncStatus: String,
        localUpdatedAt: Long,
        localRevision: Int,
        incomingUpdatedAt: Long,
        incomingRevision: Int,
        isUntouchedPlaceholder: Boolean = false
    ): Boolean {
        if (isUntouchedPlaceholder) return false

        // Rule 1: Strictly newer local timestamp always wins (even if local was already SYNCED)
        if (incomingUpdatedAt > 0L && localUpdatedAt > incomingUpdatedAt) {
            return true
        }
        // Rule 2: Equal timestamp with strictly higher local revision wins
        if (incomingUpdatedAt > 0L && localUpdatedAt == incomingUpdatedAt && localRevision > incomingRevision) {
            return true
        }
        // Rule 3: Unsynced local mutations at equal/newer version should not be overwritten silently
        if ((localSyncStatus == SyncStatus.PENDING || localSyncStatus == SyncStatus.FAILED) &&
            (incomingUpdatedAt <= 0L || localUpdatedAt >= incomingUpdatedAt) &&
            localRevision >= incomingRevision
        ) {
            return true
        }
        return false
    }
}

enum class ConflictResolutionOutcome {
    AUTO_MERGE_IDENTICAL,
    AUTO_USE_LOCAL,
    AUTO_USE_CLOUD,
    NEEDS_MANUAL_REVIEW
}

data class ConflictEvaluationResult(
    val outcome: ConflictResolutionOutcome,
    val reason: String
)

/**
 * Deterministic automatic conflict resolver:
 * 1. Identical core values (ignoring minor revision/provenance metadata) auto-merge immediately.
 * 2. Clear timestamp winners (>2s gap) resolve automatically without blocking sync.
 * 3. Simultaneous edits resolve via Main Device (Admin) authority or higher revision when safe,
 *    only escalating to manual review for truly irreconcilable concurrent critical financial/deletion edits.
 */
object AutoConflictResolver {
    const val SIMULTANEOUS_WINDOW_MS = 2_000L

    fun evaluate(
        coreFieldsMatch: Boolean,
        localUpdatedAt: Long,
        cloudUpdatedAt: Long,
        localRevision: Int,
        cloudRevision: Int,
        isLocalPrimaryAdmin: Boolean,
        isCloudFromMainAdmin: Boolean,
        isCriticalFinancialDivergence: Boolean
    ): ConflictEvaluationResult {
        if (coreFieldsMatch) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                reason = "Core values match across Local and Cloud"
            )
        }
        if (cloudUpdatedAt <= 0L && localUpdatedAt > 0L) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_LOCAL,
                reason = "Local timestamp is valid while cloud timestamp is missing"
            )
        }
        if (localUpdatedAt <= 0L && cloudUpdatedAt > 0L) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_CLOUD,
                reason = "Cloud timestamp is valid while local timestamp is missing"
            )
        }

        val timeDelta = kotlin.math.abs(localUpdatedAt - cloudUpdatedAt)
        if (timeDelta > SIMULTANEOUS_WINDOW_MS) {
            return if (localUpdatedAt > cloudUpdatedAt) {
                ConflictEvaluationResult(
                    outcome = ConflictResolutionOutcome.AUTO_USE_LOCAL,
                    reason = "Latest local edit wins deterministically"
                )
            } else {
                ConflictEvaluationResult(
                    outcome = ConflictResolutionOutcome.AUTO_USE_CLOUD,
                    reason = "Latest cloud edit wins deterministically"
                )
            }
        }

        // Near-simultaneous edit window (<= 2s): honor Main Device authority
        if (isLocalPrimaryAdmin && !isCloudFromMainAdmin) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_LOCAL,
                reason = "Main Device authority resolves simultaneous edit"
            )
        }
        if (!isLocalPrimaryAdmin && isCloudFromMainAdmin) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_CLOUD,
                reason = "Main Device authority from cloud resolves simultaneous edit"
            )
        }

        if (localRevision > cloudRevision) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_LOCAL,
                reason = "Higher local revision ($localRevision > $cloudRevision) wins"
            )
        }
        if (cloudRevision > localRevision) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_CLOUD,
                reason = "Higher cloud revision ($cloudRevision > $localRevision) wins"
            )
        }

        if (isCriticalFinancialDivergence) {
            return ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW,
                reason = "Simultaneous conflicting financial edit requires user confirmation"
            )
        }

        return if (cloudUpdatedAt >= localUpdatedAt) {
            ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_CLOUD,
                reason = "Non-critical simultaneous difference synced from cloud"
            )
        } else {
            ConflictEvaluationResult(
                outcome = ConflictResolutionOutcome.AUTO_USE_LOCAL,
                reason = "Non-critical simultaneous difference retained locally"
            )
        }
    }
}

data class ClassifiedSyncError(
    val isOfflineOrTransient: Boolean,
    val isMembershipMissing: Boolean,
    val userFriendlyMessage: String,
    val isAuthExpiredOrRevoked: Boolean = false
)

object CloudSyncErrorClassifier {
    fun isRetryableException(t: Throwable): Boolean {
        if (t is DriveAuthExpiredException || t is DriveApiDisabledException) return false
        if (t is IOException) return true
        if (t is FirebaseFirestoreException) {
            return when (t.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED,
                FirebaseFirestoreException.Code.UNKNOWN -> true
                else -> false
            }
        }
        val msg = t.message?.lowercase().orEmpty()
        return msg.contains("unavailable") ||
            msg.contains("timeout") ||
            msg.contains("timed out") ||
            msg.contains("connection reset") ||
            msg.contains("network") ||
            msg.contains("unable to resolve host")
    }

    fun isAuthExpiredException(t: Throwable): Boolean {
        if (t is DriveAuthExpiredException) return true
        if (t is FirebaseFirestoreException &&
            t.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
        ) {
            return true
        }
        val msg = (t.localizedMessage ?: t.message ?: "").lowercase()
        return msg.contains("unauthenticated") ||
            msg.contains("401") ||
            msg.contains("invalid_grant") ||
            msg.contains("token expired") ||
            msg.contains("auth expired") ||
            msg.contains("revoked")
    }

    fun classify(
        t: Throwable,
        isMemberInWorkspace: Boolean = true,
        isReadOnly: Boolean = false
    ): ClassifiedSyncError {
        val raw = t.localizedMessage ?: t.message ?: ""
        val lower = raw.lowercase()

        if (isAuthExpiredException(t)) {
            return ClassifiedSyncError(
                isOfflineOrTransient = false,
                isMembershipMissing = false,
                isAuthExpiredOrRevoked = true,
                userFriendlyMessage = "گوگل اکاؤنٹ یا Drive اجازت کی میعاد ختم ہو گئی ہے — دوبارہ کنیکٹ (Reconnect) کریں۔"
            )
        }

        if (isRetryableException(t) || lower.contains("offline")) {
            return ClassifiedSyncError(
                isOfflineOrTransient = true,
                isMembershipMissing = false,
                userFriendlyMessage = "انٹرنیٹ یا کلاؤڈ سرور عارضی طور پر دستیاب نہیں — ڈیٹا محفوظ ہے، خودکار دوبارہ کوشش جاری ہے۔"
            )
        }

        if (lower.contains("app check") || lower.contains("appcheck") || lower.contains("attestation")) {
            return ClassifiedSyncError(
                isOfflineOrTransient = false,
                isMembershipMissing = false,
                userFriendlyMessage = "Firebase App Check verification pending on this debug/test install — verify Release APK or App Check token in Firebase Console."
            )
        }

        val isPermDenied = (t is FirebaseFirestoreException &&
            t.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) ||
            lower.contains("permission_denied") ||
            lower.contains("missing or insufficient permissions")

        if (isPermDenied) {
            return when {
                isReadOnly -> ClassifiedSyncError(
                    isOfflineOrTransient = false,
                    isMembershipMissing = false,
                    userFriendlyMessage = "Read-Only رسائی: اس ڈیوائس سے صرف ریکارڈ دیکھا جا سکتا ہے، تبدیلی نہیں کی جا سکتی۔"
                )
                !isMemberInWorkspace -> ClassifiedSyncError(
                    isOfflineOrTransient = false,
                    isMembershipMissing = true,
                    userFriendlyMessage = "کلاؤڈ ورک اسپیس ممبرشپ مکمل نہیں: مین موبائل سے QR یا OTP لنک دوبارہ کریں (لوکل اور Wi-Fi سنک کام کر رہے ہیں)۔"
                )
                else -> ClassifiedSyncError(
                    isOfflineOrTransient = false,
                    isMembershipMissing = false,
                    userFriendlyMessage = "کلاؤڈ اجازت (Permission) ابھی اپڈیٹ ہو رہی ہے — مین موبائل پر انٹرنیٹ چلائیں اور دوبارہ سنک کریں۔"
                )
            }
        }

        if (lower.contains("900kb") || lower.contains("940kb") || lower.contains("too large")) {
            return ClassifiedSyncError(
                isOfflineOrTransient = false,
                isMembershipMissing = false,
                userFriendlyMessage = "بیک اپ سنیپ شاٹ حد سے بڑا ہے، مگر تمام ریکارڈز کلاؤڈ ٹیبلز اور فون فولڈر میں محفوظ ہیں۔"
            )
        }

        return ClassifiedSyncError(
            isOfflineOrTransient = false,
            isMembershipMissing = false,
            userFriendlyMessage = raw.ifBlank { "کلاؤڈ سنک میں عارضی رکاوٹ — دوبارہ کوشش دستیاب ہے" }.take(220)
        )
    }

    fun isNonRetryableErrorMessage(message: String?): Boolean {
        val lower = message?.lowercase()?.trim().orEmpty()
        if (lower.isBlank()) return false
        return lower.contains("read-only") ||
            lower.contains("read_only") ||
            lower.contains("ممبرشپ") ||
            lower.contains("membership") ||
            lower.contains("reconnection required") ||
            lower.contains("reconnect") ||
            lower.contains("403") ||
            lower.contains("access_denied") ||
            lower.contains("testing mode") ||
            lower.contains("drive api") ||
            lower.contains("not enabled") ||
            lower.contains("accessnotconfigured") ||
            lower.contains("service_disabled") ||
            lower.contains("insufficient") ||
            lower.contains("quota") ||
            lower.contains("self-pairing") ||
            lower.contains("منظوری ضروری")
    }
}
