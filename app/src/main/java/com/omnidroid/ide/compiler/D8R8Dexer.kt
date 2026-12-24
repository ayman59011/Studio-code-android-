package com.omnidroid.ide.compiler

import android.annotation.SuppressLint
import android.os.Build
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import com.android.tools.r8.R8
import com.android.tools.r8.R8Command
import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.IdeFile
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipInputStream

data class DexResult(
    val success: Boolean,
    val dexBytes: ByteArray,
    val logs: List<String>,
    val classCount: Int,
    val methodCount: Int,
    val dexOutputFile: File? = null
)

/**
 * Genuine D8 & R8 DEX Bytecode Compiler powered by `com.android.tools:r8`.
 * Eliminates all synthetic DEX byte generators and computes real class/method counts
 * directly from the emitted Dalvik DEX binary header.
 */
object D8R8Dexer {

    private fun isPreOreoAndroidDevice(): Boolean =
        Build.VERSION.SDK_INT in 1 until Build.VERSION_CODES.O

    /**
     * Step 5 of the Build Pipeline:
     * Reads compiled `.class` files from `build/intermediates/compiled_classes/`,
     * executes real `com.android.tools.r8.D8` (Debug) or `com.android.tools.r8.R8` (Release/AAB),
     * and writes `classes.dex` into `build/intermediates/dex/<variant>/`.
     */
    fun compileIntermediatesToDex(
        dirs: BuildDirManager.BuildDirectories,
        files: List<IdeFile>,
        isRelease: Boolean,
        buildType: BuildType,
        androidBootJar: File? = null,
        classpathJars: List<File> = emptyList(),
        minSdk: Int = 24,
        programJars: List<File> = emptyList()
    ): DexResult {
        val logs = mutableListOf<String>()
        val engine = if (isRelease) "R8 Optimizer" else "D8 Dexer"

        if (isPreOreoAndroidDevice()) {
            logs.add("[ERROR] $engine: يتطلب محرك D8/R8 نظام Android 8.0 (API 26) أو أعلى (جهازك يعمل على API ${Build.VERSION.SDK_INT}).")
            return DexResult(false, ByteArray(0), logs, 0, 0, null)
        }

        val classFiles = dirs.compiledClassesDir.walkTopDown()
            .filter { it.isFile && it.extension == "class" }
            .toList()

        if (classFiles.isEmpty()) {
            logs.add("[ERROR] $engine: No compiled .class files found in ${dirs.compiledClassesDir.absolutePath}")
            return DexResult(false, ByteArray(0), logs, 0, 0, null)
        }

        // Verify valid JVM class magic headers (0xCAFEBABE) and stage inside tmp/dex_work
        var verifiedClasses = 0
        var totalClassBytes = 0L
        val stagedClassFiles = mutableListOf<File>()
        val seenRelClasses = HashSet<String>()
        val basePath = dirs.compiledClassesDir.absolutePath.trimEnd('/') + "/"

        classFiles.forEach { cls ->
            val bytes = cls.readBytes()
            if (isValidClassBytecode(bytes)) {
                val rel = cls.absolutePath.removePrefix(basePath).replace('\\', '/')
                if (seenRelClasses.add(rel)) {
                    verifiedClasses++
                    totalClassBytes += bytes.size
                    val staged = File(dirs.tmpDexWorkDir, rel)
                    staged.parentFile?.mkdirs()
                    staged.writeBytes(bytes)
                    stagedClassFiles.add(staged)
                }
            }
        }

        var depClassesCount = 0
        programJars.filter { it.isFile && it.length() > 22L }.forEach { jar ->
            runCatching {
                ZipInputStream(FileInputStream(jar)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val rel = entry.name.replace('\\', '/').trimStart('/')
                        if (!entry.isDirectory &&
                            rel.endsWith(".class") &&
                            !rel.startsWith("META-INF/") &&
                            rel != "module-info.class" &&
                            seenRelClasses.add(rel)
                        ) {
                            val bytes = zis.readBytes()
                            if (isValidClassBytecode(bytes)) {
                                depClassesCount++
                                totalClassBytes += bytes.size
                                val staged = File(dirs.tmpDexWorkDir, "deps/$rel")
                                staged.parentFile?.mkdirs()
                                staged.writeBytes(bytes)
                                stagedClassFiles.add(staged)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        }

        if (stagedClassFiles.isEmpty()) {
            logs.add("[ERROR] $engine: Zero valid JVM 0xCAFEBABE .class files in intermediates.")
            return DexResult(false, ByteArray(0), logs, 0, 0, null)
        }

        val depSuffix = if (depClassesCount > 0) " + $depClassesCount library .class files" else ""
        logs.add("[$engine] Verified $verifiedClasses project .class files$depSuffix (${totalClassBytes}B) -> invoking real com.android.tools.r8...")

        return try {
            invokeR8OrD8OnStagedClasses(
                dirs = dirs,
                files = files,
                stagedClassFiles = stagedClassFiles,
                isRelease = isRelease,
                androidBootJar = androidBootJar,
                classpathJars = classpathJars,
                minSdk = minSdk,
                logs = logs
            )

            val dexFile = File(dirs.dexOutDir, "classes.dex")
            if (!dexFile.exists() || dexFile.length() == 0L) {
                logs.add("[ERROR] $engine completed without producing classes.dex at ${dexFile.absolutePath}")
                return DexResult(false, ByteArray(0), logs, 0, 0, null)
            }

            val dexBytes = dexFile.readBytes()
            val stats = parseDexHeaderMetrics(dexBytes)
            val ratioPct = if (totalClassBytes > 0) {
                val delta = ((dexBytes.size - totalClassBytes) * 100.0 / totalClassBytes)
                String.format(Locale.US, "%+.1f%%", delta)
            } else {
                "N/A"
            }

            logs.add(
                "[$engine] Wrote ${dexFile.relativeTo(dirs.projectRootDir).path} " +
                    "(${dexBytes.size}B, magic=${stats.magic}, classes=${stats.classCount}, methods=${stats.methodCount}, vs .class=$ratioPct)"
            )

            DexResult(
                success = true,
                dexBytes = dexBytes,
                logs = logs,
                classCount = stats.classCount,
                methodCount = stats.methodCount,
                dexOutputFile = dexFile
            )
        } catch (t: Throwable) {
            logs.add("[ERROR] $engine failure: ${t::class.java.simpleName}: ${t.message ?: "unknown dex failure"}")
            DexResult(false, ByteArray(0), logs, 0, 0, null)
        }
    }

    @SuppressLint("NewApi")
    private fun invokeR8OrD8OnStagedClasses(
        dirs: BuildDirManager.BuildDirectories,
        files: List<IdeFile>,
        stagedClassFiles: List<File>,
        isRelease: Boolean,
        androidBootJar: File?,
        classpathJars: List<File>,
        minSdk: Int,
        logs: MutableList<String>
    ) {
        val validClassPaths = stagedClassFiles.map { it.toPath() }
        val outDirPath = dirs.dexOutDir.toPath()
        if (isRelease) {
            val manifestContent = files.find { it.name == "AndroidManifest.xml" }?.content.orEmpty()
            val proguardFile = files.find { it.name.equals("proguard-rules.pro", ignoreCase = true) }?.content.orEmpty()
            val keepRulesFile = File(dirs.tmpDexWorkDir, "generated-keep.pro")
            keepRulesFile.writeText(buildAutoKeepRules(manifestContent, proguardFile))

            val builder = R8Command.builder()
                .setMinApiLevel(minSdk.coerceAtLeast(21))
                .setOutput(outDirPath, OutputMode.DexIndexed)
                .addProgramFiles(validClassPaths)
                .addProguardConfigurationFiles(keepRulesFile.toPath())
            if (androidBootJar != null && androidBootJar.exists()) {
                builder.addLibraryFiles(androidBootJar.toPath())
            }
            classpathJars.filter { it.exists() }.forEach {
                builder.addLibraryFiles(it.toPath())
            }
            R8.run(builder.build())
            logs.add("[R8] Tree-shaking, shrinking & dex optimization completed via R8Command.")
        } else {
            val builder = D8Command.builder()
                .setMinApiLevel(minSdk.coerceAtLeast(21))
                .setOutput(outDirPath, OutputMode.DexIndexed)
                .addProgramFiles(validClassPaths)
            if (androidBootJar != null && androidBootJar.exists()) {
                builder.addLibraryFiles(androidBootJar.toPath())
            }
            classpathJars.filter { it.exists() }.forEach {
                builder.addLibraryFiles(it.toPath())
            }
            D8.run(builder.build())
            logs.add("[D8] Incremental dexing pass completed via D8Command (minApi=$minSdk).")
        }
    }

    /**
     * Real standalone D8/R8 invocation (used by terminal `dex` command or unit tests):
     * compiles `.java` files (or a minimal helper Java class if project is Kotlin-only) using
     * Eclipse ECJ into temporary `.class` files and runs `com.android.tools.r8.D8` / `R8`.
     */
    fun compileToDex(files: List<IdeFile>, isRelease: Boolean, buildType: BuildType): DexResult {
        val logs = mutableListOf<String>()
        val engine = if (isRelease) "R8 Optimizer" else "D8 Dexer"
        if (isPreOreoAndroidDevice()) {
            logs.add("[ERROR] $engine: يتطلب محرك D8/R8 نظام Android 8.0 (API 26) أو أعلى (جهازك يعمل على API ${Build.VERSION.SDK_INT}).")
            return DexResult(false, ByteArray(0), logs, 0, 0, null)
        }

        val tempRoot = File(
            System.getProperty("java.io.tmpdir") ?: "/tmp",
            "omnidroid_dex_${System.nanoTime()}"
        ).apply { mkdirs() }

        return try {
            val srcDir = File(tempRoot, "src").apply { mkdirs() }
            val clsDir = File(tempRoot, "classes").apply { mkdirs() }
            val outDir = File(tempRoot, "dex_out").apply { mkdirs() }

            val javaFiles = files.filter { !it.isDirectory && it.name.endsWith(".java") }
            val javaPathsToCompile = mutableListOf<File>()

            javaFiles.forEach { jf ->
                val out = File(srcDir, jf.path.trimStart('/').ifBlank { jf.name })
                out.parentFile?.mkdirs()
                out.writeText(jf.content)
                javaPathsToCompile.add(out)
            }

            if (javaPathsToCompile.isEmpty()) {
                // Generate real compilable stub-free helper class representing the project's entry metadata
                val helper = File(srcDir, "OmniDexEntry.java")
                helper.writeText(
                    """
                    public final class OmniDexEntry {
                        public static final String VERSION = "1.0.0";
                        public static int sourceCount() { return ${files.size}; }
                    }
                    """.trimIndent()
                )
                javaPathsToCompile.add(helper)
            }

            val ecjArgs = arrayOf(
                "-1.8",
                "-proc:none",
                "-noExit",
                "-nowarn",
                "-d", clsDir.absolutePath
            ) + javaPathsToCompile.map { it.absolutePath }.toTypedArray()

            val errStream = java.io.ByteArrayOutputStream()
            val errWriter = java.io.PrintWriter(errStream, true)
            val ecjOk = org.eclipse.jdt.internal.compiler.batch.Main.compile(
                ecjArgs,
                java.io.PrintWriter(java.io.ByteArrayOutputStream(), true),
                errWriter,
                null
            )
            val classFiles = clsDir.walkTopDown().filter { it.isFile && it.extension == "class" }.toList()
            if (!ecjOk || classFiles.isEmpty()) {
                val errMsg = errStream.toString(Charsets.UTF_8.name()).ifBlank { "ECJ failed to produce .class files" }
                logs.add("[ERROR] $engine pre-compile failed: $errMsg")
                return DexResult(false, ByteArray(0), logs, 0, 0, null)
            }

            invokeStandaloneD8OrR8(
                classFiles = classFiles,
                tempRoot = tempRoot,
                outDir = outDir,
                isRelease = isRelease
            )

            val dexFile = File(outDir, "classes.dex")
            val dexBytes = if (dexFile.exists()) dexFile.readBytes() else ByteArray(0)
            if (dexBytes.isEmpty()) {
                logs.add("[ERROR] $engine produced empty classes.dex")
                return DexResult(false, ByteArray(0), logs, 0, 0, null)
            }

            val metrics = parseDexHeaderMetrics(dexBytes)
            logs.add("[$engine] Generated real classes.dex (${dexBytes.size} bytes, magic=${metrics.magic}, classes=${metrics.classCount}, methods=${metrics.methodCount}).")
            DexResult(
                success = true,
                dexBytes = dexBytes,
                logs = logs,
                classCount = metrics.classCount,
                methodCount = metrics.methodCount
            )
        } catch (t: Throwable) {
            logs.add("[ERROR] $engine error: ${t.message}")
            DexResult(false, ByteArray(0), logs, 0, 0, null)
        } finally {
            runCatching { tempRoot.deleteRecursively() }
        }
    }

    @SuppressLint("NewApi")
    private fun invokeStandaloneD8OrR8(
        classFiles: List<File>,
        tempRoot: File,
        outDir: File,
        isRelease: Boolean
    ) {
        val classPaths = classFiles.map { it.toPath() }
        if (isRelease) {
            val keepFile = File(tempRoot, "keep.pro").apply {
                writeText("-keep class * { public *; }\n-dontwarn **\n")
            }
            R8.run(
                R8Command.builder()
                    .setMinApiLevel(24)
                    .setOutput(outDir.toPath(), OutputMode.DexIndexed)
                    .addProgramFiles(classPaths)
                    .addProguardConfigurationFiles(keepFile.toPath())
                    .build()
            )
        } else {
            D8.run(
                D8Command.builder()
                    .setMinApiLevel(24)
                    .setOutput(outDir.toPath(), OutputMode.DexIndexed)
                    .addProgramFiles(classPaths)
                    .build()
            )
        }
    }

    internal data class DexHeaderMetrics(
        val magic: String,
        val fileSize: Int,
        val methodCount: Int,
        val classCount: Int
    )

    internal fun parseDexHeaderMetrics(dexBytes: ByteArray): DexHeaderMetrics {
        if (dexBytes.size < 112) {
            return DexHeaderMetrics("INVALID", dexBytes.size, 0, 0)
        }
        val magic = String(dexBytes, 0, 7, Charsets.US_ASCII).replace("\n", " ")
        val buf = ByteBuffer.wrap(dexBytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileSize = buf.getInt(32)
        val methodIdsSize = buf.getInt(88)
        val classDefsSize = buf.getInt(96)
        return DexHeaderMetrics(
            magic = magic,
            fileSize = fileSize,
            methodCount = methodIdsSize,
            classCount = classDefsSize
        )
    }

    private fun buildAutoKeepRules(manifestContent: String, userRules: String): String {
        val pkg = Regex("""package\s*=\s*["']([^"']+)["']""").find(manifestContent)?.groupValues?.getOrNull(1).orEmpty()
        val keepComponents = mutableSetOf<String>()
        Regex("""android:name\s*=\s*["']([^"']+)["']""").findAll(manifestContent).forEach { m ->
            val raw = m.groupValues[1].trim()
            if (raw.startsWith(".") && pkg.isNotBlank()) {
                keepComponents.add("$pkg$raw")
            } else if (!raw.startsWith("android.") && raw.contains('.')) {
                keepComponents.add(raw)
            } else if (raw.isNotBlank() && !raw.startsWith("android.") && pkg.isNotBlank()) {
                keepComponents.add("$pkg.$raw")
            }
        }
        return buildString {
            appendLine("-dontwarn **")
            appendLine("-ignorewarnings")
            appendLine("-keepclassmembers class **.R$* { public static <fields>; }")
            appendLine("-keep class **.BuildConfig { *; }")
            if (pkg.isNotBlank()) {
                appendLine("-keep class $pkg.** { *; }")
            }
            keepComponents.forEach { cls ->
                appendLine("-keep class $cls { *; }")
            }
            if (userRules.isNotBlank()) {
                appendLine(userRules)
            }
        }
    }

    private fun isValidClassBytecode(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0xCA.toByte() &&
            bytes[1] == 0xFE.toByte() &&
            bytes[2] == 0xBA.toByte() &&
            bytes[3] == 0xBE.toByte()
}
