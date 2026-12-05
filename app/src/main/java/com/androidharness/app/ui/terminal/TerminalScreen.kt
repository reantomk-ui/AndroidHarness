package com.androidharness.app.ui.terminal

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.androidharness.app.AppContainer
import com.androidharness.app.ui.common.AppHeader
import com.androidharness.app.ui.common.IconButton
import com.androidharness.app.ui.common.LeftToRightContent
import com.androidharness.app.R
import androidx.compose.material.icons.Outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.Icon

/**
 * Full-screen terminal backed by Termux (TerminalView + TerminalSession).
 *
 * The built-in TerminalManager / InteractiveTerminalManager backend is removed.
 * All terminal I/O goes through Termux's embeddable terminal-emulator +
 * terminal-view libraries fetched from github.com/termux/termux-app.
 */
@Composable
fun TerminalScreen(
    container: AppContainer,
    onBack: () -> Unit,
    sessionId: String? = null,
    projectId: String? = null,
) {
    val uiContext = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            AppHeader(
                title = uiContext.getString(R.string.ui_terminal),
                subtitle = uiContext.getString(R.string.terminal_subtitle_termux),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { container.terminal.clear() }) {
                        Icon(
                            imageVector = Delete,
                            contentDescription = uiContext.getString(R.string.ui_clear_output),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        LeftToRightContent {
            TermuxChatView(
                container = container,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding(),
            )
        }
    }
}
