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
import androidx.compose.foundation.clickable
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
    private var cekmece by mutableStateOf(false)
    private var yansit by mutableStateOf(false)
    private var bildiri by mutableStateOf<String?>(null)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Guvence.cokTekrar(this)) { guvenliEkran(); return }
        KayitServisi.baslat(this, "ana_ekran")
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { cekmece = false; yansit = false }
        })
        setContent {
            val d by Durum.akis.collectAsState()
            AnaSayfaEkrani(
                d = d, cekmece = cekmece, yansit = yansit, bildiri = bildiri,
                carplay = {
                    // Yansitmadan donuste tek Wi-Fi karti yeniden CarPlay'e birakilir.
                    if (Durum.akis.value.yansitma) { Durum.ekran { copy(yansitma = false) }; Bekci.wifiAc(this, false) }
                    yansit = false; ac(ZLINK, "ZLink bu ekranda bulunamadı.")
                },
                yansitAc = { cekmece = false; yansit = it },
                yansitBasla = { kablosuz ->
                    Durum.ekran { copy(yansitma = true) }
                    Kayitci.olay("yansitma", "kablosuz" to kablosuz, "wifi" to (kablosuz && Bekci.wifiAc(this, true)))
                    ac(ZLINK, "ZLink bu ekranda bulunamadı.")
                },
                tus = ::medyaTusu,
                radyo = { ac("com.tw.radio", "Radyo bu ekranda bulunamadı.") },
                bluetooth = { ac("com.tw.bt", "Bluetooth uygulaması bulunamadı.") },
                ayarlar = { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } },
                tani = { startActivity(Intent(this, AnaEkran::class.java)) },
                cekmeceAc = { cekmece = it; yansit = false }, uygulamaAc = { ac(it, "Uygulama açılamadı."); cekmece = false },
                uyari = { u ->
                    when (u) {
                        Uyari.KIP -> ac(ZLINK, "ZLink bu ekranda bulunamadı.")
                        Uyari.WIFI -> if (!Bekci.wifiAc(this, false)) Izinler.wifiAc(this)
                        Uyari.GMS -> Bekci.uygulamaAyari(this, Bekci.GMS)
                    }
                },
            )
            LaunchedEffect(onde, d.kontaklar.lastOrNull()?.no, d.geriVites) {
                if (onde && Izinler.anaEkranMi(this@AnaSayfa)) { delay(700); Bekci.carplayBaslat(this@AnaSayfa, Durum.akis.value) }
            }
            LaunchedEffect(bildiri) { if (bildiri != null) { delay(4000); bildiri = null } }
        }
    }

    override fun onResume() { super.onResume(); onde = true }
    override fun onPause() { onde = false; super.onPause() }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); cekmece = false; yansit = false }

    private fun ac(paket: String, yoksa: String) { if (!Bekci.ac(this, paket)) bildiri = yoksa }

    private fun medyaTusu(kod: Int) {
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

private class Renk(val yazi: Color, val ikincil: Color, val cam: Color, val hap: Color, val ana: Color, val anaYazi: Color, val cizgi: Color, val uyari: Color, val uyariYazi: Color)

private val Gece = Renk(Color(0xFFF4F6F8), Color(0xFFB4BEC7), Color(0xD1282F37), Color(0x24FFFFFF), Color(0xFFF4F6F8), Color(0xFF0E1216), Color(0x2EFFFFFF), Color(0xF03A2E16), Color(0xFFFFE2A8))
private val Gunduz = Renk(Color(0xFF12171B), Color(0xFF3F4A53), Color(0xD9FFFFFF), Color(0xB8FFFFFF), Color(0xFF12171B), Color(0xFFFFFFFF), Color(0x33141E28), Color(0xF5F8DFA8), Color(0xFF3A2400))

@Composable
private fun Simge(r: Int, renk: Color, boy: Int = 32) = Image(painterResource(r), null, Modifier.size(boy.dp), colorFilter = ColorFilter.tint(renk))

@Composable
private fun AnaSayfaEkrani(
    d: Durum.Ekran, cekmece: Boolean, yansit: Boolean, yansitAc: (Boolean) -> Unit, yansitBasla: (Boolean) -> Unit, bildiri: String?, carplay: () -> Unit, tus: (Int) -> Unit, radyo: () -> Unit, bluetooth: () -> Unit,
    ayarlar: () -> Unit, tani: () -> Unit, cekmeceAc: (Boolean) -> Unit, uygulamaAc: (String) -> Unit, uyari: (Uyari) -> Unit,
) {
    var simdi by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { simdi = System.currentTimeMillis(); delay(1000 - simdi % 1000 + 5) } }
    val dakika = simdi / 60_000
    val gunduz = remember(dakika) { Calendar.getInstance(TimeZone.getTimeZone("GMT+3")).run { Karar.gunduzMu(get(Calendar.DAY_OF_YEAR), get(Calendar.HOUR_OF_DAY) + get(Calendar.MINUTE) / 60.0) } }
    val r = if (gunduz) Gunduz else Gece
    val k = d.kontaklar.lastOrNull()
    Box(Modifier.fillMaxSize().background(if (gunduz) Color(0xFFDDE2E6) else Color(0xFF0B0D10))) {
        Image(painterResource(if (gunduz) R.drawable.studyo_gunduz else R.drawable.studyo_gece), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(104.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                Menu(R.drawable.ic_ev, "Ana ekran", r, !cekmece && !yansit) { cekmeceAc(false) }
                Menu(R.drawable.ic_telefon, "CarPlay", r, false, carplay)
                Menu(R.drawable.ic_uygulamalar, "Uygulamalar", r, cekmece) { cekmeceAc(true) }
                Menu(R.drawable.ic_tani, "Bağlantı karnesi", r, false, tani)
                Menu(R.drawable.ic_ayarlar, "Ayarlar", r, false, ayarlar)
            }
            if (cekmece) Cekmece(r, uygulamaAc)
            else if (yansit) Yansit(r, yansitBasla)
            else Box(Modifier.weight(1f).fillMaxHeight().padding(start = 8.dp, end = 24.dp, bottom = 24.dp)) {
                Column(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 30.dp)) {
                    Metin(remember(dakika) { SimpleDateFormat("HH:mm", Locale.US).format(Date(simdi)) }, 84, r.yazi, if (gunduz) FontWeight.Medium else FontWeight.Light)
                    Metin(remember(dakika) { SimpleDateFormat("d MMMM EEEE", Locale("tr")).format(Date(simdi)) }, 24, r.yazi)
                }
                Column(Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 40.dp), horizontalAlignment = Alignment.End) {
                    val (ust, alt) = telefonDurumu(d, k)
                    Metin("CarPlay", 20, r.ikincil)
                    Metin(ust, 30, r.yazi, hiza = TextAlign.End)
                    if (alt != null) Metin(alt, 20, r.ikincil, hiza = TextAlign.End)
                }
                Column(Modifier.align(Alignment.BottomCenter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val u = Karar.uyari(k?.bagli == true || d.yansitma, d.zlinkKip, d.wifiAcik && !d.gonderiliyor, d.gmsBozuk)
                    if (bildiri != null) Serit(bildiri, null, r) {} else if (u != null) when (u) {
                        Uyari.KIP -> Serit("ZLink yansıtma kipinde, CarPlay bağlanmaz. ZLink'te CarPlay'i seç.", "ZLink'i aç", r) { uyari(u) }
                        Uyari.WIFI -> Serit("Ekranın Wi-Fi'ı açık. CarPlay'in bağlanmasını engeller.", "Wi-Fi'ı kapat", r) { uyari(u) }
                        Uyari.GMS -> Serit("Google Play Hizmetleri yine çöküyor. Açılan sayfada güncellemelerini kaldır.", "Sayfayı aç", r) { uyari(u) }
                    }
                    Cubuk(r, k?.bagli == true, carplay, tus, { yansitAc(true) }, radyo, bluetooth) { cekmeceAc(true) }
                }
            }
        }
    }
}

