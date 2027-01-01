package com.corollapro.tani

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AnaEkran : ComponentActivity() {
    private val kapsam: CoroutineScope = MainScope()
    private val gitHub get() = (application as TaniUygulamasi).gitHub
    private var yenile by mutableIntStateOf(0)
    private var kod by mutableStateOf<GitHub.Kod?>(null)
    private var mesaj by mutableStateOf<String?>(null)
    private var surum by mutableStateOf<Surum?>(null)
    private var guncelleniyor by mutableStateOf(false)
    private var giris: Job? = null
    private val konumIste = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { yenile++; KayitServisi.baslat(this, "izin") }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        KayitServisi.baslat(this, "ekran")
        if (BuildConfig.DEBUG && intent.hasExtra("ornekKod")) kod = GitHub.Kod("ABCD-1234", "", "https://github.com/login/device", 5, 900)
        setContent {
            val d by Durum.akis.collectAsState()
            TaniEkrani(
                durum = d, adimlar = adimlar(yenile), kod = kod, mesaj = mesaj, surum = surum, guncelleniyor = guncelleniyor,
                gonder = { mesaj = null; KayitServisi.baslat(this, "elle", KayitServisi.GONDER) },
                guncelle = ::guncelle, wifi = { Izinler.wifiAc(this) },
                gelistirici = { runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }.onFailure { mesaj = "Bu ekranda geliştirici sayfası açılmıyor." } },
                kodKapat = { giris?.cancel(); kod = null },
            )
        }
    }

    override fun onResume() { super.onResume(); yenile++ }
    override fun onDestroy() { kapsam.cancel(); super.onDestroy() }

    private fun atlandi(no: Int) = getPreferences(MODE_PRIVATE).getBoolean("atla$no", false)
    private fun atla(no: Int) { getPreferences(MODE_PRIVATE).edit().putBoolean("atla$no", true).apply(); yenile++ }

    private fun adimlar(@Suppress("UNUSED_PARAMETER") tetik: Int): List<Adim> = listOf(
        Adim("Kullanım erişimi", "ZLink'in ne zaman açıldığını görmek için gerekli. Açılan listede Corolla Tanı'yı seçip izni aç.", "İzin sayfasını aç", Izinler.kullanim(this) || SistemKaydi.izinVar(this), atlandi(0), { Izinler.kullanimAc(this) }, { atla(0) }),
        Adim("Arka planda çalışma", "Kayıt yarıda kesilmesin diye pil kısıtlamasını kaldır.", "İzin ver", Izinler.pil(this), atlandi(1), { Izinler.pilAc(this) }, { atla(1) }),
        Adim("GPS ölçümü", "Yalnızca uydu sayısı ve doğruluk ölçülür. Nerede olduğun kaydedilmez.", "İzin ver", Izinler.konum(this), atlandi(2), { konumIste.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, { atla(2) }),
        Adim("GitHub bağlantısı", "Kayıtlar yalnızca senin gizli deponuna gider. Ekranda çıkan kodu iPhone'dan gireceksin.", "Kodu göster", gitHub.bagli, atlandi(3), ::baglan, { atla(3) }),
    )

    private fun baglan() {
        giris?.cancel()
        mesaj = null
        giris = kapsam.launch {
            try {
                val k = withContext(Dispatchers.IO) { gitHub.kodIste() }
                kod = k
                var aralik = k.aralikSn
                val bitis = System.currentTimeMillis() + k.omurSn * 1000L
                while (System.currentTimeMillis() < bitis) {
                    delay(aralik * 1000L + 500)
                    // Anlik internet kesintisi girisi iptal etmesin.
                    when (val y = runCatching { withContext(Dispatchers.IO) { gitHub.sor(k) } }.getOrDefault(GitHub.Yanit.Bekle)) {
                        GitHub.Yanit.Bekle -> Unit
                        is GitHub.Yanit.Yavasla -> aralik = y.aralikSn
                        GitHub.Yanit.Tamam -> { kod = null; yenile++; mesaj = "GitHub bağlandı."; KayitServisi.baslat(this@AnaEkran, "elle", KayitServisi.GONDER); return@launch }
                        is GitHub.Yanit.Hata -> { kod = null; mesaj = "Bağlantı tamamlanmadı (${y.neden}). Yeniden dene."; return@launch }
                    }
                }
                kod = null; mesaj = "Kodun süresi doldu. Yeni kod al."
            } catch (e: java.io.IOException) {
                kod = null; mesaj = "İnternete ulaşılamadı. Ekranı Wi-Fi'a bağlayıp yeniden dene."
            }
        }
    }

    private fun guncelle() {
        if (guncelleniyor) return
        guncelleniyor = true; mesaj = null
        kapsam.launch {
            try {
                val s = surum ?: withContext(Dispatchers.IO) { Guncelleme.denetle() }
                if (s == null) mesaj = "En son sürümü kullanıyorsun (${BuildConfig.VERSION_NAME})."
                else if (surum == null) { surum = s; mesaj = "Sürüm ${s.ad} hazır. ${s.notlar}" }
                else { val f = withContext(Dispatchers.IO) { Guncelleme.indir(this@AnaEkran, s) }; Guncelleme.kur(this@AnaEkran, f) }
            } catch (e: Exception) {
                mesaj = "Güncelleme denetlenemedi. İnternet bağlantısını kontrol et."
            } finally {
                guncelleniyor = false
            }
        }
    }
}
