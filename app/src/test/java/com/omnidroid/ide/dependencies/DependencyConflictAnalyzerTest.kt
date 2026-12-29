package com.omnidroid.ide.dependencies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DependencyConflictAnalyzerTest {

    @Test
    fun parseCoordinate_handlesStandardAndQuotedCoordinates() {
        val parsed = DependencyConflictAnalyzer.parseCoordinate("\"androidx.core:core-ktx:1.15.0\"")
        assertNotNull(parsed)
        assertEquals("androidx.core", parsed!!.group)
        assertEquals("core-ktx", parsed.artifact)
        assertEquals("1.15.0", parsed.version)
        assertEquals("androidx.core:core-ktx", parsed.key)

        assertNull(DependencyConflictAnalyzer.parseCoordinate("invalid"))
        assertNull(DependencyConflictAnalyzer.parseCoordinate("   "))
    }

    @Test
    fun compareVersions_ordersNumericallyAndRanksFinalAbovePreRelease() {
        assertTrue(DependencyConflictAnalyzer.compareVersions("1.10.0", "1.9.2") > 0)
        assertTrue(DependencyConflictAnalyzer.compareVersions("2.0.0", "2.0.0-rc01") > 0)
        assertTrue(DependencyConflictAnalyzer.compareVersions("2.0.0-beta02", "2.0.0-alpha01") > 0)
        assertEquals(0, DependencyConflictAnalyzer.compareVersions("1.5.0", "1.5.0"))
    }

    @Test
    fun analyze_detectsConflictsAndFormatsTree() {
        val verified = listOf(
            VerifiedDependencyResult(
                coordinate = "androidx.core:core-ktx:1.12.0",
                repository = "Google Maven",
                resolvedVersion = "1.12.0",
                pomOrMetaSizeBytes = 1024L,
                latencyMs = 10L,
                transitiveDependencies = listOf("org.jetbrains.kotlin:kotlin-stdlib:1.9.22")
            ),
            VerifiedDependencyResult(
                coordinate = "com.example:ui-kit:1.0.0",
                repository = "Maven Central",
                resolvedVersion = "1.0.0",
                pomOrMetaSizeBytes = 2048L,
                latencyMs = 20L,
                transitiveDependencies = listOf(
                    "androidx.core:core-ktx:1.15.0",
                    "org.jetbrains.kotlin:kotlin-stdlib:1.9.22"
                )
            )
        )

        val report = DependencyConflictAnalyzer.analyze(verified)
        assertTrue(report.hasConflicts)
        assertEquals(3, report.totalModules)
        assertEquals(1, report.conflicts.size)

        val conflict = report.conflicts.first()
        assertEquals("androidx.core:core-ktx", conflict.moduleKey)
        assertEquals(listOf("1.12.0", "1.15.0"), conflict.requestedVersions)
        assertEquals("1.15.0", conflict.recommendedVersion)
        assertTrue(report.treeText.contains("+-- androidx.core:core-ktx:1.12.0"))
        assertTrue(report.treeText.contains("\\-- org.jetbrains.kotlin:kotlin-stdlib:1.9.22"))
    }

    @Test
    fun analyze_reportsNoConflictsWhenAligned() {
        val verified = listOf(
            VerifiedDependencyResult(
                coordinate = "com.google.code.gson:gson:2.11.0",
                repository = "Maven Central",
                resolvedVersion = "2.11.0",
                pomOrMetaSizeBytes = 512L,
                latencyMs = 5L
            )
        )
        val report = DependencyConflictAnalyzer.analyze(verified)
        assertFalse(report.hasConflicts)
        assertEquals(1, report.totalModules)
    }
}
