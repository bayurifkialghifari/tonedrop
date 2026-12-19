package com.karuhundeveloper.tonedrop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.karuhundeveloper.tonedrop.R
import com.karuhundeveloper.tonedrop.ui.theme.ToneTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToneBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = ToneTheme.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface,
        contentColor = palette.text,
        scrimColor = Color.Black.copy(alpha = 0.35f),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun MenuSheet(
    runningLoopback: Boolean,
    onDismiss: () -> Unit,
    onOpenHistory: () -> Unit,
    onRunLoopback: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val palette = ToneTheme.palette
    ToneBottomSheet(onDismiss = onDismiss) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToneDropMark(active = false, modifier = Modifier.size(34.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                )
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                )
            }
        }

        MenuRow(
            icon = Icons.AutoMirrored.Outlined.List,
            title = stringResource(R.string.menu_history),
            subtitle = stringResource(R.string.menu_history_sub),
            onClick = onOpenHistory,
        )
        MenuRow(
            icon = Icons.Outlined.Science,
            title = if (runningLoopback) {
                stringResource(R.string.loopback_running)
            } else {
                stringResource(R.string.menu_loopback)
            },
            subtitle = stringResource(R.string.menu_loopback_sub),
            enabled = !runningLoopback,
            onClick = onRunLoopback,
        )
        MenuRow(
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.menu_about),
            onClick = onOpenHelp,
        )
        MenuGitHubRow(
            title = stringResource(R.string.menu_github),
            subtitle = "bayurifkialghifari/tonedrop",
            onClick = onOpenGitHub,
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val palette = ToneTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (enabled) palette.text else palette.muted.copy(alpha = 0.5f),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) palette.text else palette.muted,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.muted,
                )
            }
        }
    }
}

@Composable
private fun MenuGitHubRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = ToneTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_github),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = palette.text,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
        }
    }
}

@Composable
fun HelpSheet(
    onDismiss: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val palette = ToneTheme.palette
    ToneBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToneDropMark(active = false, modifier = Modifier.size(40.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.about_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.about_body),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.about_limits_title),
                style = MaterialTheme.typography.titleMedium,
                color = palette.text,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.about_limits_body),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.muted,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.about_privacy),
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .clickable(onClick = onOpenGitHub)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_github),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = palette.accent,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.menu_github),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accent,
                )
            }
        }
    }
}
