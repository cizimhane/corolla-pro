package com.corollapro.tani

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Bir yolculugun sayilari. Konum saklanmaz; yalnizca mesafe ve sureler tutulur. */
data class Yolculuk(val basMs: Long = 0, val sonMs: Long = 0, val metre: Double = 0.0, val hareketSn: Double = 0.0, val durmaSn: Double = 0.0, val enHizli: Double = 0.0) {
    val km get() = metre / 1000
    /** Yalnizca hareket halindeki sureye gore ortalama. */
    val ortalama get() = if (hareketSn < 1) 0.0 else metre / hareketSn * 3.6

    operator fun plus(y: Yolculuk) = Yolculuk(
        if (basMs == 0L) y.basMs else if (y.basMs == 0L) basMs else minOf(basMs, y.basMs), maxOf(sonMs, y.sonMs), metre + y.metre, hareketSn + y.hareketSn, durmaSn + y.durmaSn, maxOf(enHizli, y.enHizli),
    )

    fun json(): JSONObject = JSONObject().put("b", basMs).put("s", sonMs).put("m", Math.round(metre)).put("h", Math.round(hareketSn)).put("d", Math.round(durmaSn)).put("e", Math.round(enHizli))

    companion object {
        fun oku(j: JSONObject) = Yolculuk(j.getLong("b"), j.getLong("s"), j.getDouble("m"), j.getDouble("h"), j.getDouble("d"), j.getDouble("e"))
    }
}

/** GPS orneklerinden mesafe ve sure cikarir. Android'e bagli degildir; birim testleri burayi sinar. */
class YolSayaci(bas: Yolculuk = Yolculuk()) {
    var yol = bas; private set
    private var sonMs = -1L
    private var sonHiz = 0.0
    private var sonEnlem = 0.0
    private var sonBoylam = 0.0

    /** [hiz] m/sn. [dogruluk] metre. [gecenMs] cihazin ac kapa etkilemeyen saati, [duvarMs] takvim saati. Eklenen metreyi doner. */
    fun ornek(gecenMs: Long, duvarMs: Long, hiz: Double, dogruluk: Double, enlem: Double, boylam: Double): Double {
        if (dogruluk > 40 || hiz > 84 || hiz < 0) return 0.0
        // Park halinde GPS bir iki km/sa oynar; yuruyus hizinin alti durma sayilir.
        val v = if (hiz < .8) 0.0 else hiz
        val dt = if (sonMs < 0) 0.0 else (gecenMs - sonMs) / 1000.0
        var eklenen = 0.0
        if (dt > 0) {
            val suren = dt <= 5
            // Tunel gibi bosluklarda iki nokta arasi alinir; daha uzun kopuklukta hicbir sey uydurulmaz.
            if (suren) eklenen = (v + sonHiz) / 2 * dt
            else if (dt <= 300) uzaklik(sonEnlem, sonBoylam, enlem, boylam).let { m -> if (m > 50 && m / dt < 60) eklenen = m }
            val hareket = eklenen > 0 && (v > 0 || sonHiz > 0 || !suren)
            val duvar = duvarMs
            // Yolculuk ancak arac gercekten yurudugunde baslar.
            if (yol.metre > 0 || v > 1.4) yol = yol.copy(
                basMs = if (yol.basMs == 0L) duvar else yol.basMs, sonMs = if (hareket) duvar else yol.sonMs, metre = yol.metre + eklenen,
                hareketSn = yol.hareketSn + if (hareket) dt else 0.0, durmaSn = yol.durmaSn + if (!hareket && dt <= 300) dt else 0.0, enHizli = maxOf(yol.enHizli, v * 3.6),
            ) else eklenen = 0.0
        }
        sonMs = gecenMs; sonHiz = v; sonEnlem = enlem; sonBoylam = boylam
        return eklenen
    }

    fun yeni() { yol = Yolculuk(); sonMs = -1; sonHiz = 0.0 }

    private fun uzaklik(a: Double, b: Double, c: Double, d: Double): Double {
        val f = Math.toRadians(c - a); val g = Math.toRadians(d - b)
        val h = sin(f / 2).let { it * it } + cos(Math.toRadians(a)) * cos(Math.toRadians(c)) * sin(g / 2).let { it * it }
        return 2 * 6_371_000 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}

/** Yolculuk defteri ve canli GPS hizi. Butun veri cihazda kalir. */
object Yol {
    data class Hal(
        val izin: Boolean = true, val acik: Boolean = true,
        /** km/sa; null ise guvenilir GPS hizi yok. */
        val hiz: Int? = null, val rakim: Int? = null, val yon: Int? = null, val ornekMs: Long = -1,
        /** Gorunen ve konum icin kullanilan uydu sayisi; GPS henuz yanit vermediyse null. */
        val uydu: Int? = null, val kullanilan: Int = 0, val konumKapali: Boolean = false,
        val simdiki: Yolculuk = Yolculuk(), val gecmis: List<Yolculuk> = emptyList(), val sayacKm: Double = 0.0,
    )

