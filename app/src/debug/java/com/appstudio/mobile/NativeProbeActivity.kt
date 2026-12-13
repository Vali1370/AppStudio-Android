package com.appstudio.mobile

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Debug-only manual probe screen.
 *
 * Launch with:
 * adb shell am start -n com.appstudio.mobile/.NativeProbeActivity
 */
class NativeProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val output = TextView(this).apply {
            textSize = 15f
            setPadding(32, 32, 32, 32)
            text = "در حال اجرای آزمون باینری native…"
        }
        setContentView(output)

        Thread {
            val result = runProbe()
            runOnUiThread { output.text = result }
        }.start()
    }

    private fun runProbe(): String {
        val executable = File(applicationInfo.nativeLibraryDir, "libappstudio_probe.so")
        if (!executable.isFile) {
            return "PROBE_NOT_FOUND\nمسیر بررسی‌شده: ${executable.absolutePath}"
        }

        val logFile = File(cacheDir, "native-probe-output.txt")
        return try {
            val process = ProcessBuilder(executable.absolutePath)
                .redirectErrorStream(true)
                .redirectOutput(logFile)
                .start()

            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                "PROBE_TIMEOUT\nاجرای باینری بیش از ۱۰ ثانیه طول کشید.\nمسیر: ${executable.absolutePath}"
            } else {
                val output = logFile.takeIf { it.isFile }?.readText().orEmpty()
                "exitCode=${process.exitValue()}\npath=${executable.absolutePath}\n\n$output"
            }
        } catch (error: Exception) {
            "PROBE_EXECUTION_FAILED\n${error.javaClass.simpleName}: ${error.message}\npath=${executable.absolutePath}"
        }
    }
}
