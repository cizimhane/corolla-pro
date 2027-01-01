package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class YolTest {
    private fun YolSayaci.sur(bas: Int, sn: Int, hiz: Double) { for (t in bas until bas + sn) ornek(t * 1000L, 1_000_000L + t * 1000L, hiz, 5.0, 39.0, 32.0) }

    @Test fun `mesafe ve sureler hizdan hesaplanir`() {
        val s = YolSayaci()
        s.sur(0, 30, 0.3)
        assertEquals("park halindeki oynama yolculuk baslatmaz", 0.0, s.yol.metre, 0.01)
        s.sur(30, 101, 20.0)
        assertEquals(2010.0, s.yol.metre, 1.0); assertEquals(72.0, s.yol.enHizli, .1); assertEquals(71.6, s.yol.ortalama, 1.0)
        s.sur(131, 60, 0.0)
        assertEquals(59.0, s.yol.durmaSn, 1.5); assertEquals(2020.0, s.yol.metre, 1.0)
    }

    @Test fun `tunel boslugu iki nokta arasindan, uzun kopukluk ve kotu sinyal sayilmaz`() {
        val s = YolSayaci()
        s.ornek(0, 0, 20.0, 5.0, 39.0, 32.0); s.ornek(1_000, 1_000, 20.0, 5.0, 39.0, 32.0)
        val once = s.yol.metre
        // 0,009 derece enlem yaklasik 1000 metre
        assertEquals(1000.0, s.ornek(51_000, 51_000, 20.0, 5.0, 39.009, 32.0), 5.0)
        assertEquals(0.0, s.ornek(651_000, 651_000, 20.0, 5.0, 39.2, 32.0), 0.01)
        assertEquals(0.0, s.ornek(652_000, 652_000, 20.0, 90.0, 39.2, 32.0), 0.01)
        assertEquals(once + 1000, s.yol.metre, 5.0)
        assertEquals(s.yol.metre, Yolculuk.oku(s.yol.json()).metre, 1.0)
    }

    private fun lpg(l: Double, tl: Double, km: Double, tam: Boolean = true) = Dolum(km.toLong(), YakitTuru.LPG, l, tl, km, tam)

    @Test fun `tuketim yalnizca iki tam dolum arasinda hesaplanir`() {
        assertNull(YakitHesabi.ozet(listOf(lpg(40.0, 1000.0, 1000.0)), YakitTuru.LPG, 1100.0, 50.0).lt100)
        val l = listOf(lpg(40.0, 1000.0, 1000.0), lpg(15.0, 375.0, 1200.0, false), lpg(30.0, 750.0, 1500.0))
        val o = YakitHesabi.ozet(l, YakitTuru.LPG, 1600.0, 45.0)
        assertEquals(9.0, o.lt100!!, .001); assertEquals(2.25, o.kmBasi!!, .001); assertEquals(25.0, o.litreFiyati!!, .001); assertEquals(100.0, o.sonTamdanBeri!!, .001); assertEquals(400.0, o.menzil!!, .01)
        assertNull("depo girilmeden menzil yazilmaz", YakitHesabi.ozet(l, YakitTuru.LPG, 1600.0, null).menzil)
        assertNull("yakitlar karismaz", YakitHesabi.ozet(l, YakitTuru.BENZIN, 1600.0, 50.0).lt100)
        assertEquals(l[1], Dolum.oku(l[1].json()))
    }

    @Test fun `bakim kalan`() {
        val gun = 86_400_000L
        val b = BakimHali(BakimTuru.YAG, 0L, 10_000.0, 15_000, 12)
        assertEquals(15_000.0, b.kalanKm(10_000.0)!!, .01); assertEquals(365L, b.kalanGun(0)!!)
        assertFalse(b.yaklasti(10_000.0, 0)); assertTrue(b.yaklasti(24_800.0, 0)); assertTrue(b.yaklasti(10_000.0, 355 * gun))
        assertFalse("girilmemis bakim uyari vermez", BakimHali(BakimTuru.YAG, null, null, 15_000, 12).yaklasti(99_999.0, 0))
    }

    @Test fun `elm yanitlari`() {
        assertEquals(setOf(0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15, 0x1C, 0x1F, 0x20), ElmCozucu.destek("SEARCHING...\r4100BE3FA813\r\r>", 0))
        fun v(p: String, s: String) = ElmCozucu.isle(ObdVeri(), p, ElmCozucu.veri(s, p)!!)
        assertEquals(1726, v("0C", "410C1AF8\r\r>").devir); assertEquals(83, v("05", "41057B\r>").hararet); assertEquals(14.1, v("42", "41 42 37 14\r>").aku!!, .01)
        assertEquals(-3.9, v("07", "41077B\r>").uzunDuzeltme!!, .05); assertEquals(3.5, v("10", "4110015E\r>").maf!!, .01)
        assertNull(ElmCozucu.veri("NO DATA\r>", "0C")); assertNull(ElmCozucu.veri("?\r>", "0C")); assertEquals(12.6, ElmCozucu.gerilim("12.6V\r>")!!, .01)
        assertEquals(listOf("P0133", "P0420"), ElmCozucu.arizalar("430201330420\r>")); assertEquals(emptyList<String>(), ElmCozucu.arizalar("4300\r>"))
        assertEquals(listOf("P0133", "P0420", "P0171"), ElmCozucu.arizalar("008\r0:430301330420\r1:01710000000000\r>"))
        assertEquals(1.15, ElmCozucu.litreSaat(3.5, YakitTuru.BENZIN), .01); assertEquals(1.5, ElmCozucu.litreSaat(3.5, YakitTuru.LPG), .01)
    }

    @Test fun `ayni numara farkli yazimlar`() {
        assertTrue(Numara.ayni("+90 532 111 22 33", "05321112233")); assertFalse(Numara.ayni("05321112233", "05321112234")); assertTrue(Numara.ayni("155", "155")); assertFalse(Numara.ayni("155", "112"))
        assertEquals("+905321112233", Numara.temiz("+90 (532) 111-22-33"))
    }

    @Test fun `yazi bicimleri`() {
        assertEquals("5 dk", sureYazisi(310.0)); assertEquals("1 sa 15 dk", sureYazisi(4500.0)); assertEquals("1.234,5", sayi(1234.5)); assertEquals("Kuzey", yonAdi(350)); assertEquals("Doğu", yonAdi(90)); assertEquals(12.5, sayiOku("12,5")!!, .001)
    }
}
