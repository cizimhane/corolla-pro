package com.corollapro.tani

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class YakitTuru(val ad: String) { LPG("LPG"), BENZIN("Benzin") }

/** Bir dolum. [km] arac sayacidir; [tam] depo agzina kadar doldurulduysa dogrudur. */
data class Dolum(val ms: Long, val tur: YakitTuru, val litre: Double, val tutar: Double, val km: Double, val tam: Boolean) {
    fun json(): JSONObject = JSONObject().put("z", ms).put("t", tur.name).put("l", litre).put("u", tutar).put("k", km).put("d", tam)
    companion object { fun oku(j: JSONObject) = Dolum(j.getLong("z"), YakitTuru.valueOf(j.getString("t")), j.getDouble("l"), j.getDouble("u"), j.getDouble("k"), j.getBoolean("d")) }
}

/** Yalnizca iki tam dolum arasi hesaplanir; yetersiz veride null doner, tahmin uydurulmaz. */
object YakitHesabi {
    data class Ozet(val lt100: Double?, val kmBasi: Double?, val litreFiyati: Double?, val sonTamdanBeri: Double?, val menzil: Double?)

    fun ozet(hepsi: List<Dolum>, tur: YakitTuru, simdiKm: Double, depo: Double?): Ozet {
        val l = hepsi.filter { it.tur == tur }.sortedBy { it.km }
        val tamlar = l.filter { it.tam }
        var lt100: Double? = null
        var kmBasi: Double? = null
        if (tamlar.size >= 2) {
            // Son bes tam dolumluk pencere: eski surus aliskanligi ortalamayi kilitlemez.
            val ilk = tamlar[maxOf(0, tamlar.size - 6)]; val son = tamlar.last()
            val km = son.km - ilk.km
            val ara = l.filter { it.km > ilk.km && it.km <= son.km }
            if (km >= 50) { lt100 = ara.sumOf { it.litre } / km * 100; val t = ara.sumOf { it.tutar }; if (t > 0) kmBasi = t / km }
        }
        val beri = tamlar.lastOrNull()?.let { simdiKm - it.km }?.takeIf { it >= 0 }
        val menzil = if (lt100 != null && lt100 > 0 && depo != null && beri != null) maxOf(0.0, depo / lt100 * 100 - beri) else null
        return Ozet(lt100, kmBasi, l.lastOrNull { it.tutar > 0 && it.litre > 0 }?.let { it.tutar / it.litre }, beri, menzil)
    }
}

object Yakit {
    data class Hal(val dolumlar: List<Dolum> = emptyList(), val lpgDepo: Double? = null)

    val hal = MutableStateFlow(Hal())
    private var yuklendi = false
    private fun p(c: Context) = c.getSharedPreferences("yakit", Context.MODE_PRIVATE)

    fun yukle(c: Context) {
        if (yuklendi) return
        yuklendi = true
        val l = runCatching { val a = JSONArray(p(c).getString("dolum", "[]")); (0 until a.length()).map { Dolum.oku(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        hal.value = Hal(l, p(c).getFloat("depo", 0f).toDouble().takeIf { it > 0 })
    }

    private fun sakla(c: Context, l: List<Dolum>) { hal.value = hal.value.copy(dolumlar = l); p(c).edit().putString("dolum", JSONArray(l.map { it.json() }).toString()).apply() }
    fun ekle(c: Context, d: Dolum) { yukle(c); sakla(c, (hal.value.dolumlar + d).sortedBy { it.ms }.takeLast(500)) }
    fun sil(c: Context, d: Dolum) = sakla(c, hal.value.dolumlar - d)
    fun depoAyarla(c: Context, l: Double) { hal.value = hal.value.copy(lpgDepo = l.takeIf { it > 0 }); p(c).edit().putFloat("depo", l.toFloat()).apply() }
}

/** Duzenli bakimlar. Aralik surucunun degistirebilecegi bir baslangic degeridir; servis kitapcigi esastir. */
enum class BakimTuru(val ad: String, val aralikKm: Int?, val aralikAy: Int) {
    YAG("Motor yağı ve filtresi", 15_000, 12), LPG("LPG bakımı ve filtresi", 15_000, 12), MUAYENE("Araç muayenesi", null, 24), SIGORTA("Trafik sigortası", null, 12), LASTIK("Lastik yer değişimi", 10_000, 12),
}

data class BakimHali(val tur: BakimTuru, val sonMs: Long?, val sonKm: Double?, val aralikKm: Int?, val aralikAy: Int) {
    /** Kalan km ve gun; hic girilmemisse ikisi de null. */
    fun kalanKm(simdiKm: Double) = if (sonKm != null && aralikKm != null) sonKm + aralikKm - simdiKm else null
    fun kalanGun(simdi: Long): Long? = sonMs?.let { s -> java.util.Calendar.getInstance().run { timeInMillis = s; add(java.util.Calendar.MONTH, aralikAy); Math.floorDiv(timeInMillis - simdi, 86_400_000L) } }
    fun yaklasti(simdiKm: Double, simdi: Long) = (kalanKm(simdiKm)?.let { it < 500 } ?: false) || (kalanGun(simdi)?.let { it < 15 } ?: false)
}

object Servis {
    val hal = MutableStateFlow<List<BakimHali>>(emptyList())
    private fun p(c: Context) = c.getSharedPreferences("servis", Context.MODE_PRIVATE)
    fun yukle(c: Context) {
        hal.value = BakimTuru.entries.map { t ->
            BakimHali(t, p(c).getLong("${t.name}.ms", 0).takeIf { it > 0 }, p(c).getFloat("${t.name}.km", -1f).toDouble().takeIf { it >= 0 && t.aralikKm != null }, t.aralikKm?.let { p(c).getInt("${t.name}.akm", it) }, p(c).getInt("${t.name}.aay", t.aralikAy))
        }
    }
    fun yapildi(c: Context, t: BakimTuru, ms: Long, km: Double) { p(c).edit().putLong("${t.name}.ms", ms).putFloat("${t.name}.km", km.toFloat()).apply(); yukle(c) }
    fun aralik(c: Context, t: BakimTuru, km: Int?, ay: Int) { p(c).edit().apply { if (km != null) putInt("${t.name}.akm", km) }.putInt("${t.name}.aay", ay).apply(); yukle(c) }
}
