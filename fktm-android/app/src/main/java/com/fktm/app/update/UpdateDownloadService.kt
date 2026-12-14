package com.fktm.app.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.fktm.app.MainActivity
import com.fktm.app.FktmApp
import com.fktm.app.R
import com.fktm.app.util.NotificationPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 应用退到后台后，前台服务继续展示仓库中的下载进度。 */
class UpdateDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastUpdate = 0L
    private var observer: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = (application as FktmApp).updateRepository
        if (intent?.action == ACTION_CANCEL) {
            repo.cancelDownload()
            if (repo.downloadState.value !is UpdateDownloadState.Running) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        observer?.cancel()
        lastUpdate = 0L
        val label = getString(R.string.update_download_title)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, label, NotificationManager.IMPORTANCE_LOW))
        val initial = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(label)
            .setContentText(if (intent?.action == ACTION_CANCEL) "正在取消…" else "准备下载…")
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else startForeground(ID, initial)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Foreground download service unavailable", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        observer = scope.launch {
            repo.downloadState.collect { state ->
                if (state is UpdateDownloadState.Running) {
                    showProgress(state)
                } else {
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        (application as FktmApp).updateRepository.cancelDownload()
        stopSelf()
    }

    private fun showProgress(state: UpdateDownloadState.Running) {
        val now = SystemClock.elapsedRealtime()
        if (!state.cancelling && now - lastUpdate < 500 && lastUpdate != 0L) return
        lastUpdate = now
        val percent = state.totalBytes?.takeIf { it > 0 }?.let {
            (state.downloadedBytes * 100.0 / it).toInt().coerceIn(0, 100)
        }
        val cancel = PendingIntent.getService(
            this, ID, Intent(this, UpdateDownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, ID + 1, Intent(this, MainActivity::class.java).setAction(ACTION_SHOW_UPDATE), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("TMallKey v${state.release.versionName}")
            .setContentText(if (state.cancelling) "正在取消…" else percent?.let { "正在下载 $it%" } ?: "正在下载…")
            .setProgress(100, percent ?: 0, percent == null || state.cancelling)
            .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
            .addAction(0, if (state.cancelling) "正在取消…" else "取消下载", cancel)
            .build()
        if (NotificationPermission.isGranted(this)) {
            runCatching { getSystemService(NotificationManager::class.java).notify(ID, notification) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_CANCEL = "com.fktm.app.update.CANCEL_DOWNLOAD"
        const val ACTION_SHOW_UPDATE = "com.fktm.app.SHOW_UPDATE"
        private const val TAG = "UpdateDownloadService"
        private const val CHANNEL = "app_updates"
        private const val ID = 4210
    }
}
