package com.androidharness.app.ui.terminal

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.androidharness.app.AppContainer

@Composable
fun TerminalScreen(
    container: AppContainer,
    sessionId: String? = null,
    projectId: String? = null,
    onBack: (() -> Unit)? = null,
) {
    // Terminal removed from this build. Placeholder keeps navigation targets compiling.
    Text(text = "Terminal not included in this build", modifier = Modifier.fillMaxSize().padding(16.dp))
}
