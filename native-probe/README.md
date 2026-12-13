# AppStudio native executable probe

This is a debug-only proof of concept for testing Android's execution rules
for an Android PIE executable extracted into the app's read-only native
library directory. It is **not the Android project builder** and does not
compile user projects.

## Build and package

The Android Gradle build compiles this target with Android NDK
`27.2.12479018` and CMake for `arm64-v8a`. The generated executable is
packaged in the debug APK as:

```
lib/arm64-v8a/libappstudio_probe.so
```

The debug manifest enables `android:extractNativeLibs="true"` and exposes
`NativeProbeActivity` as a launcher activity named **آزمون اجرای Native**.
The activity executes the file from
`ApplicationInfo.nativeLibraryDir`, captures stdout/stderr, and enforces a
10-second timeout. The probe prints a success marker, machine ABI, PID and
UID.

The suffix `.so` is intentional for APK native-library extraction, but the
file must be an executable PIE ELF, not a shared library. CI verifies the
ELF type is `DYN` and verifies that the file is packaged in the debug APK.

## Verified physical-device result

The debug APK was installed and launched directly on a POCO F4 running
Android 14. The activity returned:

```
exitCode=0
APPSTUDIO_NATIVE_PROBE_OK
abi=aarch64
```

This confirms that this device can execute this ARM64 PIE from the extracted
`nativeLibraryDir` path while the host app targets API 35. It does **not**
yet prove that Gradle, Android SDK build-tools, AAPT2, D8 or apksigner can be
run locally on the device, nor that an arbitrary user project can be built.

## Reproduce on a device

Install the debug APK, then open **آزمون اجرای Native** from the launcher.
No computer or ADB connection is required. A successful result includes
`APPSTUDIO_NATIVE_PROBE_OK`, `abi=aarch64`, and `exitCode=0`.

## Standalone NDK build

For an independent ARM64 build with an installed NDK and CMake:

```bash
cmake -S native-probe -B native-probe/build-arm64 \\
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \\
  -DANDROID_ABI=arm64-v8a \\
  -DANDROID_PLATFORM=android-24 \\
  -DCMAKE_BUILD_TYPE=Release
cmake --build native-probe/build-arm64 --config Release
```

Build separately for every ABI AppStudio intends to support.

## Safety and scope

Do not copy the executable to `filesDir` and execute it from there. Keep
this diagnostic probe out of release builds. The successful probe is only
the first platform-compatibility milestone; an on-device offline APK builder
still needs a compatible local Java runtime, Gradle distribution, Android
platform and build-tools, plugin/dependency artifacts, and signing tools.
Those components must be bundled or provisioned locally before claiming
fully offline project builds.

## On-device build readiness diagnostics

The AppStudio export panel now includes **بررسی ابزارهای ساخت آفلاین روی گوشی**.
It checks for the expected local Java launcher, Gradle 8.9 distribution,
Android 35 platform, Build Tools executables, and cached Android Gradle Plugin
8.7.3 under the app-private `filesDir/toolchain` layout.

This is deliberately a presence check only. In particular, standard Android
SDK Build Tools are normally host-platform binaries and cannot be assumed to
run on Android/ARM64 merely because their files exist. The Java runtime,
Gradle launcher, AAPT2, APK signer and ZIP aligner must each be Android/ARM64
compatible and verified by actually invoking them on-device. At present,
AppStudio does not bundle these components and does not claim that offline
APK compilation is available.
