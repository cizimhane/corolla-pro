package com.corollapro.tani

import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Baglantinin tek cumlelik durumu; bilinmeyen sey yazilmaz. */
internal fun durumYazisi(d: Durum.Ekran, simdiMs: Long): String {
    val k = d.kontaklar.lastOrNull()
    return when {
        k?.bagli == true -> "CarPlay bağlı"
        d.yansiyor -> "Telefon yansıtılıyor"
        d.gecis == Yon.CARPLAY -> "Telefon bağlanıyor"
        d.gecis == Yon.INTERNET -> "İnternete bağlanıyor"
        d.internet -> "İnternet bağlı"
        d.apAcik && k != null && simdiMs - k.basMs < 60_000 -> "Telefon aranıyor"
        else -> "Telefon bağlı değil"
    }
}

/** CarPlay dugmesinin altindaki kisa durum. */
internal fun carplayYazisi(d: Durum.Ekran, simdiMs: Long) = when {
    d.bagli -> "Bağlı"
    d.gecis == Yon.CARPLAY -> "Telefon bağlanıyor"
    d.internet || d.yansiyor || d.gecis == Yon.INTERNET -> "Dönmek için dokun"
    else -> durumYazisi(d, simdiMs)
}

internal fun internetYazisi(d: Durum.Ekran) = when { d.gecis == Yon.INTERNET -> "Bağlanıyor"; d.internet -> "Bağlı"; else -> "Kapalı" }

/** Arac yururken tarihin yaninda GPS hizi da yazar. */
private fun hizli(tarih: String, hiz: Int?) = if (hiz != null && hiz > 0) "$tarih, $hiz km/sa" else tarih

