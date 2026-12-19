package com.karuhundeveloper.tonedrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karuhundeveloper.tonedrop.R
import com.karuhundeveloper.tonedrop.core.PacketDirection
import com.karuhundeveloper.tonedrop.core.PacketEntry
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.dsp.PacketCodec
import com.karuhundeveloper.tonedrop.ui.theme.ToneTheme
import com.karuhundeveloper.tonedrop.util.formatDurationSec
import com.karuhundeveloper.tonedrop.util.formatScore
import com.karuhundeveloper.tonedrop.util.formatSnr
import com.karuhundeveloper.tonedrop.util.formatTime

private enum class HistoryFilter {
    ALL,
    RX,
    TX,
}

@Composable
fun HistoryScreen(
    entries: List<PacketEntry>,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onRequestClear: () -> Unit,
) {
    val palette = ToneTheme.palette
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var inspected by remember { mutableStateOf<PacketEntry?>(null) }

    val filtered = remember(entries, filter) {
        when (filter) {
            HistoryFilter.ALL -> entries
            HistoryFilter.RX -> entries.filter {
                it.direction == PacketDirection.RX || it.direction == PacketDirection.LOOPBACK
            }
            HistoryFilter.TX -> entries.filter { it.direction == PacketDirection.TX }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = palette.text,
                )
            }
            Text(
                text = stringResource(R.string.history_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
            if (entries.isNotEmpty()) {
                IconButton(onClick = onRequestClear) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.history_clear),
                        tint = palette.text,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == HistoryFilter.ALL,
                onClick = { filter = HistoryFilter.ALL },
                label = { Text(stringResource(R.string.filter_all)) },
                shape = RoundedCornerShape(16.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.onAccent,
                ),
            )
            FilterChip(
                selected = filter == HistoryFilter.RX,
                onClick = { filter = HistoryFilter.RX },
                label = { Text(stringResource(R.string.filter_received)) },
                shape = RoundedCornerShape(16.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.onAccent,
                ),
            )
            FilterChip(
                selected = filter == HistoryFilter.TX,
                onClick = { filter = HistoryFilter.TX },
                label = { Text(stringResource(R.string.filter_sent)) },
                shape = RoundedCornerShape(16.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.onAccent,
                ),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.history_empty_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    HistoryRow(
                        entry = entry,
                        onCopy = { onCopy(entry.text) },
                        onInspect = { inspected = entry },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = palette.divider,
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.history_footer),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            style = MaterialTheme.typography.labelSmall,
            color = palette.muted,
        )
    }

    inspected?.let { entry ->
        PacketInspectorSheet(
            entry = entry,
            onCopy = { onCopy(entry.text) },
            onDismiss = { inspected = null },
        )
    }
}

@Composable
private fun HistoryRow(
    entry: PacketEntry,
    onCopy: () -> Unit,
    onInspect: () -> Unit,
) {
    val palette = ToneTheme.palette
    val badgeText = when (entry.direction) {
        PacketDirection.RX -> "RX"
        PacketDirection.TX -> "TX"
        PacketDirection.LOOPBACK -> "LOOP"
    }
    val badgeBg = when (entry.direction) {
        PacketDirection.RX -> palette.accent.copy(alpha = 0.14f)
        PacketDirection.TX -> palette.surfaceMuted
        PacketDirection.LOOPBACK -> palette.success.copy(alpha = 0.14f)
    }
    val badgeFg = when (entry.direction) {
        PacketDirection.RX -> palette.accent
        PacketDirection.TX -> palette.muted
        PacketDirection.LOOPBACK -> palette.success
    }
    val bandLabel = if (entry.profile == ModemProfile.AUDIBLE) {
        stringResource(R.string.profile_audible)
    } else {
        stringResource(R.string.profile_ultrasonic)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${formatTime(entry.timestampMs)} · $bandLabel · ${entry.payloadBytes} B",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                ),
                color = palette.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            val dspSummary = buildString {
                append(formatDurationSec(entry.durationMs))
                if (entry.direction != PacketDirection.TX) {
                    append(" · RS ${entry.totalErrorsCorrected} fixed")
                    entry.avgSnrDb?.let { append(" · ${formatSnr(it)}") }
                    if (entry.crcOk) append(" · CRC OK")
                } else {
                    append(" · ${entry.frameBytes} B frame")
                }
            }
            Text(
                text = dspSummary,
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
        }

        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = stringResource(R.string.action_copy),
                modifier = Modifier.size(19.dp),
                tint = palette.muted,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PacketInspectorSheet(
    entry: PacketEntry,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = ToneTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface,
        contentColor = palette.text,
        scrimColor = Color.Black.copy(alpha = 0.35f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.inspector_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surfaceMuted)
                    .padding(14.dp),
            ) {
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                    ),
                    color = palette.text,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            InspectorRow(
                stringResource(R.string.inspector_profile),
                "${entry.profile.lowFreqHz.toInt()}–${entry.profile.highFreqHz.toInt()} Hz (16-FSK)",
            )
            InspectorRow(
                stringResource(R.string.inspector_frame),
                "${entry.payloadBytes} B payload / ${entry.frameBytes} B wire",
            )
            InspectorRow(
                stringResource(R.string.inspector_airtime),
                formatDurationSec(entry.durationMs),
            )
            if (entry.direction != PacketDirection.TX) {
                InspectorRow(
                    stringResource(R.string.inspector_header_rs),
                    "${entry.headerErrorsCorrected} / ${PacketCodec.HEADER_ECC_BYTES / 2} bytes fixed",
                )
                InspectorRow(
                    stringResource(R.string.inspector_body_rs),
                    "${entry.bodyErrorsCorrected} / ${PacketCodec.BODY_ECC_BYTES / 2} bytes fixed",
                )
                InspectorRow(
                    stringResource(R.string.inspector_crc),
                    if (entry.crcOk) "OK (CCITT-FALSE)" else "FAIL",
                )
                entry.avgSnrDb?.let {
                    InspectorRow(stringResource(R.string.inspector_snr), formatSnr(it))
                }
                entry.preambleScore?.let {
                    InspectorRow(stringResource(R.string.inspector_preamble), formatScore(it))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onCopy)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = palette.accent,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_copy_payload),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accent,
                )
            }
        }
    }
}

@Composable
private fun InspectorRow(label: String, value: String) {
    val palette = ToneTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = palette.muted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = palette.text,
        )
    }
}
