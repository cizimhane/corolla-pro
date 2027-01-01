package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Studyo tasarimli ana ekran. Kontakta sistem bunu kendisi acar; CarPlay onune hicbir sey cikarmaz. */
class AnaSayfa : ComponentActivity() {
    private var onde by mutableStateOf(false)
    private var sayfa by mutableStateOf(Sayfa.EV)
    private var tema by mutableStateOf(Tema.STUDYO)
    private var bildiri by mutableStateOf<String?>(null)
    private var izinSurum by mutableStateOf(0)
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
        val islem = Islem(
            carplay = ::carplay,
            internet = { if (Internet.izinlerTamam(this) || izinGecildi) { sayfa = Sayfa.EV; KayitServisi.baslat(this, "elle", KayitServisi.INTERNET) } else izinSayfasi(Sayfa.EV) },
            izinAyar = { Izinler.ayarYazmaAc(this) },
            izinYardimci = { if (!YansitmaYardimci.onayla(this)) Izinler.erisilebilirlikAc(this); izinSurum++ },
            izinBitti = { izinGecildi = true; sayfa = Sayfa.EV; KayitServisi.baslat(this, "elle", if (izinSonrasi == Sayfa.YANSIT) KayitServisi.YANSIT else KayitServisi.INTERNET) },
            tus = ::medyaTusu, radyoSayfa = { f -> f(this) },
            radyo = { sayfa = Sayfa.RADYO; if (Radyo.hal.value.acik) Radyo.tazele(this) else Radyo.ac(this) },
            bluetooth = { ac("com.tw.bt", "Bluetooth uygulaması bulunamadı.") },
            ayarlar = { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } },
            tani = { startActivity(Intent(this, AnaEkran::class.java)) },
            sayfa = { sayfa = it; if (it == Sayfa.GORUNUM) KayitServisi.baslat(this, "elle", KayitServisi.TELEFONLAR) },
            uygulama = { ac(it, "Uygulama açılamadı."); sayfa = Sayfa.EV },
            yansit = { zorla -> if (zorla || Internet.izinlerTamam(this)) { sayfa = Sayfa.EV; KayitServisi.baslat(this, "elle", KayitServisi.YANSIT) } else izinSayfasi(Sayfa.YANSIT) },
            uyari = { u ->
                when (u) {
                    Uyari.KIP -> ac(ZLINK, "ZLink bu ekranda bulunamadı.")
                    Uyari.TELEFON -> { Durum.ekran { copy(gecisOlmadi = false) }; ac("com.tw.bt", "Bluetooth uygulaması bulunamadı.") }
                    Uyari.WIFI -> carplay()
                    Uyari.GMS -> Bekci.uygulamaAyari(this, Bekci.GMS)
                }
            },
            tema = { tema = it; Tema.yaz(this, it) },
            telefon = { Gecis.telefonSec(this, it) },
        )
        setContent {
            val d by Durum.akis.collectAsState()
            SabitOlcek { AnaSayfaEkrani(d, tema, sayfa, bildiri, izinSurum, islem) }
            LaunchedEffect(onde, d.kontaklar.lastOrNull()?.no, d.geriVites) {
                if (onde && Izinler.anaEkranMi(this@AnaSayfa)) { delay(700); Bekci.carplayBaslat(this@AnaSayfa, Durum.akis.value) }
            }
            LaunchedEffect(bildiri) { if (bildiri != null) { delay(4000); bildiri = null } }
        }
    }

    private fun izinSayfasi(sonra: Sayfa) { izinSonrasi = sonra; sayfa = Sayfa.IZIN }

    /** ZLink'i one getirir; bagli degilse Wi-Fi'i kapatip telefonu da baglar. */
    private fun carplay() {
        sayfa = Sayfa.EV
        ac(ZLINK, "ZLink bu ekranda bulunamadı.")
        if (Durum.akis.value.kontaklar.lastOrNull()?.bagli != true) KayitServisi.baslat(this, "elle", KayitServisi.CARPLAY)
    }

    override fun onResume() { super.onResume(); onde = true; izinSurum++ }
    override fun onPause() { onde = false; super.onPause() }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); sayfa = Sayfa.EV }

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

