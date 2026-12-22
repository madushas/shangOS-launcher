#!/bin/bash
# Format shell and Java sources. Install shfmt and google-java-format first.
# --write also regenerates the TUI block inlined into shangos.sh (tools/inline-tui.py), so the
# formatted tools/tui.sh and its copy stay in step.
set -euo pipefail
cd "$(dirname "$0")/.." || exit 1

MODE="${1:---check}"
case "$MODE" in --check | --write) ;; *)
    echo "usage: $0 [--check|--write]" >&2
    exit 2
    ;;
esac

command -v shfmt >/dev/null || {
    echo "format: shfmt is required (install shfmt)" >&2
    exit 1
}

# Every tracked shell script. The TUI block in shangos.sh is generated from tools/tui.sh, so both
# are formatted here and tools/inline-tui.py re-copies the block after a --write.
SHELL_FILES=()
while IFS= read -r file; do SHELL_FILES+=("$file"); done < <(git ls-files '*.sh')
if [ "${#SHELL_FILES[@]}" -eq 0 ]; then SHELL_FILES=(build.sh shangos.sh test/run.sh docs/setup.sh tools/*.sh); fi
SHFMT=(shfmt -i 4 -ci)
JAVA=(google-java-format --aosp)
if [ "$MODE" = "--check" ]; then
    SHFMT+=(--diff)
    JAVA+=(--dry-run --set-exit-if-changed)
else
    SHFMT+=(-w)
    JAVA+=(-i)
fi

"${SHFMT[@]}" "${SHELL_FILES[@]}"
if [ "$MODE" = "--write" ]; then
    python3 tools/inline-tui.py
    "${SHFMT[@]}" shangos.sh
fi

# The Java sources were formatted with google-java-format 1.18 or older. From 1.19 it wraps Javadoc
# and reflows lines differently, which would rewrite almost every file for no reason. So the Java
# check runs only with a formatter that matches the tree's style; force it with SHANGOS_JAVA_FORMAT=1
# (then expect a large diff, or reformat deliberately).
GJF_VERSION=""
if command -v google-java-format >/dev/null; then
    GJF_VERSION="$(google-java-format --version 2>&1 | sed -n 's/.*Version \([0-9][0-9.]*\).*/\1/p' | head -1)"
fi
GJF_NEW="$(awk -F. -v v="$GJF_VERSION" 'BEGIN { split(v, a); print (a[1] > 1 || (a[1] == 1 && a[2] >= 19)) ? 1 : 0 }')"
if { [ -z "$GJF_VERSION" ] || [ "$GJF_NEW" = 1 ]; } && [ "${SHANGOS_JAVA_FORMAT:-0}" != 1 ]; then
    echo "format: google-java-format ${GJF_VERSION:-not installed} formats differently from the tree's style; Java check skipped (SHANGOS_JAVA_FORMAT=1 forces it)"
else
    command -v google-java-format >/dev/null || {
        echo "format: google-java-format is required when SHANGOS_JAVA_FORMAT=1" >&2
        exit 1
    }
    # Portable replacement for `mapfile -t` (macOS ships bash 3.2, which has no mapfile).
    JAVA_FILES=()
    while IFS= read -r file; do JAVA_FILES+=("$file"); done < <(find src test tools -name '*.java' | sort)
    [ "${#JAVA_FILES[@]}" -eq 0 ] || "${JAVA[@]}" "${JAVA_FILES[@]}"
fi
echo "Format checks passed."