private fun telefonDurumu(d: Durum.Ekran, k: Kontak?): Pair<String, String?> {
    val gecen = if (k == null) Long.MAX_VALUE else SystemClock.elapsedRealtime() - k.basMs
    return when {
        k?.bagli == true -> "Bağlı" to k.carplaySn?.takeIf { it < 600 }?.let { "${Math.round(it)} saniyede bağlandı" }
        d.apAcik -> "Telefon bağlanıyor" to null
        gecen < 60_000 -> "Telefon aranıyor" to null
        else -> "Bağlı değil" to null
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
    Metin(s, 24, r.uyariYazi, m = Modifier.weight(1f).padding(horizontal = 18.dp), satir = 2)
    if (dugme != null) Box(Modifier.height(76.dp).clip(RoundedCornerShape(20.dp)).background(r.uyariYazi).clickable(role = Role.Button, onClick = tikla).padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
        Metin(dugme, 24, if (r === Gece) Color(0xFF2B1F06) else Color(0xFFFFF4DC), FontWeight.SemiBold, satir = 1)
    }
}

@Composable
private fun Cubuk(r: Renk, bagli: Boolean, carplay: () -> Unit, tus: (Int) -> Unit, yansit: () -> Unit, radyo: () -> Unit, bluetooth: () -> Unit, uygulamalar: () -> Unit) = Row(
    Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(30.dp)).background(r.cam).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Row(Modifier.width(300.dp).height(84.dp).clip(RoundedCornerShape(20.dp)).background(r.ana).clickable(role = Role.Button, onClick = carplay), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Simge(R.drawable.ic_telefon, r.anaYazi)
        Spacer(Modifier.width(12.dp))
        Metin(if (bagli) "CarPlay'e dön" else "CarPlay'i aç", 26, r.anaYazi, FontWeight.SemiBold, satir = 1)
    }
    Spacer(Modifier.weight(1f))
    listOf(Triple(R.drawable.ic_onceki, "Önceki şarkı", KeyEvent.KEYCODE_MEDIA_PREVIOUS), Triple(R.drawable.ic_oynat, "Oynat veya durdur", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE), Triple(R.drawable.ic_sonraki, "Sonraki şarkı", KeyEvent.KEYCODE_MEDIA_NEXT)).forEach { (s, ad, kod) ->
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(42.dp)).clickable(role = Role.Button) { tus(kod) }.semantics { contentDescription = ad }, contentAlignment = Alignment.Center) { Simge(s, r.yazi, 34) }
    }
    Spacer(Modifier.weight(1f))
    Box(Modifier.width(1.dp).height(56.dp).background(r.cizgi))
    Spacer(Modifier.width(12.dp))
    Kisayol(R.drawable.ic_yansit, "Yansıt", r, yansit)
    Kisayol(R.drawable.ic_radyo, "Radyo", r, radyo)
    Kisayol(R.drawable.ic_bluetooth, "Bluetooth", r, bluetooth)
    Kisayol(R.drawable.ic_uygulamalar, "Uygulamalar", r, uygulamalar)
}

