# Apktool-Android integration evaluation

Date: 2026-12-14

Status: dependency compile spike passed in an ephemeral CI checkout; **not integrated into the product and not yet proven on an Android device**.

## Why this candidate

The project `anirudhmalik/apktool-android` provides an Android-oriented wrapper around Apktool's decode → edit → rebuild pipeline. Its intended in-process API is `ApktoolAndroid.configure(context)`, `ApkDecoder`, and `ApkBuilder`. This is a closer fit for the Native Shell packaging path than trying to run the desktop Apktool CLI unchanged.

Pinned candidate:
- Release: `v1.0.0`
- Source commit: `f0ed422f89f37276a55e464d208b0eeb91d1ca0b`
- Release AAR SHA-256: `2efdad9e46570c12db0228949f6ebb42ca25d546c0f2ffbdaa62ebf863e1d4be`
- Upstream project: https://github.com/anirudhmalik/apktool-android

## Integration constraints

1. **Minimum Android version:** upstream documents `minSdk 26`. AppStudio currently has a lower minimum in its Base Shell module. Do not silently raise the product-wide minimum; first decide whether the packager feature can be isolated behind an API-26 capability gate or whether the app's supported Android range should change.
2. **AAR is not self-contained:** the release AAR contains a thin wrapper and ABI-specific `libaapt2.so`, not the complete Apktool runtime. The matching runtime JAR bundle must be generated from the exact same tag using `./gradlew :brut.apktool:apktool-android:collectRuntimeJars`. Do not mix runtime jars from another source revision.
3. **Native library packaging:** upstream requires `jniLibs.useLegacyPackaging = true` so the executable `libaapt2.so` can be launched from `nativeLibraryDir`.
4. **Resource limits:** decode/rebuild must run off the UI thread, use bounded storage, report progress/cancellation, and handle memory pressure. The Poco F4 test device has Android 14 and 6 GB RAM, but this does not replace tests on lower-memory/API-26 devices.
5. **Signing remains separate:** Apktool rebuild output is unsigned. The integration is not complete until an Android-compatible align/sign/verify pipeline is selected and proven. Do not reuse the original APK signature after changing its contents.
6. **Compatibility:** the upstream project is a separate Android port; generic desktop Apktool's official FAQ still warns that desktop execution on Android is unsupported. Validate this pinned Android wrapper rather than assuming generic Apktool support.

## Signing candidate discovered

A separate Android-targeted port of AOSP apksig is available at https://github.com/MuntashirAkon/apksig-android. Its README advertises an Android port and the `ApkSigner`, `ApkVerifier`, and `ApkSignerEngine` APIs, with a JitPack coordinate shown as `com.github.MuntashirAkon:apksig-android:4.4.0`. The `4.4.0` tag resolves to source commit `1bd3a0c000c56e752b41d6f65c3a3d3d8ad7f049` (2022-10-15); this exact commit is the candidate pin, not a claim that the artifact has been reproduced or tested.

Treat this as a **signing candidate only**, not a verified solution. The AOSP apksig project itself explicitly says it is intended to run outside Android devices, so this fork's Android port must be independently tested on-device. Before adoption:
- pin an exact source commit/release and vendor the built artifact locally (do not require JitPack/network at app build time);
- inspect the fork's Android-specific changes, dependencies and license;
- test signing and verification of a rebuilt shell APK using a generated test keystore;
- verify the resulting APK with an independent Android SDK `apksigner verify` in CI;
- install it with Package Manager on Android 14 and test API compatibility separately.

A successful library call alone is insufficient; the final signature must be accepted by Android's package installer. The project still needs a compatible zipalign strategy before signing, in the correct order.



