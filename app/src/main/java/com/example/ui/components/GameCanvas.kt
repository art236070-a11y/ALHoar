package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.game.BottleShape
import com.example.game.BottleSpec
import com.example.game.GameUiState
import com.example.game.OutcomeKind
import com.example.game.RoundPhase
import com.example.game.ScreenState
import com.example.ui.theme.CounterEdge
import com.example.ui.theme.CounterTop
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.FaucetHandleAccent
import com.example.ui.theme.FaucetMetalDark
import com.example.ui.theme.FaucetMetalLight
import com.example.ui.theme.FaucetMetalMid
import com.example.ui.theme.PerfectGold
import com.example.ui.theme.PerfectGoldBright
import com.example.ui.theme.SkyBottom
import com.example.ui.theme.SkyMid
import com.example.ui.theme.SkyTop
import com.example.ui.theme.TargetGreen
import com.example.ui.theme.TargetGreenBright
import com.example.ui.theme.TargetGreenDeep
import com.example.ui.theme.WaterLight
import com.example.ui.theme.WaterMid
import com.example.ui.theme.WaterSurfaceHighlight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun GameCanvas(
    state: GameUiState,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val minDim = min(w, h)

        // Subtle impact screen shake
        val shakeMag = state.screenShake * minDim * 0.014f
        val shakeX = if (shakeMag > 0.2f) sin(state.idleTimeSec * 72f) * shakeMag else 0f
        val shakeY = if (shakeMag > 0.2f) cos(state.idleTimeSec * 61f) * shakeMag * 0.5f else 0f

        // 1. Sunlit ceramic studio background
        drawStudioBackground(w, h, state.idleTimeSec)

        // Layout anchors driven strictly by DrawScope dimensions
        val centerX = w * 0.5f + shakeX
        val counterY = h * (if (state.screen == ScreenState.MENU) 0.78f else 0.84f) + shakeY
        val faucetNozzleY = h * (if (state.screen == ScreenState.MENU) 0.29f else 0.22f) + shakeY
        val bottleBaseHeight = (counterY - faucetNozzleY) *
            (if (state.screen == ScreenState.MENU) 0.68f else 0.68f)
        val bottleMaxHalfW = (minDim * 0.24f).coerceAtMost(bottleBaseHeight * 0.42f)

        // 2. Counter surface
        drawCounterShelf(w, h, counterY)

        // 3. Determine active bottle & animated preview level on Menu
        val isMenu = state.screen == ScreenState.MENU
        val activeBottle = if (isMenu) {
            BottleSpec(
                id = 0,
                shape = BottleShape.CLASSIC,
                widthScale = 0.96f,
                targetBottom = 0.66f,
                targetTop = 0.82f,
                flowRate = 0.34f,
            )
        } else {
            state.currentBottle
        }

        val displayWaterLevel = if (isMenu) {
            0.52f + sin(state.idleTimeSec * 1.15f) * 0.14f
        } else {
            state.waterLevel
        }
        val displayWaveAmp = if (isMenu) 0.011f else state.waveAmplitude
        val bottleHeight = bottleBaseHeight * activeBottle.shape.heightFactor
        val bottleCenterX = centerX + if (isMenu) 0f else state.bottleSlideOffset * w * 0.88f

        // 4. Pouring water stream (behind bottle rim, inside mouth)
        val pouringNow = !isMenu && state.phase == RoundPhase.POURING
        if (pouringNow) {
            val streamTop = faucetNozzleY
            val streamBottom = (counterY - displayWaterLevel.coerceAtMost(1f) * bottleHeight + bottleHeight * 0.02f)
                .coerceAtLeast(streamTop + 4f)
            drawWaterStream(
                centerX = centerX,
                topY = streamTop,
                bottomY = streamBottom,
                width = (bottleMaxHalfW * 0.18f).coerceIn(10f, 34f),
                time = state.idleTimeSec,
            )
        } else if (isMenu) {
            // Gentle playful falling drop on the main menu
            drawMenuDrip(
                centerX = centerX,
                startY = faucetNozzleY + 2f,
                endY = counterY - displayWaterLevel * bottleHeight,
                time = state.idleTimeSec,
                dropRadius = (bottleMaxHalfW * 0.075f).coerceIn(5f, 12f),
            )
        }

        // 5. Soft bottle shadow on counter
        val shadowWidth = bottleMaxHalfW * activeBottle.shape.displayWidthFactor * activeBottle.widthScale * 1.85f
        drawOval(
            color = Color(0xFF0A4D73).copy(alpha = 0.13f),
            topLeft = Offset(bottleCenterX - shadowWidth * 0.5f, counterY - shadowWidth * 0.055f),
            size = Size(shadowWidth, shadowWidth * 0.14f),
        )

        // 6. Bottle, target zone, animated water, overflow, glass sheen
        drawBottleAssembly(
            bottle = activeBottle,
            centerX = bottleCenterX,
            bottomY = counterY,
            maxHalfWidth = bottleMaxHalfW,
            height = bottleHeight,
            waterLevel = displayWaterLevel,
            overflowProgress = if (isMenu) 0f else state.overflowProgress,
            waveAmplitude = displayWaveAmp,
            wavePhase = state.wavePhase,
            bubbles = if (isMenu) emptyList() else state.bubbles,
            isMenu = isMenu,
            outcomeFlash = if (isMenu) null else state.hitFlashKind,
            outcomeFlashAlpha = if (isMenu) 0f else state.hitFlashAlpha,
            idleTime = state.idleTimeSec,
        )

        // 7. Splash & gold sparkle particles
        if (!isMenu && state.splashes.isNotEmpty()) {
            state.splashes.forEach { p ->
                val px = bottleCenterX + p.x * bottleMaxHalfW
                val py = counterY - p.y * bottleHeight
                drawCircle(
                    color = p.color.copy(alpha = p.alpha),
                    radius = (bottleMaxHalfW * p.radiusFactor).coerceAtLeast(3f),
                    center = Offset(px, py),
                )
            }
        }

        // 8. Brushed chrome faucet at top center
        drawFaucet(
            centerX = centerX,
            nozzleY = faucetNozzleY,
            scale = (minDim / 420f).coerceIn(0.75f, 1.45f),
            valveOpen = if (isMenu) 0.12f else state.valveOpenProgress,
            pouring = pouringNow,
        )

        // 9. Brief subtle screen tint flash on perfect or miss
        if (!isMenu && state.hitFlashAlpha > 0.01f && state.hitFlashKind != null) {
            val flashColor = when (state.hitFlashKind) {
                OutcomeKind.PERFECT -> PerfectGold
                OutcomeKind.GREAT, OutcomeKind.GOOD -> TargetGreenBright
                OutcomeKind.TOO_LOW, OutcomeKind.TOO_HIGH, OutcomeKind.OVERFLOW -> ErrorCoral
            }
            drawRect(
                color = flashColor.copy(alpha = state.hitFlashAlpha * 0.10f),
                size = Size(w, h),
            )
        }
    }
}