internal class Renk(
    val yazi: Color, val ikincil: Color, val cam: Color, val hap: Color, val ana: Color, val anaYazi: Color, val cizgi: Color,
    val uyari: Color, val uyariYazi: Color, val uyariUstu: Color, val zemin: Color, val saat: FontWeight, val serit: Color = Color.Transparent,
)

private val UyariGece = Triple(Color(0xF03A2E16), Color(0xFFFFE2A8), Color(0xFF2B1F06))
private val UyariGunduz = Triple(Color(0xF5F8DFA8), Color(0xFF3A2400), Color(0xFFFFF4DC))

private fun gece(ikincil: Long, cam: Long, ana: Long, anaYazi: Long, zemin: Long, serit: Long = 0) = Renk(
    Color(0xFFF4F6F8), Color(ikincil), Color(cam), Color(0x24FFFFFF), Color(ana), Color(anaYazi), Color(0x2EFFFFFF),
    UyariGece.first, UyariGece.second, UyariGece.third, Color(zemin), FontWeight.Light, Color(serit),
)

private fun gunduz(yazi: Long, ikincil: Long, cam: Long, hap: Long, ana: Long, zemin: Long, serit: Long = 0) = Renk(
    Color(yazi), Color(ikincil), Color(cam), Color(hap), Color(ana), Color.White, Color(0x33141E28),
    UyariGunduz.first, UyariGunduz.second, UyariGunduz.third, Color(zemin), FontWeight.Medium, Color(serit),
)

internal enum class Tema(val ad: String, val geceSahne: Int, val gunduzSahne: Int, val yazi: FontFamily, val gece: Renk, val gunduz: Renk) {
    STUDYO(
        "Stüdyo", R.drawable.studyo_gece, R.drawable.studyo_gunduz, RedHat,
        gece(0xFFB4BEC7, 0xD1282F37, 0xFFF4F6F8, 0xFF0E1216, 0xFF0B0D10), gunduz(0xFF12171B, 0xFF3F4A53, 0xD9FFFFFF, 0xB8FFFFFF, 0xFF12171B, 0xFFDDE2E6),
    ),
    UFUK(
        "Ufuk", R.drawable.ufuk_gece, R.drawable.ufuk_gunduz,
        FontFamily(Font(R.font.manrope_ince, FontWeight.Light), Font(R.font.manrope_orta, FontWeight.Medium), Font(R.font.manrope_kalin, FontWeight.SemiBold)),
        gece(0xFFD3D4E2, 0xCC2A2D45, 0xFFFFD3A6, 0xFF2B1A12, 0xFF2A3A5C), gunduz(0xFF0E2230, 0xFF1F3847, 0xCCFFFFFF, 0xB8FFFFFF, 0xFF12384D, 0xFFB7D0E1),
    ),
    FAR(
        "Far", R.drawable.far_gece, R.drawable.far_gunduz,
        FontFamily(Font(R.font.urbanist_ince, FontWeight.Light), Font(R.font.urbanist_orta, FontWeight.Medium), Font(R.font.urbanist_kalin, FontWeight.SemiBold)),
        gece(0xFFAEBAC6, 0xEB14191F, 0xFFC9E3FF, 0xFF0B1825, 0xFF0A0C0F, 0xC2141A21), gunduz(0xFF0F161C, 0xFF44515C, 0xF0FFFFFF, 0x24173A57, 0xFF173A57, 0xFFE3E8EB, 0xD9FFFFFF),
    );

