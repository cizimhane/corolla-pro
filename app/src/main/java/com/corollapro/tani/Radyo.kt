package com.corollapro.tani

import android.content.Context
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import com.corollapro.tani.RadyoKural.DINLENEN
import com.corollapro.tani.RadyoKural.DURUM
import com.corollapro.tani.RadyoKural.KANAL
import com.corollapro.tani.RadyoKural.KAYNAK
import com.corollapro.tani.RadyoKural.KAYNAK_ON
import com.corollapro.tani.RadyoKural.ODAK
import com.corollapro.tani.RadyoKural.RDS
import com.corollapro.tani.RadyoKural.RDS_METIN
import com.corollapro.tani.RadyoKural.TUS
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Istasyon(val frekans: Int, val ad: String?)

/**
 * Ekranin FM radyosu. Ses ana kartin denetleyicisinden gelir; bu sinif fabrika radyo uygulamasina
 * gerek kalmadan ayni TWUtil kanalini kullanir. Radyo, kullanici kapatana ya da baska bir ses
 * baslayana kadar hangi sayfa acik olursa olsun calar.
 */
object Radyo {
    data class Hal(
        val var_: Boolean = true, val acik: Boolean = false, val frekans: Int = 0, val ad: String? = null, val metin: String? = null,
        val araniyor: Boolean = false, val stereo: Boolean = false, val kayitli: List<Istasyon> = emptyList(),
    )

    val hal = MutableStateFlow(Hal())
    private var u: Any? = null
    private var uygulama: Context? = null
    private val is_ = Handler(Looper.getMainLooper())
    private var siradaki = 0L
    private var istendi = false
    private var geriAlma = 0
    private var acilisMs = 0L
    private var aramaOncesi = false
    private var kaybetti = false
    private var kesintiMs = -1L
    private val hafiza = sortedMapOf<Int, Istasyon>()
    private var oturum: MediaSession? = null
    private var tusMs = 0L

    /** Direksiyon tuslarini tanitma adimi: 0 kapali, 1 ileri bekleniyor, 2 geri bekleniyor, 3 bitti, -1 tus gelmedi. */
    val tanitma = MutableStateFlow(0)

    private fun p(c: Context) = c.getSharedPreferences("radyo", Context.MODE_PRIVATE)

    private val dinleyici = Handler(Looper.getMainLooper()) { m -> runCatching { geldi(m) }; true }

    private fun baglan(c: Context): Boolean {
        uygulama = c.applicationContext
        if (u != null) return true
        oku(c)
        return runCatching {
            val t = Class.forName("android.tw.john.TWUtil")
            val o = t.getConstructor(Int::class.javaPrimitiveType).newInstance(1)
            val r = t.getMethod("open", ShortArray::class.java).invoke(o, DINLENEN.map { it.toShort() }.toShortArray())
            check(r !is Int || r == 0) { "open $r" }
            t.getMethod("start").invoke(o)
            t.getMethod("addHandler", String::class.java, Handler::class.java).invoke(o, "CorollaProRadyo", dinleyici)
            u = o
            hal.value = hal.value.copy(var_ = true)
        }.onFailure { Kayitci.olay("radyo", "hata" to (it.cause ?: it).toString().take(160)); hal.value = hal.value.copy(var_ = false) }.isSuccess
    }

    /** Komutlar denetleyiciyi bogmamak icin aralikla gider. 1025,0 kayitli kanallari sildigi icin hic yollanmaz. */
    private fun yaz(vararg s: Int) {
        if (!RadyoKural.izinli(s)) return
        val simdi = SystemClock.uptimeMillis()
        siradaki = maxOf(simdi, siradaki + 60)
        is_.postAtTime({ u?.let { o -> runCatching { o.javaClass.getMethod("write", *Array(s.size) { Int::class.javaPrimitiveType }).invoke(o, *s.toTypedArray()) } } }, siradaki)
    }

    /** Sayfa acildiginda durumu sorar, sesi degistirmez. */
    fun tazele(c: Context) { if (baglan(c)) { yaz(ODAK, 255); yaz(DURUM, 255); yaz(RDS, 255) } }

