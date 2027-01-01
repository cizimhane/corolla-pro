package com.corollapro.tani

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Guncelleme ve GitHub girisi. Ayarlar sayfasi kapansa da isini bitirir. */
object Bakim {
    data class Hal(val mesaj: String? = null, val kod: GitHub.Kod? = null, val mesgul: Boolean = false)

    val hal = MutableStateFlow(Hal())
    private val kapsam = MainScope()
    private var giris: Job? = null

    private fun yaz(m: String?) { hal.value = hal.value.copy(mesaj = m) }
    private fun gitHub(c: Context) = (c.applicationContext as TaniUygulamasi).gitHub
    fun bagli(c: Context) = gitHub(c).bagli

    /** Ilk dokunus denetler, yeni surum varsa ikinci dokunus indirip Android'in kurma penceresini acar. */
    fun guncelle(c: Context) {
        if (hal.value.mesgul) return
        hal.value = hal.value.copy(mesgul = true, mesaj = null)
        kapsam.launch {
            try {
                if (!Internet.varMi(c)) yaz("İnternete bağlanılıyor. CarPlay kısa süre kopar.")
                val baglandi = Internet.ile(c) {
                    val s = Durum.akis.value.yeniSurum
                    if (s != null) { yaz("Sürüm ${s.ad} indiriliyor."); val f = withContext(Dispatchers.IO) { Guncelleme.indir(c, s) }; yaz("Açılan pencerede Güncelle'ye dokun."); Guncelleme.kur(c, f) }
                    else {
                        val y = withContext(Dispatchers.IO) { Guncelleme.denetle() }
                        Durum.ekran { copy(yeniSurum = y) }
                        yaz(if (y == null) "En son sürümü kullanıyorsun." else "Sürüm ${y.ad} hazır. ${y.notlar}")
                    }
                }
                if (!baglandi) yaz(Internet.YOK)
            } catch (e: Exception) {
                Kayitci.olay("guncelleme_hatasi", "hata" to e.toString().take(160))
                yaz("Güncelleme tamamlanamadı. İnternet bağlantısını kontrol edip yeniden dene.")
            } finally { hal.value = hal.value.copy(mesgul = false) }
        }
    }

    fun kodGoster(k: GitHub.Kod?) { hal.value = hal.value.copy(kod = k) }
    fun vazgec() { giris?.cancel(); kodGoster(null) }

    fun githubBaglan(c: Context) {
        giris?.cancel(); yaz(null)
        giris = kapsam.launch {
            try {
                val g = gitHub(c)
                val k = withContext(Dispatchers.IO) { g.kodIste() }
                kodGoster(k)
                var aralik = k.aralikSn
                val bitis = System.currentTimeMillis() + k.omurSn * 1000L
                while (System.currentTimeMillis() < bitis) {
                    delay(aralik * 1000L + 500)
                    // Anlik internet kesintisi girisi iptal etmesin.
                    when (val y = runCatching { withContext(Dispatchers.IO) { g.sor(k) } }.getOrDefault(GitHub.Yanit.Bekle)) {
                        GitHub.Yanit.Bekle -> Unit
                        is GitHub.Yanit.Yavasla -> aralik = y.aralikSn
                        GitHub.Yanit.Tamam -> { kodGoster(null); yaz("GitHub bağlandı."); KayitServisi.baslat(c, "elle", KayitServisi.GONDER); return@launch }
                        is GitHub.Yanit.Hata -> { kodGoster(null); yaz("Bağlantı tamamlanmadı (${y.neden}). Yeniden dene."); return@launch }
                    }
                }
                kodGoster(null); yaz("Kodun süresi doldu. Yeni kod al.")
            } catch (e: java.io.IOException) {
                kodGoster(null); yaz("İnternete ulaşılamadı. Önce İnternet'e dokun, sonra yeniden dene.")
            }
        }
    }
}
