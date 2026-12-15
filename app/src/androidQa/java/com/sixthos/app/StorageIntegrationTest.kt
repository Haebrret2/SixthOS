package com.sixthos.app

import android.app.Application
import com.sixthos.app.data.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** All paths are isolated Android 15 test directories. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StorageIntegrationTest {
    private val root = RuntimeEnvironment.getApplication().cacheDir
    private val internal = File(root, "internal").apply { mkdirs() }
    private val external = File(root, "external").apply { mkdirs() }
    private val primary = File(internal, "sixth_os_v1.json")
    private val mirror = File(external, "sixth_os_auto_backup.json")
    private val old = AppState(focusXp = 99)
    private val latest = AppState(focusXp = 12, keepScheduledBreaks = true)

    @Test fun aNewerMirrorOutranksAnOlderValidInternalFileEvenAfterAnImportWithLessXp() {
        val pair = LocalStateFiles(internal) { external }
        assertEquals(SaveStatus.BOTH, pair.save(old))
        val oldBytes = primary.readBytes()
        assertEquals(SaveStatus.BOTH, pair.save(latest))
        primary.writeBytes(oldBytes)
        primary.setLastModified(mirror.lastModified() + 60000L)
        val reopened = LocalStateFiles(internal) { external }
        assertEquals(latest, reopened.load())
        assertEquals(SaveStatus.BOTH, reopened.save(latest))
        assertArrayEquals(mirror.readBytes(), primary.readBytes())
        assertEquals(latest, Repository.decodeStateOrNull(primary.readText()))
        assertFalse(Repository.encodeState(latest).contains("_localRevision"))
    }

    @Test fun legacyFilesPreferInternalAndRestoringAMissingMirrorRepairsBothCopies() {
        primary.writeText(Repository.encodeState(old))
        mirror.writeText(Repository.encodeState(latest))
        var mounted = true
        val storage = LocalStateFiles(internal) { if (mounted) external else null }
        assertEquals(old, storage.load())
        mounted = false
        assertEquals(SaveStatus.INTERNAL_ONLY, storage.save(old))
        mounted = true
        assertEquals(old, LocalStateFiles(internal) { external }.load())
        assertEquals(SaveStatus.BOTH, storage.save(old))
        assertArrayEquals(mirror.readBytes(), primary.readBytes())
    }

    @Test fun failedWritesAreReportedAndRecoverWithTheSameSnapshot() {
        // A regular file as parent makes AtomicFile.startWrite fail even on privileged test runners.
        val blocked = File(root, "blocked").apply { writeText("occupied") }
        var mounted = false
        val pair = LocalStateFiles(blocked) { if (mounted) external else null }
        assertEquals(SaveStatus.FAILED, pair.save(old))
        mounted = true
        assertEquals(SaveStatus.MIRROR_ONLY, pair.save(latest))
        assertTrue(blocked.renameTo(File(root, "unblocked")))
        assertTrue(blocked.mkdir())
        val repaired = LocalStateFiles(blocked) { external }
        assertEquals(latest, repaired.load())
        assertEquals(SaveStatus.BOTH, repaired.save(latest))
        assertEquals(latest, LocalStateFiles(blocked) { null }.load())
    }
}
