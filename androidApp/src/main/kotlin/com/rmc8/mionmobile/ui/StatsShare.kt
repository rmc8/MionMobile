package com.rmc8.mionmobile.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import com.rmc8.mionmobile.shared.YearReviewSummary
import java.io.File

internal fun shareYearReview(
    context: Context,
    review: YearReviewSummary,
    totalLabel: String,
    activeDaysLabel: String,
    longestStreakLabel: String,
    streakValue: String,
    topLabel: String,
) {
    val shareText = buildString {
        append("MionMobile ${review.year}\n")
        append("$totalLabel: ${formatStatsDuration(review.totalSeconds)}\n")
        append("$activeDaysLabel: ${review.activeDays}\n")
        append("$longestStreakLabel: $streakValue\n")
        if (review.topPodcasts.isNotEmpty()) {
            append("$topLabel: ")
            append(review.topPodcasts.take(3).joinToString(", ") { it.podcastTitle })
        }
    }
    runCatching {
        val size = 1080
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#0A0A0A"))
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 64f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 120f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCCCCC")
            textSize = 44f
        }
        canvas.drawText("MionMobile", 80f, 150f, titlePaint)
        canvas.drawText(review.year.toString(), 80f, 290f, yearPaint)
        var y = 420f
        canvas.drawText("$totalLabel: ${formatStatsDuration(review.totalSeconds)}", 80f, y, bodyPaint)
        y += 80f
        canvas.drawText("$activeDaysLabel: ${review.activeDays}", 80f, y, bodyPaint)
        y += 80f
        canvas.drawText("$longestStreakLabel: $streakValue", 80f, y, bodyPaint)
        y += 80f
        if (review.topPodcasts.isNotEmpty()) {
            canvas.drawText("$topLabel:", 80f, y, bodyPaint)
            y += 70f
            review.topPodcasts.take(3).forEach { stat ->
                canvas.drawText(stat.podcastTitle.take(28), 80f, y, bodyPaint)
                y += 64f
            }
        }
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "mion-year-${review.year}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null))
    }.onFailure {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(send, null))
    }
}
