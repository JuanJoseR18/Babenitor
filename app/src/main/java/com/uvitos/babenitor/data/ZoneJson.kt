package com.uvitos.babenitor.data

import com.uvitos.babenitor.model.*
import org.json.JSONArray
import org.json.JSONObject

/** How zones are stored. Pure functions so the round trip can be unit tested. */
object ZoneJson {

    fun encode(zones: List<Zone>): String {
        val array = JSONArray()
        zones.forEach { z ->
            array.put(
                JSONObject()
                    .put("id", z.id).put("name", z.name).put("type", z.type.name).put("rule", z.rule)
                    .put("left", z.area.left.toDouble()).put("top", z.area.top.toDouble())
                    .put("width", z.area.width.toDouble()).put("height", z.area.height.toDouble())
            )
        }
        return array.toString()
    }

    /** Damaged data gives an empty list instead of crashing the app. */
    fun decode(text: String?): List<Zone> = runCatching {
        val array = JSONArray(text ?: "[]")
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
}
