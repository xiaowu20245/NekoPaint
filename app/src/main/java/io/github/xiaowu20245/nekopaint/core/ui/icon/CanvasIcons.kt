package io.github.xiaowu20245.nekopaint.core.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 全屏画板（草图 / 蒙版）专用轻量 24x24 矢量图标，避免主图标文件超长。
 */
object CanvasIcons {

    val Undo: ImageVector = canvasStrokeIcon("CanvasUndo") {
        moveTo(9f, 7f)
        lineTo(4f, 11f)
        lineTo(9f, 15f)
        moveTo(4f, 11f)
        lineTo(14.5f, 11f)
        curveTo(17.8f, 11f, 20f, 13.1f, 20f, 16f)
        curveTo(20f, 18.2f, 18.2f, 19.5f, 16f, 19.5f)
        lineTo(12f, 19.5f)
    }

    val Redo: ImageVector = canvasStrokeIcon("CanvasRedo") {
        moveTo(15f, 7f)
        lineTo(20f, 11f)
        lineTo(15f, 15f)
        moveTo(20f, 11f)
        lineTo(9.5f, 11f)
        curveTo(6.2f, 11f, 4f, 13.1f, 4f, 16f)
        curveTo(4f, 18.2f, 5.8f, 19.5f, 8f, 19.5f)
        lineTo(12f, 19.5f)
    }

    val Eraser: ImageVector = canvasStrokeIcon("CanvasEraser") {
        moveTo(15.5f, 4.5f)
        lineTo(20.5f, 9.5f)
        lineTo(11.5f, 18.5f)
        lineTo(6.5f, 18.5f)
        lineTo(3.5f, 15.5f)
        close()
        moveTo(11f, 9f)
        lineTo(16f, 14f)
        moveTo(11.5f, 18.5f)
        lineTo(20.5f, 18.5f)
    }

    val Invert: ImageVector = ImageVector.Builder(
        name = "CanvasInvert",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
            curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
            curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
            close()
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 4f)
            curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
            curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
            close()
        }
    }.build()

    val Feather: ImageVector = canvasStrokeIcon("CanvasFeather") {
        moveTo(12f, 4f)
        curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
        curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
        curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
        curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
        close()
        moveTo(12f, 8.2f)
        curveTo(14.1f, 8.2f, 15.8f, 9.9f, 15.8f, 12f)
        curveTo(15.8f, 14.1f, 14.1f, 15.8f, 12f, 15.8f)
        curveTo(9.9f, 15.8f, 8.2f, 14.1f, 8.2f, 12f)
        curveTo(8.2f, 9.9f, 9.9f, 8.2f, 12f, 8.2f)
        close()
    }

    val ClearTrash: ImageVector = canvasStrokeIcon("CanvasClearTrash") {
        moveTo(4f, 7f)
        lineTo(20f, 7f)
        moveTo(9f, 7f)
        lineTo(9f, 4.8f)
        lineTo(15f, 4.8f)
        lineTo(15f, 7f)
        moveTo(6.5f, 7f)
        lineTo(7.5f, 19.5f)
        lineTo(16.5f, 19.5f)
        lineTo(17.5f, 7f)
        moveTo(10.2f, 11f)
        lineTo(10.2f, 16f)
        moveTo(13.8f, 11f)
        lineTo(13.8f, 16f)
    }

    val CanvasFrame: ImageVector = canvasStrokeIcon("CanvasFrame") {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        lineTo(20f, 18f)
        lineTo(4f, 18f)
        close()
        moveTo(8f, 10f)
        lineTo(8f, 14f)
        moveTo(8f, 10f)
        lineTo(12f, 10f)
        moveTo(16f, 14f)
        lineTo(16f, 10f)
        moveTo(16f, 14f)
        lineTo(12f, 14f)
    }

    val CollapseChrome: ImageVector = canvasStrokeIcon("CanvasCollapseChrome") {
        moveTo(4f, 9f)
        lineTo(9f, 9f)
        lineTo(9f, 4f)
        moveTo(20f, 9f)
        lineTo(15f, 9f)
        lineTo(15f, 4f)
        moveTo(4f, 15f)
        lineTo(9f, 15f)
        lineTo(9f, 20f)
        moveTo(20f, 15f)
        lineTo(15f, 15f)
        lineTo(15f, 20f)
    }

    val ExpandChrome: ImageVector = canvasStrokeIcon("CanvasExpandChrome") {
        moveTo(9f, 4f)
        lineTo(4f, 4f)
        lineTo(4f, 9f)
        moveTo(15f, 4f)
        lineTo(20f, 4f)
        lineTo(20f, 9f)
        moveTo(9f, 20f)
        lineTo(4f, 20f)
        lineTo(4f, 15f)
        moveTo(15f, 20f)
        lineTo(20f, 20f)
        lineTo(20f, 15f)
    }

    val SoftBlur: ImageVector = canvasStrokeIcon("CanvasSoftBlur") {
        moveTo(12f, 3.5f)
        curveTo(12f, 3.5f, 6f, 10.2f, 6f, 14.5f)
        curveTo(6f, 17.8f, 8.7f, 20.5f, 12f, 20.5f)
        curveTo(15.3f, 20.5f, 18f, 17.8f, 18f, 14.5f)
        curveTo(18f, 10.2f, 12f, 3.5f, 12f, 3.5f)
        close()
    }
}

private fun canvasStrokeIcon(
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
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.75f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) {
        block()
    }
}.build()
