package com.corollapro.tani

import org.json.JSONArray
import org.json.JSONObject

/** Tek bir kontagin ozeti. Sureler kontagin basindan itibaren saniyedir. */
data class Kontak(
    val no: String,
    val duvarMs: Long,
    val basMs: Long,
    val neden: String,
    var iphoneAgi: Boolean? = null,
    var telefonSn: Double? = null,
    var zlinkSn: Double? = null,
    var carplaySn: Double? = null,
    var kopma: Int = 0,
    var bagli: Boolean = false,
    var kaynak: String = "",
    var sonMs: Long = basMs,
) {
    fun sn(simdiMs: Long) = Math.round((simdiMs - basMs) / 100.0) / 10.0

    val sonuc: String
        get() = when {
            carplaySn != null && kopma == 0 -> "baglandi"
            carplaySn != null -> "koptu"
            zlinkSn != null -> "bilinmiyor"
            else -> "acilmadi"
        }

    fun json(): JSONObject = JSONObject()
        .put("no", no).put("duvar", duvarMs).put("bas", basMs).put("neden", neden)
        .put("iphoneAgi", iphoneAgi ?: JSONObject.NULL)
        .put("telefonSn", telefonSn ?: JSONObject.NULL)
        .put("zlinkSn", zlinkSn ?: JSONObject.NULL)
        .put("carplaySn", carplaySn ?: JSONObject.NULL)
        .put("kopma", kopma).put("bagli", bagli).put("kaynak", kaynak).put("son", sonMs)
        .put("sonuc", sonuc)

    companion object {
        private fun JSONObject.sayi(k: String) = if (isNull(k)) null else getDouble(k)
        fun oku(j: JSONObject) = Kontak(
            j.getString("no"), j.getLong("duvar"), j.getLong("bas"), j.getString("neden"),
            if (j.isNull("iphoneAgi")) null else j.getBoolean("iphoneAgi"),
            j.sayi("telefonSn"), j.sayi("zlinkSn"), j.sayi("carplaySn"),
            j.optInt("kopma"), j.optBoolean("bagli"), j.optString("kaynak"), j.optLong("son"),
        )
    }
}

/** Son gorulen nabiz. Kontak degisimini root olmadan buradan anlariz. */
data class Nabiz(val acilisSayisi: Int, val gecenMs: Long, val ayiktaMs: Long)

/** Android'e bagli olmayan karar mantigi; birim testleri burayi sinar. */
class KontakDefteri(gecmis: List<Kontak> = emptyList(), private val sinir: Int = 60) {
    private val liste = gecmis.toMutableList()
    /** Kopya doner; ekran ancak farkli bir nesne gorurse yenilenir. */
    val hepsi: List<Kontak> get() = liste.map { it.copy() }
    val simdiki: Kontak? get() = liste.lastOrNull()

    fun yeniKontakMi(onceki: Nabiz?, simdi: Nabiz): String? = when {
        onceki == null -> "ilk_calisma"
        simdi.acilisSayisi != onceki.acilisSayisi || simdi.gecenMs < onceki.gecenMs -> "cihaz_acildi"
        uyku(simdi) - uyku(onceki) >= 30_000 -> "uykudan_uyandi"
        else -> null
    }

    private fun uyku(n: Nabiz) = n.gecenMs - n.ayiktaMs

    fun basla(no: String, duvarMs: Long, basMs: Long, neden: String): Kontak {
        val k = Kontak(no, duvarMs, basMs, neden)
        liste.add(k)
        while (liste.size > sinir) liste.removeAt(0)
        return k
    }

    /** Ilk 90 saniyede bir kez bile iPhone agina bagli gorulduyse o kontak "agda" sayilir. */
    fun ag(iphone: Boolean, ms: Long) = simdiki?.let {
        if (it.iphoneAgi != true && ms - it.basMs <= 90_000) it.iphoneAgi = iphone
        it.sonMs = ms
    }

    fun telefon(ms: Long) = simdiki?.let { if (it.telefonSn == null) it.telefonSn = it.sn(ms); it.sonMs = ms }
    fun zlinkOnde(ms: Long) = simdiki?.let { if (it.zlinkSn == null) it.zlinkSn = it.sn(ms); it.sonMs = ms }

    fun carplay(bagli: Boolean, ms: Long, kaynak: String) = simdiki?.let {
        if (bagli && !it.bagli) {
            if (it.carplaySn == null) it.carplaySn = it.sn(ms)
            it.bagli = true
            it.kaynak = kaynak
        } else if (!bagli && it.bagli) {
            it.bagli = false
            it.kopma++
        }
        it.sonMs = ms
    }

    /** Testte sayilan kontaklar: ag durumu belli ve en az bir dakika surmus olanlar. */
    fun sayac(iphoneAgi: Boolean) = liste.count { it.iphoneAgi == iphoneAgi && it.sonMs - it.basMs >= 60_000 }

    fun yaz(): String = JSONArray(liste.map { it.json() }).toString()

    companion object {
        fun oku(s: String?): KontakDefteri = try {
            val a = JSONArray(s ?: "[]")
            KontakDefteri((0 until a.length()).map { Kontak.oku(a.getJSONObject(it)) })
        } catch (_: Exception) {
            KontakDefteri()
        }

        /** ZLink yayinindaki durum metnini yorumlar. Bilinmeyen metin icin null doner. */
        fun zlinkDurumu(degerler: Collection<String>): Boolean? {
            val d = degerler.map { it.trim().uppercase() }
            return when {
                d.any { it == "DISCONNECT" || it == "DISCONNECTED" || it == "EXITED" } -> false
                d.any { it == "CONNECTED" } -> true
                else -> null
            }
        }
    }
}
