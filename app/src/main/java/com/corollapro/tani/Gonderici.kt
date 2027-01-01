package com.corollapro.tani

import android.content.Context
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean

/** Internet varken ve CarPlay acik degilken bekleyen dosyalari gizli depoya yollar. */
class Gonderici(private val c: Context, private val git: GitHub) {
    private val mesgul = AtomicBoolean(false)
    private var sonDeneme = 0L

    companion object {
        private fun p(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
        fun otomatik(c: Context) = p(c).getBoolean("otoGonder", false)
        fun otomatikAyarla(c: Context, v: Boolean) = p(c).edit().putBoolean("otoGonder", v).apply()
    }

    private fun internet() = Internet.varMi(c)

    /** Tek dokunusla gonderim: gerekirse Wi-Fi'i acar, is bitince CarPlay icin yeniden kapatir. */
    suspend fun wifiIleGonder() {
        val oldu = Internet.ile(c, don = true) {
            gonder(true)
            delay(2000)
            for (i in 1..180) { if (!mesgul.get()) break; delay(1000) }
        }
        if (!oldu) Durum.ekran { copy(hata = Internet.YOK) }
    }

    fun gonder(elle: Boolean) {
        val d = Durum.akis.value
        Durum.ekran { copy(bekleyen = Kayitci.bekleyenler().size) }
        if (!git.bagli) return
        // Kayitlar yalnizca surucu istediginde gider; kendiliginden gonderim istege baglidir.
        if (!elle && !otomatik(c)) return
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
                    Kayitci.metinDosyasi("ozet.json", Durum.ozet())
                    while (Kayitci.paket() != null) Unit
                    // Yarim kalan onceki paket varsa o da gider; her paket depoda tek kayittir.
                    for (f in Kayitci.paketler()) {
                        val gun = f.name.take(8).let { "${it.take(4)}-${it.substring(4, 6)}-${it.drop(6)}" }
                        git.gonder("kayitlar/$gun/${f.name}", f.readBytes(), "Kayit ${f.name}")
                        f.delete()
                    }
                    Durum.ekran { copy(bekleyen = 0) }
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
