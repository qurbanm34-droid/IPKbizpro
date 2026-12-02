package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object PdfLedgerImportHelper {
    private const val MAX_RENDER_PAGES = 6
    private const val TARGET_PAGE_WIDTH_PX = 1240

    fun renderPdfPagesToBitmaps(context: Context, uri: Uri): Result<List<Bitmap>> {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        val bitmaps = mutableListOf<Bitmap>()
        return try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return Result.failure(IllegalStateException("Unable to open selected PDF file."))
            renderer = PdfRenderer(pfd)
            val pageCount = renderer.pageCount.coerceAtMost(MAX_RENDER_PAGES)
            if (pageCount <= 0) {
                return Result.failure(IllegalStateException("Selected PDF contains no pages."))
            }
            for (index in 0 until pageCount) {
                val page = renderer.openPage(index)
                try {
                    val srcW = page.width.coerceAtLeast(1)
                    val srcH = page.height.coerceAtLeast(1)
                    val scale = (TARGET_PAGE_WIDTH_PX.toFloat() / srcW.toFloat()).coerceIn(1.0f, 2.5f)
                    val outW = (srcW * scale).toInt().coerceIn(320, 1600)
                    val outH = (srcH * scale).toInt().coerceIn(320, 2200)
                    val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmaps.add(bmp)
                } finally {
                    page.close()
                }
            }
            Result.success(bitmaps)
        } catch (t: Throwable) {
            recycleBitmaps(bitmaps)
            Result.failure(IllegalStateException(t.localizedMessage ?: "Failed to read PDF pages."))
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }

    fun recycleBitmaps(bitmaps: List<Bitmap>) {
        bitmaps.forEach { bmp ->
            try {
                if (!bmp.isRecycled) bmp.recycle()
            } catch (_: Exception) {
            }
        }
    }

    private val dateFormats = listOf(
        "dd/MM/yyyy",
        "d/M/yyyy",
        "dd-MM-yyyy",
        "d-M-yyyy",
        "yyyy-MM-dd",
        "dd MMM yyyy",
        "d MMM yyyy",
        "dd MMMM yyyy",
        "MM/dd/yyyy"
    )

    private val timeFormats = listOf(
        "hh:mm a",
        "h:mm a",
        "HH:mm",
        "H:mm",
        "hh:mm:ss a",
        "HH:mm:ss"
    )

    /**
     * Parses explicit date & time text extracted from PDFs (e.g., "14/03/2026" & "04:15 PM")
     * without substituting the current clock unless date text itself is unparseable.
     */
    fun parseExactEntryDateTimeMillis(dateText: String, timeText: String): Long? {
        val cleanDate = dateText.trim()
        if (cleanDate.isBlank()) return null

        var parsedDate: Date? = null
        for (pattern in dateFormats) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
                val d = fmt.parse(cleanDate)
                if (d != null) {
                    parsedDate = d
                    break
                }
            } catch (_: Exception) {
            }
        }
        if (parsedDate == null) return null

        val cal = Calendar.getInstance().apply {
            time = parsedDate
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val cleanTime = timeText.trim()
            .replace(".", "")
            .uppercase(Locale.ENGLISH)
            .let { raw ->
                raw.replace(Regex("(\\d)(AM|PM)$"), "$1 $2")
            }

        if (cleanTime.isNotBlank()) {
            for (pattern in timeFormats) {
                try {
                    val fmt = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
                    val t = fmt.parse(cleanTime)
                    if (t != null) {
                        val tCal = Calendar.getInstance().apply { time = t }
                        cal.set(Calendar.HOUR_OF_DAY, tCal.get(Calendar.HOUR_OF_DAY))
                        cal.set(Calendar.MINUTE, tCal.get(Calendar.MINUTE))
                        cal.set(Calendar.SECOND, tCal.get(Calendar.SECOND))
                        break
                    }
                } catch (_: Exception) {
                }
            }
        }
        return cal.timeInMillis
    }

    fun formatDate(ts: Long): String =
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(ts))

    fun formatTime(ts: Long): String =
        SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(ts))
}