/** Oynatma dugmeleri: radyo calarken kanali, degilse CarPlay'deki sarkiyi degistirir. */
@Composable
internal fun Medya(p: Palet, i: Islem, m: Modifier = Modifier, ara: Arrangement.Horizontal = Arrangement.spacedBy(12.dp)) = Row(m, horizontalArrangement = ara) {
    ImDugme(R.drawable.y_onceki, "Önceki şarkı", p.yazi) { i.tus(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
    ImDugme(R.drawable.y_calduraklat, "Oynat veya durdur", p.yazi, boy = 46) { i.tus(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
    ImDugme(R.drawable.y_sonraki, "Sonraki şarkı", p.yazi) { i.tus(KeyEvent.KEYCODE_MEDIA_NEXT) }
}

/** Calan kaynagin adi ve varsa frekansi. */
@Composable
internal fun calan(d: Durum.Ekran): Pair<String, String> {
    val h by Radyo.hal.collectAsState()
    return when {
        h.acik && h.frekans > 0 -> (h.ad ?: "Radyo") to RadyoKural.yaziyla(h.frekans)
        d.zlinkSes -> "CarPlay müziği" to ""
        else -> "Radyo" to "Kapalı"
    }
}

/** Rakamlarin altinda ve ustunde bosluk kalmasin diye kutu, yazi tipinin kendi yuksekliginden kucuk tutulur. */
@Composable
private fun Saat(s: String, boy: Int, p: Palet, harf: Float) = Box(Modifier.height(boy.dp).wrapContentHeight(unbounded = true)) { Yz(s, boy, p.yazi, FontWeight.Light, baslik = true, harf = harf, yukseklik = 1f) }

/** Arac ekrani bolen cizginin ustunde durur; altinda dort ana is vardir. */
@Composable
internal fun EvCizgi(d: Durum.Ekran, p: Palet, sahne: Int, saat: String, tarih: String, carplay: String, hiz: Int?, i: Islem, serit: @Composable (Modifier) -> Unit) = Column(Modifier.fillMaxSize().background(p.zemin)) {
    Box(Modifier.fillMaxWidth().height(372.dp)) {
        Image(painterResource(sahne), null, Modifier.align(Alignment.TopEnd).requiredSize(1280.dp, 720.dp).offset(y = 174.dp), contentScale = ContentScale.FillBounds)
        Column(Modifier.align(Alignment.TopStart).padding(start = 36.dp, top = 112.dp)) {
            Saat(saat, 160, p, -7f)
            Spacer(Modifier.height(18.dp))
            Yz(hizli(tarih, hiz), 30, p.soluk, m = Modifier.padding(start = 6.dp))
        }
        serit(Modifier.align(Alignment.TopCenter).padding(start = 24.dp, end = 24.dp, top = 10.dp).fillMaxWidth())
    }
    Yatay(p)
    Row(Modifier.fillMaxWidth().weight(1f).background(p.zemin)) {
        val (calanAd, frekans) = calan(d)
        Sutun("CarPlay", carplay, R.drawable.y_telefon_ince, p, Modifier.width(383.dp), true, i.carplay)
        Sutun("Radyo", if (frekans == "Kapalı") frekans else listOf(calanAd, frekans).filter { it.isNotEmpty() }.joinToString(", "), R.drawable.y_radyo_ince, p, Modifier.weight(1f)) { i.radyo() }
        Dikey(p)
        Sutun("Yansıt", if (d.yansiyor) "Açık" else "Telefon ekranı", R.drawable.y_yansit_ince, p, Modifier.weight(1f)) { i.yansit(false) }
        Dikey(p)
        Sutun("İnternet", internetYazisi(d), R.drawable.y_internet_ince, p, Modifier.weight(1f)) { i.internet() }
    }
    Yatay(p)
    Row(Modifier.fillMaxWidth().height(122.dp).background(p.zemin).padding(start = 8.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Medya(p, i)
        Spacer(Modifier.weight(1f))
        AltDugme("Sürüş", R.drawable.y_surus, p) { i.sayfa(Sayfa.SURUS) }
        AltDugme("Telefon", R.drawable.y_arama, p) { i.sayfa(Sayfa.TELEFON) }
        AltDugme("Uygulamalar", R.drawable.y_uygulamalar, p) { i.sayfa(Sayfa.UYGULAMALAR) }
        AltDugme("Ayarlar", R.drawable.y_ayarlar, p) { i.sayfa(Sayfa.AYARLAR) }
    }
}

@Composable
private fun Sutun(ad: String, alt: String, simge: Int, p: Palet, m: Modifier, dolu: Boolean = false, tikla: () -> Unit) = Column(
    m.fillMaxHeight().background(if (dolu) p.ana else p.zemin).clickable(role = Role.Button, onClick = tikla).padding(horizontal = 40.dp, vertical = 28.dp), verticalArrangement = Arrangement.SpaceBetween,
) {
    Im(simge, if (dolu) p.anaYazi else p.yazi, 48, Modifier.offset(x = (-4).dp))
    Column { Yz(ad, if (dolu) 44 else 36, if (dolu) p.anaYazi else p.yazi, FontWeight.Medium, baslik = true, harf = -.5f, yukseklik = 1.15f); Spacer(Modifier.height(4.dp)); Yz(alt, 24, if (dolu) p.anaSoluk else p.soluk) }
}

@Composable
private fun AltDugme(ad: String, simge: Int, p: Palet, tikla: () -> Unit) = Row(Modifier.height(122.dp).clickable(role = Role.Button, onClick = tikla).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
    Im(simge, p.yazi); Spacer(Modifier.width(14.dp)); Yz(ad, 26, p.yazi)
}

/** Arac solda tam boy, bilgiler sagda. Menu alttaki ortak cubuktadir. */
@Composable
internal fun EvKokpit(d: Durum.Ekran, p: Palet, sahne: Int, saat: String, tarih: String, durum: String, hiz: Int?, i: Islem, serit: @Composable (Modifier) -> Unit) = Box(Modifier.fillMaxSize().background(p.zemin)) {
    Image(painterResource(sahne), null, Modifier.align(Alignment.TopStart).requiredHeight(720.dp).fillMaxWidth().offset(y = 56.dp), contentScale = ContentScale.Crop, alignment = Alignment.TopStart)
    serit(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 20.dp).width(760.dp))
    Column(Modifier.align(Alignment.TopEnd).padding(end = 52.dp, top = 44.dp).width(400.dp)) {
        Saat(saat, 136, p, -4f)
        Spacer(Modifier.height(12.dp))
        Yz(hizli(tarih, hiz), 28, p.soluk, m = Modifier.padding(start = 4.dp))
        Spacer(Modifier.height(36.dp))
        Yatay(p)
        Row(Modifier.height(88.dp), verticalAlignment = Alignment.CenterVertically) { Im(R.drawable.y_telefon, p.yazi); Spacer(Modifier.width(16.dp)); Yz(durum, 28, p.yazi) }
        Yatay(p)
        Spacer(Modifier.height(22.dp))
        val (ad, frekans) = calan(d)
        Row(verticalAlignment = Alignment.Bottom) { Yz(ad, 36, p.yazi, FontWeight.Medium, Modifier.weight(1f), baslik = true); Yz(frekans, 28, p.soluk, m = Modifier.padding(start = 16.dp, bottom = 2.dp)) }
        Spacer(Modifier.height(6.dp))
        Medya(p, i, Modifier.fillMaxWidth(), Arrangement.SpaceBetween)
    }
}

/** Arac arkadan, stop lambalari yanik; menu yalnizca yazidan olusur. */
@Composable
internal fun EvStop(d: Durum.Ekran, p: Palet, sahne: Int, saat: String, tarih: String, carplay: String, hiz: Int?, i: Islem, serit: @Composable (Modifier) -> Unit) = Box(Modifier.fillMaxSize().background(p.zemin)) {
    Image(painterResource(sahne), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(1f, -.4f))
    Column(Modifier.align(Alignment.TopStart).padding(start = 40.dp, top = 24.dp).width(430.dp)) {
        Column(Modifier.fillMaxWidth().height(142.dp).clickable(role = Role.Button, onClick = i.carplay).padding(start = 16.dp), verticalArrangement = Arrangement.Center) {
            Yz("CarPlay", 76, p.yazi, FontWeight.Medium, baslik = true, harf = -2f, yukseklik = 1f)
            Spacer(Modifier.height(8.dp))
            Yz(carplay, 26, p.soluk, m = Modifier.padding(start = 3.dp))
        }
        Yatay(p, Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
        val (ad, frekans) = calan(d)
        Satir("Radyo", if (frekans == "Kapalı") frekans else listOf(frekans, ad).filter { it.isNotEmpty() }.joinToString(" "), p, i.radyo)
        Satir("Yansıt", if (d.yansiyor) "Açık" else "", p) { i.yansit(false) }
        Satir("İnternet", internetYazisi(d), p, i.internet)
        Satir("Sürüş", hiz?.takeIf { it > 0 }?.let { "$it km/sa" } ?: "", p) { i.sayfa(Sayfa.SURUS) }
        Satir("Telefon", "", p) { i.sayfa(Sayfa.TELEFON) }
        Satir("Uygulamalar", "", p) { i.sayfa(Sayfa.UYGULAMALAR) }
        Satir("Ayarlar", "", p) { i.sayfa(Sayfa.AYARLAR) }
    }
    Row(Modifier.align(Alignment.TopEnd).padding(end = 56.dp, top = 40.dp), verticalAlignment = Alignment.Bottom) { Yz(tarih, 26, p.soluk, m = Modifier.padding(end = 20.dp, bottom = 10.dp)); Saat(saat, 84, p, -3f) }
    serit(Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = 128.dp).width(700.dp))
    Medya(p, i, Modifier.align(Alignment.BottomEnd).padding(end = 40.dp, bottom = 20.dp))
}

@Composable
private fun Satir(ad: String, deger: String, p: Palet, tikla: () -> Unit) = Row(
    Modifier.width(400.dp).height(70.dp).clickable(role = Role.Button, onClick = tikla).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically,
) { Yz(ad, 36, p.yazi, FontWeight.Medium, baslik = true); Yz(deger, 24, p.soluk, m = Modifier.weight(1f).padding(start = 20.dp), hiza = androidx.compose.ui.text.style.TextAlign.End) }

/** Butun sayfalarda ayni yerde duran menu. CarPlay hep sol altta, surucuye en yakin kosededir. */
@Composable
internal fun Cubuk(d: Durum.Ekran, p: Palet, sayfa: Sayfa, i: Islem) = Row(Modifier.fillMaxWidth().height(112.dp).background(p.cubuk)) {
    Row(Modifier.width(209.dp).fillMaxHeight().background(p.ana).clickable(role = Role.Button, onClick = i.carplay), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Im(R.drawable.y_telefon, p.anaYazi, 36); Spacer(Modifier.width(12.dp)); Yz("CarPlay", 30, p.anaYazi, FontWeight.SemiBold, baslik = true)
    }
    val h by Radyo.hal.collectAsState()
    Box(Modifier.width(96.dp).fillMaxHeight().background(if (sayfa == Sayfa.EV) p.secili else p.cubuk).clickable(role = Role.Button) { i.sayfa(Sayfa.EV) }.semantics { contentDescription = "Ana ekran" }, contentAlignment = Alignment.Center) { Im(if (sayfa == Sayfa.EV) R.drawable.y_ev_dolu else R.drawable.y_ev, p.yazi, 38) }
    CubukDugme("Sürüş", R.drawable.y_surus, R.drawable.y_surus_dolu, sayfa == Sayfa.SURUS, p) { i.sayfa(Sayfa.SURUS) }
    CubukDugme(if (h.acik && h.frekans > 0) RadyoKural.yaziyla(h.frekans) else "Radyo", R.drawable.y_radyo, R.drawable.y_radyo_dolu, sayfa == Sayfa.RADYO, p, "Radyo", h.acik, i.radyo)
    CubukDugme("Yansıt", R.drawable.y_yansit, R.drawable.y_yansit_dolu, sayfa == Sayfa.YANSIT, p) { i.yansit(false) }
    CubukDugme("İnternet", R.drawable.y_internet, R.drawable.y_internet_dolu, sayfa == Sayfa.INTERNET, p, etkin = d.internet, tikla = i.internet)
    CubukDugme("Telefon", R.drawable.y_arama, R.drawable.y_arama_dolu, sayfa == Sayfa.TELEFON, p) { i.sayfa(Sayfa.TELEFON) }
    CubukDugme("Uygulamalar", R.drawable.y_uygulamalar, R.drawable.y_uygulamalar_dolu, sayfa == Sayfa.UYGULAMALAR, p) { i.sayfa(Sayfa.UYGULAMALAR) }
    CubukDugme("Ayarlar", R.drawable.y_ayarlar, R.drawable.y_ayarlar_dolu, sayfa == Sayfa.AYARLAR, p) { i.sayfa(Sayfa.AYARLAR) }
}

@Composable
private fun RowScope.CubukDugme(ad: String, simge: Int, dolu: Int, secili: Boolean, p: Palet, okunan: String? = null, etkin: Boolean = false, tikla: () -> Unit) = Column(
    Modifier.weight(1f).fillMaxHeight().background(if (secili) p.secili else p.cubuk).clickable(role = Role.Button, onClick = tikla).then(if (okunan != null) Modifier.semantics { contentDescription = okunan } else Modifier),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) { Im(if (secili || etkin) dolu else simge, p.yazi); Spacer(Modifier.height(8.dp)); Yz(ad, 24, p.yazi, if (secili) FontWeight.SemiBold else FontWeight.Normal, harf = -.6f, yukseklik = 1.2f) }
