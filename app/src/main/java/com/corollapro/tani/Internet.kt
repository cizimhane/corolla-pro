package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.provider.Settings
import kotlinx.coroutines.delay

/** Ekranin Wi-Fi'ini yalnizca istenen is suresince acar. Kullanici dugmeye bastiginda calisir, CarPlay bu surede kopar. */
object Internet {
    private val ARAMA_ANLARI = setOf(2_000L, 5_000L, 10_000L, 18_000L, 30_000L)
    const val YOK = "İnternete ulaşılamadı. iPhone'da Kişisel Erişim Noktası sayfasını açık tutup yeniden dene."

    fun varMi(c: Context): Boolean {
        val y = c.getSystemService(ConnectivityManager::class.java)
        return y.getNetworkCapabilities(y.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    /**
     * ZLink kendi agini acik tutarken Android Wi-Fi istegini geri cevirir ("only Settings can toggle wifi").
     * Sirayla: dogrudan acma, ZLink'in agini kapatip acma, en sonda Android'in Wi-Fi penceresi.
     */
    suspend fun wifiAc(c: Context): Boolean {
        if (Bekci.wifiAcikMi(c)) return true
        var yol = "dogrudan"
        var oldu = Bekci.wifiAc(c, true)
        if (!oldu) {
            yol = "ag_kapat"
            if (!Settings.System.canWrite(c)) yol = "ag_kapat_izinsiz"
            else runCatching { val y = c.getSystemService(ConnectivityManager::class.java); y.javaClass.getMethod("stopTethering", Int::class.javaPrimitiveType).invoke(y, 0) }
                .onFailure { Kayitci.olay("ag_kapat", "hata" to (it.cause ?: it).toString().take(140)) }
            if (Settings.System.canWrite(c)) for (i in 1..15) { delay(150); oldu = Bekci.wifiAc(c, true); if (oldu) break }
        }
        if (!oldu) {
            yol += "+pencere"
            val yardimci = YansitmaYardimci.hazirla(c)
            oldu = runCatching { c.startActivity(Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (oldu && yardimci != null) { yol += "+dokunus"; oldu = YansitmaYardimci.wifiAnahtari(c) }
        }
        Kayitci.olay("wifi_ac", "yol" to yol, "oldu" to oldu)
        return oldu
    }

    /** iPhone'un agi gec gorunebildigi icin beklerken arama tazelenir. */
    suspend fun bekle(c: Context, ms: Long): Boolean {
        val w = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        var g = 0L
        while (g < ms) {
            if (varMi(c)) return true
            // Android uygulamaya iki dakikada dort arama hakki verir; hepsi ilk saniyelere yayilir.
            @Suppress("DEPRECATION") if (g in ARAMA_ANLARI) runCatching { w.startScan(); w.reconnect() }
            delay(200); g += 200
        }
        return varMi(c)
    }

    /** Dugmelerin tek dokunusla isleyebilmesi icin bir kez verilen iki izin. */
    fun izinlerTamam(c: Context) = Settings.System.canWrite(c) && YansitmaYardimci.onayli(c)

    /** [don] verilirse is bitince CarPlay yeniden baglanir; guncelleme penceresinin onune gecmesin diye orada kullanilmaz. */
    suspend fun ile(c: Context, don: Boolean = false, yap: suspend () -> Unit): Boolean {
        if (varMi(c)) { yap(); return true }
        val benActim = !Bekci.wifiAcikMi(c)
        val bagliydi = Durum.akis.value.bagli
        Durum.ekran { copy(gonderiliyor = true, hata = null) }
        try {
            if (benActim) wifiAc(c)
            if (!bekle(c, 45_000)) return false
            yap()
            return true
        } finally {
            Durum.ekran { copy(gonderiliyor = false) }
            if (benActim) Bekci.wifiAc(c, false)
            if (don && benActim && bagliydi) KayitServisi.baslat(c, "is_bitti", KayitServisi.CARPLAY)
        }
    }
}
