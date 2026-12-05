import subprocess, sys, base64, json, os, tempfile

files = [
    "app/src/main/java/com/androidharness/app/agent/ThinkingSpecs.kt",
    "app/src/main/java/com/androidharness/app/data/SessionRepository.kt",
    "app/src/main/java/com/androidharness/app/data/TermuxTerminalManager.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/SettingsNavigation.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/SettingsScreen.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/SettingsHome.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/SettingsSearchCatalog.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/AgentSettingsCatalog.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/TroubleshootingSection.kt",
    "app/src/main/java/com/androidharness/app/ui/chat/RunTips.kt",
    "app/src/main/java/com/androidharness/app/ui/ChatWorkspaceScreen.kt",
    "app/src/main/java/com/androidharness/app/ui/projects/ProjectsScreen.kt",
    "app/src/main/java/com/androidharness/app/ui/AppNav.kt",
    "app/src/main/java/com/androidharness/app/ui/chat/components/MainHeader.kt",
    "app/src/main/java/com/androidharness/app/tools/SelfConfigureTool.kt",
    "app/src/main/java/com/androidharness/app/tools/ParallelAITool.kt",
    "app/src/main/java/com/androidharness/app/tools/Tool.kt",
    "app/src/main/java/com/androidharness/app/HarnessApp.kt",
    "app/src/main/java/com/androidharness/app/ui/chat/ChatScreen.kt",
    "app/src/main/java/com/androidharness/app/ui/chat/ChatViewModel.kt",
    "app/src/main/java/com/androidharness/app/ui/chat/SlashCommands.kt",
    "app/src/main/java/com/androidharness/app/ui/terminal/TermuxChatView.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/SettingsSearchTest.kt",
    "app/src/main/java/com/androidharness/app/ui/settings/SettingsNavigationTest.kt",
]

for path in files:
    if not os.path.exists(path):
        print(f"  SKIP (not found): {path}")
        continue
    with open(path, 'rb') as f:
        content = base64.b64encode(f.read()).decode()
    
    result = subprocess.run(
        ['gh', 'api', f'repos/reantomk-ui/AndroidHarness/contents/{path}?ref=main'],
        capture_output=True, text=True
    )
    if result.returncode != 0:
        print(f"  SKIP (not on GitHub): {path}")
        continue
    try:
        data = json.loads(result.stdout)
        sha = data.get('sha')
    except:
        print(f"  SKIP (parse error): {path}")
        continue
    if not sha:
        print(f"  SKIP (no sha): {path}")
        continue
    
    payload = json.dumps({'message': f'Update {path}', 'content': content, 'sha': sha, 'branch': 'main'})
    tf_path = f'/tmp/push_{os.path.basename(path)}.json'
    with open(tf_path, 'w') as tf:
        tf.write(payload)
    
    result2 = subprocess.run(
        ['gh', 'api', '-X', 'PUT', f'repos/reantomk-ui/AndroidHarness/contents/{path}',
         '--input', tf_path],
        capture_output=True, text=True
    )
    os.unlink(tf_path)
    if result2.returncode == 0:
        try:
            resp = json.loads(result2.stdout)
            print(f"  OK: {resp.get('commit', {}).get('sha', 'unknown')[:8]}")
        except:
            print(f"  OK: {result2.stdout[:80]}")
    else:
        print(f"  FAIL: {result2.stderr[:200] or result2.stdout[:200]}")
