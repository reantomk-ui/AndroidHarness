package com.androidharness.app.tools

import com.androidharness.app.agent.SubagentRuns
import com.androidharness.app.agent.SubagentStatus
import kotlinx.serialization.json.*

/** Bound to one session for wait/stop; swarm_status reads the shared cross-chat board. */
fun subagentControlTools(runs: SubagentRuns, sessionId: String): List<Tool> =
    listOf("subagent_status", "subagent_wait", "subagent_stop", "swarm_status").map { action ->
        object : Tool {
            override val name = action
            override val description = when (action) {
                "subagent_status" -> "Check this chat's subagents: names, task IDs, real status, latest activity and completed answers. Omit task_id to list all."
                "subagent_wait" -> "Wait up to 30 seconds for a subagent when its answer is needed. Returns its actual status and answer if finished. Do other independent work before waiting."
                "swarm_status" -> "See EVERY subagent in EVERY chat grouped by shared goal: who is working on the same task in other chats, their live status and latest activity. Use this to coordinate multiple agents across chats toward one goal (max 100 agents, concurrency throttled by CPU cores)."
                else -> "Stop one subagent in this chat without stopping the main agent or other subagents."
            }
            override val parametersSchema = Schema.obj(mapOf(
                "task_id" to Schema.string("The task_id returned by task, from this chat."),
                "timeout_seconds" to Schema.integer("For subagent_wait only: 1 to 30 seconds, default 15."),
            ), required = if (action == "subagent_status" || action == "swarm_status") emptyList() else listOf("task_id"))
            override val isReadOnly = action != "subagent_stop"
            override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
                if (action == "swarm_status") {
                    val all = runs.listAll()
                    if (all.isEmpty()) return ToolResult(true, "Swarm board empty: no subagents in any chat yet. Launch teammates with task from each chat (same goal text) to coordinate.")
                    val active = all.count { it.status.active }
                    val running = all.count { it.status == SubagentStatus.RUNNING }
                    val queued = all.count { it.status == SubagentStatus.QUEUED }
                    val sb = StringBuilder()
                    sb.append("Swarm board: ${all.size} agents total (cap ${SubagentRuns.MAX_AGENTS}), ")
                        .append("$active active ($running running, $queued queued), across ${all.map { it.sessionId }.distinct().size} chats.\n")
                    val groups = all.groupBy { it.prompt.trim().lowercase().take(300) }
                        .entries.sortedByDescending { e -> e.value.count { it.status.active } }
                    for ((goal, members) in groups) {
                        sb.append("\nGOAL: ${members.first().prompt.take(200)}\n")
                        for (r in members) {
                            val where = if (r.sessionId == sessionId) "this chat" else "chat ${r.sessionId.take(8)}"
                            val latest = r.steps.lastOrNull()?.take(160)
                                ?: r.preview.take(160).ifBlank { r.output.take(160) }
                            sb.append("- ${r.name} [${r.id}] ($where) ${r.status.name.lowercase()}")
                            if (latest.isNotBlank()) sb.append(": $latest")
                            sb.append("\n")
                        }
                    }
                    return ToolResult(true, sb.toString().take(30000))
                }
                val id = args["task_id"]?.jsonPrimitive?.contentOrNull
                val list = runs.list(sessionId)
                val run = id?.let { wanted -> list.firstOrNull { it.id == wanted } }
                if (id != null && run == null) return ToolResult(false, "No subagent with that task_id in this chat.")
                return when (action) {
                    "subagent_status" -> ToolResult(true, (if (id == null) list else listOfNotNull(run))
                        .takeLast(20).joinToString("\n\n") { it.report() }.ifBlank { "No subagents in this chat." })
                    "subagent_wait" -> {
                        if (id == null) return ToolResult(false, "task_id is required.")
                        val seconds = args["timeout_seconds"]?.jsonPrimitive?.intOrNull ?: 15
                        if (seconds !in 1..30) return ToolResult(false, "timeout_seconds must be between 1 and 30.")
                        ToolResult(true, runs.waitFor(sessionId, id, seconds * 1000L)?.report() ?: "No subagent with that task_id in this chat.")
                    }
                    else -> {
                        if (id == null) return ToolResult(false, "task_id is required.")
                        runs.stop(sessionId, id)
                        ToolResult(true, "Stop requested for ${run?.name}. Check subagent_status for the final state.")
                    }
                }
            }
        }
    }
