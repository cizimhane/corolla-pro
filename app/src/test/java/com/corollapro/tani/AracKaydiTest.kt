package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

/** 2 Ocak 2027 surus kaydinda gorulen hatalarin bir daha olusmamasi icin. */
class AracKaydiTest {
    private val benim = EsliTelefon("001122AABBCC", "iPhone"); private val diger = EsliTelefon("001122AABBDD", "Eski")

    @Test fun `eksik gelen liste kayitli telefonu silmez`() {
        assertEquals(listOf(benim, diger), Gecis.birlestir(listOf(benim), listOf(diger)))
        assertEquals(listOf(benim, diger), Gecis.birlestir(listOf(benim, diger), emptyList()))
        assertEquals("ad gelmediyse eskisi kalir", listOf(benim), Gecis.birlestir(listOf(benim), listOf(benim.copy(ad = "Telefon"))))
        assertEquals("son baglanan hep once", benim, Gecis.sira(listOf(diger, benim), "001122AABBCC", diger.adres) { it }.first())
    }

    @Test fun `servisten once kurulan CarPlay kayittan taninir`() {
        fun z(s: String) = "01-02 11:57:05.124 32274 32312 I zj      : AppEventsBroadcastSender: #Intent;action=com.zjinnova.zlink;$s;end"
        assertEquals(true, SistemKaydi.carplayDurumu(z("S.phoneMode=carplay_wireless;S.status=CONNECTED")))
        assertEquals(false, SistemKaydi.carplayDurumu(z("S.phoneMode=carplay_wireless;S.status=DISCONNECT")))
        assertNull("yansitma CarPlay sayilmaz", SistemKaydi.carplayDurumu(z("S.phoneMode=airplay_wireless;S.status=CONNECTED")))
        assertNull(SistemKaydi.carplayDurumu(z("S.status=MAIN_PAGE_SHOW")))
        assertEquals(false, SistemKaydi.carplayDurumu("01-01 21:31:28.802 1 1 D btopt   : ---zlink6 online 2026-07-16-14-51-36, current running time"))
    }

    @Test fun `geri viteste Android sesi`() {
        assertEquals(10, Ses.androidHedefi(14, 0, true)); assertEquals(10, Ses.androidHedefi(14, 3, false))
        assertNull("yeterince aciksa dokunulmaz", Ses.androidHedefi(14, 14, false)); assertNull("surucu kapatmissa acilmaz", Ses.androidHedefi(0, 0, true))
    }

    @Test fun `gps durumu acikca yazilir`() {
        assertEquals("GPS açılıyor", uyduYazisi(Yol.Hal())); assertTrue(uyduYazisi(Yol.Hal(uydu = 0)).startsWith("Uydu görünmüyor")); assertEquals("5 uydu görünüyor, konum aranıyor", uyduYazisi(Yol.Hal(uydu = 5)))
    }
}
