package com.artem.liquidschedule.widget

import android.graphics.*
import com.artem.liquidschedule.model.ProgressOverlayMode
import com.artem.liquidschedule.model.ProgressStyleMode
import com.artem.liquidschedule.model.StateVisualConfig
import java.io.File

object WidgetBitmapFactory {

    fun createProgressBitmap(
        widthPx: Int = 560,
        heightPx: Int = 44,
        progress: Float,
        styleMode: ProgressStyleMode,
        customColorHex: String,
        trackHex: String,
        overlayMode: ProgressOverlayMode,
        overlayImagePath: String?,
        overlayAlpha: Float
    ): Bitmap {
        val p = progress.coerceIn(0f, 1f)
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val radius = heightPx / 2f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(trackHex, Color.parseColor("#2A3248"))
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), radius, radius, trackPaint)

        val fillWidth = (widthPx * p).coerceAtLeast(if (p > 0f) radius * 1.5f else 0f)

        if (fillWidth > 0f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                when (styleMode) {
                    ProgressStyleMode.RAINBOW -> {
                        shader = LinearGradient(
                            0f, 0f, widthPx.toFloat(), 0f,
                            intArrayOf(
                                Color.parseColor("#FF3B30"),
                                Color.parseColor("#FF9500"),
                                Color.parseColor("#FFCC00"),
                                Color.parseColor("#34C759"),
                                Color.parseColor("#00C7BE"),
                                Color.parseColor("#007AFF"),
                                Color.parseColor("#AF52DE")
                            ),
                            null,
                            Shader.TileMode.CLAMP
                        )
                    }
                    ProgressStyleMode.CUSTOM_COLOR -> {
                        color = parseColorSafe(customColorHex, Color.parseColor("#38BDF8"))
                    }
                }
            }
            canvas.drawRoundRect(0f, 0f, fillWidth, heightPx.toFloat(), radius, radius, fillPaint)
        }

        val imgFile = overlayImagePath?.let { File(it) }
        if (imgFile != null && imgFile.exists() && overlayMode != ProgressOverlayMode.NONE) {
            val srcImg = BitmapFactory.decodeFile(imgFile.absolutePath)
            if (srcImg != null) {
                val alphaByte = (overlayAlpha.coerceIn(0f, 1f) * 255).toInt()
                when (overlayMode) {
                    ProgressOverlayMode.FILL_MASK -> {
                        if (fillWidth > 0f) {
                            canvas.save()
                            val clipPath = Path().apply {
                                addRoundRect(0f, 0f, fillWidth, heightPx.toFloat(), radius, radius, Path.Direction.CW)
                            }
                            canvas.clipPath(clipPath)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = alphaByte }
                            canvas.drawBitmap(srcImg, null, RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), paint)
                            canvas.restore()
                        }
                    }
                    ProgressOverlayMode.FULL_TRACK -> {
                        canvas.save()
                        val clipPath = Path().apply {
                            addRoundRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), radius, radius, Path.Direction.CW)
                        }
                        canvas.clipPath(clipPath)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = alphaByte }
                        canvas.drawBitmap(srcImg, null, RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), paint)
                        canvas.restore()
                    }
                    ProgressOverlayMode.THUMB_BADGE -> {
                        val size = heightPx
                        val cx = fillWidth.coerceIn(size / 2f, (widthPx - size / 2f).coerceAtLeast(size / 2f))
                        val cy = heightPx / 2f
                        val r = size / 2f
                        canvas.save()
                        val circlePath = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
                        canvas.clipPath(circlePath)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = alphaByte }
                        canvas.drawBitmap(srcImg, null, RectF(cx - r, cy - r, cx + r, cy + r), paint)
                        canvas.restore()
                    }
                    ProgressOverlayMode.NONE -> Unit
                }
                srcImg.recycle()
            }
        }

        return bmp
    }

    fun loadVisualBitmap(config: StateVisualConfig, targetPx: Int = 160): Bitmap? {
        val path = config.localFilePath ?: return null
        val file = File(path)
        if (!file.exists()) return null

        val raw = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val scaled = Bitmap.createScaledBitmap(raw, targetPx, targetPx, true)
        if (scaled != raw) raw.recycle()

        val rounded = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(rounded)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat())
        canvas.drawRoundRect(rect, targetPx * 0.28f, targetPx * 0.28f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, null, rect, paint)
        scaled.recycle()
        return rounded
    }

    fun parseColorSafe(hex: String, fallback: Int): Int =
        runCatching {
            val clean = if (hex.startsWith("#")) hex else "#$hex"
            Color.parseColor(clean)
        }.getOrDefault(fallback)
}
