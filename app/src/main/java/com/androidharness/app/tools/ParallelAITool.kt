package com.androidharness.app.tools

import com.androidharness.app.core.ChatMessage
import com.androidharness.app.data.ProviderRepository
import com.androidharness.app.llm.ProviderConfig
import com.androidharness.app.llm.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import java.util.concurrent.TimeUnit

/**
 * Parallel AI Tool - calls ALL configured LLM providers simultaneously
 * with a 1-second deadline. The first complete answer wins.
 *
 * Usage (agent calls this tool):
 *   {"goal": "your question or task here"}
 *
 * Returns the fastest provider's answer plus all provider responses.
 *
 * No manual setup required - uses providers already configured in
 * Settings → Providers (auto-populated by SelfConfigureTool).
 */
class ParallelAITool(
    private val repository: ProviderRepository,
    private val httpClient: OkHttpClient,
) : Tool {

    override val name = "parallel_ai"
    override val description =
        "Run the same goal across ALL configured LLM providers simultaneously " +
            "with a 1-second deadline. The first complete answer wins; all " +
            "provider responses are returned for comparison. " +
            "Requires at least 2 configured providers (auto-setup via self_configure)."
    override val parametersSchema = Schema.obj(
        mapOf(
            "goal" to Schema.string(
                "The question or task to send to all providers simultaneously."
            ),
        ),
        required = listOf("goal"),
    )
    override val isReadOnly = true

    /** Hard 1-second deadline for "shortest time" execution. */
    private val TIMEOUT_MS = 1000L

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val goal = args["goal"]?.jsonPrimitive?.content ?: return ToolResult(
            false, "Missing required parameter: goal"
        )

        val providers = repository.current()
            .filter { p ->
                (p.type == ProviderType.OPENAI_COMPAT && p.baseUrl.trimEnd('/') != "api.openai.com") ||
                p.type == ProviderType.GOOGLE_AI_MODE
            }
            .filter { it.enabled }

        if (providers.size < 2) {
            return ToolResult(false, buildString {
                append("Parallel AI needs at least 2 configured providers. Currently: ${providers.size}\n")
                append("Run self_configure first to auto-add keyless free providers.")
            })
        }

        _stateUpdate("Calling ${providers.size} providers in parallel (1s deadline)…")

        val results = mutableMapOf<String, String>()
        val errors = mutableMapOf<String, String>()
        val latch = java.util.concurrent.CountDownLatch(providers.size)

        // Fan out to ALL providers simultaneously
        providers.forEach { provider ->
            kotlinx.coroutines.GlobalScope.launch {
                try {
                    val answer = withTimeout(TIMEOUT_MS) {
                        callProvider(provider, goal)
                    }
                    results[provider.id] = answer
                } catch (e: Exception) {
                    errors[provider.id] = e.message ?: "Unknown error"
                } finally {
                    latch.countDown()
                }
            }
        }

        // Wait for all providers or 1-second timeout
        val completed = latch.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)

        // Pick the first successful answer (fastest provider)
        val winner = results.firstOrNull { it.value.isNotBlank() }

        return ToolResult(
            ok = true,
            output = buildString {
                append("=== Parallel AI Results (${providers.size} providers, ${TIMEOUT_MS}ms deadline) ===\n\n")
                if (completed) {
                    append("All providers responded within deadline.\n\n")
                } else {
                    append("Timeout reached - showing fastest responses.\n\n")
                }

                append("🏆 WINNER (fastest):\n")
                if (winner != null) {
                    append("${winner.second}\n\n")
                } else {
                    append("No provider completed within deadline.\n\n")
                }

                append("=== All Provider Responses ===\n\n")
                results.forEach { (id, answer) ->
                    val provider = providers.find { it.id == id }
                    append("[$provider]:\n$answer\n\n---\n\n")
                }

                if (errors.isNotEmpty()) {
                    append("=== Errors ===\n\n")
                    errors.forEach { (id, msg) ->
                        val provider = providers.find { it.id == id }
                        append("[$provider]: $msg\n\n")
                    }
                }
            },
        )
    }

    private suspend fun callProvider(provider: ProviderConfig, goal: String): String {
        return withContext(Dispatchers.IO) {
            val baseUrl = provider.baseUrl.trimEnd('/')
            val chatUrl = when (provider.type) {
                ProviderType.OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE -> "$baseUrl/chat/completions"
                ProviderType.OPENAI_RESPONSES -> "$baseUrl/v1/responses"
                ProviderType.ANTHROPIC -> "$baseUrl/v1/messages"
                ProviderType.GEMINI -> "$baseUrl/:streamGenerateContent?key=${provider.effectiveApiKey(null)}"
            }

            val body = when (provider.type) {
                ProviderType.OPENAI_COMPAT, ProviderType.OPENAI_RESPONSES, ProviderType.GOOGLE_AI_MODE -> buildJsonObject {
                    put("model", provider.model)
                    putJsonArray("messages") {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", goal)
                        })
                    }
                    put("max_tokens", 500)
                    put("stream", false)
                    put("temperature", 0.7)
                }
                ProviderType.ANTHROPIC -> buildJsonObject {
                    put("model", provider.model)
                    put("max_tokens", 500)
                    putJsonArray("messages") {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", goal)
                        })
                    }
                    put("stream", false)
                }
                ProviderType.GEMINI -> buildJsonObject {
                    putJsonArray("contents") {
                        add(buildJsonObject {
                            putJsonArray("parts") {
                                add(buildJsonObject {
                                    put("text", goal)
                                })
                            }
                        })
                    }
                    put("generationConfig", buildJsonObject {
                        put("maxOutputTokens", 500)
                        put("temperature", 0.7)
                    })
                }
            }

            val request = Request.Builder()
                .url(chatUrl)
                .header("Content-Type", "application/json")
                .let { b ->
                    when (provider.type) {
                        ProviderType.ANTHROPIC -> b.header("x-api-key", provider.effectiveApiKey(null))
                        else -> b.header("Authorization", "Bearer ${provider.effectiveApiKey(null)}")
                    }
                }
                .post(RequestBody.create(
                    body.toString(),
                    MediaType.Companion.parse("application/json")!!
                ))
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                throw RuntimeException("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body()?.string() ?: ""
            response.close()

            // Extract answer text from response
            return extractAnswer(provider.type, body)
        }
    }

    private fun extractAnswer(type: ProviderType, body: String): String {
        return try {
            val json = kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject
            when (type) {
                ProviderType.OPENAI_COMPAT, ProviderType.OPENAI_RESPONSES -> {
                    val choices = json["choices"]?.jsonArrayOrAbsent()
                    if (choices != null && choices.isNotEmpty()) {
                        choices.firstOrNull()?.jsonObjectOrAbsent()?.get("message")?.jsonObjectOrAbsent()?.get("content")?.jsonPrimitive?.content
                            ?: choices.firstOrNull()?.jsonObjectOrAbsent()?.get("delta")?.jsonObjectOrAbsent()?.get("content")?.jsonPrimitive?.content
                            ?: "No answer"
                    } else {
                        json["content"]?.jsonPrimitive?.content ?: json["output"]?.jsonPrimitive?.content ?: "No answer"
                    }
                }
                ProviderType.ANTHROPIC -> {
                    val content = json["content"]?.jsonArrayOrAbsent()
                    if (content != null && content.isNotEmpty()) {
                        content.firstOrNull()?.jsonObjectOrAbsent()?.get("text")?.jsonPrimitive?.content ?: "No answer"
                    } else {
                        "No answer"
                    }
                }
                ProviderType.GEMINI -> {
                    val candidates = json["candidates"]?.jsonArrayOrAbsent()
                    if (candidates != null && candidates.isNotEmpty()) {
                        candidates.firstOrNull()?.jsonObjectOrAbsent()?.get("content")?.jsonObjectOrAbsent()?.get("parts")?.jsonArrayOrAbsent()?.firstOrNull()?.jsonObjectOrAbsent()?.get("text")?.jsonPrimitive?.content
                            ?: "No answer"
                    } else {
                        "No answer"
                    }
                }
            }
        } catch (e: Exception) {
            "Parse error: ${e.message}. Raw: ${body.take(200)}"
        }
    }

    private fun _stateUpdate(message: String) {
        // State updates reported via ToolResult
    }
}
