package com.omnidroid.ide.dependencies

import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.network.IdeNetworkTrafficRecorder
import com.omnidroid.ide.terminal.IdeLogBus
import com.omnidroid.ide.terminal.LogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

data class VerifiedDependencyResult(
    val coordinate: String,
    val repository: String,
    val resolvedVersion: String,
    val pomOrMetaSizeBytes: Long,
    val latencyMs: Long,
    val transitiveDependencies: List<String> = emptyList()
)

data class FailedDependencyResult(
    val coordinate: String,
    val reason: String,
    val httpStatus: Int = 0
)

data class DependencyVerificationReport(
    val verified: List<VerifiedDependencyResult>,
    val failed: List<FailedDependencyResult>,
    val skippedNonExternal: List<String>,
    val logs: List<String>,
    val durationMs: Long
) {
    val isAllVerified: Boolean get() = failed.isEmpty()
}

/**
 * Live Maven (Google Maven, Maven Central, JitPack) and Dart pub.dev HTTP dependency resolver.
 * Never returns fabricated versions or fake success on 404/network failure.
 */
object RealDependencyResolver {

    private val client get() = IdeNetworkTrafficRecorder.client

    suspend fun verifyProjectDependencies(
        files: List<IdeFile>,
        cacheDir: java.io.File? = null,
        onLog: (String) -> Unit = {}
    ): DependencyVerificationReport = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val logs = mutableListOf<String>()
        val verified = mutableListOf<VerifiedDependencyResult>()
        val failed = mutableListOf<FailedDependencyResult>()
        val skipped = mutableListOf<String>()

        fun emit(msg: String) {
            logs.add(msg)
            onLog(msg)
        }

        val buildFiles = files.filter {
            !it.isDirectory && (
                it.name == "build.gradle.kts" ||
                    it.name == "build.gradle" ||
                    it.name == "pubspec.yaml" ||
                    it.name == "Cargo.toml"
                )
        }
        if (buildFiles.isEmpty()) {
            emit("[DepsResolver] No build.gradle.kts / build.gradle / pubspec.yaml / Cargo.toml found in project.")
            return@withContext DependencyVerificationReport(
                verified = emptyList(),
                failed = emptyList(),
                skippedNonExternal = emptyList(),
                logs = logs,
                durationMs = System.currentTimeMillis() - startTime
            )
        }

        val declaredPairs = buildFiles.flatMap { bf ->
            LibraryManager.parseProjectDependencies(bf).map { it to bf.name }
        }.distinctBy { it.first }

        if (declaredPairs.isEmpty()) {
            emit("[DepsResolver] 0 external dependencies declared in ${buildFiles.joinToString { it.path }}.")
            return@withContext DependencyVerificationReport(
                verified = emptyList(),
                failed = emptyList(),
                skippedNonExternal = emptyList(),
                logs = logs,
                durationMs = System.currentTimeMillis() - startTime
            )
        }

        emit("[DepsResolver] Verifying ${declaredPairs.size} declared dependencies against Google Maven / Maven Central / pub.dev / crates.io...")

