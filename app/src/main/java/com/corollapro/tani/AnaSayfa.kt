package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Ana ekran ve butun sayfalari. Kontakta sistem bunu kendisi acar; CarPlay onune hicbir sey cikarmaz. */
class AnaSayfa : ComponentActivity() {
    private var onde by mutableStateOf(false)
    private var sayfa by mutableStateOf(Sayfa.EV)
    private var bolum by mutableStateOf(Bolum.GORUNUM)
    private var tema by mutableStateOf(Tema.CIZGI)
    private var bildiri by mutableStateOf<String?>(null)
    private var izinSurum by mutableIntStateOf(0)
    private var surusBolum by mutableStateOf(SurusBolum.CANLI)
    private var telefonBolum by mutableStateOf(TelefonBolum.TUSLAR)
    private var acilis by mutableStateOf(false)
    private var acilisHazir by mutableStateOf(false)
    private var izinSonrasi = Sayfa.EV
    private var izinGecildi = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Guvence.cokTekrar(this)) { guvenliEkran(); return }
        tema = Tema.oku(this)
        KayitServisi.baslat(this, "ana_ekran")
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { sayfa = Sayfa.EV }
        })
        val tercih = getSharedPreferences("tercih", MODE_PRIVATE)
        if (!tercih.getBoolean("karsilandi", false)) {
            tercih.edit().putBoolean("karsilandi", true).apply()
            if (!Izinler.anaEkranMi(this)) { sayfa = Sayfa.AYARLAR; bolum = Bolum.IZINLER }
        }
        yonlendir(intent)
        if (BuildConfig.DEBUG && intent.hasExtra("ornekKod")) Bakim.kodGoster(GitHub.Kod("ABCD-1234", "", "https://github.com/login/device", 5, 900))
        val islem = Islem(
            carplay = ::carplay,
            internet = { if (Durum.akis.value.internet) sayfa = Sayfa.INTERNET else if (Internet.izinlerTamam(this) || izinGecildi) internetBaslat() else izinSayfasi(Sayfa.INTERNET) },
            internetDene = ::internetBaslat,
            yansit = { zorla -> if (Durum.akis.value.yansiyor) ac(ZLINK, ZLINK_YOK) else if (zorla || Internet.izinlerTamam(this) || izinGecildi) yansitBaslat() else izinSayfasi(Sayfa.YANSIT) },
            zlink = { ac(ZLINK, ZLINK_YOK) },
            izinAyar = { Izinler.ayarYazmaAc(this) },
            izinYardimci = { if (!YansitmaYardimci.onayla(this)) Izinler.erisilebilirlikAc(this); izinSurum++ },
            izinBitti = { izinGecildi = true; if (izinSonrasi == Sayfa.YANSIT) yansitBaslat() else internetBaslat() },
            tus = ::medyaTusu, radyoSayfa = { f -> f(this) },
            radyo = { sayfa = Sayfa.RADYO; if (Radyo.hal.value.acik) Radyo.tazele(this) else Radyo.ac(this) },
            bluetooth = { ac("com.tw.bt", "Bluetooth uygulaması bulunamadı.") },
            // Bu ekranda arac ayarlari (geri vites sesi, acilis logosu) Android'in degil ureticinin sayfasindadir.
            ekranAyarlari = { if (!Bekci.ac(this, YansitmaYardimci.ARAC_AYARLARI)) runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } },
            sayfa = { sayfa = it; if (it == Sayfa.AYARLAR) bolumSec(Bolum.GORUNUM); if (it == Sayfa.SURUS) surusBolumSec(SurusBolum.CANLI) },
            surusBolum = ::surusBolumSec,
            telefonBolum = { telefonBolum = it },
            konumIzni = { requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 7) },
            bilgi = { Bekci.uygulamaAyari(this, it) },
            gecisIptal = { KayitServisi.baslat(this, "elle", KayitServisi.IPTAL) },
            bolum = ::bolumSec,
            uygulama = { ac(it, "Uygulama açılamadı."); sayfa = Sayfa.EV },
            uyari = ::uyari,
            tema = { tema = it; Tema.yaz(this, it) },
            telefon = { Gecis.telefonSec(this, it) },
            gonder = { KayitServisi.baslat(this, "elle", KayitServisi.GONDER) },
        )
        setContent {
            val d by Durum.akis.collectAsState()
            val b2 by Bakim.hal.collectAsState()
            TamOlcek {
                AnaSayfaEkrani(d, tema, sayfa, bolum, surusBolum, telefonBolum, bildiri, izinSurum, onde, islem)
                if (acilis) AcilisEkrani(d.geriVites || d.arama, { acilisHazir = true }) { acilis = false }
                b2.kod?.let { KodEkrani(it) { Bakim.vazgec() } }
            }
            LaunchedEffect(onde, d.kontaklar.lastOrNull()?.no, d.geriVites) {
                if (onde && Izinler.anaEkranMi(this@AnaSayfa)) {
                    // Telefon bu sirada arkada baglanir; acilis yalnizca goruntuyu bir bucuk saniye bekletir.
                    withTimeoutOrNull(1_500) { Durum.akis.first { it.gecmisTamam } }
                    withTimeoutOrNull(2_500) { snapshotFlow { !acilis || acilisHazir }.first { it } }
                    delay(50); Bekci.carplayBaslat(this@AnaSayfa, Durum.akis.value)
                }
            }
            // Telefon kanali yalnizca sayfa gorunurken ve CarPlay yokken dinlenir.
            (sayfa == Sayfa.TELEFON && onde && !d.bagli && d.gecis == null).let { v -> LaunchedEffect(v) { if (v) Telefon.ac(this@AnaSayfa) else Telefon.birak() } }
            LaunchedEffect(sayfa, tema, onde) { if (onde && !acilis) { delay(5_000); goruntuAl() } }
            LaunchedEffect(bildiri) { if (bildiri != null) { delay(4000); bildiri = null } }
        }
    }

    private fun yonlendir(i: Intent) {
        val b = i.getStringExtra(BOLUM)?.let { ad -> Bolum.entries.firstOrNull { it.name == ad } }
        if (b != null || i.component?.className?.endsWith(".AnaEkran") == true) { acilis = false; sayfa = Sayfa.AYARLAR; bolumSec(b ?: Bolum.BAGLANTI) }
    }

    private fun surusBolumSec(b: SurusBolum) { surusBolum = b; Yol.basla(this) }

    override fun onRequestPermissionsResult(kod: Int, izinler: Array<String>, sonuc: IntArray) { super.onRequestPermissionsResult(kod, izinler, sonuc); Yol.basla(this) }

    /** Kontagin basinda bir kez; CarPlay'i bekletmez, geri viteste ve aramada hic gorunmez. */
    private fun acilisBak() {
        val t = getSharedPreferences("tercih", MODE_PRIVATE)
        val n = Durum.nabizOku(this); val uyku = n.gecenMs - n.ayiktaMs
        if (t.getInt("acilisSayi", -1) == n.acilisSayisi && uyku - t.getLong("acilisUyku", 0) < 30_000) return
        t.edit().putInt("acilisSayi", n.acilisSayisi).putLong("acilisUyku", uyku).apply()
        val d = Durum.akis.value
        if (!t.getBoolean("acilis", true) || sayfa != Sayfa.EV || d.geriVites || d.arama || !GeriVites.cikildi()) return
        acilisHazir = false
        acilis = Durum.kontakTaze(this, n)
        Kayitci.olay("acilis", "gosterildi" to acilis)
    }

    /** Kendi sayfamizin gercek ekrandaki goruntusu, surum basina bir kez kayda eklenir. Telefon sayfasi alinmaz. */
    private fun goruntuAl() {
        if (sayfa !in listOf(Sayfa.EV, Sayfa.SURUS, Sayfa.RADYO, Sayfa.UYGULAMALAR) || Durum.akis.value.bagli) return
        val ad = (if (sayfa == Sayfa.EV) tema.name else sayfa.name).lowercase(Locale.ROOT)
        val t = getSharedPreferences("goruntu", MODE_PRIVATE)
        if (t.getInt(ad, 0) == BuildConfig.VERSION_CODE || window.decorView.width < 100) return
        val b = android.graphics.Bitmap.createBitmap(window.decorView.width, window.decorView.height, android.graphics.Bitmap.Config.ARGB_8888)
        runCatching { android.view.PixelCopy.request(window, b, { if (it == android.view.PixelCopy.SUCCESS) { t.edit().putInt(ad, BuildConfig.VERSION_CODE).apply(); Kayitci.goruntu(ad, b) } }, android.os.Handler(mainLooper)) }
    }

    private fun bolumSec(b: Bolum) { bolum = b; izinSurum++; if (b == Bolum.TELEFON) KayitServisi.baslat(this, "elle", KayitServisi.TELEFONLAR) }
    private fun izinSayfasi(sonra: Sayfa) { izinSonrasi = sonra; sayfa = Sayfa.IZIN; izinSurum++ }
    private fun internetBaslat() { sayfa = Sayfa.INTERNET; KayitServisi.baslat(this, "elle", KayitServisi.INTERNET) }
    private fun yansitBaslat() { sayfa = Sayfa.YANSIT; KayitServisi.baslat(this, "elle", KayitServisi.YANSIT) }

    private fun uyari(u: Uyari) {
        when (u) {
            Uyari.KIP -> ac(ZLINK, ZLINK_YOK)
            Uyari.TELEFON -> { Durum.ekran { copy(gecisOlmadi = false) }; telefonBolum = TelefonBolum.CIHAZLAR; sayfa = Sayfa.TELEFON }
            Uyari.BAKIM -> { sayfa = Sayfa.SURUS; surusBolumSec(SurusBolum.BAKIM) }
            Uyari.WIFI -> carplay()
            Uyari.GMS -> Bekci.uygulamaAyari(this, Bekci.GMS)
            Uyari.SURUM -> { sayfa = Sayfa.AYARLAR; bolumSec(Bolum.GUNCELLEME) }
            Uyari.INTERNET -> internetBaslat()
        }
    }

    /** ZLink'i one getirir; bagli degilse Wi-Fi'i kapatip telefonu da baglar. */
    private fun carplay() {
        sayfa = Sayfa.EV
        ac(ZLINK, ZLINK_YOK)
        if (!Durum.akis.value.bagli) KayitServisi.baslat(this, "elle", KayitServisi.CARPLAY)
    }

    override fun onResume() { super.onResume(); acilisBak(); onde = true; izinSurum++ }
    override fun onPause() { onde = false; super.onPause() }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); sayfa = Sayfa.EV; yonlendir(i) }

    private fun ac(paket: String, yoksa: String) { if (!Bekci.ac(this, paket)) bildiri = yoksa }

    private fun medyaTusu(kod: Int) {
        // Radyo calarken ayni dugmeler kanal degistirir.
        if (Radyo.hal.value.acik) return when (kod) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> Radyo.kanalDegis(this, true)
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Radyo.kanalDegis(this, false)
            else -> Radyo.kapat()
        }
        val ses = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val t = SystemClock.uptimeMillis()
        ses.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, kod, 0))
        ses.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, kod, 0))
    }

    /** Ana ekran art arda cokerse aracta ekransiz kalinmasin diye sade bir sayfa acilir. */
    private fun guvenliEkran() {
        val k = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(64, 48, 64, 48) }
        k.addView(TextView(this).apply { text = "Corolla Pro bir sorun yaşadı. Diğer uygulamalar buradan açılır."; textSize = 24f; setTextColor(-1) })
        fun dugme(s: String, f: () -> Unit) = k.addView(Button(this).apply { text = s; textSize = 24f; isAllCaps = false; setOnClickListener { runCatching(f) } }, ViewGroup.LayoutParams(520, 92))
        dugme("CarPlay") { Bekci.ac(this, ZLINK) }
        dugme("Ana ekranı yeniden dene") { Guvence.sifirla(this); recreate() }
        dugme("Ana ekran seçimini değiştir") { Izinler.anaEkranAc(this) }
        dugme("Ayarlar") { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        setContentView(k)
    }

    companion object {
        const val BOLUM = "bolum"
        private const val ZLINK_YOK = "ZLink bu ekranda bulunamadı."
    }
}

