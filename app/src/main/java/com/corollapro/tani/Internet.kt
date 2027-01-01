package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import kotlinx.coroutines.delay

/** Ekranin Wi-Fi'ini yalnizca istenen is suresince acar. Kullanici dugmeye bastiginda calisir, CarPlay bu surede kopar. */
object Internet {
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
            runCatching { val y = c.getSystemService(ConnectivityManager::class.java); y.javaClass.getMethod("stopTethering", Int::class.javaPrimitiveType).invoke(y, 0) }
                .onFailure { Kayitci.olay("ag_kapat", "hata" to (it.cause ?: it).toString().take(140)) }
            for (i in 1..12) { delay(200); if (!Durum.akis.value.apAcik) { oldu = Bekci.wifiAc(c, true); if (oldu) break } }
        }
        if (!oldu) {
            yol = "pencere"
            oldu = runCatching { c.startActivity(Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        Kayitci.olay("wifi_ac", "yol" to yol, "oldu" to oldu)
        return oldu
    }

    suspend fun bekle(c: Context, ms: Long): Boolean { var g = 0L; while (g < ms) { if (varMi(c)) return true; delay(200); g += 200 }; return varMi(c) }

    suspend fun ile(c: Context, yap: suspend () -> Unit): Boolean {
        if (varMi(c)) { yap(); return true }
        val benActim = !Bekci.wifiAcikMi(c)
        Durum.ekran { copy(gonderiliyor = true, hata = null) }
        try {
            if (benActim) wifiAc(c)
            if (!bekle(c, 45_000)) return false
            yap()
            return true
        } finally {
            Durum.ekran { copy(gonderiliyor = false) }
            if (benActim) Bekci.wifiAc(c, false)
        }
    }
}