    companion object {
        private fun p(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
        fun oku(c: Context) = entries.firstOrNull { it.name == p(c).getString("tema", null) } ?: STUDYO
        fun yaz(c: Context, t: Tema) = p(c).edit().putString("tema", t.name).apply()
    }
}

internal enum class Sayfa { EV, UYGULAMALAR, YANSIT, GORUNUM, RADYO, IZIN }

internal class Islem(
    val carplay: () -> Unit, val internet: () -> Unit, val izinAyar: () -> Unit, val izinYardimci: () -> Unit, val izinBitti: () -> Unit, val tus: (Int) -> Unit, val radyo: () -> Unit, val bluetooth: () -> Unit, val ayarlar: () -> Unit, val tani: () -> Unit,
    val radyoSayfa: ((Context) -> Unit) -> Unit, val sayfa: (Sayfa) -> Unit, val uygulama: (String) -> Unit, val yansit: (Boolean) -> Unit, val uyari: (Uyari) -> Unit, val tema: (Tema) -> Unit, val telefon: (String) -> Unit,
)

@Composable
private fun Simge(r: Int, renk: Color, boy: Int = 32) = Image(painterResource(r), null, Modifier.size(boy.dp), colorFilter = ColorFilter.tint(renk))

@Composable
internal fun AnaSayfaEkrani(d: Durum.Ekran, tema: Tema, sayfa: Sayfa, bildiri: String?, izinSurum: Int, i: Islem) {
    var simdi by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { simdi = System.currentTimeMillis(); delay(1000 - simdi % 1000 + 5) } }
    val dakika = simdi / 60_000
    val gunduz = remember(dakika) { Calendar.getInstance(TimeZone.getTimeZone("GMT+3")).run { Karar.gunduzMu(get(Calendar.DAY_OF_YEAR), get(Calendar.HOUR_OF_DAY) + get(Calendar.MINUTE) / 60.0) } }
    val saat = remember(dakika) { SimpleDateFormat("HH:mm", Locale.US).format(Date(simdi)) }
    val tarih = remember(dakika) { SimpleDateFormat("d MMMM EEEE", Locale("tr")).format(Date(simdi)) }
    val r = if (gunduz) tema.gunduz else tema.gece
    CompositionLocalProvider(LocalYazi provides tema.yazi) {
        Box(Modifier.fillMaxSize().background(r.zemin)) {
            Image(painterResource(if (gunduz) tema.gunduzSahne else tema.geceSahne), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.padding(start = 8.dp, top = 12.dp, bottom = 12.dp).width(88.dp).fillMaxHeight().clip(RoundedCornerShape(30.dp)).background(r.serit),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Menu(R.drawable.ic_ev, "Ana ekran", r, sayfa == Sayfa.EV) { i.sayfa(Sayfa.EV) }
                    Menu(R.drawable.ic_telefon, "CarPlay", r, false, i.carplay)
                    Menu(R.drawable.ic_uygulamalar, "Uygulamalar", r, sayfa == Sayfa.UYGULAMALAR) { i.sayfa(Sayfa.UYGULAMALAR) }
                    Menu(R.drawable.ic_gorunum, "Görünüm", r, sayfa == Sayfa.GORUNUM) { i.sayfa(Sayfa.GORUNUM) }
                    Menu(R.drawable.ic_tani, "Bağlantı karnesi", r, false, i.tani)
                    Menu(R.drawable.ic_ayarlar, "Ayarlar", r, false, i.ayarlar)
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (sayfa) {
                        Sayfa.UYGULAMALAR -> Cekmece(r, i.uygulama)
                        Sayfa.YANSIT, Sayfa.IZIN -> IzinSayfasi(r, izinSurum, i)
                        Sayfa.RADYO -> RadyoSayfasi(tema.gece, i)
                        Sayfa.GORUNUM -> Gorunum(r, tema, gunduz, d.telefonSurum, i)
                        Sayfa.EV -> when (tema) {
                            Tema.STUDYO -> Studyo(d, r, saat, tarih, i) { UyariSeridi(d, bildiri, r, i) }
                            Tema.UFUK -> Ufuk(d, r, saat, tarih, i) { UyariSeridi(d, bildiri, r, i) }
                            Tema.FAR -> Far(d, r, saat, tarih, i) { UyariSeridi(d, bildiri, r, i) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Studyo(d: Durum.Ekran, r: Renk, saat: String, tarih: String, i: Islem, serit: @Composable () -> Unit) = Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 24.dp, bottom = 24.dp)) {
    Column(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 30.dp)) { Metin(saat, 84, r.yazi, r.saat); Metin(tarih, 24, r.yazi) }
    Column(Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 40.dp), horizontalAlignment = Alignment.End) {
        val (baslik, ust, alt) = baglanti(d)
        Metin(baslik, 20, r.ikincil)
        Metin(ust, 30, r.yazi, hiza = TextAlign.End)
        if (alt != null) Metin(alt, 20, r.ikincil, hiza = TextAlign.End)
    }
    Column(Modifier.align(Alignment.BottomCenter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        serit()
        Row(Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(30.dp)).background(r.cam).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CarplayDugmesi(d, r, Modifier.width(290.dp).height(84.dp), 20, i.carplay)
            Spacer(Modifier.weight(1f))
            Medya(r, 84, i.tus)
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(56.dp).background(r.cizgi))
            Spacer(Modifier.width(8.dp))
            Kisayollar(d, r, i, Modifier.width(112.dp).height(88.dp))
        }
    }
}

@Composable
private fun Ufuk(d: Durum.Ekran, r: Renk, saat: String, tarih: String, i: Islem, serit: @Composable () -> Unit) = Row(Modifier.fillMaxSize().padding(start = 32.dp, top = 24.dp, end = 24.dp, bottom = 24.dp)) {
    val (baslik, ust, alt) = baglanti(d)
    Box(Modifier.weight(1f).fillMaxHeight().padding(end = 24.dp)) {
        Column { Metin(saat, 96, r.yazi, FontWeight.Light); Metin(tarih, 24, r.yazi) }
        Box(Modifier.align(Alignment.BottomStart)) { serit() }
    }
    Column(Modifier.width(348.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(30.dp)).background(r.ana).clickable(role = Role.Button, onClick = i.carplay).padding(horizontal = 28.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Simge(R.drawable.ic_telefon, r.anaYazi, 46)
            Column {
                Metin(carplayAdi(d), 30, r.anaYazi, FontWeight.SemiBold, satir = 1)
                Metin(if (baslik == "CarPlay") alt ?: ust else "$baslik: ${ust.lowercase(Locale("tr"))}", 20, r.anaYazi, satir = 1)
            }
        }
        Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(30.dp)).background(r.cam), contentAlignment = Alignment.Center) { Medya(r, 84, i.tus, 18) }
        Row(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(30.dp)).background(r.cam).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Kisayollar(d, r, i, Modifier.weight(1f).height(96.dp))
        }
    }
}

