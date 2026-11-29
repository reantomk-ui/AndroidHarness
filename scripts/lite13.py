#!/usr/bin/env python3
"""lite13: size-reduced AndroidHarness APK built on GitHub Actions.

mode=recon : write lite13-report.txt with the facts needed to patch the tree.
mode=build : (later) patch the tree and build :app:assembleRelease.
"""
import pathlib
import subprocess
import sys

MODE = (sys.argv[1] if len(sys.argv) > 1 else "recon").strip()
ROOT = pathlib.Path(__file__).resolve().parents[1]
REPORT = ROOT / "lite13-report.txt"

rep = []


def add(line=""):
    rep.append(str(line))


def sh(cmd):
    r = subprocess.run(cmd, shell=True, cwd=ROOT, capture_output=True, text=True)
    return (r.stdout + r.stderr).strip()


def recon():
    add("# lite13 recon")
    add("## asset sizes (KiB)")
    add(sh("du -sk app/src/main/assets/* | sort -rn | head -25"))
    add("## mlkit / OCR files")
    add(sh("grep -ril 'com.google.mlkit' app/src | head -40"))
    add("## mlkit call sites")
    add(sh("grep -rn -e mlkit -e TextRecognition -e InputImage app/src/main/java --include=*.kt | head -50"))
    add("## editor-tools / engine.js refs")
    add(sh("grep -rn -e 'editor-tools' -e 'engine.js' app/src/main/java --include=*.kt | head -40"))
    add("## asset loading API used")
    add(sh("grep -rn -e 'WebViewAssetLoader' -e 'appassets' -e 'assets.open' -e 'readAsset' -e 'loadDataWithBaseURL' app/src/main/java --include=*.kt | head -40"))
    add("## mermaid / katex refs")
    add(sh("grep -rn -e mermaid -e katex app/src/main/java --include=*.kt | head -40"))
    add("## learn guide refs")
    add(sh("grep -rn -e 'learn/guide' -e 'guide-' app/src/main/java --include=*.kt | head -20"))
    add("## learn assets present")
    add(sh("ls app/src/main/assets/learn | head -40"))
    add("## termux refs")
    add(sh("grep -rn -e 'com.termux' -e Termux app/src/main/java app/src/main/AndroidManifest.xml | head -30"))
    add("## terminal wiring")
    add(sh("grep -rn -e InteractiveTerminalManager -e 'TerminalSession' -e 'libharness_pty' -e 'Pty(' app/src/main/java --include=*.kt | head -40"))
    add("## native libs loaded")
    add(sh("grep -rn -e loadLibrary -e nativeStart app/src/main/java --include=*.kt | head -25"))
    add("## composer ime/keyboard lines")
    add(sh("grep -n -e imeAction -e WindowInsets -e isImeVisible -e ImeAction -e KeyboardOptions -e keyboard -e Keyboard app/src/main/java/com/androidharness/app/ui/chat/components/MessageComposer.kt | head -60"))
    add("## extra keys")
    add(sh("grep -rn ExtraKeys app/src/main/java | head -20"))
    add("## build.gradle.kts relevant blocks")
    add(sh("grep -n -B2 -A8 -e 'androidResources' -e 'resConfigs' -e 'signingConfigs' -e 'packaging {' app/build.gradle.kts | head -70"))
    add("## heavy dependencies")
    add(sh("grep -n -e mlkit -e 'material-icons-extended' -e backdrop -e sora app/build.gradle.kts | head -20"))
    add("## terminal/pty file sizes")
    add(sh("wc -l app/src/main/java/com/androidharness/app/terminal/*.kt app/src/main/java/com/androidharness/app/ui/terminal/*.kt"))
    add("## cpp sources")
    add(sh("ls -la app/src/main/cpp | head -20"))


def build():
    add("# lite13 build (not implemented yet)")
    add(sh("echo pending"))


if MODE == "build":
    build()
else:
    recon()

REPORT.write_text("\n".join(rep) + "\n")
print("\n".join(rep))
print("REPORT WRITTEN", REPORT)
