package com.vibe.build.engine.compiler

import android.content.Context
import android.util.Log
import com.sun.tools.javac.api.JavacTool
import com.sun.tools.javac.file.JavacFileManager
import com.vibe.build.engine.internal.BuildStep
import com.vibe.build.engine.internal.BuildWorkspace
import com.vibe.build.engine.internal.RecordingLogger
import com.vibe.build.engine.model.BuildArtifact
import com.vibe.build.engine.model.BuildResult
import com.vibe.build.engine.model.BuildStage
import com.vibe.build.engine.model.CompileInput
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import javax.tools.Diagnostic
import javax.tools.JavaFileObject
import javax.tools.StandardLocation

open class JavacCompiler(
    context: Context,
) : BuildStep(context, BuildStage.COMPILE), com.vibe.build.engine.pipeline.Compiler {

    private val tag = "BuildEngine-Javac"

    override suspend fun compile(input: CompileInput): BuildResult = run(input)

    override suspend fun execute(
        input: CompileInput,
        workspace: BuildWorkspace,
        logger: RecordingLogger,
    ): BuildResult {
        val javaSources = workspace.allJavaSources()
        require(javaSources.isNotEmpty()) { "No Java sources found under ${workspace.sourceDir.absolutePath}" }
        Log.d(
            tag,
            "Compiling ${javaSources.size} Java files from ${workspace.sourceDir.absolutePath} and ${workspace.generatedSourcesDir.absolutePath}",
        )

        if (workspace.classesDir.exists()) {
            workspace.classesDir.deleteRecursively()
        }
        workspace.classesDir.mkdirs()

        // Separate R.java files (generated, large) from user source files.
        // R.java files are compiled in small batches to avoid OOM on memory-constrained devices,
        // since each R.java can be several MB and Javac holds all parsed ASTs in memory.
        val genPrefix = workspace.generatedSourcesDir.absolutePath
        val rJavaFiles = javaSources.filter {
            it.absolutePath.startsWith(genPrefix) && it.name == "R.java"
        }
        val userSources = javaSources.filter {
            !(it.absolutePath.startsWith(genPrefix) && it.name == "R.java")
        }

        if (rJavaFiles.isNotEmpty()) {
            Log.d(tag, "Phase 1: Compiling ${rJavaFiles.size} R.java files in batches of $R_JAVA_BATCH_SIZE")
            rJavaFiles.chunked(R_JAVA_BATCH_SIZE).forEachIndexed { idx, batch ->
                Log.d(tag, "R.java batch ${idx + 1}/${(rJavaFiles.size + R_JAVA_BATCH_SIZE - 1) / R_JAVA_BATCH_SIZE}: ${batch.size} files")
                compileFiles(batch, workspace, input, logger)
                // Hint GC between batches to reclaim parsed AST memory
                System.gc()
            }
        }

        if (userSources.isNotEmpty()) {
            val fingerprint = userCompileFingerprint(userSources, rJavaFiles, workspace, input)
            val cacheRoot = File(workspace.rootDir, ".appstudio-cache/javac-user")
            val cacheDir = File(cacheRoot, fingerprint)
            val cachedClasses = cacheDir.exists() && cacheDir.walkTopDown().any { it.isFile && it.extension == "class" }

            if (cachedClasses) {
                Log.d(tag, "User bytecode cache hit ($fingerprint); skipping Javac for ${userSources.size} source files")
                copyClassFiles(cacheDir, workspace.classesDir)
            } else {
                Log.d(tag, "User bytecode cache miss; compiling ${userSources.size} source files")
                cacheRoot.mkdirs()
                val temporaryClasses = File(cacheRoot, "$fingerprint.tmp")
                temporaryClasses.deleteRecursively()
                temporaryClasses.mkdirs()
                compileFiles(userSources, workspace, input, logger, temporaryClasses)
                copyClassFiles(temporaryClasses, workspace.classesDir)
                cacheDir.deleteRecursively()
                check(temporaryClasses.renameTo(cacheDir)) {
                    "Could not finalize cached Java bytecode at ${cacheDir.absolutePath}"
                }
                cacheRoot.listFiles()?.filter { it != cacheDir }?.forEach { it.deleteRecursively() }
            }
        }

        return BuildResult.success(
            artifacts = listOf(
                BuildArtifact(
                    stage = BuildStage.COMPILE,
                    path = workspace.classesDir.absolutePath,
                    description = "JavacTool .class outputs",
                ),
            ),
            logs = logger.entries,
        )
    }

    private fun compileFiles(
        sources: List<File>,
        workspace: BuildWorkspace,
        input: CompileInput,
        logger: RecordingLogger,
        outputDir: File = workspace.classesDir,
    ) {
        outputDir.mkdirs()
        var hasErrors = false
        val tool = JavacTool.create()
        val diagnosticListener = javax.tools.DiagnosticListener<JavaFileObject> { diagnostic ->
            val wrapper = com.tyron.builder.model.DiagnosticWrapper(diagnostic)
            when (diagnostic.kind) {
                Diagnostic.Kind.ERROR -> {
                    hasErrors = true
                    logger.error(wrapper)
                }
                Diagnostic.Kind.WARNING, Diagnostic.Kind.MANDATORY_WARNING -> {
                    logger.warning(wrapper)
                }
                else -> {
                    logger.debug(wrapper)
                }
            }
        }
        val fileManager = tool.getStandardFileManager(
            diagnosticListener,
            Locale.getDefault(),
            StandardCharsets.UTF_8,
        )
        if (fileManager is JavacFileManager) {
            fileManager.setSymbolFileEnabled(false)
        }

        val classpath = input.classpathEntries.map(::File).filter { it.exists() } +
            listOfNotNull(workspace.androidxClassesJar) +
            listOfNotNull(workspace.shadowRuntimeJar) +
            listOfNotNull(workspace.jsoupJar) +
            workspace.classesDir
        fileManager.setLocation(StandardLocation.CLASS_OUTPUT, listOf(outputDir))
        fileManager.setLocation(
            StandardLocation.PLATFORM_CLASS_PATH,
            listOf(workspace.bootstrapJar, workspace.lambdaStubsJar),
        )
        fileManager.setLocation(StandardLocation.CLASS_PATH, classpath)
        fileManager.setLocation(
            StandardLocation.SOURCE_PATH,
            listOf(workspace.sourceDir, workspace.generatedSourcesDir).filter { it.exists() },
        )

        val options = listOf(
            "-source", "1.8",
            "-target", "1.8",
            "-encoding", StandardCharsets.UTF_8.name(),
        )

        val success = try {
            val task = tool.getTask(
                null,
                fileManager,
                diagnosticListener,
                options,
                null,
                fileManager.getJavaFileObjectsFromFiles(sources),
            )
            task.call()
        } finally {
            closeQuietly(fileManager)
        }

        if (!success || hasErrors) {
            Log.e(
                tag,
                "JavacTool failed. success=$success, hasErrors=$hasErrors, sources=${sources.joinToString { it.absolutePath }}",
            )
        }
        check(success && !hasErrors) {
            "JavacTool compilation failed. See logcat tag $tag for source list and diagnostics."
        }
    }

    private fun userCompileFingerprint(
        userSources: List<File>,
        rJavaFiles: List<File>,
        workspace: BuildWorkspace,
        input: CompileInput,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(value: String) {
            digest.update(value.toByteArray(StandardCharsets.UTF_8))
            digest.update(0)
        }
        fun addFile(file: File) {
            add(file.name)
            add(file.length().toString())
            file.inputStream().buffered().use { stream ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
        }

        add("appstudio-javac-user-cache-v1")
        add("-source=1.8;-target=1.8;-encoding=UTF-8")
        (userSources + rJavaFiles).distinct().sortedBy { it.absolutePath }.forEach { addFile(it) }
        val classpath = (
            input.classpathEntries.map(::File) +
                listOfNotNull(workspace.androidxClassesJar, workspace.shadowRuntimeJar, workspace.jsoupJar) +
                listOf(workspace.bootstrapJar, workspace.lambdaStubsJar)
            ).filter { it.isFile }.distinct().sortedBy { it.absolutePath }
        classpath.forEach { addFile(it) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun copyClassFiles(sourceDir: File, targetDir: File) {
        sourceDir.walkTopDown()
            .filter { it.isFile && it.extension == "class" }
            .forEach { source ->
                val relative = source.relativeTo(sourceDir)
                val target = File(targetDir, relative.path)
                target.parentFile?.mkdirs()
                source.copyTo(target, overwrite = true)
            }
    }

    private fun closeQuietly(fileManager: javax.tools.StandardJavaFileManager) {
        try {
            fileManager.close()
        } catch (_: IOException) {
        }
    }

    companion object {
        /**
         * Number of R.java files to compile per Javac invocation.
         * Each R.java can be several MB; compiling too many at once causes OOM
         * on devices with a 192MB heap limit.
         */
        private const val R_JAVA_BATCH_SIZE = 3
    }
}
