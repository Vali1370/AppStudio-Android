# On-device offline APK build engine

## Product constraint

The generated Android project must be compiled and packaged on the user's Android device. The user's project source, signing key, and build outputs stay on that device. This design does not use GitHub Actions, a cloud builder, Firebase, or a remote build service for user projects.

The GitHub Actions workflow in this repository is only a maintainer CI check for AppStudio itself and a fixed, non-personal sample project.

## Verified baseline

- AppStudio targets Android 35 and has minSdk 24.
- A native ARM64 PIE executable packaged in the APK under `lib/arm64-v8a/` was launched successfully from `ApplicationInfo.nativeLibraryDir` on a physical POCO F4 running Android 14.
- The device test returned exit code 0 and `APPSTUDIO_NATIVE_PROBE_OK`.
- This proves that this packaging/execution path works for the small probe. It does not prove that a JDK, Gradle, AAPT2, D8, APK signer, or zipalign runs on-device.
- The current export path creates an Android Studio project ZIP. It does not yet compile that project to an APK inside AppStudio.

## Current generated-project shell baseline

The Android Studio ZIP exporter now generates a Java WebView shell that serves project files through AndroidX WebKit `WebViewAssetLoader` at the local HTTPS origin `https://appassets.androidplatform.net/`. The generated app maps `/assets/` to packaged Android assets, so HTML references such as `assets/photo.png`, CSS, JavaScript, audio, video, and PDF resolve from the APK's `app/src/main/assets/assets/` directory without `file://` access. File access and content access are disabled in WebView, file-URL cross-origin access remains disabled, and top-level navigation to hosts other than the local asset origin is blocked. The generated project includes AndroidX WebKit 1.12.1.

This improves the exported Android Studio project's offline WebView shell. It is **not** yet the precompiled Base APK / on-device APK repackaging engine: AppStudio still exports a Gradle project ZIP, and it does not yet rebuild or sign a user APK locally. External network resources are not part of the offline asset guarantee.

## Reusable Base APK shell module

The repository now contains a separate `:base-shell` Android application module. It builds a generic Android/ARM64-compatible WebView shell with a native title bar, a project configuration file at `assets/appstudio-project.json`, and the project entry point at `assets/index.html`. The shell uses AndroidX WebKit `WebViewAssetLoader`, maps packaged assets under the local HTTPS origin, disables file/content access and mixed content, blocks top-level navigation to non-local hosts, and handles Android back navigation within the WebView.

The module is intended to become the precompiled shell input for a later local APK repackaging pipeline. CI builds and verifies its APK as a separate artifact. The current module is still a generic installable shell: its application ID and launcher label are compiled as `com.appstudio.baseshell` / `AppStudio Base`. No APK manifest/resource rewriting, package-ID substitution, APK alignment, or release re-signing tool has been implemented yet. Do not treat this artifact as a customized project APK or as proof of on-device packaging.

## Proposed local build layout

All versioned build inputs are provisioned with the AppStudio installation or stored in app-private storage after installation. No project files are uploaded.

```text
APK native libraries (read-only, extracted by PackageManager)
  lib/arm64-v8a/libappstudio_java.so       Android/ARM64 JVM launcher candidate
  lib/arm64-v8a/libappstudio_aapt2.so      Android/ARM64 AAPT2 candidate
  lib/arm64-v8a/libappstudio_zipalign.so  Android/ARM64 zipalign candidate
  lib/arm64-v8a/<required-runtime-libs>.so

App-private files
  toolchain/gradle/gradle-8.9/lib/         Gradle launcher and runtime JARs
  toolchain/jdk/                          JDK data/modules and configuration
  toolchain/android-sdk/platforms/         android-35/android.jar
  toolchain/android-sdk/build-tools/35.0.0/lib/
                                          d8.jar, apksigner.jar and support files
  toolchain/gradle-user-home/              Pre-provisioned AGP and dependency cache
  projects/<project-id>/                   User project and build outputs
```

This is a target layout, not a claim that the files are currently bundled. The Java launcher and native tools must be built specifically for Android/ARM64 and tested with their complete dynamic-library dependencies. Desktop Linux SDK binaries and Termux binaries copied into writable app storage must not be assumed executable on Android 14 with targetSdk 35.

## Build pipeline