    val hal = MutableStateFlow(Hal())
    private val sayac = YolSayaci()
    private var is_: Handler? = null
    private var dinleyici: LocationListener? = null
    private var sonKayit = 0L
    private var yuklendi = false
    private var eksik = 0.0
    private var uyduDinleyici: GnssStatus.Callback? = null
    private var basMs = -1L
    private var ilkKonumMs = -1L
    private var sonIz = 0L
    private var yardimMs = -1L
    private var onceki: Location? = null
    private var guc = 0

    private fun p(c: Context) = c.getSharedPreferences("yol", Context.MODE_PRIVATE)
    fun acik(c: Context) = p(c).getBoolean("acik", true)
    fun ayarla(c: Context, v: Boolean) { p(c).edit().putBoolean("acik", v).apply(); hal.value = hal.value.copy(acik = v); if (v) basla(c) else dur(c) }

    @Synchronized
    fun yukle(c: Context) {
        if (yuklendi) return
        yuklendi = true
        val l = runCatching { val a = JSONArray(p(c).getString("gecmis", "[]")); (0 until a.length()).map { Yolculuk.oku(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        // Kontak kapaninca surec aniden durur; yarim kalan yolculuk burada deftere gecer.
        val yarim = runCatching { Yolculuk.oku(JSONObject(p(c).getString("simdiki", null)!!)) }.getOrNull()
        hal.value = hal.value.copy(acik = acik(c), gecmis = l, sayacKm = Double.fromBits(p(c).getLong("sayac", 0L)), simdiki = Yolculuk())
        if (yarim != null) ekle(c, yarim)
    }

    private fun ekle(c: Context, y: Yolculuk) {
        val once = hal.value.gecmis
        // Kisa bir duraktan sonra suren yolculuk bolunmez.
        val l = when {
            y.metre < 200 -> once
            once.isNotEmpty() && y.basMs - once.last().sonMs in 0..600_000 -> once.dropLast(1) + (once.last() + y)
            else -> once + y
        }.takeLast(400)
        hal.value = hal.value.copy(gecmis = l, simdiki = Yolculuk())
        p(c).edit().putString("gecmis", JSONArray(l.map { it.json() }).toString()).remove("simdiki").apply()
    }

    /** Yeni kontakta bir onceki yolculuk kapanir. */
    @Synchronized
    fun yeniKontak(c: Context) { yukle(c); ekle(c, sayac.yol); sayac.yeni() }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun basla(c: Context) {
        yukle(c)
        val izin = Izinler.konum(c)
        hal.value = hal.value.copy(izin = izin)
        if (!izin || !acik(c) || dinleyici != null) return
        val y = c.getSystemService(LocationManager::class.java)
        runCatching {
            if (LocationManager.GPS_PROVIDER !in y.allProviders) return
            val h = is_ ?: Handler(HandlerThread("gps").apply { start() }.looper).also { is_ = it }
            val d = object : LocationListener {
                override fun onLocationChanged(k: Location) = geldi(c.applicationContext, k)
                override fun onProviderDisabled(s: String) { hal.value = hal.value.copy(hiz = null, konumKapali = true) }
                override fun onProviderEnabled(s: String) { hal.value = hal.value.copy(konumKapali = false) }
                @Deprecated("") override fun onStatusChanged(s: String?, n: Int, b: android.os.Bundle?) = Unit
            }
            y.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, d, h.looper)
            dinleyici = d; basMs = SystemClock.elapsedRealtime(); ilkKonumMs = -1; sonIz = basMs
            val g = object : GnssStatus.Callback() {
                override fun onSatelliteStatusChanged(s: GnssStatus) {
                    val n = (0 until s.satelliteCount).count { s.getCn0DbHz(it) > 0f }
                    guc = (0 until s.satelliteCount).maxOfOrNull { s.getCn0DbHz(it) }?.toInt() ?: 0
                    val k = (0 until s.satelliteCount).count { s.usedInFix(it) }
                    if (n != hal.value.uydu || k != hal.value.kullanilan) hal.value = hal.value.copy(uydu = n, kullanilan = k)
                }
            }
            uyduDinleyici = g.takeIf { runCatching { y.registerGnssStatusCallback(it, h) }.getOrDefault(false) }
            hal.value = hal.value.copy(konumKapali = !y.isProviderEnabled(LocationManager.GPS_PROVIDER))
            Kayitci.olay("gps", "acik" to true)
        }.onFailure { Kayitci.olay("gps", "hata" to it.toString().take(120)) }
    }

    @Synchronized
    fun dur(c: Context) {
        dinleyici?.let { runCatching { c.getSystemService(LocationManager::class.java).removeUpdates(it) } }
        dinleyici = null
        uyduDinleyici?.let { runCatching { c.getSystemService(LocationManager::class.java).unregisterGnssStatusCallback(it) } }
        uyduDinleyici = null
        hal.value = hal.value.copy(hiz = null, uydu = null, kullanilan = 0)
    }

    /** Uydu durumu dakikada bir, konum bulununca bes dakikada bir kayda yazilir; konumun kendisi yazilmaz. */
    fun izle() {
        if (dinleyici == null) return
        val t = SystemClock.elapsedRealtime()
        if (t - sonIz < if (ilkKonumMs < 0) 60_000 else 300_000) return
        sonIz = t
        Kayitci.olay("gps", "uydu" to hal.value.uydu, "kullanilan" to hal.value.kullanilan, "enGucluDb" to guc, "konumVar" to (t - hal.value.ornekMs < 5_000 && hal.value.ornekMs > 0), "kapali" to hal.value.konumKapali)
    }

    /** Internet varken uydu bilgisi ve saat indirilir; sonraki acilista GPS cok daha cabuk konum bulur. */
    fun yardim(c: Context) {
        val t = SystemClock.elapsedRealtime()
        if (yardimMs >= 0 && t - yardimMs < 3_600_000 || !Izinler.konum(c)) return
        yardimMs = t
        val y = c.getSystemService(LocationManager::class.java)
        val l = listOf("force_time_injection", "force_psds_injection").map { k -> runCatching { y.sendExtraCommand(LocationManager.GPS_PROVIDER, k, null) }.getOrDefault(false) }
        Kayitci.olay("gps", "yardim" to l.toString())
    }

    @Synchronized
    private fun geldi(c: Context, k: Location) {
        val simdi = SystemClock.elapsedRealtime()
        if (!k.hasAccuracy()) return
        if (ilkKonumMs < 0) { ilkKonumMs = simdi; Kayitci.olay("gps", "ilkKonumSn" to (simdi - basMs) / 1000, "dogrulukM" to k.accuracy.toInt(), "hizVar" to k.hasSpeed()) }
        // Bazi yongalar hizi vermez; o zaman iki konum arasindan hesaplanir.
        val son = onceki; onceki = k
        if (!k.hasSpeed()) {
            val sn = son?.let { (k.elapsedRealtimeNanos - it.elapsedRealtimeNanos) / 1e9 } ?: return
            if (sn !in 0.5..5.0) return
            k.speed = (son.distanceTo(k) / sn).toFloat().let { if (it < 1f) 0f else it }
        }
        eksik += sayac.ornek(k.elapsedRealtimeNanos / 1_000_000, System.currentTimeMillis(), k.speed.toDouble(), k.accuracy.toDouble(), k.latitude, k.longitude)
        val guvenilir = k.accuracy <= 40
        val km = (k.speed * 3.6).let { if (it < 2.9) 0 else Math.round(it).toInt() }
        hal.value = hal.value.copy(
            hiz = if (guvenilir) km else null, rakim = if (k.hasAltitude() && guvenilir) Math.round(k.altitude).toInt() else hal.value.rakim,
            yon = if (k.hasBearing() && km > 8) Math.round(k.bearing) else hal.value.yon, ornekMs = simdi, simdiki = sayac.yol, sayacKm = hal.value.sayacKm + eksik / 1000,
        )
        eksik = 0.0
        if (simdi - sonKayit > 20_000) { sonKayit = simdi; p(c).edit().putString("simdiki", sayac.yol.json().toString()).putLong("sayac", hal.value.sayacKm.toBits()).apply() }
    }

    /** Gosterge paneliyle ayni olsun diye surucunun girdigi kilometre. */
    fun sayacAyarla(c: Context, km: Double) { hal.value = hal.value.copy(sayacKm = km); p(c).edit().putLong("sayac", km.toBits()).putBoolean("sayacGirildi", true).apply() }
    fun sayacGirildi(c: Context) = p(c).getBoolean("sayacGirildi", false)

    fun toplam(l: List<Yolculuk>, simdiki: Yolculuk, bas: Long): Yolculuk = (l + simdiki).filter { it.sonMs >= bas && it.metre > 0 }.fold(Yolculuk()) { a, b -> a + b }

    /** Gunun ya da ayin basi. */
    fun bas(simdi: Long, ay: Boolean): Long = Calendar.getInstance().run {
        timeInMillis = simdi; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (ay) set(Calendar.DAY_OF_MONTH, 1); timeInMillis
    }
}

internal fun sureYazisi(sn: Double): String { val dk = (sn / 60).toInt(); return if (dk < 60) "$dk dk" else "${dk / 60} sa ${dk % 60} dk" }
internal fun sayi(v: Double, basamak: Int = 1): String = String.format(Locale("tr"), "%,.${basamak}f", v)
internal fun yonAdi(derece: Int): String = listOf("Kuzey", "Kuzeydoğu", "Doğu", "Güneydoğu", "Güney", "Güneybatı", "Batı", "Kuzeybatı")[((derece + 22) % 360) / 45]
