package com.androidharness.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Stub TerminalManager kept so existing UI references compile. Terminal is removed from the build. */
class TerminalManagerStub(
    context: Context,
    linuxEnv: Any = throw UnsupportedOperationException(),
    shizuku: Any = throw UnsupportedOperationException(),
    runManager: Any = throw UnsupportedOperationException(),
    shellRouter: Any? = null,
    interactive: Any? = null,
) {
    data class TerminalState(
        val lines: List<String> = emptyList(),
        val cwd: String = "",
        val busy: Boolean = false,
        val stopping: Boolean = false,
        val privileged: Boolean = false,
        val lastCommand: String = "",
        val lastExitCode: Int? = null,
    )

    private val _state = MutableStateFlow(TerminalState())
    val state: StateFlow<TerminalState> = _state

    fun clear() {}
    fun stopTerminal() {}
}

typealias TerminalManager = TerminalManagerStub
