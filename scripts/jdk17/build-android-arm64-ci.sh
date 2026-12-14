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

# Supply the Android devkit metadata consumed by OpenJDK configure. The
# upstream global build script normally copies this after NDK installation.
cp devkit.info.arm64 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/devkit.info"
test -s "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/devkit.info"

# Build the exact prerequisite library versions used by the pinned port.
./3_getlibs.sh
./4_buildlibs.sh

# Replace the upstream script's moving JDK 17 branch with AppStudio's tested pin.
git init openjdk-17
git -C openjdk-17 remote add origin https://github.com/openjdk/jdk17u.git
git -C openjdk-17 fetch --depth 1 origin 8ea73158afc9f2c62f72df68beb8723032bf695e
git -C openjdk-17 checkout --detach FETCH_HEAD
test "$(git -C openjdk-17 rev-parse HEAD)" = "8ea73158afc9f2c62f72df68beb8723032bf695e"

# Apply the pinned Android patch series in numeric order. The upstream
# script uses find/xargs ordering and cannot resolve the two known source
# layout drifts in this pinned OpenJDK update, so the harness owns this step.
PATCH_DIR="$WORK/patches/jre_17/android"
mapfile -t PATCHES < <(find "$PATCH_DIR" -maxdepth 1 -type f -name '*.diff' -printf '%f\n' | sort -V)
test "${#PATCHES[@]}" -eq 26
patch_failed=0
for patch in "${PATCHES[@]}"; do
  echo "Applying $patch"
  if ! git -C openjdk-17 apply --reject --whitespace=fix "$PATCH_DIR/$patch"; then
    patch_failed=1
  fi
done
if [[ "$patch_failed" -eq 1 ]]; then
  rejects="$(find openjdk-17 -type f -name '*.rej' -printf '%P\n' | sort)"
  expected="$(printf '%s\n' \
    'make/autoconf/build-aux/config.sub.rej' \
    'make/modules/jdk.jdwp.agent/Lib.gmk.rej' | sort)"
  test "$rejects" = "$expected"
  python3 - <<'PY'
from pathlib import Path
config = Path("openjdk-17/make/autoconf/build-aux/config.sub")
source = config.read_text()
marker = "while test $# -gt 0 ; do\n    case $1 in\n"
android_case = (
    "        *-android* )\n"
    "            echo $1\n"
    "            exit\n"
    "            ;;\n"
)
assert source.count(marker) == 1
assert "*-android*" not in source
config.write_text(source.replace(marker, marker + android_case, 1))

jdwp = Path("openjdk-17/make/modules/jdk.jdwp.agent/Lib.gmk")
lines = jdwp.read_text().splitlines(keepends=True)
start = next(i for i, line in enumerate(lines) if line.startswith("# JDWP_LOGGING causes"))
cflags = next(i for i in range(start, len(lines)) if "CFLAGS := $(CFLAGS_JDKLIB) -DJDWP_LOGGING," in lines[i])
lines.insert(cflags + 1, "    CXXFLAGS := $(CXXFLAGS_JDKLIB), " + chr(92) + "\n")
header = next(i for i in range(start, len(lines)) if lines[i].strip().startswith("libjdwp/export,"))
lines.insert(header + 1, "    EXTRA_SRC := java.base:libtinyiconv, " + chr(92) + "\n")
jdwp.write_text("".join(lines))
PY
  rm openjdk-17/make/autoconf/build-aux/config.sub.rej
  rm openjdk-17/make/modules/jdk.jdwp.agent/Lib.gmk.rej
  test "$(sh openjdk-17/make/autoconf/build-aux/config.sub aarch64-linux-android)" = "aarch64-linux-android"
  test "$(sh openjdk-17/make/autoconf/build-aux/config.sub aarch64-unknown-linux-android)" = "aarch64-unknown-linux-android"
  grep -Fq 'CXXFLAGS := $(CXXFLAGS_JDKLIB)' openjdk-17/make/modules/jdk.jdwp.agent/Lib.gmk
  grep -Fq 'EXTRA_SRC := java.base:libtinyiconv' openjdk-17/make/modules/jdk.jdwp.agent/Lib.gmk
fi
test -z "$(find openjdk-17 -type f -name '*.rej' -print -quit)"

# Android is classified as Linux for target CPU purposes, but Bionic does not
# provide ALSA. Keep ALSA enabled on desktop Linux only.
python3 - <<'PY'
from pathlib import Path
p = Path("openjdk-17/make/autoconf/libraries.m4")
source = p.read_text()
old = """  # Check if alsa is needed
  if test "x$OPENJDK_TARGET_OS" = xlinux; then
    NEEDS_LIB_ALSA=true
  else
    NEEDS_LIB_ALSA=false
  fi
"""
new = """  # Check if alsa is needed. Android uses the Linux target CPU model but
  # Bionic does not provide ALSA.
  if test "x$OPENJDK_TARGET_OS" = xlinux && test "x$host_os" != xandroid; then
    NEEDS_LIB_ALSA=true
  else
    NEEDS_LIB_ALSA=false
  fi
"""
assert source.count(old) == 1, "Expected exactly one JDK 17 ALSA platform check"
p.write_text(source.replace(old, new, 1))
PY


