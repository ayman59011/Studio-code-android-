package com.omnidroid.ide.compiler

import com.omnidroid.ide.model.BuildType
import com.omnidroid.ide.model.IdeFile
import com.omnidroid.ide.model.Language
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IncrementalBuildCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun computeDelta_detectsAddedModifiedAndRemovedFiles() {
        val prev = mapOf(
            "a.kt" to "hash1",
            "b.kt" to "hash2",
            "c.xml" to "hash3"
        )
        val curr = mapOf(
            "a.kt" to "hash1",
            "b.kt" to "hash2_changed",
            "d.java" to "hash4"
        )

        val delta = IncrementalBuildCache.computeDelta(prev, curr)
        assertFalse(delta.isClean)
        assertEquals(listOf("d.java"), delta.added)
        assertEquals(listOf("b.kt"), delta.modified)
        assertEquals(listOf("c.xml"), delta.removed)
        assertEquals(3, delta.totalChanges)
    }

    @Test
    fun stageSnapshots_invalidateOnlyAffectedStages() {
        val dir = tempFolder.newFolder("incremental")
        val xmlFile = IdeFile("1", "p", "strings.xml", "app/src/main/res/values/strings.xml", "<resources/>", language = Language.XML)
        val ktFile = IdeFile("2", "p", "MainActivity.kt", "app/src/main/java/com/demo/MainActivity.kt", "class MainActivity {}", language = Language.KOTLIN)

        val initial = IncrementalBuildCache.computeSnapshot(listOf(xmlFile, ktFile), BuildType.DEBUG_APK, minSdk = 24)
        IncrementalBuildCache.saveSnapshot(dir, initial)

        assertTrue(IncrementalBuildCache.isResourcesUpToDate(dir, initial))
        assertTrue(IncrementalBuildCache.isSourcesUpToDate(dir, initial))
        assertTrue(IncrementalBuildCache.isDexUpToDate(dir, initial))

        // Change only Kotlin source -> resources stay up to date, sources & dex invalidate
        val changedKt = IncrementalBuildCache.computeSnapshot(
            listOf(xmlFile, ktFile.copy(content = "class MainActivity { val x = 1 }")),
            BuildType.DEBUG_APK,
            minSdk = 24
        )
        assertTrue(IncrementalBuildCache.isResourcesUpToDate(dir, changedKt))
        assertFalse(IncrementalBuildCache.isSourcesUpToDate(dir, changedKt))
        assertFalse(IncrementalBuildCache.isDexUpToDate(dir, changedKt))

        // Change XML resource -> resources, sources, and dex all invalidate
        val changedXml = IncrementalBuildCache.computeSnapshot(
            listOf(xmlFile.copy(content = "<resources><string name=\"a\">b</string></resources>"), ktFile),
            BuildType.DEBUG_APK,
            minSdk = 24
        )
        assertFalse(IncrementalBuildCache.isResourcesUpToDate(dir, changedXml))
        assertFalse(IncrementalBuildCache.isSourcesUpToDate(dir, changedXml))
        assertFalse(IncrementalBuildCache.isDexUpToDate(dir, changedXml))
    }

    @Test
    fun saveAndLoadFileHashes_roundTripsCleanly() {
        val dir = tempFolder.newFolder("inc_rt")
        val files = listOf(
            IdeFile("1", "p", "A.java", "src/A.java", "class A {}", language = Language.JAVA),
            IdeFile("2", "p", "dir", "src/dir", "", isDirectory = true, language = Language.OTHER)
        )
        val snap = IncrementalBuildCache.computeSnapshot(files, BuildType.RELEASE_APK, minSdk = 26)
        IncrementalBuildCache.saveSnapshot(dir, snap)

        val loaded = IncrementalBuildCache.loadFileHashes(dir)
        assertEquals(1, loaded.size)
        assertTrue(loaded.containsKey("src/A.java"))
        assertTrue(IncrementalBuildCache.computeDelta(loaded, snap.fileHashes).isClean)
    }
}
