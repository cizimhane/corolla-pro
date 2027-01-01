package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Canvas as Cizim
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun Baslik(s: String, p: Palet, alt: String? = null, m: Modifier = Modifier) = Column(m) {
    Yz(s, 48, p.yazi, FontWeight.Medium, baslik = true, harf = -1f, yukseklik = 1.1f)
    if (alt != null) { Spacer(Modifier.height(10.dp)); Yz(alt, 28, p.soluk, satir = 2) }
}

// --- Radyo. Gozu almamasi icin gunduz de koyu renktedir. ---
private const val BAS = 8750f
private const val SON = 10800f

@Composable
internal fun RadyoSayfasi(p: Palet, i: Islem) {
    val h by Radyo.hal.collectAsState()
    Column(Modifier.fillMaxSize().background(p.zemin)) {
        Row(Modifier.fillMaxWidth().weight(1f).padding(start = 48.dp, end = 32.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Yz(RadyoKural.yaziyla(h.frekans), 176, p.yazi, FontWeight.Light, baslik = true, harf = -8f, yukseklik = 1f)
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f)) {
                Yz(h.ad ?: "FM", 40, p.yazi, FontWeight.Medium, baslik = true)
                Yz(if (!h.var_) "Bu ekranda açılamadı" else if (h.araniyor) "Aranıyor" else if (!h.acik) "Kapalı" else h.metin ?: "Çalıyor", 24, p.soluk)
            }
            ImDugme(R.drawable.y_onceki, "Geri ara", p.yazi, 92) { i.radyoSayfa { Radyo.ara(it, false) } }
            Adimla("−0.1", "0,1 geri", p) { i.radyoSayfa { Radyo.adim(it, -1) } }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(112.dp).clip(RoundedCornerShape(56.dp)).background(p.ana).clickable(role = Role.Button) { i.radyoSayfa { if (h.acik) Radyo.kapat() else Radyo.ac(it) } }.semantics { contentDescription = if (h.acik) "Radyoyu kapat" else "Radyoyu aç" },
                contentAlignment = Alignment.Center,
            ) { Im(if (h.acik) R.drawable.y_duraklat else R.drawable.y_cal, p.anaYazi, 48) }
            Spacer(Modifier.width(8.dp))
            Adimla("+0.1", "0,1 ileri", p) { i.radyoSayfa { Radyo.adim(it, 1) } }
            ImDugme(R.drawable.y_sonraki, "İleri ara", p.yazi, 92) { i.radyoSayfa { Radyo.ara(it, true) } }
        }
        Cetvel(h, p, i)
        Spacer(Modifier.height(36.dp))
        Yatay(p)
        Row(Modifier.fillMaxWidth().height(116.dp)) {
            val kayitli = h.kayitli.any { it.frekans == h.frekans }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                if (h.kayitli.isEmpty()) Box(Modifier.fillMaxSize().padding(horizontal = 48.dp), contentAlignment = Alignment.CenterStart) { Yz("Dinlediğin kanalı kaydet, burada tek dokunuşla açılsın.", 26, p.soluk, satir = 2) }
                val en = maxOf(190f, maxWidth.value / maxOf(1, h.kayitli.size))
                Row(Modifier.fillMaxHeight().horizontalScroll(rememberScrollState())) {
                    h.kayitli.forEach { k ->
                        val s = k.frekans == h.frekans && h.acik
                        Row(Modifier.width(en.dp).fillMaxHeight()) {
                            Column(
                                Modifier.weight(1f).fillMaxHeight().background(if (s) p.ana else p.zemin).clickable(role = Role.Button) { i.radyoSayfa { Radyo.git(it, k.frekans) } }.padding(horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                Yz(RadyoKural.yaziyla(k.frekans), 40, if (s) p.anaYazi else p.yazi, if (s) FontWeight.SemiBold else FontWeight.Medium, baslik = true, yukseklik = 1.1f)
                                if (k.ad != null) Yz(k.ad, 24, if (s) p.anaSoluk else p.soluk)
                            }
                            if (k != h.kayitli.last()) Dikey(p)
                        }
                    }
                }
            }
            if (h.frekans > 0) {
                Dikey(p)
                Row(Modifier.width(256.dp).fillMaxHeight().clickable(role = Role.Button) { i.radyoSayfa { Radyo.kaydetVeyaSil(it) } }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Im(if (kayitli) R.drawable.y_eksi else R.drawable.y_arti, p.yazi, 28); Spacer(Modifier.width(10.dp)); Yz(if (kayitli) "Listeden çıkar" else "Kanalı kaydet", 24, p.yazi)
                }
            }
        }
        Yatay(p)
        Spacer(Modifier.height(36.dp))
    }
}

