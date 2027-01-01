package com.corollapro.tani

import android.content.Context
import org.json.JSONObject

/** Bir CarPlay baglantisinin olculen degerleri. Olculemeyen deger bos kalir, uydurulmaz. */
data class SurusOzeti(val dakika: Int, val sesMs: Int?, val gecKare: Int, val enGecMs: Int, val agOrtMs: Int?, val agEnCokMs: Int?, val takilma: Int? = null) {
    fun yaz(): String = JSONObject().put("dk", dakika).put("ses", sesMs ?: -1).put("gec", gecKare).put("enGec", enGecMs).put("ag", agOrtMs ?: -1).put("agEnCok", agEnCokMs ?: -1).put("takilma", takilma ?: -1).toString()

    companion object {
        fun oku(s: String?): SurusOzeti? = runCatching {
            val j = JSONObject(s!!)
            fun v(k: String) = j.getInt(k).takeIf { it >= 0 }
            SurusOzeti(j.getInt("dk"), v("ses"), j.getInt("gec"), j.getInt("enGec"), v("ag"), v("agEnCok"), if (j.has("takilma")) v("takilma") else null)
        }.getOrNull()
    }
}

/** ZLink'in kendi kaydindaki en uzun ses gecikmesi, gec kare ve Wi-Fi gecikmesi satirlarini toplar. */
class SurusSayaci {
    private var bas = -1L
    private var ses: Int? = null
    private var gec = 0
    private var enGec = 0
    private var ag: Pair<Int, Int>? = null
    private var takilma: Int? = null

    private var sonSes: Pair<Long, Int>? = null

    /** ZLink ses kanalini baglandi haberinden biraz once actigi icin son on bes saniyenin degeri de sayilir. */
    @Synchronized fun basla(ms: Long) { bas = ms; ses = sonSes?.takeIf { ms - it.first < 15_000 }?.second; gec = 0; enGec = 0; ag = null; takilma = null }

    @Synchronized fun satir(s: String, ms: Long) {
        sesGecikmesi.find(s)?.let { val v = it.groupValues[1].toInt() * 10 / 441; sonSes = ms to v; if (bas >= 0) ses = maxOf(ses ?: 0, v); return }
        if (bas < 0) return
        gecKare.find(s)?.let { gec++; enGec = maxOf(enGec, it.groupValues[1].toInt()); return }
        takilan.find(s)?.let { takilma = it.groupValues[1].toInt(); return }
        agGecikmesi.find(s)?.let { ag = it.groupValues[3].toInt() to it.groupValues[2].toInt() }
    }

    /** Kopmadan birkac saniye sonra cagrilir; ZLink ag ozetini kopunca yazar. */
    @Synchronized fun bitir(ms: Long): SurusOzeti? {
        val o = ozet(ms)
        bas = -1
        return o
    }

    @Synchronized fun ozet(ms: Long): SurusOzeti? = if (bas < 0) null else SurusOzeti(((ms - bas) / 60_000).toInt(), ses, gec, enGec, ag?.first, ag?.second, takilma)

    companion object {
        private val gecKare = Regex("""Late frame \((\d+) ms""")
        private val takilan = Regex("""\((\d+)% glitchy\)""")
        private val sesGecikmesi = Regex("""Audio Latency Offset (\d+)""")
        private val agGecikmesi = Regex("""Time Sync:\s*(\d+)/(\d+)/(\d+) ms min/max/avg RTT""")
    }
}

/** CarPlay acikken uygulamanin arka plan isini en aza indirir. */
object Oncelik {
    private fun p(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
    fun acik(c: Context) = p(c).getBoolean("oncelik", true)
    fun ayarla(c: Context, v: Boolean) = p(c).edit().putBoolean("oncelik", v).apply()
    /** Simdi CarPlay one geciyor mu? */
    fun simdi(c: Context) = Durum.akis.value.bagli && acik(c)
}
