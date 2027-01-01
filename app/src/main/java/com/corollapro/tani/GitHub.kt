package com.corollapro.tani

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

data class Jeton(val erisim: String, val yenileme: String?, val bitisMs: Long)

interface JetonDeposu {
    fun oku(): Jeton?
    fun yaz(j: Jeton?)
}

class BaglantiGerekli : IOException("GitHub baglantisi yenilenmeli")

/** GitHub'a kodla giris, jeton yenileme ve dosya gonderme. Android'e bagli degildir. */
class GitHub(
    private val istemci: String,
    private val depo: String,
    private val jetonlar: JetonDeposu,
    private val site: String = "https://github.com",
    private val api: String = "https://api.github.com",
    private val simdi: () -> Long = System::currentTimeMillis,
) {
    data class Kod(val kullanici: String, val cihaz: String, val adres: String, val aralikSn: Int, val omurSn: Int)
    sealed interface Yanit {
        data object Bekle : Yanit
        data class Yavasla(val aralikSn: Int) : Yanit
        data object Tamam : Yanit
        data class Hata(val neden: String) : Yanit
    }

    val bagli get() = jetonlar.oku() != null

    fun kodIste(): Kod {
        val (d, j) = form("$site/login/device/code", "client_id" to istemci)
        if (d != 200 || !j.has("user_code")) throw IOException("Kod alinamadi: $d ${j.optString("error")}")
        return Kod(j.getString("user_code"), j.getString("device_code"), j.getString("verification_uri"), j.optInt("interval", 5), j.optInt("expires_in", 900))
    }

    fun sor(k: Kod): Yanit {
        val (_, j) = form(
            "$site/login/oauth/access_token", "client_id" to istemci, "device_code" to k.cihaz,
            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
        )
        if (j.has("access_token")) {
            jetonlar.yaz(jeton(j)); return Yanit.Tamam
        }
        return when (val e = j.optString("error")) {
            "authorization_pending" -> Yanit.Bekle
            "slow_down" -> Yanit.Yavasla(j.optInt("interval", k.aralikSn + 5))
            else -> Yanit.Hata(e.ifEmpty { "bilinmiyor" })
        }
    }

    private fun jeton(j: JSONObject): Jeton {
        val sure = j.optLong("expires_in", 0)
        return Jeton(j.getString("access_token"), j.optString("refresh_token").ifEmpty { null }, if (sure == 0L) Long.MAX_VALUE else simdi() + sure * 1000)
    }

    @Synchronized
    private fun gecerliJeton(zorla: Boolean = false): String {
        val j = jetonlar.oku() ?: throw BaglantiGerekli()
        if (!zorla && j.bitisMs - simdi() > 10 * 60_000) return j.erisim
        val y = j.yenileme ?: run { jetonlar.yaz(null); throw BaglantiGerekli() }
        val (d, r) = form("$site/login/oauth/access_token", "client_id" to istemci, "grant_type" to "refresh_token", "refresh_token" to y)
        if (r.has("access_token")) return jeton(r).also { jetonlar.yaz(it) }.erisim
        if (r.has("error")) { jetonlar.yaz(null); throw BaglantiGerekli() }
        throw IOException("Jeton yenilenemedi: $d")
    }

    /** Dosyayi depoya ekler. Ayni adla daha once gittiyse basarili sayar. */
    fun gonder(yol: String, icerik: ByteArray, mesaj: String, uzerineYaz: Boolean = false) {
        var (d, govde) = koy(yol, icerik, mesaj, if (uzerineYaz) sha(yol) else null, gecerliJeton())
        if (d == 401) {
            val t = gecerliJeton(true)
            koy(yol, icerik, mesaj, if (uzerineYaz) sha(yol) else null, t).let { d = it.first; govde = it.second }
        }
        if (d in 200..201 || (d == 422 && !uzerineYaz)) return
        if (d == 401) { jetonlar.yaz(null); throw BaglantiGerekli() }
        throw IOException("Gonderilemedi: $d ${govde.take(120)}")
    }

    private fun sha(yol: String): String? {
        val c = ac("$api/repos/$depo/contents/$yol", "GET", gecerliJeton())
        return if (c.responseCode == 200) JSONObject(c.inputStream.bufferedReader().readText()).optString("sha").ifEmpty { null } else null
    }

    private fun koy(yol: String, icerik: ByteArray, mesaj: String, sha: String?, t: String): Pair<Int, String> {
        val c = ac("$api/repos/$depo/contents/$yol", "PUT", t)
        val g = JSONObject().put("message", mesaj).put("content", Base64.getEncoder().encodeToString(icerik))
        if (sha != null) g.put("sha", sha)
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(g.toString().toByteArray()) }
        return c.responseCode to metin(c)
    }

    private fun ac(adres: String, yontem: String, t: String) = (URL(adres).openConnection() as HttpURLConnection).apply {
        requestMethod = yontem
        connectTimeout = 15_000; readTimeout = 60_000
        setRequestProperty("Authorization", "Bearer $t")
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "corolla-tani")
    }

    private fun form(adres: String, vararg p: Pair<String, String>): Pair<Int, JSONObject> {
        val c = URL(adres).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "corolla-tani")
        c.outputStream.use { o -> o.write(p.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }.toByteArray()) }
        val d = c.responseCode
        val m = metin(c)
        return d to (runCatching { JSONObject(m) }.getOrNull() ?: throw IOException("Beklenmeyen yanit: $d"))
    }

    private fun metin(c: HttpURLConnection) = (if (c.responseCode >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.readText().orEmpty()
}
