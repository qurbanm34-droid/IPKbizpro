package com.example.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Offline voice note recorder and player for Khata ledger entries.
 * Saves compact AAC .m4a recordings under context.filesDir/voice_notes (zero external storage permissions).
 */
object VoiceNoteRecorderHelper {

    fun hasRecordPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun createVoiceNoteFile(context: Context, prefix: String = "khata_note"): File {
        val dir = File(context.filesDir, "voice_notes")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${prefix}_${System.currentTimeMillis()}.m4a")
    }

    fun startRecording(context: Context, outputFile: File): MediaRecorder? {
        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(22_050)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder
        } catch (_: Exception) {
            null
        }
    }

    fun stopRecordingSafely(recorder: MediaRecorder?): Boolean {
        if (recorder == null) return false
        return try {
            recorder.stop()
            recorder.release()
            true
        } catch (_: Exception) {
            try {
                recorder.release()
            } catch (_: Exception) {
            }
            false
        }
    }

    fun fileExists(pathOrUri: String): Boolean {
        if (pathOrUri.isBlank()) return false
        return try {
            File(pathOrUri).let { it.exists() && it.length() > 0L }
        } catch (_: Exception) {
            false
        }
    }

    private var activeRecorder: MediaRecorder? = null
    private var activeOutputPath: String? = null
    private var activePlayer: MediaPlayer? = null

    fun isRecording(): Boolean = activeRecorder != null

    fun startRecording(context: Context): String? {
        stopRecording()
        val file = createVoiceNoteFile(context)
        val rec = startRecording(context, file) ?: return null
        activeRecorder = rec
        activeOutputPath = file.absolutePath
        return file.absolutePath
    }

    fun stopRecording(): String? {
        val rec = activeRecorder
        val path = activeOutputPath
        activeRecorder = null
        activeOutputPath = null
        if (rec == null) return null
        val stopped = stopRecordingSafely(rec)
        return if (stopped && path != null && fileExists(path)) path else path?.takeIf { fileExists(it) }
    }

    fun playVoiceNote(path: String, onCompletion: () -> Unit, onError: () -> Unit): MediaPlayer? {
        return try {
            val player = MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener {
                    try { it.release() } catch (_: Exception) {}
                    if (activePlayer === it) activePlayer = null
                    onCompletion()
                }
                setOnErrorListener { mp, _, _ ->
                    try { mp.release() } catch (_: Exception) {}
                    if (activePlayer === mp) activePlayer = null
                    onError()
                    true
                }
                prepare()
                start()
            }
            activePlayer = player
            player
        } catch (_: Exception) {
            onError()
            null
        }
    }

    fun playAudio(path: String, onCompleted: () -> Unit): Boolean {
        stopPlayback()
        if (!fileExists(path)) {
            onCompleted()
            return false
        }
        val player = playVoiceNote(
            path = path,
            onCompletion = onCompleted,
            onError = onCompleted
        )
        return player != null
    }

    fun stopPlayback() {
        val p = activePlayer
        activePlayer = null
        if (p != null) {
            try {
                if (p.isPlaying) p.stop()
            } catch (_: Exception) {}
            try {
                p.release()
            } catch (_: Exception) {}
        }
    }

    fun deleteFileIfExists(path: String) {
        if (path.isBlank()) return
        try {
            File(path).delete()
        } catch (_: Exception) {}
    }
}
