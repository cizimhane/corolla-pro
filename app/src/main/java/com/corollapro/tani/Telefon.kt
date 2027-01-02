package com.corollapro.tani

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow

data class Kisi(val ad: String?, val numara: String) { val gorunen get() = ad ?: numara }
enum class AramaTuru { CEVAPSIZ, GELEN, GIDEN }
data class SonArama(val kisi: Kisi, val tur: AramaTuru)
enum class Gorusme { YOK, GELEN, SURUYOR, ARANIYOR }

/** Numara karsilastirma; Android'e bagli degildir. */
object Numara {
    fun temiz(s: String) = s.filter { it.isDigit() || it in "+*#" }
    /** Ulke kodu ve bosluk farkini yok sayar. */
    fun ayni(a: String, b: String) = temiz(a).takeLast(10).let { it.length >= 7 && it == temiz(b).takeLast(10) } || temiz(a) == temiz(b)
}

/**
 * Ekranin kendi Bluetooth modulu uzerinden telefon. CarPlay bagliyken modul aramalari CarPlay'e birakir;
 * bu sayfa o yuzden yalnizca CarPlay yokken calisir. Kanal yalnizca sayfa acikken dinlenir, cunku fabrika
 * telefon uygulamasi da ayni mesajlari bekler. Rehber cihazdan disari cikmaz, kayda da yazilmaz.
 */
object Telefon {
    data class Hal(
        val acik: Boolean = false, val hata: Boolean = false, val bagli: Boolean = false, val telefonAdi: String? = null, val adres: String? = null,
        val gorusme: Gorusme = Gorusme.YOK, val kim: Kisi? = null, val basMs: Long = 0, val sessiz: Boolean = false,
        val rehber: List<Kisi> = emptyList(), val rehberYukleniyor: Boolean = false, val sonlar: List<SonArama> = emptyList(),
        val esli: List<EsliTelefon> = emptyList(), val bulunan: List<Pair<Int, EsliTelefon>> = emptyList(), val araniyor: Boolean = false, val baglaniyor: String? = null,
    )

    val hal = MutableStateFlow(Hal())
    private val el = Handler(Looper.getMainLooper())
    private var u: Any? = null
    private var kapanacak = false
    private var siradaki = 0L
    private val rehber = LinkedHashMap<String, Kisi>()
    private val sonlar = java.util.TreeMap<Int, SonArama>()
    private var soruldu = false
    private var uyg: Context? = null
    private var hatGeldi = false
    private var turSayisi = 0
    /** Yanitlarin bir bolumunu fabrika uygulamasi okuyabilir; hat ve telefon listesi gelene kadar yeniden sorulur. */
    private val yinele = object : Runnable {
        override fun run() { if (u == null || turSayisi >= 6 || (hatGeldi && hal.value.esli.isNotEmpty() && turSayisi >= 2)) return; turSayisi++; yaz(HAT_SOR); yaz(ESLI_SOR, 3); el.postDelayed(this, 1_300) }
    }
    private val rehberTur = Runnable { if (u != null && hal.value.bagli) { yaz(REHBER, HEPSI); yaz(SONLAR, HEPSI) } }
    private val dinleyici = Handler(Looper.getMainLooper()) { m -> runCatching { geldi(m) }; true }

    private fun yaz(vararg s: Int) = sirala { it.javaClass.getMethod("write", *Array(s.size) { Int::class.javaPrimitiveType }).invoke(it, *s.toTypedArray()) }
    private fun yazMetin(ne: Int, a: Int, t: String) = sirala { val i = Int::class.javaPrimitiveType; it.javaClass.getMethod("write", i, i, i, Any::class.java, Any::class.java).invoke(it, ne, a, 0, t, null) }
    private fun sirala(f: (Any) -> Unit) { val t = SystemClock.uptimeMillis(); siradaki = maxOf(t, siradaki + 60); el.postAtTime({ u?.let { runCatching { f(it) } } }, siradaki) }

    fun ac(c: Context) {
        uyg = c.applicationContext
        kapanacak = false; turSayisi = 0; hatGeldi = false
        if (u != null) { sor(); el.postDelayed(yinele, 1_300); return }
        runCatching {
            val o = BtModul.kanal()
            o.javaClass.getMethod("start").invoke(o)
            o.javaClass.getMethod("addHandler", String::class.java, Handler::class.java).invoke(o, AD, dinleyici)
            u = o
        }.onSuccess { hal.value = hal.value.copy(acik = true, hata = false, esli = Gecis.telefonlar(c)); sor(); el.postDelayed(yinele, 1_300) }
            .onFailure { Kayitci.olay("telefon", "hata" to (it.cause ?: it).toString().take(140)); hal.value = Hal(hata = true, esli = Gecis.telefonlar(c)) }
    }