private fun DrawScope.drawStudioBackground(w: Float, h: Float, time: Float) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(SkyTop, SkyMid, SkyBottom),
            startY = 0f,
            endY = h,
        ),
        size = Size(w, h),
    )

    // Soft sunlit glow behind the bottle area
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.72f), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.48f),
            radius = min(w, h) * 0.58f,
        ),
        radius = min(w, h) * 0.58f,
        center = Offset(w * 0.5f, h * 0.48f),
    )

    // Subtle floating ambient bubbles in the studio backdrop
    val drift = sin(time * 0.45f) * 14f
    val specs = listOf(
        Triple(0.14f, 0.24f, 0.08f),
        Triple(0.86f, 0.30f, 0.11f),
        Triple(0.18f, 0.62f, 0.06f),
        Triple(0.84f, 0.66f, 0.09f),
        Triple(0.50f, 0.14f, 0.05f),
    )
    val base = min(w, h)
    specs.forEachIndexed { idx, (fx, fy, fr) ->
        val offset = if (idx % 2 == 0) drift else -drift * 0.7f
        drawCircle(
            color = Color.White.copy(alpha = 0.32f),
            radius = base * fr,
            center = Offset(w * fx, h * fy + offset),
        )
    }
}

private fun DrawScope.drawCounterShelf(w: Float, h: Float, counterY: Float) {
    // Shelf top surface
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(CounterTop, Color(0xFFEAF5FA)),
            startY = counterY - 4f,
            endY = h,
        ),
        topLeft = Offset(0f, counterY - 4f),
        size = Size(w, h - counterY + 4f),
    )
    // Crisp bevel edge
    drawLine(
        color = CounterEdge,
        start = Offset(0f, counterY),
        end = Offset(w, counterY),
        strokeWidth = 4f,
    )
    // Soft highlight strip
    drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(0f, counterY + 5f),
        end = Offset(w, counterY + 5f),
        strokeWidth = 3f,
    )
}

