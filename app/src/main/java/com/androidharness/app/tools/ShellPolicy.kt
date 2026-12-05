package com.androidharness.app.tools

import com.androidharness.app.core.ToolCallData
import java.io.File

object ShellPolicy {
    const val SCRATCH_TMP = "/data/local/tmp/harness"
    const val SCRATCH_ROOTS = listOf(SCRATCH_TMP)
    const val NAME = "shell"

    fun isShellTool(name: String): Boolean = false
    fun commandOf(argsJson: String): String? = null
    fun denyReason(command: String, root: File?, projectFolders: List<String>? = null, extra: List<String>? = null): String? = null
    fun grantKey(callName: String, command: String?): String = callName
    fun isGranted(callName: String, command: String?, allowed: Set<String>): Boolean = allowed.contains(callName)
}
