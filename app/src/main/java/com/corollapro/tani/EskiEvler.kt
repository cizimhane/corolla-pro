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


/** 0.5 surumune kadarki uc ana ekran; Ayarlar, Gorunum'den secilebilir. */
internal class EskiRenk(val yazi: FontFamily, val gece: Renk, val gunduz: Renk)

internal class Renk(
    val yazi: Color, val ikincil: Color, val cam: Color, val hap: Color, val ana: Color, val anaYazi: Color, val cizgi: Color,
    val uyari: Color, val uyariYazi: Color, val uyariUstu: Color, val zemin: Color, val saat: FontWeight, val serit: Color = Color.Transparent,
)

private val UyariGece = Triple(Color(0xF03A2E16), Color(0xFFFFE2A8), Color(0xFF2B1F06))
private val UyariGunduz = Triple(Color(0xF5F8DFA8), Color(0xFF3A2400), Color(0xFFFFF4DC))

internal fun eskiGece(ikincil: Long, cam: Long, ana: Long, anaYazi: Long, zemin: Long, serit: Long = 0) = Renk(
    Color(0xFFF4F6F8), Color(ikincil), Color(cam), Color(0x24FFFFFF), Color(ana), Color(anaYazi), Color(0x2EFFFFFF),
    UyariGece.first, UyariGece.second, UyariGece.third, Color(zemin), FontWeight.Light, Color(serit),
)

internal fun eskiGunduz(yazi: Long, ikincil: Long, cam: Long, hap: Long, ana: Long, zemin: Long, serit: Long = 0) = Renk(
    Color(yazi), Color(ikincil), Color(cam), Color(hap), Color(ana), Color.White, Color(0x33141E28),
    UyariGunduz.first, UyariGunduz.second, UyariGunduz.third, Color(zemin), FontWeight.Medium, Color(serit),
)

@Composable
private fun Simge(r: Int, renk: Color, boy: Int = 32) = Image(painterResource(r), null, Modifier.size(boy.dp), colorFilter = ColorFilter.tint(renk))

@Composable
internal fun EskiEv(d: Durum.Ekran, tema: Tema, gunduz: Boolean, saat: String, tarih: String, i: Islem, serit: @Composable (Modifier) -> Unit) {
    val e = tema.eski!!
    val r = if (gunduz) e.gunduz else e.gece
    val s: @Composable () -> Unit = { serit(Modifier.fillMaxWidth()) }
    CompositionLocalProvider(LocalYazi provides e.yazi) {
        Box(Modifier.fillMaxSize().background(r.zemin)) {
            Image(painterResource(if (gunduz) tema.gunduzSahne else tema.geceSahne), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.padding(start = 8.dp, top = 12.dp, bottom = 12.dp).width(88.dp).fillMaxHeight().clip(RoundedCornerShape(30.dp)).background(r.serit),
                    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Menu(R.drawable.ic_ev, "Ana ekran", r, true) { i.sayfa(Sayfa.EV) }
                    Menu(R.drawable.ic_telefon, "CarPlay", r, false, i.carplay)
                    Menu(R.drawable.ic_uygulamalar, "Uygulamalar", r, false) { i.sayfa(Sayfa.UYGULAMALAR) }
                    Menu(R.drawable.y_surus, "Sürüş", r, false) { i.sayfa(Sayfa.SURUS) }
                    Menu(R.drawable.ic_ayarlar, "Ayarlar", r, false) { i.sayfa(Sayfa.AYARLAR) }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (tema) {
                        Tema.UFUK -> Ufuk(d, r, saat, tarih, i, s)
                        Tema.FAR -> Far(d, r, saat, tarih, i, s)
                        else -> Studyo(d, r, saat, tarih, i, s)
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
            EskiMedya(r, 84, i.tus)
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
        Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(30.dp)).background(r.cam), contentAlignment = Alignment.Center) { EskiMedya(r, 84, i.tus, 18) }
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { EskiMedya(r, 84, i.tus, 28) }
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
private fun Menu(simge: Int, ad: String, r: Renk, secili: Boolean, tikla: () -> Unit) = Box(
    Modifier.size(80.dp).clip(RoundedCornerShape(26.dp)).background(if (secili) r.hap else Color.Transparent)
        .clickable(role = Role.Button, onClick = tikla).semantics { contentDescription = ad }, contentAlignment = Alignment.Center,
) { Simge(simge, if (secili) r.yazi else r.ikincil) }

@Composable
private fun CarplayDugmesi(d: Durum.Ekran, r: Renk, m: Modifier, kose: Int, tikla: () -> Unit) = Row(
    m.clip(RoundedCornerShape(kose.dp)).background(r.ana).clickable(role = Role.Button, onClick = tikla), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
) {
    Simge(R.drawable.ic_telefon, r.anaYazi)
    Spacer(Modifier.width(12.dp))
    Metin(carplayAdi(d), 26, r.anaYazi, FontWeight.SemiBold, satir = 1)
}

@Composable
private fun EskiMedya(r: Renk, boy: Int, tus: (Int) -> Unit, ara: Int = 0) = Row(horizontalArrangement = Arrangement.spacedBy(ara.dp)) {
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
    Kisayol(R.drawable.ic_arama, "Telefon", r, m) { i.sayfa(Sayfa.TELEFON) }
}

@Composable
private fun Kisayol(simge: Int, ad: String, r: Renk, m: Modifier, secili: Boolean = false, tikla: () -> Unit) = Column(
    m.clip(RoundedCornerShape(20.dp)).background(if (secili) r.hap else Color.Transparent).clickable(role = Role.Button, onClick = tikla), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) { Simge(simge, r.yazi); Spacer(Modifier.height(6.dp)); Metin(ad, 20, r.yazi, satir = 1) }

