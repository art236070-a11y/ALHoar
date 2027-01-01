package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.FeedbackPopup
import com.example.game.GameUiState
import com.example.game.OutcomeKind
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HeartCoral
import com.example.ui.theme.HeartEmpty
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.OceanPrimary
import com.example.ui.theme.PerfectGold
import com.example.ui.theme.TargetGreen
import com.example.ui.theme.TargetGreenDeep

@Composable
fun SoundToggleButton(
    isMuted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val desc = stringResource(if (isMuted) R.string.cd_sound_off else R.string.cd_sound_on)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.88f),
        border = BorderStroke(1.5.dp, Color.White),
        shadowElevation = 4.dp,
    ) {
        IconButton(
            onClick = onToggle,
            modifier = Modifier.testTag("sound_toggle_button"),
        ) {
            Icon(
                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                contentDescription = desc,
                tint = if (isMuted) ErrorCoral else OceanPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun PauseIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.88f),
        border = BorderStroke(1.5.dp, Color.White),
        shadowElevation = 4.dp,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.testTag("pause_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = stringResource(R.string.cd_pause),
                tint = InkPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun LivesRow(
    lives: Int,
    maxLives: Int = GameUiState.MAX_LIVES,
    modifier: Modifier = Modifier,
) {
    val livesDesc = stringResource(R.string.cd_lives_format, lives)
    Surface(
        modifier = modifier.semantics { contentDescription = livesDesc },
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.88f),
        border = BorderStroke(1.5.dp, Color.White),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until maxLives) {
                val alive = i < lives
                val scale by animateFloatAsState(
                    targetValue = if (alive) 1f else 0.78f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f),
                    label = "heart_scale",
                )
                Icon(
                    imageVector = if (alive) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (alive) HeartCoral else HeartEmpty,
                    modifier = Modifier
                        .size(22.dp)
                        .scale(scale),
                )
            }
        }
    }
}

@Composable
fun FeedbackBanner(
    popup: FeedbackPopup,
    modifier: Modifier = Modifier,
) {
    val progress = (popup.ageSec / popup.durationSec).coerceIn(0f, 1f)
    val popScale = when {
        progress < 0.16f -> 0.55f + (progress / 0.16f) * 0.58f
        progress < 0.28f -> 1.13f - ((progress - 0.16f) / 0.12f) * 0.13f
        else -> 1.0f
    }
    val alpha = if (progress > 0.68f) (1f - (progress - 0.68f) / 0.32f).coerceIn(0f, 1f) else 1f

    val (labelRes, bgColor, textColor) = when (popup.outcome) {
        OutcomeKind.PERFECT -> Triple(R.string.feedback_perfect, PerfectGold, InkPrimary)
        OutcomeKind.GREAT -> Triple(R.string.feedback_great, TargetGreen, Color.White)
        OutcomeKind.GOOD -> Triple(R.string.feedback_good, TargetGreenDeep, Color.White)
        OutcomeKind.TOO_LOW -> Triple(R.string.feedback_too_low, ErrorCoral, Color.White)
        OutcomeKind.TOO_HIGH -> Triple(R.string.feedback_too_high, ErrorCoral, Color.White)
        OutcomeKind.OVERFLOW -> Triple(R.string.feedback_overflow, ErrorCoral, Color.White)
    }

    Column(
        modifier = modifier
            .scale(popScale)
            .alpha(alpha),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = bgColor,
            shadowElevation = 8.dp,
            border = BorderStroke(2.dp, Color.White.copy(alpha = 0.9f)),
        ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.headlineMedium,
                color = textColor,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        if (popup.pointsAwarded > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.95f),
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        text = "+${popup.pointsAwarded}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        ),
                        color = OceanPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                }
                if (popup.comboCount >= 2) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PerfectGold,
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            text = stringResource(R.string.label_combo_format, popup.comboCount),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                            ),
                            color = InkPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PauseOverlay(
    isMuted: Boolean,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onMenu: () -> Unit,
    onToggleMute: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B253A).copy(alpha = 0.42f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 340.dp)
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(32.dp),
            color = Color.White.copy(alpha = 0.96f),
            shadowElevation = 16.dp,
            border = BorderStroke(2.dp, Color.White),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.label_paused),
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkPrimary,
                    )
                    SoundToggleButton(isMuted = isMuted, onToggle = onToggleMute)
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("resume_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OceanPrimary),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.action_resume),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("restart_button"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE1F1F9),
                        contentColor = InkPrimary,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.action_play_again),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onMenu,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pause_menu_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_menu),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
