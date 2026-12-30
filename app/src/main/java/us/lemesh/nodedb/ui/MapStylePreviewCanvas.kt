package us.lemesh.nodedb.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Miniature custom vector Canvas preview representing each of the 7 basemap styles
 * in [MapBaseStyle] without requiring bitmap thumbnails or network requests.
 */
@Composable
fun MapStylePreviewCanvas(
    style: MapBaseStyle,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawMapStylePreviewArtwork(style = style)
    }
}

internal fun DrawScope.drawMapStylePreviewArtwork(style: MapBaseStyle) {
    val w = size.width
    val h = size.height
    when (style) {
        MapBaseStyle.DARK_TACTICAL -> {
            drawRect(color = Color(0xFF0B1118))
            val water = Path().apply {
                moveTo(0f, h * 0.62f)
                cubicTo(w * 0.35f, h * 0.45f, w * 0.6f, h * 0.85f, w, h * 0.68f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(water, color = Color(0xFF0E293B))
            val roadColor = Color(0xFF1E293B)
            drawLine(roadColor, Offset(0f, h * 0.28f), Offset(w, h * 0.24f), strokeWidth = 1.4.dp.toPx())
            drawLine(roadColor, Offset(w * 0.30f, 0f), Offset(w * 0.26f, h * 0.7f), strokeWidth = 1.4.dp.toPx())
            drawLine(roadColor, Offset(w * 0.68f, 0f), Offset(w * 0.72f, h * 0.72f), strokeWidth = 1.2.dp.toPx())
            drawLine(
                color = Color(0xFF334155),
                start = Offset(0f, h * 0.48f),
                end = Offset(w, h * 0.14f),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color(0xFF06B6D4),
                radius = 2.6.dp.toPx(),
                center = Offset(w * 0.52f, h * 0.34f)
            )
        }

        MapBaseStyle.TOPO -> {
            drawRect(color = Color(0xFF1B2B23))
            val ridgeFill = Path().apply {
                moveTo(0f, h * 0.72f)
                cubicTo(w * 0.3f, h * 0.22f, w * 0.68f, h * 0.56f, w, h * 0.18f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(ridgeFill, color = Color(0xFF243B2F))
            val contourStroke = Stroke(width = 1.2.dp.toPx())
            drawOval(
                color = Color(0xFF5D7A5E),
                topLeft = Offset(w * 0.14f, h * 0.12f),
                size = Size(w * 0.72f, h * 0.56f),
                style = contourStroke
            )
            drawOval(
                color = Color(0xFF84A97C),
                topLeft = Offset(w * 0.26f, h * 0.20f),
                size = Size(w * 0.46f, h * 0.36f),
                style = contourStroke
            )
            drawOval(
                color = Color(0xFFA3C996),
                topLeft = Offset(w * 0.38f, h * 0.28f),
                size = Size(w * 0.22f, h * 0.18f),
                style = contourStroke
            )
        }

        MapBaseStyle.SATELLITE -> {
            drawRect(color = Color(0xFF172B1F))
            drawRoundRect(
                color = Color(0xFF244330),
                topLeft = Offset(w * 0.06f, h * 0.08f),
                size = Size(w * 0.44f, h * 0.40f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF2D513B),
                topLeft = Offset(w * 0.52f, h * 0.06f),
                size = Size(w * 0.42f, h * 0.36f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF1F3828),
                topLeft = Offset(w * 0.12f, h * 0.50f),
                size = Size(w * 0.36f, h * 0.32f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            val river = Path().apply {
                moveTo(0f, h * 0.44f)
                cubicTo(w * 0.34f, h * 0.32f, w * 0.56f, h * 0.70f, w, h * 0.46f)
            }
            drawPath(
                path = river,
                color = Color(0xFF0E445A),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        MapBaseStyle.HYBRID -> {
            drawRect(color = Color(0xFF172B1F))
            drawRoundRect(
                color = Color(0xFF244330),
                topLeft = Offset(w * 0.08f, h * 0.08f),
                size = Size(w * 0.42f, h * 0.38f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF2B4D38),
                topLeft = Offset(w * 0.52f, h * 0.14f),
                size = Size(w * 0.40f, h * 0.34f),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            val river = Path().apply {
                moveTo(0f, h * 0.52f)
                cubicTo(w * 0.38f, h * 0.38f, w * 0.62f, h * 0.72f, w, h * 0.50f)
            }
            drawPath(
                path = river,
                color = Color(0xFF0E445A),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawLine(
                color = Color(0xFFF59E0B),
                start = Offset(0f, h * 0.34f),
                end = Offset(w, h * 0.22f),
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFE2E8F0).copy(alpha = 0.85f),
                start = Offset(w * 0.46f, 0f),
                end = Offset(w * 0.54f, h * 0.74f),
                strokeWidth = 1.2.dp.toPx()
            )
            drawRoundRect(
                color = Color(0xFF090E14).copy(alpha = 0.8f),
                topLeft = Offset(w * 0.58f, h * 0.28f),
                size = Size(w * 0.26f, h * 0.12f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }

        MapBaseStyle.TERRAIN_RELIEF -> {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF3A4435),
                        Color(0xFF5A664C),
                        Color(0xFF8C8166)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            // Sunlit northwest ridge slope vs southeast shadow face
            val ridgeHighlight = Path().apply {
                moveTo(0f, h * 0.58f)
                cubicTo(w * 0.26f, h * 0.18f, w * 0.56f, h * 0.44f, w * 0.86f, h * 0.10f)
                lineTo(w, h * 0.22f)
                lineTo(w * 0.60f, h * 0.62f)
                lineTo(0f, h * 0.72f)
                close()
            }
            drawPath(ridgeHighlight, color = Color(0xFFB5A17D).copy(alpha = 0.55f))

            val valleyShadow = Path().apply {
                moveTo(w * 0.16f, h * 0.64f)
                cubicTo(w * 0.42f, h * 0.46f, w * 0.72f, h * 0.72f, w, h * 0.44f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(valleyShadow, color = Color(0xFF283024).copy(alpha = 0.65f))

            // Subtle blue watershed stream in valley crease
            val stream = Path().apply {
                moveTo(w * 0.08f, h * 0.76f)
                cubicTo(w * 0.36f, h * 0.60f, w * 0.68f, h * 0.78f, w, h * 0.52f)
            }
            drawPath(
                path = stream,
                color = Color(0xFF4C7D94),
                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        MapBaseStyle.CLEAN_LIGHT -> {
            drawRect(color = Color(0xFFF8FAFC))
            drawLine(Color(0xFFCBD5E1), Offset(0f, h * 0.30f), Offset(w, h * 0.26f), strokeWidth = 1.3.dp.toPx())
            drawLine(Color(0xFFCBD5E1), Offset(w * 0.28f, 0f), Offset(w * 0.24f, h), strokeWidth = 1.3.dp.toPx())
            drawLine(Color(0xFF94A3B8), Offset(0f, h * 0.62f), Offset(w, h * 0.48f), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(color = Color(0xFF0EA5E9), radius = 2.4.dp.toPx(), center = Offset(w * 0.58f, h * 0.38f))
        }

        MapBaseStyle.HIGH_CONTRAST -> {
            drawRect(color = Color(0xFFFFF7D6))
            drawPath(
                Path().apply {
                    moveTo(0f, h * 0.70f)
                    cubicTo(w * 0.28f, h * 0.18f, w * 0.70f, h * 0.62f, w, h * 0.22f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                },
                color = Color(0xFF166534)
            )
            drawLine(Color(0xFF111827), Offset(0f, h * 0.34f), Offset(w, h * 0.22f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color(0xFFB45309), Offset(w * 0.18f, 0f), Offset(w * 0.30f, h), strokeWidth = 2.0.dp.toPx())
        }

        MapBaseStyle.DAYLIGHT_CRISP -> {
            drawRect(color = Color(0xFFF1F5F9))
            // Park greenspace
            drawRoundRect(
                color = Color(0xFFA7F3D0),
                topLeft = Offset(w * 0.56f, h * 0.10f),
                size = Size(w * 0.34f, h * 0.30f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            // Bright azure water channel
            val waterway = Path().apply {
                moveTo(0f, h * 0.66f)
                cubicTo(w * 0.30f, h * 0.52f, w * 0.64f, h * 0.80f, w, h * 0.60f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(waterway, color = Color(0xFF60A5FA).copy(alpha = 0.75f))
            // Crisp daylight streets
            val minorStreet = Color(0xFFCBD5E1)
            drawLine(minorStreet, Offset(w * 0.25f, 0f), Offset(w * 0.22f, h * 0.65f), strokeWidth = 1.4.dp.toPx())
            drawLine(minorStreet, Offset(0f, h * 0.26f), Offset(w, h * 0.20f), strokeWidth = 1.4.dp.toPx())
            drawLine(minorStreet, Offset(w * 0.68f, 0f), Offset(w * 0.72f, h * 0.68f), strokeWidth = 1.2.dp.toPx())
            // Primary highway ribbon
            drawLine(
                color = Color(0xFFF59E0B),
                start = Offset(0f, h * 0.44f),
                end = Offset(w, h * 0.16f),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        MapBaseStyle.TACTICAL_MONO -> {
            drawRect(color = Color(0xFF11161D))
            // Clean monochrome road grid with zero text labels
            val monoStreet = Color(0xFF1E2530)
            val monoArterial = Color(0xFF293240)
            drawLine(monoStreet, Offset(0f, h * 0.24f), Offset(w, h * 0.28f), strokeWidth = 1.2.dp.toPx())
            drawLine(monoStreet, Offset(0f, h * 0.62f), Offset(w, h * 0.56f), strokeWidth = 1.2.dp.toPx())
            drawLine(monoStreet, Offset(w * 0.28f, 0f), Offset(w * 0.24f, h), strokeWidth = 1.2.dp.toPx())
            drawLine(monoStreet, Offset(w * 0.72f, 0f), Offset(w * 0.76f, h), strokeWidth = 1.2.dp.toPx())
            drawLine(
                color = monoArterial,
                start = Offset(0f, h * 0.76f),
                end = Offset(w, h * 0.18f),
                strokeWidth = 2.0.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Minimalist RF link / signal ring accent highlighting overlay contrast
            val rfCenter = Offset(w * 0.46f, h * 0.44f)
            drawCircle(
                color = Color(0xFF06B6D4).copy(alpha = 0.28f),
                radius = minOf(w, h) * 0.28f,
                center = rfCenter,
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawLine(
                color = Color(0xFF10B981).copy(alpha = 0.85f),
                start = rfCenter,
                end = Offset(w * 0.78f, h * 0.28f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color(0xFF06B6D4),
                radius = 2.8.dp.toPx(),
                center = rfCenter
            )
            drawCircle(
                color = Color(0xFF10B981),
                radius = 2.3.dp.toPx(),
                center = Offset(w * 0.78f, h * 0.28f)
            )
        }
    }
}