private fun DrawScope.drawFaucet(
    centerX: Float,
    nozzleY: Float,
    scale: Float,
    valveOpen: Float,
    pouring: Boolean,
) {
    val pipeW = 30f * scale
    val stemH = 92f * scale
    val spoutW = 36f * scale
    val spoutLipH = 11f * scale
    val bodyTopY = nozzleY - stemH

    // Pipe extending cleanly from the top edge
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(FaucetMetalDark, FaucetMetalLight, FaucetMetalMid, FaucetMetalDark),
            startX = centerX - pipeW * 0.5f,
            endX = centerX + pipeW * 0.5f,
        ),
        topLeft = Offset(centerX - pipeW * 0.5f, 0f),
        size = Size(pipeW, bodyTopY + 18f * scale),
    )

    // Faucet valve housing block
    val housingW = 68f * scale
    val housingH = 44f * scale
    val housingTop = nozzleY - housingH - 22f * scale
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(FaucetMetalLight, FaucetMetalMid, FaucetMetalDark),
            startY = housingTop,
            endY = housingTop + housingH,
        ),
        topLeft = Offset(centerX - housingW * 0.5f, housingTop),
        size = Size(housingW, housingH),
        cornerRadius = CornerRadius(14f * scale, 14f * scale),
    )

    // Rotating handle bar on front of housing
    val angleDeg = -28f + valveOpen * 56f
    rotate(degrees = angleDeg, pivot = Offset(centerX, housingTop + housingH * 0.5f)) {
        val barW = 54f * scale
        val barH = 14f * scale
        drawRoundRect(
            color = if (pouring) WaterLight else FaucetHandleAccent,
            topLeft = Offset(centerX - barW * 0.5f, housingTop + housingH * 0.5f - barH * 0.5f),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barH * 0.5f, barH * 0.5f),
        )
        // Center pivot cap
        drawCircle(
            color = Color.White,
            radius = 9f * scale,
            center = Offset(centerX, housingTop + housingH * 0.5f),
        )
        drawCircle(
            color = FaucetMetalDark,
            radius = 4f * scale,
            center = Offset(centerX, housingTop + housingH * 0.5f),
        )
    }

    // Nozzle neck
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(FaucetMetalDark, FaucetMetalLight, FaucetMetalMid, FaucetMetalDark),
            startX = centerX - spoutW * 0.42f,
            endX = centerX + spoutW * 0.42f,
        ),
        topLeft = Offset(centerX - spoutW * 0.42f, housingTop + housingH - 2f),
        size = Size(spoutW * 0.84f, nozzleY - (housingTop + housingH) - spoutLipH + 4f),
    )

    // Flared nozzle lip
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(FaucetMetalDark, FaucetMetalLight, FaucetMetalMid, FaucetMetalDark),
            startX = centerX - spoutW * 0.56f,
            endX = centerX + spoutW * 0.56f,
        ),
        topLeft = Offset(centerX - spoutW * 0.56f, nozzleY - spoutLipH),
        size = Size(spoutW * 1.12f, spoutLipH),
        cornerRadius = CornerRadius(5f * scale, 5f * scale),
    )

    // Subtle gleaming drop peeking under spout when idle
    if (!pouring) {
        drawCircle(
            color = WaterLight.copy(alpha = 0.72f),
            radius = 4.2f * scale,
            center = Offset(centerX, nozzleY + 3f * scale),
        )
    }
}

