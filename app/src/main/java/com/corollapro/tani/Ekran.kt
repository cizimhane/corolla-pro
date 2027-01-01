package com.corollapro.tani

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Adim(val baslik: String, val aciklama: String, val dugme: String, val tamam: Boolean, val atlandi: Boolean, val ac: () -> Unit, val atla: () -> Unit)

private val RedHat = FontFamily(Font(R.font.redhat_light, FontWeight.Light), Font(R.font.redhat_medium, FontWeight.Medium), Font(R.font.redhat_semibold, FontWeight.SemiBold))
private val Yazi = Color(0xFFF4F6F8)
private val Ikincil = Color(0xFFB4BEC7)
private val Cam = Color(0xC7242A31)
private val Cizgi = Color(0x2EFFFFFF)
private val Iyi = Color(0xFF7FD3A0)
private val Dikkat = Color(0xFFF2B84B)
private val Kotu = Color(0xFFF0897B)
private const val HEDEF = 5

@Composable
private fun Metin(s: String, boy: Int, renk: Color = Yazi, kalin: FontWeight = FontWeight.Medium, m: Modifier = Modifier, satir: Int = Int.MAX_VALUE, hiza: TextAlign = TextAlign.Start) =
    Text(s, m, style = TextStyle(color = renk, fontSize = boy.sp, lineHeight = (boy * 1.3f).sp, fontFamily = RedHat, fontWeight = kalin, textAlign = hiza), maxLines = satir, overflow = TextOverflow.Ellipsis)

@Composable
private fun Dugme(s: String, m: Modifier = Modifier, ana: Boolean = false, acik: Boolean = true, tikla: () -> Unit) = Box(
    m.heightIn(min = 76.dp).clip(RoundedCornerShape(20.dp)).background(if (ana) Yazi.copy(alpha = if (acik) 1f else .45f) else Color(0x24FFFFFF))
        .clickable(enabled = acik, role = Role.Button, onClick = tikla).padding(horizontal = 24.dp),
    contentAlignment = Alignment.Center,
) { Metin(s, 24, if (ana) Color(0xFF0E1216) else Yazi, if (ana) FontWeight.SemiBold else FontWeight.Medium, satir = 1) }

@Composable
fun TaniEkrani(
    durum: Durum.Ekran, adimlar: List<Adim>, kod: GitHub.Kod?, mesaj: String?, surum: Surum?, guncelleniyor: Boolean,
    gonder: () -> Unit, guncelle: () -> Unit, wifi: () -> Unit, gelistirici: () -> Unit, kodKapat: () -> Unit,
) = Box(Modifier.fillMaxSize().background(Color(0xFF0B0D10))) {
    Image(painterResource(R.drawable.arka_plan), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 32.dp, top = 30.dp, bottom = 24.dp)) {
        Baslik(durum)
        Spacer(Modifier.height(20.dp))
        val sira = adimlar.indexOfFirst { !it.tamam && !it.atlandi }
        Box(Modifier.width(580.dp).weight(1f)) {
            if (sira >= 0) Kurulum(adimlar, sira) else Test(durum, wifi)
        }
        Spacer(Modifier.height(16.dp))
        Alt(durum, mesaj, surum, guncelleniyor, adimlar.last(), gonder, guncelle, gelistirici)
    }
    if (kod != null) KodEkrani(kod, kodKapat)
}

@Composable
private fun Baslik(d: Durum.Ekran) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Metin("Corolla Tanı", 44, kalin = FontWeight.Light)
    Spacer(Modifier.width(24.dp))
    Box(Modifier.size(12.dp).clip(RoundedCornerShape(6.dp)).background(if (d.servis) Iyi else Dikkat))
    Spacer(Modifier.width(10.dp))
    Metin(if (d.servis) "Kayıt açık" else "Kayıt başlıyor", 20, Ikincil)
    Spacer(Modifier.weight(1f))
    Metin(d.zlinkSurum?.let { "ZLink $it" } ?: "ZLink bulunamadı", 20, Ikincil)
}

@Composable
private fun Kurulum(l: List<Adim>, sira: Int) = Column(Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp)).background(Cam).padding(28.dp)) {
    val a = l[sira]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        l.forEachIndexed { i, x -> Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (x.tamam) Iyi else if (i == sira) Yazi else Cizgi)) }
    }
    Spacer(Modifier.height(22.dp))
    Metin("Kurulum, ${sira + 1}. adım", 20, Ikincil)
    Spacer(Modifier.height(4.dp))
    Metin(a.baslik, 34, kalin = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
    Metin(a.aciklama, 24, Ikincil)
    Spacer(Modifier.weight(1f))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Dugme(a.dugme, Modifier.weight(1f), ana = true, tikla = a.ac)
        Dugme("Atla", Modifier.width(130.dp), tikla = a.atla)
    }
}

