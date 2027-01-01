package com.corollapro.tani

import android.os.Handler
import android.os.Looper
import android.os.Message
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.reflect.InvocationTargetException

data class EsliTelefon(val adres: String, val ad: String)

enum class Bag { BILINMIYOR, KOPUK, BAGLANIYOR, BAGLI, ARAMADA }

/**
 * Ekranin kendi Bluetooth modulu. Bu cihazda telefon Android'in degil, Topway'in TWUtil sinifinin
 * 8. kanalindaki module baglanir; fabrika Bluetooth uygulamasi da ayni kanali kullanir.
 * Kanal yalnizca gecis suresince acik tutulur.
 */
class BtModul private constructor(private val u: Any) {
    val durum = MutableStateFlow(Bag.BILINMIYOR)
    val telefonlar = MutableStateFlow<List<EsliTelefon>>(emptyList())

    private val dinleyici = Handler(Looper.getMainLooper()) { m -> runCatching { geldi(m) }; true }

    private fun geldi(m: Message) {
        when (m.what) {
            BAG_DEGISTI, BAG_BILGI -> bag(m.what, m.arg1)?.let { durum.value = it }
            ARAMA -> if (m.arg1 != 0) durum.value = Bag.ARAMADA
            ESLI -> if (m.arg1 > 0) {
                val adres = parca(m.obj, "obj3") ?: return
                val yeni = EsliTelefon(adres, parca(m.obj, "obj4") ?: "Telefon")
                telefonlar.value = (if (m.arg1 == 1) emptyList() else telefonlar.value.filter { it.adres != adres }) + yeni
            }
        }
    }

    /** Yalnizca hat ve arama durumunu sorar. */
    fun sorDurum() { yaz(BAG_SOR); yaz(10, 255) }
    fun sor() { yaz(BAG_SOR); yaz(ESLI_SOR, 3) }
    fun baglan(adres: String): Boolean = yazMetin(BAGLAN, 1, adres)
    fun kes() = yaz(BAGLAN, 0)

    private fun yaz(vararg s: Int): Boolean = runCatching {
        u.javaClass.getMethod("write", *Array(s.size) { Int::class.javaPrimitiveType }).invoke(u, *s.toTypedArray())
    }.isSuccess

    private fun yazMetin(ne: Int, a: Int, s: String): Boolean = runCatching {
        val i = Int::class.javaPrimitiveType
        u.javaClass.getMethod("write", i, i, i, Any::class.java, Any::class.java).invoke(u, ne, a, 0, s, null)
    }.isSuccess

    fun kapat() {
        runCatching { u.javaClass.getMethod("removeHandler", String::class.java).invoke(u, AD) }
        for (a in listOf("stop", "close")) runCatching { u.javaClass.getMethod(a).invoke(u) }
    }

    companion object {
        private const val AD = "CorollaPro"
        private const val ESLI_SOR = 3
        private const val ESLI = 4
        private const val BAGLAN = 6
        private const val BAG_DEGISTI = 7
        private const val BAG_SOR = 8
        private const val BAG_BILGI = 9
        private const val ARAMA = 11

        /** Modulun sayisal durumunu yorumlar. */
        fun bag(ne: Int, a: Int): Bag? = when (ne) {
            BAG_DEGISTI -> when (a) { 0 -> Bag.KOPUK; 1 -> Bag.BAGLANIYOR; 2 -> Bag.BAGLI; else -> null }
            BAG_BILGI -> when (a) { in 0..1 -> Bag.KOPUK; 2 -> Bag.BAGLANIYOR; 3 -> Bag.BAGLI; in 4..6 -> Bag.ARAMADA; else -> null }
            else -> null
        }

        internal fun parca(o: Any?, alan: String): String? {
            val v = when (o) {
                null -> null
                is String, is ByteArray -> if (alan == "obj3") o else null
                else -> runCatching { o.javaClass.getField(alan).get(o) }.getOrNull()
            }
            return (if (v is ByteArray) String(v) else v as? String)?.trim()?.takeIf { it.isNotEmpty() }
        }

        /**
         * Kanali dinlemeden tek komut yollar. Dinlemek fabrika Bluetooth uygulamasina giden mesajlari
         * eksiltebildigi icin telefon biliniyorsa hep bu yol kullanilir.
         */
        fun sessiz(f: BtModul.() -> Unit): Boolean = try {
            val m = BtModul(kanal())
            m.f()
            runCatching { m.u.javaClass.getMethod("close").invoke(m.u) }
            true
        } catch (e: Throwable) {
            val n = (e as? InvocationTargetException)?.cause ?: e
            Kayitci.olay("bt_modul", "hata" to "${n.javaClass.simpleName}: ${n.message}".take(160))
            false
        }

        internal fun kanal(): Any {
            val t = Class.forName("android.tw.john.TWUtil")
            val u = t.getConstructor(Int::class.javaPrimitiveType).newInstance(8)
            val olay = shortArrayOf(513, 769, 40456.toShort(), 40477.toShort())
            val r = try {
                t.getMethod("open", ShortArray::class.java, Int::class.javaPrimitiveType).invoke(u, olay, 115200)
            } catch (_: NoSuchMethodException) {
                t.getMethod("open", ShortArray::class.java).invoke(u, olay)
            }
            if (r is Int && r != 0) throw IllegalStateException("open $r")
            return u
        }

        /** Acilamazsa nedeni kayda duser ve null doner; o zaman baglantiyi modul ile ZLink kendi kurar. */
        fun ac(): BtModul? = try {
            val u = kanal()
            val t = u.javaClass
            val m = BtModul(u)
            t.getMethod("start").invoke(u)
            t.getMethod("addHandler", String::class.java, Handler::class.java).invoke(u, AD, m.dinleyici)
            m
        } catch (e: Throwable) {
            val n = (e as? InvocationTargetException)?.cause ?: e
            Kayitci.olay("bt_modul", "hata" to "${n.javaClass.simpleName}: ${n.message}".take(160))
            null
        }
    }
}