private fun DrawScope.drawWaterStream(
    centerX: Float,
    topY: Float,
    bottomY: Float,
    width: Float,
    time: Float,
) {
    val h = (bottomY - topY).coerceAtLeast(1f)
    val wobble = sin(time * 28f) * width * 0.08f

    val outerPath = Path().apply {
        moveTo(centerX - width * 0.52f, topY)
        quadraticTo(centerX - width * 0.34f + wobble, topY + h * 0.5f, centerX - width * 0.28f, bottomY)
        lineTo(centerX + width * 0.28f, bottomY)
        quadraticTo(centerX + width * 0.34f + wobble, topY + h * 0.5f, centerX + width * 0.52f, topY)
        close()
    }
    drawPath(
        path = outerPath,
        brush = Brush.verticalGradient(
            colors = listOf(WaterLight, WaterMid, WaterLight),
            startY = topY,
            endY = bottomY,
        ),
    )

    // Bright shimmering inner stream core
    drawLine(
        color = WaterSurfaceHighlight.copy(alpha = 0.85f),
        start = Offset(centerX - width * 0.12f, topY + 2f),
        end = Offset(centerX - width * 0.06f + wobble * 0.5f, bottomY),
        strokeWidth = (width * 0.26f).coerceAtLeast(3f),
        cap = StrokeCap.Round,
    )

    // Impact splash foam ring on water surface
    drawOval(
        color = Color.White.copy(alpha = 0.78f),
        topLeft = Offset(centerX - width * 1.15f, bottomY - width * 0.36f),
        size = Size(width * 2.3f, width * 0.65f),
    )
}

private fun DrawScope.drawMenuDrip(
    centerX: Float,
    startY: Float,
    endY: Float,
    time: Float,
    dropRadius: Float,
) {
    val cycle = (time * 0.72f) % 1.0f
    if (cycle < 0.78f) {
        val t = (cycle / 0.78f)
        val eased = t * t
        val dy = startY + (endY - startY) * eased
        val dropPath = Path().apply {
            moveTo(centerX, dy - dropRadius * 2.1f)
            quadraticTo(centerX + dropRadius * 1.1f, dy - dropRadius * 0.3f, centerX, dy + dropRadius * 0.8f)
            quadraticTo(centerX - dropRadius * 1.1f, dy - dropRadius * 0.3f, centerX, dy - dropRadius * 2.1f)
            close()
        }
        drawPath(path = dropPath, color = WaterLight)
        drawCircle(
            color = Color.White.copy(alpha = 0.8f),
            radius = dropRadius * 0.28f,
            center = Offset(centerX - dropRadius * 0.28f, dy - dropRadius * 0.2f),
        )
    } else {
        // Gentle ripple ring where droplet landed
        val rt = (cycle - 0.78f) / 0.22f
        val rw = dropRadius * (2.2f + rt * 4.5f)
        drawOval(
            color = Color.White.copy(alpha = (1f - rt) * 0.72f),
            topLeft = Offset(centerX - rw * 0.5f, endY - rw * 0.12f),
            size = Size(rw, rw * 0.24f),
            style = Stroke(width = 3f),
        )
    }
}