# Android's Bionic libc already exports dlvsym (API 24+). The OpenJDK
# MUSL_LIBC fallback must therefore be limited to actual musl targets.
python3 - <<'PY'
from pathlib import Path
p = Path("openjdk-17/src/hotspot/os/linux/os_linux.cpp")
source = p.read_text()
old = '''#if defined(MUSL_LIBC) || defined(__ANDROID__)
// dlvsym is not a part of POSIX
// and musl libc doesn't implement it.
static void *dlvsym(void *handle,
                    const char *symbol,
                    const char *version) {
   // load the latest version of symbol
   return dlsym(handle, symbol);
}
#endif
'''
new = old.replace('#if defined(MUSL_LIBC) || defined(__ANDROID__)', '#if defined(MUSL_LIBC) && !defined(__BIONIC__)', 1)
assert source.count(old) == 1, "Expected exactly one musl dlvsym fallback block"
p.write_text(source.replace(old, new, 1))
PY

# Prevent the upstream helper from resetting the now-patched source or
# applying the same patches a second time; leave its configure/build logic intact.
python3 - <<'PY'
from pathlib import Path
p = Path("6_buildjdk.sh")
lines = p.read_text().splitlines(keepends=True)
reset = [i for i, line in enumerate(lines) if line.strip() == "git reset --hard"]
patch = [i for i, line in enumerate(lines) if 'find ../patches/jre_${TARGET_VERSION}/android' in line]
assert len(reset) == 1, f"Expected one upstream source reset, found {len(reset)}"
assert len(patch) == 1, f"Expected one upstream Android patch command, found {len(patch)}"
lines[reset[0]] = "  # AppStudio harness already checked out and patched the pinned source.\n"
lines[patch[0]] = "  : # AppStudio harness already applied the pinned patch series.\n"
p.write_text("".join(lines))
PY

bash ./6_buildjdk.sh
JDK_IMAGE="openjdk-17/build/linux-aarch64-server-release/images/jdk"
echo "Inspecting expected JDK image: $JDK_IMAGE"
if [[ ! -d "$JDK_IMAGE" ]]; then
  echo "::error::JDK image directory was not created at $JDK_IMAGE"
  find openjdk-17/build -maxdepth 7 -type d -path '*/images/*' -print | sort || true
  find openjdk-17/build -maxdepth 9 -type f \( -path '*/bin/java' -o -path '*/bin/javac' -o -name modules -o -name jdk.compiler.jmod \) -print | sort || true
  exit 1
fi
ls -la "$JDK_IMAGE"
for required in bin/java bin/javac lib/modules lib/jmods/jdk.compiler.jmod; do
  if [[ ! -s "$JDK_IMAGE/$required" ]]; then
    echo "::error::Missing or empty JDK image entry: $JDK_IMAGE/$required"
    find "$JDK_IMAGE" -maxdepth 3 -type f -print | sort | head -200 || true
    exit 1
  fi
done
for launcher in bin/java bin/javac; do
  if [[ ! -x "$JDK_IMAGE/$launcher" ]]; then
    echo "::error::JDK launcher is not executable: $JDK_IMAGE/$launcher"
    ls -l "$JDK_IMAGE/$launcher" || true
    exit 1
  fi
done

# This is a cross-compiled Android/ARM64 image. Never execute its launchers
# on the x86_64 Ubuntu build host; inspect ELF metadata instead. Runtime
# execution must be verified separately on an Android ARM64 device.
mkdir -p "$GITHUB_WORKSPACE/jdk17-build-evidence"
: > "$GITHUB_WORKSPACE/jdk17-build-evidence/elf-inventory.txt"
for f in "$JDK_IMAGE/bin/java" "$JDK_IMAGE/bin/javac"; do
  file "$f" | tee -a "$GITHUB_WORKSPACE/jdk17-build-evidence/elf-inventory.txt"
  readelf -h "$f" | tee -a "$GITHUB_WORKSPACE/jdk17-build-evidence/elf-inventory.txt"
  readelf -h "$f" | grep -Eq 'Machine:.*AArch64'
  readelf -lW "$f" | tee -a "$GITHUB_WORKSPACE/jdk17-build-evidence/elf-inventory.txt"
done
find "$JDK_IMAGE" -type f -name '*.so' -print0 |
  while IFS= read -r -d '' f; do
    file "$f"
    readelf -h "$f" | grep -Eq 'Machine:.*AArch64'
  done >> "$GITHUB_WORKSPACE/jdk17-build-evidence/elf-inventory.txt"
