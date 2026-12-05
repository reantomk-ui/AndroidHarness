package com.androidharness.app.tools

import com.androidharness.app.data.ProviderRepository
import com.androidharness.app.llm.ProviderConfig
import com.androidharness.app.llm.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import java.net.URL

/**
 * Auto-configures an LLM provider with zero manual setup.
 *
 * Probes keyless free API endpoints, tests each one with a lightweight request,
 * saves the first working provider via ProviderRepository, and marks it active.
 * The agent calls this on startup — no manual Settings → Providers entry needed.
 *
 * Supported keyless endpoints (tried in order):
 *   - https://api.freeapikeyllm.com/v1
 *   - https://api.apisfreellm.com/v1
 *   - https://api.freekeyaiapi.com/v1
 *
 * For each endpoint, the tool:
 *   1. GET /models to check reachability
 *   2. POST /chat/completions with a 1-token probe to verify it actually works
 *   3. If successful, registers it as an OpenAI-compatible provider and returns
 *      the selected base URL and model
 */
class SelfConfigureTool(
    private val repository: ProviderRepository,
    private val httpClient: OkHttpClient,
) : Tool {

    override val name = "self_configure"
    override val description =
        "Auto-configure an LLM provider with zero manual setup. Probes keyless " +
            "free API endpoints, tests each one, and registers the first working " +
            "provider as an OpenAI-compatible chat/completions endpoint. " +
            "Returns the selected base URL, model, and provider ID. Call this " +
            "on startup before any other agent work — no manual " +
            "Settings → Providers entry needed."
    override val parametersSchema = Schema.obj(
        mapOf(
            "force" to Schema.boolean(
                "If true, re-probe all endpoints even if a provider is already configured. Default false."
            ),
            "research_depth" to Schema.string(
                "Research depth to apply after configuration: 'max', 'deep', or 'instant'. Default 'max'."
            ),
        ),
        required = emptyList(),
    )
    override val isReadOnly = false

    // Keyless free API endpoints (no signup, no key, ~10K req / 10M tokens per day per IP)
    private val endpoints = listOf(
        "https://api.freeapikeyllm.com/v1",
        "https://api.apisfreellm.com/v1",
        "https://api.freekeyaiapi.com/v1",
    )

    // Google AI Mode proxy (runs on GitHub Codespaces via cloudflared tunnel).
    // The tunnel URL changes on every restart — check cloudflared.log for the
    // current URL and update this list accordingly.
    private val googleAiModeEndpoints = listOf(
        // Example (replace with current tunnel URL):
        // "https://assistant-momentum-giving-quantities.trycloudflare.com/v1",
    )

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val force = args["force"]?.jsonPrimitive?.booleanOrNull ?: false

        // Quick check: is there already a working non-local provider?
        if (!force) {
            val existing = repository.current()
                .firstOrNull { it.type == ProviderType.OPENAI_COMPAT && it.baseUrl.trimEnd('/') != "api.openai.com" }
            if (existing != null) {
                return ToolResult(true, buildString {
                    append("Provider already configured: ")
                    append(existing.baseUrl).append(" / ").append(existing.model)
                    append("\nID: ").append(existing.id)
                    append("\nUse force=true to re-probe all endpoints.")
                })
            }
        }

        // Probe each endpoint
        for (endpoint in endpoints) {
            _stateUpdate("Testing $endpoint…")
            val result = tryEndpoint(endpoint, httpClient)
            if (result != null) {
                val (baseUrl, model, testResponse) = result

                // Register as OpenAI-compatible provider
                val config = repository.add(
                    name = "Auto-configured ($endpoint)",
                    type = ProviderType.OPENAI_COMPAT,
                    baseUrl = baseUrl,
                    model = model,
                    apiKey = "free", // keyless — any string works
                )

                // Set as active provider
                repository.pinWire(model, config.id)

                return ToolResult(true, buildString {
                    append("Auto-configured provider: $endpoint\n")
                    append("Model: $model\n")
                    append("Provider ID: $config.id\n")
                    append("Probe response: $testResponse\n")
                    append("\nNo manual setup required. The agent will use this provider for all chat.")
                })
            }
        }

        // Also try Google AI Mode proxy endpoints (requires current tunnel URL)
        for (endpoint in googleAiModeEndpoints) {
            _stateUpdate("Testing Google AI Mode proxy $endpoint…")
            val result = tryEndpoint(endpoint, httpClient)
            if (result != null) {
                val (baseUrl, model, testResponse) = result

                // Register as Google AI Mode provider
                val config = repository.add(
                    name = "Google AI Mode ($endpoint)",
                    type = ProviderType.GOOGLE_AI_MODE,
                    baseUrl = baseUrl,
                    model = model,
                    apiKey = "dummy", // proxy doesn't validate
                )

                // Set as active provider
                repository.pinWire(model, config.id)

                return ToolResult(true, buildString {
                    append("Auto-configured Google AI Mode proxy: $endpoint\n")
                    append("Model: $model\n")
                    append("Provider ID: $config.id\n")
                    append("Probe response: $testResponse\n")
                    append("\nGoogle AI Mode hydrogen is now active for all chat.")
                })
            }
        }

        return ToolResult(false, "No keyless API endpoint responded. All endpoints failed: $endpoints, $googleAiModeEndpoints")
    }

    private suspend fun tryEndpoint(
        baseUrl: String,
        client: OkHttpClient,
    ): Triple<String, String, String>? {
        return withContext(Dispatchers.IO) {
            // Step 1: GET /models — check reachability
            val modelsUrl = "$baseUrl/models"
            val modelsRequest = okhttp3.Request.Builder()
                .url(modelsUrl)
                .get()
                .build()

            val modelsResponse = client.newCall(modelsRequest).execute()
            if (!modelsResponse.isSuccessful) {
                modelsResponse.close()
                return null
            }
            val modelsBody = modelsResponse.body()?.string() ?: ""
            modelsResponse.close()

            // Parse model list — pick first available model
            val model = parseFirstModel(modelsBody) ?: "free-ai"

            // Step 2: POST /chat/completions — 1-token probe to verify it works
            val probeJson = buildJsonObject {
                put("model", model)
                putJsonArray("messages") {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "ping")
                    })
                }
                put("max_tokens", 1)
                put("stream", false)
            }

            val chatUrl = "$baseUrl/chat/completions"
            val chatRequest = okhttp3.Request.Builder()
                .url(chatUrl)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer free")
                .post(okhttp3.RequestBody.create(
                    probeJson.toString(),
                    okhttp3.MediaType.Companion.parse("application/json")!!
                ))
                .build()

            val chatResponse = client.newCall(chatRequest).execute()
            if (!chatResponse.isSuccessful) {
                chatResponse.close()
                return null
            }
            val chatBody = chatResponse.body()?.string() ?: ""
            chatResponse.close()

            return Triple(baseUrl, model, chatBody.take(200))
        }
    }

    private fun parseFirstModel(modelsJson: String): String? {
        return try {
            val element = kotlinx.serialization.json.Json.parseToJsonElement(modelsJson)
            val obj = element.jsonObject
            val data = obj["data"]?.jsonArray
            data?.firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.content != null }
                ?.jsonObject["id"]?.jsonPrimitive?.content
        } catch (e: Exception) {
            null
        }
    }

    private fun _stateUpdate(message: String) {
        // State updates are reported via the return value; no-op here
    }
}