/** Art arda cokmeleri sayar; iki dakikada ucuncu cokmede sade ekran devreye girer. */
object Guvence {
    private fun p(c: Context) = c.getSharedPreferences("guvence", Context.MODE_PRIVATE)
    fun cokme(c: Context) {
        val t = System.currentTimeMillis()
        val l = (p(c).getString("an", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() } + t).filter { t - it in 0..120_000 }
        p(c).edit().putString("an", l.joinToString(",")).commit()
    }
    fun cokTekrar(c: Context): Boolean {
        val t = System.currentTimeMillis()
        return p(c).getString("an", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }.count { t - it in 0..120_000 } >= 3
    }
    fun sifirla(c: Context) = p(c).edit().clear().apply()
}

internal enum class Tema(val ad: String, val geceSahne: Int, val gunduzSahne: Int, val eski: EskiRenk? = null) {
    CIZGI("Çizgi", R.drawable.cizgi_gece, R.drawable.cizgi_gunduz),
    KOKPIT("Kokpit", R.drawable.kokpit_gece, R.drawable.kokpit_gunduz),
    STOP("Stop", R.drawable.stop_gece, R.drawable.stop_gunduz),
    STUDYO(
        "Stüdyo", R.drawable.studyo_gece, R.drawable.studyo_gunduz,
        EskiRenk(RedHat, eskiGece(0xFFB4BEC7, 0xD1282F37, 0xFFF4F6F8, 0xFF0E1216, 0xFF0B0D10), eskiGunduz(0xFF12171B, 0xFF3F4A53, 0xD9FFFFFF, 0xB8FFFFFF, 0xFF12171B, 0xFFDDE2E6)),
    ),
    UFUK(
        "Ufuk", R.drawable.ufuk_gece, R.drawable.ufuk_gunduz,
        EskiRenk(
            FontFamily(Font(R.font.manrope_ince, FontWeight.Light), Font(R.font.manrope_orta, FontWeight.Medium), Font(R.font.manrope_kalin, FontWeight.SemiBold)),
            eskiGece(0xFFD3D4E2, 0xCC2A2D45, 0xFFFFD3A6, 0xFF2B1A12, 0xFF2A3A5C), eskiGunduz(0xFF0E2230, 0xFF1F3847, 0xCCFFFFFF, 0xB8FFFFFF, 0xFF12384D, 0xFFB7D0E1),
        ),
    ),
    FAR(
        "Far", R.drawable.far_gece, R.drawable.far_gunduz,
        EskiRenk(
            FontFamily(Font(R.font.urbanist_ince, FontWeight.Light), Font(R.font.urbanist_orta, FontWeight.Medium), Font(R.font.urbanist_kalin, FontWeight.SemiBold)),
            eskiGece(0xFFAEBAC6, 0xEB14191F, 0xFFC9E3FF, 0xFF0B1825, 0xFF0A0C0F, 0xC2141A21), eskiGunduz(0xFF0F161C, 0xFF44515C, 0xF0FFFFFF, 0x24173A57, 0xFF173A57, 0xFFE3E8EB, 0xD9FFFFFF),
        ),
    );

