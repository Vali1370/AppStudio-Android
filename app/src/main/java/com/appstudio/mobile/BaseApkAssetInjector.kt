package com.appstudio.mobile

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Creates an unsigned asset-overlay APK archive from the maintained Base Shell.
 *
 * This deliberately does not edit AndroidManifest.xml, resources.arsc, DEX, package identity,
 * version metadata, or signatures. The result is an intermediate archive only; it must be
 * zip-aligned and signed with apksigner before it can be installed.
 */
object BaseApkAssetInjector {
    private const val CONFIG_PATH = "assets/appstudio-project.json"
    private const val ENTRY_PATH = "assets/index.html"
    private const val MAX_FILE_BYTES = 50L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 200L * 1024 * 1024

    /**
     * Replaces the Base Shell's complete assets/ tree with [projectAssets], plus the versioned
     * shell config and entry HTML. All non-assets APK entries are copied unchanged at content
     * level. Existing APK signature metadata is removed because any archive rewrite invalidates it.
     *
     * [projectAssets] keys are paths relative to assets/, for example "css/site.css".
     */
    fun createUnsignedOverlay(
        baseApk: File,
        outputApk: File,
        configJson: ByteArray,
        entryHtml: ByteArray,
        projectAssets: Map<String, ByteArray>
    ) {
        require(baseApk.isFile && baseApk.length() > 0) { "Base APK does not exist or is empty." }
        require(baseApk.canonicalFile != outputApk.canonicalFile) {
            "Output must not overwrite the source Base APK."
        }
        require(!outputApk.exists()) {
            "Output archive already exists; choose a new destination."
        }
        require(configJson.isNotEmpty() && configJson.size <= 64 * 1024) {
            "Shell configuration must contain 1 to 65536 bytes."
        }
        require(entryHtml.isNotEmpty() && entryHtml.size <= MAX_FILE_BYTES) {
            "Entry HTML must contain 1 byte to 50 MiB."
        }

        val overlay = linkedMapOf<String, ByteArray>()
        overlay[CONFIG_PATH] = configJson
        overlay[ENTRY_PATH] = entryHtml
        var totalBytes = configJson.size.toLong() + entryHtml.size.toLong()

        projectAssets.toSortedMap().forEach { (relativePath, bytes) ->
            validateRelativeAssetPath(relativePath)
            val apkPath = "assets/$relativePath"
            require(apkPath != CONFIG_PATH && apkPath != ENTRY_PATH) {
                "Project assets cannot replace reserved shell files."
            }
            require(bytes.isNotEmpty() && bytes.size.toLong() <= MAX_FILE_BYTES) {
                "Each project asset must contain 1 byte to 50 MiB: $relativePath"
            }
            totalBytes += bytes.size
            require(totalBytes <= MAX_TOTAL_BYTES) { "Project assets exceed the 200 MiB total limit." }
            require(overlay.put(apkPath, bytes) == null) { "Duplicate project asset: $relativePath" }
        }
        require(totalBytes <= MAX_TOTAL_BYTES) { "Project package exceeds the 200 MiB total limit." }

        val outputDirectory = outputApk.absoluteFile.parentFile
            ?: throw IllegalArgumentException("Output directory is unavailable.")
        require(outputDirectory.isDirectory || outputDirectory.mkdirs()) {
            "Could not create the output directory."
        }
        // Use a unique sibling temp file. Never delete a predictable path such as
        // "<output>.tmp", because that path may belong to the user.
        val tempPrefix = (outputApk.name + ".").padEnd(3, '_')
        val temp = File.createTempFile(tempPrefix, ".tmp", outputDirectory)
        try {
            val written = HashSet<String>()
            ZipOutputStream(FileOutputStream(temp)).use { output ->
                ZipInputStream(FileInputStream(baseApk)).use { input ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        val name = entry.name
                        if (isSignatureEntry(name) || name == "META-INF/") {
                            input.closeEntry()
                            continue
                        }
                        if (name.startsWith("assets/")) {
                            input.closeEntry()
                            continue
                        }
                        require(written.add(name)) { "Base APK contains duplicate ZIP entry: $name" }
                        output.putNextEntry(ZipEntry(name))
                        input.copyTo(output)
                        output.closeEntry()
                        input.closeEntry()
                    }
                }
                overlay.forEach { (path, bytes) ->
                    require(written.add(path)) { "Duplicate output ZIP entry: $path" }
                    output.putNextEntry(ZipEntry(path))
                    output.write(bytes)
                    output.closeEntry()
                }
            }
            if (outputApk.exists()) {
                throw IllegalStateException("Output archive appeared while packaging; refusing to overwrite it.")
            }
            if (!temp.renameTo(outputApk)) {
                throw IllegalStateException("Could not finalize unsigned overlay archive.")
            }
        } catch (error: Exception) {
            temp.delete()
            throw error
        }
    }

    private fun validateRelativeAssetPath(path: String) {
        require(path.isNotBlank() && path.length <= 240 && !path.startsWith("/") && !path.contains('\\')) {
            "Invalid project asset path."
        }
        val segments = path.split('/')
        require(segments.all { segment ->
            segment.isNotEmpty() && segment != "." && segment != ".." &&
                segment.matches(Regex("[A-Za-z0-9_.-]{1,100}"))
        }) { "Unsafe project asset path: $path" }
    }

    private fun isSignatureEntry(name: String): Boolean {
        if (!name.startsWith("META-INF/", ignoreCase = true)) return false
        val leaf = name.substringAfterLast('/').uppercase()
        return leaf == "MANIFEST.MF" || leaf.endsWith(".SF") || leaf.endsWith(".RSA") ||
            leaf.endsWith(".DSA") || leaf.endsWith(".EC") || leaf.startsWith("SIG-")
    }
}
