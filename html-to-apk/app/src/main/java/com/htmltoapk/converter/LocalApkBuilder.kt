package com.htmltoapk.converter

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import java.io.File
import java.io.FileOutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.HashSet
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Creates an unsigned shell archive, injects a bounded project payload, then
 * signs and verifies it locally. Package identity and resources are inherited
 * from the bundled shell; this class does not rewrite the binary manifest.
 */
class LocalApkBuilder(private val context: Context) {
    companion object {
        private const val MAX_BASE_ENTRIES = 20_000
        private const val MAX_BASE_ENTRY_BYTES = 100L * 1024 * 1024
        private const val MAX_BASE_TOTAL_BYTES = 300L * 1024 * 1024
        private const val MAX_PROJECT_FILES = 10_000
        private const val MAX_PROJECT_FILE_BYTES = 40L * 1024 * 1024
        private const val MAX_PROJECT_TOTAL_BYTES = 150L * 1024 * 1024
        private const val MAX_PATH_LENGTH = 512
    }

    fun build(project: File, output: File) {
        require(project.isDirectory) { "پوشه پروژه معتبر نیست" }
        require(File(project, "index.html").isFile) { "index.html وجود ندارد" }
        val base = File(context.cacheDir, "base-shell.apk")
        val unsigned = File(context.cacheDir, "unsigned-html-app.apk")
        val staged = File(output.parentFile ?: context.cacheDir, output.name + ".partial")
        try {
            context.assets.open("base-shell.apk").use { input ->
                base.outputStream().use { input.copyTo(it) }
            }
            unsigned.delete()
            staged.delete()
            inject(base, project, unsigned)
            sign(unsigned, staged)
            val verification = ApkVerifier.Builder(staged).build().verify()
            require(verification.isVerified) {
                "امضای APK معتبر نیست: ${verification.errors.joinToString()}"
            }
            output.parentFile?.mkdirs()
            if (output.exists()) {
                require(output.delete()) { "فایل خروجی قبلی قابل جایگزینی نیست" }
            }
            require(staged.renameTo(output)) { "انتقال APK نهایی ناموفق بود" }
        } finally {
            unsigned.delete()
            staged.delete()
            base.delete()
        }
    }

    private fun inject(base: File, project: File, out: File) {
        val names = HashSet<String>()
        val buffer = ByteArray(16 * 1024)
        var baseEntries = 0
        var baseTotal = 0L

        ZipInputStream(base.inputStream()).use { input ->
            ZipOutputStream(FileOutputStream(out)).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    baseEntries++
                    require(baseEntries <= MAX_BASE_ENTRIES) { "تعداد فایل‌های Base APK بیش از حد مجاز است" }

                    // The project's assets replace the shell's assets. Signature
                    // metadata must also be dropped because the archive changes.
                    if (entry.name.startsWith("assets/") || entry.name.startsWith("META-INF/")) {
                        input.closeEntry()
                        continue
                    }

                    validateArchivePath(entry.name, entry.isDirectory)
                    require(names.add(entry.name)) { "ورودی تکراری در Base APK: ${entry.name}" }
                    zip.putNextEntry(ZipEntry(entry.name).apply { time = 0L })
                    var entryBytes = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        entryBytes += count
                        baseTotal += count
                        require(entryBytes <= MAX_BASE_ENTRY_BYTES) { "یکی از ورودی‌های Base APK بیش از حد بزرگ است" }
                        require(baseTotal <= MAX_BASE_TOTAL_BYTES) { "حجم بازشده Base APK بیش از حد مجاز است" }
                        zip.write(buffer, 0, count)
                    }
                    zip.closeEntry()
                    input.closeEntry()
                }

                val root = project.canonicalFile
                var projectFiles = 0
                var projectTotal = 0L
                project.walkTopDown().filter { it.isFile }.forEach { file ->
                    val canonical = file.canonicalFile
                    require(canonical.path.startsWith(root.path + File.separator)) {
                        "فایل پروژه خارج از پوشه اصلی است"
                    }
                    val relative = file.relativeTo(root).invariantSeparatorsPath
                    validateArchivePath(relative)
                    projectFiles++
                    require(projectFiles <= MAX_PROJECT_FILES) { "تعداد فایل‌های پروژه بیش از حد مجاز است" }
                    val size = file.length()
                    require(size <= MAX_PROJECT_FILE_BYTES) { "فایل پروژه بیش از ۴۰ مگابایت است: $relative" }
                    projectTotal += size
                    require(projectTotal <= MAX_PROJECT_TOTAL_BYTES) { "حجم کل پروژه بیش از ۱۵۰ مگابایت است" }

                    val archiveName = "assets/$relative"
                    require(names.add(archiveName)) { "نام فایل تکراری: $relative" }
                    zip.putNextEntry(ZipEntry(archiveName).apply { time = 0L })
                    file.inputStream().use { source ->
                        var copied = 0L
                        while (true) {
                            val count = source.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= MAX_PROJECT_FILE_BYTES) { "فایل هنگام خواندن از حد مجاز عبور کرد" }
                            zip.write(buffer, 0, count)
                        }
                    }
                    zip.closeEntry()
                }
            }
        }
    }

    private fun validateArchivePath(path: String, isDirectory: Boolean = false) {
        require(path.isNotBlank() && path.length <= MAX_PATH_LENGTH) { "مسیر فایل نامعتبر یا بیش از حد طولانی است" }
        require(!path.startsWith("/") && !path.contains(92.toChar())) { "مسیر مطلق یا دارای جداکننده نامعتبر است" }
        // ZIP directory entries conventionally end in '/'. Ignore only that
        // final separator while validating; interior or repeated separators
        // remain rejected.
        val checkedPath = if (isDirectory && path.endsWith("/")) path.dropLast(1) else path
        require(checkedPath.isNotBlank()) { "مسیر پوشه نامعتبر است" }
        val segments = checkedPath.split('/')
        require(segments.all { it.isNotBlank() && it != "." && it != ".." && it.length <= 128 }) {
            "مسیر فایل شامل بخش نامعتبر است"
        }
    }

    private fun sign(input: File, output: File) {
        val alias = "html-to-apk-local-signing-v1"
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(alias)) {
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            generator.initialize(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .build()
            )
            generator.generateKeyPair()
        }
        val privateKey = keyStore.getKey(alias, null) as PrivateKey
        val certificates = keyStore.getCertificateChain(alias).map { it as X509Certificate }
        ApkSigner.Builder(
            listOf(ApkSigner.SignerConfig.Builder("HTML Converter", privateKey, certificates).build())
        )
            .setInputApk(input)
            .setOutputApk(output)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()
        require(output.isFile && output.length() > 0) { "APK خروجی خالی است" }
    }
}
