package com.uvitos.babenitor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertCategoryTest {

    @Test
    fun oldFaceDownHistoryIsReadAsAbnormalPosture() {
        assertEquals(AlertCategory.PosicionAnormal, AlertCategory.fromStored("BocaAbajo"))
    }

    @Test
    fun currentNamesAreReadAndUnknownOnesAreSkipped() {
        AlertCategory.entries.forEach { assertEquals(it, AlertCategory.fromStored(it.name)) }
        assertNull(AlertCategory.fromStored("Otra"))
    }
}
