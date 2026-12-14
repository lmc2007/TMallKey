package com.fktm.app.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** 同一时刻只有一个写入者。取消时等 IO 和临时文件清理完再允许重试。 */
internal class UpdateDownloads(
    private val scope: CoroutineScope,
    private val transfer: suspend (UpdateRelease, (Long, Long?) -> Unit) -> UpdateDownloadState,
) {
    private val current = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state = current.asStateFlow()
    private var cleaning = false
    private var active: Job? = null

    @Synchronized
    fun start(release: UpdateRelease): Job? {
        if (active != null || cleaning) return null
        current.value = UpdateDownloadState.Running(release, 0, release.asset?.size)
        var result: UpdateDownloadState = UpdateDownloadState.Idle
        val job = scope.launch(start = CoroutineStart.LAZY) {
            result = try {
                transfer(release) { bytes, total ->
                    current.update { state ->
                        if (state is UpdateDownloadState.Running && !state.cancelling) {
                            state.copy(downloadedBytes = bytes, totalBytes = total ?: release.asset?.size)
                        } else state
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateDownloadState.Failed(release, e.message ?: "下载失败")
            }
        }
        active = job
        job.invokeOnCompletion { cause ->
            synchronized(this) {
                active = null
                current.value = if (cause == null) result else UpdateDownloadState.Idle
            }
        }
        job.start()
        return job
    }

    suspend fun clearCache(clean: () -> Int): Int? {
        synchronized(this) {
            if (active != null || cleaning) return null
            cleaning = true
        }
        return try {
            withContext(Dispatchers.IO) { clean() }
        } finally {
            synchronized(this) { cleaning = false }
        }
    }

    @Synchronized
    fun cancel() {
        val job = active ?: return
        current.update { if (it is UpdateDownloadState.Running) it.copy(cancelling = true) else it }
        job.cancel()
    }
}

internal fun publishApk(target: File, writeAndVerify: (File) -> Unit) {
    val part = File(target.parentFile, "${target.name}.part")
    try {
        writeAndVerify(part)
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        part.delete()
    }
}
