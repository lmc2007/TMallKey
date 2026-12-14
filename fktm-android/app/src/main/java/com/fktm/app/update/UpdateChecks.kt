package com.fktm.app.update

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/** 手动和启动检查共享在途请求。完成后的手动检查仍会访问网络。 */
internal class UpdateChecks(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> UpdateCheckResult,
) {
    private var pending: Deferred<UpdateCheckResult>? = null

    @Synchronized
    fun request(): Deferred<UpdateCheckResult> = pending?.takeIf { it.isActive }
        ?: scope.async { fetch() }.also { pending = it }
}

/** 随 Activity 实例保留启动检查，旋转屏幕不重新扫描全部镜像。 */
class LaunchUpdateCheck : ViewModel() {
    private var check: Deferred<UpdateCheckResult>? = null

    suspend fun await(repo: AppUpdateRepository): UpdateCheckResult =
        (check ?: repo.checks.request().also { check = it }).await()
}
