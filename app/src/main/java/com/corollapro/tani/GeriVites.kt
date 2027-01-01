package com.corollapro.tani

import android.os.Handler
import android.os.Looper

/** Geri vites bilgisini ekranin kendi denetleyicisinden dinler. Yalnizca okur, hicbir komut yollamaz. */
class GeriVites(private val degisti: (Boolean) -> Unit) {
    private var u: Any? = null
    private val dinleyici = Handler(Looper.getMainLooper()) { m ->
        if (m.what in KODLAR) degisti(m.arg1 != 0)
        true
    }

    fun basla(): Boolean = runCatching {
        val t = Class.forName("android.tw.john.TWUtil")
        val o = runCatching { t.getConstructor().newInstance() }.getOrElse { t.getConstructor(Int::class.javaPrimitiveType).newInstance(1) }
        val r = t.getMethod("open", ShortArray::class.java).invoke(o, KODLAR.map { it.toShort() }.toShortArray())
        check(r !is Int || r == 0) { "open $r" }
        t.getMethod("start").invoke(o)
        t.getMethod("addHandler", String::class.java, Handler::class.java).invoke(o, AD, dinleyici)
        u = o
    }.onFailure { Kayitci.olay("geri_dinleyici", "hata" to (it.cause ?: it).toString().take(160)) }.isSuccess

    fun dur() {
        val o = u ?: return
        u = null
        runCatching { o.javaClass.getMethod("removeHandler", String::class.java).invoke(o, AD) }
        for (a in listOf("stop", "close")) runCatching { o.javaClass.getMethod(a).invoke(o) }
    }

    companion object {
        private const val AD = "CorollaProGeri"
        private val KODLAR = listOf(0x20B, 0x9F1C)

        /** Kontagin basinda yayin kacmis olabilir; ekran acikca "geri viteste degil" demedikce perde cikmaz. */
        fun cikildi(): Boolean = runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "sys.reverse.exit") == "1"
        }.getOrDefault(false)
    }
}
