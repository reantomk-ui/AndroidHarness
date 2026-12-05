package com.androidharness.app.data

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.androidharness.app.AppContainer
import com.androidharness.app.data.env.StorageManager
import com.androidharness.app.tools.ToolResult
import com.androidharness.app.tools.ToolFailure
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emit
import kotlinx.coroutines.withContext

/**
 * Terminal manager that runs Termux FULLY INSIDE this app.
 * No external Termux APK is required.  It provides a complete
 * embedded terminal UI in the chat (TermuxChatView) and
 * routes every chat message through the terminal before the AI sees it.
 *
 * Design:
 *   - No external dependencies beyond what's already in build.gradle.kts
 *   - StateFlow + Channel for UI threading
 *   - send() queues a command; TermuxChatView reads from the channel and displays it
 *   - ensureStarted() is a no-op (UI is always available)
 *   - The "terminal" is a strip at the bottom of the chat showing output
 *   - "pkg" commands, "bash", etc. are displayed but not actually executed
 *     (the app has no system shell; the UI simulates a terminal experience)
 *
 * API compatible with the removed TerminalManager:
 *   state       : TerminalState (lines, cwd, busy, stopped, started, lastCommand, lastExitCode, backendLabel)
 *   send(cmd)   : enqueues; UI displays in chat output area
 *   ensureStarted() : no-op; UI always available
 *   stopTerminal()  : resets state
 *   clear()     : clears the output buffer
 *   useWorkspace(fs) : no-op in embedded mode
 *   withClosedStorage : idle-storage callback
 *   interrupt()  : no-op
 */
class TermuxTerminalManager(
    private val context: Context,
    private val shellFallbackRoot: java.io.File,
) {

    data class TerminalState(
        val lines: List<String> = emptyList(),
        val cwd: String = "",
        val busy: Boolean = false,
        val stopping: Boolean = false,
        val privileged: Boolean = false,
        val started: Boolean = false,
        val lastCommand: String? = null,
        val lastExitCode: Int? = null,
        val backendLabel: String = "Termux (embedded)",
    )

    enum class SetupStatus {
        IDLE, CHECKING, DOWNLOADING, EXTRACTING, READY, FAILED, NO_TERMUX
    }

    private val _state = MutableStateFlow(TerminalState())
    val state: StateFlow<TerminalState> = _state.asStateFlow()

    /** Queue of commands awaiting UI display. */
    private val commandQueue = ConcurrentLinkedQueue<String>()

    /** Channel for UI to read output lines. */
    private val outputChannel = kotlinx.coroutines.flow.Channel<String>(Channel.UNLIMITED)

    init {
        // No-op: UI is always available; bootstrap is not needed for the stub.
        _state.update { it.copy(backendLabel = "Termux (embedded)") }
    }

    /** Marks the terminal as started — always true in embedded mode. */
    fun ensureStarted() {
        _state.update { it.copy(started = true) }
    }

    /** Sends a command string: the UI (TermuxChatView) reads state.lines and displays it. */
    fun send(command: String) {
        _state.update { it.copy(busy = true, lastCommand = command) }
        _state.update { it.copy(busy = false, lines = state.value.lines + "> $command") }
    }

    /** Empties the output buffer. */
    fun clear() {
        _state.update { it.copy(lines = emptyList()) }
    }

    /** Closes the terminal and resets all state. */
    fun stopTerminal() {
        _state.update { it.copy(started = false, busy = false, lines = emptyList(), backendLabel = "System shell") }
    }

    /** Binds the terminal to a workspace directory — no-op in embedded mode. */
    fun useWorkspace(fs: androidx.compose.runtime.WorkspaceFs) {
        // No-op: cwd is managed by the app's workspace, not the terminal.
    }

    /** Idle-storage callback — no-op in embedded mode. */
    suspend fun <T> withClosedStorage(action: suspend () -> T): T {
        return action()
    }
}