@Composable
private fun Far(d: Durum.Ekran, r: Renk, saat: String, tarih: String, i: Islem, serit: @Composable () -> Unit) = Row(Modifier.fillMaxSize().padding(start = 32.dp, top = 20.dp, end = 32.dp, bottom = 20.dp)) {
    val (baslik, ust, alt) = baglanti(d)
    Box(Modifier.weight(1f).fillMaxHeight().padding(end = 24.dp)) { Box(Modifier.align(Alignment.BottomStart)) { serit() } }
    Column(Modifier.width(388.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
        Column {
            Metin(saat, 104, r.yazi, if (r.saat == FontWeight.Light) FontWeight.Light else FontWeight.Medium)
            Metin(tarih, 24, r.yazi, FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Metin(if (baslik == "CarPlay") "$baslik: ${(alt ?: ust).lowercase(Locale("tr"))}" else "$baslik: ${ust.lowercase(Locale("tr"))}", 20, r.ikincil, satir = 1)
        }
        CarplayDugmesi(d, r, Modifier.fillMaxWidth().height(92.dp), 46, i.carplay)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Medya(r, 84, i.tus, 28) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(r.cizgi))
        Row(Modifier.fillMaxWidth()) { Kisayollar(d, r, i, Modifier.weight(1f).height(92.dp)) }
    }
}

private fun carplayAdi(d: Durum.Ekran) = when {
    d.gecis == Yon.CARPLAY -> "Bağlanıyor"
    d.kontaklar.lastOrNull()?.bagli == true -> "CarPlay'e dön"
    d.internet || d.wifiAcik -> "CarPlay'e geç"
    else -> "CarPlay'i aç"
}

/** Baslik, durum ve varsa kisa ek bilgi. */
private fun baglanti(d: Durum.Ekran): Triple<String, String, String?> {
    val k = d.kontaklar.lastOrNull()
    val gecen = if (k == null) Long.MAX_VALUE else SystemClock.elapsedRealtime() - k.basMs
    return when {
        k?.bagli == true -> Triple("CarPlay", "Bağlı", k.carplaySn?.takeIf { it < 600 }?.let { "${Math.round(it)} saniyede bağlandı" })
        d.gecis == Yon.CARPLAY -> Triple("CarPlay", "Telefon bağlanıyor", null)
        d.gecis == Yon.INTERNET -> Triple("İnternet", "Bağlanıyor", "iPhone'da Kişisel Erişim Noktası'nı aç")
        d.internet -> Triple("İnternet", "Bağlı", null)
        d.apAcik -> Triple("CarPlay", "Telefon bağlanıyor", null)
        gecen < 60_000 && !d.wifiAcik -> Triple("CarPlay", "Telefon aranıyor", null)
        else -> Triple("CarPlay", "Bağlı değil", null)
    }
}

@Composable
private fun UyariSeridi(d: Durum.Ekran, bildiri: String?, r: Renk, i: Islem) {
    val k = d.kontaklar.lastOrNull()
    val u = Karar.uyari(k?.bagli == true || d.yansitma || d.gecis != null || d.gonderiliyor, d.zlinkKip, d.wifiAcik && !d.internet, d.gmsBozuk, d.gecisOlmadi && !d.internet)
    when {
        bildiri != null -> Serit(bildiri, null, r) {}
        u == null && d.hata == Internet.YOK && d.gecis == null && k?.bagli != true -> Serit("İnternete ulaşılamadı. iPhone'da Kişisel Erişim Noktası sayfasını aç.", "Yeniden dene", r, i.internet)
        u == Uyari.KIP -> Serit("ZLink yansıtma kipinde, CarPlay bağlanmaz. ZLink'te CarPlay'i seç.", "ZLink'i aç", r) { i.uyari(u) }
        u == Uyari.TELEFON -> Serit("Telefon bağlanmadı. Bluetooth listesinden seçebilirsin.", "Listeyi aç", r) { i.uyari(u) }
        u == Uyari.WIFI -> Serit("Ekranın Wi-Fi'ı açık. CarPlay'in bağlanmasını engeller.", "CarPlay'e geç", r) { i.uyari(u) }
        u == Uyari.GMS -> Serit("Google Play Hizmetleri yine çöküyor. Açılan sayfada güncellemelerini kaldır.", "Sayfayı aç", r) { i.uyari(u) }
    }
}

@Composable
private fun Menu(simge: Int, ad: String, r: Renk, secili: Boolean, tikla: () -> Unit) = Box(
    Modifier.size(80.dp).clip(RoundedCornerShape(26.dp)).background(if (secili) r.hap else Color.Transparent)
        .clickable(role = Role.Button, onClick = tikla).semantics { contentDescription = ad }, contentAlignment = Alignment.Center,
) { Simge(simge, if (secili) r.yazi else r.ikincil) }

@Composable
private fun Serit(s: String, dugme: String?, r: Renk, tikla: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(RoundedCornerShape(26.dp)).background(r.uyari).padding(start = 22.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Simge(R.drawable.ic_uyari, r.uyariYazi)
    Metin(s, 24, r.uyariYazi, m = Modifier.weight(1f).padding(horizontal = 18.dp), satir = 3)
    if (dugme != null) Box(Modifier.height(76.dp).clip(RoundedCornerShape(20.dp)).background(r.uyariYazi).clickable(role = Role.Button, onClick = tikla).padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
        Metin(dugme, 24, r.uyariUstu, FontWeight.SemiBold, satir = 1)
    }
}

@Composable
private fun CarplayDugmesi(d: Durum.Ekran, r: Renk, m: Modifier, kose: Int, tikla: () -> Unit) = Row(
    m.clip(RoundedCornerShape(kose.dp)).background(r.ana).clickable(role = Role.Button, onClick = tikla), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
) {
    Simge(R.drawable.ic_telefon, r.anaYazi)
    Spacer(Modifier.width(12.dp))
    Metin(carplayAdi(d), 26, r.anaYazi, FontWeight.SemiBold, satir = 1)
}

@Composable
private fun Medya(r: Renk, boy: Int, tus: (Int) -> Unit, ara: Int = 0) = Row(horizontalArrangement = Arrangement.spacedBy(ara.dp)) {
    listOf(Triple(R.drawable.ic_onceki, "Önceki şarkı", KeyEvent.KEYCODE_MEDIA_PREVIOUS), Triple(R.drawable.ic_oynat, "Oynat veya durdur", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE), Triple(R.drawable.ic_sonraki, "Sonraki şarkı", KeyEvent.KEYCODE_MEDIA_NEXT)).forEach { (s, ad, kod) ->
        Box(Modifier.size(boy.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button) { tus(kod) }.semantics { contentDescription = ad }, contentAlignment = Alignment.Center) { Simge(s, r.yazi, 34) }
    }
}

@Composable
private fun RowScope.Kisayollar(d: Durum.Ekran, r: Renk, i: Islem, m: Modifier) {
    Kisayol(R.drawable.ic_internet, "İnternet", r, m, d.internet || d.gecis == Yon.INTERNET, i.internet)
    Kisayol(R.drawable.ic_yansit, "Yansıt", r, m) { i.yansit(false) }
    val radyo by Radyo.hal.collectAsState()
    Kisayol(R.drawable.ic_radyo, if (radyo.acik && radyo.frekans > 0) RadyoKural.yaziyla(radyo.frekans) else "Radyo", r, m, radyo.acik, i.radyo)
    Kisayol(R.drawable.ic_arama, "Telefon", r, m, tikla = i.bluetooth)
}

@Composable
private fun Kisayol(simge: Int, ad: String, r: Renk, m: Modifier, secili: Boolean = false, tikla: () -> Unit) = Column(
    m.clip(RoundedCornerShape(20.dp)).background(if (secili) r.hap else Color.Transparent).clickable(role = Role.Button, onClick = tikla), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) { Simge(simge, r.yazi); Spacer(Modifier.height(6.dp)); Metin(ad, 20, r.yazi, satir = 1) }

@Composable
private fun Gorunum(r: Renk, secili: Tema, gunduz: Boolean, surum: Int, i: Islem) = Column(
    Modifier.fillMaxSize().padding(start = 8.dp, top = 24.dp, end = 24.dp, bottom = 24.dp).clip(RoundedCornerShape(30.dp)).background(r.cam).padding(24.dp),
) {
    Metin("Ana ekranını seç", 30, r.yazi)
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Tema.entries.forEach { t ->
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).border(if (t == secili) 4.dp else 1.dp, if (t == secili) r.yazi else r.cizgi, RoundedCornerShape(24.dp))
                    .clickable(role = Role.Button) { i.tema(t) }.semantics { contentDescription = "${t.ad} ana ekranı" },
            ) {
                Image(painterResource(if (gunduz) t.gunduzSahne else t.geceSahne), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = if (t == Tema.STUDYO) Alignment.Center else Alignment.CenterStart)
                Row(Modifier.align(Alignment.BottomStart).padding(14.dp).clip(RoundedCornerShape(18.dp)).background(r.ana).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (t == secili) { Simge(R.drawable.ic_secili, r.anaYazi, 26); Spacer(Modifier.width(8.dp)) }
                    Metin(t.ad, 24, r.anaYazi, FontWeight.SemiBold)
                }
            }
        }
    }
    val c = androidx.compose.ui.platform.LocalContext.current
    val telefonlar = remember(surum) { Gecis.telefonlar(c) }
    var hedef by remember(surum) { mutableStateOf(Gecis.hedef(telefonlar, Gecis.seciliTelefon(c))?.adres) }
    Spacer(Modifier.height(18.dp))
    Metin("CarPlay'e bağlanacak telefon", 24, r.yazi)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().height(80.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (telefonlar.isEmpty()) Metin("Eşli telefonlar ilk bağlantıdan sonra burada görünür.", 20, r.ikincil)
        telefonlar.forEach { t ->
            val s = t.adres == hedef
            Row(Modifier.height(76.dp).clip(RoundedCornerShape(20.dp)).background(if (s) r.ana else r.hap).clickable(role = Role.Button) { hedef = t.adres; i.telefon(t.adres) }.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s) { Simge(R.drawable.ic_secili, r.anaYazi, 26); Spacer(Modifier.width(10.dp)) }
                Metin(t.ad, 24, if (s) r.anaYazi else r.yazi, satir = 1)
            }
        }
    }
}

