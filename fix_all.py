content = open('app/src/main/java/com/androidharness/app/llm/ProviderKeyCheck.kt').read()
old = '''            ProviderType.OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE -> {
                if (authed) builder.header("Authorization", "$apiKey")
                "$base/chat/completions" to buildJsonObject {
                    put("model", config.model)
                    put(if (OpenAiCompatProvider.usesMaxCompletionTokens(config.baseUrl, config.model))
                        "max_completion_tokens" else "max_tokens", MAX_OUTPUT_TOKENS)
                    putJsonArray("messages") { add(userMessage()) }
                }
            }
            }
            ProviderType.OPENAI_RESPONSES -> {'''
new = '''            ProviderType.OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE -> {
                if (authed) builder.header("Authorization", "$apiKey")
                "$base/chat/completions" to buildJsonObject {
                    put("model", config.model)
                    put(if (OpenAiCompatProvider.usesMaxCompletionTokens(config.baseUrl, config.model))
                        "max_completion_tokens" else "max_tokens", MAX_OUTPUT_TOKENS)
                    putJsonArray("messages") { add(userMessage()) }
                }
            }
            ProviderType.OPENAI_RESPONSES -> {'''
if old in content:
    content = content.replace(old, new)
    open('app/src/main/java/com/androidharness/app/llm/ProviderKeyCheck.kt', 'w').write(content)
    print('Fixed ProviderKeyCheck.kt')
else:
    print('Pattern not found in ProviderKeyCheck.kt')
    lines = content.split('\n')
    for i, line in enumerate(lines):
        if 'OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE' in line:
            print(f'Line {i+1}: {repr(line)}')
