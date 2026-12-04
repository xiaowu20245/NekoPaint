package io.github.xiaowu20245.nekopaint.feature.workflow

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 把归一化彩色草图/色块笔迹与可选底图合成为不透明 ARGB_8888 位图，支持仅模糊笔迹层。
 *
 * 调用方（WorkflowImageController）负责在 finally 中 recycle 返回的 Bitmap。
 */
internal object SketchBitmapRenderer {

    private val clearXfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

    fun render(
        width: Int,
        height: Int,
        backgroundArgb: Int,
        strokes: List<SketchStroke>,
        softBlur: Boolean = false,
        baseImage: Bitmap? = null,
    ): Bitmap {
        val target = SketchEditorPolicy.targetSize(width, height)
        val bitmap = createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        val strokesBitmap = if (strokes.isNotEmpty()) {
            createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        } else {
            null
        }
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(backgroundArgb)
            if (baseImage != null && !baseImage.isRecycled) {
                val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val destRect = Rect(0, 0, target.width, target.height)
                canvas.drawBitmap(baseImage, null, destRect, basePaint)
            }

            if (strokesBitmap != null) {
                val strokesCanvas = Canvas(strokesBitmap)
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                }

                strokes.forEach { stroke ->
                    val drawColor = if (stroke.eraser) 0 else stroke.colorArgb
                    val drawAlpha = if (stroke.eraser) {
                        255
                    } else {
                        (stroke.alpha.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
                    }
                    val xfermode = if (stroke.eraser) clearXfermode else null
                    val strokeWidth = (stroke.widthFraction * target.width).coerceAtLeast(1f)
                    strokePaint.color = drawColor
                    strokePaint.alpha = drawAlpha
                    strokePaint.xfermode = xfermode
                    strokePaint.strokeWidth = strokeWidth
                    dotPaint.color = drawColor
                    dotPaint.alpha = drawAlpha
                    dotPaint.xfermode = xfermode

                    if (stroke.points.size == 1) {
                        val point = stroke.points.first()
                        strokesCanvas.drawCircle(
                            point.x * target.width,
                            point.y * target.height,
                            strokeWidth / 2f,
                            dotPaint,
                        )
                    } else if (stroke.points.size > 1) {
                        val path = Path()
                        val first = stroke.points.first()
                        path.moveTo(first.x * target.width, first.y * target.height)
                        stroke.points.drop(1).forEach { point ->
                            path.lineTo(point.x * target.width, point.y * target.height)
                        }
                        strokesCanvas.drawPath(path, strokePaint)
                    }
                }

                if (softBlur) {
                    val radius = (min(target.width, target.height) / 64).coerceIn(4, 18)
                    val pixels = IntArray(target.width * target.height)
                    strokesBitmap.getPixels(pixels, 0, target.width, 0, 0, target.width, target.height)
                    boxBlurPremultipliedArgb(pixels, target.width, target.height, radius)
                    strokesBitmap.setPixels(pixels, 0, target.width, 0, 0, target.width, target.height)
                }

                canvas.drawBitmap(strokesBitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            }

            return bitmap
        } catch (throwable: Throwable) {
            bitmap.recycle()
            throw throwable
        } finally {
            strokesBitmap?.recycle()
        }
    }
}

/**
 * 带预乘 Alpha 通道的纯 Kotlin 可分离盒式模糊，确保只模糊独立笔迹层时边缘自然羽化且不产生黑边。
 */
