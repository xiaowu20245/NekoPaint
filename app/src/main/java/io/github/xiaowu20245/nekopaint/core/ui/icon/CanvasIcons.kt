package io.github.xiaowu20245.nekopaint.core.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 标准 Google Material Icons / Material Symbols（24x24 光学网格、2dp 统一视觉笔重）几何路径，
 * 与 `Icons.Outlined.Close` / `Icons.Outlined.Check` / `Icons.Outlined.Delete` 保持 100% 同一套设计语言。
 */
object CanvasIcons {

    /** Material Icons `undo` */
    val Undo: ImageVector = materialFillIcon("MaterialUndo") {
        moveTo(12.5f, 8f)
        curveTo(9.85f, 8f, 7.45f, 8.99f, 5.6f, 10.6f)
        lineTo(2f, 7f)
        verticalLineTo(16f)
        horizontalLineTo(11f)
        lineTo(7.38f, 12.38f)
        curveTo(8.77f, 11.22f, 10.54f, 10.5f, 12.5f, 10.5f)
        curveTo(16.04f, 10.5f, 19.05f, 12.81f, 20.1f, 16f)
        lineTo(22.47f, 15.22f)
        curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f)
        close()
    }

    /** Material Icons `redo` */
    val Redo: ImageVector = materialFillIcon("MaterialRedo") {
        moveTo(18.4f, 10.6f)
        curveTo(16.55f, 8.99f, 14.15f, 8f, 11.5f, 8f)
        curveTo(6.85f, 8f, 2.92f, 11.03f, 1.54f, 15.22f)
        lineTo(3.9f, 16f)
        curveTo(4.95f, 12.81f, 7.95f, 10.5f, 11.5f, 10.5f)
        curveTo(13.45f, 10.5f, 15.23f, 11.22f, 16.62f, 12.38f)
        lineTo(13f, 16f)
        horizontalLineTo(22f)
        verticalLineTo(7f)
        lineTo(18.4f, 10.6f)
        close()
    }

    /** Material Icons `brush` (Outlined) */
    val Brush: ImageVector = materialFillIcon("MaterialBrush") {
        moveTo(7f, 14f)
        curveTo(5.34f, 14f, 4f, 15.34f, 4f, 17f)
        curveTo(4f, 18.31f, 2.84f, 19f, 2f, 19f)
        curveTo(2.92f, 20.22f, 4.49f, 21f, 6f, 21f)
        curveTo(8.21f, 21f, 10f, 19.21f, 10f, 17f)
        curveTo(10f, 15.34f, 8.66f, 14f, 7f, 14f)
        close()
        moveTo(6f, 19f)
        curveTo(5.7f, 19f, 5.42f, 18.92f, 5.18f, 18.78f)
        curveTo(5.69f, 18.25f, 6f, 17.64f, 6f, 17f)
        curveTo(6f, 16.45f, 6.45f, 16f, 7f, 16f)
        curveTo(7.55f, 16f, 8f, 16.45f, 8f, 17f)
        curveTo(8f, 18.1f, 7.1f, 19f, 6f, 19f)
        close()
        moveTo(20.71f, 4.63f)
        lineTo(19.37f, 3.29f)
        curveTo(18.98f, 2.9f, 18.35f, 2.9f, 17.96f, 3.29f)
        lineTo(9f, 12.25f)
        lineTo(11.75f, 15f)
        lineTo(20.71f, 6.04f)
        curveTo(21.1f, 5.65f, 21.1f, 5.02f, 20.71f, 4.63f)
        close()
    }

    /** Material Symbols `ink_eraser` (Outlined 24dp, 2dp optical weight) */
    val Eraser: ImageVector = materialFillIcon("MaterialInkEraser") {
        moveTo(16.24f, 3.56f)
        lineTo(21.19f, 8.5f)
        curveTo(21.97f, 9.29f, 21.97f, 10.55f, 21.19f, 11.33f)
        lineTo(13.41f, 19.11f)
        lineTo(19f, 19.11f)
        verticalLineTo(21.11f)
        horizontalLineTo(6.59f)
        lineTo(2.81f, 17.33f)
        curveTo(2.03f, 16.55f, 2.03f, 15.29f, 2.81f, 14.5f)
        lineTo(13.41f, 3.56f)
        curveTo(14.19f, 2.78f, 15.46f, 2.78f, 16.24f, 3.56f)
        close()
        moveTo(4.22f, 15.92f)
        lineTo(7.41f, 19.11f)
        horizontalLineTo(10.59f)
        lineTo(13.71f, 16f)
        lineTo(8.76f, 11.05f)
        lineTo(4.22f, 15.92f)
        close()
        moveTo(10.17f, 9.64f)
        lineTo(15.12f, 14.59f)
        lineTo(19.78f, 9.92f)
        lineTo(14.83f, 4.97f)
        lineTo(10.17f, 9.64f)
        close()
    }

    /** Material Icons `contrast` (Outlined 24dp) */
    val Invert: ImageVector = materialFillIcon("MaterialContrast") {
        moveTo(12f, 2f)
        curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
        curveTo(2f, 17.52f, 6.48f, 22f, 12f, 22f)
        curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
        curveTo(22f, 6.48f, 17.52f, 2f, 12f, 2f)
        close()
        moveTo(13f, 4.07f)
        curveTo(16.95f, 4.56f, 20f, 7.92f, 20f, 12f)
        curveTo(20f, 16.08f, 16.95f, 19.44f, 13f, 19.93f)
        verticalLineTo(4.07f)
        close()
    }

    /** Material Icons `blur_on` (24dp) */
    val Feather: ImageVector = materialFillIcon("MaterialBlurOn") {
        circleDot(6f, 10f, 1f)
        circleDot(6f, 14f, 1f)
        circleDot(6f, 18f, 1f)
        circleDot(6f, 6f, 1f)
        circleDot(10f, 6f, 1f)
        circleDot(14f, 6f, 1f)
        circleDot(18f, 6f, 1f)
        circleDot(18f, 10f, 1f)
        circleDot(18f, 14f, 1f)
        circleDot(18f, 18f, 1f)
        circleDot(14f, 18f, 1f)
        circleDot(10f, 18f, 1f)
        circleDot(10f, 10f, 1.5f)
        circleDot(14f, 10f, 1.5f)
        circleDot(14f, 14f, 1.5f)
        circleDot(10f, 14f, 1.5f)
        circleDot(10f, 2.5f, 0.7f)
        circleDot(14f, 2.5f, 0.7f)
        circleDot(10f, 21.5f, 0.7f)
        circleDot(14f, 21.5f, 0.7f)
        circleDot(2.5f, 10f, 0.7f)
        circleDot(2.5f, 14f, 0.7f)
        circleDot(21.5f, 10f, 0.7f)
        circleDot(21.5f, 14f, 0.7f)
    }

    /** Material Icons `image` (Outlined) */
    val ImageOutlined: ImageVector = materialFillIcon("MaterialImageOutlined") {
        moveTo(19f, 5f)
        verticalLineTo(19f)
        horizontalLineTo(5f)
        verticalLineTo(5f)
        horizontalLineTo(19f)
        moveTo(19f, 3f)
        horizontalLineTo(5f)
        curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
        verticalLineTo(19f)
        curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
        horizontalLineTo(19f)
        curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
        verticalLineTo(5f)
        curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
        close()
        moveTo(14.14f, 11.86f)
        lineTo(11.14f, 15.73f)
        lineTo(9f, 13.14f)
        lineTo(6f, 17f)
        horizontalLineTo(18f)
        lineTo(14.14f, 11.86f)
        close()
    }

    /** Material Icons `aspect_ratio` (Outlined) */
    val CanvasFrame: ImageVector = materialFillIcon("MaterialAspectRatio") {
        moveTo(19f, 12f)
        horizontalLineTo(17f)
        verticalLineTo(15f)
        horizontalLineTo(14f)
        verticalLineTo(17f)
        horizontalLineTo(19f)
        verticalLineTo(12f)
        close()
        moveTo(7f, 9f)
        horizontalLineTo(10f)
        verticalLineTo(7f)
        horizontalLineTo(5f)
        verticalLineTo(12f)
        horizontalLineTo(7f)
        verticalLineTo(9f)
        close()
        moveTo(21f, 3f)
        horizontalLineTo(3f)
        curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f)
        verticalLineTo(19f)
        curveTo(1f, 20.1f, 1.9f, 21f, 3f, 21f)
        horizontalLineTo(21f)
        curveTo(22.1f, 21f, 23f, 20.1f, 23f, 19f)
        verticalLineTo(5f)
        curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f)
        close()
        moveTo(21f, 19.01f)
        horizontalLineTo(3f)
        verticalLineTo(4.99f)
        horizontalLineTo(21f)
        verticalLineTo(19.01f)
        close()
    }

    /** Material Icons `tune` (Outlined) */
    val Tune: ImageVector = materialFillIcon("MaterialTune") {
        moveTo(3f, 17f)
        verticalLineTo(19f)
        horizontalLineTo(9f)
        verticalLineTo(17f)
        horizontalLineTo(3f)
        close()
        moveTo(3f, 5f)
        verticalLineTo(7f)
        horizontalLineTo(13f)
        verticalLineTo(5f)
        horizontalLineTo(3f)
        close()
        moveTo(13f, 21f)
        verticalLineTo(19f)
        horizontalLineTo(21f)
        verticalLineTo(17f)
        horizontalLineTo(13f)
        verticalLineTo(15f)
        horizontalLineTo(11f)
        verticalLineTo(21f)
        horizontalLineTo(13f)
        close()
        moveTo(7f, 9f)
        verticalLineTo(11f)
        horizontalLineTo(3f)
        verticalLineTo(13f)
        horizontalLineTo(7f)
        verticalLineTo(15f)
        horizontalLineTo(9f)
        verticalLineTo(9f)
        horizontalLineTo(7f)
        close()
        moveTo(21f, 13f)
        verticalLineTo(11f)
        horizontalLineTo(11f)
        verticalLineTo(13f)
        horizontalLineTo(21f)
        close()
        moveTo(15f, 9f)
        horizontalLineTo(17f)
        verticalLineTo(7f)
        horizontalLineTo(21f)
        verticalLineTo(5f)
        horizontalLineTo(17f)
        verticalLineTo(3f)
        horizontalLineTo(15f)
        verticalLineTo(9f)
        close()
    }
}

private fun PathBuilder.circleDot(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
    arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
    close()
}

private fun materialFillIcon(
    name: String,
    block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = SolidColor(Color.Black),
        pathFillType = PathFillType.NonZero,
    ) {
        block()
    }
}.build()
