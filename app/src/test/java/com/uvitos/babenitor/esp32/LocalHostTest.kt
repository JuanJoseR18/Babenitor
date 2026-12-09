package com.uvitos.babenitor.esp32

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalHostTest {

    @Test
    fun acceptsHomeNetworkAddresses() {
        listOf(
            "192.168.1.50", "10.0.0.2", "172.16.5.4", "172.31.255.255", "169.254.1.1",
            "babe-cam.local", "192.168.1.50:8080", "[fe80::1a2b]", "[fd12:3456::1]:8080"
        ).forEach { assertEquals(it, LocalHost.normalize(it)) }
    }

    @Test
    fun cleansWhatPeopleTypeOrPaste() {
        assertEquals("192.168.1.50", LocalHost.normalize("  http://192.168.1.50/ "))
        assertEquals("babe-cam.local", LocalHost.normalize("Babe-Cam.LOCAL"))
        assertEquals("[fe80::1%wlan0]", LocalHost.normalize("[fe80::1%wlan0]"))
    }

    @Test
    fun rejectsAnythingOutsideTheHomeNetwork() {
        listOf(
            "google.com", "8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.1.1", "127.0.0.1",
            "[2001:db8::1]", "evil.local.example.com"
        ).forEach { assertNull(it, LocalHost.normalize(it)) }
    }

    @Test
    fun rejectsMalformedInput() {
        listOf(
            "", "   ", null, "a/b", "x?y", "192.168.1.50/status", "192.168.1.50?x=1",
            "192.168.1.300", "192.168.1", "192.168.1.50:0", "192.168.1.50:70000", "192.168.1.50:",
            "user@192.168.1.50", "https://192.168.1.50", ".local", "-cam.local", "[fe80::1"
        ).forEach { assertNull("$it", LocalHost.normalize(it)) }
    }
}