1. Validate project metadata, source paths, available storage, and the local toolchain.
2. Create a private working copy of the project and resolve all dependencies from the pre-provisioned local Gradle cache in offline mode.
3. Launch Gradle 8.9 through its launcher JAR using a compatible Android/ARM64 JDK and the pre-cached Android Gradle Plugin 8.7.3; do not execute the Gradle shell script from app-private storage.
4. Configure Android SDK Platform 35 and an Android/ARM64 AAPT2 executable packaged under nativeLibraryDir. AGP's normal Maven AAPT2 binary is host-platform specific and must not be used unchanged.
5. Run D8 through the local JVM only after its Android runtime compatibility is verified. Do not assume the SDK's host-oriented apksigner JAR can run on Android; select and validate an Android-compatible signing implementation first. Any native zipalign candidate must likewise be built for Android/ARM64 and device-tested.
6. Verify the APK structure, package ID, DEX files, alignment, and signature locally.
7. Save the APK to a user-selected destination. Release signing uses a key supplied and retained by the user on-device; never put signing keys in the APK or repository.

## Android 14 / targetSdk 35 execution constraint

The successful native probe establishes one viable execution location: the PackageManager-extracted native library directory. The toolchain must be packaged as ABI-specific native executable libraries where direct execution is required. Writable project and cache directories remain data locations, not executable locations. The complete JDK layout is more complicated than one executable: the JVM launcher must find its modules, configuration, and shared libraries. That integration is a separate device-validation milestone and is not considered solved by the probe.

The app's targetSdk must remain 35 during this work. Do not lower it as a shortcut. If a tool cannot run under this constraint, replace or adapt that tool for Android/ARM64 rather than silently weakening the app's target SDK. The local preflight mirrors this split: native executables (Java launcher, AAPT2 and zipalign) are checked in nativeLibraryDir with executable permission; Gradle and D8 are checked as data JARs under app-private storage. The SDK apksigner JAR is listed only as a non-blocking research candidate until an Android-device execution test proves it usable.



### Android-native APK resource rebuild candidate (reviewed 2026-12-14)

A more directly relevant candidate than desktop Apktool has been identified: [anirudhmalik/apktool-android](https://github.com/anirudhmalik/apktool-android), release tag `v1.0.0`, source commit `f0ed422f89f37276a55e464d208b0eeb91d1ca0b`. It wraps Apktool's decode/edit/rebuild pipeline for Android and supplies a statically linked, ABI-specific `libaapt2.so`. Its documented API is `ApktoolAndroid.configure(context)`, followed by `ApkDecoder.decode(...)` and `ApkBuilder.build(...)`; it places AAPT2 in `nativeLibraryDir` and framework/temp data in app-private storage.

Evidence and constraints recorded from the upstream release:

- The published AAR is 5,809,230 bytes; the GitHub release API reports SHA-256 `2efdad9e46570c12db0228949f6ebb42ca25d546c0f2ffbdaa62ebf863e1d4be`.
- Its explicit minimum is API 26, so adopting it would require raising AppStudio's current minSdk 24 to 26 (the user's Android 14 device is above that floor).
- The host app must use `jniLibs.useLegacyPackaging = true` so the executable AAPT2 library remains launchable from `nativeLibraryDir`.
- The AAR is **not self-contained**: its `classes.jar` is only a small Android wrapper. The complete Apktool runtime JAR bundle must be generated from the same source tag using `collectRuntimeJars`; the release does not publish that bundle.
- The upstream Android workflow for commit `f0ed422` passed both instrumented test jobs on API 30 and API 34, as well as AAR assembly (run `25088841417`, 2026-04-29). This is useful upstream evidence, not an AppStudio integration test.
- The project identifies the library as Apache-2.0. Its own documentation distinguishes the GPL-3.0 source build recipe from the shipped AAPT2 binaries and describes their separate license inputs; AppStudio must retain notices and audit every bundled runtime dependency before redistribution.
- Upstream Apktool's own FAQ still says Android-device execution is not officially supported by the main desktop project. The Android wrapper is a separate port intended to address that gap; it must be evaluated as its own pinned component rather than assuming generic Apktool is Android-compatible.

**Decision:** treat `apktool-android v1.0.0` as the leading candidate for manifest/resource-table/DEX-aware decode and rebuild, but do not add it to the production app yet. First reproduce its API 30/34 instrumented tests from the pinned source, obtain and hash the full runtime JAR bundle, verify the release AAR checksum, review transitive notices, and run a minimal Base Shell decode → change manifest label/package/version → rebuild experiment. Its output is unsigned, so this does not solve the separate APK signing requirement. A generated APK must still be signed with a proven Android-compatible signer and installed by Package Manager on a physical device before this candidate is accepted.