    companion object {
        // "tema" anahtari 0.5'e kadarki secimi tutar; yeni tasarimlar bir kez kendiliginden gorunsun diye ayri anahtar kullanilir.
        private fun p(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
        fun oku(c: Context) = entries.firstOrNull { it.name == p(c).getString("ev", null) } ?: CIZGI
        fun yaz(c: Context, t: Tema) = p(c).edit().putString("ev", t.name).apply()
    }
}

internal enum class Sayfa { EV, UYGULAMALAR, YANSIT, INTERNET, RADYO, SURUS, TELEFON, IZIN, AYARLAR }

internal class Islem(
    val carplay: () -> Unit, val internet: () -> Unit, val internetDene: () -> Unit, val yansit: (Boolean) -> Unit, val zlink: () -> Unit,
    val izinAyar: () -> Unit, val izinYardimci: () -> Unit, val izinBitti: () -> Unit, val tus: (Int) -> Unit, val radyo: () -> Unit,
    val bluetooth: () -> Unit, val ekranAyarlari: () -> Unit, val radyoSayfa: ((Context) -> Unit) -> Unit, val sayfa: (Sayfa) -> Unit, val bolum: (Bolum) -> Unit,
    val uygulama: (String) -> Unit, val uyari: (Uyari) -> Unit, val tema: (Tema) -> Unit, val telefon: (String) -> Unit, val gonder: () -> Unit,
    val surusBolum: (SurusBolum) -> Unit, val telefonBolum: (TelefonBolum) -> Unit, val konumIzni: () -> Unit, val bilgi: (String) -> Unit,
    val gecisIptal: () -> Unit,
)

/** Tasarim 720 birim yukseklige gore cizilir; sistem cubugu yer kaplarsa her sey ayni oranda kuculur. Yazi olcegi 1 sayilir. */
@Composable
internal fun TamOlcek(icerik: @Composable BoxScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val en = constraints.maxWidth; val boy = constraints.maxHeight
    LaunchedEffect(en, boy) { Kayitci.olay("olcu", "en" to en, "boy" to boy) }
    CompositionLocalProvider(LocalDensity provides Density(minOf(boy / 720f, en / 1280f).coerceAtLeast(.3f), 1f)) { Box(Modifier.fillMaxSize(), content = icerik) }
}

@Composable
internal fun AnaSayfaEkrani(d: Durum.Ekran, tema: Tema, sayfa: Sayfa, bolum: Bolum, surusBolum: SurusBolum, telefonBolum: TelefonBolum, bildiri: String?, izinSurum: Int, onde: Boolean, i: Islem) {
    var simdi by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Ekran arkadayken saat de durur. Kontakta saat sonradan duzeltilebildigi icin uzun uyunmaz; yalnizca dakika degisince yeniden cizilir.
    LaunchedEffect(onde) { while (onde) { val t = System.currentTimeMillis(); if (t / 60_000 != simdi / 60_000) simdi = t; delay(minOf(3_000, 60_000 - t % 60_000 + 20)) } }
    val dakika = simdi / 60_000
    val gunduz = remember(dakika) { Calendar.getInstance(TimeZone.getTimeZone("GMT+3")).run { Karar.gunduzMu(get(Calendar.DAY_OF_YEAR), get(Calendar.HOUR_OF_DAY) + get(Calendar.MINUTE) / 60.0) } }
    val saat = remember(dakika) { SimpleDateFormat("HH:mm", Locale.US).format(Date(simdi)) }
    val tarih = remember(dakika) { SimpleDateFormat("d MMMM EEEE", Locale("tr")).format(Date(simdi)) }
    val p = if (gunduz && sayfa != Sayfa.RADYO) Gunduz else Gece
    val sahne = if (gunduz) tema.gunduzSahne else tema.geceSahne
    val hiz = if (sayfa == Sayfa.EV && tema.eski == null) tazeHiz(onde) else null
    val durum = durumYazisi(d, SystemClock.elapsedRealtime())
    val serit: @Composable (Modifier) -> Unit = { m -> uyariBilgisi(d, bildiri)?.let { (s, dugme, u) -> UyariSeridi(s, dugme, m) { u?.let(i.uyari) } } }
    if (sayfa == Sayfa.EV) when (tema) {
        Tema.CIZGI -> return EvCizgi(d, p, sahne, saat, tarih, carplayYazisi(d, SystemClock.elapsedRealtime()), hiz, i, serit)
        Tema.STOP -> return EvStop(d, p, sahne, saat, tarih, carplayYazisi(d, SystemClock.elapsedRealtime()), hiz, i, serit)
        Tema.KOKPIT -> Unit
        else -> return EskiEv(d, tema, gunduz, saat, tarih, i, serit)
    }
    Column(Modifier.fillMaxSize().background(p.zemin)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (sayfa) {
                Sayfa.EV -> EvKokpit(d, p, sahne, saat, tarih, durum, hiz, i, serit)
                Sayfa.UYGULAMALAR -> Cekmece(p, i.uygulama, i.bilgi)
                Sayfa.SURUS -> SurusSayfasi(p, surusBolum, onde, i)
                Sayfa.TELEFON -> TelefonSayfasi(d, p, telefonBolum, i)
                Sayfa.YANSIT -> YansitSayfasi(d, p, i)
                Sayfa.INTERNET -> InternetSayfasi(d, p, i)
                Sayfa.RADYO -> RadyoSayfasi(p, i)
                Sayfa.IZIN -> IzinSayfasi(p, izinSurum, i)
                Sayfa.AYARLAR -> AyarlarSayfasi(d, p, gunduz, tema, bolum, izinSurum, i)
            }
        }
        Cubuk(d, p, sayfa, i)
    }
}

