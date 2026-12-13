# On-device offline APK build engine

## Product constraint

The generated Android project must be compiled and packaged on the user's Android device. The user's project source, signing key, and build outputs stay on that device. This design does not use GitHub Actions, a cloud builder, Firebase, or a remote build service for user projects.

The GitHub Actions workflow in this repository is only a maintainer CI check for AppStudio itself and a fixed, non-personal sample project.

## Verified baseline

- AppStudio targets Android 35 and has minSdk 24.
- A native ARM64 PIE executable packaged in the APK under `lib/arm64-v8a/` was launched successfully from `ApplicationInfo.nativeLibraryDir` on a physical POCO F4 running Android 14.
- The device test returned exit code 0 and `APPSTUDIO_NATIVE_PROBE_OK`.
- This proves that this packaging/execution path works for the small probe. It does not prove that a JDK, Gradle, AAPT2, D8, apksigner, or zipalign runs on-device.
- The current export path creates an Android Studio project ZIP. It does not yet compile that project to an APK inside AppStudio.

## Proposed local build layout

All versioned build inputs are provisioned with the AppStudio installation or stored in app-private storage after installation. No project files are uploaded.

```text
APK native libraries (read-only, extracted by PackageManager)
  lib/arm64-v8a/libappstudio_java.so       Android/ARM64 JVM launcher candidate
  lib/arm64-v8a/libappstudio_aapt2.so      Android/ARM64 AAPT2 candidate
  lib/arm64-v8a/libappstudio_zipalign.so  Android/ARM64 zipalign candidate
  lib/arm64-v8a/<required-runtime-libs>.so

App-private files
  toolchain/gradle/gradle-8.9/             Gradle distribution and libraries
  toolchain/jdk/                          JDK data/modules and configuration
  toolchain/android-sdk/platforms/         android-35/android.jar
  toolchain/android-sdk/build-tools/       D8, apksigner and support files
  toolchain/gradle-user-home/              Pre-provisioned AGP and dependency cache
  projects/<project-id>/                   User project and build outputs
```

This is a target layout, not a claim that the files are currently bundled. The Java launcher and native tools must be built specifically for Android/ARM64 and tested with their complete dynamic-library dependencies. Desktop Linux SDK binaries and Termux binaries copied into writable app storage must not be assumed executable on Android 14 with targetSdk 35.

## Build pipeline

1. Validate project metadata, source paths, available storage, and the local toolchain.
2. Create a private working copy of the project and resolve all dependencies from the pre-provisioned local Gradle cache in offline mode.
3. Launch Gradle 8.9 with a compatible Android/ARM64 JDK and Android Gradle Plugin 8.7.3.
4. Configure the Android SDK Platform 35 and an Android/ARM64 AAPT2 executable. AGP's normal Maven AAPT2 binary is host-platform specific and must not be used unchanged.
5. Let D8 run through the local JVM; use Android/ARM64 zipalign and local apksigner tooling for packaging.
6. Verify the APK structure, package ID, DEX files, alignment, and signature locally.
7. Save the APK to a user-selected destination. Release signing uses a key supplied and retained by the user on-device; never put signing keys in the APK or repository.

## Android 14 / targetSdk 35 execution constraint

The successful native probe establishes one viable execution location: the PackageManager-extracted native library directory. The toolchain must be packaged as ABI-specific native executable libraries where direct execution is required. Writable project and cache directories remain data locations, not executable locations. The complete JDK layout is more complicated than one executable: the JVM launcher must find its modules, configuration, and shared libraries. That integration is a separate device-validation milestone and is not considered solved by the probe.

The app's targetSdk must remain 35 during this work. Do not lower it as a shortcut. If a tool cannot run under this constraint, replace or adapt that tool for Android/ARM64 rather than silently weakening the app's target SDK.

## Milestones and acceptance tests

| Milestone | Acceptance test | Status |
| --- | --- | --- |
| Native executable packaging | Launch packaged ARM64 PIE from nativeLibraryDir on Android 14 | Verified on POCO F4 |
| Local toolchain preflight | Detect required files, executable permissions, and minimum free storage | Implemented; CI tests pending |
| JVM runtime | Run `java -version` from the packaged Android/ARM64 runtime on Android 14 | Not implemented |
| Gradle runtime | Run Gradle 8.9 with the local JVM and no network access | Not implemented |
| Android build tools | Run AAPT2, D8, zipalign, and apksigner on-device | Not implemented |
| End-to-end export | Build, align, sign, and install a real user project while offline | Not implemented |

## Reference architecture

Code On The Go documents an on-device architecture that uses a Termux-derived Android package environment and runs Gradle through the Tooling API in a separate JVM process. Its architecture is useful as a technical reference, but this repository does not copy its GPL-licensed implementation. AppStudio must independently validate a targetSdk 35-compatible runtime and its packaging/licensing before adopting any component.
