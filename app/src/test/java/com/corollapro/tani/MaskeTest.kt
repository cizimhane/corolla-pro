package com.corollapro.tani

import org.junit.Assert.*
import org.junit.Test

class MaskeTest {
    @Test fun `cihaz kimligi anahtari gizlenir`() = org.junit.Assert.assertTrue(Maske.hassasAnahtar("persist.zj.mfi.id"))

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
        yok("zlink Got AP name:AB, passwd:abc123def456, ap_band:1", "abc123def456")
        yok("send_hfp_connect_status connect(1) addr(A1B2C3D4E5F6) name(Ahmet iPhone)", "A1B2C3D4E5F6")
        yok("send_hfp_connect_status connect(1) addr(A1B2C3D4E5F6) name(Ahmet iPhone)", "Ahmet")
        yok("hfp_connect addr(A1B2:C3:D4E5F6): time(3)", "D4E5F6")
        yok("setCurConnectedHfpRemoteName (Ahmet)", "Ahmet")
        yok("send_pair_name cur carplay switch(ZLINK5 OR lt socket). so skip (SAAhmet)", "Ahmet")
        yok("send_pair_addr so skip (JHA1B2C3D4E5F6)", "A1B2C3D4E5F6")
        yok("t ghu_abcdEFGH12345678", "ghu_")
    }

    @Test fun `teknik bilgi bozulmaz`() {
        val p = "01-01 17:14:31.089 22459 23775 D btopt : surec 12801 12817 zaman 1798812690161"
        assertEquals(p, Maske.metin(p))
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
