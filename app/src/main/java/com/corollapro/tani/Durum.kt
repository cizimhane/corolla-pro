package com.corollapro.tani

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Servis ile ekranin paylastigi canli durum. */
object Durum {
    data class Ekran(
        val kontaklar: List<Kontak> = emptyList(),
        val iphoneAgi: Boolean = false,
        val internet: Boolean = false,
        val zlinkOnde: Boolean = false,
        val zlinkSurum: String? = null,
        val servis: Boolean = false,
        val bekleyen: Int = 0,
        val gonderiliyor: Boolean = false,
        val sonGonderim: Long = 0,
        val hata: String? = null,
        val apAcik: Boolean = false,
        /** Servis baslamadan once kurulan CarPlay baglantisi icin gecmise bakildi mi? */
        val gecmisTamam: Boolean = false,
        val wifiAcik: Boolean = false,
        val zlinkKip: String? = null,
        val gmsBozuk: Boolean = false,
        val yansitma: Boolean = false,
        val geriVites: Boolean = false,
        val zil: Boolean = false,
        val konusma: Boolean = false,
        /** Ekranin kendi Bluetooth'undan suren gorusme. */
        val modulArama: Boolean = false,
        val zlinkSes: Boolean = false,
        val yansiyor: Boolean = false,
        val rehber: String? = null,
        val yayinAdi: String? = null,
        val usbBagli: Boolean = false,
        val gecis: Yon? = null,
        val gecisOlmadi: Boolean = false,
        val telefonBulunduMs: Long = -1,
        val telefonSurum: Int = 0,
        val sayacKapali: Int = 0,
        val sayacAcik: Int = 0,
        val yeniSurum: Surum? = null,
        val bakimYakin: String? = null,
        val sonSurus: SurusOzeti? = null,
    ) {
        /** Zil cevaplaninca susar ama konusma surer; ikisi ayri izlenir. */
        val arama get() = zil || konusma || modulArama
        val bagli get() = kontaklar.lastOrNull()?.bagli == true
    }

    val akis = MutableStateFlow(Ekran())
    private var defter = KontakDefteri()
    private const val AYAR = "durum"
    private var sonDefter = 0L

    @Synchronized
    fun yukle(c: Context) {
        defter = KontakDefteri.oku(ayar(c).getString("kontaklar", null))
        akis.value = akis.value.copy(sonGonderim = ayar(c).getLong("sonGonderim", 0), zlinkKip = ayar(c).getString("kip", null), sonSurus = SurusOzeti.oku(ayar(c).getString("surus", null)))
        Kayitci.kontakNo = defter.simdiki?.no ?: "-"
        yayinla(c, false)
    }

    private fun ayar(c: Context) = c.getSharedPreferences(AYAR, Context.MODE_PRIVATE)

    fun nabizOku(c: Context): Nabiz {
        val sayi = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)
        return Nabiz(sayi, SystemClock.elapsedRealtime(), SystemClock.uptimeMillis())
    }

    /** Kontak simdi mi basladi? Servis henuz fark etmemis olabilir; CarPlay'den sonra ana ekrana donmek yeni kontak degildir. */
    @Synchronized
    fun kontakTaze(c: Context, n: Nabiz): Boolean {
        val a = ayar(c)
        if (n.gecenMs < 120_000 || !a.contains("nAcilis")) return true
        if (defter.yeniKontakMi(Nabiz(a.getInt("nAcilis", 0), a.getLong("nGecen", 0), a.getLong("nAyik", 0)), n) != null) return true
        return defter.simdiki?.let { n.gecenMs - it.basMs < 15_000 } ?: false
    }

    /** Yeni kontak basladiysa nedenini doner. */
    @Synchronized
    fun nabiz(c: Context): String? {
        val a = ayar(c)
        val onceki = if (a.contains("nAcilis")) Nabiz(a.getInt("nAcilis", 0), a.getLong("nGecen", 0), a.getLong("nAyik", 0)) else null
        val simdi = nabizOku(c)
        val neden = defter.yeniKontakMi(onceki, simdi)
        if (neden != null) baslat(c, simdi, neden)
        defter.simdiki?.sonMs = simdi.gecenMs
        val e = a.edit().putInt("nAcilis", simdi.acilisSayisi).putLong("nGecen", simdi.gecenMs).putLong("nAyik", simdi.ayiktaMs)
        // Depolamayi yormamak icin defter dakikada bir yazilir; onemli degisiklikler zaten aninda yazilir.
        if (neden != null || simdi.gecenMs - sonDefter > 60_000) { sonDefter = simdi.gecenMs; e.putString("kontaklar", defter.yaz()) }
        e.commit()
        akis.value = akis.value.copy(kontaklar = defter.hepsi, sayacKapali = defter.sayac(false), sayacAcik = defter.sayac(true))
        return neden
    }

    private fun baslat(c: Context, n: Nabiz, neden: String) {
        val duvar = System.currentTimeMillis()
        val no = SimpleDateFormat("yyMMdd-HHmmss", Locale.US).format(Date(duvar))
        // Cihaz yeni acildiysa sure acilistan, yoksa uyanistan sayilir.
        val bas = if (neden == "cihaz_acildi") 0L else n.gecenMs
        defter.basla(no, duvar, bas, neden)
        Kayitci.kontakNo = no
        Kayitci.olay("kontak_basladi", "neden" to neden, "acilistanMs" to n.gecenMs, "surum" to BuildConfig.VERSION_NAME, "android" to Build.VERSION.SDK_INT)
    }

    @Synchronized
    fun degistir(c: Context, f: KontakDefteri.(Long) -> Unit) {
        defter.f(SystemClock.elapsedRealtime())
        yayinla(c, true)
    }

    private fun yayinla(c: Context, kaydet: Boolean) {
        if (kaydet) ayar(c).edit().putString("kontaklar", defter.yaz()).commit()
        akis.value = akis.value.copy(kontaklar = defter.hepsi, sayacKapali = defter.sayac(false), sayacAcik = defter.sayac(true))
    }

    fun ekran(f: Ekran.() -> Ekran) = synchronized(this) { akis.value = akis.value.f() }

    fun kip(c: Context, k: String) {
        if (akis.value.zlinkKip == k) return
        ayar(c).edit().putString("kip", k).apply()
        ekran { copy(zlinkKip = k) }
    }

    fun surus(c: Context, o: SurusOzeti) {
        ayar(c).edit().putString("surus", o.yaz()).apply()
        ekran { copy(sonSurus = o) }
    }

    fun gonderildi(c: Context) {
        val t = System.currentTimeMillis()
        ayar(c).edit().putLong("sonGonderim", t).apply()
        ekran { copy(sonGonderim = t, hata = null) }
    }

    @Synchronized fun ozet(): String = defter.yaz()
}