        for ((raw, buildFileName) in declaredPairs) {
            val isFlutter = buildFileName == "pubspec.yaml"
            val isRust = buildFileName == "Cargo.toml"
            if (isRust) {
                val crateName = raw.substringBefore(":").trim()
                val rawConstraint = raw.substringAfter(":", "").trim()
                if (rawConstraint.startsWith("path:") || rawConstraint.startsWith("git:") || rawConstraint == "workspace") {
                    skipped.add(raw)
                    emit("  • [Cargo Local/Git] $raw")
                    continue
                }
                val (ok, err) = verifyCargoCrate(crateName, rawConstraint)
                if (ok != null) {
                    verified.add(ok)
                    emit("  ✓ [crates.io] ${ok.coordinate} (HTTP 200, ${ok.pomOrMetaSizeBytes}B, ${ok.latencyMs}ms)")
                } else if (err != null) {
                    failed.add(err)
                    emit("  ✗ [ERROR] Crate verification failed for '$raw': ${err.reason}")
                }
            } else if (isFlutter) {
                val pkgName = raw.substringBefore(":").trim()
                val rawConstraint = raw.substringAfter(":", "").trim()
                if (pkgName == "flutter" ||
                    pkgName == "flutter_test" ||
                    pkgName == "flutter_localizations" ||
                    pkgName == "sdk" ||
                    pkgName == "cupertino_icons" ||
                    rawConstraint.contains("sdk:") ||
                    rawConstraint == "flutter"
                ) {
                    skipped.add(raw)
                    emit("  • [SDK Built-in] $raw")
                    continue
                }
                val cleanVersion = rawConstraint.removePrefix("^").removePrefix(">=").trim()
                val (ok, err) = verifyPubPackage(pkgName, cleanVersion)
                if (ok != null) {
                    verified.add(ok)
                    emit("  ✓ [pub.dev] ${ok.coordinate} (HTTP 200, ${ok.pomOrMetaSizeBytes}B, ${ok.latencyMs}ms)")
                } else if (err != null) {
                    failed.add(err)
                    emit("  ✗ [ERROR] Dependency verification failed for '$raw': ${err.reason}")
                }
            } else {
                if (!raw.contains(":")) {
                    skipped.add(raw)
                    emit("  • [Local/Catalog] $raw")
                    continue
                }
                val parts = raw.split(":")
                if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) {
                    val f = FailedDependencyResult(raw, "Invalid Maven coordinate '$raw' (expected group:artifact:version)")
                    failed.add(f)
                    emit("  ✗ [ERROR] ${f.reason}")
                    continue
                }
                val group = parts[0].trim()
                val artifact = parts[1].trim()
                val version = if (parts.size >= 3) parts[2].trim() else ""

                if (version.isBlank() && parts.size >= 3) {
                    val f = FailedDependencyResult(raw, "Empty version segment in coordinate '$raw'")
                    failed.add(f)
                    emit("  ✗ [ERROR] ${f.reason}")
                    continue
                }

                val cachedJar = if (cacheDir != null && version.isNotBlank()) {
                    java.io.File(cacheDir, "${group}_$artifact-$version.jar")
                        .takeIf { it.isFile && it.length() > 22L }
                } else null
                if (cachedJar != null) {
                    val cachedPom = java.io.File(cacheDir, "${group}_$artifact-$version.deps")
                    val transDeps = if (cachedPom.isFile) {
                        cachedPom.readLines().map { it.trim() }.filter { it.isNotBlank() && it != "__NONE__" }
                    } else emptyList()
                    verified.add(
                        VerifiedDependencyResult(
                            coordinate = "$group:$artifact:$version",
                            repository = "Local maven_cache (Offline)",
                            resolvedVersion = version,
                            pomOrMetaSizeBytes = cachedJar.length(),
                            latencyMs = 1L,
                            transitiveDependencies = transDeps
                        )
                    )
                    emit("  ✓ [Cache] $group:$artifact:$version (${cachedJar.length()}B, offline ready)")
                    continue
                }

                val (ok, err) = if (version.isNotBlank()) {
                    verifyMavenArtifact(group, artifact, version)
                } else {
                    verifyBomManagedArtifact(group, artifact)
                }
                if (ok != null) {
                    verified.add(ok)
                    val transNote = if (ok.transitiveDependencies.isNotEmpty()) {
                        ", ${ok.transitiveDependencies.size} POM deps"
                    } else ""
                    emit("  ✓ [${ok.repository}] ${ok.coordinate} (HTTP 200, ${ok.pomOrMetaSizeBytes}B$transNote, ${ok.latencyMs}ms)")
                } else if (err != null) {
                    failed.add(err)
                    emit("  ✗ [ERROR] Could not resolve '$raw': ${err.reason}")
                }
            }
        }

        val elapsed = System.currentTimeMillis() - startTime
        IdeLogBus.log(
            level = if (failed.isEmpty()) LogLevel.INFO else LogLevel.ERROR,
            tag = "DepsResolver",
            message = "Verified ${verified.size}/${declaredPairs.size} dependencies in ${elapsed}ms (${failed.size} failed)"
        )

        DependencyVerificationReport(
            verified = verified,
            failed = failed,
            skippedNonExternal = skipped,
            logs = logs,
            durationMs = elapsed
        )
    }

    /**
     * Downloads/caches `.jar` or extracts `classes.jar` from `.aar` artifacts into
     * `context.filesDir/maven_cache/` for declared Maven dependencies so ECJ can resolve
     * third-party / AndroidX symbols on `-classpath`.
     */
    suspend fun resolveAndCacheJavaClasspathJars(
        context: android.content.Context,
        files: List<IdeFile>,
        onLog: (String) -> Unit = {}
    ): List<java.io.File> = withContext(Dispatchers.IO) {
        val cacheDir = java.io.File(context.filesDir, "maven_cache").apply { if (!exists()) mkdirs() }
        val resultJars = LinkedHashMap<String, java.io.File>()

        // Include any local .jar files inside the project's libs/ folder
        files.filter { !it.isDirectory && it.path.contains("libs/") && it.name.endsWith(".jar", ignoreCase = true) }
            .forEach { f ->
                val target = java.io.File(cacheDir, "proj_${f.name}")
                if (target.exists() && target.length() > 22L) {
                    resultJars[target.absolutePath] = target
                }
            }

        val buildFiles = files.filter { !it.isDirectory && (it.name == "build.gradle.kts" || it.name == "build.gradle") }
        val rootCoords = buildFiles.flatMap { LibraryManager.parseProjectDependencies(it) }
            .filter { it.contains(":") }
            .distinct()

        val repos = listOf(
            "https://dl.google.com/dl/android/maven2",
            "https://repo1.maven.org/maven2",
            "https://jitpack.io"
        )

        val visitedGa = HashSet<String>()
        var frontier = parseValidMavenTriples(rootCoords)
        val maxDepth = 5
        val maxArtifacts = 120
        var totalDirectCached = 0
        var totalTransitiveCached = 0
        val semaphore = Semaphore(6)

        for (depth in 0 until maxDepth) {
            if (frontier.isEmpty() || visitedGa.size >= maxArtifacts) break
            val batch = frontier.filter { (g, a, _) ->
                visitedGa.size < maxArtifacts && visitedGa.add("$g:$a")
            }
            if (batch.isEmpty()) break

            val nextFrontier = coroutineScope {
                batch.map { (group, artifact, version) ->
                    async {
                        semaphore.withPermit {
                            val jarFile = fetchOrLoadCachedArtifactJar(cacheDir, repos, group, artifact, version)
                            val transitive = fetchOrLoadCachedPomDeps(cacheDir, repos, group, artifact, version)
                            Triple("$group:$artifact:$version", jarFile, transitive)
                        }
                    }
                }.awaitAll()
            }

            val nextCoords = mutableListOf<String>()
            for ((coord, jarFile, transitive) in nextFrontier) {
                if (jarFile != null && jarFile.exists() && jarFile.length() > 22L) {
                    val wasNew = !resultJars.containsKey(jarFile.absolutePath)
                    resultJars[jarFile.absolutePath] = jarFile
                    if (wasNew) {
                        if (depth == 0) {
                            totalDirectCached++
                            onLog("  ✓ Cached classpath JAR for $coord (${jarFile.length() / 1024} KB)")
                        } else {
                            totalTransitiveCached++
                        }
                    }
                }
                nextCoords.addAll(transitive)
            }
            frontier = parseValidMavenTriples(nextCoords)
        }

        if (totalTransitiveCached > 0) {
            onLog("  ✓ Cached $totalTransitiveCached transitive classpath JAR(s) (${resultJars.size} total)")
        }

        resultJars.values.toList()
    }

    /**
     * Downloads and caches Android native `.so` archives (such as LibGDX `gdx-platform` and
     * `gdx-box2d-platform` classifier JARs) and returns APK-relative paths (`lib/<abi>/<file>.so`).
     */
    suspend fun resolveAndCacheAndroidNativeLibs(
        context: android.content.Context,
        files: List<IdeFile>,
        onLog: (String) -> Unit = {}
    ): Map<String, ByteArray> = withContext(Dispatchers.IO) {
        val buildFiles = files.filter { !it.isDirectory && (it.name == "build.gradle.kts" || it.name == "build.gradle") }
        val rootCoords = buildFiles.flatMap { LibraryManager.parseProjectDependencies(it) }.distinct()
        val gdxCoord = rootCoords.firstOrNull {
            it.startsWith("com.badlogicgames.gdx:gdx:") || it.startsWith("com.badlogicgames.gdx:gdx-backend-android:")
        } ?: return@withContext emptyMap()

        val gdxVersion = gdxCoord.split(":").getOrNull(2)?.trim()?.takeIf { it.isNotBlank() } ?: "1.12.1"
        val hasBox2d = rootCoords.any { it.startsWith("com.badlogicgames.gdx:gdx-box2d:") }
        val cacheDir = java.io.File(context.filesDir, "maven_cache").apply { if (!exists()) mkdirs() }
        val abis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        val platformArtifacts = buildList {
            add("gdx-platform")
            if (hasBox2d) add("gdx-box2d-platform")
        }

        val nativesMap = LinkedHashMap<String, ByteArray>()
        val repos = listOf(
            "https://repo1.maven.org/maven2",
            "https://dl.google.com/dl/android/maven2"
        )

        for (artifact in platformArtifacts) {
            for (abi in abis) {
                val cachedJar = java.io.File(cacheDir, "com.badlogicgames.gdx_${artifact}-${gdxVersion}-natives-${abi}.jar")
                if (!cachedJar.exists() || cachedJar.length() <= 22L) {
                    val urlSuffix = "com/badlogicgames/gdx/$artifact/$gdxVersion/$artifact-$gdxVersion-natives-$abi.jar"
                    for (baseUrl in repos) {
                        val downloaded = runCatching {
                            val req = Request.Builder().url("$baseUrl/$urlSuffix").get().build()
                            client.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) return@use false
                                val body = resp.body ?: return@use false
                                val tmp = java.io.File(cacheDir, "${cachedJar.name}.tmp")
                                java.io.FileOutputStream(tmp).use { fos -> body.byteStream().copyTo(fos) }
                                if (tmp.length() > 22L) {
                                    tmp.renameTo(cachedJar)
                                    true
                                } else {
                                    tmp.delete()
                                    false
                                }
                            }
                        }.getOrDefault(false)
                        if (downloaded) break
                    }
                }
                if (cachedJar.exists() && cachedJar.length() > 22L) {
                    runCatching {
                        java.util.zip.ZipInputStream(java.io.FileInputStream(cachedJar)).use { zis ->
                            var entry = zis.nextEntry
                            while (entry != null) {
                                if (!entry.isDirectory && entry.name.endsWith(".so", ignoreCase = true)) {
                                    val soName = entry.name.substringAfterLast('/')
                                    val soBytes = zis.readBytes()
                                    if (soBytes.size > 4) {
                                        nativesMap["lib/$abi/$soName"] = soBytes
                                    }
                                }
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                    }
                }
            }
        }
        if (nativesMap.isNotEmpty()) {
            onLog("  ✓ Resolved ${nativesMap.size} native .so library entries across ${abis.joinToString("/")}")
        }
        nativesMap
    }

    private fun parseValidMavenTriples(coords: List<String>): List<Triple<String, String, String>> {
        return coords.mapNotNull { coord ->
            val parts = coord.split(":")
            if (parts.size < 3) return@mapNotNull null
            val g = parts[0].trim()
            val a = parts[1].trim()
            val v = normalizeMavenVersion(parts[2].trim())
            if (g.isBlank() || a.isBlank() || v.isBlank() || v.contains("\${")) null
            else Triple(g, a, v)
        }
    }

    private fun normalizeMavenVersion(raw: String): String {
        val stripped = raw.trim().removePrefix("[").removePrefix("(").removeSuffix("]").removeSuffix(")")
        val firstPart = stripped.substringBefore(",").trim()
        return firstPart
    }

    private fun fetchOrLoadCachedArtifactJar(
        cacheDir: java.io.File,
        repos: List<String>,
        group: String,
        artifact: String,
        version: String
    ): java.io.File? {
        val cachedJar = java.io.File(cacheDir, "${group}_$artifact-$version.jar")
        if (cachedJar.exists() && cachedJar.length() > 22L) {
            return cachedJar
        }
        val emptyMarker = java.io.File(cacheDir, "${group}_$artifact-$version.pom.empty")
        if (emptyMarker.exists()) {
            return null
        }

        val groupPath = group.replace('.', '/')
        for (baseUrl in repos) {
            for (ext in listOf("aar", "jar")) {
                val url = "$baseUrl/$groupPath/$artifact/$version/$artifact-$version.$ext"
                val ok = runCatching {
                    val req = Request.Builder().url(url).get().build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val body = resp.body ?: return@use false
                        if (ext == "jar") {
                            val tmpJar = java.io.File(cacheDir, "${group}_$artifact-$version.jar.tmp")
                            java.io.FileOutputStream(tmpJar).use { fos -> body.byteStream().copyTo(fos) }
                            if (tmpJar.length() > 22L) {
                                tmpJar.renameTo(cachedJar)
                                true
                            } else {
                                tmpJar.delete()
                                false
                            }
                        } else {
                            val tempAar = java.io.File(cacheDir, "${group}_$artifact-$version.aar.tmp")
                            java.io.FileOutputStream(tempAar).use { fos -> body.byteStream().copyTo(fos) }
                            val extracted = extractClassesJarFromAar(tempAar, cachedJar)
                            tempAar.delete()
                            extracted
                        }
                    }
                }.getOrDefault(false)

                if (ok && cachedJar.exists() && cachedJar.length() > 22L) {
                    return cachedJar
                }
            }
        }
        return null
    }

    private fun fetchOrLoadCachedPomDeps(
        cacheDir: java.io.File,
        repos: List<String>,
        group: String,
        artifact: String,
        version: String
    ): List<String> {
        val depsCache = java.io.File(cacheDir, "${group}_$artifact-$version.deps")
        if (depsCache.exists()) {
            return depsCache.readLines()
                .map { it.trim() }
                .filter { it.isNotBlank() && it != "__NONE__" }
        }

        val groupPath = group.replace('.', '/')
        for (baseUrl in repos) {
            val pomUrl = "$baseUrl/$groupPath/$artifact/$version/$artifact-$version.pom"
            val parsed = runCatching {
                val req = Request.Builder()
                    .url(pomUrl)
                    .get()
                    .header("Accept", "application/xml, text/xml")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val pomXml = resp.body?.string().orEmpty()
                    if (pomXml.isBlank()) emptyList() else parsePomDependencies(pomXml)
                }
            }.getOrNull()

            if (parsed != null) {
                runCatching {
                    if (parsed.isEmpty()) {
                        depsCache.writeText("__NONE__\n")
                    } else {
                        depsCache.writeText(parsed.joinToString("\n") + "\n")
                    }
                }
                return parsed
            }
        }
        return emptyList()
    }

    private fun extractClassesJarFromAar(aarFile: java.io.File, outJar: java.io.File): Boolean {
        return runCatching {
            java.util.zip.ZipInputStream(java.io.FileInputStream(aarFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "classes.jar") {
                        java.io.FileOutputStream(outJar).use { fos -> zis.copyTo(fos) }
                        return@runCatching outJar.length() > 22L
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            false
        }.getOrDefault(false)
    }

    private fun verifyBomManagedArtifact(
        group: String,
        artifact: String
    ): Pair<VerifiedDependencyResult?, FailedDependencyResult?> {
        val groupPath = group.replace('.', '/')
        val repos = listOf(
            "Google Maven" to "https://dl.google.com/dl/android/maven2",
            "Maven Central" to "https://repo1.maven.org/maven2"
        )
        var lastCode = 0
        var lastError = ""
        for ((repoName, baseUrl) in repos) {
            val metaUrl = "$baseUrl/$groupPath/$artifact/maven-metadata.xml"
            val startNs = System.nanoTime()
            try {
                val request = Request.Builder().url(metaUrl).get().build()
                client.newCall(request).execute().use { resp ->
                    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    lastCode = resp.code
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes() ?: ByteArray(0)
                        val versions = parseMavenMetadataVersions(String(bytes, Charsets.UTF_8))
                        val latest = versions.lastOrNull() ?: "BOM-managed"
                        return VerifiedDependencyResult(
                            coordinate = "$group:$artifact",
                            repository = "$repoName (BOM)",
                            resolvedVersion = latest,
                            pomOrMetaSizeBytes = bytes.size.toLong(),
                            latencyMs = latencyMs
                        ) to null
                    }
                }
            } catch (e: Exception) {
                lastError = "${e::class.java.simpleName}: ${e.message ?: "network error"}"
            }
        }
        val detail = if (lastError.isNotBlank() && lastCode == 0) {
            "Network error verifying $group:$artifact ($lastError)"
        } else {
            "HTTP $lastCode verifying $group:$artifact on Google Maven / Maven Central"
        }
        return null to FailedDependencyResult("$group:$artifact", detail, lastCode)
    }

    private fun verifyMavenArtifact(
        group: String,
        artifact: String,
        version: String
    ): Pair<VerifiedDependencyResult?, FailedDependencyResult?> {
        val groupPath = group.replace('.', '/')
        val repos = listOf(
            "Google Maven" to "https://dl.google.com/dl/android/maven2",
            "Maven Central" to "https://repo1.maven.org/maven2",
            "JitPack" to "https://jitpack.io"
        )

        var lastHttpCode = 0
        var lastError = ""

        for ((repoName, baseUrl) in repos) {
            val pomUrl = "$baseUrl/$groupPath/$artifact/$version/$artifact-$version.pom"
            val startNs = System.nanoTime()
            try {
                val request = Request.Builder()
                    .url(pomUrl)
                    .get()
                    .header("Accept", "application/xml, text/xml")
                    .build()
                client.newCall(request).execute().use { resp ->
                    val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    lastHttpCode = resp.code
                    if (resp.isSuccessful) {
                        val bodyBytes = resp.body?.bytes() ?: ByteArray(0)
                        val pomText = String(bodyBytes, Charsets.UTF_8)
                        val transitive = parsePomDependencies(pomText)
                        return VerifiedDependencyResult(
                            coordinate = "$group:$artifact:$version",
                            repository = repoName,
                            resolvedVersion = version,
                            pomOrMetaSizeBytes = bodyBytes.size.toLong(),
                            latencyMs = latencyMs,
                            transitiveDependencies = transitive
                        ) to null
                    }
                }
            } catch (e: Exception) {
                lastError = "${e::class.java.simpleName}: ${e.message ?: "network error"}"
            }
        }

        val detail = when {
            lastError.isNotBlank() && lastHttpCode == 0 ->
                "Network error contacting Google Maven / Maven Central ($lastError)"
            lastHttpCode == 404 ->
                "HTTP 404 Not Found on Google Maven, Maven Central & JitPack for $group:$artifact:$version"
            lastHttpCode > 0 ->
                "HTTP $lastHttpCode from repositories for $group:$artifact:$version"
            else -> "Unresolved artifact $group:$artifact:$version"
        }
        return null to FailedDependencyResult("$group:$artifact:$version", detail, lastHttpCode)
    }

    private fun verifyPubPackage(
        pkgName: String,
        requestedVersion: String
    ): Pair<VerifiedDependencyResult?, FailedDependencyResult?> {
        val url = "https://pub.dev/api/packages/$pkgName"
        val startNs = System.nanoTime()
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                if (!resp.isSuccessful) {
                    return null to FailedDependencyResult(
                        "$pkgName:$requestedVersion",
                        "pub.dev returned HTTP ${resp.code} for package '$pkgName'",
                        resp.code
                    )
                }
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                val versionsArr = json.optJSONArray("versions")
                val published = mutableListOf<String>()
                if (versionsArr != null) {
                    for (i in 0 until versionsArr.length()) {
                        val v = versionsArr.optJSONObject(i)?.optString("version")
                        if (!v.isNullOrBlank()) published.add(v)
                    }
                }
                val latestVer = json.optJSONObject("latest")?.optString("version") ?: published.lastOrNull() ?: requestedVersion
                if (requestedVersion.isNotBlank() && requestedVersion != "any" && published.isNotEmpty() && !published.contains(requestedVersion)) {
                    return null to FailedDependencyResult(
                        "$pkgName:$requestedVersion",
                        "Version '$requestedVersion' not published on pub.dev (latest: $latestVer)",
                        resp.code
                    )
                }
                VerifiedDependencyResult(
                    coordinate = "$pkgName:${requestedVersion.ifBlank { latestVer }}",
                    repository = "pub.dev",
                    resolvedVersion = requestedVersion.ifBlank { latestVer },
                    pomOrMetaSizeBytes = bytes.size.toLong(),
                    latencyMs = latencyMs
                ) to null
            }
        } catch (e: Exception) {
            null to FailedDependencyResult(
                "$pkgName:$requestedVersion",
                "pub.dev request failed: ${e::class.java.simpleName}: ${e.message}"
            )
        }
    }

    internal fun parseCratesIoJson(crateName: String, jsonString: String): Pair<String, List<String>> {
        val root = JSONObject(jsonString)
        val maxVer = root.optJSONObject("crate")?.optString("max_stable_version")?.takeIf { it.isNotBlank() && it != "null" }
            ?: root.optJSONObject("crate")?.optString("max_version")?.takeIf { it.isNotBlank() && it != "null" }
            ?: ""
        val versionsArr = root.optJSONArray("versions")
        val published = mutableListOf<String>()
        if (versionsArr != null) {
            for (i in 0 until versionsArr.length()) {
                val obj = versionsArr.optJSONObject(i) ?: continue
                if (obj.optBoolean("yanked", false)) continue
                val num = obj.optString("num")
                if (num.isNotBlank()) published.add(num)
            }
        }
        return (maxVer.ifBlank { published.firstOrNull().orEmpty() }) to published
    }

    private fun isCrateConstraintSatisfied(constraint: String, publishedVersions: List<String>, latestVer: String): Boolean {
        val clean = constraint.trim()
        if (clean.isBlank() || clean == "*" || publishedVersions.isEmpty()) return true
        val stripped = clean.removePrefix("^").removePrefix("~").removePrefix(">=").removePrefix("=").trim()
        if (stripped.isBlank()) return true
        if (publishedVersions.contains(stripped)) return true
        // Support Cargo semver shorthands like "1.0" or "1" matching "1.0.217"
        return publishedVersions.any { it.startsWith("$stripped.") || it == stripped } || latestVer.startsWith("$stripped.")
    }

    private fun verifyCargoCrate(
        crateName: String,
        requestedVersion: String
    ): Pair<VerifiedDependencyResult?, FailedDependencyResult?> {
        val url = "https://crates.io/api/v1/crates/$crateName"
        val startNs = System.nanoTime()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OmniDroidStudio/${com.example.BuildConfig.VERSION_NAME} (android-ide)")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                if (!resp.isSuccessful) {
                    return null to FailedDependencyResult(
                        "crates.io:$crateName:$requestedVersion",
                        "crates.io returned HTTP ${resp.code} for crate '$crateName'",
                        resp.code
                    )
                }
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val (latestVer, published) = parseCratesIoJson(crateName, String(bytes, Charsets.UTF_8))
                if (!isCrateConstraintSatisfied(requestedVersion, published, latestVer)) {
                    return null to FailedDependencyResult(
                        "crates.io:$crateName:$requestedVersion",
                        "Version '$requestedVersion' not found on crates.io (latest: $latestVer)",
                        resp.code
                    )
                }
                val resolved = requestedVersion.ifBlank { latestVer }.ifBlank { "latest" }
                VerifiedDependencyResult(
                    coordinate = "crates.io:$crateName:$resolved",
                    repository = "crates.io",
                    resolvedVersion = resolved,
                    pomOrMetaSizeBytes = bytes.size.toLong(),
                    latencyMs = latencyMs
                ) to null
            }
        } catch (e: Exception) {
            null to FailedDependencyResult(
                "crates.io:$crateName:$requestedVersion",
                "crates.io request failed: ${e::class.java.simpleName}: ${e.message}"
            )
        }
    }

    suspend fun fetchAvailableVersions(
        group: String,
        artifact: String,
        isFlutter: Boolean = false,
        isRust: Boolean = false
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (isRust || group == "crates.io") {
            return@withContext fetchCrateVersions(artifact)
        }
        if (isFlutter || group == "flutter") {
            return@withContext fetchPubVersions(artifact)
        }
        val groupPath = group.replace('.', '/')
        val urls = listOf(
            "https://dl.google.com/dl/android/maven2/$groupPath/$artifact/maven-metadata.xml",
            "https://repo1.maven.org/maven2/$groupPath/$artifact/maven-metadata.xml",
            "https://jitpack.io/$groupPath/$artifact/maven-metadata.xml"
        )
        var lastError = "Not found in Google Maven or Maven Central"
        for (url in urls) {
            try {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val xml = resp.body?.string().orEmpty()
                        val parsed = parseMavenMetadataVersions(xml)
                        if (parsed.isNotEmpty()) {
                            return@withContext Result.success(parsed.reversed().take(15))
                        }
                    } else {
                        lastError = "HTTP ${resp.code} at $url"
                    }
                }
            } catch (e: Exception) {
                lastError = "${e::class.java.simpleName}: ${e.message}"
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    private fun fetchCrateVersions(crateName: String): Result<List<String>> {
        return try {
            val req = Request.Builder()
                .url("https://crates.io/api/v1/crates/$crateName")
                .header("User-Agent", "OmniDroidStudio/${com.example.BuildConfig.VERSION_NAME} (android-ide)")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code} from crates.io"))
                }
                val (_, versions) = parseCratesIoJson(crateName, resp.body?.string().orEmpty())
                Result.success(versions.take(15))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchPubVersions(pkgName: String): Result<List<String>> {
        return try {
            val req = Request.Builder().url("https://pub.dev/api/packages/$pkgName").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code} from pub.dev"))
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val arr = json.optJSONArray("versions") ?: return Result.success(emptyList())
                val versions = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val v = arr.optJSONObject(i)?.optString("version")
                    if (!v.isNullOrBlank()) versions.add(v)
                }
                Result.success(versions.reversed().take(15))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun createPullParser(xml: String): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        return parser
    }

    internal fun parseMavenMetadataVersions(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        val versions = mutableListOf<String>()
        runCatching {
            val parser = createPullParser(xml)
            var event = parser.eventType
            var insideVersions = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name == "versions") insideVersions = true
                        else if (insideVersions && parser.name == "version") {
                            val v = parser.nextText().trim()
                            if (v.isNotBlank()) versions.add(v)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "versions") insideVersions = false
                    }
                }
                event = parser.next()
            }
        }
        return versions
    }

    internal fun parsePomDependencies(pomXml: String): List<String> {
        if (pomXml.isBlank()) return emptyList()
        val deps = mutableListOf<String>()
        val properties = mutableMapOf<String, String>()
        runCatching {
            val parser = createPullParser(pomXml)
            var event = parser.eventType
            var depth = 0
            var projectVersion = ""
            var inProperties = false
            var inDependencyManagement = false
            var inDependency = false
            var inExclusions = false
            var group = ""
            var artifact = ""
            var version = ""
            var scope = ""
            var optional = false

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        depth++
                        val tag = parser.name
                        when {
                            tag == "properties" && depth == 2 -> inProperties = true
                            tag == "dependencyManagement" -> inDependencyManagement = true
                            tag == "exclusions" && inDependency -> inExclusions = true
                            tag == "version" && depth == 2 -> {
                                projectVersion = parser.nextText().trim()
                                depth--
                            }
                            inProperties && depth == 3 -> {
                                val valText = parser.nextText().trim()
                                if (valText.isNotBlank()) properties[tag] = valText
                                depth--
                            }
                            tag == "dependency" && !inDependencyManagement -> {
                                inDependency = true
                                group = ""
                                artifact = ""
                                version = ""
                                scope = ""
                                optional = false
                            }
                            inDependency && !inExclusions -> when (tag) {
                                "groupId" -> {
                                    group = parser.nextText().trim()
                                    depth--
                                }
                                "artifactId" -> {
                                    artifact = parser.nextText().trim()
                                    depth--
                                }
                                "version" -> {
                                    version = parser.nextText().trim()
                                    depth--
                                }
                                "scope" -> {
                                    scope = parser.nextText().trim()
                                    depth--
                                }
                                "optional" -> {
                                    optional = parser.nextText().trim().equals("true", ignoreCase = true)
                                    depth--
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name
                        when {
                            tag == "properties" && depth == 2 -> inProperties = false
                            tag == "dependencyManagement" -> inDependencyManagement = false
                            tag == "exclusions" -> inExclusions = false
                            tag == "dependency" && inDependency -> {
                                inDependency = false
                                val isCompileOrRuntime = scope.isBlank() ||
                                    scope.equals("compile", ignoreCase = true) ||
                                    scope.equals("runtime", ignoreCase = true)
                                if (!optional && isCompileOrRuntime && group.isNotBlank() && artifact.isNotBlank()) {
                                    var resolvedVer = version
                                    if (resolvedVer == "\${project.version}") {
                                        resolvedVer = projectVersion
                                    } else if (resolvedVer.startsWith("\${") && resolvedVer.endsWith("}")) {
                                        val propKey = resolvedVer.substring(2, resolvedVer.length - 1)
                                        resolvedVer = properties[propKey] ?: resolvedVer
                                    }
                                    resolvedVer = normalizeMavenVersion(resolvedVer)
                                    deps.add(if (resolvedVer.isNotBlank()) "$group:$artifact:$resolvedVer" else "$group:$artifact")
                                }
                            }
                        }
                        depth--
                    }
                }
                event = parser.next()
            }
        }
        return deps.distinct().take(60)
    }
}