Source review notes for the pinned signer candidate:
- The tag commit modifies upstream apksig source for Android compatibility (including a `SupplierCompat` substitution and Java stream API replacements) and disables core-library desugaring. This is evidence of an Android-specific port, but does not prove runtime compatibility with AppStudio's target devices.
- The Gradle publication metadata declares Apache License 2.0. Preserve the upstream license and notices; audit the full source tree and any bundled/transitive artifacts before redistribution.
- The pinned source's root `build.gradle` actually declares Android Gradle Plugin `7.4.0-beta02`, `compileSdkVersion 32`, `minSdkVersion 21`, and Java 8 source/target compatibility. This differs from the previously recorded `7.4.2`; the earlier version note was incorrect and is corrected here. The project is old enough that reproducible rebuilding against the current AppStudio toolchain must be tested rather than assumed. Its declared test-only dependencies include JUnit 4.13.2, Bouncy Castle `bcprov-jdk15on:1.70`, and Conscrypt `2.5.2`; these are not runtime dependencies in this build file, but the complete source dependency graph still needs auditing before vendoring.
- The candidate source commit is unsigned according to GitHub's commit verification metadata. Pin by SHA and independently verify the fetched source/archive hashes.

## Reproducible CI bundle build

AppStudio now has a dedicated workflow at `.github/workflows/apktool-android-runtime.yml`. It checks out the exact upstream source commit `f0ed422f89f37276a55e464d208b0eeb91d1ca0b`, runs the upstream `apktool-lib` unit tests, builds the Android AAR and executes `collectRuntimeJars` from that same source revision. It verifies the ARM64 `libaapt2.so` entry, excludes duplicate `xmlpull`, and uploads the AAR, every runtime JAR, upstream usage/readme material, provenance and SHA-256 checksums as a short-lived CI artifact.

This workflow is a reproducibility and dependency-inventory step only. It does not add Apktool to the AppStudio app, does not download the runtime onto a user's device, and does not create an installable project APK. Its first run must be reviewed for actual success and resulting dependency/license inventory before any vendoring decision.

**Android version decision remains open:** AppStudio and Base Shell currently support API 24+, while this Apktool port documents API 26 as its minimum. Do not silently change the product's minimum Android version. The current plan is to keep the existing app installable on API 24/25 and make the on-device packaging feature explicitly unavailable there, but the library's AAR manifest/metadata merge behavior must be tested before choosing an API-26 feature module, guarded integration with manifest override, or a product-wide minSdk increase. No override or minSdk change has been applied.

### Base Shell class-name preservation

The Base Shell implementation classes are compiled under the stable namespace `com.appstudio.baseshell`. Its launcher Activity was changed from the relative manifest name `.MainActivity` to the fully qualified `com.appstudio.baseshell.MainActivity`. This is necessary before changing the APK's manifest package/application ID: leaving a relative class name would make Android resolve `.MainActivity` against the user's new package and fail to launch, because the DEX class remains in the Base Shell namespace. Android CI now checks the actual built APK's launchable activity name as well as its package ID. A later package-rewrite test must preserve this class name while changing the application identity, label, icon and version metadata.

### First reproducible runtime bundle result (2026-12-14)

