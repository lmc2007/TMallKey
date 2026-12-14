package com.fktm.app.ui

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fktm.app.update.AppUpdateRepository
import com.fktm.app.update.UpdateDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** 只导出固定字段，不读取账号、设备列表或原始日志。 */
internal fun diagnosticsSummary(
    version: String, androidApi: Int, camera: Boolean, notifications: Boolean, install: Boolean,
): String = buildString {
    appendLine("TMallKey 诊断摘要")
    appendLine("应用版本：$version")
    appendLine("Android API：$androidApi")
    appendLine("相机权限：${if (camera) "已授予" else "未授予"}")
    appendLine("通知权限：${if (notifications) "已授予" else "未授予"}")
    appendLine("安装更新权限：${if (install) "已授予" else "未授予"}")
}

@Composable
internal fun MaintenanceCard(repo: AppUpdateRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by repo.downloadState.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf("") }
    var cleaning by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            message = withContext(Dispatchers.IO) {
                try {
                    val reportText = diagnosticsSummary(
                        "${repo.currentVersionName} (${repo.currentVersionCode})", Build.VERSION.SDK_INT,
                        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
                        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
                        repo.isInstallPermissionGranted,
                    )
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                    output.bufferedWriter().use { it.write(reportText) }
                    "诊断摘要已保存"
                } catch (_: IOException) {
                    "无法保存，请选择其他位置"
                } catch (_: SecurityException) {
                    "无法写入所选位置"
                } catch (_: IllegalArgumentException) {
                    "导出失败，请重试"
                }
            }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("维护与诊断", style = MaterialTheme.typography.titleMedium)
            Text("仅导出应用版本、Android API 和相机、通知、安装权限状态。", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { export.launch("TMallKey-诊断摘要.txt") }, modifier = Modifier.fillMaxWidth()) {
                Text("导出诊断摘要")
            }
            OutlinedButton(
                enabled = !cleaning && state !is UpdateDownloadState.Running,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    cleaning = true
                    scope.launch {
                        try {
                            message = when (val count = repo.clearDownloadCache()) {
                                null -> "更新任务进行中，请稍后再试"
                                0 -> "没有可清理的更新缓存"
                                else -> "已清理 $count 个更新文件"
                            }
                        } catch (_: IOException) {
                            message = "部分缓存未能清理，请稍后再试"
                        } finally { cleaning = false }
                    }
                },
            ) { Text(if (cleaning) "正在清理…" else "清理更新安装包和临时文件") }
            if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}
