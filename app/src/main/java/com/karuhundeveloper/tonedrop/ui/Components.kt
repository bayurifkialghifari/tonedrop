package com.karuhundeveloper.tonedrop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.ui.theme.ToneTheme
import kotlin.math.roundToInt

/**
 * The ToneDrop mark: a clean rounded badge holding a minimal speaker-wave droplet motif.
 * Subtle radial tint appears only when the modem is actively listening or transmitting.
 */
@Composable
fun ToneDropMark(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = ToneTheme.palette
    val innerColor = Color(0xFFFFFBF6)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        if (active) {
            val center = Offset(w * 0.5f, h * 0.5f)
            val radius = w * 0.64f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = 0.18f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        // Rounded squircle tile matching the calm hardware aesthetic.
        drawRoundRect(
            color = palette.accent,
            topLeft = Offset(w * 0.10f, h * 0.10f),
            size = Size(w * 0.80f, h * 0.80f),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
        )

        // Five balanced geometric acoustic wave bars inside the badge.
        val barWidths = w * 0.068f
        val barHeights = floatArrayOf(0.16f, 0.34f, 0.48f, 0.34f, 0.16f)
        val totalSpan = w * 0.54f
        val startX = (w - totalSpan) / 2f
        val step = totalSpan / (barHeights.size - 1)

        for (i in barHeights.indices) {
            val bh = h * barHeights[i]
            val cx = startX + i * step
            drawRoundRect(
                color = innerColor,
                topLeft = Offset(cx - barWidths / 2f, (h - bh) / 2f),
                size = Size(barWidths, bh),
                cornerRadius = CornerRadius(barWidths / 2f, barWidths / 2f),
            )
        }
    }
}

/**
 * Primary pill toggle mirroring TeddyGuard's tactile switch.
 * Turns the acoustic microphone receiver ON/OFF, or displays real progress while transmitting.
 */
@Composable
fun ListenToggle(
    checked: Boolean,
    enabled: Boolean,
    transmitting: Boolean,
    progress: Float,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = ToneTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        label = "toggleScale",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked || transmitting) palette.accent else palette.trackOff,
        animationSpec = tween(200),
        label = "trackColor",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked || transmitting) 112.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "knobOffset",
    )

    Box(
        modifier = modifier
            .size(width = 208.dp, height = 96.dp)
            .scale(scale)
            .clip(RoundedCornerShape(48.dp))
            .background(trackColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = onCheckedChange,
            )
            .padding(8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.roundToPx(), 0) }
                .size(80.dp)
                .shadow(if (checked || transmitting) 8.dp else 4.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (transmitting) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(34.dp),
                    strokeWidth = 3.dp,
                    color = palette.accent,
                    trackColor = palette.trackOff,
                )
            } else {
                Icon(
                    imageVector = if (checked) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = if (checked) palette.accent else palette.muted,
                )
            }
        }
    }
}

/**
 * Compact 2-way sliding segmented control for Sound (1.9–4.0 kHz) vs Quiet (17.25–19.36 kHz).
 * Matches the 208dp width of [ListenToggle] with equal halves and a single sliding thumb.
 */
@Composable
fun ProfileSegmentedPill(
    selected: ModemProfile,
    enabled: Boolean,
    audibleLabel: String,
    ultrasonicLabel: String,
    onSelect: (ModemProfile) -> Unit,
    modifier: Modifier = Modifier,
    pillWidth: Dp = 208.dp,
) {
    val palette = ToneTheme.palette
    val innerPadding = 4.dp
    val selectedIndex = if (selected == ModemProfile.AUDIBLE) 0 else 1

    BoxWithConstraints(
        modifier = modifier
            .width(pillWidth)
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(palette.surfaceMuted)
            .padding(innerPadding),
    ) {
        val segmentWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedIndex == 0) 0.dp else segmentWidth,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 520f),
            label = "profileThumbOffset",
        )

        // Single crisp sliding thumb shared by both segments.
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(1.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            ProfileOption(
                label = audibleLabel,
                active = selectedIndex == 0,
                enabled = enabled,
                onClick = { onSelect(ModemProfile.AUDIBLE) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            ProfileOption(
                label = ultrasonicLabel,
                active = selectedIndex == 1,
                enabled = enabled,
                onClick = { onSelect(ModemProfile.ULTRASONIC) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun ProfileOption(
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = ToneTheme.palette
    val textColor by animateColorAsState(
        targetValue = when {
            !enabled -> palette.muted.copy(alpha = 0.55f)
            active -> palette.text
            else -> palette.muted
        },
        animationSpec = tween(140),
        label = "profileTextColor",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * Minimal real FFT magnitude strip (never animates with fake data).
 * Displays actual bin energy across the active band when listening.
 */
@Composable
fun MiniSpectrumStrip(
    bars: FloatArray,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = ToneTheme.palette
    val barColor = if (locked) palette.accent else palette.muted.copy(alpha = 0.55f)
    val baseColor = palette.trackOff

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp),
    ) {
        if (bars.isEmpty()) return@Canvas
        val count = bars.size
        val gap = 4.dp.toPx()
        val totalGap = gap * (count - 1)
        val barWidth = ((size.width - totalGap) / count).coerceAtLeast(2f)
        val minBarH = 3.dp.toPx()

        for (i in 0 until count) {
            val mag = bars[i].coerceIn(0f, 1f)
            val bh = minBarH + mag * (size.height - minBarH)
            val x = i * (barWidth + gap)
            val y = (size.height - bh) / 2f
            drawRoundRect(
                color = if (mag > 0.08f) barColor else baseColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

/**
 * Minimal linear progress strip shown only while transmitting an actual PCM buffer.
 */
@Composable
fun TxProgressStrip(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val palette = ToneTheme.palette
    Box(
        modifier = modifier
            .width(208.dp)
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(palette.trackOff),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(palette.accent),
        )
    }
}
