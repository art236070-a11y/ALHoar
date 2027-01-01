package com.example.game

import androidx.compose.ui.graphics.Color

enum class ScreenState {
    MENU,
    PLAYING,
    GAME_OVER,
}

enum class RoundPhase {
    ENTERING,
    READY,
    POURING,
    RESOLVING,
    EXITING,
}

enum class OutcomeKind {
    PERFECT,
    GREAT,
    GOOD,
    TOO_LOW,
    TOO_HIGH,
    OVERFLOW,
}

data class BottleSpec(
    val id: Int,
    val shape: BottleShape,
    val widthScale: Float,
    val targetBottom: Float,
    val targetTop: Float,
    val flowRate: Float,
) {
    val targetCenter: Float get() = (targetBottom + targetTop) * 0.5f
    val targetHeight: Float get() = targetTop - targetBottom
    val perfectHalfBand: Float get() = (targetHeight * 0.14f).coerceAtLeast(0.012f)
    val perfectBottom: Float get() = targetCenter - perfectHalfBand
    val perfectTop: Float get() = targetCenter + perfectHalfBand
}

data class FeedbackPopup(
    val id: Int,
    val outcome: OutcomeKind,
    val pointsAwarded: Int,
    val comboCount: Int,
    val ageSec: Float = 0f,
    val durationSec: Float = 1.05f,
)

data class BubbleParticle(
    val xOffset: Float, // normalized -0.85..0.85 of current half-width
    val yRatio: Float,  // 0..1 inside water
    val radiusFactor: Float,
    val speed: Float,
    val wobblePhase: Float,
)

data class SplashParticle(
    val x: Float,      // normalized offset from bottle center in maxHalfWidth units
    val y: Float,      // normalized height from bottom in bottleHeight units
    val vx: Float,
    val vy: Float,
    val radiusFactor: Float,
    val alpha: Float,
    val color: Color,
    val life: Float,
    val maxLife: Float,
)

data class GameUiState(
    val screen: ScreenState = ScreenState.MENU,
    val phase: RoundPhase = RoundPhase.READY,
    val isPaused: Boolean = false,
    val score: Int = 0,
    val highScore: Int = 0,
    val isNewBest: Boolean = false,
    val lives: Int = MAX_LIVES,
    val bottlesFilled: Int = 0,
    val level: Int = 1,
    val combo: Int = 0,
    val maxCombo: Int = 0,
    val isMuted: Boolean = false,
    val hasStartedPouringOnce: Boolean = false,
    val currentBottle: BottleSpec = BottleGenerator.initialBottle(),
    val waterLevel: Float = 0f,
    val overflowProgress: Float = 0f,
    val bottleSlideOffset: Float = 0f, // -1 (entering right), 0 (center), +1 (exiting left)
    val valveOpenProgress: Float = 0f, // 0..1 handle rotation
    val waveAmplitude: Float = 0f,
    val wavePhase: Float = 0f,
    val screenShake: Float = 0f,
    val hitFlashKind: OutcomeKind? = null,
    val hitFlashAlpha: Float = 0f,
    val feedback: FeedbackPopup? = null,
    val bubbles: List<BubbleParticle> = emptyList(),
    val splashes: List<SplashParticle> = emptyList(),
    val idleTimeSec: Float = 0f,
    val lastOutcome: OutcomeKind? = null,
) {
    companion object {
        const val MAX_LIVES = 3
    }
}

object BottleGenerator {
    fun initialBottle(): BottleSpec = BottleSpec(
        id = 1,
        shape = BottleShape.CLASSIC,
        widthScale = 1.0f,
        targetBottom = 0.67f,
        targetTop = 0.84f,
        flowRate = 0.34f,
    )

    fun nextBottle(
        id: Int,
        bottlesFilled: Int,
        randomFloat: () -> Float,
    ): BottleSpec {
        if (bottlesFilled == 0) return initialBottle().copy(id = id)

        val difficulty = (bottlesFilled / 20f).coerceIn(0f, 1f)
        val shapePool = when {
            bottlesFilled < 2 -> listOf(BottleShape.CLASSIC, BottleShape.JUG)
            bottlesFilled < 5 -> listOf(BottleShape.CLASSIC, BottleShape.FLASK, BottleShape.SPORT, BottleShape.JUG)
            bottlesFilled < 9 -> listOf(BottleShape.CLASSIC, BottleShape.FLASK, BottleShape.CARAFE, BottleShape.SPORT, BottleShape.VIAL, BottleShape.JUG)
            else -> listOf(BottleShape.FLASK, BottleShape.CARAFE, BottleShape.VIAL, BottleShape.SPORT, BottleShape.VIAL, BottleShape.CLASSIC)
        }
        val shape = shapePool[(randomFloat() * shapePool.size).toInt().coerceIn(0, shapePool.lastIndex)]

        // Progressive narrowing of target zone (0.168 down to 0.058)
        val bandHeight = (0.168f - difficulty * 0.105f + (randomFloat() - 0.5f) * 0.012f)
            .coerceIn(0.058f, 0.175f)

        // Progressive narrowing of bottle width
        val widthScale = (1.0f - difficulty * 0.24f + (randomFloat() - 0.5f) * 0.06f)
            .coerceIn(0.70f, 1.04f)

        // Target zone sits near the top of the bottle (center between 0.68 and 0.86)
        val maxTop = 0.90f
        val minCenter = 0.69f
        val maxCenter = (maxTop - bandHeight * 0.5f).coerceAtLeast(minCenter)
        val center = minCenter + randomFloat() * (maxCenter - minCenter)
        val bottom = (center - bandHeight * 0.5f).coerceAtLeast(0.55f)
        val top = (bottom + bandHeight).coerceAtMost(0.92f)

        // Flow rate accelerates gently with score/bottles filled
        val flowRate = (0.34f + difficulty * 0.24f + randomFloat() * 0.04f)
            .coerceIn(0.32f, 0.62f)

        return BottleSpec(
            id = id,
            shape = shape,
            widthScale = widthScale,
            targetBottom = bottom,
            targetTop = top,
            flowRate = flowRate,
        )
    }
}
