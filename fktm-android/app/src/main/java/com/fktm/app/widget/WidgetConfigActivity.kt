package com.fktm.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fktm.app.MainActivity
import com.fktm.app.R
import com.fktm.app.ui.theme.FktmTheme
import com.fktm.app.water.WaterDevices

class WidgetConfigActivity : ComponentActivity() {
    private var doors by mutableStateOf<List<Option>>(emptyList())
    private var waters by mutableStateOf<List<Option>>(emptyList())
    private lateinit var manager: AppWidgetManager
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var hasWater = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        manager = AppWidgetManager.getInstance(this)
        hasWater = WidgetCards.hasWater(this, manager, widgetId) ?: run {
            finish()
            return
        }

        loadOptions()
        val current = WidgetCards.read(this, widgetId)
        val door = doors.firstOrNull { it.id.equals(current?.doorAddress, ignoreCase = true) } ?: doors.singleOrNull()
        val water = waters.firstOrNull { it.id == current?.waterResNo } ?: waters.singleOrNull()
        if (current == null && door != null && (!hasWater || water != null) && save(door.id, water?.id)) return

        val waterFirst = intent.getStringExtra("widget_edit_action") == WidgetAction.WATER.name
        setContent {
            FktmTheme {
                Surface(Modifier.fillMaxSize()) {
                    var doorId by rememberSaveable { mutableStateOf(door?.id) }
                    var waterId by rememberSaveable { mutableStateOf(water?.id) }
                    var doorLabel by rememberSaveable { mutableStateOf(current?.doorLabel.orEmpty()) }
                    var waterLabel by rememberSaveable { mutableStateOf(current?.waterLabel.orEmpty()) }
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.widget_config_title), style = MaterialTheme.typography.headlineSmall)
                        val doorSection: @Composable () -> Unit = {
                            DeviceOptions(R.string.widget_select_door, doors, doorId, { doorId = it },
                                R.string.widget_add_door) { showPage(WidgetCards.SHOW_DOORS) }
                        }
                        val waterSection: @Composable () -> Unit = {
                            DeviceOptions(R.string.widget_select_water, waters, waterId, { waterId = it },
                                R.string.widget_add_water) { showPage(WidgetCards.SHOW_WATER) }
                        }
                        if (hasWater && waterFirst) waterSection()
                        doorSection()
                        if (hasWater && !waterFirst) waterSection()
                        if (doorId != null) OutlinedTextField(
                            value = doorLabel, onValueChange = { doorLabel = it.take(20) }, singleLine = true,
                            label = { Text(stringResource(R.string.widget_door_alias)) }, modifier = Modifier.fillMaxWidth(),
                        )
                        if (hasWater && waterId != null) OutlinedTextField(
                            value = waterLabel, onValueChange = { waterLabel = it.take(20) }, singleLine = true,
                            label = { Text(stringResource(R.string.widget_water_alias)) }, modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                save(
                                    doorId?.takeIf { id -> doors.any { it.id == id } },
                                    waterId?.takeIf { id -> hasWater && waters.any { it.id == id } },
                                    doorLabel, waterLabel,
                                )
                            },
                            enabled = (doors.isEmpty() || doors.any { it.id == doorId }) &&
                                (!hasWater || waters.isEmpty() || waters.any { it.id == waterId }),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.widget_save)) }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing) loadOptions()
    }

    private fun loadOptions() {
        doors = WidgetCards.locks(this).map { lock ->
            Option(lock.address, lock.name.ifBlank { getString(R.string.widget_door_label) }, lock.address)
        }
        if (hasWater) {
            waters = WaterDevices.list(this).map { device ->
                val detail = listOf(device.location, device.resNo)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                Option(device.resNo, device.displayName, detail)
            }
        }
    }

    private fun showPage(action: String) {
        // Keep the configurator underneath MainActivity so Back returns to the device picker.
        startActivity(Intent(this, MainActivity::class.java).setAction(action))
    }

    private fun save(door: String?, water: String?, doorLabel: String = "", waterLabel: String = ""): Boolean {
        if (WidgetCards.hasWater(this, manager, widgetId) == null) {
            finish()
            return false
        }
        if (!WidgetCards.bind(this, widgetId, door, water, doorLabel, waterLabel)) {
            Toast.makeText(this, R.string.widget_config_failed, Toast.LENGTH_SHORT).show()
            return false
        }
        WidgetCards.update(this, manager, widgetId)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
        return true
    }
}

private data class Option(val id: String, val name: String, val detail: String)

@Composable
private fun DeviceOptions(
    title: Int,
    options: List<Option>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    addLabel: Int,
    onAdd: () -> Unit,
) {
    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
    if (options.isEmpty()) {
        TextButton(onClick = onAdd) { Text(stringResource(addLabel)) }
        return
    }
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            val selected = option.id == selectedId
            Row(
                Modifier.fillMaxWidth()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(option.id) })
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null)
                Column {
                    Text(option.name)
                    Text(option.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
