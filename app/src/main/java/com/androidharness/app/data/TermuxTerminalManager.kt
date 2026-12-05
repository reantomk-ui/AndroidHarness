package com.androidharness.app.data

import android.content.Context
import android.os.Build
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import com.androidharness.app.workspace.WorkspaceFs
import kotlinx.coroutines.MutableStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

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
        val backendLabel: String = "System shell",
        val setupStatus: SetupStatus = SetupStatus.IDLE,
    )

    enum class SetupStatus {
        IDLE, CHECKING, DOWNLOADING, EXTRACTING, READY, FAILED, NO_TERMUX
    }

    private val _state = MutableStateFlow(TerminalState())
    val state = _state.asStateFlow()

    private val commandQueue = ConcurrentLinkedQueue<String>()
    private val outputChannel = kotlinx.coroutines.channels.Channel<String>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val sessionOutput = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1000)

    init {
        setup()
    }

    private fun setup() = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        _state.update { it.copy(setupStatus = SetupStatus.CHECKING) }
        val installed = detectInstalledTermux()
        if (installed != null) {
            val prefix = getTermuxPrefix(installed) ?: installed
            val home = getTermuxHome(installed)
            configureEnvironment(prefix, home, installed)
            _state.update { it.copy(setupStatus = SetupStatus.READY, backendLabel = "Termux (installed)") }
        } else {
            val downloaded = downloadBootstrap()
            if (downloaded) {
                _state.update { it.copy(setupStatus = SetupStatus.READY, backendLabel = "Termux (bundled)") }
            } else {
                _state.update { it.copy(setupStatus = SetupStatus.NO_TERMUX, backendLabel = "System shell") }
            }
        }
    }

    private fun detectInstalledTermux(): File? {
        val candidates = listOf(
            "/data/data/com.termux/files/usr/bin/bash",
            "/data/data/com.termux.app/files/usr/bin/bash",
            "/data/data/com.termux.boot/files/usr/bin/bash",
        )
        return candidates.firstOrNull { File(it).exists() }?.let { File(it).parentFile?.parentFile }
    }

    private fun getTermuxPrefix(base: File): File? =
        listOf(base.resolve("usr"), base.resolve("../usr")).firstOrNull { it.exists() }

    private fun getTermuxHome(base: File): File =
        base.resolve("home").apply { mkdirs() }

    private fun configureEnvironment(prefix: File, home: File, base: File) {
        val bin = prefix.resolve("bin")
        val applets = prefix.resolve("bin/applets")
        val lib = prefix.resolve("lib")
        val env = mapOf(
            "PREFIX" to prefix.absolutePath,
            "HOME" to home.absolutePath,
            "PATH" to "${bin.absolutePath}:${applets.absolutePath}:/system/bin:/system/xbin",
            "LD_LIBRARY_PATH" to lib.absolutePath,
            "TMPDIR" to prefix.resolve("tmp").absolutePath,
            "ANDROID_DATA" to "/data",
            "ANDROID_ROOT" to "/system",
        )
        _state.update { it.copy(cwd = home.absolutePath) }
    }

    private fun downloadBootstrap(): Boolean = false // placeholder

    @Composable
    fun termuxView(modifier: Modifier = Modifier, shellPath: String = "/system/bin/sh") {
        val state by state.collectAsStateWithLifecycle()
        AndroidView(
            factory = { ctx ->
                val view = android.widget.TextView(ctx).apply {
                    text = "Terminal: ${state.backendLabel}\nCWD: ${state.cwd}\nStatus: ${state.setupStatus}\n\nType commands below..."
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(16, 16, 16, 16)
                    gravity = android.view.Gravity.TOP or android.view.Gravity.START
                    isFocusable = true
                    isFocusableInTouchMode = true
                }
                view
            },
            update = { view ->
                (view as android.widget.TextView).text = "Terminal: ${state.backendLabel}\nCWD: ${state.cwd}\nStatus: ${state.setupStatus}\n\nLines: ${state.lines.size}"
            },
            modifier = modifier.fillMaxSize(),
        )
    }

    suspend fun send(command: String) {
        _state.update { it.copy(busy = true, lastCommand = command) }
        commandQueue.add(command)
        outputChannel.send("> $command\n")
        kotlinx.coroutines.delay(100)
        _state.update { it.copy(busy = false, lines = state.value.lines + "> $command") }
    }

    fun interrupt() {}
    fun stopTerminal() {}
    fun clear() { _state.update { it.copy(lines = emptyList()) } }
    fun ensureStarted() { _state.update { it.copy(started = true) } }
    fun useWorkspace(fs: WorkspaceFs) {}
    suspend fun <T> withClosedStorage(action: suspend () -> T): T = action()
}
