package com.karuhundeveloper.tonedrop.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.karuhundeveloper.tonedrop.R
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.dsp.PacketCodec
import com.karuhundeveloper.tonedrop.ui.theme.ToneTheme
import com.karuhundeveloper.tonedrop.util.formatDurationSec

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SendSheet(
    initialProfile: ModemProfile,
    onDismiss: () -> Unit,
    onTransmit: (text: String, profile: ModemProfile) -> Unit,
) {
    val context = LocalContext.current
    val palette = ToneTheme.palette
    var text by rememberSaveable { mutableStateOf("") }
    var selectedProfile by rememberSaveable { mutableStateOf(initialProfile) }
    var pickedFileName by rememberSaveable { mutableStateOf<String?>(null) }
    var fileError by rememberSaveable { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        when (val loaded = readSmallTextFile(context, uri)) {
            is FileLoadResult.Ok -> {
                pickedFileName = loaded.name
                text = loaded.content
                fileError = null
            }
            is FileLoadResult.TooLarge -> {
                pickedFileName = loaded.name
                fileError = context.getString(
                    R.string.send_file_too_large,
                    loaded.sizeBytes,
                    ModemProfile.MAX_PAYLOAD_BYTES,
                )
            }
            is FileLoadResult.Binary -> {
                pickedFileName = loaded.name
                fileError = context.getString(R.string.send_file_binary)
            }
            FileLoadResult.Failed -> {
                pickedFileName = null
                fileError = context.getString(R.string.send_file_read_error)
            }
        }
    }

    val payloadBytes = text.encodeToByteArray().size
    val tooLong = payloadBytes > ModemProfile.MAX_PAYLOAD_BYTES
    val canSend = payloadBytes in 1..ModemProfile.MAX_PAYLOAD_BYTES
    val estMs = if (payloadBytes > 0) selectedProfile.estimateDurationMs(payloadBytes) else 0L
    val frameBytes = if (payloadBytes > 0) {
        PacketCodec.HEADER_RS_BYTES + PacketCodec.bodyRsLength(payloadBytes)
    } else {
        0
    }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.send_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.text,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.send_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
            )

            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PresetChip(label = stringResource(R.string.preset_wifi)) {
                    pickedFileName = null
                    fileError = null
                    text = """{"ssid":"Warkop","pass":"kopisusu123"}"""
                }
                PresetChip(label = stringResource(R.string.preset_token)) {
                    pickedFileName = null
                    fileError = null
                    text = """{"api":"td_demo_9f2a4c8e1b"}"""
                }
                PresetChip(label = stringResource(R.string.preset_otp)) {
                    pickedFileName = null
                    fileError = null
                    text = "OTP:482910"
                }
                FilterChip(
                    selected = pickedFileName != null && fileError == null,
                    onClick = {
                        filePickerLauncher.launch(
                            arrayOf("text/*", "application/json", "application/octet-stream", "*/*"),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.action_pick_file),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.surfaceMuted,
                        labelColor = palette.text,
                        iconColor = palette.accent,
                        selectedContainerColor = palette.accent.copy(alpha = 0.14f),
                        selectedLabelColor = palette.accent,
                        selectedLeadingIconColor = palette.accent,
                    ),
                    border = null,
                )
            }

            pickedFileName?.let { fileName ->
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (fileError != null) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                            } else {
                                palette.surfaceMuted
                            },
                        )
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (fileError != null) MaterialTheme.colorScheme.error else palette.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            fileError?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                pickedFileName = null
                                fileError = null
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cancel),
                                modifier = Modifier.size(16.dp),
                                tint = palette.muted,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    fileError = null
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.send_hint)) },
                isError = tooLong,
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = palette.text,
                ),
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        tooLong -> stringResource(
                            R.string.send_too_long,
                            payloadBytes,
                            ModemProfile.MAX_PAYLOAD_BYTES,
                        )
                        payloadBytes > 0 -> stringResource(
                            R.string.send_estimate,
                            frameBytes,
                            formatDurationSec(estMs),
                        )
                        else -> stringResource(R.string.send_bytes_limit, ModemProfile.MAX_PAYLOAD_BYTES)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (tooLong) MaterialTheme.colorScheme.error else palette.muted,
                )
                Text(
                    text = "$payloadBytes / ${ModemProfile.MAX_PAYLOAD_BYTES} B",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (tooLong) MaterialTheme.colorScheme.error else palette.muted,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileSegmentedPill(
                    selected = selectedProfile,
                    enabled = true,
                    audibleLabel = stringResource(R.string.profile_audible),
                    ultrasonicLabel = stringResource(R.string.profile_ultrasonic),
                    onSelect = { selectedProfile = it },
                    pillWidth = 168.dp,
                )
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onTransmit(text, selectedProfile) },
                    enabled = canSend,
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_transmit),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

private sealed interface FileLoadResult {
    data class Ok(val name: String, val content: String) : FileLoadResult
    data class TooLarge(val name: String, val sizeBytes: Int) : FileLoadResult
    data class Binary(val name: String) : FileLoadResult
    data object Failed : FileLoadResult
}

private fun readSmallTextFile(context: Context, uri: Uri): FileLoadResult {
    val resolver = context.contentResolver
    val name = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "file"

    val reportedSize = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull()
    if (reportedSize != null && reportedSize > ModemProfile.MAX_PAYLOAD_BYTES) {
        return FileLoadResult.TooLarge(name, reportedSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }

    return runCatching {
        val bytes = resolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(ModemProfile.MAX_PAYLOAD_BYTES + 1)
            var total = 0
            while (total < buf.size) {
                val read = stream.read(buf, total, buf.size - total)
                if (read <= 0) break
                total += read
            }
            buf.copyOf(total)
        } ?: return FileLoadResult.Failed

        if (bytes.size > ModemProfile.MAX_PAYLOAD_BYTES) {
            return FileLoadResult.TooLarge(name, bytes.size)
        }
        if (bytes.any { it.toInt() == 0 }) {
            return FileLoadResult.Binary(name)
        }
        val content = bytes.toString(Charsets.UTF_8)
        FileLoadResult.Ok(name, content)
    }.getOrElse { FileLoadResult.Failed }
}

@Composable
private fun PresetChip(
    label: String,
    onClick: () -> Unit,
) {
    val palette = ToneTheme.palette
    FilterChip(
        selected = false,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        },
        shape = RoundedCornerShape(14.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = palette.surfaceMuted,
            labelColor = palette.text,
        ),
        border = null,
    )
}
