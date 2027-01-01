package com.corollapro.tani

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Base64

class GitHubTest {
    private class Bellek(var j: Jeton? = null) : JetonDeposu { override fun oku() = j; override fun yaz(j: Jeton?) { this.j = j } }
    private val s = MockWebServer()
    private val bellek = Bellek()
    private var saat = 1_000_000L
    private lateinit var g: GitHub

    @Before fun ac() { s.start(); val u = s.url("").toString().trimEnd('/'); g = GitHub("istemci", "a/b", bellek, u, u) { saat } }
    @After fun kapat() = s.shutdown()
    private fun ver(kod: Int, govde: String) = s.enqueue(MockResponse().setResponseCode(kod).setBody(govde))

    @Test fun `kodla giris`() {
        ver(200, """{"device_code":"d","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","interval":5,"expires_in":900}""")
        val k = g.kodIste(); assertEquals("ABCD-1234", k.kullanici)
        ver(200, """{"error":"authorization_pending"}"""); assertEquals(GitHub.Yanit.Bekle, g.sor(k))
        ver(200, """{"error":"slow_down","interval":10}"""); assertEquals(GitHub.Yanit.Yavasla(10), g.sor(k))
        ver(200, """{"access_token":"ghu_1","refresh_token":"ghr_1","expires_in":28800}"""); assertEquals(GitHub.Yanit.Tamam, g.sor(k))
        assertEquals("ghr_1", bellek.j!!.yenileme)
        assertTrue(g.bagli)
    }

    @Test fun `dosya gonderir`() {
        bellek.j = Jeton("t", "y", Long.MAX_VALUE)
        ver(201, "{}"); g.gonder("kayitlar/x.gz", "veri".toByteArray(), "m")
        val r = s.takeRequest()
        assertEquals("PUT", r.method); assertEquals("/repos/a/b/contents/kayitlar/x.gz", r.path); assertEquals("Bearer t", r.getHeader("Authorization"))
        assertEquals("veri", String(Base64.getDecoder().decode(JSONObject(r.body.readUtf8()).getString("content"))))
    }

    @Test fun `var olan dosya hata sayilmaz, ozet uzerine yazilir`() {
        bellek.j = Jeton("t", "y", Long.MAX_VALUE)
        ver(422, "{}"); g.gonder("x", ByteArray(1), "m"); s.takeRequest()
        ver(200, """{"sha":"abc"}"""); ver(200, "{}"); g.gonder("ozet.json", ByteArray(1), "m", true)
        s.takeRequest(); assertEquals("abc", JSONObject(s.takeRequest().body.readUtf8()).getString("sha"))
    }

    @Test fun `suresi dolan jeton yenilenir`() {
        bellek.j = Jeton("eski", "y1", saat)
        ver(200, """{"access_token":"yeni","refresh_token":"y2","expires_in":28800}"""); ver(201, "{}")
        g.gonder("x", ByteArray(1), "m")
        assertEquals("y2", bellek.j!!.yenileme); s.takeRequest(); assertEquals("Bearer yeni", s.takeRequest().getHeader("Authorization"))
    }

    @Test fun `yenileme reddedilirse baglanti istenir, sunucu hatasinda jeton korunur`() {
        bellek.j = Jeton("eski", "y1", saat); ver(200, """{"error":"bad_refresh_token"}""")
        assertThrows(BaglantiGerekli::class.java) { g.gonder("x", ByteArray(1), "m") }; assertNull(bellek.j)
        bellek.j = Jeton("t", "y", Long.MAX_VALUE); ver(500, "{}")
        assertThrows(java.io.IOException::class.java) { g.gonder("x", ByteArray(1), "m") }; assertNotNull(bellek.j)
    }
}
