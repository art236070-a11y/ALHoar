package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.GameUiState
import com.example.game.GameViewModel
import com.example.game.RoundPhase
import com.example.game.ScreenState
import com.example.ui.components.FeedbackBanner
import com.example.ui.components.GameCanvas
import com.example.ui.components.LivesRow
import com.example.ui.components.PauseIconButton
import com.example.ui.components.PauseOverlay
import com.example.ui.components.SoundToggleButton
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OceanPrimary
import com.example.ui.theme.OceanPrimaryDark
import com.example.ui.theme.PerfectGold
import com.example.ui.theme.TargetGreen
import com.example.ui.theme.TargetGreenDeep

@Composable
fun WaterFillApp(viewModel: GameViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hapticEvent by viewModel.hapticEvent.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    // Single smooth frame-rate-independent game loop
    LaunchedEffect(Unit) {
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs != 0L) {
                    val dt = (frameNs - lastFrameNs) / 1_000_000_000f
                    viewModel.onFrame(dt)
                }
                lastFrameNs = frameNs
            }
        }
    }

    // Play crisp tactile haptics on game cues (zero extra permissions)
    LaunchedEffect(hapticEvent) {
        when (hapticEvent) {
            GameViewModel.HapticCue.START_POUR ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            GameViewModel.HapticCue.GOOD ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            GameViewModel.HapticCue.PERFECT ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            GameViewModel.HapticCue.FAIL ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            null -> Unit
        }
        if (hapticEvent != null) viewModel.consumeHaptic()
    }

    // Safe back navigation handling between screens
    BackHandler(enabled = state.screen != ScreenState.MENU) {
        when {
            state.screen == ScreenState.PLAYING && !state.isPaused -> viewModel.togglePause()
            state.screen == ScreenState.PLAYING && state.isPaused -> viewModel.returnToMenu()
            state.screen == ScreenState.GAME_OVER -> viewModel.returnToMenu()
        }
    }

    val canvasDesc = stringResource(R.string.cd_game_canvas)

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed live animated faucet & bottle scene
        GameCanvas(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (state.screen == ScreenState.PLAYING && !state.isPaused) {
                        Modifier
                            .semantics { contentDescription = canvasDesc }
                            .testTag("game_touch_surface")
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    viewModel.onPressDown()
                                    waitForUpOrCancellation()
                                    viewModel.onPressUp()
                                }
                            }
                    } else {
                        Modifier
                    }
                ),
        )

        // Foreground UI overlays with safe drawing insets
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            AnimatedContent(
                targetState = state.screen,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240)))
                        .togetherWith(fadeOut(tween(180)))
                },
                label = "screen_transition",
            ) { screen ->
                when (screen) {
                    ScreenState.MENU -> MainMenuOverlay(
                        highScore = state.highScore,
                        isMuted = state.isMuted,
                        onPlay = viewModel::startGame,
                        onToggleMute = viewModel::toggleMute,
                    )

                    ScreenState.PLAYING -> GameplayHud(
                        state = state,
                        onPause = viewModel::togglePause,
                        onToggleMute = viewModel::toggleMute,
                    )

                    ScreenState.GAME_OVER -> GameOverOverlay(
                        state = state,
                        onPlayAgain = viewModel::startGame,
                        onMenu = viewModel::returnToMenu,
                    )
                }
            }

            if (state.screen == ScreenState.PLAYING && state.isPaused) {
                PauseOverlay(
                    isMuted = state.isMuted,
                    onResume = viewModel::togglePause,
                    onRestart = viewModel::startGame,
                    onMenu = viewModel::returnToMenu,
                    onToggleMute = viewModel::toggleMute,
                )
            }
        }
    }
}

@Composable
private fun MainMenuOverlay(
    highScore: Int,
    isMuted: Boolean,
    onPlay: () -> Unit,
    onToggleMute: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "play_pulse")
    val buttonScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        // Top row: High score pill & Sound mute toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.90f),
                border = BorderStroke(1.5.dp, Color.White),
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("menu_high_score_badge"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = PerfectGold,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "${stringResource(R.string.label_best)}  $highScore",
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                    )
                }
            }

            SoundToggleButton(isMuted = isMuted, onToggle = onToggleMute)
        }

        // Bold title perched cleanly above the faucet spout
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.title_water),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 54.sp,
                    letterSpacing = 1.sp,
                ),
                color = OceanPrimaryDark,
                textAlign = TextAlign.Center,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = TargetGreen,
                shadowElevation = 6.dp,
                border = BorderStroke(2.dp, Color.White),
            ) {
                Text(
                    text = stringResource(R.string.title_fill_master),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp),
                )
            }
        }

        // Bottom CTA area resting over the sunlit ceramic counter
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = onPlay,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .scale(buttonScale)
                    .testTag("play_button"),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OceanPrimary,
                    contentColor = Color.White,
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 8.dp,
                    pressedElevation = 2.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.action_play),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 26.sp,
                        letterSpacing = 1.5.sp,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.subtitle_tagline),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = InkSecondary,
            )
        }
    }
}

