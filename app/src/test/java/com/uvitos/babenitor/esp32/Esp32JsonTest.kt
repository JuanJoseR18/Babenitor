package com.uvitos.babenitor.esp32

import com.uvitos.babenitor.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Esp32JsonTest {

    @Test
    fun parsesCameraStatusFromFirmware() {
        // Example reply of the camera board's /status
        val body = """{"present":true,"x":0.512,"y":0.430,"zone":"middle-center","confidence":0.91,
            "posture":"face_down","posture_conf":0.83,"face_down":true,"face_down_frames":3,
            "near_edge":false,"outside_crib":false,"cells":4,"frames_without_baby":0,
            "dsp_ms":3,"nn_ms":2400,"total_ms":2510,"frames":1234,"age_ms":800}"""
        val s = Esp32Json.parseCameraStatus(body)
        assertTrue(s.present)
        assertEquals(0.512f, s.x, 1e-4f)
        assertEquals(0.430f, s.y, 1e-4f)
        assertEquals(Posture.BocaAbajo, s.posture)
        assertTrue(s.faceDown)
        assertFalse(s.nearEdge)
        assertEquals(800L, s.ageMillis)
    }

    @Test
    fun parsesMovementEvents() {
        val s = Esp32Json.parseCameraStatus(
            """{"present":true,"face_down":false,"abnormal_posture":true,"fall":true,"abnormal_motion":true,"age_ms":100}"""
        )
        assertTrue(s.abnormalPosture)
        assertTrue(s.fall)
        assertTrue(s.abnormalMotion)
    }

    @Test
    fun missingMovementEventsAreFalse() {
        val s = Esp32Json.parseCameraStatus("""{"present":true,"face_down":false,"age_ms":100}""")
        assertFalse(s.abnormalPosture)
        assertFalse(s.fall)
        assertFalse(s.abnormalMotion)
    }

    @Test
    fun faceDownAloneCountsAsAbnormalPosture() {
        val s = Esp32Json.parseCameraStatus("""{"present":true,"face_down":true,"age_ms":100}""")
        assertTrue(s.abnormalPosture)
        assertFalse(s.fall)
        assertFalse(s.abnormalMotion)
    }

    @Test
    fun unknownPostureIsDesconocida() {
        val s = Esp32Json.parseCameraStatus("""{"present":false,"posture":"none","face_down":false}""")
        assertEquals(Posture.Desconocida, s.posture)
        assertFalse(s.present)
    }

    @Test
    fun parsesAudioTempStatus() {
        val s = Esp32Json.parseAudioTempStatus(
            """{"temperature_c":24.6,"humidity":51.0,"sound_db":42.0,"sound_state":"loud","crying":false,"age_ms":300}"""
        )
        assertEquals(24.6f, s.temperatureCelsius!!, 1e-4f)
        assertEquals(SoundState.SonidoFuerte, s.soundState)
        assertEquals(300L, s.ageMillis)
    }

    @Test
    fun cryingFlagWinsAndMissingTemperatureIsNull() {
        val s = Esp32Json.parseAudioTempStatus("""{"sound_state":"quiet","crying":true}""")
        assertEquals(SoundState.Llanto, s.soundState)
        assertNull(s.temperatureCelsius)
    }

    @Test
    fun parsesInfo() {
        val info = Esp32Json.parseInfo("""{"type":"camera","name":"babe-cam","fw":"0.2"}""")
        assertEquals(DeviceInfo("camera", "babe-cam", "0.2"), info)
    }
}