    private fun sor() { yaz(HAT_SOR); yaz(ESLI_SOR, 3); yaz(ARA, HEPSI) }

    /** Konusma surerken kanal birakilmaz; bitince kapanir. */
    fun birak() { if (hal.value.gorusme != Gorusme.YOK) kapanacak = true else kapat() }

    private fun kapat() {
        kapanacak = false
        if (hal.value.araniyor) yaz(TARA, 0)
        el.removeCallbacks(yinele); el.removeCallbacks(rehberTur)
        el.postDelayed({
            val o = u ?: return@postDelayed
            u = null
            runCatching { o.javaClass.getMethod("removeHandler", String::class.java).invoke(o, AD) }
            for (a in listOf("stop", "close")) runCatching { o.javaClass.getMethod(a).invoke(o) }
            // Fabrika uygulamasi aramanin bittigini kacirmis olabilir; durum onun duyacagi sekilde bir kez daha sorulur.
            el.postDelayed({ if (u == null) BtModul.sessiz { sorDurum() } }, 300)
            rehber.clear(); sonlar.clear(); soruldu = false
            hal.value = Hal()
        }, 150)
    }

    // --- Komutlar ---
    fun ara(numara: String) {
        val n = Numara.temiz(numara)
        if (n.isEmpty() || !hal.value.bagli || hal.value.gorusme != Gorusme.YOK) return
        yazMetin(ARA, 3, n)
        hal.value = hal.value.copy(gorusme = Gorusme.ARANIYOR, kim = kisiBul(n))
        // Modul hic yanit vermezse ekran "araniyor"da kalmasin.
        for (ms in listOf(3_000L, 8_000L, 15_000L)) el.postDelayed({ if (hal.value.gorusme == Gorusme.ARANIYOR) yaz(ARA, HEPSI) }, ms)
    }
    fun cevapla() = yaz(ARA, 1)
    fun bitir() {
        yaz(ARA, if (hal.value.gorusme == Gorusme.GELEN) 2 else 0)
        // Modul arama sonunu her zaman kendisi soylemez; sorulunca yanitlar.
        for (ms in listOf(700L, 1_500L, 3_000L, 6_000L)) el.postDelayed({ if (hal.value.gorusme != Gorusme.YOK) yaz(ARA, HEPSI) }, ms)
    }
    fun tus(k: Char) = yaz(ARA, 4, k.code)
    fun sessizDegis() { yaz(SESSIZ); hal.value = hal.value.copy(sessiz = !hal.value.sessiz) }
    fun sesiTasi() = yaz(SES_TASI)
    fun rehberYenile() { hal.value = hal.value.copy(rehberYukleniyor = true); yaz(REHBER, 1); el.postDelayed({ hal.value = hal.value.copy(rehberYukleniyor = false) }, 45_000) }
    fun tara() { hal.value = hal.value.copy(araniyor = true, bulunan = emptyList()); yaz(TARA, HEPSI); el.postDelayed({ if (hal.value.araniyor) { yaz(TARA, 0); hal.value = hal.value.copy(araniyor = false) } }, 45_000) }
    fun baglan(t: EsliTelefon) { hal.value = hal.value.copy(baglaniyor = t.adres); yazMetin(BAGLAN, 1, t.adres); baglanmaSuresi(); turSayisi = 0; el.removeCallbacks(yinele); el.postDelayed(yinele, 2_500) }
    fun esle(yer: Int, t: EsliTelefon) { yaz(TARA, 0); hal.value = hal.value.copy(baglaniyor = t.adres, araniyor = false); yaz(TARA, yer); baglanmaSuresi() }
    private fun baglanmaSuresi() { el.postDelayed({ hal.value = hal.value.copy(baglaniyor = null) }, 20_000) }
    fun kes() = yaz(BAGLAN, 0)

    private fun kisiBul(n: String): Kisi = hal.value.rehber.firstOrNull { Numara.ayni(it.numara, n) } ?: Kisi(null, n)

