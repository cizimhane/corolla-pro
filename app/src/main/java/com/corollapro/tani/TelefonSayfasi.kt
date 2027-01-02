package com.corollapro.tani

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class TelefonBolum(val ad: String) { TUSLAR("Tuşlar"), SONLAR("Son aramalar"), REHBER("Rehber"), CIHAZLAR("Cihazlar") }

private val Yesil = Color(0xFF2E9E5B)
private val Kirmizi = Color(0xFFD93A32)

@Composable
internal fun TelefonSayfasi(d: Durum.Ekran, p: Palet, bolum: TelefonBolum, i: Islem) {
    val h by Telefon.hal.collectAsState()
    if (d.bagli && h.gorusme == Gorusme.YOK) return CarplayArama(p, i)
    if (h.gorusme != Gorusme.YOK) return GorusmeEkrani(h, p)
    if (d.gecis == Yon.CARPLAY) return Box(Modifier.fillMaxSize().background(p.zemin)) { Bos("iPhone aranıyor", "Bağlanınca CarPlay kendiliğinden açılır. iPhone'un Bluetooth'u açık ve yakında olsun.", p, "Vazgeç", i.gecisIptal) }
    YanMenu(TelefonBolum.entries.map { it.ad }, bolum.ordinal, p, sec = { i.telefonBolum(TelefonBolum.entries[it]) }) {
        when {
            h.hata -> Bos("Telefon modülüne ulaşılamadı", "Ekranın kendi Bluetooth sayfasını kullanabilirsin.", p, "Bluetooth sayfasını aç", i.bluetooth)
            bolum == TelefonBolum.CIHAZLAR -> Cihazlar(h, p, i)
            !h.bagli -> Bos("Telefon bağlı değil", "Cihazlar bölümünden telefonunu seç. CarPlay bağlandığında aramalar CarPlay'den yapılır.", p, "Cihazlara git") { i.telefonBolum(TelefonBolum.CIHAZLAR) }
            bolum == TelefonBolum.TUSLAR -> Tuslar(h, p)
            bolum == TelefonBolum.SONLAR -> Sonlar(h, p)
            else -> Rehber(h, p)
        }
    }
}

@Composable
private fun Bos(baslik: String, alt: String, p: Palet, dugme: String, tikla: () -> Unit) = Column(Modifier.fillMaxSize().padding(horizontal = 56.dp), verticalArrangement = Arrangement.Center) {
    Yz(baslik, 44, p.yazi, FontWeight.Medium, baslik = true, harf = -.5f); Spacer(Modifier.height(12.dp)); Yz(alt, 28, p.soluk, satir = 3); Spacer(Modifier.height(30.dp)); YzDugme(dugme, p, dolu = true, tikla = tikla)
}

@Composable
private fun CarplayArama(p: Palet, i: Islem) = Box(Modifier.fillMaxSize().background(p.zemin)) { Bos("Aramalar CarPlay'den yapılıyor", "CarPlay bağlıyken iPhone aramaları kendisi yönetir. Telefon uygulamasını CarPlay ekranında aç ya da Siri'ye söyle.", p, "CarPlay'i aç", i.carplay) }

@Composable
private fun Yuvarlak(simge: Int, ad: String, renk: Color, yazi: Color, boy: Int = 104, tikla: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(boy.dp).clip(CircleShape).background(renk).clickable(role = Role.Button, onClick = tikla).semantics { contentDescription = ad }, contentAlignment = Alignment.Center) { Im(simge, yazi, (boy * .42f).toInt()) }
}

