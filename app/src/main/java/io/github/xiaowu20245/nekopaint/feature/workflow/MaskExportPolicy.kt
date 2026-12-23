package io.github.xiaowu20245.nekopaint.feature.workflow

import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class MaskTargetSize(
    val width: Int,
    val height: Int,
)

internal enum class MaskPixelFormat {
    RGB_565,
}

internal enum class MaskFeatherPreset(val ratio: Float) {
    NONE(0f),
    SOFT(0.025f),
    STRONG(0.05f),
}

/**
 * 蒙版导出尺寸/格式策略（纯 JVM）。
 *
 * 优先级：硬边蒙版最长边 4096 / 16MP / 32MB（RGB_565）；
 * 羽化灰阶蒙版最长边 2048 / 4MP / 16MB（ARGB_8888），兼顾平滑 256 级灰阶与手机端渲染速度。
 */
internal object MaskExportPolicy {

    const val MAX_DIMENSION = 4096
    const val MAX_PIXELS = 16_000_000
    const val MAX_BITMAP_BYTES = 32 * 1024 * 1024
    const val BYTES_PER_PIXEL = 2

    const val FEATHER_MAX_DIMENSION = 2048
    const val FEATHER_MAX_PIXELS = 4_000_000
    const val MAX_FEATHER_RADIUS_PX = 96

    val DEFAULT_FEATHER: MaskFeatherPreset = MaskFeatherPreset.SOFT
    val pixelFormat: MaskPixelFormat = MaskPixelFormat.RGB_565

    fun targetSize(sourceWidth: Int, sourceHeight: Int): MaskTargetSize =
        computeTargetSize(sourceWidth, sourceHeight, MAX_DIMENSION, MAX_PIXELS)

    fun targetSizeForFeather(
        sourceWidth: Int,
        sourceHeight: Int,
        featherEnabled: Boolean,
    ): MaskTargetSize = if (featherEnabled) {
        computeTargetSize(sourceWidth, sourceHeight, FEATHER_MAX_DIMENSION, FEATHER_MAX_PIXELS)
    } else {
        targetSize(sourceWidth, sourceHeight)
    }

    fun featherRadiusPx(
        targetWidth: Int,
        targetHeight: Int,
        featherRatio: Float,
    ): Int {
        if (!featherRatio.isFinite() || featherRatio <= 0f || targetWidth <= 0 || targetHeight <= 0) {
            return 0
        }
        val shortSide = min(targetWidth, targetHeight)
        return (shortSide * featherRatio).roundToInt().coerceIn(2, MAX_FEATHER_RADIUS_PX)
    }

    private fun computeTargetSize(
        sourceWidth: Int,
        sourceHeight: Int,
        maxDimension: Int,
        maxPixels: Int,
    ): MaskTargetSize {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return MaskTargetSize(1, 1)
        }
        val longest = maxOf(sourceWidth, sourceHeight)
        val dimensionScale = min(1.0f, maxDimension.toFloat() / longest.toFloat())
        var width = (sourceWidth * dimensionScale).roundToInt().coerceAtLeast(1)
        var height = (sourceHeight * dimensionScale).roundToInt().coerceAtLeast(1)

        val pixels = width.toLong() * height.toLong()
        if (pixels > maxPixels) {
            val pixelScale = sqrt(maxPixels.toDouble() / pixels.toDouble()).toFloat()
            width = (width * pixelScale).roundToInt().coerceAtLeast(1)
            height = (height * pixelScale).roundToInt().coerceAtLeast(1)
        }
        // 二次收敛：极端宽高比在两次取整后仍可能略超预算。
        while (width.toLong() * height.toLong() > maxPixels) {
            if (width >= height && width > 1) {
                width -= 1
            } else if (height > 1) {
                height -= 1
            } else {
                break
            }
        }
        return MaskTargetSize(width, height)
    }

    fun estimatedBytes(size: MaskTargetSize): Long =
        size.width.toLong() * size.height.toLong() * BYTES_PER_PIXEL

    fun scale(sourceWidth: Int, sourceHeight: Int): Float {
        if (sourceWidth <= 0 || sourceHeight <= 0) return 1f
        val target = targetSize(sourceWidth, sourceHeight)
        return target.width.toFloat() / sourceWidth.toFloat()
    }
}