internal fun boxBlurPremultipliedArgb(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    if (width <= 0 || height <= 0 || radius <= 0 || pixels.size < width * height) return
    val size = width * height
    val premulR = IntArray(size)
    val premulG = IntArray(size)
    val premulB = IntArray(size)
    val alphaArr = IntArray(size)
    for (i in 0 until size) {
        val px = pixels[i]
        val a = (px ushr 24) and 0xFF
        alphaArr[i] = a
        if (a == 0) {
            premulR[i] = 0
            premulG[i] = 0
            premulB[i] = 0
        } else {
            premulR[i] = (((px ushr 16) and 0xFF) * a + 127) / 255
            premulG[i] = (((px ushr 8) and 0xFF) * a + 127) / 255
            premulB[i] = ((px and 0xFF) * a + 127) / 255
        }
    }

    val tmpA = IntArray(size)
    val tmpR = IntArray(size)
    val tmpG = IntArray(size)
    val tmpB = IntArray(size)
    val kernel = radius * 2 + 1

    for (y in 0 until height) {
        val row = y * width
        var sA = 0
        var sR = 0
        var sG = 0
        var sB = 0
        for (i in -radius..radius) {
            val idx = row + i.coerceIn(0, width - 1)
            sA += alphaArr[idx]
            sR += premulR[idx]
            sG += premulG[idx]
            sB += premulB[idx]
        }
        for (x in 0 until width) {
            val outIdx = row + x
            tmpA[outIdx] = sA / kernel
            tmpR[outIdx] = sR / kernel
            tmpG[outIdx] = sG / kernel
            tmpB[outIdx] = sB / kernel
            val prev = row + (x - radius).coerceIn(0, width - 1)
            val next = row + (x + radius + 1).coerceIn(0, width - 1)
            sA += alphaArr[next] - alphaArr[prev]
            sR += premulR[next] - premulR[prev]
            sG += premulG[next] - premulG[prev]
            sB += premulB[next] - premulB[prev]
        }
    }

    for (x in 0 until width) {
        var sA = 0
        var sR = 0
        var sG = 0
        var sB = 0
        for (i in -radius..radius) {
            val idx = i.coerceIn(0, height - 1) * width + x
            sA += tmpA[idx]
            sR += tmpR[idx]
            sG += tmpG[idx]
            sB += tmpB[idx]
        }
        for (y in 0 until height) {
            val outA = (sA / kernel).coerceIn(0, 255)
            val outPx = if (outA == 0) {
                0
            } else {
                val r = (((sR / kernel) * 255f) / outA).roundToInt().coerceIn(0, 255)
                val g = (((sG / kernel) * 255f) / outA).roundToInt().coerceIn(0, 255)
                val b = (((sB / kernel) * 255f) / outA).roundToInt().coerceIn(0, 255)
                (outA shl 24) or (r shl 16) or (g shl 8) or b
            }
            pixels[y * width + x] = outPx
            val prev = (y - radius).coerceIn(0, height - 1) * width + x
            val next = (y + radius + 1).coerceIn(0, height - 1) * width + x
            sA += tmpA[next] - tmpA[prev]
            sR += tmpR[next] - tmpR[prev]
            sG += tmpG[next] - tmpG[prev]
            sB += tmpB[next] - tmpB[prev]
        }
    }
}

/**
 * 纯 Kotlin 可分离两遍盒式模糊（先水平后垂直），让硬边缘色块在图生图时过渡更自然。
 */
internal fun boxBlurPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    if (width <= 0 || height <= 0 || radius <= 0 || pixels.size < width * height) return
    val temp = IntArray(width * height)
    val kernel = radius * 2 + 1

    // 水平方向滑动窗口
    for (y in 0 until height) {
        val rowOffset = y * width
        var sumR = 0
        var sumG = 0
        var sumB = 0
        for (i in -radius..radius) {
            val px = pixels[rowOffset + i.coerceIn(0, width - 1)]
            sumR += (px ushr 16) and 0xFF
            sumG += (px ushr 8) and 0xFF
            sumB += px and 0xFF
        }
        for (x in 0 until width) {
            temp[rowOffset + x] = (0xFF shl 24) or
                ((sumR / kernel) shl 16) or
                ((sumG / kernel) shl 8) or
                (sumB / kernel)
            val outPx = pixels[rowOffset + (x - radius).coerceIn(0, width - 1)]
            val inPx = pixels[rowOffset + (x + radius + 1).coerceIn(0, width - 1)]
            sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
            sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
            sumB += (inPx and 0xFF) - (outPx and 0xFF)
        }
    }

    // 垂直方向滑动窗口
    for (x in 0 until width) {
        var sumR = 0
        var sumG = 0
        var sumB = 0
        for (i in -radius..radius) {
            val px = temp[i.coerceIn(0, height - 1) * width + x]
            sumR += (px ushr 16) and 0xFF
            sumG += (px ushr 8) and 0xFF
            sumB += px and 0xFF
        }
        for (y in 0 until height) {
            pixels[y * width + x] = (0xFF shl 24) or
                ((sumR / kernel) shl 16) or
                ((sumG / kernel) shl 8) or
                (sumB / kernel)
            val outPx = temp[(y - radius).coerceIn(0, height - 1) * width + x]
            val inPx = temp[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
            sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
            sumB += (inPx and 0xFF) - (outPx and 0xFF)
        }
    }
}