@Composable
private fun Kisayol(simge: Int, ad: String, r: Renk, tikla: () -> Unit) = Column(
    Modifier.width(124.dp).height(88.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = tikla), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) { Simge(simge, r.yazi); Spacer(Modifier.height(6.dp)); Metin(ad, 20, r.yazi, satir = 1) }

/** iPhone ekranini ZLink'in kendi yansitmasiyla gosterme adimlari. CarPlay ile ayni anda calismaz. */
@Composable
private fun Yansit(r: Renk, basla: (Boolean) -> Unit) = Column(
    Modifier.fillMaxSize().padding(top = 24.dp, end = 24.dp, bottom = 24.dp).clip(RoundedCornerShape(30.dp)).background(r.cam).padding(28.dp),
) {
    Metin("Telefonu ekrana yansıt", 34, r.yazi, FontWeight.Medium)
    Spacer(Modifier.height(6.dp))
    Metin("YouTube dahil telefonda açtığın görüntü burada görünür. Yalnızca park hâlinde kullan.", 24, r.ikincil, satir = 2)
    Spacer(Modifier.height(22.dp))
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
        Yol(r, "Kabloyla", listOf("iPhone'u ekranın USB girişine tak.", "ZLink'te sağ alttaki simgeyle yansıtmaya geç.", "Telefonda “Güven”e dokun."), "ZLink'i aç", Modifier.weight(1f)) { basla(false) }
        Yol(r, "Kablosuz", listOf("iPhone'da Kişisel Erişim Noktası'nı aç.", "ZLink'te yansıtmayı, sonra kablosuzu seç.", "iPhone'da Ekran Yansıtma'dan zj-airplay'i seç."), "Wi-Fi'ı ve ZLink'i aç", Modifier.weight(1f)) { basla(true) }
    }
}

@Composable
private fun Yol(r: Renk, ad: String, adimlar: List<String>, dugme: String, m: Modifier, tikla: () -> Unit) = Column(m.fillMaxHeight()) {
    Metin(ad, 28, r.yazi, FontWeight.SemiBold)
    adimlar.forEachIndexed { i, s ->
        Spacer(Modifier.height(12.dp))
        Row { Metin("${i + 1}", 24, r.ikincil, m = Modifier.width(30.dp)); Metin(s, 24, r.yazi, satir = 3) }
    }
    Spacer(Modifier.weight(1f))
    Box(Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(20.dp)).background(r.ana).clickable(role = Role.Button, onClick = tikla), contentAlignment = Alignment.Center) {
        Metin(dugme, 26, r.anaYazi, FontWeight.SemiBold, satir = 1)
    }
}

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
        GridCells.Adaptive(168.dp), Modifier.fillMaxSize().padding(top = 24.dp, end = 24.dp, bottom = 24.dp).clip(RoundedCornerShape(30.dp)).background(r.cam),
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
