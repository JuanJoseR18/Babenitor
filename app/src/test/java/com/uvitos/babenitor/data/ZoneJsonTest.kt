package com.uvitos.babenitor.data

import com.uvitos.babenitor.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneJsonTest {

    private val zones = listOf(
        Zone(id = "cuna", name = "Cuna", type = ZoneType.Segura, rule = "Zona segura · alerta si sale",
            area = ZoneRect(0.25f, 0.5f, 0.4f, 0.3f)),
        Zone(id = "ventana", name = "Ventana", type = ZoneType.Riesgo, rule = "Zona de riesgo · alerta si entra",
            area = ZoneRect(0.7f, 0f, 0.3f, 0.25f))
    )

    @Test
    fun zonesSurviveARoundTrip() {
        assertEquals(zones, ZoneJson.decode(ZoneJson.encode(zones)))
    }

    @Test
    fun zonesSavedWithoutRuleAreStillRead() {
        val json = """[{"id":"a","name":"Cuna","type":"Segura","left":0.1,"top":0.2,"width":0.3,"height":0.4}]"""
        val zone = ZoneJson.decode(json).single()
        assertEquals("Cuna", zone.name)
        assertEquals(ZoneRect(0.1f, 0.2f, 0.3f, 0.4f), zone.area)
    }

    @Test
    fun damagedOrMissingDataGivesNoZones() {
        assertTrue(ZoneJson.decode("not json").isEmpty())
        assertTrue(ZoneJson.decode("""[{"id":"a","name":"Cuna","type":"Otra"}]""").isEmpty())
        assertTrue(ZoneJson.decode(null).isEmpty())
    }
}
