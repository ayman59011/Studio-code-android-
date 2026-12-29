package com.omnidroid.ide.dependencies

/**
 * Analyzes resolved Maven coordinates and transitive dependencies to detect
 * version conflicts, pick the newest compatible version, and format a readable tree.
 */
object DependencyConflictAnalyzer {

    data class ParsedCoordinate(
        val group: String,
        val artifact: String,
        val version: String
    ) {
        val key: String get() = "$group:$artifact"
        override fun toString(): String = if (version.isNotBlank()) "$group:$artifact:$version" else key
    }

    data class VersionConflict(
        val moduleKey: String,
        val requestedVersions: List<String>,
        val recommendedVersion: String,
        val sources: List<String>
    )

    data class AnalysisReport(
        val totalModules: Int,
        val conflicts: List<VersionConflict>,
        val treeText: String
    ) {
        val hasConflicts: Boolean get() = conflicts.isNotEmpty()
    }

    fun parseCoordinate(raw: String): ParsedCoordinate? {
        val trimmed = raw.trim().removeSurrounding("\"").removeSurrounding("'")
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(":")
        if (parts.size < 2) return null
        val group = parts[0].trim()
        val artifact = parts[1].trim()
        val version = parts.getOrNull(2)?.trim().orEmpty()
        if (group.isEmpty() || artifact.isEmpty()) return null
        return ParsedCoordinate(group, artifact, version)
    }

    /**
     * Compares Maven versions numerically per segment (e.g., `1.10.0` > `1.9.2`),
     * treating pre-release suffixes (`-alpha`, `-beta`, `-rc`) as lower than final releases.
     */
    fun compareVersions(a: String, b: String): Int {
        if (a == b) return 0
        val (aCore, aPre) = splitQualifier(a)
        val (bCore, bPre) = splitQualifier(b)

        val aParts = aCore.split('.').map { it.toIntOrNull() }
        val bParts = bCore.split('.').map { it.toIntOrNull() }
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            val ap = aParts.getOrNull(i) ?: 0
            val bp = bParts.getOrNull(i) ?: 0
            if (ap != bp) return ap.compareTo(bp)
        }

        // No pre-release qualifier means final release (higher than alpha/beta/rc)
        if (aPre.isEmpty() && bPre.isNotEmpty()) return 1
        if (aPre.isNotEmpty() && bPre.isEmpty()) return -1
        return aPre.compareTo(bPre, ignoreCase = true)
    }

    private fun splitQualifier(version: String): Pair<String, String> {
        val dash = version.indexOf('-')
        return if (dash >= 0) {
            version.substring(0, dash) to version.substring(dash + 1)
        } else {
            version to ""
        }
    }

    fun analyze(verified: List<VerifiedDependencyResult>): AnalysisReport {
        // Map moduleKey -> version -> set of sources requesting that version
        val requests = LinkedHashMap<String, LinkedHashMap<String, MutableSet<String>>>()
        val treeBuilder = StringBuilder()

        verified.forEach { dep ->
            val root = parseCoordinate(dep.coordinate)
            val rootLabel = if (root != null && dep.resolvedVersion.isNotBlank()) {
                "${root.group}:${root.artifact}:${dep.resolvedVersion}"
            } else {
                dep.coordinate
            }
            if (root != null) {
                val ver = dep.resolvedVersion.ifBlank { root.version }
                if (ver.isNotBlank()) {
                    requests.getOrPut(root.key) { LinkedHashMap() }
                        .getOrPut(ver) { LinkedHashSet() }
                        .add("direct")
                }
            }
            treeBuilder.appendLine("+-- $rootLabel")

            dep.transitiveDependencies.forEachIndexed { idx, transRaw ->
                val trans = parseCoordinate(transRaw)
                val branch = if (idx == dep.transitiveDependencies.lastIndex) "\\--" else "+--"
                treeBuilder.appendLine("    $branch ${trans?.toString() ?: transRaw}")
                if (trans != null && trans.version.isNotBlank()) {
                    requests.getOrPut(trans.key) { LinkedHashMap() }
                        .getOrPut(trans.version) { LinkedHashSet() }
                        .add(root?.key ?: dep.coordinate)
                }
            }
        }

        val conflicts = requests.mapNotNull { (moduleKey, verMap) ->
            if (verMap.size <= 1) return@mapNotNull null
            val sortedVersions = verMap.keys.sortedWith(::compareVersions)
            val sources = verMap.values.flatten().distinct().sorted()
            VersionConflict(
                moduleKey = moduleKey,
                requestedVersions = sortedVersions,
                recommendedVersion = sortedVersions.last(),
                sources = sources
            )
        }

        return AnalysisReport(
            totalModules = requests.size,
            conflicts = conflicts,
            treeText = treeBuilder.toString().trimEnd()
        )
    }
}