@Composable
private fun Adimla(s: String, ad: String, p: Palet, tikla: () -> Unit) = Box(
    Modifier.size(92.dp, 96.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = tikla).semantics { contentDescription = ad }, contentAlignment = Alignment.Center,
) { Yz(s, 30, p.yazi, FontWeight.Medium, baslik = true) }

/** Frekans cetveli; uzerine dokununca o kanala gider. */
@Composable
private fun Cetvel(h: Radyo.Hal, p: Palet, i: Islem) {
    val olcer = rememberTextMeasurer()
    val yazi = TextStyle(color = p.soluk, fontSize = 24.sp, fontFamily = RedHatText)
    Cizim(
        Modifier.fillMaxWidth().height(124.dp).pointerInput(Unit) {
            detectTapGestures { o -> val k = 56.dp.toPx(); val f = BAS + (o.x - k) / (size.width - 2 * k) * (SON - BAS); i.radyoSayfa { Radyo.git(it, Math.round(f.coerceIn(BAS, SON) / 10f) * 10) } }
        }.semantics { contentDescription = "Frekans cetveli" },
    ) {
        val k = 56.dp.toPx()
        fun x(f: Int) = k + (f - BAS) / (SON - BAS) * (size.width - 2 * k)
        for (f in 8750..10800 step 50) {
            val tam = f % 100 == 0
            drawLine(p.yazi.copy(alpha = if (tam) .6f else .28f), Offset(x(f), (if (tam) 28 else 44).dp.toPx()), Offset(x(f), 72.dp.toPx()), 2.dp.toPx())
        }
        for (f in 8800..10800 step 400) { val o = olcer.measure("${f / 100}", yazi); drawText(o, topLeft = Offset(x(f) - o.size.width / 2, 90.dp.toPx())) }
        h.kayitli.forEach { if (it.frekans != h.frekans) drawCircle(p.yazi, 5.dp.toPx(), Offset(x(it.frekans), 10.dp.toPx())) }
        if (h.frekans in 8750..10800) drawLine(if (h.acik) StopKirmizi else p.soluk, Offset(x(h.frekans), 3.dp.toPx()), Offset(x(h.frekans), 80.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
    }
}

// --- Yansit ---
@Composable
internal fun YansitSayfasi(d: Durum.Ekran, p: Palet, i: Islem) = Column(Modifier.fillMaxSize().background(p.zemin)) {
    Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Baslik(
            "Telefonun ekranını yansıt", p,
            when {
                d.yansiyor -> "Görüntü geldi. Bitirince CarPlay kendiliğinden döner."
                !d.internet -> "Önce iPhone'da Ayarlar, Kişisel Erişim Noktası sayfasını aç."
                else -> "Ekran hazır, iPhone'da üç adım kaldı."
            }, Modifier.weight(1f).padding(end = 32.dp),
        )
        YzDugme("ZLink'i aç", p, tikla = i.zlink)
    }
    Yatay(p)
    Row(Modifier.fillMaxWidth().height(330.dp)) {
        AdimSutunu(1, R.drawable.y_telefon_ince, "Denetim Merkezi'ni aç", "Sağ üstten aşağı kaydır", p)
        Dikey(p)
        AdimSutunu(2, R.drawable.y_kopya, "Ekran Yansıtma'yı seç", "Üst üste iki dikdörtgen", p)
        Dikey(p)
        AdimSutunu(3, R.drawable.y_yansit_ince, d.yayinAdi?.let { "“$it” adını seç" } ?: "Araç ekranını seç", "Görüntü kendiliğinden gelir", p)
    }
    Yatay(p)
    Spacer(Modifier.height(40.dp))
}

@Composable
private fun RowScope.AdimSutunu(no: Int, simge: Int, ad: String, alt: String, p: Palet) = Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 40.dp, vertical = 28.dp), verticalArrangement = Arrangement.SpaceBetween) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Yz("$no", 72, p.yazi, FontWeight.Light, baslik = true, yukseklik = 1f); Im(simge, p.yazi, 60) }
    Column { Yz(ad, 32, p.yazi, FontWeight.Medium, baslik = true, satir = 2, yukseklik = 1.2f); Spacer(Modifier.height(8.dp)); Yz(alt, 24, p.soluk) }
}