    fun ac(c: Context) {
        if (!baglan(c)) return
        istendi = true; geriAlma = 0; kaybetti = false; kesintiMs = -1; acilisMs = SystemClock.elapsedRealtime()
        yaz(KAYNAK_ON, 192, 1); yaz(KAYNAK, 1); yaz(DURUM, 255)
        hal.value = hal.value.copy(acik = true)
        oturumAc(c.applicationContext)
        Kayitci.olay("radyo", "ac" to true)
    }

    fun kapat() {
        istendi = false; aramaOncesi = false; kesintiMs = -1; oturumKapat()
        if (u == null) return
        yaz(KAYNAK_ON, 192, 129)
        hal.value = hal.value.copy(acik = false, araniyor = false)
        Kayitci.olay("radyo", "ac" to false)
    }

    /** Arama ya da zil basladi; radyo caliyorduysa bitince donulur. */
    fun aramaBasladi() { is_.removeCallbacks(don); aramaOncesi = aramaOncesi || istendi }

    /** ZLink arama bitince bir an muzik kanalini acip kapattigi icin biraz beklenir. */
    fun aramaBitti() { if (aramaOncesi) { is_.removeCallbacks(don); is_.postDelayed(don, 2_500) } }

    private val don = Runnable {
        val c = uygulama
        if (aramaOncesi && c != null && !mesgul()) { aramaOncesi = false; Kayitci.olay("radyo_dondu", "neden" to "arama"); ac(c) }
        else if (Durum.akis.value.geriVites) aramaBitti()
        else if (!Durum.akis.value.arama) aramaOncesi = false
    }

    /** Geri viteste ana kart sesi kamera girisine alabilir; radyo caliyorsa kaynak yeniden secilir. */
    fun geride() {
        val c = uygulama ?: return
        if (!hal.value.acik || !Ses.acik(c)) return
        for (ms in listOf(400L, 1_500L)) is_.postDelayed({ if (Durum.akis.value.geriVites && !Durum.akis.value.arama && hal.value.acik) { yaz(KAYNAK_ON, 192, 1); yaz(KAYNAK, 1) } }, ms)
    }

    // --- Direksiyon tuslari ---
    fun tuslariTanit(c: Context) {
        if (!baglan(c)) return
        tanitma.value = 1
        is_.removeCallbacks(tanitmaSuresi); is_.postDelayed(tanitmaSuresi, 25_000)
    }

    private val tanitmaSuresi = Runnable { if (tanitma.value in 1..2) { Kayitci.olay("direksiyon", "tanitma" to "tus_gelmedi"); tanitma.value = -1 } }

    /** Direksiyon tuslari radyo calarken ana karttan 513 mesajiyla gelir: uzun basista ilk sayi 2'dir. */
    private fun tus(basis: Int, kod: Int) {
        val c = uygulama ?: return
        Kayitci.olay("direksiyon", "kod" to kod, "basis" to basis, "radyo" to hal.value.acik)
        // Ses tuslari (1, 2) tanitilamaz; yanlislikla basilirsa ses ayari bozulmasin.
        if (tanitma.value in 1..2) {
            if (kod <= 2 || basis !in 1..2) return
            val ileri = tanitma.value == 1
            if (!ileri && kod == p(c).getInt("tusIleri", RadyoKural.TUS_ILERI)) return
            p(c).edit().putInt(if (ileri) "tusIleri" else "tusGeri", kod).apply()
            tanitma.value = if (ileri) 2 else 3
            return
        }
        when (kod) {
            p(c).getInt("tusIleri", RadyoKural.TUS_ILERI) -> tusla(true, basis == 2)
            p(c).getInt("tusGeri", RadyoKural.TUS_GERI) -> tusla(false, basis == 2)
        }
    }

    /** Ayni basis hem ana karttan hem Android'den gelebilir; tek sayilir. Uzun basis frekans arar. */
    private fun tusla(ileri: Boolean, uzun: Boolean) {
        val c = uygulama ?: return
        val t = SystemClock.elapsedRealtime()
        if (!hal.value.acik || Durum.akis.value.arama || t - tusMs < 350) return
        tusMs = t
        if (uzun) ara(c, ileri) else kanalDegis(c, ileri)
    }

