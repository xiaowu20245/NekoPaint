package io.github.xiaowu20245.nekopaint.feature.workflow

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get

/**
 * 把归一化笔迹渲染为黑白蒙版：
 * - `featherRatio <= 0`：严格黑/白二值 `RGB_565`（兼容旧契约与像素级硬蒙版）；
 * - `featherRatio > 0`：先外扩再两遍盒式模糊生成 0–255 平滑灰阶 `ARGB_8888`，配合
 *   ComfyUI `DifferentialDiffusion` 与 `ImageCompositeMasked` 消除重绘硬边界。
 *
 * 调用方（WorkflowImageController）负责在 finally 中 recycle 返回的 Bitmap。
 */
internal object MaskBitmapRenderer {

    fun render(
        target: MaskTargetSize,
        strokes: List<MaskStroke>,
        inverted: Boolean = false,
        featherRatio: Float = 0f,
    ): Bitmap {
        require(target.width > 0 && target.height > 0) { "蒙版尺寸无效" }
        val featherRadius = MaskExportPolicy.featherRadiusPx(
            targetWidth = target.width,
            targetHeight = target.height,
            featherRatio = featherRatio,
        )
        if (featherRadius <= 0) {
            return renderBinaryRgb565(target, strokes, inverted)
        }
        return renderFeatheredGrayscale(target, strokes, inverted, featherRadius)
    }

    private fun renderBinaryRgb565(
        target: MaskTargetSize,
        strokes: List<MaskStroke>,
        inverted: Boolean,
    ): Bitmap {
        val bitmap = createBitmap(target.width, target.height, Bitmap.Config.RGB_565)
        try {
            drawBinaryStrokes(bitmap, target, strokes, inverted)
            check(bitmap.config == Bitmap.Config.RGB_565) { "蒙版必须使用 RGB_565" }
            check(!bitmap.hasAlpha()) { "蒙版必须是黑白 RGB 语义" }
            assertGrayscale(bitmap)
            return bitmap
        } catch (throwable: Throwable) {
            bitmap.recycle()
            throw throwable
        }
    }