// --- Internet ---
@Composable
internal fun InternetSayfasi(d: Durum.Ekran, p: Palet, i: Islem) {
    val c = LocalContext.current
    val olmadi = !d.internet && d.gecis != Yon.INTERNET
    Row(Modifier.fillMaxSize().background(p.zemin).padding(horizontal = 40.dp, vertical = 48.dp), horizontalArrangement = Arrangement.spacedBy(80.dp)) {
        Column(Modifier.weight(1f)) {
            if (d.internet) {
                Baslik("İnternet açık", p, "iPhone'un bağlantısı kullanılıyor. CarPlay bu sırada kapalı kalır.")
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (remember { c.packageManager.getLaunchIntentForPackage(YOUTUBE) != null }) YzDugme("YouTube", p) { i.uygulama(YOUTUBE) }
                    YzDugme("Uygulamalar", p) { i.sayfa(Sayfa.UYGULAMALAR) }
                }
            } else {
                Baslik("iPhone'da bu sayfayı aç", p)
                Spacer(Modifier.height(32.dp))
                Yol(R.drawable.y_ayar_ince, "Ayarlar", p)
                Spacer(Modifier.height(22.dp))
                Yol(R.drawable.y_bag, "Kişisel Erişim Noktası", p)
                Spacer(Modifier.height(32.dp))
                Yz("Sayfa açık kalınca ekran iPhone'u bulur ve kendisi bağlanır.", 26, p.soluk, satir = 3)
            }
        }
        Column(Modifier.weight(1f)) {
            Yatay(p)
            Asama("CarPlay kapatıldı", !d.bagli, !d.bagli || !olmadi, p); Yatay(p)
            Asama("Ekranın Wi-Fi'ı açıldı", d.wifiAcik || d.internet, !olmadi, p); Yatay(p)
            Asama(if (d.internet) "iPhone'un internetine bağlandı" else if (olmadi) "iPhone'un interneti bulunamadı" else "iPhone'un interneti aranıyor", d.internet, !olmadi, p); Yatay(p)
            Spacer(Modifier.weight(1f))
            if (olmadi) { YzDugme("Yeniden dene", p, Modifier.fillMaxWidth(), dolu = true, tikla = i.internetDene); Spacer(Modifier.height(16.dp)) }
            YzDugme(if (d.internet || olmadi) "CarPlay'e dön" else "Vazgeç, CarPlay'e dön", p, Modifier.fillMaxWidth(), dolu = d.internet, tikla = i.carplay)
        }
    }
}

@Composable
private fun Yol(simge: Int, s: String, p: Palet) = Row(verticalAlignment = Alignment.CenterVertically) { Im(simge, p.yazi, 60); Spacer(Modifier.width(22.dp)); Yz(s, 34, p.yazi, FontWeight.Medium, baslik = true) }

