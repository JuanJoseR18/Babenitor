package com.uvitos.babenitor.esp32

import com.uvitos.babenitor.model.*
import org.json.JSONObject

/** JSON parsing for the boards' replies. Pure functions so they can be unit tested. */
object Esp32Json {

    fun parseCameraStatus(body: String): CameraStatus {
        val j = JSONObject(body)
        val faceDown = j.optBoolean("face_down", false)
        return CameraStatus(
            present = j.optBoolean("present", false),
            x = j.optDouble("x", 0.0).toFloat().coerceIn(0f, 1f),
            y = j.optDouble("y", 0.0).toFloat().coerceIn(0f, 1f),
            confidence = j.optDouble("confidence", 0.0).toFloat(),
            posture = Posture.fromWire(j.optString("posture", "none")),
            postureConfidence = j.optDouble("posture_conf", 0.0).toFloat(),
            faceDown = faceDown,
            nearEdge = j.optBoolean("near_edge", false),
            outsideCrib = j.optBoolean("outside_crib", false),
            ageMillis = j.optLong("age_ms", 0L),
            // Older firmware only sends face_down, which is an abnormal posture too.
            abnormalPosture = j.optBoolean("abnormal_posture", false) || faceDown,
            fall = j.optBoolean("fall", false),
            abnormalMotion = j.optBoolean("abnormal_motion", false)
        )
    }

    fun parseAudioTempStatus(body: String): AudioTempStatus {
        val j = JSONObject(body)
        fun optFloat(key: String): Float? =
            if (j.has(key) && !j.isNull(key)) j.optDouble(key).toFloat().takeUnless { it.isNaN() } else null

        val crying = j.optBoolean("crying", false)
        val sound = when (j.optString("sound_state", "")) {
            "crying" -> SoundState.Llanto
            "loud" -> SoundState.SonidoFuerte
            "quiet" -> SoundState.Tranquilo
            else -> if (crying) SoundState.Llanto else SoundState.NoDisponible
        }
        return AudioTempStatus(
            temperatureCelsius = optFloat("temperature_c"),
            humidity = optFloat("humidity"),
            soundDb = optFloat("sound_db"),
            soundState = if (crying) SoundState.Llanto else sound,
            ageMillis = j.optLong("age_ms", 0L)
        )
    }

    fun parseInfo(body: String): DeviceInfo {
        val j = JSONObject(body)
        return DeviceInfo(
            type = j.optString("type", ""),
            name = j.optString("name", ""),
            firmware = j.optString("fw", "")
        )
    }
}
