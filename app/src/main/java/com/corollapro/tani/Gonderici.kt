package com.corollapro.tani

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.util.concurrent.atomic.AtomicBoolean

/** Internet varken ve CarPlay acik degilken bekleyen dosyalari gizli depoya yollar. */
class Gonderici(private val c: Context, private val git: GitHub) {
    private val mesgul = AtomicBoolean(false)
    private var sonDeneme = 0L

    private fun internet(): Boolean {
        val y = c.getSystemService(ConnectivityManager::class.java)
        return y.getNetworkCapabilities(y.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    /** Tek dokunusla gonderim: gerekirse Wi-Fi'i acar, is bitince CarPlay icin yeniden kapatir. */
    suspend fun wifiIleGonder() {
        if (internet()) return gonder(true)
        val d = Durum.akis.value
        if (d.kontaklar.lastOrNull()?.bagli == true || d.apAcik) {
            Durum.ekran { copy(hata = "Gönderim CarPlay'i koparır. Önce CarPlay'den çık ya da telefonu uzaklaştır.") }
            return
        }
        Durum.ekran { copy(gonderiliyor = true, hata = null) }
        Kayitci.olay("gonderim_wifi", "acildi" to Bekci.wifiAc(c, true))
        try {
            for (i in 1..45) { if (internet()) break; kotlinx.coroutines.delay(1000) }
            Durum.ekran { copy(gonderiliyor = false) }
            if (!internet()) { Durum.ekran { copy(hata = "İnternete ulaşılamadı. iPhone'da Kişisel Erişim Noktası sayfasını açıp yeniden dene.") }; return }
            gonder(true)
            kotlinx.coroutines.delay(2000)
            for (i in 1..180) { if (!mesgul.get()) break; kotlinx.coroutines.delay(1000) }
        } finally {
            Durum.ekran { copy(gonderiliyor = false) }
            if (Bekci.wifiKapatAcik(c)) Bekci.wifiAc(c, false)
        }
    }

    fun gonder(elle: Boolean) {
        val d = Durum.akis.value
        Durum.ekran { copy(bekleyen = Kayitci.bekleyenler().size) }
        if (!git.bagli) return
        if (!elle && (d.zlinkOnde || d.kontaklar.lastOrNull()?.bagli == true)) return
        if (!internet()) { if (elle) Durum.ekran { copy(hata = "İnternet yok. Kayıtlar sırada bekliyor.") }; return }
        // Otomatik gonderim en az on bes dakikada bir acik dosyayi da kapatir.
        if (!elle && Kayitci.bekleyenler().isEmpty() && System.currentTimeMillis() - sonDeneme < 15 * 60_000) return
        if (!mesgul.compareAndSet(false, true)) return
        sonDeneme = System.currentTimeMillis()
        Kayitci.olay("gonderim", "elle" to elle)
        Kayitci.parcala {
            Thread({
                try {
                    Durum.ekran { copy(gonderiliyor = true, hata = null) }
                    for (f in Kayitci.bekleyenler()) {
                        val gun = f.name.take(8).let { "${it.take(4)}-${it.substring(4, 6)}-${it.drop(6)}" }
                        git.gonder("kayitlar/$gun/${f.name}", f.readBytes(), "Kayit ${f.name}")
                        f.delete()
                        Durum.ekran { copy(bekleyen = Kayitci.bekleyenler().size) }
                    }
                    git.gonder("ozet.json", Durum.ozet().toByteArray(), "Ozet guncellendi", uzerineYaz = true)
                    Durum.gonderildi(c)
                } catch (_: BaglantiGerekli) {
                    Durum.ekran { copy(hata = "GitHub bağlantısını yenilemen gerekiyor.") }
                } catch (e: Exception) {
                    Kayitci.olay("gonderim_hatasi", "hata" to e.toString().take(200))
                    Durum.ekran { copy(hata = "Gönderilemedi, kayıtlar sırada. Sonra yeniden denenecek.") }
                } finally {
                    Durum.ekran { copy(gonderiliyor = false) }
                    mesgul.set(false)
                }
            }, "gonderici").start()
        }
    }
}
