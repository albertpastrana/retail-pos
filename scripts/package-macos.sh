#!/usr/bin/env bash
set -euo pipefail

version="${1:?version is required, for example 3.2.0}"
version="${version#v}"
architecture="${2:-$(uname -m)}"
case "$architecture" in
  arm64|x86_64) ;;
  *) echo "Unsupported architecture: $architecture" >&2; exit 2 ;;
esac
if [ "$(uname -s)" != Darwin ] || [ "$(uname -m)" != "$architecture" ]; then
  echo "Build the macOS app on a Mac with the target architecture: $architecture" >&2
  exit 2
fi

root="$(cd "$(dirname "$0")/.." && pwd)"
jdk="${JAVA_HOME:?JAVA_HOME must point to a Java 21 JDK}"
case "$("$jdk/bin/jpackage" --version)" in
  21.*) ;;
  *) echo "Java 21 jpackage is required" >&2; exit 1 ;;
esac
# CFBundleShortVersionString accepts numeric versions, not release-candidate suffixes.
bundle_version="${version%%-*}"
bundle_version="${bundle_version%%+*}"
if [[ ! "$bundle_version" =~ ^[1-9][0-9]*(\.[0-9]+){0,2}$ ]]; then
  echo "Expected a numeric major[.minor[.patch]] version with a positive major: $version" >&2
  exit 2
fi

work="$root/build/macos-app-$architecture"
dist="$root/dist"
rm -rf "$work"
mkdir -p "$work/input" "$work/images" "$work/dmg" "$work/RetailPOS.iconset" "$dist"
cp "$root/build/jar/retail-pos.jar" "$root/build/jar/locales.jar" "$work/input/"
# jpackage adds the input directory's jars to the launcher classpath.
cp "$root"/build/runtime-libs/*.jar "$work/input/"
cp "$root/logging.properties" "$work/input/"
cp -R "$root/licensing" "$work/input/"

"$jdk/bin/jlink" --add-modules ALL-MODULE-PATH --strip-debug \
  --no-man-pages --no-header-files --compress=2 --output "$work/runtime"
test -x "$work/runtime/bin/java"
chmod 755 "$work/runtime/lib/jspawnhelper"

"$jdk/bin/java" -Djava.awt.headless=true --class-path "$root/build/runtime-libs/*" \
  "$root/scripts/macos/RenderMacIcon.java" \
  "$root/design-system/assets/Logo/retail-pos-app-icon.svg" "$work/RetailPOS.iconset"
iconutil -c icns "$work/RetailPOS.iconset" -o "$work/RetailPOS.icns"

"$jdk/bin/jpackage" --type app-image --name "Retail POS" \
  --dest "$work/images" --input "$work/input" \
  --main-jar retail-pos.jar --main-class com.openbravo.pos.forms.StartPOS \
  --app-version "$bundle_version" --vendor "Retail POS" \
  --description "Retail point of sale" --mac-package-identifier com.retailpos.desktop \
  --icon "$work/RetailPOS.icns" --runtime-image "$work/runtime" \
  --java-options '-Ddirname.path=$APPDIR' \
  --java-options '-Djava.util.logging.config.file=$APPDIR/logging.properties' \
  --java-options '-Dretailpos.macosApp=true' \
  --java-options '-Dsun.java2d.metal=false' \
  --java-options '-Dsun.java2d.opengl=true' \
  --java-options '-Dapple.awt.application.name="Retail POS"'

bash "$root/scripts/verify-macos-app.sh" "$work/images/Retail POS.app" "$architecture"

"$jdk/bin/jpackage" --type dmg --name "Retail POS" --dest "$work/dmg" \
  --app-image "$work/images/Retail POS.app" --app-version "$bundle_version" \
  --vendor "Retail POS" --icon "$work/RetailPOS.icns"
artifact="$dist/RetailPOS-${version}-macos-${architecture}.dmg"
mv "$work/dmg/Retail POS-${bundle_version}.dmg" "$artifact"
(cd "$dist" && shasum -a 256 "$(basename "$artifact")" > "$(basename "$artifact").sha256")
echo "Application: $work/images/Retail POS.app"
echo "Disk image: $artifact"
