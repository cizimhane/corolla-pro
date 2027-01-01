package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class RadyoTest {
    @Test fun `zararli komutlar yollanmaz`() {
        assertFalse(RadyoKural.izinli(intArrayOf(1025, 0))); assertFalse(RadyoKural.izinli(intArrayOf(1025, 0, 0)))
        assertFalse(RadyoKural.izinli(intArrayOf(516, 0, 10))); assertFalse(RadyoKural.izinli(intArrayOf(1026, 3, 9800))); assertFalse(RadyoKural.izinli(intArrayOf(1026, 255, 200)))
        assertTrue(RadyoKural.izinli(intArrayOf(1026, 255, 9800))); assertTrue(RadyoKural.izinli(intArrayOf(1025, 1, 0))); assertTrue(RadyoKural.izinli(intArrayOf(40465, 192, 1)))
    }

    @Test fun `kanal ve frekans adimi`() {
        val l = listOf(Istasyon(8880, null), Istasyon(9500, null), Istasyon(10220, null))
        assertEquals(9500, RadyoKural.komsu(l, 8880, true).frekans); assertEquals(8880, RadyoKural.komsu(l, 10220, true).frekans)
        assertEquals(10220, RadyoKural.komsu(l, 8880, false).frekans); assertEquals(8880, RadyoKural.komsu(l, 9000, false).frekans)
        assertEquals(9810, RadyoKural.sonraki(9800, 1)); assertEquals(8750, RadyoKural.sonraki(10800, 1)); assertEquals("102.2", RadyoKural.yaziyla(10220))
    }

    @Test fun `ses mesaji ve geri vites hedefi`() {
        assertEquals(Ses.Hal(18, 40, false), Ses.coz(18, 0x80000028.toInt(), 30)); assertTrue(Ses.coz(Int.MIN_VALUE or 18, 40, 40).sessiz)
        assertEquals(12, Ses.geriHedefi(12, 40)); assertEquals(20, Ses.geriHedefi(33, 40))
    }

    @Test fun `once gercekten baglanan telefon denenir`() {
        val a = EsliTelefon("A", "Eski"); val b = EsliTelefon("B", "iPhone"); val c = EsliTelefon("C", "Diger")
        assertEquals(listOf(b, a, c), Gecis.sira(listOf(a, b, c), "b", "A") { it.lowercase() })
        assertEquals(listOf(a, b, c), Gecis.sira(listOf(a, b, c), null, null) { it.lowercase() })
    }
}
