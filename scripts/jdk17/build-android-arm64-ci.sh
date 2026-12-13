#!/usr/bin/env bash
set -euo pipefail

# Full OpenJDK 17 Android/ARM64 build experiment.
# Source and Android patch inputs are pinned; output is evidence only and is
# deliberately not copied into the AppStudio APK.
: "${GITHUB_WORKSPACE:?}"
WORK="$GITHUB_WORKSPACE/android-openjdk"
mkdir -p "$WORK"
cd "$WORK"

export CI=true
export TARGET_VERSION=17
export TARGET=aarch64-linux-android
export TARGET_JDK=aarch64
export JVM_VARIANTS=server
export JDK_DEBUG_LEVEL=release
export BUILD_FREETYPE_VERSION=2.10.0
export NDK_VERSION=r29
export NDK_REVISION=29.0.14206865
export ANDROID_NDK_HOME="$WORK/android-ndk-r29"

curl --fail --location --retry 3 \
  https://dl.google.com/android/repository/android-ndk-r29-linux.zip \
  --output "$RUNNER_TEMP/android-ndk-r29-linux.zip"
unzip -q "$RUNNER_TEMP/android-ndk-r29-linux.zip" -d "$WORK"
grep -qxF "Pkg.Revision = $NDK_REVISION" "$ANDROID_NDK_HOME/source.properties"

git init .
git remote add origin https://github.com/MDTCopper/android-openjdk.git
git fetch --depth 1 origin e2b02bbc3d4c426f8895560d33eff76df2031ef3
git checkout --detach FETCH_HEAD
test "$(git rev-parse HEAD)" = "e2b02bbc3d4c426f8895560d33eff76df2031ef3"

# Build the exact prerequisite library versions used by the pinned port.
./3_getlibs.sh
./4_buildlibs.sh

# Replace the upstream script's moving JDK 17 branch with AppStudio's tested pin.
git init openjdk-17
git -C openjdk-17 remote add origin https://github.com/openjdk/jdk17u.git
git -C openjdk-17 fetch --depth 1 origin 8ea73158afc9f2c62f72df68beb8723032bf695e
git -C openjdk-17 checkout --detach FETCH_HEAD
test "$(git -C openjdk-17 rev-parse HEAD)" = "8ea73158afc9f2c62f72df68beb8723032bf695e"

# 6_buildjdk.sh resets the source and applies all 26 Android patches in numeric
# order, then configures and builds the full JDK images.
bash ./6_buildjdk.sh
test -x openjdk-17/build/linux-aarch64-server-release/images/jdk/bin/java
test -x openjdk-17/build/linux-aarch64-server-release/images/jdk/bin/javac
openjdk-17/build/linux-aarch64-server-release/images/jdk/bin/java -version
openjdk-17/build/linux-aarch64-server-release/images/jdk/bin/javac -version

# Keep a concise inventory of the produced JDK and its ELF dependencies.
mkdir -p "$GITHUB_WORKSPACE/jdk17-build-evidence"
find openjdk-17/build/linux-aarch64-server-release/images/jdk -type f \
  \( -name '*.so' -o -path '*/bin/*' \) -print0 |
  while IFS= read -r -d '' f; do
    file "$f"
  done > "$GITHUB_WORKSPACE/jdk17-build-evidence/elf-inventory.txt"
