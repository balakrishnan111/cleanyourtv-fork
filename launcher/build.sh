#!/usr/bin/env bash
# Build the launcher APK without installing it on a TV.
# Usage: launcher/build.sh [gradle task ...]
#   launcher/build.sh                           assembleRelease
#   launcher/build.sh assembleDebug             assembleDebug
#   launcher/build.sh testReleaseUnitTest lintRelease assembleRelease
set -euo pipefail
cd "$(dirname "$0")"

# macOS: java_home, temurin, or Homebrew; Linux: the java on PATH.
# Gradle 8.9 needs JDK 17 (compile SDK 34, build-tools 34.0.0).
if [ -z "${JAVA_HOME:-}" ]; then
  JH="$(/usr/libexec/java_home -v 17 2>/dev/null || true)"
  if [ -n "$JH" ]; then
    case "$("$JH/bin/java" -version 2>&1 || true)" in *'version "17.'*) ;; *) JH="" ;; esac
  fi
  if [ -n "$JH" ] && [ ! -x "$JH/bin/jlink" ]; then JH=""; fi
  if [ -z "$JH" ]; then
    for jvm in /Library/Java/JavaVirtualMachines/*17*.jdk/Contents/Home; do
      if [ -d "$jvm" ] && [ -x "$jvm/bin/jlink" ]; then JH="$jvm"; break; fi
    done
  fi
  if [ -z "$JH" ] && [ -d /opt/homebrew/opt/openjdk@17 ]; then JH=/opt/homebrew/opt/openjdk@17; fi
  if [ -z "$JH" ] && [ -d /usr/local/opt/openjdk@17 ]; then JH=/usr/local/opt/openjdk@17; fi
  if [ -z "$JH" ]; then JH="$(java -XshowSettings:properties -version 2>&1 | awk '/java.home/ {print $3}')"; fi
  JAVA_HOME="$JH"
fi
export JAVA_HOME

if [ -z "$JAVA_HOME" ] || [ ! -x "$JAVA_HOME/bin/java" ]; then
  echo "ERROR: JDK 17 is required to build the launcher." >&2
  echo "Install OpenJDK 17 (e.g. 'brew install openjdk@17' or Eclipse Temurin 17)" >&2
  echo "or set JAVA_HOME to a valid JDK 17 installation." >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:$PATH"

# Android Studio's default SDK location on macOS, then on Linux, then Homebrew's command-line tools.
export ANDROID_HOME="${ANDROID_HOME:-$(for d in ~/Library/Android/sdk ~/Android/Sdk /opt/homebrew/share/android-commandlinetools /usr/local/share/android-commandlinetools; do [ -d "$d" ] && echo "$d" && break; done)}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"

if [ ! -d "$ANDROID_HOME" ]; then
  echo "ERROR: Android SDK was not found at $ANDROID_HOME." >&2
  echo "Set ANDROID_HOME to your Android SDK directory (e.g. ~/Library/Android/sdk)." >&2
  exit 1
fi
export ANDROID_HOME

# local.properties is a Java properties file, where a backslash is an escape. Forward slashes work everywhere.
[ -f local.properties ] || echo "sdk.dir=$(printf '%s' "$ANDROID_HOME" | tr '\\' '/')" > local.properties

TASKS=("$@")
[ ${#TASKS[@]} -gt 0 ] || TASKS=(assembleRelease)

echo "Building with Java: $("$JAVA_HOME/bin/java" -version 2>&1 | head -n 1)"
echo "Android SDK: $ANDROID_HOME"
echo "Running: ./gradlew ${TASKS[*]}"

./gradlew --console=plain "${TASKS[@]}"

# Locate and display output APKs if an assemble task was run
APK_FOUND=0
for apk in app/build/outputs/apk/*/*.apk; do
  if [ -f "$apk" ]; then
    APK_FOUND=1
    SIZE=$(stat -f %z "$apk" 2>/dev/null || stat -c %s "$apk" 2>/dev/null || wc -c < "$apk" | tr -d ' ')
    echo "========================================="
    echo "APK created: $apk"
    echo "Size: $SIZE bytes ($((SIZE / 1024)) KB)"
    case "$apk" in
      *release*)
        MAX_SIZE=589824 # 576 KB APK size gate
        if [ "$SIZE" -le "$MAX_SIZE" ]; then
          echo "Size gate: OK (under 576 KB)"
        else
          echo "WARNING: APK exceeds 576 KB limit ($SIZE > $MAX_SIZE bytes)"
        fi
        ;;
    esac
    echo "========================================="
  fi
done

if [ "$APK_FOUND" -eq 0 ]; then
  case " ${TASKS[*]} " in
    *"assemble"*)
      echo "WARNING: assemble completed but no APK was found in app/build/outputs/apk/" >&2
      ;;
  esac
fi

