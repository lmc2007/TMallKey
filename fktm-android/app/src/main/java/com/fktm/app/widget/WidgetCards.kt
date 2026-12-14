package com.fktm.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.fktm.app.FktmApp
import com.fktm.app.R
import com.fktm.app.credential.LockCredential
import com.fktm.app.water.WaterDevices
import java.util.UUID

class DoorWidgetProvider : WidgetProvider()
class WaterDoorWidgetProvider : WidgetProvider()

abstract class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { WidgetCards.update(context, manager, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { WidgetCards.remove(context, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != WidgetCards.REFRESH && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val manager = AppWidgetManager.getInstance(context)
        onUpdate(context, manager, manager.getAppWidgetIds(ComponentName(context, javaClass)))
    }
}

internal object WidgetCards {
    const val REFRESH = "com.fktm.app.widget.REFRESH"
    const val SHOW_WATER = "com.fktm.app.widget.SHOW_WATER"
    const val SHOW_DOORS = "com.fktm.app.widget.SHOW_DOORS"
    private const val TOKEN_SCHEME = "fktm-widget"
    val feedback = WidgetFeedback()
    private const val PREFS = "home_widget_bindings"

    fun requestRefresh(context: Context) {
        for (provider in listOf(DoorWidgetProvider::class.java, WaterDoorWidgetProvider::class.java)) {
            context.sendBroadcast(Intent(REFRESH).setClass(context, provider))
        }
    }

    /** Null means that the ID isn't a widget belonging to this app. */
    fun hasWater(context: Context, manager: AppWidgetManager, id: Int): Boolean? =
        when (manager.getAppWidgetInfo(id)?.provider) {
            ComponentName(context, DoorWidgetProvider::class.java) -> false
            ComponentName(context, WaterDoorWidgetProvider::class.java) -> true
            else -> null
        }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(context: Context, id: Int): WidgetBinding? {
        val values = prefs(context).all
        val token = values["$id.token"] as? String ?: return null
        return WidgetBinding(
            values["$id.door"] as? String, values["$id.water"] as? String, token,
            (values["$id.doorLabel"] as? String).orEmpty(), (values["$id.waterLabel"] as? String).orEmpty(),
        )
    }

    fun bind(context: Context, id: Int, door: String?, water: String?, doorLabel: String, waterLabel: String): Boolean =
        prefs(context).edit()
            .putString("$id.token", UUID.randomUUID().toString())
            .putString("$id.door", door)
            .putString("$id.water", water)
            .putString("$id.doorLabel", doorLabel.trim().takeIf { door != null })
            .putString("$id.waterLabel", waterLabel.trim().takeIf { water != null })
            .commit()

    fun remove(context: Context, id: Int) {
        prefs(context).edit().remove("$id.token").remove("$id.door").remove("$id.water")
            .remove("$id.doorLabel").remove("$id.waterLabel").apply()
    }

    fun locks(context: Context) = (context.applicationContext as FktmApp).credentialStore.load()

    fun findDoor(locks: List<LockCredential>, address: String?) =
        locks.firstOrNull { it.address.equals(address, ignoreCase = true) }

    fun waterLabel(device: WaterDevices.Saved) = device.alias.ifBlank { device.location.ifBlank { device.name } }

    fun resolveTarget(context: Context, intent: Intent, action: WidgetAction): String? {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val uri = intent.data ?: return null
        if (uri.scheme != TOKEN_SCHEME || uri.host != id.toString()) return null
        val hasWater = hasWater(context, AppWidgetManager.getInstance(context), id) ?: return null
        if (action == WidgetAction.WATER && !hasWater) return null
        val binding = read(context, id) ?: return null
        // MainActivity is exported. Accept only the capability used in the immutable PendingIntent.
        return binding.authorizedTarget(action, uri.pathSegments.singleOrNull())
    }

    fun configuration(context: Context, id: Int, action: WidgetAction? = null): Intent =
        Intent(context, WidgetConfigActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra("widget_edit_action", action?.name)

    private fun click(context: Context, id: Int, action: WidgetAction, binding: WidgetBinding?): PendingIntent {
        if (binding == null) {
            val intent = configuration(context, id, action)
                .setData(Uri.parse("fktm-widget-config://$id/${action.name}"))
            return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE)
        }
        val intent = Intent(context, WidgetActionService::class.java)
            .setAction(action.intentAction)
            .setData(Uri.Builder().scheme(TOKEN_SCHEME).authority(id.toString()).appendPath(binding.token).build())
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        return PendingIntent.getForegroundService(context, id, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    fun update(context: Context, manager: AppWidgetManager, id: Int) {
        val hasWater = hasWater(context, manager, id) ?: return
        val binding = read(context, id)
        val views = RemoteViews(context.packageName, if (hasWater) R.layout.widget_water_door else R.layout.widget_door)
        val lock = binding?.doorAddress?.let { findDoor(locks(context), it) }
        val doorName = lock?.let {
            binding.doorLabel.ifBlank { it.name.ifBlank { context.getString(R.string.widget_door_label) } }
        }
        setLabels(context, views, R.id.widget_door_name, R.id.widget_door_caption, doorName,
            R.string.widget_door_label, R.string.widget_configure_door, actionFirst = hasWater)
        views.setContentDescription(R.id.widget_door_button, doorName?.let { context.getString(R.string.widget_door_description, it) }
            ?: context.getString(R.string.widget_configure_door))
        views.setOnClickPendingIntent(R.id.widget_door_button, click(context, id, WidgetAction.DOOR, binding.takeIf { lock != null }))
        if (hasWater) {
            val water = binding?.waterResNo?.let { resNo -> WaterDevices.list(context).firstOrNull { it.resNo == resNo } }
            val waterName = water?.let { binding.waterLabel.ifBlank { waterLabel(it) } }
            setLabels(context, views, R.id.widget_water_name, R.id.widget_water_caption, waterName,
                R.string.widget_water_label, R.string.widget_configure_water, actionFirst = true)
            views.setContentDescription(R.id.widget_water_button, waterName?.let { context.getString(R.string.widget_water_description, it) }
                ?: context.getString(R.string.widget_configure_water))
            if (water != null) feedback.text(id, WidgetAction.WATER, binding.token)?.let {
                views.setTextViewText(R.id.widget_water_caption, it)
                views.setContentDescription(R.id.widget_water_button, "$waterName，$it")
            }
            views.setOnClickPendingIntent(R.id.widget_water_button, click(context, id, WidgetAction.WATER, binding.takeIf { water != null }))
        }
        if (lock != null) feedback.text(id, WidgetAction.DOOR, binding.token)?.let {
            views.setTextViewText(R.id.widget_door_caption, it)
            views.setContentDescription(R.id.widget_door_button, "$doorName，$it")
        }
        manager.updateAppWidget(id, views)
    }

    private fun setLabels(
        context: Context,
        views: RemoteViews,
        nameView: Int,
        actionView: Int,
        targetName: String?,
        actionLabel: Int,
        configureLabel: Int,
        actionFirst: Boolean,
    ) {
        val actionText = context.getString(actionLabel)
        val configureText = context.getString(configureLabel)
        views.setTextViewText(nameView, targetName ?: if (actionFirst) actionText else configureText)
        views.setTextViewText(actionView, if (targetName == null && actionFirst) configureText else actionText)
    }
}
