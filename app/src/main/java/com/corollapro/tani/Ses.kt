package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Geri viteste ekranin kistigi sesi geri getirir. Ses duzeyi ana kartta tutuldugu icin Android'in
 * ses ayari ise yaramaz; fabrika ses penceresinin kullandigi 515 mesaji kullanilir.
 */
object Ses {
    data class Hal(val duzey: Int = -1, val enCok: Int = 40, val sessiz: Boolean = false)

    @Volatile var hal = Hal(); private set
    private var u: Any? = null
    private var is_: Job? = null
    private var onceki = -1
    /** Android'in kendi muzik duzeyi; geri vitesten once, yavas aralikla olculur. */
    private var androidOnce = -1
    private var androidKonan = -1
    /** ZLink'e bizim yolladigimiz komut, aracin gercek geri vites haberiyle karismasin. */
    const val IZ = "corolla_ses"
    private val gecmis = ArrayDeque<Pair<Long, Hal>>()

    private val dinleyici by lazy { Handler(Looper.getMainLooper()) { m ->
        if (m.what != MESAJ) { if (Durum.akis.value.geriVites) Kayitci.olay("ses_kaynak", "kod" to m.what, "a" to m.arg1, "b" to m.arg2) }
        else {
            val y = coz(m.arg1, m.arg2, hal.enCok)
            if (y != hal || gecmis.isEmpty()) { hal = y; synchronized(gecmis) { gecmis.addLast(SystemClock.elapsedRealtime() to y); while (gecmis.size > 20) gecmis.removeFirst() }; if (Durum.akis.value.geriVites) Kayitci.olay("ses", "duzey" to y.duzey, "sessiz" to y.sessiz, "enCok" to y.enCok) }
        }
        true
    } }

    fun coz(a: Int, b: Int, enCok: Int) = Hal(a and 0xFF, (b and 0xFF).takeIf { it > 0 } ?: enCok, a < 0)

    /**
     * Ekran sesi, geri vites haberi bize gelmeden kisabilir. Bu yuzden vitesten hemen onceki degil,
     * ondan en az 0,7 saniye once gecerli olan duzey esas alinir. Surucu sesi kapatmissa -1 doner.
     */
    fun oncekiDuzey(l: List<Pair<Long, Hal>>, simdi: Long): Int = (l.lastOrNull { it.first <= simdi - 700 } ?: l.firstOrNull())?.second?.let { if (it.sessiz) -1 else it.duzey } ?: -1

    /** Park sensoru duyulsun diye geri viteste ses en cok yariya kadar cikar. */
    fun geriHedefi(onceki: Int, enCok: Int) = onceki.coerceAtMost(enCok / 2)