/** Internet ve Yansit'in tek dokunusla islemesi icin bir kez verilen iki izin. */
@Composable
private fun IzinSayfasi(r: Renk, surum: Int, i: Islem) {
    val c = androidx.compose.ui.platform.LocalContext.current
    val ayar = remember(surum) { Settings.System.canWrite(c) }
    val yardimci = remember(surum) { YansitmaYardimci.onayli(c) }
    Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 24.dp, end = 24.dp, bottom = 24.dp).clip(RoundedCornerShape(30.dp)).background(r.cam).padding(28.dp)) {
        Metin("Tek dokunuş için bir kez izin ver", 34, r.yazi, FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Metin("İnternet ve Yansıt sonra kendiliğinden çalışır, bu sayfa bir daha çıkmaz.", 24, r.ikincil, satir = 2)
        Spacer(Modifier.height(22.dp))
        IzinSatiri(r, "Wi-Fi'ı uygulama açsın", "Açılan sayfadaki anahtarı aç, sonra geri dön.", ayar, i.izinAyar)
        Spacer(Modifier.height(14.dp))
        IzinSatiri(r, "Düğmelere senin yerine dokunsun", "Yalnızca ZLink'in bağlantı seçimine ve Wi-Fi penceresine dokunur.", yardimci, i.izinYardimci)
        Spacer(Modifier.weight(1f))
        val tamam = ayar && yardimci
        Box(Modifier.width(360.dp).height(88.dp).clip(RoundedCornerShape(20.dp)).background(if (tamam) r.ana else r.hap).clickable(role = Role.Button, onClick = i.izinBitti), contentAlignment = Alignment.Center) { Metin(if (tamam) "Devam et" else "İzinsiz devam et", 28, if (tamam) r.anaYazi else r.yazi, FontWeight.SemiBold) }
    }
}

