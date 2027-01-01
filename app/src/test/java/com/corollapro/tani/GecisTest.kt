package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class GecisTest {
    @Test fun `perde yalnizca baglanirken ve guvenliyken`() {
        val d = Durum.Ekran(zlinkOnde = true, gecis = Yon.CARPLAY)
        assertTrue(Karar.perde(d, false, 1_000, false))
        assertFalse(Karar.perde(d, true, 1_000, false))
        assertFalse(Karar.perde(d, false, 1_000, true))
        assertFalse(Karar.perde(d.copy(geriVites = true), false, 1_000, false))
        assertFalse(Karar.perde(d.copy(konusma = true), false, 1_000, false))
        assertFalse(Karar.perde(d.copy(zlinkOnde = false), false, 1_000, false))
        assertFalse(Karar.perde(d.copy(yansitma = true), false, 1_000, false))
        assertFalse(Karar.perde(d.copy(gecis = null), false, 1_000, false))
        assertTrue(Karar.perde(d.copy(gecis = null, telefonBulunduMs = 500), false, 1_000, false))
        assertFalse(Karar.perde(d.copy(gecis = null, telefonBulunduMs = 500), false, 20_000, false))
    }

    private val a = EsliTelefon("A", "Bir"); private val b = EsliTelefon("B", "Iki")

    @Test fun `secili telefon oncelikli`() {
        assertEquals(b, Gecis.hedef(listOf(a, b), "B"))
        assertEquals(a, Gecis.hedef(listOf(a, b), "yok"))
        assertEquals(a, Gecis.hedef(listOf(a, b), null))
        assertNull(Gecis.hedef(emptyList(), "A"))
    }

    @Test fun `modul durumlari`() {
        assertEquals(Bag.BAGLANIYOR, BtModul.bag(7, 1)); assertEquals(Bag.BAGLI, BtModul.bag(7, 2)); assertEquals(Bag.KOPUK, BtModul.bag(7, 0))
        assertEquals(Bag.BAGLI, BtModul.bag(9, 3)); assertEquals(Bag.ARAMADA, BtModul.bag(9, 5)); assertEquals(Bag.KOPUK, BtModul.bag(9, 0))
        assertNull(BtModul.bag(99, 1))
    }

    @Test fun `baglanamayan telefon uyarisi`() {
        assertEquals(Uyari.TELEFON, Karar.uyari(false, "carplay_wireless", false, false, true))
        assertNull(Karar.uyari(true, "carplay_wireless", false, false, true))
    }
}