The AppStudio workflow completed successfully in run [49250587886](https://github.com/Vali1370/AppStudio-Android/actions/runs/49250587886) on the pinned upstream source commit. The job ran the upstream `apktool-lib:test` suite, built the release AAR, and collected the complete matching runtime classpath. The artifact is `apktool-android-pinned-runtime-bundle` (ID `16733242765`), 28,919,072 bytes, SHA-256 `36546df553a902789760eb19c54ce43417be8aca7aa94d76a999b5d42efc92c2`, retained until 2026-12-28.

Independent inspection of the downloaded artifact confirmed:
- AAR SHA-256 matches the pinned upstream release checksum exactly: `2efdad9e46570c12db0228949f6ebb42ca25d546c0f2ffbdaa62ebf863e1d4be`.
- AAR contains `libaapt2.so` for `arm64-v8a`, `armeabi-v7a` and `x86_64`; its binary Android manifest explicitly declares `minSdkVersion=26`.
- The matching runtime bundle contains 29 JARs, about 23.03 MiB uncompressed; `xmlpull` is excluded. Combined runtime JAR hash: `fb27602a70d6db94f60b0c4ea708a6775e2cf3d902952df0d38abb36a467a6a5`.
- The artifact includes the upstream Apache-2.0 `LICENSE.md`, provenance, AAR inventory and per-file SHA-256 checksums.

This is a successful, reproducible dependency build—not an AppStudio integration. Third-party license/notice inventory for all 29 runtime JARs is still incomplete; no binary has been copied into the AppStudio app, no API-26 manifest compatibility strategy has been selected, and no decode/rebuild/sign/install operation has been run on a physical Android device. The dependency-bundle workflow is manual-only so unrelated PR updates do not repeatedly rebuild the same pinned dependency set.



### AppStudio compile spike passed (2026-12-14)

The isolated compile workflow completed successfully in run [49252335901](https://github.com/Vali1370/AppStudio-Android/actions/runs/49252335901) against head commit `e3298296d4f414fbda119f928365aebc468c2786`. It downloaded the previously verified pinned runtime artifact, added the AAR and all 29 runtime JARs only to a temporary checkout, and ran `gradle assembleDebug` successfully (68 actionable tasks). The produced AppStudio debug APK passed SDK `apksigner verify` using APK Signature Scheme v2, retained package `com.appstudio.mobile` and minSdk 24, included DEX, and contained `lib/arm64-v8a/libaapt2.so` (4,696,624 bytes).

The compile-spike APK artifact is [appstudio-apktool-compile-spike](https://github.com/Vali1370/AppStudio-Android/actions/runs/49252335901/artifacts/16733842363), artifact ID `16733842363`, 40,994,797 bytes, SHA-256 `4f3c8d357c22e4320976fa7991e7d748e4ff91a9cafb8e2b2fb4b0415f420ea3`, retained until 2026-12-21. The workflow was changed to `workflow_dispatch` only after this successful run.

**What this proves:** the pinned AAR plus runtime JAR set can be packaged into the existing API-24 AppStudio host APK without duplicate-class or manifest-merge failure, and the resulting APK remains signed and includes the ARM64 AAPT2 binary.

**What this does not prove:** AAPT2 has not been executed from `ApplicationInfo.nativeLibraryDir`; Apktool decode/build APIs have not been invoked; no Base Shell manifest/resource/package rewrite has been demonstrated; and no generated project APK has been aligned, signed, installed or launched on the Poco F4. The dependency set was injected into an ephemeral CI checkout only; it has not been committed into the app. The Guava `listenablefuture` exclusion was validated only in that isolated compile and should remain subject to the runtime/license gates before persistent integration.



### First local license-metadata inspection of the runtime bundle

The downloaded artifact was independently rechecked locally against its recorded SHA-256; it matches exactly and contains 29 runtime JARs. A first pass inspected each JAR for embedded `LICENSE`, `NOTICE`, or `COPYING` files and Maven `pom.xml` license metadata. This confirms the license inventory is genuinely incomplete rather than merely undocumented: several runtime artifacts do not embed a license file, and several do not include Maven POM license metadata either (including the Apktool/Brut runtime JARs and some parser/support artifacts). Some others expose only partial metadata. Do not infer a license from artifact names or assume the root Apktool Apache-2.0 license covers every transitive dependency. The next audit must trace each such artifact to its exact upstream source/release and preserve applicable license/notice texts in a consolidated third-party notices bundle before redistribution or persistent vendoring.

The compile-spike artifact was also downloaded and its ZIP SHA-256 independently matched the GitHub artifact digest. It contains one `app-debug.apk` (41,516,260 bytes). This is an independently verified CI host APK only; it is not a user-generated project APK and has not been installed on the Poco F4.



### AAPT2 Android runtime execution gate added (2026-12-14)

The extracted ARM64 `libaapt2.so` was independently inspected: it is an ELF64 **ET_EXEC** AArch64 executable (not an ELF shared object despite the `.so` filename), statically linked, and built for Android API 30. Its size is 4,696,624 bytes. This means it must be launched as a process from the app's extracted native-library directory; loading it with `System.loadLibrary` would be the wrong execution model.

Added `.github/workflows/apktool-aapt2-runtime-smoke.yml`. It downloads the pinned AAR/runtime artifact into a temporary checkout, injects it only for the test build, and runs an Android instrumentation test on an API 34 x86_64 emulator. The test checks that `libaapt2.so` is extracted to `ApplicationInfo.nativeLibraryDir`, is executable, and that invoking it with `version` exits successfully and returns version output. It does not modify the product dependencies or commit third-party binaries. The workflow enables QEMU TCG software emulation for runners without KVM.

**Current execution status (2026-12-14):** first attempt [49254319766](https://github.com/Vali1370/AppStudio-Android/actions/runs/49254319766) failed before the instrumentation test because KVM was unavailable and TCG was not enabled. The retry [49257750550](https://github.com/Vali1370/AppStudio-Android/actions/runs/49257750550) reached the emulator execution step but remained in progress at the last check. A further run on head `b88b4a56ddee22d339bf70a475e2bd27234ceab6`, [49260109631](https://github.com/Vali1370/AppStudio-Android/actions/runs/49260109631), also reached the emulator execution step and remained in progress at the last check. No AAPT2 runtime pass/fail result is claimed. A successful emulator test will still need a separate ARM64 physical-device confirmation on the Poco F4 (Android 14 / API 34).



### Base APK input archive bounds (2026-12-14)

The asset-overlay staging helper now applies defensive limits while streaming the Base APK ZIP, including entries that are discarded because the project's replacement `assets/` tree supersedes them. It rejects more than 20,000 entries, any expanded entry larger than 100 MiB, and total expanded input larger than 300 MiB. This closes the earlier gap where project overlay payloads were bounded but a malformed or decompression-heavy Base APK could expand without an explicit input limit. These limits are implementation safeguards, not proof that the intermediate archive is installable; the helper still emits an unsigned archive and the downstream rebuild/signing pipeline remains unimplemented.

Latest hardening commit: `b88b4a56ddee22d339bf70a475e2bd27234ceab6`. Android CI [49260116509](https://github.com/Vali1370/AppStudio-Android/actions/runs/49260116509) was still running at the last status check.

### Native ARM64 AAPT2 execution fallback (2026-12-14)

The x86_64 Android emulator smoke workflow has repeatedly stalled at emulator execution on GitHub-hosted x64 runners despite enabling QEMU TCG. To separate an ARM64 executable/host compatibility question from Android-emulator boot performance, added `.github/workflows/apktool-aapt2-arm64-host-smoke.yml`.

This workflow uses GitHub's public-repository `ubuntu-24.04-arm` hosted runner, extracts the exact ARM64 `libaapt2.so` from the already-pinned Apktool AAR artifact, checks the ELF architecture, and attempts `aapt2 version` directly on native ARM64 Linux. GitHub documents ARM64 standard runners for public repositories; this runner image does not include Android SDK, which is why this is deliberately a host execution smoke test rather than an Android emulator test.

Interpretation:
- A pass proves the packaged ARM64 AAPT2 executable starts and returns version output on a native ARM64 Linux host.
- A failure may expose Android/Bionic-vs-Linux runtime assumptions and is useful evidence.
- Neither outcome proves execution inside Android 14. A successful Android instrumentation test and an actual Poco F4 run are still required.
- The workflow has `workflow_dispatch` and branch/path push triggers. Commits made through the repository contents API do not automatically provide a new Actions run in the current GitHub connection; manually run this workflow from Actions if no run appears.

Workflow added in commit `328edf4b74da9eb5a0221bb589fe66961821c2ee`. No execution result is claimed yet.

### Native ARM64 AAPT2 host smoke result — PASS (2026-12-14)

Workflow run [49263655737](https://github.com/Vali1370/AppStudio-Android/actions/runs/49263655737) completed successfully on the native `ubuntu-24.04-arm` runner.

Observed evidence:
- Runner reports `aarch64`.
- Extracted executable is ELF64 AArch64, type EXEC, statically linked.
- The exact ARM64 binary from the pinned Apktool AAR started successfully.
- `aapt2 version` printed `Android Asset Packaging Tool (aapt) 2.19-` and exited successfully.
- Evidence artifact: `apktool-aapt2-arm64-host-smoke-evidence`, artifact ID `16738862008`.

This is a real pass for ARM64 Linux host execution. It does NOT prove Android/Bionic execution, Java Apktool integration, resource decode/rebuild, APK signing, or installation. Android 14 emulator run `49260109631` was still in progress at the time of this update; no Android runtime pass is claimed.

### On-device APK signing smoke result — PASS (2026-12-16)

The isolated signing workflow completed successfully in run [49768194316](https://github.com/Vali1370/AppStudio-Android/actions/runs/49768194316). It used Google Maven `com.android.tools.build:apksig:8.7.3` in a temporary CI checkout only; the production AppStudio dependencies and signing-key storage were not changed.

Observed evidence from the job log:
- The APK was signed inside the Android 14 instrumentation process using `ApkSigner`.
- In-process verification and host Android SDK `apksigner verify` succeeded.
- APK Signature Scheme v2 and v3 both verified.
- Host `zipalign` verification succeeded.
- The newly signed APK installed successfully on the Android 14 emulator and Package Manager returned its installed APK path.
- Evidence artifact: [apksig-android-signing-smoke-evidence](https://github.com/Vali1370/AppStudio-Android/actions/runs/49768194316/artifacts/16986227930).

This validates the signing/alignment/install sub-path for the Base Shell fixture on an emulator. It does not validate package ID, manifest, resource or DEX transformation; it is not a physical ARM64/Poco F4 test; and it does not establish a production keystore design. The test key was disposable CI-only data.

References: [AOSP apksig overview](https://android.googlesource.com/platform/tools/apksig/), [Google Maven apksig 8.7.3 metadata](https://mvnrepository.com/artifact/com.android.tools.build/apksig/8.7.3).

### Android 14 AAPT2 runtime smoke result — PASS (2026-12-14)

The Android 14 API 34 x86_64 emulator instrumentation workflow completed successfully in run [49260109631](https://github.com/Vali1370/AppStudio-Android/actions/runs/49260109631).

Evidence from the job log:
- Gradle task `app:connectedDebugAndroidTest` launched one instrumentation test on emulator API 34.
- Result: `Tests 1/1 completed. (0 skipped) (0 failed)`.
- The test found the AAPT2 executable in the installed app's `ApplicationInfo.nativeLibraryDir`, confirmed it was executable, launched it with `version`, and asserted exit code 0 plus version output.
- Gradle reported `BUILD SUCCESSFUL` in 9m 55s.
- Instrumentation report artifact ID: `16738349234`.

Together with native ARM64 host runs [49263655737](https://github.com/Vali1370/AppStudio-Android/actions/runs/49263655737) and [49263862273](https://github.com/Vali1370/AppStudio-Android/actions/runs/49263862273), this establishes that the pinned AAPT2 binary executes on native ARM64 Linux and that the x86_64 AAPT2 variant executes from an Android 14 app's native library directory.

Scope limits: this is not yet a physical-device ARM64 execution test, nor does it validate Apktool's Java decode/build workflow, resource-framework compatibility, zip alignment, project-specific manifest/package rewriting, signing, or final APK installation.

### Signing workflow status

The signing workflow above has now passed on the Android 14 emulator (run [49768194316](https://github.com/Vali1370/AppStudio-Android/actions/runs/49768194316)). It remains an isolated test harness: the ephemeral test key is not a production keystore, and the apksig dependency has not been added to the production app.

### Upstream Android support caveat

The official Apktool FAQ explicitly states that running Apktool on Android is not officially supported and identifies incompatibilities around the `aapt` binary and, on older Android versions, `java.nio`; it notes that unofficial packages have relied on cross-compiled binaries ([official FAQ](https://apktool.org/docs/faq/)). Therefore, even a successful AAPT2 process smoke test is only one prerequisite. The complete Apktool Java decode/build path must be exercised separately on API 34/Android 14, including filesystem and framework-resource behavior, before choosing it as the production on-device engine. A green host-side Gradle compile is not sufficient evidence.

### Latest combined decode/rebuild verification attempt (2026-12-17)

The manifest-only Apktool verification workflow was triggered for commit `69aa5f7100e1033ab4d51ee6860229fbcf358c50` in run [49918353655](https://github.com/Vali1370/AppStudio-Android/actions/runs/49918353655). At the latest status check, its emulator instrumentation step was still in progress and no final test result or report artifact was available. The preceding attempt [49903124349](https://github.com/Vali1370/AppStudio-Android/actions/runs/49903124349) failed after the AAPT2 test; its instrumentation report showed that the manifest decode/rebuild test had started but had not completed. Do not claim the Apktool decode/rebuild gate is passed until a complete instrumentation report proves it.

The separate AAPT2 runtime gate did pass on Android 14 in run [49740775138](https://github.com/Vali1370/AppStudio-Android/actions/runs/49740775138). The separate signing/alignment/install gate passed in run [49768194316](https://github.com/Vali1370/AppStudio-Android/actions/runs/49768194316). Neither substitutes for the missing Apktool decode/rebuild proof.

## Required proof before integration

| Gate | Required evidence | Status |
| --- | --- | --- |
| Source integrity | Pin source commit and verify AAR checksum | Passed in CI; downloaded AAR hash matches |
| Runtime classpath | Build runtime JAR bundle from exact pinned source and record hashes | Passed in CI; 29 JARs and checksums recorded |
| Dependency/license audit | Inventory runtime dependencies and preserve upstream and third-party notices | Partial; upstream Apache-2.0 included, all transitive notices still pending |
| Build compatibility | Reproduce upstream JVM and API 30/API 34 instrumented tests | Partial; upstream unit tests passed here; physical/device integration remains pending |
| AppStudio compile spike | Add AAR/runtime bundle in an isolated checkout and compile without changing product behavior | Passed in isolated CI run 49252335901; not committed to app |
| Decode/rebuild proof | Decode Base Shell, edit label/version/package metadata and rebuild | Pending |
| Signature proof | Align, sign, verify and install APK | Passed on Android 14 emulator (run 49768194316); physical ARM64/Poco F4 validation pending |
| Offline acceptance | Install and launch generated project in airplane mode; verify bundled HTML/media | Pending |

## Planned controlled experiment

1. Fetch and verify the pinned AAR against the SHA-256 above.
2. Build `libs-bundle/` from the exact `v1.0.0` source tag; record every JAR hash and license.
3. Complete the third-party license/notice audit, then create an isolated integration branch. Do not add a floating Maven dependency or unpinned binary download to the normal build.
4. Decode the AppStudio Base Shell into an app-private work directory.
5. Change only a test app label, version and package ID in the decoded project; rebuild to a separate unsigned APK.
6. Inspect the rebuilt binary manifest/resources and verify that the intended identity actually changed.
7. Select and test a signer/aligner that works inside Android app process; verify the signature and install using Package Manager.
8. Only after all gates pass, wire this engine into the Build APK UI. Keep the existing asset-overlay helper as a staging primitive, not as the final packager.

## Explicit non-goals

This evaluation does not introduce Firebase, cloud sync, remote build services, or server-side project storage. All project files, decode workspace, intermediate APKs, signing operations, and final output remain on-device.