@Composable
private fun IzinSatiri(r: Renk, ad: String, aciklama: String, tamam: Boolean, ver: () -> Unit) = Row(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(24.dp)).background(r.hap).padding(start = 24.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Metin(ad, 26, r.yazi, FontWeight.SemiBold, satir = 1); Metin(aciklama, 20, r.ikincil, satir = 2) }
    Spacer(Modifier.width(16.dp))
    if (tamam) Row(Modifier.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) { Simge(R.drawable.ic_secili, r.yazi, 30); Spacer(Modifier.width(8.dp)); Metin("Tamam", 24, r.yazi) }
    else Box(Modifier.width(170.dp).height(84.dp).clip(RoundedCornerShape(20.dp)).background(r.ana).clickable(role = Role.Button, onClick = ver), contentAlignment = Alignment.Center) { Metin("İzin ver", 26, r.anaYazi, FontWeight.SemiBold) }
}

/** Gozu almamasi icin gunduz de koyu renktedir. */
@Composable
private fun RadyoSayfasi(r: Renk, i: Islem) {
    val h by Radyo.hal.collectAsState()
    Row(
        Modifier.fillMaxSize().padding(start = 8.dp, top = 24.dp, end = 24.dp, bottom = 24.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF12161B)).padding(28.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column(Modifier.weight(1.1f).fillMaxHeight()) {
            Metin(if (!h.var_) "Radyo bu ekranda açılamadı" else if (h.araniyor) "Aranıyor" else if (h.acik) "FM" else "Radyo kapalı", 24, r.ikincil)
            Row(verticalAlignment = Alignment.Bottom) {
                Metin(RadyoKural.yaziyla(h.frekans), 128, r.yazi, FontWeight.Light, satir = 1)
                Metin("MHz", 26, r.ikincil, m = Modifier.padding(start = 12.dp, bottom = 34.dp))
            }
            Metin(h.ad ?: " ", 34, r.yazi, FontWeight.SemiBold, satir = 1)
            Metin(h.metin ?: " ", 20, r.ikincil, satir = 1)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                RadyoDugme("Geri ara", r, R.drawable.ic_onceki) { i.radyoSayfa { Radyo.ara(it, false) } }
                RadyoYazi("− 0,1", r) { i.radyoSayfa { Radyo.adim(it, -1) } }
                Box(
                    Modifier.size(104.dp).clip(RoundedCornerShape(50)).background(r.ana).clickable(role = Role.Button) { i.radyoSayfa { if (h.acik) Radyo.kapat() else Radyo.ac(it) } }
                        .semantics { contentDescription = if (h.acik) "Radyoyu kapat" else "Radyoyu aç" }, contentAlignment = Alignment.Center,
                ) { Simge(R.drawable.ic_oynat, r.anaYazi, 42) }
                RadyoYazi("+ 0,1", r) { i.radyoSayfa { Radyo.adim(it, 1) } }
                RadyoDugme("İleri ara", r, R.drawable.ic_sonraki) { i.radyoSayfa { Radyo.ara(it, true) } }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val kayitli = h.kayitli.any { it.frekans == h.frekans }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Metin("Kanallarım", 26, r.yazi, m = Modifier.weight(1f))
                if (h.frekans > 0) Box(Modifier.height(76.dp).clip(RoundedCornerShape(20.dp)).background(r.hap).clickable(role = Role.Button) { i.radyoSayfa { Radyo.kaydetVeyaSil(it) } }.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) { Metin(if (kayitli) "Listeden çıkar" else "Kanalı kaydet", 24, r.yazi, satir = 1) }
            }
            Spacer(Modifier.height(14.dp))
            if (h.kayitli.isEmpty()) Metin("Dinlediğin kanalı kaydet, burada tek dokunuşla açılsın.", 24, r.ikincil, satir = 3)
            else LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(h.kayitli, key = { it.frekans }) { k ->
                    val s = k.frekans == h.frekans && h.acik
                    Column(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).background(if (s) r.ana else r.hap).clickable(role = Role.Button) { i.radyoSayfa { Radyo.git(it, k.frekans) } }.padding(horizontal = 18.dp), verticalArrangement = Arrangement.Center) {
                        Metin(RadyoKural.yaziyla(k.frekans), 30, if (s) r.anaYazi else r.yazi, FontWeight.SemiBold, satir = 1)
                        if (k.ad != null) Metin(k.ad, 20, if (s) r.anaYazi else r.ikincil, satir = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadyoDugme(ad: String, r: Renk, simge: Int, tikla: () -> Unit) = Box(Modifier.size(88.dp).clip(RoundedCornerShape(50)).background(r.hap).clickable(role = Role.Button, onClick = tikla).semantics { contentDescription = ad }, contentAlignment = Alignment.Center) { Simge(simge, r.yazi, 34) }

@Composable
private fun RadyoYazi(s: String, r: Renk, tikla: () -> Unit) = Box(Modifier.size(88.dp).clip(RoundedCornerShape(50)).background(r.hap).clickable(role = Role.Button, onClick = tikla), contentAlignment = Alignment.Center) { Metin(s, 24, r.yazi, satir = 1) }

private class Uyg(val paket: String, val ad: String, val simge: ImageBitmap)

@Composable
private fun Cekmece(r: Renk, ac: (String) -> Unit) {
    val c = androidx.compose.ui.platform.LocalContext.current
    val liste by produceState<List<Uyg>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            val pm = c.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != c.packageName }.distinctBy { it.activityInfo.packageName }.mapNotNull { b ->
                runCatching {
                    val g = b.loadIcon(pm)
                    val m = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
                    g.setBounds(0, 0, 128, 128); g.draw(Canvas(m))
                    Uyg(b.activityInfo.packageName, b.loadLabel(pm).toString(), m.asImageBitmap())
                }.getOrNull()
            }.sortedWith(compareBy(java.text.Collator.getInstance(Locale("tr"))) { it.ad })
        }
    }
    LazyVerticalGrid(
        GridCells.Adaptive(168.dp), Modifier.fillMaxSize().padding(start = 8.dp, top = 24.dp, end = 24.dp, bottom = 24.dp).clip(RoundedCornerShape(30.dp)).background(r.cam),
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(liste, key = { it.paket }) { u ->
            Column(Modifier.height(148.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { ac(u.paket) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Image(u.simge, null, Modifier.size(64.dp))
                Spacer(Modifier.height(10.dp))
                Metin(u.ad, 20, r.yazi, satir = 1, hiza = TextAlign.Center)
            }
        }
    }
}