@Composable
private fun GorusmeEkrani(h: Telefon.Hal, p: Palet) {
    var simdi by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var tuslar by remember { mutableStateOf(false) }
    LaunchedEffect(h.gorusme) { while (true) { simdi = SystemClock.elapsedRealtime(); delay(1_000) } }
    val kisi = h.kim
    Row(Modifier.fillMaxSize().background(p.zemin).padding(horizontal = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val sn = ((simdi - h.basMs) / 1000).coerceAtLeast(0)
            Yz(when (h.gorusme) { Gorusme.GELEN -> "Gelen arama"; Gorusme.ARANIYOR -> "Aranıyor"; else -> "%d:%02d".format(sn / 60, sn % 60) }, 32, p.soluk)
            Spacer(Modifier.height(10.dp)); Yz(kisi?.gorunen ?: "Bilinmeyen numara", 68, p.yazi, FontWeight.Medium, baslik = true, harf = -1.5f, satir = 2, yukseklik = 1.1f)
            if (kisi?.ad != null) { Spacer(Modifier.height(8.dp)); Yz(kisi.numara, 30, p.soluk) }
            Spacer(Modifier.height(48.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                if (h.gorusme == Gorusme.GELEN) Yuvarlak(R.drawable.y_arama_dolu, "Cevapla", Yesil, Color.White, 124) { Telefon.cevapla() }
                Yuvarlak(R.drawable.y_kapat_arama, if (h.gorusme == Gorusme.GELEN) "Reddet" else "Aramayı bitir", Kirmizi, Color.White, 124) { Telefon.bitir() }
                if (h.gorusme == Gorusme.SURUYOR) {
                    Yuvarlak(if (h.sessiz) R.drawable.y_mikrofon_kapali else R.drawable.y_mikrofon, "Mikrofonu kapat", if (h.sessiz) p.ana else p.secili, if (h.sessiz) p.anaYazi else p.yazi, 124) { Telefon.sessizDegis() }
                    Yuvarlak(R.drawable.y_telefon, "Sesi telefona ver", p.secili, p.yazi, 124) { Telefon.sesiTasi() }
                    Yuvarlak(R.drawable.y_tuslar, "Tuş takımı", if (tuslar) p.ana else p.secili, if (tuslar) p.anaYazi else p.yazi, 124) { tuslar = !tuslar }
                }
            }
        }
        if (tuslar) TusTakimi(p, Modifier.width(360.dp).height(480.dp), TUSLAR) { Telefon.tus(it[0]) }
    }
}

private val TUSLAR = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")

@Composable
private fun Tuslar(h: Telefon.Hal, p: Palet) {
    var no by remember { mutableStateOf("") }
    Row(Modifier.fillMaxSize().padding(start = 56.dp, end = 40.dp, top = 24.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Yz(h.telefonAdi ?: "Telefon bağlı", 26, p.soluk)
            Spacer(Modifier.weight(1f))
            val bulunan = remember(no, h.rehber) { if (no.length < 3) emptyList() else h.rehber.filter { no in Numara.temiz(it.numara) }.take(3) }
            Yz(no.ifEmpty { "Numara gir" }, 60, if (no.isEmpty()) p.soluk else p.yazi, if (no.isEmpty()) FontWeight.Light else FontWeight.Medium, baslik = true, harf = -1f)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.height(168.dp)) { bulunan.forEach { k -> Row(Modifier.fillMaxWidth().height(56.dp).clickable(role = Role.Button) { no = Numara.temiz(k.numara) }, verticalAlignment = Alignment.CenterVertically) { Yz(k.gorunen, 26, p.yazi, m = Modifier.weight(1f)); Yz(k.numara, 24, p.soluk) } } }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Yuvarlak(R.drawable.y_arama_dolu, "Ara", if (no.isEmpty()) p.secili else Yesil, if (no.isEmpty()) p.soluk else Color.White, 112) { if (no.isNotEmpty()) { Telefon.ara(no); no = "" } }
                if (no.isNotEmpty()) ImDugme(R.drawable.y_sil, "Sil", p.yazi) { no = no.dropLast(1) }
            }
        }
        TusTakimi(p, Modifier.width(420.dp).fillMaxHeight(), TUSLAR) { if (no.length < 20) no += it }
    }
}

@Composable
private fun KisiSatiri(k: Kisi, alt: String?, simge: Int?, p: Palet, renk: Color = p.yazi) = Column {
    Row(Modifier.fillMaxWidth().height(92.dp).clickable(role = Role.Button) { Telefon.ara(k.numara) }, verticalAlignment = Alignment.CenterVertically) {
        if (simge != null) { Im(simge, if (renk == p.yazi) p.soluk else renk, 28); Spacer(Modifier.width(18.dp)) }
        Column(Modifier.weight(1f).padding(end = 20.dp)) { Yz(k.gorunen, 30, renk, FontWeight.Medium); if (alt != null) Yz(alt, 24, p.soluk) }
        Im(R.drawable.y_arama, p.yazi, 32)
    }
    Yatay(p)
}

@Composable
private fun Sonlar(h: Telefon.Hal, p: Palet) {
    if (h.sonlar.isEmpty()) return Box(Modifier.fillMaxSize().padding(56.dp)) { Baslik("Son aramalar", p, "Telefonun listesi bekleniyor. iPhone sorarsa kişilerin paylaşılmasına izin ver.") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp)) {
        itemsIndexed(h.sonlar) { _, s ->
            val cevapsiz = s.tur == AramaTuru.CEVAPSIZ
            KisiSatiri(s.kisi, listOfNotNull(if (cevapsiz) "Cevapsız" else if (s.tur == AramaTuru.GELEN) "Gelen" else "Giden", s.kisi.numara.takeIf { s.kisi.ad != null }).joinToString(", "), if (s.tur == AramaTuru.GIDEN) R.drawable.y_giden else R.drawable.y_gelen, p, if (cevapsiz) uyariRengi(p) else p.yazi)
        }
    }
}

