package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class KontakTest {
    @Test fun `cihaz acilinca, uykudan uyaninca ve yalniz surec olunce dogru karar verir`() {
        val d = KontakDefteri()
        assertEquals("ilk_calisma", d.yeniKontakMi(null, Nabiz(5, 1000, 1000)))
        assertEquals("cihaz_acildi", d.yeniKontakMi(Nabiz(5, 900_000, 900_000), Nabiz(6, 20_000, 20_000)))
        assertEquals("cihaz_acildi", d.yeniKontakMi(Nabiz(0, 900_000, 900_000), Nabiz(0, 20_000, 20_000)))
        assertEquals("uykudan_uyandi", d.yeniKontakMi(Nabiz(5, 100_000, 100_000), Nabiz(5, 5_000_000, 110_000)))
        assertNull(d.yeniKontakMi(Nabiz(5, 100_000, 90_000), Nabiz(5, 400_000, 390_000)))
    }

    @Test fun `baglanti suresi, kopma ve sonuc`() {
        val d = KontakDefteri()
        d.basla("a", 0, 0, "cihaz_acildi")
        d.ag(false, 5_000); d.telefon(12_000); d.zlinkOnde(14_000)
        assertEquals("bilinmiyor", d.simdiki!!.sonuc)
        d.carplay(true, 18_400, "yayin"); d.carplay(true, 19_000, "yayin")
        assertEquals(18.4, d.simdiki!!.carplaySn!!, 0.01)
        assertEquals("baglandi", d.simdiki!!.sonuc)
        d.carplay(false, 90_000, "yayin"); d.carplay(false, 91_000, "yayin")
        assertEquals(1, d.simdiki!!.kopma)
        assertEquals("koptu", d.simdiki!!.sonuc)
    }

    @Test fun `ag durumu ilk 90 saniyede belirlenir ve sayilir`() {
        val d = KontakDefteri()
        d.basla("a", 0, 0, "x"); d.ag(false, 1_000); d.ag(true, 30_000); d.ag(false, 60_000)
        assertEquals(true, d.simdiki!!.iphoneAgi)
        assertEquals(1, d.sayac(true))
        d.basla("b", 0, 100_000, "x"); d.ag(false, 101_000); d.ag(true, 300_000)
        assertEquals(false, d.simdiki!!.iphoneAgi)
        assertEquals(1, d.sayac(false))
    }

    @Test fun `deftere yazilan aynen okunur, bozuk kayit cokertmez`() {
        val d = KontakDefteri()
        d.basla("a", 7, 3, "x"); d.carplay(true, 5_003, "yayin")
        val o = KontakDefteri.oku(d.yaz())
        assertEquals(d.hepsi, o.hepsi)
        assertTrue(KontakDefteri.oku("{bozuk").hepsi.isEmpty())
    }

    @Test fun `disari verilen liste sonradan degismez`() {
        val d = KontakDefteri()
        d.basla("a", 0, 0, "x")
        val once = d.hepsi
        d.carplay(true, 9_000, "yayin")
        assertNotEquals(once, d.hepsi)
        assertEquals("acilmadi", once.single().sonuc)
    }

    @Test fun `zlink durumu`() {
        assertEquals(true, KontakDefteri.zlinkDurumu(listOf("carplay", "CONNECTED")))
        assertEquals(false, KontakDefteri.zlinkDurumu(listOf("DISCONNECT")))
        assertNull(KontakDefteri.zlinkDurumu(listOf("MAIN_PAGE_SHOW")))
    }
}
