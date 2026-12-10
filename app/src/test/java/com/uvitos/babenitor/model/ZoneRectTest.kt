package com.uvitos.babenitor.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneRectTest {

    private val rect = ZoneRect(left = 0.2f, top = 0.25f, width = 0.5f, height = 0.5f)

    @Test
    fun pointInsideAndOnTheEdgesCounts() {
        assertTrue(rect.contains(0.4f, 0.5f))
        assertTrue(rect.contains(0.2f, 0.25f))
        assertTrue(rect.contains(0.7f, 0.75f))
    }

    @Test
    fun pointOutsideDoesNotCount() {
        assertFalse(rect.contains(0.1f, 0.5f))
        assertFalse(rect.contains(0.71f, 0.5f))
        assertFalse(rect.contains(0.4f, 0.24f))
        assertFalse(rect.contains(0.4f, 0.76f))
    }
}
