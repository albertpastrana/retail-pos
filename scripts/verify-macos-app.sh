#!/usr/bin/env bash
set -euo pipefail

app="${1:?application bundle path is required}"
architecture="${2:?architecture is required}"
root="$(cd "$(dirname "$0")/.." && pwd)"
app="$(cd "$(dirname "$app")" && pwd)/$(basename "$app")"
test -x "$app/Contents/MacOS/Retail POS"
test -x "$app/Contents/runtime/Contents/Home/bin/java"
test -x "$app/Contents/runtime/Contents/Home/lib/jspawnhelper"
test -f "$app/Contents/Resources/Retail POS.icns"
test -d "$app/Contents/app/licensing"
grep -Fxq 'java-options=-Dsun.java2d.metal=false' "$app/Contents/app/Retail POS.cfg"
grep -Fxq 'java-options=-Dsun.java2d.opengl=true' "$app/Contents/app/Retail POS.cfg"
/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Contents/Info.plist" \
  | /usr/bin/grep -qx 'com.retailpos.desktop'
file "$app/Contents/MacOS/Retail POS" | /usr/bin/grep -q "$architecture"

# Exercise a copy of the real native launcher with an isolated probe main class.
# Never start the POS against the packager's configuration or shop database.
temporary="$(mktemp -d "${TMPDIR:-/tmp}/retail-pos-macos.XXXXXX")"
trap 'rm -rf "$temporary"' EXIT
copy="$temporary/Path with spaces/Retail POS.app"
mkdir -p "$(dirname "$copy")" "$temporary/classes" "$temporary/home"
ditto "$app" "$copy"
"$JAVA_HOME/bin/javac" -d "$temporary/classes" "$root/scripts/macos/MacAppSmokeProbe.java"
"$JAVA_HOME/bin/jar" --create --file "$copy/Contents/app/package-probe.jar" -C "$temporary/classes" .
python3 - "$copy/Contents/app/Retail POS.cfg" "$temporary" <<'PY'
import pathlib
import sys

config = pathlib.Path(sys.argv[1])
text = config.read_text()
old = 'app.mainclass=com.openbravo.pos.forms.StartPOS'
assert old in text, text
text = text.replace(old, 'app.mainclass=MacAppSmokeProbe')
text = text.replace('[JavaOptions]', 'app.classpath=$APPDIR/package-probe.jar\n\n[JavaOptions]')
text += '\njava-options=-Duser.home=' + sys.argv[2] + '/home\n'
text += 'java-options=-Dpackage.probe.output=' + sys.argv[2] + '/verified\n'
config.write_text(text)
PY
(cd / && "$copy/Contents/MacOS/Retail POS")
test -f "$temporary/verified"
if [ "${MACOS_VERIFY_FINDER:-0}" = 1 ]; then
  rm "$temporary/verified"
  /usr/bin/open -n -W "$copy"
  test -f "$temporary/verified"
  echo "Finder/LaunchServices launch verified"
fi
echo "macOS native launcher verified: $architecture (isolated home, path with spaces)"