/** Farlari yanarak acilan karsilama; iki resim arasinda tek gecis oldugu icin ekrani yormaz. */
@Composable
private fun AcilisEkrani(kapat: Boolean, hazir: () -> Unit, bitti: () -> Unit) {
    val far = remember { androidx.compose.animation.core.Animatable(0f) }; val perde = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(kapat) {
        if (kapat) { bitti(); return@LaunchedEffect }
        delay(250); far.animateTo(1f, androidx.compose.animation.core.tween(450)); delay(800); hazir()
        // CarPlay acilirsa bu sayfa arkada kalir; acilmazsa yumusakca ana ekrana gecer.
        delay(700); perde.animateTo(0f, androidx.compose.animation.core.tween(300)); bitti()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = perde.value }.background(androidx.compose.ui.graphics.Color(0xFF0C0F12))) {
        for ((r, a) in listOf(R.drawable.baglaniyor_sonuk to 1f, R.drawable.baglaniyor to -1f)) androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(r), null, Modifier.fillMaxSize().graphicsLayer { alpha = if (a < 0) far.value else a }, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Yz("Corolla", 46, Gece.yazi, FontWeight.Light, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 84.dp).graphicsLayer { alpha = far.value }, baslik = true, harf = 6f)
    }
}

/** Ana ekranda gosterilecek tek uyari: metin, dugme ve ne yapacagi. */
internal fun uyariBilgisi(d: Durum.Ekran, bildiri: String?): Triple<String, String?, Uyari?>? {
    if (bildiri != null) return Triple(bildiri, null, null)
    val sakin = d.bagli || d.yansitma || d.gecis != null || d.gonderiliyor
    return when (val u = Karar.uyari(sakin, d.zlinkKip, d.wifiAcik && !d.internet, d.gmsBozuk, d.gecisOlmadi && !d.internet)) {
        Uyari.KIP -> Triple("ZLink yansıtma kipinde, CarPlay bağlanmaz. ZLink'te CarPlay'i seç.", "ZLink'i aç", u)
        Uyari.TELEFON -> Triple("Telefon bağlanmadı. Bluetooth listesinden seçebilirsin.", "Listeyi aç", u)
        Uyari.WIFI -> Triple("Ekranın Wi-Fi'ı açık. CarPlay'in bağlanmasını engeller.", "CarPlay'e geç", u)
        Uyari.GMS -> Triple("Google Play Hizmetleri yine çöküyor. Açılan sayfada güncellemelerini kaldır.", "Sayfayı aç", u)
        else -> when {
            sakin -> null
            d.hata == Internet.YOK -> Triple("İnternete ulaşılamadı. iPhone'da Kişisel Erişim Noktası sayfasını aç.", "Yeniden dene", Uyari.INTERNET)
            d.bakimYakin != null -> Triple("${d.bakimYakin}: zamanı yaklaştı.", "Aç", Uyari.BAKIM)
            d.yeniSurum != null -> Triple("Yeni sürüm hazır: ${d.yeniSurum.ad}", "Aç", Uyari.SURUM)
            else -> null
        }
    }
}
