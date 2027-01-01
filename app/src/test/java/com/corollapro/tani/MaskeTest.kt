package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class MaskeTest {
    private fun yok(girdi: String, gizli: String) = Maske.metin(girdi).let { assertFalse("$it", it.contains(gizli)) }

    @Test fun `kisisel bilgiler gizlenir`() {
        yok("bssid aa:bb:cc:dd:ee:0f bagli", "aa:bb:cc:dd:ee:0f")
        yok("SSID: \"Ahmet iPhone\", hizi 5", "Ahmet")
        yok("ssid=EvAgi, x", "EvAgi")
        yok("arayan +90 532 123 45 67 numara", "532")
        yok("arayan 05321234567", "05321234567")
        yok("posta a.b@ornek.com", "ornek")
        yok("passphrase=\"gizli123\"", "gizli123")
        yok("konum 41.012345, 28.976543", "41.01")
        yok("t ghu_abcdEFGH12345678", "ghu_")
    }

    @Test fun `teknik bilgi bozulmaz`() {
        val s = "01-01 18:24:05.123  1234  5678 I ZLink: link_mode 3 baglanti 172.20.10.2 sure 18400"
        assertEquals(s, Maske.metin(s))
        assertEquals("surum 6.1.06 yazilim TS10.2.1_20250422.183847", Maske.metin("surum 6.1.06 yazilim TS10.2.1_20250422.183847"))
    }

    @Test fun `cihaz adi tasiyan alanlar taninir`() {
        listOf("phoneName", "callNumber", "btMac", "deviceName", "contact", "ssid").forEach { assertTrue(it, Maske.ekGizli(it)) }
        listOf("phoneMode", "status", "command", "packageName", "className", "page", "feature").forEach { assertFalse(it, Maske.ekGizli(it)) }
    }

    @Test fun `ayni cihaz ayni izi verir`() {
        assertEquals(Maske.metin("AA:BB:CC:DD:EE:0F"), Maske.metin("aa:bb:cc:dd:ee:0f"))
    }
}