### APK signing tool compatibility finding

The official AOSP `apksig` project describes its Java library and command-line tool as intended to run outside Android devices. Its public API provides `ApkSigner` and `ApkVerifier`, but that alone is not evidence that the SDK's `apksigner.jar` can execute inside AppStudio's Android process or its bundled JVM. See the [AOSP apksig project documentation](https://android.googlesource.com/platform/tools/apksig/).

Accordingly, AppStudio does **not** treat the SDK `apksigner.jar` as a required on-device toolchain component. The preflight reports it as a non-blocking candidate and explicitly states that Android runtime support is unverified. Do not implement the final signer by simply invoking this host-oriented JAR. A signing implementation must be selected through a separate compatibility and license review, then exercised on the target Android device with signature verification and Package Manager installation. APK signing is still an open blocker for the native-shell MVP.

## Milestones and acceptance tests

| Milestone | Acceptance test | Status |
| --- | --- | --- |
| Native executable packaging | Launch packaged ARM64 PIE from nativeLibraryDir on Android 14 | Verified on POCO F4 |
| Reusable Base APK shell source | Build generic WebView shell with packaged project config and local assets | Implemented as `:base-shell`; CI build, artifact verification, and unit tests passed on commit `209b416` (run `49234608941`) |
| Local toolchain preflight | Detect required files, executable permissions, and minimum free storage | Implemented; CI unit tests passed on commit `819adaf` |
| JVM runtime | Run `java -version` from the packaged Android/ARM64 runtime on Android 14 | Candidate JDK 17 runtime identified; not integrated or device-tested |
| Gradle runtime | Run Gradle 8.9 with the local JVM and no network access | Not implemented |
| Android build tools | Run AAPT2, D8, zipalign, and apksigner on-device | Not implemented |
| End-to-end export | Build, align, sign, and install a real user project while offline | Not implemented |

## Reference architecture

Code On The Go documents an on-device architecture that uses a Termux-derived Android package environment and runs Gradle through the Tooling API in a separate JVM process. Its architecture is useful as a technical reference, but this repository does not copy its GPL-licensed implementation. AppStudio must independently validate a targetSdk 35-compatible runtime and its packaging/licensing before adopting any component.


## JDK runtime candidate research (December 2026)

A public Android OpenJDK build project, [openjdk-android-hostcraft](https://github.com/Project-crafting/openjdk-android-hostcraft), publishes an Android ARM64 Java 17 runtime archive. Its latest inspected release is `openjdk-2026.11.01-0456`; the `jre-17-aarch64.tar.xz` asset is 26,847,324 bytes compressed. JDK 17 is the correct Java major version to investigate first because this project currently uses Gradle 8.9 and Android Gradle Plugin 8.7.3.

This is a research candidate only. The published artifact is a JRE, not a complete JDK. The inspected release asset is `jre-17-aarch64.tar.xz` (26,847,324 bytes; SHA-256 `2fc9cc32518abd63ad50a86c91d208496b47251ec9e1097cf4e05d2fe3ce39c1`). Inspection of its `assemble-modern-jre.sh` shows that its jlink module list includes `java.compiler` but omits `jdk.compiler`; it therefore does not provide the standard `javac` compiler tool required for the current Java-based sample projects. It is not usable unchanged. A custom JRE rebuild that adds and validates `jdk.compiler`, or a separately integrated Java compiler, would be required. AppStudio's local preflight now checks both `toolchain/jdk/lib/modules` and the `jdk.compiler` entry in `toolchain/jdk/release`; a regression test rejects a runtime that omits that module. The project documents Android device use and OpenJDK/Android port patches, but AppStudio has not independently verified the exact artifact, source provenance, redistribution obligations, 16 KB ELF alignment, or execution on the POCO F4. Do not bundle it until those checks pass and the corresponding source/license notices are handled.

A stronger source-build candidate was found: [MDTCopper/android-openjdk](https://github.com/MDTCopper/android-openjdk), a fork of the PojavLauncher Android OpenJDK build scripts. Unlike a JRE-only download, its build pipeline produces both `jreout` and `jdkout` images, and `8_tarjdk.sh` packages both. This means it may produce the full JDK image (including compiler tools) needed by AppStudio rather than trying to retrofit a JRE archive. The project lists Android aarch64 and JDK 17, with minimum API 30, but explicitly says the JDK 17 scripts/patches have not been re-verified after the move to NDK r29/API 30; the JDK 17 path was last verified with NDK r27b and needs the newer linker version-script fix. Therefore it is a build-source candidate, not a validated binary we can ship. Its build also needs a host build environment and a boot JDK; it is not something to compile on the POCO F4 as currently documented. No cloud build of a user's project is involved or proposed. Before bundling any resulting image, we must pin the exact upstream OpenJDK source revision, inspect its GPLv2-with-Classpath-Exception notices and patch provenance, publish the corresponding notices/source obligations, and verify ELF dependencies, 16 KB page compatibility, and execution on Android 14.

A separate Android OpenJDK 21 candidate was also inspected. It is not the first choice: the current AppStudio build stack is based on Java 17, and that candidate's documented jlink module set also intentionally omits developer tools such as `jdk.compiler`. The HostCraft JDK 17 build scripts are a useful source-build reference, but no runtime candidate has been adopted.

The next JVM milestone is therefore a controlled ARM64 JDK 17 compatibility probe, not a Gradle integration: verify the exact archive checksum and source release, inspect all ELF dependencies and page alignment, unpack only into app-private data, launch its Java executable through the verified native-library execution path (or an explicitly validated launcher), and capture `java -version` on the POCO F4. Only after that succeeds should Gradle 8.9 be attempted.


### Follow-up inspection of the MDTCopper JDK 17 build scripts

A closer source inspection confirms that `7_removejdkdebuginfo.sh` copies the complete `images/jdk` output into `jdkout`, and its `jlink` command explicitly includes `jdk.compiler` when producing `jreout`. The latter is a useful cross-check that the project's module list can include the Java compiler, but the JRE image is not the artifact to use when Gradle needs a full JDK. The full `jdkout` image is the more relevant candidate and should be checked for `bin/javac`, `lib/modules`, `jmods/jdk.compiler.jmod`, and its `release` metadata after an actual build.

There are additional reproducibility and packaging concerns. The current `5_clonejdk.sh` clones the moving default branch of `openjdk/jdk17u` with `--depth 1` rather than pinning a commit or release tag. The README says the JDK 17 patch set was last verified with NDK r27b and has not been re-verified after the NDK r29/API 30 change. In `8_tarjdk.sh`, the ELF cleaner is applied to both `jreout` and `jdkout`, but the explicit `llvm-strip` step is applied only to shared objects under `jreout`; therefore JDK archive size may be materially larger than the JRE archive and must be measured, not estimated from the JRE. The repository tree inspected for this candidate has no root `LICENSE` file, so redistribution cannot be approved from the build scripts alone. Before adoption, pin the upstream OpenJDK revision, inspect its exact license and all bundled third-party notices, establish the patch provenance, build the aarch64 JDK 17 image reproducibly, and measure its compressed and unpacked sizes. None of these source inspections establishes that the resulting JVM starts on Android 14.


### JDK launcher and Android packaging constraints

The JDK 17 Android patch set contains a launcher change in `libjli` that consults `JAVA_HOME` on Android instead of relying on `/proc/self/exe`, which normally identifies the Dalvik app process. This makes an explicit `JAVA_HOME` part of the device-launch experiment. It does not solve the W^X layout by itself: putting only the `java` launcher in `nativeLibraryDir` while extracting the rest of the JDK under writable `filesDir` may still leave `libjli`, `libjvm`, and other ELF libraries outside the intended read-only executable location. The complete ELF dependency graph, RPATH/RUNPATH behavior, and Java home discovery must be inspected from a real ARM64 build before choosing a package layout.

The candidate's JDK 17 source pin is also weaker than its JDK 25 path: `5_clonejdk.sh` shallow-clones the default branch of `openjdk/jdk17u` without a tag or commit. A reproducible build must record and pin the resolved upstream commit before applying the Android patch set. The repository README explicitly says JDK 17 patches were not re-verified after the NDK r29/API 30 migration; the newer JDK 25 porting notes document Android-specific linker and ELF-loader failures that should be treated as regression checks, not assumed fixed for JDK 17.

No Java launcher probe should be added until a concrete JDK 17 ARM64 artifact is available. The first device experiment should verify, in order: ELF interpreter and dependencies; launcher start from the APK's `nativeLibraryDir`; `JAVA_HOME` resolution; `java -version`; module visibility including `jdk.compiler`; and finally a minimal `javac` invocation. Only after these pass should Gradle 8.9 be attempted. This remains an investigation plan, not a completed runtime integration.


### Source licensing and launcher patch review

The upstream `openjdk/jdk17u` repository includes the GPL version 2 license text and a Classpath Exception applying only to files whose headers explicitly designate that exception. The Android fork has no root-level license file in the inspected tree, and its patch set also contains code with separate notices (for example, BSD-licensed compatibility code). Therefore the runtime's redistribution terms cannot be inferred from the OpenJDK license file alone: a future packaged build needs a per-component/file license and notice audit, including the fork's patch authorship and third-party additions. No binary is being copied into AppStudio until that audit is complete.

The JDK 17 Android launcher patch explicitly uses `JAVA_HOME` to synthesize the Java executable path on Android, and its fallback path is a hard-coded Termux-style location. AppStudio must set `JAVA_HOME` deliberately and must not rely on that fallback. This patch is a useful implementation clue, but the JDK 17 patch series is old and unverified against the fork's current NDK r29 build setup. It is not evidence that the launcher or JVM can currently run in AppStudio.


### Public Android OpenJDK artifact inventory (follow-up)

The candidate repository currently exposes public GitHub Actions artifacts for JDK 25, including `jdk25-aarch64` at roughly 178 MB (artifact ZIP size) and JRE 25 aarch64 at roughly 38 MB. Its public release assets are JRE-only. This is useful evidence that a full Android JDK image can be very large even before AppStudio's own APK packaging and extraction overhead; it is not a suitable drop-in runtime for this project. The project is pinned to Gradle 8.9 / AGP 8.7.3 and Java 17, so switching the runtime to JDK 25 would change the compatibility baseline and require a separate Gradle/AGP upgrade and validation. No JDK 17 ARM64 binary artifact or release asset was found in the repository's current public artifact inventory.

The Android JDK build scripts also confirm that the full JDK is built with `--enable-headless-only=yes`, and the Android patch set includes multiple compatibility shims (including iconv, resolver configuration, process spawning, and Java-home discovery). These are reasons to test the complete image as a unit rather than extracting only `bin/java`. The build script's JDK archive is not stripped in the same explicit way as the JRE archive, so its real APK and installed footprint must be measured from a concrete JDK 17 build.

Decision: do not package the available JDK 25 artifact, do not switch the project from Java 17, and do not add a placeholder JVM test. Continue with a reproducible JDK 17 ARM64 artifact and licensing audit; until then the implemented state remains native-probe + toolchain preflight only.


### JDK 17 security baseline and immutable source pin (2026-12-13)

A newer upstream baseline is now identified: OpenJDK 17.0.21.1 (GA tag `jdk-17.0.21.1-ga`), whose source commit is `8ea73158afc9f2c62f72df68beb8723032bf695e`. This is preferable as the source baseline to an unpinned clone of the moving `openjdk/jdk17u` master branch. The tag includes the 17.0.21.1 patch-level update; its commit message records the Base64 optimization backport. The current MDTCopper `5_clonejdk.sh` still shallow-clones the unpinned default branch for JDK 17, so it is not reproducible and could silently change between builds.

Do not change the candidate build script to this tag yet: the Android JDK 17 patch series has not been tested for clean application against this exact 17.0.21.1 source tree. Before producing any binary, make a disposable source checkout at the exact SHA, apply every `patches/jre_17/android/*.diff` in an explicitly defined numeric order, require zero rejects, then build/test with the declared NDK. The current `6_buildjdk.sh` does not itself define that order: it pipes `find` directly to `xargs`, and filesystem traversal order is not a reproducibility guarantee. The existing fork notes JDK 17 was last verified with NDK r27b while the current shared toolchain script now selects NDK r29; that combination also needs a fresh compile check. This pin is a proposed reproducibility baseline, not a claim that the Android port already builds on it.

The official JDK 17 release notes identify 17.0.21.1 as the November 17, 2026 GA update. AppStudio must continue to track security updates; do not freeze an older JDK 17 source solely because its Android patch set is easier to apply.


### Patch-series ordering and compatibility check (2026-12-13)

The inspected MDTCopper JDK 17 Android patch directory contains 26 numbered patch files (`1_...diff` through `26_...diff`). The build script currently applies them using `find ... -name "*.diff" -print0 | xargs`, with no explicit sort or checked-in manifest. That means the patch sequence is not contractually fixed by the script. The filenames have numeric prefixes, but ordinary lexicographic sorting would also be wrong (for example, `10_...` sorts before `1_...`); a numeric/version sort or, preferably, an explicit ordered manifest is required.

The MDTCopper patch source was pinned for inspection to repository commit `e2b02bbc3d4c426f8895560d33eff76df2031ef3` (branch `jdk25` at inspection time). AppStudio now has a narrowly scoped GitHub Actions workflow, `.github/workflows/jdk17-patch-compatibility.yml`, that checks only whether the 26 Android patches apply in numeric order to the proposed OpenJDK 17.0.21.1 source commit `8ea73158afc9f2c62f72df68beb8723032bf695e`. This workflow does not build AppStudio, a user project, or a JDK binary; it only checks source patch applicability. Its result must be inspected before treating the source pin as compatible.

This check is not a JDK build and cannot validate the NDK/compiler/linker combination, resulting ELF dependencies, runtime launch, licensing, or on-device behavior. The JDK 17 port remains unadopted until those separate checks are completed.

## JDK 17 Android patch compatibility check

The pinned OpenJDK 17.0.21.1 source commit `8ea73158afc9f2c62f72df68beb8723032bf695e` and Android patch-set commit `e2b02bbc3d4c426f8895560d33eff76df2031ef3` were checked together in GitHub Actions run `49157161698`.

- All 26 patches were enumerated in numeric order.
- 24 patches applied without rejected hunks.
- Two source-layout differences were handled by narrowly scoped compatibility edits:
  - The current `config.sub` wrapper now returns Android target triplets unchanged before delegating to the generic Autoconf script. The workflow tests both `aarch64-linux-android` and `aarch64-unknown-linux-android`.
  - The JDWP library recipe receives the Android patch's `CXXFLAGS` and `EXTRA_SRC := java.base:libtinyiconv` entries at asserted anchors in the current file.
- The workflow fails if the reject set differs from those exact two known files, if either source anchor changes, or if the resulting checks fail.

This is a **patch-application and configuration smoke check only**. It does not configure or compile OpenJDK, prove the Android JDK runtime works, or build an AppStudio user's project. The Android JDK candidate remains unadopted pending a real NDK build, artifact inspection, licensing review, and on-device execution tests.

## Product direction: native-shell APK packaging (primary MVP)

The product requirement is a **prebuilt native shell plus project-content packaging**. The first production path must not compile Java/Kotlin or invoke Gradle for every user project. The Android app itself may be built conventionally by maintainers, but pressing “Build APK” inside AppStudio must package the selected project locally on the Android device.

### Runtime model

- Ship a maintained Base APK whose native Android activity owns the application chrome: splash screen, toolbar/title, navigation drawer or menu, permissions, file intents, and lifecycle.
- The shell contains a WebView for project pages. It loads a local entry point from the packaged app assets and renders the project's HTML/CSS/JavaScript.
- Project media (images, fonts, audio, video, PDF and other explicitly supported files) are copied into a controlled project asset tree and referenced with relative paths. The generated app must not depend on the creator's original content URI or on network access for bundled content.
- Native UI configuration (app label, theme, splash, navigation items and page titles) is represented as validated project metadata, not arbitrary source-code injection.
- WebView security defaults must be restrictive: JavaScript is enabled only for projects that need it; file access and file-URL cross-origin access stay disabled; local content is served through a controlled origin such as WebViewAssetLoader where feasible. Native bridges expose only narrowly scoped, explicitly approved capabilities.

### On-device packaging model

The local packager takes a versioned Base APK and a project package, stages a private working copy, injects the content and configuration, rebuilds any Android package structures that must change, signs the resulting APK with a user-controlled signing key, and verifies the output before presenting it.

**Important:** an APK is not a normal ZIP that can be safely edited and renamed. Its binary AndroidManifest.xml, compiled resources/resource table, DEX references, ZIP alignment and signature must remain mutually consistent. Replacing assets inside the ZIP and resigning is not sufficient when the package ID, manifest attributes, resource references or compiled resources change. The implementation must use a tested Android-compatible APK repackaging pipeline or constrain the shell contract so that only safe, well-defined fields and assets are replaced. No APK is reported as successful until Package Manager accepts it on a device.

The packager must:
1. Validate project metadata, asset paths, MIME types, file sizes and duplicate names; reject path traversal and unsupported content.
2. Copy project content into an isolated staging directory without modifying the source project.
3. Apply only supported shell configuration fields and inject the offline asset tree.
4. Rebuild the package structures required by the chosen shell format; preserve ABI and SDK constraints.
5. Align and sign the APK locally. Debug signing may use an AppStudio-managed development key; release signing must use a key/password explicitly supplied and retained by the user. Never embed signing secrets in the Base APK, generated APK, project archive, CI logs or repository.
6. Verify ZIP/APK integrity, manifest package ID and label, required assets, DEX presence, alignment and signature. Where possible, perform a Package Manager installability check on-device.
7. Save the finished APK to a user-selected destination and report its exact path, size, package ID and signing mode.

### Package identity and shell contract

The Base APK must be designed for repackaging from the beginning. Before implementation chooses the binary transformation mechanism, decide and test how package identity, app label, version metadata, launcher icon, resource IDs, manifest components and signing identity are changed. A fixed package ID is not an acceptable substitute if the product exposes a per-project package ID field. If changing package identity requires rebuilding DEX or compiled resources, the shell format or packaging tool must be redesigned rather than silently claiming that a simple asset injection supports it.

### Explicitly excluded cloud features

Firebase, cloud synchronization, remote project storage, and cloud APK building are outside this product's requirements. Projects and build inputs remain local to the Android device. The native shell must load bundled pages and media offline; no cloud service is required for the core app-builder workflow.

### Scope boundary and acceptance criteria

The native-shell path supersedes the full on-device JDK/Gradle toolchain as the **primary MVP**. Keep the JDK/Gradle investigation isolated as a future advanced build path; do not make its success a prerequisite for the shell packager.

| Milestone | Acceptance criteria | Status |
| --- | --- | --- |
| Native shell contract | Versioned shell, local WebView entry point, native chrome and configuration schema | Planned |
| Project asset bundle | HTML/CSS/JS and media copied into a deterministic offline asset tree | Partially present; current exporter handles project HTML and managed assets |
| APK repackaging proof | A real Base APK is transformed on an Android device, signed and accepted by Package Manager | Not implemented |
| Metadata and identity | App label, launcher icon, version and unique package ID are correct in installed output | Not implemented |
| Firebase config injection | Supported services work in a generated APK using prebuilt shell SDKs | Not implemented |
| Offline acceptance | Install and launch a generated app in airplane mode; all bundled pages and media work | Not implemented |

CI may validate deterministic packaging fixtures and inspect generated APKs, but a desktop CI success is not proof of on-device APK creation or installation. A physical-device end-to-end test is required for the final acceptance milestone.


### Base Shell configuration contract (initial implementation)

The `:base-shell` module now parses a versioned `assets/appstudio-project.json` contract through `BaseShellConfig`. Version 1 requires:

- `format` = `appstudio-base-shell-config` and `formatVersion` = `1`.
- `appLabel`: 1–50 non-empty characters; used for the in-app native toolbar.
- `applicationId`: syntactically valid dot-separated Android package identifier.
- `versionCode`: positive integer; `versionName`: 1–32 non-empty characters.
- `entryPoint`: relative HTML path restricted to safe path segments; absolute paths and traversal are rejected.
- Configuration input is capped at 64 KiB. Invalid/missing configuration falls back to the generic shell defaults.

The configured entry point is now loaded through `https://appassets.androidplatform.net/assets/`, which matches the registered `WebViewAssetLoader` path handler. This fixes the previous root URL mismatch: the handler only serves requests under `/assets/`. Top-level navigation is restricted to that HTTPS host. Robolectric unit tests cover valid configuration, unsupported versions, malformed package IDs, unsafe entry paths, and label bounds; Android CI explicitly runs the `:base-shell:testDebugUnitTest` task.

**Important boundary:** `applicationId`, `versionCode` and `versionName` are validated metadata only at this stage. They do not rewrite the compiled manifest, launcher label/resource table, DEX package references, or APK signature. The installed shell remains `com.appstudio.baseshell` with the compiled launcher label `AppStudio Base` until a real repackaging/rebuild mechanism is implemented and device-tested.


### OpenJDK 17 image validation finding (2026-12-14)

The first full OpenJDK 17 build completed the `images` target but its post-build checker used the wrong path for `jdk.compiler.jmod`; the JDK image stores it at `jmods/jdk.compiler.jmod` at the JDK root. The checker was corrected, and the corrected full build subsequently passed on commit `cfc019ab958ca84b1f6bc0a9e1e889e6ff3de350` in GitHub Actions run [49240456061](https://github.com/Vali1370/AppStudio-Android/actions/runs/49240456061) (JDK workflow run #78). The run uploaded the complete `openjdk-17-android-arm64-api30` image artifact (242,326,493 bytes; artifact SHA-256 `287733c2aa8031d3eb00e28d126902e6a3d05f47596913073d85093232408327`) and a build-evidence archive (39,944 bytes; SHA-256 `f1c5d0055064b90de3193d9ab2a0b8eed91212ddedbe742d5d51c031003e232f`). The evidence inventory identifies 35 ARM64 ELF binaries, including `bin/java`, `bin/javac`, and JVM shared libraries. This proves that the pinned source and patch set can produce an Android/ARM64 JDK image in CI; it does **not** prove that the image launches on a physical Android device, or that Gradle, AAPT2, D8, zipalign, and signing work locally. The JDK artifact expires 2026-12-21, so it must be preserved in the repository's versioned toolchain distribution before that date if it is to be retained. AppStudio's device preflight checks for `toolchain/jdk/jmods/jdk.compiler.jmod` as well as the `jdk.compiler` module name in `release` metadata.


### OpenJDK image archive inspection

The successful JDK artifact ZIP was downloaded and independently checked against the GitHub artifact SHA-256 (`287733c2aa8031d3eb00e28d126902e6a3d05f47596913073d85093232408327`). The archive contains 623 entries and 495,831,043 bytes uncompressed, including `bin/java`, `bin/javac`, `lib/modules` (124.1 MiB), `lib/server/libjvm.so`, `jmods/jdk.compiler.jmod`, 70 JMOD files and 33 shared libraries. It also contains 62 `.debuginfo` files totaling about 184.9 MiB, plus demos, man pages, headers and source archives. These debug symbols and development extras should not be shipped in the end-user runtime bundle unless a specific build step requires them; keep the original CI artifact intact for reproducibility and create a separately hashed, minimized runtime distribution only after on-device JVM tests establish the required file set. The archive inspection is structural only: no Java process has yet been launched from this image on Android.


## Android Apktool integration candidate\n\nA pinned, gated evaluation for the Android-specific Apktool port is maintained in [APKTOOL_ANDROID_EVALUATION.md](APKTOOL_ANDROID_EVALUATION.md). It is not integrated yet: the AAR needs a matching runtime JAR bundle, upstream requires API 26 and legacy JNI packaging, and signing/device-install proof remains outstanding.\n\n## First-stage Base APK asset overlay implementation

The app now contains `BaseApkAssetInjector`, a deliberately limited first-stage packager. It creates an **unsigned intermediate APK archive** from the maintained Base Shell and a project asset set:

- Replaces the shell's complete `assets/` tree with a deterministic project overlay.
- Writes the versioned `assets/appstudio-project.json` and `assets/index.html` entries.
- Preserves non-asset entries such as `classes.dex` at the uncompressed-content level.
- Removes stale `META-INF` signature records because changing any ZIP entry invalidates APK signatures.
- Rejects traversal, absolute paths, backslashes, reserved-file overrides, duplicate entries, empty assets, files above 50 MiB, and project payloads above 200 MiB.
- Writes to a temporary file and refuses to overwrite either the source Base APK or an existing output.

This is a testable archive-staging primitive, **not an installable APK builder**. Rewriting the ZIP invalidates APK Signature Scheme v2/v3 signing blocks; the output is unsigned and has not been zip-aligned. It must not be installed or distributed. A later stage must run Android-compatible `zipalign -P 16`, sign with `apksigner`, and verify the signature. The class intentionally does not rewrite the binary manifest, package ID, launcher label/icon, version fields, compiled resources, or DEX. Consequently this first stage still produces an archive with the Base Shell's original package identity and is not the final per-project package-ID feature.

Unit tests cover preservation of DEX content, replacement of old assets, insertion of config/HTML/nested assets, removal of stale v1 signature records, and rejection of path traversal and reserved-file replacement. The next acceptance gate is a successful Android CI run for these tests, followed by a device-side experiment that aligns and signs the intermediate archive and confirms Package Manager installation. Only after that should package identity and manifest/resource rewriting be tackled as a separate milestone.
