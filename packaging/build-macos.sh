#!/usr/bin/env bash
# Build the macOS application bundle and DMG for Ports GUI.
#
# Reuses the existing javafx:jlink runtime image (pom.xml), enforces the jlink
# size gate, then wraps it with jpackage. Signing and notarization are opt-in
# through environment variables; an unsigned local build is the default.
#
#   bash packaging/build-macos.sh
#
# Env: APP_VERSION, DIST, CODESIGN_IDENTITY, NOTARY_PROFILE
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIST="${DIST:-$ROOT/target/dist}"
MAIN_MODULE="com.drfits.ports.portsgui"
MAIN_CLASS="com.drfits.ports.portsgui.Launcher"
APP_NAME="ports-gui"
BUNDLE_NAME="Ports GUI"
DISPLAY_NAME="Ports GUI"
BUNDLE_ID="com.drfits.ports.portsgui"
JLINK_GATE_MB=75
JLINK_IMAGE="$ROOT/target/ports-gui"
ICON_SOURCE="$ROOT/src/main/resources/com/drfits/ports/portsgui/icons/app-icon.png"
ICON_DIR="$ROOT/target/packaging"
ICON="$ICON_DIR/ports-gui.icns"

case "$DIST" in
  /*) ;;
  *) DIST="$ROOT/$DIST" ;;
esac

fail() {
  echo "[package] error: $*" >&2
  exit 1
}

info() {
  echo "[package] $*"
}

[ "$(uname -s)" = "Darwin" ] || fail "macOS required (jpackage .app/.dmg target)"
command -v jpackage >/dev/null 2>&1 || fail "jpackage not found; use a JDK 25 toolchain that ships it"
command -v sips >/dev/null 2>&1 || fail "sips not found"
command -v iconutil >/dev/null 2>&1 || fail "iconutil not found"

# --- version -----------------------------------------------------------------
if [ -n "${APP_VERSION:-}" ]; then
  VERSION="$APP_VERSION"
else
  VERSION="$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' "$ROOT/pom.xml" | head -n 1)"
  [ -n "$VERSION" ] || fail "cannot read project version from pom.xml"
  VERSION="${VERSION%%-*}" # 0.1.0-SNAPSHOT -> 0.1.0
fi
case "$VERSION" in
  ''|*[!0-9.]*) fail "app version must be numeric (1, 1.2 or 1.2.3), got '$VERSION'" ;;
esac
# jpackage's macOS bundler rejects an app version whose first number is zero.
# Pre-1.0 builds keep the minor and patch and map 0.x.y to bundle version 1.x.y.
BUNDLE_VERSION="$VERSION"
case "$BUNDLE_VERSION" in
  0.*) BUNDLE_VERSION="1.${BUNDLE_VERSION#0.}" ;;
esac
info "version $VERSION (bundle version $BUNDLE_VERSION)"

# --- jlink runtime image -----------------------------------------------------
info "building jlink runtime image"
(cd "$ROOT" && ./mvnw -q -DskipTests javafx:jlink)
[ -d "$JLINK_IMAGE" ] || fail "jlink image missing at $JLINK_IMAGE"

JLINK_MB="$(du -sm "$JLINK_IMAGE" | awk '{print $1}')"
info "jlink image: ${JLINK_MB} MB (gate ${JLINK_GATE_MB} MB)"
if [ "$JLINK_MB" -gt "$JLINK_GATE_MB" ]; then
  fail "jlink image ${JLINK_MB} MB exceeds the ${JLINK_GATE_MB} MB gate"
fi

# --- icon --------------------------------------------------------------------
[ -f "$ICON_SOURCE" ] || fail "icon source missing at $ICON_SOURCE"
ICONSET="$ICON_DIR/ports-gui.iconset"
rm -rf "$ICONSET" "$ICON"
mkdir -p "$ICONSET"
for size in 16 32 128 256 512; do
  sips -z "$size" "$size" "$ICON_SOURCE" --out "$ICONSET/icon_${size}x${size}.png" >/dev/null
  sips -z "$((size * 2))" "$((size * 2))" "$ICON_SOURCE" \
    --out "$ICONSET/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns "$ICONSET" -o "$ICON"
info "icon: $ICON"

# --- app image ---------------------------------------------------------------
APP_BUNDLE="$DIST/$BUNDLE_NAME.app"
DMG="$DIST/$APP_NAME-$VERSION.dmg"
rm -rf "$APP_BUNDLE" "$DIST/$APP_NAME.app" "$DMG"
mkdir -p "$DIST"

# jpackage writes its own launcher config and does not inherit the jlink
# launcher flags, so the pom.xml javafx-maven-plugin JVM options are repeated
# here. Keep this list in sync with pom.xml.
info "building app image"
jpackage \
  --type app-image \
  --name "$BUNDLE_NAME" \
  --app-version "$BUNDLE_VERSION" \
  --mac-package-name "$DISPLAY_NAME" \
  --mac-package-identifier "$BUNDLE_ID" \
  --module "$MAIN_MODULE/$MAIN_CLASS" \
  --runtime-image "$JLINK_IMAGE" \
  --dest "$DIST" \
  --icon "$ICON" \
  --java-options "-Xms16m" \
  --java-options "-Xmx128m" \
  --java-options "-Xss512k" \
  --java-options "-XX:ActiveProcessorCount=2" \
  --java-options "-XX:+UseSerialGC" \
  --java-options "-XX:MinHeapFreeRatio=5" \
  --java-options "-XX:MaxHeapFreeRatio=20" \
  --java-options "-XX:SoftRefLRUPolicyMSPerMB=200" \
  --java-options "-Dprism.maxvram=67108864" \
  --java-options "-XX:MaxMetaspaceSize=64m" \
  --java-options "-XX:ReservedCodeCacheSize=48m" \
  --java-options "-XX:+ExitOnOutOfMemoryError" \
  --java-options "--enable-native-access=com.drfits.ports.portsgui,javafx.graphics"

LAUNCHER="$APP_BUNDLE/Contents/MacOS/$BUNDLE_NAME"
[ -f "$LAUNCHER" ] || fail "launcher missing at $LAUNCHER"
[ -x "$LAUNCHER" ] || fail "launcher is not executable at $LAUNCHER"
# Finder and the Dock label come from CFBundleDisplayName, then from the bundle
# file name. jpackage writes CFBundleName from --mac-package-name only, so pin
# the display name as well.
PLIST="$APP_BUNDLE/Contents/Info.plist"
/usr/libexec/PlistBuddy -c "Delete :CFBundleDisplayName" "$PLIST" >/dev/null 2>&1 || true
/usr/libexec/PlistBuddy -c "Add :CFBundleDisplayName string $DISPLAY_NAME" "$PLIST"
# jpackage ad-hoc signs the app image, so editing Info.plist invalidates that
# signature and Gatekeeper refuses the app. Re-sign ad-hoc here; the optional
# Developer ID signature below replaces it.
codesign --force --deep --sign - "$APP_BUNDLE"
codesign --verify --deep --strict "$APP_BUNDLE"
info "app: $APP_BUNDLE ($(du -sh "$APP_BUNDLE" | awk '{print $1}'))"

# --- optional signing (before the DMG) ---------------------------------------
if [ -n "${CODESIGN_IDENTITY:-}" ]; then
  info "signing with $CODESIGN_IDENTITY"
  codesign --deep --force --options runtime --timestamp \
    --sign "$CODESIGN_IDENTITY" "$APP_BUNDLE"
  codesign --verify --deep --strict --verbose=2 "$APP_BUNDLE"
else
  info "unsigned build: set CODESIGN_IDENTITY to sign, Gatekeeper will warn"
fi

# --- dmg ---------------------------------------------------------------------
# jpackage builds a DMG with a generic volume icon and no way to style it, so the
# image is built here: the bundle, the Applications link and a volume icon.
info "building dmg"
STAGE="$ROOT/target/dmg-stage"
RW_DMG="$DIST/$APP_NAME-$BUNDLE_VERSION-rw.dmg"
rm -rf "$STAGE" "$DMG" "$RW_DMG"
mkdir -p "$STAGE"
ditto "$APP_BUNDLE" "$STAGE/$BUNDLE_NAME.app"
ln -s /Applications "$STAGE/Applications"
cp "$ICON" "$STAGE/.VolumeIcon.icns"
hdiutil create -quiet -volname "$DISPLAY_NAME" -srcfolder "$STAGE" \
  -fs HFS+ -format UDRW -ov "$RW_DMG"
MOUNT_POINT="$ROOT/target/dmg-mount"
rm -rf "$MOUNT_POINT"
mkdir -p "$MOUNT_POINT"
hdiutil attach -quiet -nobrowse -noautoopen -mountpoint "$MOUNT_POINT" "$RW_DMG"
# Finder shows .VolumeIcon.icns only when the volume carries the custom-icon bit.
SetFile -a C "$MOUNT_POINT"
hdiutil detach -quiet "$MOUNT_POINT"
hdiutil convert "$RW_DMG" -format UDZO -o "$DMG" -quiet
rm -rf "$RW_DMG" "$STAGE" "$MOUNT_POINT"
[ -f "$DMG" ] || fail "dmg missing at $DMG"
info "dmg: $DMG ($(du -sh "$DMG" | awk '{print $1}'))"

# --- optional notarization ---------------------------------------------------
if [ -n "${NOTARY_PROFILE:-}" ]; then
  info "notarizing with keychain profile $NOTARY_PROFILE"
  xcrun notarytool submit "$DMG" --keychain-profile "$NOTARY_PROFILE" --wait
  xcrun stapler staple "$DMG"
  info "notarization stapled"
else
  info "not notarized: set NOTARY_PROFILE after xcrun notarytool store-credentials"
fi

info "done"
