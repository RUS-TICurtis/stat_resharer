package com.resharer.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object AppIcons {

    val WhatsApp: ImageVector by lazy {
        icon("WhatsApp") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.04f, 2f)
                curveTo(6.58f, 2f, 2.13f, 6.45f, 2.13f, 11.91f)
                curveTo(2.13f, 13.66f, 2.59f, 15.36f, 3.45f, 16.86f)
                lineTo(2.05f, 22f)
                lineTo(7.3f, 20.62f)
                curveTo(8.75f, 21.41f, 10.38f, 21.83f, 12.04f, 21.83f)
                curveTo(17.5f, 21.83f, 21.95f, 17.38f, 21.95f, 11.92f)
                curveTo(21.95f, 6.46f, 17.5f, 2f, 12.04f, 2f)
                close()
                moveTo(17.78f, 15.97f)
                curveTo(17.53f, 16.66f, 16.34f, 17.29f, 15.77f, 17.37f)
                curveTo(15.26f, 17.45f, 14.61f, 17.48f, 13.89f, 17.25f)
                curveTo(11.33f, 16.43f, 8.95f, 14.21f, 7.67f, 11.57f)
                curveTo(7.13f, 10.45f, 6.95f, 9.21f, 7.56f, 8.46f)
                curveTo(7.84f, 8.12f, 8.21f, 7.98f, 8.59f, 7.98f)
                lineTo(9.35f, 8.02f)
                curveTo(9.6f, 8.03f, 9.88f, 8.25f, 10.03f, 8.6f)
                lineTo(10.88f, 10.65f)
                curveTo(11.01f, 10.97f, 10.95f, 11.27f, 10.74f, 11.51f)
                lineTo(10.17f, 12.16f)
                curveTo(10.9f, 13.38f, 11.94f, 14.37f, 13.22f, 15.01f)
                lineTo(13.84f, 14.28f)
                curveTo(14.07f, 14.01f, 14.38f, 13.94f, 14.71f, 14.09f)
                lineTo(16.74f, 15.05f)
                curveTo(17.16f, 15.25f, 17.87f, 15.61f, 17.78f, 15.97f)
                close()
            }
        }
    }

    val Business: ImageVector by lazy {
        icon("Business") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 6f)
                horizontalLineTo(16f)
                verticalLineTo(4f)
                curveTo(16f, 2.9f, 15.1f, 2f, 14f, 2f)
                horizontalLineTo(10f)
                curveTo(8.9f, 2f, 8f, 2.9f, 8f, 4f)
                verticalLineTo(6f)
                horizontalLineTo(4f)
                curveTo(2.9f, 6f, 2f, 6.9f, 2f, 8f)
                verticalLineTo(19f)
                curveTo(2f, 20.1f, 2.9f, 21f, 4f, 21f)
                horizontalLineTo(20f)
                curveTo(21.1f, 21f, 22f, 20.1f, 22f, 19f)
                verticalLineTo(8f)
                curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
                close()
                moveTo(10f, 4f)
                horizontalLineTo(14f)
                verticalLineTo(6f)
                horizontalLineTo(10f)
                verticalLineTo(4f)
                close()
            }
        }
    }

    val Telegram: ImageVector by lazy {
        icon("Telegram") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21.5f, 3.5f)
                lineTo(2.5f, 10.8f)
                curveTo(1.8f, 11.1f, 1.8f, 12.1f, 2.5f, 12.3f)
                lineTo(7.4f, 13.8f)
                lineTo(18.1f, 7.1f)
                lineTo(9.8f, 15.1f)
                lineTo(9.5f, 19.6f)
                curveTo(9.5f, 20.2f, 10.2f, 20.5f, 10.6f, 20.1f)
                lineTo(13.4f, 17.4f)
                lineTo(18.1f, 20.8f)
                curveTo(18.7f, 21.2f, 19.5f, 20.9f, 19.7f, 20.2f)
                lineTo(22.5f, 4.6f)
                curveTo(22.6f, 3.8f, 22.1f, 3.2f, 21.5f, 3.5f)
                close()
            }
        }
    }

    val Instagram: ImageVector by lazy {
        icon("Instagram") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 3f)
                horizontalLineTo(17f)
                curveTo(19.2f, 3f, 21f, 4.8f, 21f, 7f)
                verticalLineTo(17f)
                curveTo(21f, 19.2f, 19.2f, 21f, 17f, 21f)
                horizontalLineTo(7f)
                curveTo(4.8f, 21f, 3f, 19.2f, 3f, 17f)
                verticalLineTo(7f)
                curveTo(3f, 4.8f, 4.8f, 3f, 7f, 3f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f
            ) {
                moveTo(12f, 8f)
                arcTo(4f, 4f, 0f, true, true, 12f, 16f)
                arcTo(4f, 4f, 0f, true, true, 12f, 8f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(17.5f, 6.5f)
                arcTo(1f, 1f, 0f, true, true, 17.5f, 8.5f)
                arcTo(1f, 1f, 0f, true, true, 17.5f, 6.5f)
                close()
            }
        }
    }

    val Snapchat: ImageVector by lazy {
        icon("Snapchat") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(8.5f, 3f, 6.8f, 5.5f, 6.8f, 8.8f)
                verticalLineTo(11f)
                curveTo(6f, 11.2f, 5.2f, 11.4f, 5f, 12f)
                curveTo(4.8f, 12.6f, 5.5f, 13.1f, 6.3f, 13.4f)
                curveTo(5.9f, 15.2f, 4.4f, 16.4f, 3.2f, 17f)
                curveTo(2.7f, 17.3f, 2.8f, 18f, 3.4f, 18.2f)
                curveTo(4.7f, 18.5f, 6f, 18.7f, 6.6f, 19.3f)
                curveTo(7.4f, 20.1f, 8.6f, 20f, 9.7f, 20f)
                curveTo(10.5f, 20f, 11.2f, 20.8f, 12f, 20.8f)
                curveTo(12.8f, 20.8f, 13.5f, 20f, 14.3f, 20f)
                curveTo(15.4f, 20f, 16.6f, 20.1f, 17.4f, 19.3f)
                curveTo(18f, 18.7f, 19.3f, 18.5f, 20.6f, 18.2f)
                curveTo(21.2f, 18f, 21.3f, 17.3f, 20.8f, 17f)
                curveTo(19.6f, 16.4f, 18.1f, 15.2f, 17.7f, 13.4f)
                curveTo(18.5f, 13.1f, 19.2f, 12.6f, 19f, 12f)
                curveTo(18.8f, 11.4f, 18f, 11.2f, 17.2f, 11f)
                verticalLineTo(8.8f)
                curveTo(17.2f, 5.5f, 15.5f, 3f, 12f, 3f)
                close()
            }
        }
    }

    val Saved: ImageVector by lazy {
        icon("Saved") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 3f)
                horizontalLineTo(7f)
                curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f)
                verticalLineTo(21f)
                lineTo(12f, 18f)
                lineTo(19f, 21f)
                verticalLineTo(5f)
                curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f)
                close()
            }
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(5f, 20f)
                horizontalLineTo(19f)
                verticalLineTo(18f)
                horizontalLineTo(5f)
                verticalLineTo(20f)
                close()
                moveTo(19f, 9f)
                horizontalLineTo(15f)
                verticalLineTo(3f)
                horizontalLineTo(9f)
                verticalLineTo(9f)
                horizontalLineTo(5f)
                lineTo(12f, 16f)
                lineTo(19f, 9f)
                close()
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8f, 5f)
                verticalLineTo(19f)
                lineTo(19f, 12f)
                close()
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 4f)
                horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
                verticalLineTo(18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
                horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
                verticalLineTo(8f)
                curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
                horizontalLineTo(12f)
                lineTo(10f, 4f)
                close()
            }
        }
    }

    val OpenExternal: ImageVector by lazy {
        icon("OpenExternal") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 19f)
                horizontalLineTo(5f)
                verticalLineTo(5f)
                horizontalLineTo(12f)
                verticalLineTo(3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(12f)
                horizontalLineTo(19f)
                verticalLineTo(19f)
                close()
                moveTo(14f, 3f)
                verticalLineTo(5f)
                horizontalLineTo(17.59f)
                lineTo(7.76f, 14.83f)
                lineTo(9.17f, 16.24f)
                lineTo(19f, 6.41f)
                verticalLineTo(10f)
                horizontalLineTo(21f)
                verticalLineTo(3f)
                horizontalLineTo(14f)
                close()
            }
        }
    }

    val PictureInPicture: ImageVector by lazy {
        icon("PictureInPicture") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 7f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                horizontalLineTo(19f)
                verticalLineTo(7f)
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
                verticalLineTo(4.98f)
                horizontalLineTo(21f)
                verticalLineTo(19.01f)
                close()
            }
        }
    }

    val VolumeOn: ImageVector by lazy {
        icon("VolumeOn") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 9f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(4f)
                lineTo(7f, 9f)
                horizontalLineTo(3f)
                close()
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(16.02f)
                curveTo(15.48f, 15.29f, 16.5f, 13.77f, 16.5f, 12f)
                close()
            }
        }
    }

    val VolumeOff: ImageVector by lazy {
        icon("VolumeOff") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.5f, 12f)
                curveTo(16.5f, 10.23f, 15.48f, 8.71f, 14f, 7.97f)
                verticalLineTo(10.18f)
                lineTo(16.45f, 12.63f)
                curveTo(16.48f, 12.43f, 16.5f, 12.22f, 16.5f, 12f)
                close()
                moveTo(4.27f, 3f)
                lineTo(3f, 4.27f)
                lineTo(7.73f, 9f)
                horizontalLineTo(3f)
                verticalLineTo(15f)
                horizontalLineTo(7f)
                lineTo(12f, 20f)
                verticalLineTo(13.27f)
                lineTo(19.73f, 21f)
                lineTo(21f, 19.73f)
                lineTo(4.27f, 3f)
                close()
                moveTo(12f, 4f)
                lineTo(9.91f, 6.09f)
                lineTo(12f, 8.18f)
                verticalLineTo(4f)
                close()
            }
        }
    }

    val SelectAll: ImageVector by lazy {
        icon("SelectAll") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 5f)
                horizontalLineTo(5f)
                verticalLineTo(3f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                close()
                moveTo(3f, 13f)
                horizontalLineTo(5f)
                verticalLineTo(11f)
                horizontalLineTo(3f)
                verticalLineTo(13f)
                close()
                moveTo(7f, 21f)
                horizontalLineTo(9f)
                verticalLineTo(19f)
                horizontalLineTo(7f)
                verticalLineTo(21f)
                close()
                moveTo(3f, 9f)
                horizontalLineTo(5f)
                verticalLineTo(7f)
                horizontalLineTo(3f)
                verticalLineTo(9f)
                close()
                moveTo(13f, 3f)
                horizontalLineTo(11f)
                verticalLineTo(5f)
                horizontalLineTo(13f)
                verticalLineTo(3f)
                close()
                moveTo(19f, 3f)
                verticalLineTo(5f)
                horizontalLineTo(21f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                close()
                moveTo(5f, 21f)
                verticalLineTo(19f)
                horizontalLineTo(3f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                close()
                moveTo(3f, 17f)
                horizontalLineTo(5f)
                verticalLineTo(15f)
                horizontalLineTo(3f)
                verticalLineTo(17f)
                close()
                moveTo(9f, 3f)
                horizontalLineTo(7f)
                verticalLineTo(5f)
                horizontalLineTo(9f)
                verticalLineTo(3f)
                close()
                moveTo(11f, 21f)
                horizontalLineTo(13f)
                verticalLineTo(19f)
                horizontalLineTo(11f)
                verticalLineTo(21f)
                close()
                moveTo(19f, 13f)
                horizontalLineTo(21f)
                verticalLineTo(11f)
                horizontalLineTo(19f)
                verticalLineTo(13f)
                close()
                moveTo(19f, 21f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                horizontalLineTo(19f)
                verticalLineTo(21f)
                close()
                moveTo(19f, 9f)
                horizontalLineTo(21f)
                verticalLineTo(7f)
                horizontalLineTo(19f)
                verticalLineTo(9f)
                close()
                moveTo(19f, 17f)
                horizontalLineTo(21f)
                verticalLineTo(15f)
                horizontalLineTo(19f)
                verticalLineTo(17f)
                close()
                moveTo(15f, 21f)
                horizontalLineTo(17f)
                verticalLineTo(19f)
                horizontalLineTo(15f)
                verticalLineTo(21f)
                close()
                moveTo(15f, 5f)
                horizontalLineTo(17f)
                verticalLineTo(3f)
                horizontalLineTo(15f)
                verticalLineTo(5f)
                close()
                moveTo(7f, 17f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                horizontalLineTo(7f)
                verticalLineTo(17f)
                close()
            }
        }
    }

    val Mp3: ImageVector by lazy {
        icon("Mp3") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                verticalLineTo(13.55f)
                curveTo(11.41f, 13.21f, 10.73f, 13f, 10f, 13f)
                curveTo(7.79f, 13f, 6f, 14.79f, 6f, 17f)
                curveTo(6f, 19.21f, 7.79f, 21f, 10f, 21f)
                curveTo(12.21f, 21f, 14f, 19.21f, 14f, 17f)
                verticalLineTo(7f)
                horizontalLineTo(18f)
                verticalLineTo(3f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val Reshare: ImageVector by lazy {
        icon("Reshare") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7f, 7f)
                horizontalLineTo(17f)
                verticalLineTo(10f)
                lineTo(21f, 6f)
                lineTo(17f, 2f)
                verticalLineTo(5f)
                horizontalLineTo(5f)
                verticalLineTo(11f)
                horizontalLineTo(7f)
                close()
                moveTo(17f, 17f)
                horizontalLineTo(7f)
                verticalLineTo(14f)
                lineTo(3f, 18f)
                lineTo(7f, 22f)
                verticalLineTo(19f)
                horizontalLineTo(19f)
                verticalLineTo(13f)
                horizontalLineTo(17f)
                close()
            }
        }
    }

    val DragHandle: ImageVector by lazy {
        icon("DragHandle") {
            path(fill = SolidColor(Color.Black)) {
                // Two columns x three dots grip handle
                val xs = listOf(8f, 14f)
                val ys = listOf(5f, 11f, 17f)
                for (x in xs) {
                    for (y in ys) {
                        moveTo(x, y)
                        horizontalLineTo(x + 2.5f)
                        verticalLineTo(y + 2.5f)
                        horizontalLineTo(x)
                        close()
                    }
                }
            }
        }
    }

    private fun icon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }
}