@Composable
private fun GameplayHud(
    state: GameUiState,
    onPause: () -> Unit,
    onToggleMute: () -> Unit,
) {
    val scorePop by animateFloatAsState(
        targetValue = if (state.phase == RoundPhase.RESOLVING && state.hitFlashKind in listOf(
                com.example.game.OutcomeKind.PERFECT,
                com.example.game.OutcomeKind.GREAT,
                com.example.game.OutcomeKind.GOOD,
            )
        ) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "score_pop",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Minimal top HUD bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            // Left: Lives & Level chip
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LivesRow(lives = state.lives)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, Color.White),
                ) {
                    Text(
                        text = stringResource(R.string.label_level_format, state.level),
                        style = MaterialTheme.typography.labelMedium,
                        color = OceanPrimaryDark,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            // Center: Score counter & active combo badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 2.dp),
            ) {
                Text(
                    text = state.score.toString(),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp),
                    color = InkPrimary,
                    modifier = Modifier
                        .scale(scorePop)
                        .testTag("score_text"),
                )
                AnimatedVisibility(visible = state.combo >= 1) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PerfectGold,
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            text = "PERFECT ${stringResource(R.string.label_combo_format, state.combo)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            // Right: Mute + Pause controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SoundToggleButton(isMuted = state.isMuted, onToggle = onToggleMute)
                PauseIconButton(onClick = onPause)
            }
        }

        // Animated floating feedback banner (PERFECT!, GOOD!, TOO LOW!, OVERFLOW!)
        state.feedback?.let { popup ->
            FeedbackBanner(
                popup = popup,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 140.dp),
            )
        }

        // Subtle diegetic instruction pill on the counter until first pour starts
        AnimatedVisibility(
            visible = !state.hasStartedPouringOnce && state.phase == RoundPhase.READY,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        ) {
            val hintPulse = rememberInfiniteTransition(label = "hint_pulse")
            val scale by hintPulse.animateFloat(
                initialValue = 0.96f,
                targetValue = 1.04f,
                animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                label = "hint_scale",
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = OceanPrimary.copy(alpha = 0.92f),
                shadowElevation = 6.dp,
                modifier = Modifier.scale(scale),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.hint_hold_to_pour),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                        color = Color.White,
                    )
                }
            }
        }

        // Brief green target tip while pouring on bottle #1
        AnimatedVisibility(
            visible = state.bottlesFilled == 0 && state.phase == RoundPhase.POURING,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = TargetGreenDeep.copy(alpha = 0.92f),
                shadowElevation = 4.dp,
            ) {
                Text(
                    text = stringResource(R.string.hint_release_in_green),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    state: GameUiState,
    onPlayAgain: () -> Unit,
    onMenu: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B253A).copy(alpha = 0.42f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp),
            shape = RoundedCornerShape(32.dp),
            color = Color.White.copy(alpha = 0.96f),
            border = BorderStroke(2.dp, Color.White),
            shadowElevation = 18.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.label_game_over),
                    style = MaterialTheme.typography.displaySmall,
                    color = InkPrimary,
                )

                if (state.isNewBest) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PerfectGold,
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = InkPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.label_new_best),
                                style = MaterialTheme.typography.labelMedium,
                                color = InkPrimary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = stringResource(R.string.label_score),
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary,
                )
                Text(
                    text = state.score.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 58.sp),
                    color = OceanPrimary,
                    modifier = Modifier.testTag("final_score_text"),
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Compact stat row: Best | Bottles | Max Combo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(
                        label = stringResource(R.string.label_best),
                        value = state.highScore.toString(),
                        accent = PerfectGold,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.label_bottles),
                        value = state.bottlesFilled.toString(),
                        accent = TargetGreen,
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = stringResource(R.string.label_max_combo),
                        value = stringResource(R.string.label_combo_format, state.maxCombo),
                        accent = OceanPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onPlayAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("play_again_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OceanPrimary),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.action_play_again),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onMenu,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("game_over_menu_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_menu),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF1F8FC),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = InkSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
