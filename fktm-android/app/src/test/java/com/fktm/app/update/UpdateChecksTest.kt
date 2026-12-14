package com.fktm.app.update

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class UpdateChecksTest {
    @Test fun simultaneousRequestsShareWorkButManualRetryIsFresh() = runBlocking {
        val finish = CompletableDeferred<Unit>()
        var calls = 0
        val checks = UpdateChecks(this) {
            calls++
            finish.await()
            UpdateCheckResult.UpToDate("$calls")
        }
        val first = checks.request()
        val second = checks.request()
        assertSame(first, second)
        launch { first.await() }.cancelAndJoin()
        finish.complete(Unit)
        assertEquals(UpdateCheckResult.UpToDate("1"), second.await())
        assertEquals(UpdateCheckResult.UpToDate("2"), checks.request().await())
    }
}