private fun DrawScope.drawBottleAssembly(
    bottle: BottleSpec,
    centerX: Float,
    bottomY: Float,
    maxHalfWidth: Float,
    height: Float,
    waterLevel: Float,
    overflowProgress: Float,
    waveAmplitude: Float,
    wavePhase: Float,
    bubbles: List<com.example.game.BubbleParticle>,
    isMenu: Boolean,
    outcomeFlash: OutcomeKind?,
    outcomeFlashAlpha: Float,
    idleTime: Float,
) {
    val contour = bottle.shape.buildContourPath(
        centerX = centerX,
        bottomY = bottomY,
        maxHalfWidth = maxHalfWidth,
        height = height,
        widthScale = bottle.widthScale,
    )
    val effectiveMaxHalf = maxHalfWidth * bottle.shape.displayWidthFactor * bottle.widthScale
    val rimHalf = bottle.shape.halfWidthRatio(1f) * effectiveMaxHalf

    // Overflow water cascading down the outer glass walls
    if (overflowProgress > 0.01f) {
        val spillLen = height * (0.28f + overflowProgress * 0.72f)
        val spillW = (effectiveMaxHalf * 0.16f).coerceIn(8f, 22f)
        for (side in listOf(-1f, 1f)) {
            val sx = centerX + side * (rimHalf + spillW * 0.18f)
            val topY = bottomY - height + 2f
            val spillPath = Path().apply {
                moveTo(centerX + side * (rimHalf * 0.85f), topY)
                quadraticTo(
                    sx + side * spillW * 0.9f,
                    topY + spillLen * 0.22f,
                    sx + side * spillW * 0.35f,
                    (topY + spillLen).coerceAtMost(bottomY + 4f),
                )
                lineTo(sx - side * spillW * 0.4f, (topY + spillLen * 0.96f).coerceAtMost(bottomY + 4f))
                quadraticTo(
                    sx + side * spillW * 0.1f,
                    topY + spillLen * 0.28f,
                    centerX + side * (rimHalf * 0.7f),
                    topY + 6f,
                )
                close()
            }
            drawPath(
                path = spillPath,
                color = WaterLight.copy(alpha = (1f - overflowProgress * 0.35f).coerceIn(0.45f, 0.92f)),
            )
        }
        // Small puddle forming on the counter
        val puddleW = effectiveMaxHalf * (1.2f + overflowProgress * 1.45f)
        drawOval(
            color = WaterMid.copy(alpha = 0.55f),
            topLeft = Offset(centerX - puddleW * 0.5f, bottomY - 3f),
            size = Size(puddleW, 18f),
        )
    }

    // Translucent glass cavity fill
    drawPath(
        path = contour,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.68f),
                bottle.shape.tintColor.copy(alpha = 0.44f),
                Color.White.copy(alpha = 0.58f),
            ),
            startX = centerX - effectiveMaxHalf,
            endX = centerX + effectiveMaxHalf,
        ),
    )

    // Clipped interior contents: water, target band background, bubbles
    clipPath(contour) {
        // Soft tinted green band inside glass behind water
        val targetTopY = bottomY - bottle.targetTop * height
        val targetBottomY = bottomY - bottle.targetBottom * height
        val bandHighlight = if (outcomeFlashAlpha > 0.1f && (outcomeFlash == OutcomeKind.PERFECT || outcomeFlash == OutcomeKind.GREAT || outcomeFlash == OutcomeKind.GOOD)) {
            TargetGreenBright.copy(alpha = 0.52f)
        } else {
            TargetGreen.copy(alpha = 0.22f)
        }
        drawRect(
            color = bandHighlight,
            topLeft = Offset(centerX - effectiveMaxHalf, targetTopY),
            size = Size(effectiveMaxHalf * 2f, targetBottomY - targetTopY),
        )

        // Animated water body with dual sine-wave surface
        if (waterLevel > 0.002f) {
            val waterY = bottomY - waterLevel.coerceAtMost(1.02f) * height
            val ampPx = waveAmplitude * height
            val leftEdge = centerX - effectiveMaxHalf - 8f
            val rightEdge = centerX + effectiveMaxHalf + 8f
            val waveSteps = 28

            val waterPath = Path().apply {
                moveTo(leftEdge, bottomY + height * 0.06f)
                lineTo(leftEdge, waterY)
                for (i in 0..waveSteps) {
                    val t = i.toFloat() / waveSteps
                    val px = leftEdge + (rightEdge - leftEdge) * t
                    val w1 = sin(t * PI.toFloat() * 2.4f + wavePhase) * ampPx
                    val w2 = cos(t * PI.toFloat() * 4.2f - wavePhase * 1.4f) * ampPx * 0.42f
                    lineTo(px, waterY + w1 + w2)
                }
                lineTo(rightEdge, bottomY + height * 0.06f)
                close()
            }

            drawPath(
                path = waterPath,
                brush = Brush.verticalGradient(
                    colors = listOf(bottle.shape.waterTintTop, bottle.shape.waterTintBottom),
                    startY = waterY - ampPx,
                    endY = bottomY,
                ),
            )

            // Luminous surface meniscus wave line
            val surfacePath = Path().apply {
                for (i in 0..waveSteps) {
                    val t = i.toFloat() / waveSteps
                    val px = leftEdge + (rightEdge - leftEdge) * t
                    val w1 = sin(t * PI.toFloat() * 2.4f + wavePhase) * ampPx
                    val w2 = cos(t * PI.toFloat() * 4.2f - wavePhase * 1.4f) * ampPx * 0.42f
                    if (i == 0) moveTo(px, waterY + w1 + w2) else lineTo(px, waterY + w1 + w2)
                }
            }
            drawPath(
                path = surfacePath,
                color = WaterSurfaceHighlight.copy(alpha = 0.90f),
                style = Stroke(width = 5f, cap = StrokeCap.Round),
            )

            // Rising micro-bubbles inside water
            bubbles.forEach { b ->
                val hwAtY = bottle.shape.halfWidthRatio(b.yRatio) * effectiveMaxHalf
                val bx = centerX + b.xOffset * hwAtY + sin(b.wobblePhase) * 4f
                val by = bottomY - b.yRatio * height
                val br = (effectiveMaxHalf * b.radiusFactor).coerceAtLeast(2.5f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.56f),
                    radius = br,
                    center = Offset(bx, by),
                )
            }
        }

        // Specular vertical gloss strip along left side of glass
        drawRoundRect(
            color = Color.White.copy(alpha = 0.48f),
            topLeft = Offset(centerX - effectiveMaxHalf * 0.64f, bottomY - height * 0.86f),
            size = Size(effectiveMaxHalf * 0.14f, height * 0.66f),
            cornerRadius = CornerRadius(12f, 12f),
        )
    }

    // Crisp outer glass border
    drawPath(
        path = contour,
        color = Color(0xFF0A4D73).copy(alpha = 0.72f),
        style = Stroke(
            width = (maxHalfWidth * 0.055f).coerceIn(5f, 9f),
            join = StrokeJoin.Round,
            cap = StrokeCap.Round,
        ),
    )

    // White inner glass highlight border for polished studio depth
    drawPath(
        path = contour,
        color = Color.White.copy(alpha = 0.72f),
        style = Stroke(
            width = (maxHalfWidth * 0.022f).coerceIn(2f, 3.5f),
            join = StrokeJoin.Round,
            cap = StrokeCap.Round,
        ),
    )

    // Crisp bottle rim collar oval at top
    val rimW = rimHalf * 2.16f
    val rimH = (maxHalfWidth * 0.14f).coerceIn(10f, 18f)
    drawRoundRect(
        color = Color.White.copy(alpha = 0.90f),
        topLeft = Offset(centerX - rimW * 0.5f, bottomY - height - rimH * 0.5f),
        size = Size(rimW, rimH),
        cornerRadius = CornerRadius(rimH * 0.5f, rimH * 0.5f),
    )
    drawRoundRect(
        color = Color(0xFF0A4D73).copy(alpha = 0.76f),
        topLeft = Offset(centerX - rimW * 0.5f, bottomY - height - rimH * 0.5f),
        size = Size(rimW, rimH),
        cornerRadius = CornerRadius(rimH * 0.5f, rimH * 0.5f),
        style = Stroke(width = 4f),
    )

    // Target Green Zone Overlay Lines & Gold PERFECT Center Bullseye
    val targetTopY = bottomY - bottle.targetTop * height
    val targetBottomY = bottomY - bottle.targetBottom * height
    val targetCenterY = bottomY - bottle.targetCenter * height
    val leftTopX = centerX - bottle.shape.halfWidthRatio(bottle.targetTop) * effectiveMaxHalf
    val rightTopX = centerX + bottle.shape.halfWidthRatio(bottle.targetTop) * effectiveMaxHalf
    val leftBotX = centerX - bottle.shape.halfWidthRatio(bottle.targetBottom) * effectiveMaxHalf
    val rightBotX = centerX + bottle.shape.halfWidthRatio(bottle.targetBottom) * effectiveMaxHalf
    val leftCtrX = centerX - bottle.shape.halfWidthRatio(bottle.targetCenter) * effectiveMaxHalf
    val rightCtrX = centerX + bottle.shape.halfWidthRatio(bottle.targetCenter) * effectiveMaxHalf

    val bracketPad = maxHalfWidth * 0.14f
    val zoneHighlightColor = if (outcomeFlashAlpha > 0.1f &&
        (outcomeFlash == OutcomeKind.PERFECT || outcomeFlash == OutcomeKind.GREAT || outcomeFlash == OutcomeKind.GOOD)
    ) {
        PerfectGoldBright
    } else {
        TargetGreen
    }

    // Green dashed boundary lines across bottle
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    drawLine(
        color = TargetGreenDeep,
        start = Offset(leftTopX - 6f, targetTopY),
        end = Offset(rightTopX + 6f, targetTopY),
        strokeWidth = 4.5f,
        pathEffect = dash,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = TargetGreenDeep,
        start = Offset(leftBotX - 6f, targetBottomY),
        end = Offset(rightBotX + 6f, targetBottomY),
        strokeWidth = 4.5f,
        pathEffect = dash,
        cap = StrokeCap.Round,
    )

    // Side emerald indicator brackets so target band pops cleanly from afar
    val bracketOffset = maxOf(effectiveMaxHalf, bottle.shape.halfWidthRatio(bottle.targetCenter) * effectiveMaxHalf) + bracketPad
    val bracketW = 10f
    for (side in listOf(-1f, 1f)) {
        val bx = centerX + side * bracketOffset
        drawLine(
            color = zoneHighlightColor,
            start = Offset(bx, targetTopY),
            end = Offset(bx, targetBottomY),
            strokeWidth = 7f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = zoneHighlightColor,
            start = Offset(bx, targetTopY),
            end = Offset(bx - side * bracketW, targetTopY),
            strokeWidth = 6f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = zoneHighlightColor,
            start = Offset(bx, targetBottomY),
            end = Offset(bx - side * bracketW, targetBottomY),
            strokeWidth = 6f,
            cap = StrokeCap.Round,
        )
    }

    // Golden PERFECT center line & diamond pips
    val pulse = if (!isMenu) 1f + sin(idleTime * 5f) * 0.14f else 1f
    val pipSize = 7.5f * pulse
    drawLine(
        color = PerfectGold,
        start = Offset(leftCtrX - 4f, targetCenterY),
        end = Offset(rightCtrX + 4f, targetCenterY),
        strokeWidth = 4.2f,
        cap = StrokeCap.Round,
    )
    for (side in listOf(-1f, 1f)) {
        val px = centerX + side * (bracketOffset + 12f)
        val diamond = Path().apply {
            moveTo(px, targetCenterY - pipSize)
            lineTo(px + pipSize, targetCenterY)
            lineTo(px, targetCenterY + pipSize)
            lineTo(px - pipSize, targetCenterY)
            close()
        }
        drawPath(path = diamond, color = PerfectGold)
        drawPath(path = diamond, color = Color.White, style = Stroke(width = 2f))
    }

    // Subtle green-lit border around target zone glass when water enters zone!
    if (!isMenu && waterLevel in bottle.targetBottom..bottle.targetTop) {
        val highlightRect = RoundRect(
            rect = Rect(
                left = centerX - bracketOffset - 4f,
                top = targetTopY - 3f,
                right = centerX + bracketOffset + 4f,
                bottom = targetBottomY + 3f,
            ),
            cornerRadius = CornerRadius(12f, 12f),
        )
        val glowPath = Path().apply { addRoundRect(highlightRect) }
        drawPath(
            path = glowPath,
            color = TargetGreenBright.copy(alpha = 0.72f),
            style = Stroke(width = 4.5f),
        )
    }
}