@Composable
private fun Test(d: Durum.Ekran, wifi: () -> Unit) = Column(Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp)).background(Cam).padding(28.dp)) {
    val (baslik, yazi) = when {
        d.sayacKapali < HEDEF -> "Wi-Fi'sız deneme" to "Ekranı iPhone'un Wi-Fi'ından çıkar, sonra aracı normal kullan. Her kontak kendiliğinden sayılır."
        d.sayacAcik < HEDEF -> "Wi-Fi'lı deneme" to "Ekranı iPhone'un Wi-Fi'ına bağla, sonra aracı normal kullan. Her kontak kendiliğinden sayılır."
        else -> "Test tamam" to "On kontak kaydedildi. Kayıtları gönder ve Claude'a haber ver."
    }
    Metin(baslik, 34, kalin = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Metin(yazi, 22, Ikincil)
    Spacer(Modifier.height(18.dp))
    Sayac("Wi-Fi kapalı", d.sayacKapali)
    Spacer(Modifier.height(12.dp))
    Sayac("Wi-Fi açık", d.sayacAcik)
    Spacer(Modifier.weight(1f))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val (renk, s) = sonuc(d.kontaklar.lastOrNull())
        Column(Modifier.weight(1f)) {
            Metin("Bu kontak", 20, Ikincil)
            Metin(s, 24, renk, satir = 2)
        }
        Spacer(Modifier.width(16.dp))
        Dugme(if (d.iphoneAgi) "Wi-Fi'dan çık" else "Wi-Fi ayarı", tikla = wifi)
    }
}

private fun sonuc(k: Kontak?): Pair<Color, String> = when (k?.sonuc) {
    "baglandi" -> Iyi to "CarPlay ${"%.0f".format(Locale.US, k.carplaySn)} saniyede bağlandı"
    "koptu" -> Kotu to "Bağlandı, ${k.kopma} kez koptu"
    "bilinmiyor" -> Dikkat to "ZLink açıldı, bağlantı henüz anlaşılmadı"
    "acilmadi" -> Yazi to "CarPlay henüz açılmadı"
    else -> Yazi to "Henüz kayıt yok"
}

@Composable
private fun Sayac(ad: String, n: Int) = Row(verticalAlignment = Alignment.CenterVertically) {
    Metin(ad, 24, m = Modifier.width(170.dp))
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(HEDEF) { Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(if (it < n) Iyi else Cizgi)) }
    }
    Metin("${minOf(n, HEDEF)}/$HEDEF", 24, m = Modifier.width(64.dp), hiza = TextAlign.End)
}

@Composable
private fun Alt(d: Durum.Ekran, mesaj: String?, surum: Surum?, guncelleniyor: Boolean, github: Adim, gonder: () -> Unit, guncelle: () -> Unit, gelistirici: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Cam).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (github.tamam) Dugme(if (d.gonderiliyor) "Gönderiliyor" else "Kayıtları gönder", Modifier.width(264.dp), ana = true, acik = !d.gonderiliyor, tikla = gonder)
        else if (github.atlandi) Dugme("GitHub'a bağlan", Modifier.width(264.dp), ana = true, tikla = github.ac)
        val son = if (d.sonGonderim > 0) "Son gönderim " + SimpleDateFormat("d MMMM HH:mm", Locale("tr")).format(Date(d.sonGonderim)) else "Henüz gönderim yok"
        Metin(d.hata ?: mesaj ?: if (d.bekleyen > 0) "$son, ${d.bekleyen} dosya sırada" else son, 20, if (d.hata != null) Dikkat else Ikincil, m = Modifier.weight(1f).padding(horizontal = 8.dp), satir = 2)
        Dugme(if (guncelleniyor) "Bekle" else if (surum != null) "Yükle" else "Güncelle", ana = surum != null, acik = !guncelleniyor, tikla = guncelle)
        Dugme("Geliştirici", tikla = gelistirici)
    }

@Composable
private fun KodEkrani(k: GitHub.Kod, kapat: () -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0xD9060709)).clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center,
) {
    Row(Modifier.clip(RoundedCornerShape(36.dp)).background(Color(0xFF1B2127)).padding(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Karekod(k.adres, 260.dp)
        Spacer(Modifier.width(44.dp))
        Column(Modifier.width(480.dp)) {
            Metin("iPhone ile okut ve bu kodu yaz", 24, Ikincil)
            Spacer(Modifier.height(10.dp))
            Metin(k.kullanici, 68, kalin = FontWeight.SemiBold, satir = 1)
            Spacer(Modifier.height(10.dp))
            Metin("Okutamazsan: ${k.adres.removePrefix("https://")}", 20, Ikincil)
            Spacer(Modifier.height(4.dp))
            Metin("Onaylayınca bu pencere kendiliğinden kapanır.", 20, Ikincil)
            Spacer(Modifier.height(24.dp))
            Dugme("Vazgeç", Modifier.width(180.dp), tikla = kapat)
        }
    }
}

@Composable
private fun Karekod(s: String, boy: Dp) {
    val b = remember(s) {
        val m = QRCodeWriter().encode(s, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2))
        Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888).also { r -> for (y in 0 until m.height) for (x in 0 until m.width) r.setPixel(x, y, if (m[x, y]) 0xFF0E1216.toInt() else 0xFFFFFFFF.toInt()) }.asImageBitmap()
    }
    Image(b, "GitHub giriş sayfasının karekodu", Modifier.size(boy).clip(RoundedCornerShape(20.dp)), filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
}
