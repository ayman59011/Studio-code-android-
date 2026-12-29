package com.omnidroid.ide.compiler

import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.IdeFile
import java.io.File
import java.security.MessageDigest

/**
 * Deterministic SHA-256 fingerprinting and delta tracking for incremental builds.
 *
 * Persists per-file hashes and stage fingerprints under `BuildDirs.incrementalDir`
 * so builds can accurately detect added/modified/removed files and identify unchanged stages.
 */
object IncrementalBuildCache {

    private const val MANIFEST_FILE_NAME = "file-hashes.tsv"
    private const val STAGE_RES_FILE = "stage-resources.sha256"
    private const val STAGE_SRC_FILE = "stage-sources.sha256"
    private const val STAGE_DEX_FILE = "stage-dex.sha256"

    data class BuildDelta(
        val added: List<String>,
        val modified: List<String>,
        val removed: List<String>
    ) {
        val isClean: Boolean
            get() = added.isEmpty() && modified.isEmpty() && removed.isEmpty()

        val totalChanges: Int
            get() = added.size + modified.size + removed.size

        fun summary(): String = when {
            isClean -> "No file changes since last successful build"
            else -> "+${added.size} added, ~${modified.size} modified, -${removed.size} removed"
        }
    }

    data class StageSnapshot(
        val resourcesHash: String,
        val sourcesHash: String,
        val dexHash: String,
        val fileHashes: Map<String, String>
    )

    fun sha256Hex(content: String): String = sha256Bytes(content.toByteArray(Charsets.UTF_8))

    fun sha256Bytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun computeFileHashes(files: List<IdeFile>): Map<String, String> {
        return files.asSequence()
            .filter { !it.isDirectory }
            .sortedBy { it.path }
            .associate { it.path to sha256Hex(it.content) }
    }

    fun computeDelta(
        previousHashes: Map<String, String>,
        currentHashes: Map<String, String>
    ): BuildDelta {
        val added = ArrayList<String>()
        val modified = ArrayList<String>()
        val removed = ArrayList<String>()

        for ((path, hash) in currentHashes) {
            val prev = previousHashes[path]
            when {
                prev == null -> added.add(path)
                prev != hash -> modified.add(path)
            }
        }
        for (path in previousHashes.keys) {
            if (path !in currentHashes) {
                removed.add(path)
            }
        }
        return BuildDelta(added.sorted(), modified.sorted(), removed.sorted())
    }

    fun computeSnapshot(
        files: List<IdeFile>,
        buildType: BuildType,
        minSdk: Int,
        javaTargetVersion: String = "1.8",
        extraJarNames: List<String> = emptyList()
    ): StageSnapshot {
        val fileHashes = computeFileHashes(files)

        val resEntries = fileHashes.entries.filter { (path, _) ->
            val p = path.replace('\\', '/').lowercase()
            p.endsWith("androidmanifest.xml") ||
                p.contains("/res/") ||
                p.contains("/assets/") ||
                p.endsWith(".gradle") ||
                p.endsWith(".gradle.kts")
        }
        val resourcesHash = sha256Hex(
            "buildType=${buildType.name}\n" +
                resEntries.joinToString("\n") { "${it.key}=${it.value}" }
        )

        val srcEntries = fileHashes.entries.filter { (path, _) ->
            val p = path.lowercase()
            p.endsWith(".kt") || p.endsWith(".java") || p.endsWith(".aidl")
        }
        val sourcesHash = sha256Hex(
            "javaTarget=$javaTargetVersion\n" +
                "resources=$resourcesHash\n" +
                srcEntries.joinToString("\n") { "${it.key}=${it.value}" }
        )

        val dexHash = sha256Hex(
            "minSdk=$minSdk\n" +
                "release=${buildType == BuildType.RELEASE_APK || buildType == BuildType.AAB_BUNDLE}\n" +
                "sources=$sourcesHash\n" +
                "jars=${extraJarNames.sorted().joinToString(",")}"
        )

        return StageSnapshot(
            resourcesHash = resourcesHash,
            sourcesHash = sourcesHash,
            dexHash = dexHash,
            fileHashes = fileHashes
        )
    }

    fun loadFileHashes(incrementalDir: File): Map<String, String> {
        val file = File(incrementalDir, MANIFEST_FILE_NAME)
        if (!file.isFile) return emptyMap()
        val result = LinkedHashMap<String, String>()
        runCatching {
            file.forEachLine(Charsets.UTF_8) { line ->
                val tab = line.indexOf('\t')
                if (tab > 0 && tab + 1 < line.length) {
                    result[line.substring(0, tab)] = line.substring(tab + 1)
                }
            }
        }
        return result
    }

    fun readStageHash(incrementalDir: File, stageFile: String): String? {
        val file = File(incrementalDir, stageFile)
        return if (file.isFile) runCatching { file.readText(Charsets.UTF_8).trim() }.getOrNull() else null
    }

    fun isResourcesUpToDate(incrementalDir: File, snapshot: StageSnapshot): Boolean {
        return readStageHash(incrementalDir, STAGE_RES_FILE) == snapshot.resourcesHash
    }

    fun isSourcesUpToDate(incrementalDir: File, snapshot: StageSnapshot): Boolean {
        return readStageHash(incrementalDir, STAGE_SRC_FILE) == snapshot.sourcesHash
    }

    fun isDexUpToDate(incrementalDir: File, snapshot: StageSnapshot): Boolean {
        return readStageHash(incrementalDir, STAGE_DEX_FILE) == snapshot.dexHash
    }

    fun saveSnapshot(incrementalDir: File, snapshot: StageSnapshot) {
        if (!incrementalDir.exists()) incrementalDir.mkdirs()
        File(incrementalDir, STAGE_RES_FILE).writeText(snapshot.resourcesHash, Charsets.UTF_8)
        File(incrementalDir, STAGE_SRC_FILE).writeText(snapshot.sourcesHash, Charsets.UTF_8)
        File(incrementalDir, STAGE_DEX_FILE).writeText(snapshot.dexHash, Charsets.UTF_8)

        val manifestContent = snapshot.fileHashes.entries
            .joinToString("\n") { "${it.key}\t${it.value}" }
        File(incrementalDir, MANIFEST_FILE_NAME).writeText(manifestContent, Charsets.UTF_8)
    }
}
