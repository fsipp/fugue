#!/usr/bin/env bash
# Push a local fugue.properties to the watch for testing (debug builds only).
#
# Usage:
#   ./scripts/push-config.sh [path/to/fugue.properties]
#
# The file is written to the app's internal storage via `adb run-as`
# (works on all Android versions for debuggable builds), then the app is
# force-stopped so the config is re-read on next launch.

set -euo pipefail

CONFIG="${1:-fugue.properties}"
PKG="fr.fugue.wear"

if [[ ! -f "$CONFIG" ]]; then
    echo "Config file not found: $CONFIG" >&2
    echo "Copy fugue.properties.example to fugue.properties and fill in your credentials first." >&2
    exit 1
fi

if command -v adb >/dev/null 2>&1; then
    ADB="adb"
elif [[ -n "${ANDROID_HOME:-}" && -x "$ANDROID_HOME/platform-tools/adb" ]]; then
    ADB="$ANDROID_HOME/platform-tools/adb"
elif [[ -x "$HOME/Android/Sdk/platform-tools/adb" ]]; then
    ADB="$HOME/Android/Sdk/platform-tools/adb"
else
    echo "adb not found. Set ANDROID_HOME or add platform-tools to PATH." >&2
    exit 1
fi

echo "Pushing $CONFIG to $PKG (internal storage)..."
"$ADB" shell run-as "$PKG" sh -c 'cat > files/fugue.properties' < "$CONFIG"
"$ADB" shell am force-stop "$PKG" >/dev/null 2>&1 || true
echo "Done. Relaunch Fugue on the watch: it will sign in from the file."
echo "To remove the file config: $ADB shell run-as $PKG rm files/fugue.properties"
