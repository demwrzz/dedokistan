package com.dedokistan.app.ui

import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class K3dSunucuTest {
    private fun kod(url: String) = (URI(url).toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).run { responseCode.also { disconnect() } }

    @Test
    fun yalnizcaDerlenmisDosyalarSunulur() {
        val kok = K3dSunucu.baslat()
        assertTrue(kok.startsWith("http://127.0.0.1:"))
        assertEquals(200, kod(kok))
        assertEquals(200, kod(kok + "k3d.js"))
        assertEquals(200, kod(kok + "v/varlik.json"))
        assertEquals(404, kod(kok + "src/oyun.js"))
        assertEquals(404, kod(kok + "v/../index.html"))
        assertEquals(404, kod(kok + "%2e%2e/k3d/index.html"))
    }
}