@Composable
private fun Asama(s: String, tamam: Boolean, surer: Boolean, p: Palet) = Row(Modifier.fillMaxWidth().height(88.dp), verticalAlignment = Alignment.CenterVertically) {
    Im(if (tamam) R.drawable.y_tamam else R.drawable.y_bekle, if (tamam || surer) p.yazi else p.soluk); Spacer(Modifier.width(18.dp))
    Yz(s, 28, if (tamam) p.soluk else p.yazi, if (tamam) FontWeight.Normal else FontWeight.SemiBold)
}

internal const val YOUTUBE = "com.google.android.youtube"

// --- Bir kez verilen izinler ---
@Composable
internal fun IzinSayfasi(p: Palet, surum: Int, i: Islem) {
    val c = LocalContext.current
    val ayar = remember(surum) { android.provider.Settings.System.canWrite(c) }
    val yardimci = remember(surum) { YansitmaYardimci.onayli(c) }
    Column(Modifier.fillMaxSize().background(p.zemin).padding(horizontal = 40.dp, vertical = 40.dp)) {
        Baslik("Tek dokunuş için bir kez izin ver", p, "İnternet ve Yansıt sonra kendiliğinden çalışır, bu sayfa bir daha çıkmaz.")
        Spacer(Modifier.height(24.dp))
        Yatay(p)
        IzinSatiri(p, "Wi-Fi'ı uygulama açsın", "Açılan sayfadaki anahtarı aç, sonra geri dön.", ayar, i.izinAyar); Yatay(p)
        IzinSatiri(p, "Düğmelere senin yerine dokunsun", "Yalnızca ZLink'in bağlantı seçimine ve Wi-Fi penceresine dokunur.", yardimci, i.izinYardimci); Yatay(p)
        Spacer(Modifier.weight(1f))
        YzDugme(if (ayar && yardimci) "Devam et" else "İzinsiz devam et", p, Modifier.width(360.dp), dolu = ayar && yardimci, tikla = i.izinBitti)
    }
}

@Composable
internal fun IzinSatiri(p: Palet, ad: String, aciklama: String, tamam: Boolean, ver: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 116.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 28.dp)) { Yz(ad, 30, p.yazi, FontWeight.Medium); Spacer(Modifier.height(4.dp)); Yz(aciklama, 24, p.soluk, satir = 2) }
    if (tamam) Row(verticalAlignment = Alignment.CenterVertically) { Im(R.drawable.y_tamam, p.yazi, 30); Spacer(Modifier.width(10.dp)); Yz("Tamam", 26, p.yazi) }
    else YzDugme("İzin ver", p, dolu = true, yuk = 80, tikla = ver)
}

// --- Uygulamalar ---
private class Uyg(val paket: String, val ad: String, val simge: ImageBitmap)

@Composable
internal fun Cekmece(p: Palet, ac: (String) -> Unit) {
    val c = LocalContext.current
    val liste by produceState<List<Uyg>>(emptyList()) { value = withContext(Dispatchers.IO) { uygulamalar(c) } }
    LazyVerticalGrid(GridCells.Adaptive(180.dp), Modifier.fillMaxSize().background(p.zemin), contentPadding = PaddingValues(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(liste, key = { it.paket }) { u ->
            Column(Modifier.height(168.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { ac(u.paket) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Image(u.simge, null, Modifier.size(76.dp)); Spacer(Modifier.height(12.dp)); Yz(u.ad, 24, p.yazi, hiza = TextAlign.Center)
            }
        }
    }
}

private fun uygulamalar(c: Context): List<Uyg> {
    val pm = c.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != c.packageName }.distinctBy { it.activityInfo.packageName }.mapNotNull { b ->
        runCatching {
            val g = b.loadIcon(pm)
            val m = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
            g.setBounds(0, 0, 144, 144); g.draw(Canvas(m))
            Uyg(b.activityInfo.packageName, b.loadLabel(pm).toString(), m.asImageBitmap())
        }.getOrNull()
    }.sortedWith(compareBy(java.text.Collator.getInstance(Locale("tr"))) { it.ad })
}
