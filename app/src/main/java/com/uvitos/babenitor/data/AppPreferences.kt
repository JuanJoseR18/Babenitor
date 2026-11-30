package com.uvitos.babenitor.data

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Small SharedPreferences store: zones, alert history, manual IPs and switches. */
class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("babenitor", Context.MODE_PRIVATE)

    var darkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK, false)
        set(value) = prefs.edit().putBoolean(KEY_DARK, value).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS, value).apply()

    fun manualHost(device: Esp32Device): String? =
        prefs.getString(KEY_HOST_PREFIX + device.name, null)?.takeIf { it.isNotBlank() }

    fun setManualHost(device: Esp32Device, host: String?) {
        prefs.edit().apply {
            if (host.isNullOrBlank()) remove(KEY_HOST_PREFIX + device.name)
            else putString(KEY_HOST_PREFIX + device.name, host.trim())
        }.apply()
    }

    fun loadZones(): List<Zone> = runCatching {
        val array = JSONArray(prefs.getString(KEY_ZONES, "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Zone(
                id = o.getString("id"),
                name = o.getString("name"),
                type = ZoneType.valueOf(o.getString("type")),
                rule = o.optString("rule"),
                area = ZoneRect(
                    o.getDouble("left").toFloat(),
                    o.getDouble("top").toFloat(),
                    o.getDouble("width").toFloat(),
                    o.getDouble("height").toFloat()
                )
            )
        }
    }.getOrDefault(emptyList())

    fun saveZones(zones: List<Zone>) {
        val array = JSONArray()
        zones.forEach { z ->
            array.put(
                JSONObject()
                    .put("id", z.id).put("name", z.name).put("type", z.type.name).put("rule", z.rule)
                    .put("left", z.area.left.toDouble()).put("top", z.area.top.toDouble())
                    .put("width", z.area.width.toDouble()).put("height", z.area.height.toDouble())
            )
        }
        prefs.edit().putString(KEY_ZONES, array.toString()).apply()
    }

    fun loadAlerts(): List<AlertItem> = runCatching {
        val array = JSONArray(prefs.getString(KEY_ALERTS, "[]"))
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            val category = runCatching { AlertCategory.valueOf(o.getString("category")) }.getOrNull()
                ?: return@mapNotNull null
            val at = o.getLong("at")
            AlertItem(
                id = o.getInt("id"),
                title = o.getString("title"),
                detail = o.getString("detail"),
                time = formatClockTime(at),
                occurredAtMillis = at,
                category = category,
                unread = o.optBoolean("unread", false),
                isToday = isSameCalendarDay(at, System.currentTimeMillis())
            )
        }
    }.getOrDefault(emptyList())

    fun saveAlerts(alerts: List<AlertItem>) {
        val array = JSONArray()
        alerts.take(MAX_STORED_ALERTS).forEach { a ->
            array.put(
                JSONObject()
                    .put("id", a.id).put("title", a.title).put("detail", a.detail)
                    .put("at", a.occurredAtMillis).put("category", a.category.name).put("unread", a.unread)
            )
        }
        prefs.edit().putString(KEY_ALERTS, array.toString()).apply()
    }

    private companion object {
        const val KEY_DARK = "dark_theme"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_HOST_PREFIX = "manual_host_"
        const val KEY_ZONES = "zones"
        const val KEY_ALERTS = "alerts"
        const val MAX_STORED_ALERTS = 300
    }
}
