package com.fktm.app.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.fktm.app.FktmApp
import com.fktm.app.R
import com.fktm.app.telemetry.AppTelemetry.DoorSource
import com.fktm.app.vm.UnlockState
import com.fktm.app.vm.UnlockViewModel
import com.fktm.app.vm.WaterViewModel
import com.fktm.app.water.WaterDevices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class WidgetActionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val models = ViewModelStore()
    private val actions = mutableSetOf<WidgetAction>()
    private var pendingResets = 0
    private var latestStartId = 0
    private val modelProvider by lazy {
        ViewModelProvider(models, ViewModelProvider.AndroidViewModelFactory.getInstance(application))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        if (pendingResets == 0) {
            try {
                startOperationForeground()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Unable to start widget foreground service", e)
                toast(getString(R.string.widget_action_start_failed))
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }

        val action = WidgetAction.fromIntent(intent?.action)
        val target = if (intent != null && action != null) WidgetCards.resolveTarget(this, intent, action) else null
        val token = intent?.data?.pathSegments?.singleOrNull()
        if (target == null || action == null || intent == null || token == null) {
            if (actions.isEmpty() && pendingResets == 0) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!actions.add(action)) {
            toast(getString(if (action == WidgetAction.DOOR) R.string.widget_action_door_busy else R.string.widget_action_water_busy))
            return START_NOT_STICKY
        }

        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        scope.launch {
            val feedback = WidgetCards.feedback
            var entry = feedback.show(widgetId, action, token, getString(R.string.widget_processing))
            pendingResets++
            try {
                refresh(widgetId)
                val message = try {
                    when (action) {
                        WidgetAction.DOOR -> unlockDoor(target, widgetId)
                        WidgetAction.WATER -> unlockWater(target, widgetId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Widget action failed", e)
                    getString(R.string.widget_action_failed)
                } finally {
                    actions.remove(action)
                }
                toast(message)
                val caption = when (message) {
                    getString(R.string.widget_action_press_water) -> getString(R.string.widget_water_ready)
                    getString(R.string.widget_action_door_sent) -> getString(R.string.widget_door_sent)
                    getString(R.string.widget_action_door_open) -> message
                    getString(R.string.widget_action_bluetooth_off) -> message
                    getString(R.string.widget_action_campus_login), getString(R.string.widget_action_water_login) ->
                        getString(R.string.widget_login_needed)
                    getString(R.string.widget_action_bluetooth_permission) -> getString(R.string.widget_grant_needed)
                    getString(R.string.widget_action_door_busy), getString(R.string.widget_action_water_busy) ->
                        getString(R.string.widget_busy)
                    getString(R.string.widget_action_check_door), getString(R.string.widget_action_check_water) ->
                        getString(R.string.widget_unconfirmed)
                    else -> if (message.contains("未确认")) getString(R.string.widget_unconfirmed)
                        else getString(R.string.widget_failed)
                }
                entry = feedback.show(widgetId, action, token, caption)
                refresh(widgetId)
                delay(3_000)
            } finally {
                if (feedback.clear(entry)) refresh(widgetId)
                if (--pendingResets == 0) stopSelf(latestStartId)
            }
        }
        return START_NOT_STICKY
    }

    private fun refresh(id: Int) {
        runCatching { WidgetCards.update(this, AppWidgetManager.getInstance(this), id) }
            .onFailure { Log.w(TAG, "Widget refresh failed", it) }
    }

    private suspend fun unlockDoor(address: String, widgetId: Int): String {
        val lock = WidgetCards.findDoor(WidgetCards.locks(this), address)
        if (lock == null) return missingTarget(widgetId, R.string.widget_configure_door)
        if (!(application as FktmApp).bleClient.hasPermissions()) {
            return getString(R.string.widget_action_bluetooth_permission)
        }
        val vm = modelProvider[UnlockViewModel::class.java]
        val job = vm.unlock(lock, DoorSource.SHORTCUT, keepMvConnection = false)
            ?: return getString(R.string.widget_action_door_busy)
        if (!awaitOperation(job)) return getString(R.string.widget_action_check_door)
        return when (val result = vm.state) {
            is UnlockState.Success -> getString(if (lock.isMv) R.string.widget_action_door_sent else R.string.widget_action_door_open)
            is UnlockState.Failure -> when {
                result.message.contains("蓝牙未开启") -> getString(R.string.widget_action_bluetooth_off)
                result.message.contains("未登录") -> getString(R.string.widget_action_campus_login)
                else -> getString(R.string.widget_action_check_door)
            }
            else -> getString(R.string.widget_action_check_door)
        }
    }

    private suspend fun unlockWater(resNo: String, widgetId: Int): String {
        if (WaterDevices.list(this).none { it.resNo == resNo }) {
            return missingTarget(widgetId, R.string.widget_configure_water)
        }
        val vm = modelProvider[WaterViewModel::class.java]
        val job = vm.quickUseFromWidget(applicationContext, resNo)
            ?: return getString(if (vm.state.needsLogin) R.string.widget_action_water_login else R.string.widget_action_water_busy)
        if (!awaitOperation(job)) return getString(R.string.widget_action_check_water)
        val result = vm.state
        return when {
            result.lastUnlockedResNo == resNo -> getString(R.string.widget_action_press_water)
            result.needsLogin -> getString(R.string.widget_action_water_login)
            else -> result.deviceError?.message?.substringBefore('\n') ?: getString(R.string.widget_action_check_water)
        }
    }

    private suspend fun awaitOperation(job: Job): Boolean {
        val completed = withTimeoutOrNull(OPERATION_TIMEOUT_MS) { job.join(); true } ?: false
        if (!completed) job.cancelAndJoin()
        return completed && !job.isCancelled
    }

    private fun missingTarget(widgetId: Int, message: Int): String {
        WidgetCards.update(this, AppWidgetManager.getInstance(this), widgetId)
        return getString(message)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun startOperationForeground() {
        val label = getString(R.string.widget_action_notification)
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, label, NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_unlock)
            .setContentTitle(label)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onTimeout(startId: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        models.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val TAG = "WidgetActionService"
        const val CHANNEL_ID = "fktm_widget_action"
        const val NOTIFICATION_ID = 4208
        const val OPERATION_TIMEOUT_MS = 55_000L
    }
}
