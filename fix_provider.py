content = open('app/src/main/java/com/androidharness/app/llm/ProviderKeyCheck.kt').read()

# Find the exact block
old = '''            ProviderType.OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE ->
                if (authed) builder.header("Authorization", "[redacted]                "$base/chat/completions" to buildJsonObject {
                    put("model", config.model)
                    put(if (OpenAiCompatProvider.usesMaxCompletionTokens(config.baseUrl, config.model))
                        "max_completion_tokens" else "max_tokens", MAX_OUTPUT_TOKENS)
                    putJsonArray("messages") { add(userMessage()) }
                }
            }'''

new = '''            ProviderType.OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE -> {
                if (authed) builder.header("Authorization", "$apiKey")
                "$base/chat/completions" to buildJsonObject {
                    put("model", config.model)
                    put(if (OpenAiCompatProvider.usesMaxCompletionTokens(config.baseUrl, config.model))
                        "max_completion_tokens" else "max_tokens", MAX_OUTPUT_TOKENS)
                    putJsonArray("messages") { add(userMessage()) }
                }
            }'''

if old in content:
    content = content.replace(old, new)
    open('app/src/main/java/com/androidharness/app/llm/ProviderKeyCheck.kt', 'w').write(content)
    print('Fixed!')
else:
    print('Pattern not found - trying alternative...')
    # Try with \r\n line endings
    old2 = old.replace('\n', '\r\n')
    if old2 in content:
        content = content.replace(old2, new)
        open('app/src/main/java/com/androidharness/app/llm/ProviderKeyCheck.kt', 'w').write(content)
        print('Fixed with CRLF!')
    else:
        # Debug
        lines = content.split('\n')
        for i, line in enumerate(lines):
            if 'OPENAI_COMPAT, ProviderType.GOOGLE_AI_MODE' in line:
                print(f"Found at line {i+1}")
                for j in range(max(0,i-1), min(len(lines), i+10)):
                    print(f"{j+1}: {repr(lines[j])}")
