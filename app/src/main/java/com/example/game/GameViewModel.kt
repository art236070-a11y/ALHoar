package com.example.game

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import com.example.audio.WaterAudioEngine
import com.example.data.GamePreferences
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.PerfectGold
import com.example.ui.theme.PerfectGoldBright
import com.example.ui.theme.TargetGreenBright
import com.example.ui.theme.WaterLight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = GamePreferences(application)
    private val audio = WaterAudioEngine(initialMuted = prefs.isMuted())
    private val random = Random(System.currentTimeMillis())

    private var nextBottleId = 2
    private var nextPopupId = 1
    private var phaseTimer = 0f
    private var pendingGameOver = false

    private val _uiState = MutableStateFlow(
        GameUiState(
            highScore = prefs.getHighScore(),
            isMuted = prefs.isMuted(),
            currentBottle = BottleGenerator.initialBottle(),
        )
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    // One-shot haptic events consumed by UI
    private val _hapticEvent = MutableStateFlow<HapticCue?>(null)
    val hapticEvent: StateFlow<HapticCue?> = _hapticEvent.asStateFlow()

    enum class HapticCue {
        START_POUR,
        GOOD,
        PERFECT,
        FAIL,
    }

    fun consumeHaptic() {
        _hapticEvent.value = null
    }

    fun toggleMute() {
        val newMuted = !_uiState.value.isMuted
        prefs.setMuted(newMuted)
        audio.setMuted(newMuted)
        if (!newMuted) audio.playClick()
        _uiState.update { it.copy(isMuted = newMuted) }
    }

    fun startGame() {
        audio.playClick()
        nextBottleId = 2
        phaseTimer = 0f
        pendingGameOver = false
        val firstBottle = BottleGenerator.initialBottle()
        _uiState.update {
            GameUiState(
                screen = ScreenState.PLAYING,
                phase = RoundPhase.ENTERING,
                score = 0,
                highScore = prefs.getHighScore(),
                isNewBest = false,
                lives = GameUiState.MAX_LIVES,
                bottlesFilled = 0,
                level = 1,
                combo = 0,
                maxCombo = 0,
                isMuted = it.isMuted,
                hasStartedPouringOnce = false,
                currentBottle = firstBottle,
                waterLevel = 0f,
                bottleSlideOffset = 1.0f,
            )
        }
        audio.playBottleReady()
    }

    fun returnToMenu() {
        audio.playClick()
        audio.updatePour(false, 0f)
        _uiState.update {
            it.copy(
                screen = ScreenState.MENU,
                phase = RoundPhase.READY,
                isPaused = false,
                waterLevel = 0f,
                overflowProgress = 0f,
                bottleSlideOffset = 0f,
                valveOpenProgress = 0f,
                feedback = null,
                splashes = emptyList(),
                bubbles = emptyList(),
                hitFlashAlpha = 0f,
                screenShake = 0f,
            )
        }
    }

    fun togglePause() {
        val state = _uiState.value
        if (state.screen != ScreenState.PLAYING) return
        val newPaused = !state.isPaused
        if (newPaused) {
            audio.updatePour(false, state.waterLevel)
        }
        audio.playClick()
        _uiState.update {
            it.copy(
                isPaused = newPaused,
                phase = if (newPaused && it.phase == RoundPhase.POURING) RoundPhase.READY else it.phase,
            )
        }
    }

    fun onPressDown() {
        val state = _uiState.value
        if (state.screen != ScreenState.PLAYING || state.isPaused) return
        if (state.phase != RoundPhase.READY) return

        _hapticEvent.value = HapticCue.START_POUR
        _uiState.update {
            it.copy(
                phase = RoundPhase.POURING,
                hasStartedPouringOnce = true,
                waveAmplitude = (it.waveAmplitude + 0.016f).coerceAtMost(0.032f),
            )
        }
        audio.updatePour(true, state.waterLevel)
    }

    fun onPressUp() {
        val state = _uiState.value
        if (state.screen != ScreenState.PLAYING || state.isPaused) return
        if (state.phase != RoundPhase.POURING) return

        audio.updatePour(false, state.waterLevel)
        evaluateWaterLevel(isForcedOverflow = false)
    }

    fun onFrame(rawDeltaSec: Float) {
        val dt = rawDeltaSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return

        val state = _uiState.value
        if (state.isPaused) return

        val newIdleTime = state.idleTimeSec + dt
        val newWavePhase = state.wavePhase + dt * 9.5f

        when (state.screen) {
            ScreenState.MENU -> {
                _uiState.update {
                    it.copy(
                        idleTimeSec = newIdleTime,
                        wavePhase = newWavePhase,
                    )
                }
            }

            ScreenState.GAME_OVER -> {
                val updatedSplashes = advanceSplashes(state.splashes, dt)
                val updatedBubbles = advanceBubbles(state.bubbles, state.waterLevel, dt)
                _uiState.update {
                    it.copy(
                        idleTimeSec = newIdleTime,
                        wavePhase = newWavePhase,
                        waveAmplitude = (it.waveAmplitude * (1f - dt * 2.8f)).coerceAtLeast(0.002f),
                        valveOpenProgress = (it.valveOpenProgress - dt * 7f).coerceAtLeast(0f),
                        screenShake = (it.screenShake - dt * 2.5f).coerceAtLeast(0f),
                        hitFlashAlpha = (it.hitFlashAlpha - dt * 1.9f).coerceAtLeast(0f),
                        splashes = updatedSplashes,
                        bubbles = updatedBubbles,
                        feedback = advanceFeedback(it.feedback, dt),
                    )
                }
            }

            ScreenState.PLAYING -> tickGameplay(state, dt, newIdleTime, newWavePhase)
        }
    }

    private fun tickGameplay(
        state: GameUiState,
        dt: Float,
        newIdleTime: Float,
        newWavePhase: Float,
    ) {
        var phase = state.phase
        var waterLevel = state.waterLevel
        var overflowProgress = state.overflowProgress
        var slideOffset = state.bottleSlideOffset
        var valveOpen = state.valveOpenProgress
        var waveAmp = state.waveAmplitude
        var shake = (state.screenShake - dt * 3.0f).coerceAtLeast(0f)
        var flashAlpha = (state.hitFlashAlpha - dt * 2.2f).coerceAtLeast(0f)
        var feedback = advanceFeedback(state.feedback, dt)
        val bubbles = advanceBubbles(state.bubbles, waterLevel, dt).toMutableList()
        val splashes = advanceSplashes(state.splashes, dt).toMutableList()

        when (phase) {
            RoundPhase.ENTERING -> {
                slideOffset = (slideOffset - dt * 4.4f).coerceAtLeast(0f)
                valveOpen = (valveOpen - dt * 8f).coerceAtLeast(0f)
                waveAmp *= (1f - dt * 4f)
                if (slideOffset <= 0.001f) {
                    slideOffset = 0f
                    phase = RoundPhase.READY
                }
            }

            RoundPhase.READY -> {
                valveOpen = (valveOpen - dt * 8f).coerceAtLeast(0f)
                waveAmp = (waveAmp * (1f - dt * 3.2f)).coerceAtLeast(0f)
            }

            RoundPhase.POURING -> {
                valveOpen = (valveOpen + dt * 12f).coerceAtMost(1f)
                val area = state.currentBottle.shape.crossSectionArea(
                    y = waterLevel,
                    widthScale = state.currentBottle.widthScale,
                )
                waterLevel += (state.currentBottle.flowRate * dt) / area
                waveAmp = (waveAmp + (0.022f - waveAmp) * dt * 8f).coerceAtMost(0.032f)

                audio.updatePour(true, waterLevel)

                // Spawn lively stream bubbles & surface splashes
                if (bubbles.size < 22 && random.nextFloat() < dt * 24f && waterLevel > 0.04f) {
                    bubbles.add(
                        BubbleParticle(
                            xOffset = (random.nextFloat() * 2f - 1f) * 0.65f,
                            yRatio = (waterLevel - 0.05f - random.nextFloat() * 0.14f).coerceAtLeast(0.02f),
                            radiusFactor = 0.035f + random.nextFloat() * 0.045f,
                            speed = 0.24f + random.nextFloat() * 0.28f,
                            wobblePhase = random.nextFloat() * 6.28f,
                        )
                    )
                }

                if (splashes.size < 28 && random.nextFloat() < dt * 32f && waterLevel < 1.0f) {
                    val dir = if (random.nextBoolean()) 1f else -1f
                    splashes.add(
                        SplashParticle(
                            x = (random.nextFloat() - 0.5f) * 0.14f,
                            y = waterLevel.coerceAtLeast(0.02f),
                            vx = dir * (0.28f + random.nextFloat() * 0.45f),
                            vy = 0.22f + random.nextFloat() * 0.30f,
                            radiusFactor = 0.045f + random.nextFloat() * 0.04f,
                            alpha = 0.9f,
                            color = WaterLight,
                            life = 0f,
                            maxLife = 0.32f + random.nextFloat() * 0.18f,
                        )
                    )
                }

                if (waterLevel >= 1.0f) {
                    waterLevel = 1.0f
                    overflowProgress = 0.05f
                    audio.updatePour(false, 1.0f)
                    _uiState.update {
                        it.copy(
                            waterLevel = waterLevel,
                            overflowProgress = overflowProgress,
                            valveOpenProgress = valveOpen,
                            waveAmplitude = waveAmp,
                            wavePhase = newWavePhase,
                            idleTimeSec = newIdleTime,
                            bubbles = bubbles,
                            splashes = splashes,
                            feedback = feedback,
                            screenShake = shake,
                            hitFlashAlpha = flashAlpha,
                        )
                    }
                    evaluateWaterLevel(isForcedOverflow = true)
                    return
                }
            }

            RoundPhase.RESOLVING -> {
                valveOpen = (valveOpen - dt * 10f).coerceAtLeast(0f)
                waveAmp = (waveAmp * (1f - dt * 2.6f)).coerceAtLeast(0.002f)
                phaseTimer += dt

                if (state.lastOutcome == OutcomeKind.OVERFLOW) {
                    overflowProgress = (overflowProgress + dt * 2.2f).coerceAtMost(1.0f)
                    if (splashes.size < 36 && random.nextFloat() < dt * 28f && overflowProgress < 0.7f) {
                        val side = if (random.nextBoolean()) 1f else -1f
                        splashes.add(
                            SplashParticle(
                                x = side * state.currentBottle.shape.halfWidthRatio(1f) *
                                    state.currentBottle.shape.displayWidthFactor *
                                    state.currentBottle.widthScale,
                                y = 0.99f,
                                vx = side * (0.28f + random.nextFloat() * 0.42f),
                                vy = 0.14f + random.nextFloat() * 0.25f,
                                radiusFactor = 0.06f + random.nextFloat() * 0.05f,
                                alpha = 0.95f,
                                color = WaterLight,
                                life = 0f,
                                maxLife = 0.55f + random.nextFloat() * 0.25f,
                            )
                        )
                    }
                }

                val waitDuration = if (state.lastOutcome == OutcomeKind.OVERFLOW) 0.95f else 0.76f
                if (phaseTimer >= waitDuration) {
                    if (pendingGameOver) {
                        pendingGameOver = false
                        _uiState.update {
                            it.copy(
                                screen = ScreenState.GAME_OVER,
                                idleTimeSec = newIdleTime,
                                wavePhase = newWavePhase,
                                waveAmplitude = waveAmp,
                                valveOpenProgress = 0f,
                                overflowProgress = overflowProgress,
                                bubbles = bubbles,
                                splashes = splashes,
                                feedback = feedback,
                                screenShake = shake,
                                hitFlashAlpha = flashAlpha,
                            )
                        }
                        return
                    }
                    phase = RoundPhase.EXITING
                    phaseTimer = 0f
                }
            }

            RoundPhase.EXITING -> {
                valveOpen = (valveOpen - dt * 10f).coerceAtLeast(0f)
                slideOffset = (slideOffset - dt * 4.8f).coerceAtLeast(-1.05f)
                if (slideOffset <= -1.0f) {
                    val nextSpec = BottleGenerator.nextBottle(
                        id = nextBottleId++,
                        bottlesFilled = state.bottlesFilled,
                        randomFloat = { random.nextFloat() },
                    )
                    audio.playBottleReady()
                    _uiState.update {
                        it.copy(
                            phase = RoundPhase.ENTERING,
                            currentBottle = nextSpec,
                            waterLevel = 0f,
                            overflowProgress = 0f,
                            bottleSlideOffset = 1.0f,
                            valveOpenProgress = 0f,
                            waveAmplitude = 0f,
                            wavePhase = newWavePhase,
                            idleTimeSec = newIdleTime,
                            screenShake = 0f,
                            hitFlashAlpha = 0f,
                            hitFlashKind = null,
                            lastOutcome = null,
                            bubbles = emptyList(),
                            splashes = emptyList(),
                            feedback = feedback,
                        )
                    }
                    return
                }
            }
        }

        _uiState.update {
            it.copy(
                phase = phase,
                waterLevel = waterLevel,
                overflowProgress = overflowProgress,
                bottleSlideOffset = slideOffset,
                valveOpenProgress = valveOpen,
                waveAmplitude = waveAmp,
                wavePhase = newWavePhase,
                idleTimeSec = newIdleTime,
                screenShake = shake,
                hitFlashAlpha = flashAlpha,
                bubbles = bubbles,
                splashes = splashes,
                feedback = feedback,
            )
        }
    }

    private fun evaluateWaterLevel(isForcedOverflow: Boolean) {
        val state = _uiState.value
        val bottle = state.currentBottle
        val level = state.waterLevel

        val outcome = evaluateOutcome(level, bottle, isForcedOverflow)
        phaseTimer = 0f

        val newSplashes = state.splashes.toMutableList()
        var newScore = state.score
        var newHighScore = state.highScore
        var isNewBest = state.isNewBest
        var newLives = state.lives
        var newFilled = state.bottlesFilled
        var newCombo = state.combo
        var newMaxCombo = state.maxCombo
        var pointsAwarded = 0
        var shake = 0f

        when (outcome) {
            OutcomeKind.PERFECT -> {
                newCombo += 1
                if (newCombo > newMaxCombo) newMaxCombo = newCombo
                pointsAwarded = 150 + (newCombo - 1) * 50
                newScore += pointsAwarded
                newFilled += 1
                audio.playPerfect(newCombo)
                _hapticEvent.value = HapticCue.PERFECT
                spawnBurst(newSplashes, level, PerfectGold, PerfectGoldBright, count = 20)
            }

            OutcomeKind.GREAT -> {
                newCombo = 0
                pointsAwarded = 120
                newScore += pointsAwarded
                newFilled += 1
                audio.playGood(1)
                _hapticEvent.value = HapticCue.GOOD
                spawnBurst(newSplashes, level, TargetGreenBright, WaterLight, count = 12)
            }

            OutcomeKind.GOOD -> {
                newCombo = 0
                pointsAwarded = 100
                newScore += pointsAwarded
                newFilled += 1
                audio.playGood(0)
                _hapticEvent.value = HapticCue.GOOD
                spawnBurst(newSplashes, level, TargetGreenBright, WaterLight, count = 10)
            }

            OutcomeKind.TOO_LOW, OutcomeKind.TOO_HIGH, OutcomeKind.OVERFLOW -> {
                newCombo = 0
                newLives = (newLives - 1).coerceAtLeast(0)
                shake = if (outcome == OutcomeKind.OVERFLOW) 1.0f else 0.7f
                audio.playFail(isOverflow = outcome == OutcomeKind.OVERFLOW)
                _hapticEvent.value = HapticCue.FAIL
                if (outcome == OutcomeKind.OVERFLOW) {
                    spawnBurst(newSplashes, 1.0f, WaterLight, ErrorCoral, count = 22)
                }
            }
        }

        if (newScore > newHighScore) {
            newHighScore = newScore
            isNewBest = true
            prefs.setHighScore(newHighScore)
        }

        pendingGameOver = (newLives == 0)

        _uiState.update {
            it.copy(
                phase = RoundPhase.RESOLVING,
                score = newScore,
                highScore = newHighScore,
                isNewBest = isNewBest,
                lives = newLives,
                bottlesFilled = newFilled,
                level = (newFilled / 4) + 1,
                combo = newCombo,
                maxCombo = newMaxCombo,
                screenShake = shake,
                hitFlashKind = outcome,
                hitFlashAlpha = 0.85f,
                lastOutcome = outcome,
                splashes = newSplashes,
                feedback = FeedbackPopup(
                    id = nextPopupId++,
                    outcome = outcome,
                    pointsAwarded = pointsAwarded,
                    comboCount = newCombo,
                ),
            )
        }
    }

    private fun spawnBurst(
        target: MutableList<SplashParticle>,
        yLevel: Float,
        colorA: Color,
        colorB: Color,
        count: Int,
    ) {
        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * 6.28318f + (random.nextFloat() - 0.5f) * 0.25f
            val speed = 0.55f + random.nextFloat() * 0.85f
            target.add(
                SplashParticle(
                    x = cos(angle) * 0.14f,
                    y = yLevel.coerceIn(0.05f, 1.02f),
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed * 0.55f + 0.32f,
                    radiusFactor = 0.055f + random.nextFloat() * 0.05f,
                    alpha = 1f,
                    color = if (i % 2 == 0) colorA else colorB,
                    life = 0f,
                    maxLife = 0.55f + random.nextFloat() * 0.30f,
                )
            )
        }
    }

    private fun advanceBubbles(
        list: List<BubbleParticle>,
        waterLevel: Float,
        dt: Float,
    ): List<BubbleParticle> {
        if (list.isEmpty()) return list
        return list.mapNotNull { b ->
            val nextY = b.yRatio + b.speed * dt
            if (nextY >= waterLevel - 0.015f) null
            else b.copy(yRatio = nextY, wobblePhase = b.wobblePhase + dt * 6f)
        }
    }

    private fun advanceSplashes(list: List<SplashParticle>, dt: Float): List<SplashParticle> {
        if (list.isEmpty()) return list
        return list.mapNotNull { p ->
            val life = p.life + dt
            if (life >= p.maxLife) return@mapNotNull null
            p.copy(
                x = p.x + p.vx * dt,
                y = p.y + p.vy * dt,
                vy = p.vy - 1.85f * dt,
                alpha = (1f - life / p.maxLife).coerceIn(0f, 1f),
                life = life,
            )
        }
    }

    private fun advanceFeedback(popup: FeedbackPopup?, dt: Float): FeedbackPopup? {
        if (popup == null) return null
        val age = popup.ageSec + dt
        return if (age >= popup.durationSec) null else popup.copy(ageSec = age)
    }

    override fun onCleared() {
        audio.release()
        super.onCleared()
    }

    companion object {
        fun evaluateOutcome(
            waterLevel: Float,
            bottle: BottleSpec,
            isForcedOverflow: Boolean,
        ): OutcomeKind {
            if (isForcedOverflow || waterLevel >= 1.0f) return OutcomeKind.OVERFLOW
            if (waterLevel < bottle.targetBottom) return OutcomeKind.TOO_LOW
            if (waterLevel > bottle.targetTop) return OutcomeKind.TOO_HIGH
            val distFromCenter = abs(waterLevel - bottle.targetCenter)
            return when {
                distFromCenter <= bottle.perfectHalfBand -> OutcomeKind.PERFECT
                distFromCenter <= bottle.targetHeight * 0.28f -> OutcomeKind.GREAT
                else -> OutcomeKind.GOOD
            }
        }
    }
}
