package fr.fugue.wear.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.fugue.wear.ui.theme.FugueGreen
import fr.fugue.wear.ui.theme.FugueAmber
import fr.fugue.wear.ui.theme.FugueOnSurface
import fr.fugue.wear.ui.theme.FugueOnSurfaceVariant
import kotlin.math.cos
import kotlin.math.sin

/**
 * A round compass dial for Wear OS.
 *
 * The dial rotates opposite to the device heading so that "N" always points
 * to geographic north. When a target bearing is provided, a pet marker arrow
 * is drawn pointing toward the animal relative to the watch's orientation.
 *
 * @param heading         Current device heading in degrees (0 = North)
 * @param bearingToPet    Bearing from the watch to the pet in degrees, or null
 * @param modifier        Compose modifier
 * @param dialSize        Diameter of the dial
 */
@Composable
fun CompassDial(
    heading: Float,
    bearingToPet: Float?,
    modifier: Modifier = Modifier,
    dialSize: Dp = 180.dp
) {
    // Smoothly animate rotation changes
    val animatedHeading = remember { Animatable(heading) }

    LaunchedEffect(heading) {
        val current = animatedHeading.value
        var target = heading
        // Choose the shortest rotation path
        while (target - current > 180) target -= 360f
        while (target - current < -180) target += 360f
        animatedHeading.animateTo(
            targetValue = target,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
        )
    }

    val density = LocalDensity.current

    Box(modifier = modifier.size(dialSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Rotate the whole dial so N points to geographic north
            rotate(degrees = -animatedHeading.value, pivot = center) {
                drawDialTicks(center, radius)
                drawCardinalLabels(center, radius, density)
            }

            // Pet direction marker (rotates with dial frame too)
            if (bearingToPet != null) {
                rotate(degrees = bearingToPet - animatedHeading.value, pivot = center) {
                    drawPetMarker(center, radius)
                }
            }

            // Fixed watch orientation indicator (top triangle)
            drawWatchIndicator(center, radius)
        }
    }
}

private fun DrawScope.drawDialTicks(center: Offset, radius: Float) {
    val tickOuter = radius * 0.92f
    for (i in 0 until 72) {
        val angle = i * 5f
        val isMajor = i % 18 == 0       // Every 90 degrees
        val isMedium = i % 6 == 0       // Every 30 degrees
        val tickLength = when {
            isMajor -> radius * 0.14f
            isMedium -> radius * 0.09f
            else -> radius * 0.05f
        }
        val color = when {
            isMajor -> FugueOnSurface
            isMedium -> FugueOnSurfaceVariant
            else -> FugueOnSurfaceVariant.copy(alpha = 0.4f)
        }
        val strokeWidth = when {
            isMajor -> 3f
            isMedium -> 2f
            else -> 1f
        }
        val rad = Math.toRadians((angle - 90).toDouble())
        val cos = cos(rad).toFloat()
        val sin = sin(rad).toFloat()
        drawLine(
            color = color,
            start = Offset(
                center.x + cos * (tickOuter - tickLength),
                center.y + sin * (tickOuter - tickLength)
            ),
            end = Offset(center.x + cos * tickOuter, center.y + sin * tickOuter),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }

    // Outer ring
    drawCircle(
        color = FugueOnSurfaceVariant.copy(alpha = 0.3f),
        radius = radius * 0.95f,
        center = center,
        style = Stroke(width = 1.5f)
    )
}

private fun DrawScope.drawCardinalLabels(center: Offset, radius: Float, density: androidx.compose.ui.unit.Density) {
    val labels = listOf(
        "N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f
    )
    val labelRadius = radius * 0.72f
    val textSize = with(density) { 12.dp.toPx() }

    labels.forEach { (label, angle) ->
        val rad = Math.toRadians((angle - 90).toDouble())
        val x = center.x + cos(rad).toFloat() * labelRadius
        val y = center.y + sin(rad).toFloat() * labelRadius

        drawContext.canvas.nativeCanvas.apply {
            drawText(
                label,
                x,
                y + textSize / 3f,
                android.graphics.Paint().apply {
                    color = if (label == "N") android.graphics.Color.rgb(0x4C, 0xAF, 0x70)
                            else android.graphics.Color.rgb(0x9A, 0xB0, 0xA0)
                    this.textSize = textSize
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                    isFakeBoldText = label == "N"
                }
            )
        }
    }
}

private fun DrawScope.drawPetMarker(center: Offset, radius: Float) {
    // Arrow pointing outward toward the pet, drawn pointing "up" (toward 0 deg)
    val arrowTip = radius * 0.80f
    val arrowBase = radius * 0.55f
    val arrowHalfWidth = radius * 0.10f

    // Arrow head (triangle)
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(center.x, center.y - arrowTip)
        lineTo(center.x - arrowHalfWidth, center.y - arrowBase)
        lineTo(center.x + arrowHalfWidth, center.y - arrowBase)
        close()
    }
    drawPath(path, FugueAmber)

    // Arrow shaft
    drawLine(
        color = FugueAmber,
        start = Offset(center.x, center.y - arrowBase),
        end = Offset(center.x, center.y - radius * 0.18f),
        strokeWidth = 4f,
        cap = StrokeCap.Round
    )

    // Circle at center representing "you"
    drawCircle(
        color = FugueGreen,
        radius = radius * 0.07f,
        center = center
    )
    drawCircle(
        color = Color.White,
        radius = radius * 0.03f,
        center = center
    )
}

private fun DrawScope.drawWatchIndicator(center: Offset, radius: Float) {
    // Small fixed chevron at the top: where the watch itself points.
    // Deliberately thin and muted so it is not mistaken for the pet arrow
    // (which is large, amber, and only drawn once both positions are known).
    val tipY = center.y - radius * 0.99f
    val baseY = center.y - radius * 0.93f
    val halfWidth = radius * 0.035f

    drawLine(
        color = FugueOnSurfaceVariant,
        start = Offset(center.x - halfWidth, baseY),
        end = Offset(center.x, tipY),
        strokeWidth = 2f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = FugueOnSurfaceVariant,
        start = Offset(center.x, tipY),
        end = Offset(center.x + halfWidth, baseY),
        strokeWidth = 2f,
        cap = StrokeCap.Round
    )
}
