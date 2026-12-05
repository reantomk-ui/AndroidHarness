package com.androidharness.app.data.env

import android.content.Context
import com.androidharness.app.data.env.ShizukuManager
import com.androidharness.app.workspace.WorkspaceFs

class ShellTierRouter(
    context: Context,
    shizuku: ShizukuManager,
    linuxEnv: com.androidharness.app.data.env.LinuxEnvironmentManager,
    deviceAccess: com.androidharness.app.data.env.DeviceAccessManager,
) {

    data class ShellResult(
        val exitCode: Int = -1,
        val rawOutput: String = "",
        val rawStderr: String = "",
        val timedOut: Boolean = false,
    )

    fun run(command: String, cwd: java.io.File?, timeoutMs: Int, maxOutputBytes: Int): com.androidharness.app.tools.ToolResult {
        return com.androidharness.app.tools.ToolResult(false, "Shell tier disabled; Termux terminal is embedded in chat instead.")
    }

    suspend fun runWorkspace(args: List<String>, fs: WorkspaceFs, timeoutMs: Int, maxOutput: Int): ShellResult {
        return ShellResult(exitCode = -1, rawOutput = "", rawStderr = "Shell tier disabled; Termux terminal is embedded in chat instead.", timedOut = false)
    }
}