    private fun tercih(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
    fun acik(c: Context) = tercih(c).getBoolean("geriSes", true)
    fun ayarla(c: Context, v: Boolean) = tercih(c).edit().putBoolean("geriSes", v).apply()

    fun basla() {
        if (u != null) return
        runCatching {
            val t = Class.forName("android.tw.john.TWUtil")
            val o = t.getConstructor(Int::class.javaPrimitiveType).newInstance(1)
            val r = t.getMethod("open", ShortArray::class.java).invoke(o, shortArrayOf(MESAJ.toShort(), RadyoKural.ODAK.toShort(), RadyoKural.KAYNAK.toShort(), 40449.toShort()))
            check(r !is Int || r == 0) { "open $r" }
            t.getMethod("start").invoke(o)
            t.getMethod("addHandler", String::class.java, Handler::class.java).invoke(o, AD, dinleyici)
            u = o
            sor()
        }.onFailure { Kayitci.olay("ses", "hata" to (it.cause ?: it).toString().take(160)) }
    }

    fun dur() {
        is_?.cancel()
        val o = u ?: return
        u = null
        runCatching { o.javaClass.getMethod("removeHandler", String::class.java).invoke(o, AD) }
        for (a in listOf("stop", "close")) runCatching { o.javaClass.getMethod(a).invoke(o) }
    }

    private fun sor() { u?.let { o -> runCatching { o.javaClass.getMethod("write", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(o, MESAJ, 255) } } }

    /** Ses komutlari fabrika servisinin kanalindan gider; kanal dinlenmez, yalnizca yazilir. */
    private fun yaz(vararg komut: Pair<Int, Int>) = runCatching {
        val i = Int::class.javaPrimitiveType
        val t = Class.forName("android.tw.john.TWUtil")
        val o = t.getConstructor(i).newInstance(16)
        val r = t.getMethod("open", ShortArray::class.java).invoke(o, shortArrayOf(513, MESAJ.toShort()))
        check(r !is Int || r == 0) { "open16 $r" }
        for ((a, b) in komut) t.getMethod("write", i, i, i).invoke(o, MESAJ, a, b)
        t.getMethod("close").invoke(o)
    }.onFailure { Kayitci.olay("ses", "hata" to (it.cause ?: it).toString().take(160)) }

    private fun android(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun ornekle(c: Context) { if (!Durum.akis.value.geriVites) runCatching { android(c).run { if (!isStreamMute(AudioManager.STREAM_MUSIC)) androidOnce = getStreamVolume(AudioManager.STREAM_MUSIC) } } }

    /** Geri viteste Android'in muzik duzeyi kapatildiysa ya da sifira yakinsa, oncekinin yaklasik ucte ikisine getirilir. */
    fun androidHedefi(once: Int, simdi: Int, sessiz: Boolean): Int? = if (once < 1) null else ((once * 2 + 2) / 3).let { if (sessiz || simdi < it) it else null }

    private fun androidAc(c: Context): String = runCatching {
        val a = android(c); val m = AudioManager.STREAM_MUSIC
        val v = a.getStreamVolume(m); val s = a.isStreamMute(m)
        androidHedefi(androidOnce, v, s)?.let { h -> if (s) a.adjustStreamVolume(m, AudioManager.ADJUST_UNMUTE, 0); a.setStreamVolume(m, h, 0); androidKonan = h }
        "$v${if (s) " sessiz" else ""}, once $androidOnce"
    }.getOrElse { it.toString().take(80) }

    /**
     * ZLink geri vites haberini alinca CarPlay sesini kendisi de kesebiliyor. Haberin bittigi yalnizca ona soylenir;
     * kamera ayri uygulamada oldugu icin bundan etkilenmez.
     */
    private fun zlinkAc(c: Context) = runCatching { c.sendBroadcast(Intent("$ZLINK.action.BACKCAR_STOP").setPackage(ZLINK).putExtra(IZ, 1)) }.isSuccess

    fun geriVites(c: Context, k: CoroutineScope, geride: Boolean) {
        // Vites art arda degisirse kisik duzey "onceki" sanilmasin.
        val surer = is_?.isActive == true
        is_?.cancel()
        if (geride && !surer) onceki = synchronized(gecmis) { oncekiDuzey(gecmis.toList(), SystemClock.elapsedRealtime()) }
        if (acik(c) && geride) k.launch {
            // Ses uc ayri yerden kesilebilir: Android duzeyi, ZLink'in kendisi ve ana kartin ses kaynagi. Ucu de sirayla acilir.
            for ((n, ms) in listOf(250L, 700L, 1_500L).withIndex()) {
                delay(ms)
                if (!Durum.akis.value.run { geriVites && !arama }) return@launch
                val a = androidAc(c)
                val zlink = Durum.akis.value.run { bagli || zlinkSes || yansiyor }
                val z = zlink && zlinkAc(c)
                // Radyo calmiyorsa kaynak Android'dedir; kamera girisine gecmisse geri alinir.
                if (n == 2 && zlink && !Radyo.hal.value.acik) u?.let { o -> runCatching { val i = Int::class.javaPrimitiveType; o.javaClass.getMethod("write", i, i, i).invoke(o, RadyoKural.KAYNAK_ON, 192, 129) } }
                Kayitci.olay("ses_geri_adim", "n" to n, "android" to a, "zlink" to z, "radyo" to Radyo.hal.value.acik)
            }
        }
        if (!geride && androidKonan >= 0) runCatching { val a = android(c); if (a.getStreamVolume(AudioManager.STREAM_MUSIC) == androidKonan && androidOnce > 0) a.setStreamVolume(AudioManager.STREAM_MUSIC, androidOnce, 0); androidKonan = -1 }
        if (!acik(c) || onceki < 1) { if (geride) Kayitci.olay("ses_geri", "atlandi" to true, "duzey" to hal.duzey, "sessiz" to hal.sessiz); return }
        is_ = k.launch {
            if (geride) {
                val hedef = geriHedefi(onceki, hal.enCok)
                // Ekran sesi geri vitesten biraz sonra kisabildigi icin ilk uc saniye izlenir.
                for (ms in listOf(150L, 350L, 600L, 1000L, 1500L)) {
                    delay(ms); sor(); delay(120)
                    if (Durum.akis.value.arama) return@launch
                    val kisik = hal.sessiz || hal.duzey < hedef
                    Kayitci.olay("ses_geri", "duzey" to hal.duzey, "sessiz" to hal.sessiz, "hedef" to hedef, "duzeltildi" to kisik)
                    yaz(0 to 0)
                    if (kisik) yaz(1 to hedef)
                }
            } else {
                delay(900); sor(); delay(150)
                // Duzeyi surucu degistirdiyse dokunulmaz.
                val h = geriHedefi(onceki, hal.enCok)
                val donmedi = !hal.sessiz && hal.duzey == h && h != onceki
                Kayitci.olay("ses_geri", "bitti" to true, "duzey" to hal.duzey, "onceki" to onceki, "duzeltildi" to donmedi)
                if (donmedi) yaz(1 to onceki)
            }
        }
    }

    private const val MESAJ = 515
    private const val AD = "CorollaProSes"
}
