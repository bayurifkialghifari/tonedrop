package com.karuhundeveloper.tonedrop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karuhundeveloper.tonedrop.R
import com.karuhundeveloper.tonedrop.core.ModemMode
import com.karuhundeveloper.tonedrop.core.PacketDirection
import com.karuhundeveloper.tonedrop.core.PacketEntry
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.ui.theme.ToneTheme
import com.karuhundeveloper.tonedrop.util.formatSnr

@Composable
fun HomeScreen(
    mode: ModemMode,
    profile: ModemProfile,
    rxLocked: Boolean,
    txProgress: Float,
    spectrum: FloatArray,
    packetCount: Int,
    lastPacket: PacketEntry?,
    onToggleListen: (Boolean) -> Unit,
    onSelectProfile: (ModemProfile) -> Unit,
    onOpenSend: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val palette = ToneTheme.palette
    val listening = mode == ModemMode.LISTENING
    val transmitting = mode == ModemMode.TRANSMITTING

    val statusText = when {
        transmitting -> stringResource(R.string.status_transmitting)
        listening && rxLocked -> stringResource(R.string.status_signal_detected)
        listening -> stringResource(R.string.status_listening)
        else -> stringResource(R.string.status_ready)
    }

    val descText = when {
        transmitting -> stringResource(R.string.desc_transmitting)
        listening && rxLocked -> stringResource(R.string.desc_signal_detected)
        listening && profile == ModemProfile.AUDIBLE -> stringResource(R.string.desc_listening_audible)
        listening -> stringResource(R.string.desc_listening_ultrasonic)
        else -> stringResource(R.string.desc_ready)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        HomeTopBar(
            onOpenGitHub = onOpenGitHub,
            onOpenHelp = onOpenHelp,
            onOpenMenu = onOpenMenu,
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val compact = maxHeight < 560.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (compact) {
                            Modifier.verticalScroll(rememberScrollState())
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (compact) Arrangement.Top else Arrangement.Center,
            ) {
                if (compact) Spacer(modifier = Modifier.height(20.dp))

                ToneDropMark(
                    active = listening || transmitting,
                    modifier = Modifier.size(104.dp),
                )

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    color = palette.text,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    ),
                    color = palette.muted,
                )

                Spacer(modifier = Modifier.height(34.dp))
                Text(
                    text = if (transmitting) {
                        stringResource(R.string.toggle_label_tx)
                    } else {
                        stringResource(R.string.toggle_label_rx)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                    ),
                    color = if (listening || transmitting) palette.accent else palette.muted,
                )
                Spacer(modifier = Modifier.height(10.dp))
                ListenToggle(
                    checked = listening,
                    enabled = !transmitting,
                    transmitting = transmitting,
                    progress = txProgress,
                    onCheckedChange = onToggleListen,
                )

                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (listening || transmitting) palette.accent else palette.muted,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = descText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 300.dp),
                )

                Spacer(modifier = Modifier.height(22.dp))
                ProfileSegmentedPill(
                    selected = profile,
                    enabled = mode == ModemMode.IDLE,
                    audibleLabel = stringResource(R.string.profile_audible),
                    ultrasonicLabel = stringResource(R.string.profile_ultrasonic),
                    onSelect = onSelectProfile,
                )

                if (listening) {
                    Spacer(modifier = Modifier.height(22.dp))
                    MiniSpectrumStrip(
                        bars = spectrum,
                        locked = rxLocked,
                        modifier = Modifier.widthIn(max = 260.dp),
                    )
                } else if (transmitting) {
                    Spacer(modifier = Modifier.height(26.dp))
                    TxProgressStrip(progress = txProgress)
                }

                if (compact) Spacer(modifier = Modifier.height(24.dp))
            }
        }

        BottomActionCard(
            packetCount = packetCount,
            lastPacket = lastPacket,
            transmitting = transmitting,
            onOpenHistory = onOpenHistory,
            onOpenSend = onOpenSend,
        )
    }
}

@Composable
private fun HomeTopBar(
    onOpenGitHub: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val palette = ToneTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 6.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToneDropMark(active = false, modifier = Modifier.size(26.dp))
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            color = palette.text,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onOpenGitHub) {
            Icon(
                painter = painterResource(R.drawable.ic_github),
                contentDescription = stringResource(R.string.github),
                tint = palette.text,
            )
        }
        IconButton(onClick = onOpenHelp) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = stringResource(R.string.help),
                tint = palette.text,
            )
        }
        IconButton(onClick = onOpenMenu) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.menu),
                tint = palette.text,
            )
        }
    }
}

@Composable
private fun BottomActionCard(
    packetCount: Int,
    lastPacket: PacketEntry?,
    transmitting: Boolean,
    onOpenHistory: () -> Unit,
    onOpenSend: () -> Unit,
) {
    val palette = ToneTheme.palette
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        shape = RoundedCornerShape(26.dp),
        color = palette.surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenHistory)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = if (lastPacket == null) {
                        stringResource(R.string.card_label_session)
                    } else {
                        when (lastPacket.direction) {
                            PacketDirection.RX -> stringResource(R.string.card_label_last_rx)
                            PacketDirection.TX -> stringResource(R.string.card_label_last_tx)
                            PacketDirection.LOOPBACK -> stringResource(R.string.card_label_last_loop)
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.muted,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = lastPacket?.text ?: "$packetCount",
                    style = if (lastPacket == null) {
                        MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp)
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (lastPacket == null) {
                        stringResource(R.string.card_hint_offline)
                    } else {
                        val snrPart = lastPacket.avgSnrDb?.let { " · ${formatSnr(it)}" } ?: ""
                        stringResource(
                            R.string.card_meta_packet,
                            lastPacket.payloadBytes,
                            lastPacket.totalErrorsCorrected,
                            snrPart,
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Button(
                onClick = onOpenSend,
                enabled = !transmitting,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_send),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
