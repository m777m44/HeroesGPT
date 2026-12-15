#!/bin/sh
# Offline tests: fake CLIs/npm; never contacts a registry or changes the real HOME.
set -eu
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT
export HOME="$root"
mkdir -p "$HOME/.npm-global/bin"
cat > "$HOME/.npm-global/bin/opencode" <<'FAKE'
#!/bin/sh
echo 'opencode test stub'
FAKE
cat > "$HOME/.npm-global/bin/npm" <<'FAKE'
#!/bin/sh
# Simulate a broken installer which reports success without placing a binary.
exit 0
FAKE
chmod +x "$HOME/.npm-global/bin/opencode" "$HOME/.npm-global/bin/npm"
installer=app/src/main/assets/linux/heroes-agents-install
sh "$installer" opencode > "$root/existing.log"
grep -q 'opencode' "$root/existing.log"
if sh "$installer" codex > "$root/missing.log" 2>&1; then
    echo 'installer accepted success without an installed binary' >&2; exit 1
fi
grep -q 'binary is not available' "$root/missing.log"
if sh "$installer" antigravity > "$root/agy.log" 2>&1; then
    echo 'Antigravity must not be represented as OpenCode' >&2; exit 1
fi
grep -q 'not OpenCode' "$root/agy.log"
echo 'CLI installer offline tests passed'
