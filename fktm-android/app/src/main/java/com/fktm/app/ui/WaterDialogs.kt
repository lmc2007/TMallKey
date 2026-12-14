package com.fktm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fktm.app.water.WaterDeviceSortMode
import com.fktm.app.water.WaterDevices

@Composable
internal fun WaterAddDialog(onScan: () -> Unit, onManualInput: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("添加饮水机") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onScan, modifier = Modifier.fillMaxWidth()) { Text("扫描设备二维码") }
                OutlinedButton(onClick = onManualInput, modifier = Modifier.fillMaxWidth()) { Text("手动输入设备号") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("取消") } },
    )
}

@Composable
internal fun WaterManualDialog(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    onAdd: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("手动输入设备号") },
        text = {
            OutlinedTextField(
                value = value, onValueChange = onValueChange, singleLine = true,
                label = { Text("设备编号") }, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = onAdd, enabled = enabled && value.isNotBlank()) { Text("添加") } },
        dismissButton = { TextButton(onClick = onClose) { Text("取消") } },
    )
}

@Composable
internal fun WaterSettingsDialog(
    mode: WaterDeviceSortMode,
    account: String,
    loggedIn: Boolean,
    onSort: (WaterDeviceSortMode) -> Unit,
    onLogout: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("饮水设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("设备排序")
                WaterSortOption("最近使用", mode == WaterDeviceSortMode.RECENT) { onSort(WaterDeviceSortMode.RECENT) }
                WaterSortOption("自定义排序", mode == WaterDeviceSortMode.CUSTOM) { onSort(WaterDeviceSortMode.CUSTOM) }
                if (mode == WaterDeviceSortMode.CUSTOM) Text("在「管理设备」中调整顺序。")
                if (loggedIn) {
                    if (account.isNotBlank()) Text("当前账号 $account")
                    TextButton(onClick = onLogout) { Text("退出登录") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("完成") } },
    )
}

@Composable
private fun WaterSortOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, onClick = onClick, role = Role.RadioButton),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label)
    }
}

@Composable
internal fun WaterManageDialog(
    devices: List<WaterDevices.Saved>,
    custom: Boolean,
    onSave: (List<WaterDevices.Saved>) -> Unit,
    onClose: () -> Unit,
) {
    var draftIds by rememberSaveable { mutableStateOf(ArrayList(devices.map { it.resNo })) }
    var aliases by rememberSaveable { mutableStateOf(hashMapOf<String, String>()) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removed by rememberSaveable { mutableStateOf<String?>(null) }
    var removedAt by rememberSaveable { mutableIntStateOf(0) }
    val byId = devices.associateBy { it.resNo }
    val draft = draftIds.mapNotNull { id -> byId[id]?.let { it.copy(alias = aliases[id] ?: it.alias) } }
    val list = rememberLazyListState()
    var dragged by remember { mutableStateOf<String?>(null) }
    var pointerY by remember { mutableFloatStateOf(0f) }
    var destination by remember { mutableIntStateOf(-1) }

    fun move(id: String, to: Int) {
        if (id !in draftIds || to !in draftIds.indices) return
        draftIds = ArrayList(draftIds).apply { remove(id); add(to, id) }
    }

    // 手势绑定在列表上，这样拖动到边缘自动滚动后，原行离开屏幕也不会中断操作。
    LaunchedEffect(dragged) {
        if (dragged == null) return@LaunchedEffect
        while (true) {
            val layout = list.layoutInfo
            val edge = layout.viewportSize.height * 0.13f
            val y = pointerY
            val scroll = when {
                y < edge -> -edge / 4
                y > layout.viewportSize.height - edge -> edge / 4
                else -> 0f
            }
            if (scroll != 0f) list.scrollBy(scroll)
            destination = list.layoutInfo.visibleItemsInfo.minByOrNull {
                kotlin.math.abs(it.offset + it.size / 2f - y)
            }?.index ?: -1
            delay(24)
        }
    }
    val reorder = if (!custom) Modifier else Modifier.pointerInput(list) {
        detectDragGesturesAfterLongPress(
            onDragStart = { point ->
                val item = list.layoutInfo.visibleItemsInfo.firstOrNull {
                    point.y >= it.offset && point.y < it.offset + it.size
                }
                pointerY = point.y
                destination = item?.index ?: -1
                dragged = item?.key as? String
            },
            onDrag = { change, amount -> change.consume(); pointerY += amount.y },
            onDragCancel = { dragged = null },
            onDragEnd = { dragged?.let { move(it, destination) }; dragged = null },
        )
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("管理设备") },
        text = {
            Column {
                if (custom && draft.size > 1) Text("长按设备，拖到高亮位置后松开", style = MaterialTheme.typography.bodySmall)
                removed?.let { id ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("已移除 ${byId[id]?.displayName.orEmpty()}", Modifier.weight(1f))
                        TextButton(onClick = {
                            draftIds = ArrayList(draftIds).apply { add(removedAt.coerceAtMost(size), id) }
                            removed = null
                        }) { Text("撤销") }
                    }
                }
                if (draft.isEmpty()) Text("设备列表为空")
                LazyColumn(Modifier.heightIn(max = 340.dp).then(reorder), state = list) {
                    itemsIndexed(draft, key = { _, device -> device.resNo }) { index, device ->
                        val id = device.resNo
                        val highlight = when {
                            dragged != null && destination == index -> MaterialTheme.colorScheme.primaryContainer
                            dragged == id -> MaterialTheme.colorScheme.surfaceVariant
                            else -> Color.Transparent
                        }
                        Column(Modifier.fillMaxWidth().background(highlight).padding(vertical = 6.dp)) {
                            Text(device.displayName)
                            DeviceLocation(device.location)
                            if (editing == id) OutlinedTextField(
                                value = device.alias,
                                onValueChange = { value -> aliases = HashMap(aliases).apply { put(id, value.take(32)) } },
                                label = { Text("备注名，留空恢复原名") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (custom) {
                                    IconButton(
                                        onClick = { move(id, index - 1) }, enabled = index > 0,
                                        modifier = Modifier.semantics { contentDescription = "上移 ${device.displayName}" },
                                    ) { Text("↑") }
                                    IconButton(
                                        onClick = { move(id, index + 1) }, enabled = index < draft.lastIndex,
                                        modifier = Modifier.semantics { contentDescription = "下移 ${device.displayName}" },
                                    ) { Text("↓") }
                                }
                                TextButton(onClick = { editing = if (editing == id) null else id }) {
                                    Text(if (editing == id) "收起" else "备注")
                                }
                                TextButton(onClick = {
                                    removed = id
                                    removedAt = index
                                    draftIds = ArrayList(draftIds).apply { remove(id) }
                                }, modifier = Modifier.semantics { contentDescription = "移除 ${device.displayName}" }) {
                                    Text("移除")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onClose) { Text("取消") } },
    )
}
