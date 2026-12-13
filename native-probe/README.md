# AppStudio native executable probe

This is an isolated proof-of-concept source target. It is **not wired into the
AppStudio APK yet** and does not build user projects.

## Build an Android executable

Use an installed Android NDK and CMake. Example for ARM64:

```bash
cmake -S native-probe -B native-probe/build-arm64 \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-24 \
  -DCMAKE_BUILD_TYPE=Release
cmake --build native-probe/build-arm64 --config Release
```

The expected output is:

```
native-probe/build-arm64/libappstudio_probe.so
```

Despite its suffix, this must be an executable PIE ELF, not an ELF shared
library. Check it before packaging:

```bash
file native-probe/build-arm64/libappstudio_probe.so
readelf -h native-probe/build-arm64/libappstudio_probe.so
```

The ELF header should report type `DYN` (PIE executable). Build separately
for every ABI that AppStudio intends to support.

## Device test still required

The next integration step is to package this exact file under
`app/src/debug/jniLibs/<abi>/libappstudio_probe.so`, enable
`android:extractNativeLibs="true"` in the debug manifest overlay, and invoke
the extracted path under `ApplicationInfo.nativeLibraryDir`. The app must
verify the expected marker, ABI, exit code and timeout on a physical Android
device with AppStudio still targeting API 35.

Do not copy the executable to `filesDir` and execute it from there. Do not
ship this diagnostic probe in release builds. A successful host-side CMake
build alone does not prove Android package extraction or execution.