@Composable
private fun Rehber(h: Telefon.Hal, p: Palet) {
    if (h.rehber.isEmpty()) return Bos(if (h.rehberYukleniyor) "Rehber alınıyor" else "Rehber boş", "iPhone'da Ayarlar, Bluetooth içinde bu ekranın yanındaki i simgesine dokun ve Kişileri Eşzamanla'yı aç.", p, if (h.rehberYukleniyor) "Bekle" else "Rehberi al") { Telefon.rehberYenile() }
    val liste = rememberLazyListState(); val k = rememberCoroutineScope()
    val harfler = remember(h.rehber) { h.rehber.mapIndexed { n, x -> x.gorunen.trim().take(1).uppercase(java.util.Locale("tr")).let { if (it.firstOrNull()?.isLetter() == true) it else "#" } to n }.distinctBy { it.first } }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), liste, contentPadding = PaddingValues(start = 48.dp, end = 24.dp, top = 16.dp, bottom = 16.dp)) { items(h.rehber) { KisiSatiri(it, it.numara.takeIf { _ -> it.ad != null }, null, p) } }
        Dikey(p)
        // Dokunma alani yeterli kalsin diye harfler iki sutunda ve kaydirilabilir durur.
        LazyColumn(Modifier.width(168.dp).fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(harfler.chunked(2)) { cift -> Row { cift.forEach { (c, n) -> Box(Modifier.size(84.dp, 76.dp).clickable(role = Role.Button) { k.launch { liste.scrollToItem(n) } }, contentAlignment = Alignment.Center) { Yz(c, 30, p.yazi, FontWeight.Medium, baslik = true, hiza = TextAlign.Center) } } } }
        }
    }
}

@Composable
private fun Cihazlar(h: Telefon.Hal, p: Palet, i: Islem) { val c = androidx.compose.ui.platform.LocalContext.current; val sirali = remember(h.esli) { Gecis.sirali(c, h.esli) }; LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 28.dp)) {
    item {
        Row(verticalAlignment = Alignment.CenterVertically) { Baslik("Cihazlar", p, if (h.bagli) "${h.telefonAdi ?: "Telefon"} bağlı." else "Bağlanmak için telefonuna dokun.", Modifier.weight(1f)); if (h.bagli) YzDugme("Bağlantıyı kes", p) { Telefon.kes() } }
        Spacer(Modifier.height(22.dp)); Yatay(p)
    }
    items(sirali) { t ->
        val bu = h.bagli && t.adres == h.adres
        Row(Modifier.fillMaxWidth().height(92.dp).clickable(role = Role.Button) { if (!bu) { Telefon.baglan(t); i.telefon(t.adres) } }, verticalAlignment = Alignment.CenterVertically) {
            Im(R.drawable.y_telefon, p.yazi); Spacer(Modifier.width(18.dp)); Yz(t.ad, 30, p.yazi, if (bu) FontWeight.SemiBold else FontWeight.Normal, Modifier.weight(1f))
            if (bu) Im(R.drawable.y_tamam, p.yazi) else if (h.baglaniyor == t.adres) Yz("Bağlanıyor", 26, p.soluk)
        }
        Yatay(p)
    }
    val yeni = h.bulunan.filter { b -> h.esli.none { it.adres == b.second.adres } }
    items(yeni) { (yer, t) ->
        Row(Modifier.fillMaxWidth().height(92.dp).clickable(role = Role.Button) { Telefon.esle(yer, t) }, verticalAlignment = Alignment.CenterVertically) { Im(R.drawable.y_arti, p.yazi); Spacer(Modifier.width(18.dp)); Yz(t.ad, 30, p.yazi, m = Modifier.weight(1f)); Yz(if (h.baglaniyor == t.adres) "Eşleşiyor" else "Yeni", 26, p.soluk) }
        Yatay(p)
    }
    item {
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { YzDugme(if (h.araniyor) "Aranıyor" else "Yeni telefon ara", p, dolu = true, acik = !h.araniyor) { Telefon.tara() }; YzDugme("Ekranın Bluetooth sayfası", p, tikla = i.bluetooth) }
    }
} }
