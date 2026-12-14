package com.fktm.app.update

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class UpdateCacheTest {
    @Test fun cleanupRemovesOnlyKnownUpdaterFiles() {
        val dir = Files.createTempDirectory("update-cache").toFile()
        try {
            listOf("tmkey-2.1.apk", "tmkey-2.1.apk.part").forEach { java.io.File(dir, it).writeText("x") }
            listOf("user.apk", "tmkey-not-an-apk.txt").forEach { java.io.File(dir, it).writeText("keep") }
            assertEquals(2, clearUpdaterCache(dir))
            assertEquals(setOf("user.apk", "tmkey-not-an-apk.txt"), dir.list()!!.toSet())
        } finally { dir.deleteRecursively() }
    }

    @Test fun cacheCannotBeClearedDuringTransfer() = runBlocking {
        val ready = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val downloads = UpdateDownloads(this) { _, _ -> ready.complete(Unit); finish.await(); UpdateDownloadState.Idle }
        val release = UpdateRelease(UpdateSource("test", "", 1), "stable", "2", 2, null, "", "", UpdateAsset("apk", "", null, null))
        val job = checkNotNull(downloads.start(release))
        ready.await()
        try {
            assertNull(downloads.clearCache { error("should not clean during transfer") })
        } finally { finish.complete(Unit) }
        job.join()
        assertEquals(3, downloads.clearCache { 3 })
    }
}