    /** Radyo calarken Android'in medya tuslari da radyoya gelsin; radyo susunca birakilir. */
    private fun oturumAc(c: Context) {
        if (oturum != null) return
        runCatching {
            oturum = MediaSession(c, "CorollaRadyo").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onSkipToNext() = tusla(true, false)
                    override fun onSkipToPrevious() = tusla(false, false)
                    override fun onPause() = kapat()
                    override fun onStop() = kapat()
                }, is_)
                setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP).setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
                isActive = true
            }
        }
    }

    private fun oturumKapat() { oturum?.let { runCatching { it.isActive = false; it.release() } }; oturum = null }

    /** Geri viteste ses kaynagi degistiyse vites cikinca radyo yeniden secilir. */
    fun geriBitti() { is_.postDelayed({ val c = uygulama; if (istendi && kaybetti && c != null && !mesgul()) { Kayitci.olay("radyo_dondu", "neden" to "geri_vites"); ac(c) } }, 1_000) }

    /** CarPlay baglanirken muzik kanalini cok kisa acip kapatir; bu radyoyu susturmasin. */
    fun baskaSesBitti() {
        val c = uygulama ?: return
        if (kesintiMs < 0 || SystemClock.elapsedRealtime() - kesintiMs > 3_000) return
        kesintiMs = -1
        is_.postDelayed({ if (!mesgul() && !istendi) { Kayitci.olay("radyo_dondu", "neden" to "kisa_kesinti"); ac(c) } }, 1_200)
    }

    /** CarPlay, arama ya da baska bir ses basladiginda radyo geri istenmez. */
    fun baskaSes() { if (istendi && !Durum.akis.value.arama) kesintiMs = SystemClock.elapsedRealtime(); istendi = false; oturumKapat(); if (hal.value.acik) hal.value = hal.value.copy(acik = false) }

    fun git(c: Context, f: Int) { if (!hal.value.acik) ac(c); val k = f.coerceIn(8750, 10800); yaz(KANAL, 255, k); frekans(k) }
    fun adim(c: Context, yon: Int) { val f = hal.value.frekans; if (f > 0) git(c, RadyoKural.sonraki(f, yon)) }
    fun ara(c: Context, yukari: Boolean) { if (!hal.value.acik) ac(c); hal.value = hal.value.copy(araniyor = true); yaz(DURUM, 1, if (yukari) 0 else 1); is_.postDelayed({ hal.value = hal.value.copy(araniyor = false) }, 6_000) }

    /** Kayitli kanallar arasinda siradakine gecer; liste bossa frekans arar. */
    fun kanalDegis(c: Context, yukari: Boolean) {
        val l = hal.value.kayitli
        if (l.isEmpty()) return ara(c, yukari)
        git(c, RadyoKural.komsu(l, hal.value.frekans, yukari).frekans)
    }

    fun kaydetVeyaSil(c: Context) {
        val h = hal.value
        if (h.frekans == 0) return
        if (hafiza.remove(h.frekans) == null) hafiza[h.frekans] = Istasyon(h.frekans, h.ad)
        sakla(c)
    }

    private fun oku(c: Context) {
        runCatching { val a = JSONArray(p(c).getString("kanallar", "[]")); for (i in 0 until a.length()) a.getJSONObject(i).let { hafiza[it.getInt("f")] = Istasyon(it.getInt("f"), it.optString("n").ifEmpty { null }) } }
        hal.value = hal.value.copy(kayitli = hafiza.values.toList(), frekans = p(c).getInt("son", 0))
    }

    private fun sakla(c: Context) {
        p(c).edit().putString("kanallar", JSONArray(hafiza.values.map { JSONObject().put("f", it.frekans).put("n", it.ad.orEmpty()) }).toString()).putBoolean("aktarildi", true).apply()
        hal.value = hal.value.copy(kayitli = hafiza.values.toList())
    }

    private fun frekans(f: Int) {
        if (f !in 6000..11000 || f == hal.value.frekans) return
        hal.value = hal.value.copy(frekans = f, ad = hafiza[f]?.ad, metin = null)
        uygulama?.let { p(it).edit().putInt("son", f).apply() }
    }

    private fun ad(s: String?) {
        val t = s?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return
        hal.value = hal.value.copy(ad = t)
        val f = hal.value.frekans
        if (hafiza[f] != null && hafiza[f]?.ad != t) { hafiza[f] = Istasyon(f, t); uygulama?.let { sakla(it) } }
    }

    private fun geldi(m: Message) {
        when (m.what) {
            DURUM -> when (m.arg1) {
                0 -> hal.value = hal.value.copy(stereo = m.arg2 and 0x10 != 0, araniyor = m.arg2 and 0xC0 != 0)
                2 -> { frekans(m.arg2); ad(m.obj as? String) }
            }
            KANAL -> {
                // Fabrika radyosunda kayitli FM kanallari ilk acilista bir kez aktarilir.
                val c = uygulama ?: return
                if (!p(c).getBoolean("aktarildi", false) && m.arg1 and 0xFF < 12 && m.arg2 in 8750..10800) {
                    hafiza[m.arg2] = Istasyon(m.arg2, (m.obj as? String)?.trim()?.ifEmpty { null })
                    hal.value = hal.value.copy(kayitli = hafiza.values.toList())
                    is_.removeCallbacks(aktar); is_.postDelayed(aktar, 1500)
                }
            }
            RDS -> ad(m.obj as? String)
            TUS -> tus(m.arg1, m.arg2)
            RDS_METIN -> (m.obj as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { hal.value = hal.value.copy(metin = it) }
            ODAK, KAYNAK -> {
                val radyoda = m.arg1 == 1
                Kayitci.olay("radyo_kaynak", "kod" to m.what, "deger" to m.arg1, "istendi" to istendi, "ms" to SystemClock.elapsedRealtime() - acilisMs)
                if (!radyoda && istendi && mesgul()) kaybetti = true
                if (radyoda) hal.value = hal.value.copy(acik = true)
                else if (istendi && geriAlma < 3 && !mesgul()) { geriAlma++; is_.postDelayed({ if (istendi && !mesgul()) { yaz(KAYNAK_ON, 192, 1); yaz(KAYNAK, 1) } }, 500) }
                else if (m.what == KAYNAK || !istendi) hal.value = hal.value.copy(acik = false)
            }
        }
    }

    private val aktar = Runnable { uygulama?.let { sakla(it) } }

    /** Ses baska yerde kullaniliyorsa radyo araya girmez. */
    private fun mesgul() = Durum.akis.value.run { arama || geriVites || zlinkSes }
}

