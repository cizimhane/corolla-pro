package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class BekciTest {
    @Test fun `carplay kontakta bir kez acilir`() {
        val k = Kontak("a", 0, 1_000, "x")
        assertTrue(Karar.carplayAcilsin(k, null, 2_000, false, false))
        assertFalse(Karar.carplayAcilsin(k, "a", 2_000, false, false))
        assertFalse(Karar.carplayAcilsin(k, null, 2_000, true, false))
        assertFalse(Karar.carplayAcilsin(k, null, 2_000, false, true))
        assertFalse(Karar.carplayAcilsin(k, null, 200_000, false, false))
        assertTrue("kontakta zaten bagliysa CarPlay one gelir", Karar.carplayAcilsin(k.copy(bagli = true), null, 2_000, false, false))
    }

    @Test fun `art arda coken uygulama yakalanir, seyrek cokme yakalanmaz`() {
        val s = CokmeSayaci(4, 60_000)
        assertFalse(s.ekle("a", 0)); assertFalse(s.ekle("a", 1_000)); assertFalse(s.ekle("b", 1_500)); assertFalse(s.ekle("a", 2_000))
        assertTrue(s.ekle("a", 3_000))
        assertFalse(s.ekle("a", 200_000)); assertFalse(s.ekle("a", 300_000))
    }

    @Test fun `uyari onceligi`() {
        assertNull(Karar.uyari(true, "mirror", true, true))
        assertEquals(Uyari.KIP, Karar.uyari(false, "mirror", true, true))
        assertEquals(Uyari.WIFI, Karar.uyari(false, "carplay_wireless", true, true))
        assertEquals(Uyari.GMS, Karar.uyari(false, null, false, true))
        assertNull(Karar.uyari(false, "android_auto_wireless", false, false))
    }

    @Test fun `gece ve gunduz`() {
        assertTrue(Karar.gunduzMu(1, 13.0)); assertFalse(Karar.gunduzMu(1, 18.5)); assertFalse(Karar.gunduzMu(1, 7.0))
        assertTrue(Karar.gunduzMu(172, 19.5)); assertFalse(Karar.gunduzMu(172, 21.5)); assertTrue(Karar.gunduzMu(172, 6.0))
    }
}
