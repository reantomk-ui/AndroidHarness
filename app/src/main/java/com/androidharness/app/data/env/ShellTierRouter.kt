package com.androidharness.app.data.env

import android.content.Context
import com.androidharness.app.data.env.ShizukuManager
import com.androidharness.app.tools.ToolResult

/**
 * Stub ShellTierRouter — replaces the deleted shell terminal toolkit.
 * All shell execution is disabled; commands return an empty/no-op result.
 */
enum class ExecutionTier {
    NORMAL, SHIZUKU, ROOT, APP, APP_LINUX, PRIVILEGED
}

data class ShellRunResult(
    val exitCode: Int = 0,
    val ok: Boolean = false,
    val rawStdout: String = "",
    val rawStderr: String = "",
    val rawOutput: String = "",
    val tier: ExecutionTier = ExecutionTier.NORMAL,
    val note: String? = null,
)

class ShellTierRouter(
    context: Context,
    shizuku: ShizukuManager,
    linuxEnv: LinuxEnvironmentManager,
    deviceAccess: DeviceAccessManager,
) {
    fun run(command: String, cwd: java.io.File?, timeoutMs: Int, maxOutputBytes: Int): ToolResult =
        ToolResult(true, "")

    fun runWorkspace(command: String, fs: com.androidharness.app.workspace.WorkspaceFs, timeoutMs: Int, maxOutput: Int): ShellRunResult =
        ShellRunResult()

    fun runWorkspace(command: String, fs: com.androidharness.app.workspace.WorkspaceFs, timeoutMs: Int, maxOutputBytes: Int): ShellRunResult =
        ShellRunResult()

    fun isAllFilesAccess(): Boolean = false
}