    private fun geldi(m: Message) {
        val bir = BtModul.parca(m.obj, "obj3"); val iki = BtModul.parca(m.obj, "obj4")
        when (m.what) {
            HAT_DEGISTI -> { hatGeldi = true; if (m.arg1 != 1) hat(m.arg1 == 2) }
            HAT -> { hatGeldi = true; hat(m.arg1 in 3..6) }
            ESLI -> if (m.arg1 == 0) { hal.value = hal.value.copy(adres = bir ?: hal.value.adres, telefonAdi = iki ?: hal.value.telefonAdi); listeleriIste() }
            else if (bir != null) { val l = Gecis.birlestir(hal.value.esli, listOf(EsliTelefon(bir, iki ?: "Telefon"))); hal.value = hal.value.copy(esli = l); uyg?.let { Gecis.sakla(it, l) } }
            BULUNAN -> if (m.arg1 == 0) hal.value = hal.value.copy(araniyor = false)
            else if (bir != null) hal.value = hal.value.copy(bulunan = hal.value.bulunan.filter { it.second.adres != bir } + (m.arg1 to EsliTelefon(bir, iki ?: "Adsız cihaz")))
            ARAMA_HALI -> gorusme(m.arg1, bir, iki)
            REHBER_HALI -> { hal.value = hal.value.copy(rehberYukleniyor = m.arg1 == 1); rehberiYaz() }
            REHBER_KISI -> { if (bir != null) rehber["$iki|$bir"] = Kisi(iki, bir); el.removeCallbacks(rehberYaz); el.postDelayed(rehberYaz, 300) }
            SON -> {
                if (bir != null) { val b = m.arg1 ushr 24; sonlar[m.arg1 and 0xFFFFFF] = SonArama(Kisi(iki, bir), if (b and 1 == 0) AramaTuru.GIDEN else if (b and 2 == 0) AramaTuru.CEVAPSIZ else AramaTuru.GELEN) }
                el.removeCallbacks(sonYaz); el.postDelayed(sonYaz, 300)
            }
        }
    }

    private val rehberYaz = Runnable { rehberiYaz() }
    private val sonYaz = Runnable { hal.value = hal.value.copy(sonlar = sonlar.values.reversed().take(80)) }
    private fun rehberiYaz() { val s = java.text.Collator.getInstance(java.util.Locale("tr")); hal.value = hal.value.copy(rehber = rehber.values.sortedWith { a, b -> s.compare(a.gorunen, b.gorunen) }) }

    private fun hat(bagli: Boolean) {
        if (bagli == hal.value.bagli) return
        if (bagli) { hal.value = hal.value.copy(bagli = true, baglaniyor = null); yaz(ESLI_SOR, 1) }
        else { rehber.clear(); sonlar.clear(); soruldu = false; hal.value = hal.value.copy(bagli = false, telefonAdi = null, adres = null, rehber = emptyList(), sonlar = emptyList(), gorusme = Gorusme.YOK, kim = null) }
        Kayitci.olay("telefon", "bagli" to bagli)
    }

    private fun listeleriIste() { if (soruldu || !hal.value.bagli) return; soruldu = true; yaz(REHBER, 255); yaz(REHBER, 127); yaz(SONLAR, HEPSI); for (ms in listOf(4_000L, 9_000L, 16_000L)) el.postDelayed(rehberTur, ms) }

    private fun gorusme(n: Int, numara: String?, ad: String?) {
        val g = when (n) { 0 -> Gorusme.YOK; 1 -> Gorusme.GELEN; 2 -> Gorusme.SURUYOR; else -> Gorusme.ARANIYOR }
        val once = hal.value
        val kim = if (g == Gorusme.YOK) null else if (numara != null) (if (ad != null) Kisi(ad, numara) else kisiBul(numara)) else once.kim
        hal.value = once.copy(gorusme = g, kim = kim, basMs = if (g == Gorusme.SURUYOR && once.gorusme != Gorusme.SURUYOR) SystemClock.elapsedRealtime() else once.basMs, sessiz = if (g == Gorusme.YOK) false else once.sessiz)
        if (once.gorusme != g) {
            Kayitci.olay("telefon", "gorusme" to g.name)
            Durum.ekran { copy(modulArama = g != Gorusme.YOK) }
            if (g == Gorusme.YOK) { if (once.bagli) yaz(SONLAR, HEPSI); if (kapanacak) el.postDelayed({ if (kapanacak && hal.value.gorusme == Gorusme.YOK) kapat() }, 1_500) }
        }
    }

    private const val AD = "CorollaProTelefon"
    private const val HEPSI = 255
    private const val ESLI_SOR = 3; private const val ESLI = 4; private const val BAGLAN = 6; private const val HAT_DEGISTI = 7; private const val HAT_SOR = 8; private const val HAT = 9
    private const val ARA = 10; private const val ARAMA_HALI = 11; private const val SES_TASI = 12; private const val REHBER = 22; private const val REHBER_HALI = 23; private const val REHBER_KISI = 24
    private const val SESSIZ = 25; private const val SONLAR = 26; private const val SON = 27; private const val TARA = 28; private const val BULUNAN = 29
}
