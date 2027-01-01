package com.corollapro.tani

import android.content.Context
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
    private val gecmis = ArrayDeque<Pair<Long, Hal>>()

    private val dinleyici by lazy { Handler(Looper.getMainLooper()) { m ->
        if (m.what == MESAJ) {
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
            val r = t.getMethod("open", ShortArray::class.java).invoke(o, shortArrayOf(MESAJ.toShort()))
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

    fun geriVites(c: Context, k: CoroutineScope, geride: Boolean) {
        // Vites art arda degisirse kisik duzey "onceki" sanilmasin.
        val surer = is_?.isActive == true
        is_?.cancel()
        if (geride && !surer) onceki = synchronized(gecmis) { oncekiDuzey(gecmis.toList(), SystemClock.elapsedRealtime()) }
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
