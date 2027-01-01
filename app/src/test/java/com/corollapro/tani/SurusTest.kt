package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class SurusTest {
    private val kopuk = Kontak("a", 0, 0, "x")

    @Test fun `zlink satirlarindan surus ozeti`() {
        val s = SurusSayaci()
        s.satir("PM [AirPlay] Audio Latency Offset 44100, Sender 44100, Relative 0", 1_000)
        s.satir("[AirPlayReceiverSessionScreen] Late frame (598 ms, 1 total late frames): 4d", 1_100)
        s.basla(2_000)
        s.satir("[AirPlay] Audio Latency Offset 10584, Sender 10584, Relative 0", 2_500)
        s.satir("[AirPlayReceiverSessionScreen] Late frame (244 ms, 1 total late frames): ab", 3_000)
        s.satir("[AirPlayReceiverSessionScreen] Late frame (212 ms, 2 total late frames): 39", 3_001)
        s.satir("[AirPlay] No glitches in the last minute of 20 minutes (0% glitchy)", 4_000)
        s.satir("z-link  : Time Sync:   1/112/7 ms min/max/avg RTT, -1559/2147483647/2263", 5_000)
        val o = s.bitir(2_000 + 20 * 60_000L)!!
        assertEquals(SurusOzeti(20, 1000, 2, 244, 7, 112, 0), o)
        assertEquals(o, SurusOzeti.oku(o.yaz()))
        assertNull(s.bitir(0)); assertNull(SurusOzeti.oku(null))
    }

    @Test fun `olculemeyen deger bos kalir`() {
        val s = SurusSayaci(); s.basla(0)
        assertEquals(SurusOzeti(1, null, 0, 0, null, null, null), SurusOzeti.oku(s.ozet(60_000)!!.yaz()))
    }

    @Test fun `geri vitesten onceki ses`() {
        val a = Ses.Hal(24, 40, false); val k = Ses.Hal(24, 40, true); val b = Ses.Hal(5, 40, false)
        // Ekran sesi vites haberinden hemen once kisti: gercek duzey bir onceki kayittir.
        assertEquals(24, Ses.oncekiDuzey(listOf(0L to a, 9_800L to k), 10_000))
        assertEquals(24, Ses.oncekiDuzey(listOf(0L to a, 9_800L to b), 10_000))
        // Surucu sesi daha once kapatmissa dokunulmaz.
        assertEquals(-1, Ses.oncekiDuzey(listOf(0L to a, 5_000L to k), 10_000))
        assertEquals(24, Ses.oncekiDuzey(listOf(9_900L to a), 10_000)); assertEquals(-1, Ses.oncekiDuzey(emptyList(), 10_000))
    }

    @Test fun `zil susunca konusma surer`() {
        var d = Durum.Ekran(zil = true, konusma = true)
        d = d.copy(zil = false); assertTrue(d.arama)
        d = d.copy(konusma = false); assertFalse(d.arama)
    }

    @Test fun `kopan carplay yalnizca uygunsa yeniden baglanir`() {
        val d = Durum.Ekran(kontaklar = listOf(kopuk), zlinkKip = "carplay_wireless")
        assertTrue(Karar.yenidenBaglan(d, 0)); assertFalse(Karar.yenidenBaglan(d, 2))
        for (x in listOf(d.copy(wifiAcik = true), d.copy(yansitma = true), d.copy(gecis = Yon.INTERNET), d.copy(geriVites = true), d.copy(konusma = true), d.copy(zlinkKip = "mirror"), d.copy(kontaklar = listOf(kopuk.copy(bagli = true))))) assertFalse(Karar.yenidenBaglan(x, 0))
    }

    @Test fun `yansitma bitince donus`() {
        val d = Durum.Ekran(kontaklar = listOf(kopuk), yansitma = true, zlinkOnde = true)
        assertTrue(Karar.yansitmadanDon(d, false)); assertTrue(Karar.yansitmadanDon(d.copy(zlinkOnde = false), true))
        assertFalse(Karar.yansitmadanDon(d.copy(zlinkOnde = false), false)); assertFalse(Karar.yansitmadanDon(d.copy(yansiyor = true), true))
        assertFalse(Karar.yansitmadanDon(d.copy(konusma = true), true)); assertFalse(Karar.yansitmadanDon(d.copy(yansitma = false), true))
    }

    @Test fun `durum yazisi ve uyarilar`() {
        val d = Durum.Ekran(kontaklar = listOf(kopuk))
        assertEquals("Telefon bağlı değil", durumYazisi(d, 100_000)); assertEquals("Telefon bağlanıyor", durumYazisi(d.copy(gecis = Yon.CARPLAY), 0))
        assertEquals("CarPlay bağlı", durumYazisi(d.copy(kontaklar = listOf(kopuk.copy(bagli = true))), 0))
        assertEquals("Dönmek için dokun", carplayYazisi(d.copy(internet = true), 0)); assertEquals("Telefon bağlı değil", carplayYazisi(d, 100_000))
        assertNull(uyariBilgisi(d, null))
        val s = Surum(99, "9.9", "", "", "")
        assertEquals(Uyari.SURUM, uyariBilgisi(d.copy(yeniSurum = s), null)!!.third)
        assertNull(uyariBilgisi(d.copy(yeniSurum = s, kontaklar = listOf(kopuk.copy(bagli = true))), null))
        assertEquals(Uyari.WIFI, uyariBilgisi(d.copy(yeniSurum = s, wifiAcik = true), null)!!.third)
    }
}
