#!/bin/sh
# Verify launcher arguments without starting Java or connecting to a database.
set -eu
root="$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)"
temporary="$(mktemp -d "${TMPDIR:-/tmp}/retail-pos-launcher.XXXXXX")"
trap 'rm -rf "$temporary"' EXIT
mkdir -p "$temporary/Path with spaces" "$temporary/bin"
cp "$root/start.sh" "$temporary/Path with spaces/start.sh"
cat > "$temporary/bin/uname" <<'SH'
#!/bin/sh
printf '%s\n' "$TEST_OS"
SH
cat > "$temporary/bin/java" <<'SH'
#!/bin/sh
printf '%s\n' "$@" > "$TEST_ARGUMENTS"
SH
chmod +x "$temporary/bin/uname" "$temporary/bin/java"
export TEST_ARGUMENTS="$temporary/arguments"
export PATH="$temporary/bin:$PATH"
for TEST_OS in Darwin Linux; do
  export TEST_OS
  for runtime in system bundled; do
    if [ "$runtime" = bundled ]; then
      mkdir -p "$temporary/Path with spaces/runtime/bin" "$temporary/Path with spaces/runtime/lib"
      cp "$temporary/bin/java" "$temporary/Path with spaces/runtime/bin/java"
      touch "$temporary/Path with spaces/runtime/lib/jspawnhelper"
      chmod +x "$temporary/Path with spaces/runtime/lib/jspawnhelper"
    fi
    sh "$temporary/Path with spaces/start.sh"
    if [ "$TEST_OS" = Darwin ]; then
      grep -Fxq -- '-Dsun.java2d.metal=false' "$TEST_ARGUMENTS"
      grep -Fxq -- '-Dsun.java2d.opengl=true' "$TEST_ARGUMENTS"
    elif grep -q 'sun.java2d' "$TEST_ARGUMENTS"; then
      echo "macOS rendering options leaked to $TEST_OS" >&2
      exit 1
    fi
    grep -Fxq -- "-Ddirname.path=$temporary/Path with spaces/" "$TEST_ARGUMENTS"
    grep -Fxq 'com.openbravo.pos.forms.StartPOS' "$TEST_ARGUMENTS"
    echo "Launcher verified: $TEST_OS ($runtime runtime, path with spaces)"
    if [ "$runtime" = bundled ]; then
      rm -rf "$temporary/Path with spaces/runtime"
    fi
  done
done