/** Radyonun cihazdan bagimsiz kurallari. */
object RadyoKural {
    /** Yalnizca radyonun bilinen komutlari: 516 ekran parlakligini, 1025,0 kayitli kanallari bozar. */
    fun izinli(s: IntArray) = when (s.getOrNull(0)) {
        KAYNAK_ON, KAYNAK -> true
        DURUM -> s.getOrNull(1) in listOf(1, 255)
        KANAL -> s.size == 3 && s[1] == 255 && s[2] in 8750..10800
        RDS, ODAK -> s.getOrNull(1) == 255
        else -> false
    }

    fun komsu(l: List<Istasyon>, f: Int, yukari: Boolean): Istasyon = if (yukari) l.firstOrNull { it.frekans > f } ?: l.first() else l.lastOrNull { it.frekans < f } ?: l.last()
    fun sonraki(f: Int, yon: Int): Int = (Math.round(f / 10.0).toInt() * 10 + yon * 10).let { if (it > 10800) 8750 else if (it < 8750) 10800 else it }

    fun yaziyla(f: Int): String = if (f == 0) "--" else "${f / 100}.${(f % 100) / 10}"

    const val TUS = 513
    const val TUS_ILERI = 19
    const val TUS_GERI = 21
    const val DURUM = 1025
    const val KANAL = 1026
    const val RDS = 1028
    const val RDS_METIN = 1029
    const val ODAK = 769
    const val KAYNAK = 40448
    const val KAYNAK_ON = 40465
    val DINLENEN = listOf(TUS, ODAK, DURUM, KANAL, RDS, RDS_METIN, KAYNAK)
}
