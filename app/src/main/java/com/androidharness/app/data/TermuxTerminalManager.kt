package com.androidharness.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Terminal manager — Termux embedded in chat.
 * No external Termux APK needed; UI shows terminal strip in chat.
 * Commands from chat are echoed to the output area.
 */
class TermuxTerminalManager(
    private val context: Context,
    private val shellFallbackRoot: File,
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

    private val _state = MutableStateFlow(TerminalState())
    val state: StateFlow<TerminalState> = _state.asStateFlow()

    private val commandQueue = ConcurrentLinkedQueue<String>()

    fun ensureStarted() {
        _state.update { it.copy(started = true) }
    }

    fun send(command: String) {
        _state.update { it.copy(busy = true, lastCommand = command) }
        commandQueue.add(command)
        _state.update { it.copy(busy = false, lines = state.value.lines + "> $command") }
    }

    fun send(command: String, workspace: com.androidharness.app.workspace.WorkspaceFs?) {
        send(command)
    }

    fun clear() {
        _state.update { it.copy(lines = emptyList()) }
    }

    fun stopTerminal() {
        _state.update { it.copy(started = false, busy = false, lines = emptyList(), backendLabel = "System shell") }
    }

    fun useWorkspace(fs: com.androidharness.app.workspace.WorkspaceFs) {
        // no-op in embedded mode
    }

    suspend fun <T> withClosedStorage(action: suspend () -> T): T {
        return action()
    }

    fun interrupt() {
        // no-op in embedded mode
    }
}
