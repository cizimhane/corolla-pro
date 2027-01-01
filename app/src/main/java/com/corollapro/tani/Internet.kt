package com.corollapro.tani

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.delay

/** Ekranin Wi-Fi'ini yalnizca istenen is suresince acar. Kullanici dugmeye bastiginda calisir, CarPlay bu surede kopar. */
object Internet {
    const val YOK = "İnternete ulaşılamadı. iPhone'da Kişisel Erişim Noktası sayfasını açık tutup yeniden dene."

    fun varMi(c: Context): Boolean {
        val y = c.getSystemService(ConnectivityManager::class.java)
        return y.getNetworkCapabilities(y.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    suspend fun ile(c: Context, yap: suspend () -> Unit): Boolean {
        if (varMi(c)) { yap(); return true }
        val benActim = !Bekci.wifiAcikMi(c)
        Durum.ekran { copy(gonderiliyor = true, hata = null) }
        if (benActim) Kayitci.olay("internet_ac", "oldu" to Bekci.wifiAc(c, true))
        try {
            for (i in 1..45) { if (varMi(c)) break; delay(1000) }
            if (!varMi(c)) return false
            yap()
            return true
        } finally {
            Durum.ekran { copy(gonderiliyor = false) }
            if (benActim) Bekci.wifiAc(c, false)
        }
    }
}
