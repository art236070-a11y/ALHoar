package com.example.game

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class BottleShape(
    val displayWidthFactor: Float,
    val heightFactor: Float,
    val tintColor: Color,
    val waterTintTop: Color,
    val waterTintBottom: Color,
) {
    CLASSIC(
        displayWidthFactor = 0.80f,
        heightFactor = 1.00f,
        tintColor = Color(0xFFDFF4FF),
        waterTintTop = Color(0xFF42E6FF),
        waterTintBottom = Color(0xFF0268B5),
    ),
    FLASK(
        displayWidthFactor = 0.96f,
        heightFactor = 0.94f,
        tintColor = Color(0xFFE0F7FA),
        waterTintTop = Color(0xFF2CE6D8),
        waterTintBottom = Color(0xFF027A9E),
    ),
    CARAFE(
        displayWidthFactor = 0.84f,
        heightFactor = 1.02f,
        tintColor = Color(0xFFE6F4FF),
        waterTintTop = Color(0xFF56D8FF),
        waterTintBottom = Color(0xFF035AA6),
    ),
    SPORT(
        displayWidthFactor = 0.68f,
        heightFactor = 1.04f,
        tintColor = Color(0xFFE2F1FF),
        waterTintTop = Color(0xFF38D4FF),
        waterTintBottom = Color(0xFF0863B8),
    ),
    VIAL(
        displayWidthFactor = 0.50f,
        heightFactor = 1.05f,
        tintColor = Color(0xFFE8F9FF),
        waterTintTop = Color(0xFF4FF0FF),
        waterTintBottom = Color(0xFF0277BD),
    ),
    JUG(
        displayWidthFactor = 0.94f,
        heightFactor = 0.92f,
        tintColor = Color(0xFFE0F5FF),
        waterTintTop = Color(0xFF34E2FF),
        waterTintBottom = Color(0xFF015A99),
    );

    /**
     * Normalized half-width of the bottle cavity at height ratio [y] in [0f..1f]
     * (0 = bottom, 1 = top rim). Used both to draw the exact glass contour and
     * to compute physically accurate water rise speed.
     */
    fun halfWidthRatio(yRaw: Float): Float {
        val y = yRaw.coerceIn(0f, 1f)
        val raw = when (this) {
            CLASSIC -> when {
                y < 0.08f -> lerp(0.76f, 0.96f, easeOut(y / 0.08f))
                y < 0.58f -> 0.96f
                y < 0.78f -> lerp(0.96f, 0.54f, smoothStep((y - 0.58f) / 0.20f))
                y < 0.94f -> 0.54f
                else -> lerp(0.54f, 0.62f, smoothStep((y - 0.94f) / 0.06f))
            }

            FLASK -> when {
                y < 0.07f -> lerp(0.84f, 1.00f, easeOut(y / 0.07f))
                y < 0.14f -> 1.00f
                y < 0.68f -> lerp(1.00f, 0.38f, (y - 0.14f) / 0.54f)
                y < 0.93f -> 0.38f
                else -> lerp(0.38f, 0.46f, smoothStep((y - 0.93f) / 0.07f))
            }

            CARAFE -> when {
                y < 0.08f -> lerp(0.72f, 0.92f, easeOut(y / 0.08f))
                y < 0.36f -> lerp(0.92f, 0.66f, smoothStep((y - 0.08f) / 0.28f))
                y < 0.62f -> lerp(0.66f, 0.90f, smoothStep((y - 0.36f) / 0.26f))
                y < 0.80f -> lerp(0.90f, 0.50f, smoothStep((y - 0.62f) / 0.18f))
                y < 0.94f -> 0.50f
                else -> lerp(0.50f, 0.59f, smoothStep((y - 0.94f) / 0.06f))
            }

            SPORT -> when {
                y < 0.08f -> lerp(0.78f, 0.96f, easeOut(y / 0.08f))
                y < 0.38f -> 0.96f
                y < 0.50f -> lerp(0.96f, 0.80f, smoothStep((y - 0.38f) / 0.12f))
                y < 0.62f -> lerp(0.80f, 0.96f, smoothStep((y - 0.50f) / 0.12f))
                y < 0.84f -> 0.96f
                y < 0.94f -> lerp(0.96f, 0.72f, smoothStep((y - 0.84f) / 0.10f))
                else -> lerp(0.72f, 0.78f, smoothStep((y - 0.94f) / 0.06f))
            }

            VIAL -> when {
                y < 0.08f -> lerp(0.72f, 0.92f, easeOut(y / 0.08f))
                y < 0.90f -> 0.92f
                else -> lerp(0.92f, 1.00f, smoothStep((y - 0.90f) / 0.10f))
            }

            JUG -> when {
                y < 0.08f -> lerp(0.68f, 0.94f, easeOut(y / 0.08f))
                y < 0.54f -> 0.94f + sin(((y - 0.08f) / 0.46f) * PI).toFloat() * 0.08f
                y < 0.76f -> lerp(0.94f, 0.46f, smoothStep((y - 0.54f) / 0.22f))
                y < 0.94f -> 0.46f
                else -> lerp(0.46f, 0.54f, smoothStep((y - 0.94f) / 0.06f))
            }
        }
        return raw
    }

    /**
     * Normalized cross-section area used to convert constant faucet flow volume
     * into instantaneous vertical water rise rate.
     */
    fun crossSectionArea(y: Float, widthScale: Float): Float {
        val hw = halfWidthRatio(y) * displayWidthFactor * widthScale
        // Mix of 2D width and subtle volumetric curve for fun, intuitive feel
        return (hw * 0.85f + hw * hw * 0.35f).coerceAtLeast(0.18f)
    }

    fun buildContourPath(
        centerX: Float,
        bottomY: Float,
        maxHalfWidth: Float,
        height: Float,
        widthScale: Float,
        segments: Int = 56,
    ): Path {
        val path = Path()
        val effectiveMaxHalf = maxHalfWidth * displayWidthFactor * widthScale
        // Bottom-left rounding start
        val baseHalf = halfWidthRatio(0f) * effectiveMaxHalf
        path.moveTo(centerX - baseHalf, bottomY)

        // Left wall going up from bottom (0) to rim (1)
        for (i in 1..segments) {
            val y = i.toFloat() / segments
            val px = centerX - halfWidthRatio(y) * effectiveMaxHalf
            val py = bottomY - y * height
            path.lineTo(px, py)
        }

        // Right rim across
        val rimHalf = halfWidthRatio(1f) * effectiveMaxHalf
        path.lineTo(centerX + rimHalf, bottomY - height)

        // Right wall going down from rim (1) to bottom (0)
        for (i in segments - 1 downTo 0) {
            val y = i.toFloat() / segments
            val px = centerX + halfWidthRatio(y) * effectiveMaxHalf
            val py = bottomY - y * height
            path.lineTo(px, py)
        }

        // Gently curved glass base
        path.quadraticTo(centerX, bottomY + height * 0.018f, centerX - baseHalf, bottomY)
        path.close()
        return path
    }

    private companion object {
        fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)
        fun easeOut(t: Float): Float {
            val c = t.coerceIn(0f, 1f)
            return sin(c * PI.toFloat() * 0.5f)
        }
        fun smoothStep(t: Float): Float {
            val c = t.coerceIn(0f, 1f)
            return (1f - cos(c * PI.toFloat())) * 0.5f
        }
    }
}