    private fun renderFeatheredGrayscale(
        target: MaskTargetSize,
        strokes: List<MaskStroke>,
        inverted: Boolean,
        featherRadius: Int,
    ): Bitmap {
        val width = target.width
        val height = target.height
        val size = width * height
        val luma = IntArray(size)
        val scratch = createBitmap(width, height, Bitmap.Config.RGB_565)
        try {
            // 先按正向笔迹（涂抹区为白、未涂抹区为黑）绘制，再羽化后按 inverted 统一取反，
            // 确保反选时用户涂抹保护的核心区域不会因模糊而向内收缩。
            drawBinaryStrokes(scratch, target, strokes, inverted = false)
            scratch.getPixels(luma, 0, width, 0, 0, width, height)
        } finally {
            scratch.recycle()
        }

        for (i in 0 until size) {
            luma[i] = if (((luma[i] ushr 16) and 0xFF) >= 128) 255 else 0
        }
        featherGrayscaleMask(luma, width, height, featherRadius)

        val pixels = IntArray(size)
        for (i in 0 until size) {
            val v = (if (inverted) 255 - luma[i] else luma[i]).coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }

        val bitmap = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            assertGrayscale(bitmap)
            return bitmap
        } catch (throwable: Throwable) {
            bitmap.recycle()
            throw throwable
        }
    }

    private fun drawBinaryStrokes(
        bitmap: Bitmap,
        target: MaskTargetSize,
        strokes: List<MaskStroke>,
        inverted: Boolean,
    ) {
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (inverted) Color.WHITE else Color.BLACK)

        // 显式关闭抗锯齿与抖动，避免 API 37+ 在 RGB_565 上产生 5/6/5 绿通道灰阶偏差。
        val strokePaint = Paint().apply {
            isAntiAlias = false
            isDither = false
            isFilterBitmap = false
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint().apply {
            isAntiAlias = false
            isDither = false
            isFilterBitmap = false
            style = Paint.Style.FILL
        }

        strokes.forEach { stroke ->
            val color = if (stroke.eraser != inverted) Color.BLACK else Color.WHITE
            val strokeWidth = (stroke.widthFraction * target.width).coerceAtLeast(1f)
            strokePaint.color = color
            strokePaint.strokeWidth = strokeWidth
            dotPaint.color = color
            if (stroke.points.size == 1) {
                val point = stroke.points.first()
                canvas.drawCircle(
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
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    /** 抽样确认像素为黑/白/灰阶，防止误用彩色或透明配置。 */
    private fun assertGrayscale(bitmap: Bitmap) {
        val step = maxOf(1, minOf(bitmap.width, bitmap.height) / 64)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap[x, y]
                val red = Color.red(pixel)
                val green = Color.green(pixel)
                val blue = Color.blue(pixel)
                check(red == green && green == blue) { "蒙版必须是黑白 RGB 语义" }
                x += step
            }
            y += step
        }
    }
}

/**
 * 纯 Kotlin 单通道灰阶蒙版羽化：先向外膨胀 `blurRadius` 保住用户涂抹核心不塌陷，
 * 再执行两遍可分离盒式模糊形成近似高斯 S 曲线平滑过渡。
 */
internal fun featherGrayscaleMask(
    mask: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    if (width <= 0 || height <= 0 || radius <= 0 || mask.size < width * height) return
    val blurRadius = (radius / 2).coerceAtLeast(1)
    val temp = IntArray(width * height)

    // 1. 可分离外扩（滑动非零计数 > 0），避免细笔迹在模糊后中心掉灰导致半透明重影。
    dilateBinaryHorizontal(mask, temp, width, height, blurRadius)
    dilateBinaryVertical(temp, mask, width, height, blurRadius)

    // 2. 两遍可分离盒式模糊，生成平滑过渡带。
    repeat(2) {
        boxBlurGrayHorizontal(mask, temp, width, height, blurRadius)
        boxBlurGrayVertical(temp, mask, width, height, blurRadius)
    }
}

private fun dilateBinaryHorizontal(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    for (y in 0 until height) {
        val row = y * width
        var activeCount = 0
        for (i in -radius..radius) {
            if (src[row + i.coerceIn(0, width - 1)] > 0) activeCount++
        }
        for (x in 0 until width) {
            dst[row + x] = if (activeCount > 0) 255 else 0
            val outIdx = row + (x - radius).coerceIn(0, width - 1)
            val inIdx = row + (x + radius + 1).coerceIn(0, width - 1)
            if (src[inIdx] > 0) activeCount++
            if (src[outIdx] > 0) activeCount--
        }
    }
}

private fun dilateBinaryVertical(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    for (x in 0 until width) {
        var activeCount = 0
        for (i in -radius..radius) {
            if (src[i.coerceIn(0, height - 1) * width + x] > 0) activeCount++
        }
        for (y in 0 until height) {
            dst[y * width + x] = if (activeCount > 0) 255 else 0
            val outIdx = (y - radius).coerceIn(0, height - 1) * width + x
            val inIdx = (y + radius + 1).coerceIn(0, height - 1) * width + x
            if (src[inIdx] > 0) activeCount++
            if (src[outIdx] > 0) activeCount--
        }
    }
}

private fun boxBlurGrayHorizontal(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    val kernel = radius * 2 + 1
    val half = kernel / 2
    for (y in 0 until height) {
        val row = y * width
        var sum = 0
        for (i in -radius..radius) {
            sum += src[row + i.coerceIn(0, width - 1)]
        }
        for (x in 0 until width) {
            dst[row + x] = (sum + half) / kernel
            val outIdx = row + (x - radius).coerceIn(0, width - 1)
            val inIdx = row + (x + radius + 1).coerceIn(0, width - 1)
            sum += src[inIdx] - src[outIdx]
        }
    }
}

private fun boxBlurGrayVertical(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    val kernel = radius * 2 + 1
    val half = kernel / 2
    for (x in 0 until width) {
        var sum = 0
        for (i in -radius..radius) {
            sum += src[i.coerceIn(0, height - 1) * width + x]
        }
        for (y in 0 until height) {
            dst[y * width + x] = ((sum + half) / kernel).coerceIn(0, 255)
            val outIdx = (y - radius).coerceIn(0, height - 1) * width + x
            val inIdx = (y + radius + 1).coerceIn(0, height - 1) * width + x
            sum += src[inIdx] - src[outIdx]
        }
    }
}
