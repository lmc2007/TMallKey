package com.fktm.app.update

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UpdateDownloadTest {
    private val release = UpdateRelease(UpdateSource("test", "", 1), "stable", "2", 2, null, "", "",
        UpdateAsset("apk", "", null, 100))

    @Test fun cancellationWaitsForCleanupAndBlocksAnotherWriter() = runBlocking {
        val closing = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val downloads = UpdateDownloads(this) { _, progress ->
            progress(42, null)
            try { awaitCancellation() } finally {
                withContext(NonCancellable) { closing.complete(Unit); finish.await() }
            }
        }
        val job = checkNotNull(downloads.start(release))
        yield()
        assertEquals(42L, (downloads.state.value as UpdateDownloadState.Running).downloadedBytes)
        assertNull(downloads.start(release))
        downloads.cancel()
        closing.await()
        assertNull(downloads.clearCache { error("cancel still cleaning up") })
        assertTrue((downloads.state.value as UpdateDownloadState.Running).cancelling)
        assertNull(downloads.start(release))
        finish.complete(Unit)
        job.join()
        assertEquals(UpdateDownloadState.Idle, downloads.state.value)
        checkNotNull(downloads.start(release)).cancelAndJoin()
        assertEquals(UpdateDownloadState.Idle, downloads.state.value)
    }

    @Test fun closingPageDoesNotStopTaskAndFailureAllowsRetry() = runBlocking {
        var attempts = 0
        val done = CompletableDeferred<Unit>()
        val downloads = UpdateDownloads(this) { target, _ ->
            if (++attempts == 1) error("offline")
            done.await()
            UpdateDownloadState.Completed(target)
        }
        checkNotNull(downloads.start(release)).join()
        assertTrue(downloads.state.value is UpdateDownloadState.Failed)
        launch { downloads.start(release); awaitCancellation() }.also { yield(); it.cancelAndJoin() }
        done.complete(Unit)
        yield()
        assertEquals(UpdateDownloadState.Completed(release), downloads.state.value)
    }

    @Test fun failedTransferDoesNotReplaceExistingFile() {
        val dir = Files.createTempDirectory("updates").toFile()
        val apk = File(dir, "test.apk").apply { writeText("old") }
        try {
            assertThrows(IllegalStateException::class.java) {
                publishApk(apk) { it.writeText("incomplete"); error("interrupted") }
            }
            assertEquals("old", apk.readText())
            assertEquals(listOf(apk), dir.listFiles()!!.toList())
            publishApk(apk) { it.writeText("complete") }
            assertEquals("complete", apk.readText())
        } finally { apk.delete(); dir.delete() }
    }
}
