#!/usr/bin/env bash
# Visual spike launcher: real JavaFX window on mock data.
# Usage: scripts/mock-run.sh <preset>   presets: standard | unavailable | installed-fails | empty
set -euo pipefail

preset="${1:-}"
if [ -z "$preset" ]; then
    echo "usage: $0 <standard|unavailable|installed-fails|empty>" >&2
    exit 2
fi

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

# JDK 25 is required by the enforcer and is not always the shell default.
if [ -z "${JAVA_HOME:-}" ] || ! "$JAVA_HOME/bin/java" -version 2>&1 | grep -q '"25'; then
    for candidate in \
        "$HOME/.sdkman/candidates/java/"25*tem \
        "$HOME/.sdkman/candidates/java/current" \
        "$( /usr/libexec/java_home -v 25 2>/dev/null || true )"; do
        if [ -n "$candidate" ] && [ -x "$candidate/bin/java" ] \
            && "$candidate/bin/java" -version 2>&1 | grep -q '"25'; then
            export JAVA_HOME="$candidate"
            export PATH="$JAVA_HOME/bin:$PATH"
            break
        fi
    done
fi

exec env PORTSGUI_MOCK="$preset" ./mvnw -q javafx:run
