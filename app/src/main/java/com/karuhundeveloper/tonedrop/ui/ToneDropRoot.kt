package com.karuhundeveloper.tonedrop.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.karuhundeveloper.tonedrop.R
import com.karuhundeveloper.tonedrop.core.ModemMode
import com.karuhundeveloper.tonedrop.core.ModemState
import com.karuhundeveloper.tonedrop.core.PacketLog
import com.karuhundeveloper.tonedrop.dsp.ModemProfile
import com.karuhundeveloper.tonedrop.ui.theme.ToneTheme
import kotlinx.coroutines.launch

private enum class RootScreen {
    Home,
    History,
}

private const val REPO_URL = "https://github.com/bayurifkialghifari/tonedrop"

@Composable
fun ToneDropRoot(
    onToggleListen: (Boolean) -> Unit,
    onSelectProfile: (ModemProfile) -> Unit,
    onTransmit: (text: String, profile: ModemProfile) -> Unit,
    onRunLoopback: () -> Unit,
    runningLoopback: Boolean,
) {
    val palette = ToneTheme.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val mode by ModemState.mode.collectAsStateWithLifecycle()
    val profile by ModemState.profile.collectAsStateWithLifecycle()
    val txProgress by ModemState.txProgress.collectAsStateWithLifecycle()
    val rxLocked by ModemState.rxLocked.collectAsStateWithLifecycle()
    val spectrum by ModemState.spectrum.collectAsStateWithLifecycle()
    val lastPacket by ModemState.lastPacket.collectAsStateWithLifecycle()
    val entries by PacketLog.entries.collectAsStateWithLifecycle()

    var screen by rememberSaveable { mutableStateOf(RootScreen.Home) }
    var showSend by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ModemState.errors.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        ModemState.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val openGitHub: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, REPO_URL.toUri()))
        }
    }

    val copyText: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("ToneDrop", text))
        scope.launch {
            snackbarHostState.showSnackbar(context.getString(R.string.copied_to_clipboard))
        }
    }

    BackHandler(enabled = screen == RootScreen.History) {
        screen = RootScreen.Home
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (screen) {
                RootScreen.Home -> HomeScreen(
                    mode = mode,
                    profile = profile,
                    rxLocked = rxLocked,
                    txProgress = txProgress,
                    spectrum = spectrum,
                    packetCount = entries.size,
                    lastPacket = lastPacket,
                    onToggleListen = onToggleListen,
                    onSelectProfile = onSelectProfile,
                    onOpenSend = { showSend = true },
                    onOpenHistory = { screen = RootScreen.History },
                    onOpenMenu = { showMenu = true },
                    onOpenHelp = { showHelp = true },
                    onOpenGitHub = openGitHub,
                )

                RootScreen.History -> HistoryScreen(
                    entries = entries,
                    onBack = { screen = RootScreen.Home },
                    onCopy = copyText,
                    onRequestClear = { showClearDialog = true },
                )
            }
        }
    }

    if (showSend) {
        SendSheet(
            initialProfile = profile,
            onDismiss = { showSend = false },
            onTransmit = { text, sendProfile ->
                showSend = false
                onTransmit(text, sendProfile)
            },
        )
    }

    if (showMenu) {
        MenuSheet(
            runningLoopback = runningLoopback,
            onDismiss = { showMenu = false },
            onOpenHistory = {
                showMenu = false
                screen = RootScreen.History
            },
            onRunLoopback = {
                showMenu = false
                onRunLoopback()
            },
            onOpenHelp = {
                showMenu = false
                showHelp = true
            },
            onOpenGitHub = {
                showMenu = false
                openGitHub()
            },
        )
    }

    if (showHelp) {
        HelpSheet(
            onDismiss = { showHelp = false },
            onOpenGitHub = {
                showHelp = false
                openGitHub()
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = palette.surface,
            titleContentColor = palette.text,
            textContentColor = palette.muted,
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        PacketLog.clear()
                        showClearDialog = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.history_clear_confirm),
                        color = palette.accent,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = palette.muted,
                    )
                }
            },
        )
    }
}
