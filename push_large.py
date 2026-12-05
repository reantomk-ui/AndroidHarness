import subprocess, sys, base64, json, os, tempfile

def push_file(path, message):
    with open(path, 'rb') as f:
        content = base64.b64encode(f.read()).decode()
    
    result = subprocess.run(
        ['gh', 'api', f'repos/reantomk-ui/AndroidHarness/contents/{path}?ref=main'],
        capture_output=True, text=True
    )
    if result.returncode != 0:
        print(f"  SKIP (not on GitHub): {path}")
        return
    data = json.loads(result.stdout)
    sha = data.get('sha')
    if not sha:
        print(f"  SKIP (no sha): {path}")
        return
    
    payload = json.dumps({'message': message, 'content': content, 'sha': sha, 'branch': 'main'})
    tf_path = f"/storage/emulated/0/rules/push_payload_{os.path.basename(path)}.json"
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

for path in sys.argv[1:]:
    push_file(path, f"Update {path}")
