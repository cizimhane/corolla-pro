package com.corollapro.tani

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SurusBolum(val ad: String) { CANLI("Canlı"), YOLCULUK("Yolculuklar"), YAKIT("Yakıt ve LPG"), MOTOR("Motor"), BAKIM("Bakım") }

/** Sol sutunda bolumler, sagda icerik: Surus, Telefon ve Ayarlar ayni kaliptadir. */
@Composable
internal fun YanMenu(adlar: List<String>, secili: Int, p: Palet, en: Int = 260, sec: (Int) -> Unit, icerik: @Composable BoxScope.() -> Unit) = Row(Modifier.fillMaxSize().background(p.zemin)) {
    Column(Modifier.width(en.dp).fillMaxHeight().padding(vertical = 16.dp)) {
        adlar.forEachIndexed { n, a ->
            Box(Modifier.fillMaxWidth().weight(1f, fill = false).height(110.dp).background(if (n == secili) p.secili else p.zemin).clickable(role = Role.Button) { sec(n) }.padding(start = 40.dp, end = 12.dp), contentAlignment = Alignment.CenterStart) { Yz(a, 28, p.yazi, if (n == secili) FontWeight.SemiBold else FontWeight.Normal) }
        }
    }
    Dikey(p)
    Box(Modifier.weight(1f).fillMaxHeight(), content = icerik)
}

/** GPS ornegi eskiyse hiz gosterilmez; ekranda eski hiz kalmasi yanilticidir. */
@Composable
internal fun tazeHiz(onde: Boolean): Int? {
    val h by Yol.hal.collectAsState()
    var simdi by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(onde) { while (onde) { simdi = SystemClock.elapsedRealtime(); delay(1_000) } }
    return h.hiz?.takeIf { maxOf(simdi, h.ornekMs) - h.ornekMs < 4_000 }
}

@Composable
internal fun SurusSayfasi(p: Palet, bolum: SurusBolum, onde: Boolean, i: Islem) = YanMenu(SurusBolum.entries.map { it.ad }, bolum.ordinal, p, sec = { i.surusBolum(SurusBolum.entries[it]) }) {
    when (bolum) {
        SurusBolum.CANLI -> Canli(p, onde, i)
        SurusBolum.YOLCULUK -> Yolculuklar(p)
        SurusBolum.YAKIT -> YakitBolumu(p)
        SurusBolum.MOTOR -> MotorBolumu(p)
        SurusBolum.BAKIM -> BakimBolumu(p)
    }
}

@Composable
private fun Deger(ad: String, deger: String, birim: String?, p: Palet, m: Modifier = Modifier, boy: Int = 46) = Column(m) {
    Yz(ad, 24, p.soluk)
    Spacer(Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.Bottom) { Yz(deger, boy, p.yazi, FontWeight.Light, baslik = true, harf = -1f, yukseklik = 1.1f); if (birim != null) Yz(birim, 24, p.soluk, m = Modifier.padding(start = 8.dp, bottom = 5.dp)) }
}

@Composable
private fun DegerSatiri(p: Palet, l: List<Triple<String, String, String?>>, yuk: Int = 112) = Row(Modifier.fillMaxWidth().height(yuk.dp)) {
    l.forEachIndexed { n, (a, b, c) -> if (n > 0) Dikey(p); Box(Modifier.weight(1f).fillMaxHeight().padding(start = if (n == 0) 48.dp else 28.dp), contentAlignment = Alignment.CenterStart) { Deger(a, b, c, p) } }
}

// --- Canli ---
/** Hiz neden gorunmuyor, surucu acikca bilsin. */
internal fun uyduYazisi(h: Yol.Hal): String = when {
    h.uydu == null -> "GPS açılıyor"
    h.uydu == 0 -> "Uydu görünmüyor. Açık havada birkaç dakika bekle."
    else -> "${h.uydu} uydu görünüyor, konum aranıyor"
}

@Composable
private fun Canli(p: Palet, onde: Boolean, i: Islem) {
    val h by Yol.hal.collectAsState()
    val o by Obd.hal.collectAsState()
    val hiz = tazeHiz(onde)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(1f).padding(start = 48.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.height(200.dp).wrapContentHeight(unbounded = true)) { Yz(hiz?.toString() ?: "–", 232, p.yazi, FontWeight.Light, baslik = true, harf = -10f, yukseklik = 1f) }
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Yz("km/sa", 34, p.yazi, FontWeight.Medium, baslik = true)
                Yz(if (!h.izin) "Konum izni gerekiyor" else if (!h.acik) "Yolculuk kaydı kapalı" else if (h.konumKapali) "Ekranın konum ayarı kapalı" else if (hiz == null) uyduYazisi(h) else if (h.kullanilan > 0) "GPS hızı, ${h.kullanilan} uydu" else "GPS hızı", 24, p.soluk, satir = 2)
            }
            if (!h.izin) YzDugme("İzin ver", p, dolu = true, tikla = i.konumIzni)
            else if (h.konumKapali) { val c = LocalContext.current; YzDugme("Konumu aç", p, dolu = true) { runCatching { c.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
            else Column(horizontalAlignment = Alignment.End) { h.yon?.let { Yz(yonAdi(it), 30, p.yazi, FontWeight.Medium) }; h.rakim?.let { Yz("Rakım $it m", 24, p.soluk) } }
        }
        HizCetveli(hiz, p)
        Spacer(Modifier.height(14.dp))
        Yatay(p)
        val y = h.simdiki
        DegerSatiri(p, listOf(Triple("Bu yolculuk", sayi(y.km), "km"), Triple("Hareket", sureYazisi(y.hareketSn), null), Triple("Ortalama", "${Math.round(y.ortalama)}", "km/sa"), Triple("Bekleme", sureYazisi(y.durmaSn), null)))
        val v = o.veri
        val c = LocalContext.current
        val motor = if (o.durum != Obd.Durum.BAGLI) emptyList() else listOfNotNull(
            v.devir?.let { Triple("Devir", sayi(it.toDouble(), 0), null) }, v.hararet?.let { Triple("Hararet", "$it°", null) }, v.aku?.let { Triple("Akü", sayi(it), "V") }, v.maf?.let { Triple("Anlık tüketim", sayi(ElmCozucu.litreSaat(it, Obd.tur(c))), "L/sa") },
        )
        if (motor.isNotEmpty()) { Yatay(p); DegerSatiri(p, motor) }
    }
}

/** Radyo cetvelinin esi: 0-180 km/sa. */
@Composable
private fun HizCetveli(hiz: Int?, p: Palet) {
    val olcer = rememberTextMeasurer()
    val yazi = TextStyle(color = p.soluk, fontSize = 24.sp, fontFamily = RedHatText)
    Canvas(Modifier.fillMaxWidth().height(104.dp).semantics { contentDescription = "Hız cetveli" }) {
        val k = 52.dp.toPx()
        fun x(v: Int) = k + v / 180f * (size.width - 2 * k)
        for (v in 0..180 step 5) { val tam = v % 20 == 0; drawLine(p.yazi.copy(alpha = if (tam) .6f else .28f), Offset(x(v), (if (tam) 10 else 26).dp.toPx()), Offset(x(v), 54.dp.toPx()), 2.dp.toPx()) }
        for (v in 0..180 step 20) { val o = olcer.measure("$v", yazi); drawText(o, topLeft = Offset(x(v) - o.size.width / 2, 68.dp.toPx())) }
        if (hiz != null) drawLine(StopKirmizi, Offset(x(hiz.coerceIn(0, 180)), 3.dp.toPx()), Offset(x(hiz.coerceIn(0, 180)), 62.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
    }
}

// --- Yolculuklar ---
@Composable
private fun Yolculuklar(p: Palet) {
    val c = LocalContext.current
    val h by Yol.hal.collectAsState()
    val simdi = System.currentTimeMillis()
    val gun = Yol.toplam(h.gecmis, h.simdiki, Yol.bas(simdi, false)); val ay = Yol.toplam(h.gecmis, h.simdiki, Yol.bas(simdi, true))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 32.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Row { Deger("Bugün", sayi(gun.km), "km", p, Modifier.weight(1f), 60); Deger("Bu ay", if (ay.km < 100) sayi(ay.km) else sayi(ay.km, 0), "km", p, Modifier.weight(1f), 60) }
                Spacer(Modifier.height(14.dp))
                Yz("Bugün ${sureYazisi(gun.hareketSn)} yolda, ${sureYazisi(gun.durmaSn)} beklemede.", 24, p.soluk, satir = 2)
            }
            YediGun(h, simdi, p, Modifier.width(400.dp))
        }
        Spacer(Modifier.height(24.dp))
        Yatay(p)
        val liste = (h.gecmis + listOfNotNull(h.simdiki.takeIf { it.metre > 200 })).asReversed().take(40)
        if (liste.isEmpty()) Yz("İlk sürüşten sonra yolculukların burada sıralanır. Konum saklanmaz, yalnızca mesafe ve süre tutulur.", 26, p.soluk, satir = 3, m = Modifier.padding(vertical = 24.dp))
        val bicim = remember { SimpleDateFormat("d MMMM, HH:mm", Locale("tr")) }
        liste.forEach { y ->
            Row(Modifier.fillMaxWidth().height(84.dp), verticalAlignment = Alignment.CenterVertically) {
                Yz(bicim.format(Date(y.basMs)), 28, p.yazi, FontWeight.Medium, Modifier.weight(1.5f))
                Yz("${sayi(y.km)} km", 28, p.yazi, m = Modifier.weight(1f)); Yz(sureYazisi(y.hareketSn + y.durmaSn), 26, p.soluk, m = Modifier.weight(1f)); Yz("ort. ${Math.round(y.ortalama)}", 26, p.soluk, m = Modifier.weight(.7f), hiza = TextAlign.End)
            }
            Yatay(p)
        }
        Spacer(Modifier.height(16.dp))
        var acik by remember { mutableStateOf(Yol.acik(c)) }
        Anahtar("Yolculuk kaydı", "Hız ve mesafe GPS'ten ölçülür. Veriler ekranda kalır.", acik, p) { acik = !acik; Yol.ayarla(c, acik) }
    }
}

@Composable
private fun YediGun(h: Yol.Hal, simdi: Long, p: Palet, m: Modifier) {
    val bugun = Yol.bas(simdi, false)
    val gunler = (6 downTo 0).map { n -> Calendar.getInstance().run { timeInMillis = bugun; add(Calendar.DAY_OF_YEAR, -n); timeInMillis } }
    val km = gunler.mapIndexed { n, b -> (h.gecmis + h.simdiki).filter { it.metre > 0 && it.sonMs >= b && (n == 6 || it.sonMs < gunler[n + 1]) }.sumOf { it.km } }
    val en = maxOf(1.0, km.max())
    val ad = remember(bugun) { val f = SimpleDateFormat("EEE", Locale("tr")); gunler.map { f.format(Date(it)) } }
    Row(m.height(150.dp).semantics { contentDescription = "Son yedi gün kilometre" }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        km.forEachIndexed { n, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                if (v >= .5) Yz("${Math.round(v)}", 24, if (n == 6) p.yazi else p.soluk, hiza = TextAlign.Center)
                Canvas(Modifier.width(22.dp).height((70 * v / en).coerceAtLeast(2.0).dp)) { drawRoundRect(if (n == 6) p.yazi else p.soluk.copy(alpha = .6f), size = Size(size.width, size.height), cornerRadius = CornerRadius(4.dp.toPx())) }
                Spacer(Modifier.height(6.dp)); Yz(ad[n], 24, if (n == 6) p.yazi else p.soluk, if (n == 6) FontWeight.SemiBold else FontWeight.Normal, harf = -.5f)
            }
        }
    }
}

// --- Sayi girisi: dolum, kilometre ve bakim formlari ayni kalibi kullanir ---
internal class Alan(val ad: String, val birim: String, val ondalik: Boolean = false, val ilk: String = "")

internal fun sayiOku(s: String): Double? = s.replace(',', '.').toDoubleOrNull()

@Composable
internal fun SayiFormu(baslik: String, alanlar: List<Alan>, p: Palet, kaydetAdi: String, hazir: (List<Double?>) -> Boolean, vazgec: () -> Unit, ust: @Composable () -> Unit = {}, kaydet: (List<Double?>) -> Unit) {
    val deger = remember { mutableStateListOf(*alanlar.map { it.ilk }.toTypedArray()) }
    var secili by remember { mutableIntStateOf(0) }
    var yeni by remember { mutableStateOf(true) }
    Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 32.dp, top = 28.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Yz(baslik, 40, p.yazi, FontWeight.Medium, baslik = true, harf = -.5f)
            Spacer(Modifier.height(12.dp)); ust()
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                alanlar.forEachIndexed { n, a ->
                    Row(Modifier.fillMaxWidth().height(80.dp).background(if (n == secili) p.secili else p.zemin).clickable(role = Role.Button) { secili = n; yeni = true }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Yz(a.ad, 26, p.yazi, m = Modifier.weight(1f)); Yz(deger[n].ifEmpty { "–" }, 36, p.yazi, FontWeight.Medium, baslik = true); Spacer(Modifier.width(10.dp)); Yz(a.birim, 24, p.soluk, m = Modifier.width(52.dp))
                    }
                    Yatay(p)
                }
            }
            Spacer(Modifier.height(16.dp))
            val d = deger.map { sayiOku(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { YzDugme(kaydetAdi, p, Modifier.weight(1f), dolu = true, acik = hazir(d)) { kaydet(d) }; YzDugme("Vazgeç", p, tikla = vazgec) }
        }
        TusTakimi(p, Modifier.width(360.dp).fillMaxHeight(), listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", ",", "0", "⌫")) { t ->
            val a = alanlar[secili]; val s = if (yeni && t != "⌫") "" else deger[secili]
            yeni = false
            deger[secili] = when { t == "⌫" -> s.dropLast(1); t == "," -> if (!a.ondalik || ',' in s) s else s.ifEmpty { "0" } + ","; s.length >= 8 -> s; else -> if (s == "0") t else s + t }
        }
    }
}

@Composable
internal fun TusTakimi(p: Palet, m: Modifier, tuslar: List<String>, bas: (String) -> Unit) = Column(m) {
    tuslar.chunked(3).forEachIndexed { n, sira ->
        if (n > 0) Yatay(p)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            sira.forEachIndexed { k, t ->
                if (k > 0) Dikey(p)
                Box(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { bas(t) }.semantics { contentDescription = if (t == "⌫") "Sil" else t }, contentAlignment = Alignment.Center) { if (t == "⌫") Im(R.drawable.y_sil, p.yazi, 40) else Yz(t, 44, p.yazi, FontWeight.Medium, baslik = true) }
            }
        }
    }
}

@Composable
private fun SayacFormu(p: Palet, vazgec: () -> Unit) {
    val c = LocalContext.current
    SayiFormu("Gösterge kilometresi", listOf(Alan("Panelde yazan", "km")), p, "Kaydet", { (it[0] ?: 0.0) >= 1 }, vazgec) { Yol.sayacAyarla(c, it[0]!!); vazgec() }
}

// --- Yakit ve LPG ---
@Composable
private fun YakitBolumu(p: Palet) {
    val c = LocalContext.current
    remember { Yakit.yukle(c); 0 }
    val y by Yakit.hal.collectAsState()
    val h by Yol.hal.collectAsState()
    var form by remember { mutableStateOf("") }
    var tur by remember { mutableStateOf(Obd.tur(c)) }
    when (form) {
        "dolum" -> {
            var tam by remember { mutableStateOf(true) }
            return SayiFormu("Dolum ekle", listOf(Alan("Litre", "L", true), Alan("Tutar", "TL", true), Alan("Kilometre", "km", ilk = if (h.sayacKm >= 1) "${h.sayacKm.toLong()}" else "")), p, "Kaydet", { (it[0] ?: 0.0) > 0 && (it[2] ?: 0.0) > 0 }, { form = "" }, ust = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { YakitTuru.entries.forEach { t -> Secim(t.ad, t == tur, p) { tur = t } }; Secim(if (tam) "Depo tam doldu" else "Depo tam dolmadı", tam, p) { tam = !tam } }
                Spacer(Modifier.height(10.dp))
            }) { d -> Yakit.ekle(c, Dolum(System.currentTimeMillis(), tur, d[0]!!, d[1] ?: 0.0, d[2]!!, tam)); Yol.sayacAyarla(c, d[2]!!); form = "" }
        }
        "depo" -> return SayiFormu("LPG tankı kaç litre alıyor?", listOf(Alan("Boşken dolan", "L", true, y.lpgDepo?.let { sayi(it) }.orEmpty())), p, "Kaydet", { (it[0] ?: 0.0) in 5.0..120.0 }, { form = "" }) { Yakit.depoAyarla(c, it[0]!!); form = "" }
        "km" -> return SayacFormu(p) { form = "" }
    }
    val o = YakitHesabi.ozet(y.dolumlar, tur, h.sayacKm, if (tur == YakitTuru.LPG) y.lpgDepo else 50.0)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 28.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            YakitTuru.entries.forEach { t -> Secim(t.ad, t == tur, p) { tur = t } }
            Spacer(Modifier.weight(1f))
            YzDugme("Dolum ekle", p, dolu = true, yuk = 80) { form = "dolum" }
        }
        Spacer(Modifier.height(24.dp))
        val deger = listOfNotNull(o.lt100?.let { Triple("Tüketim", sayi(it), "L/100 km") }, o.kmBasi?.let { Triple("Kilometre başına", sayi(it, 2), "TL") }, o.menzil?.let { Triple("Tahmini menzil", "${Math.round(it)}", "km") }, o.sonTamdanBeri?.let { Triple("Son dolumdan beri", sayi(it, 0), "km") }).take(3)
        if (deger.isNotEmpty()) Row(Modifier.fillMaxWidth()) { deger.forEach { (a, b, k) -> Deger(a, b, k, p, Modifier.weight(1f), 56) } }
        if (o.lt100 == null) Yz("Tüketim, depoyu iki kez tam doldurduğunda hesaplanır. Her dolumda litreyi ve göstergedeki kilometreyi gir.", 26, p.soluk, satir = 3)
        // Iki yakitin da gercek verisi varsa karsilastirilir; fiyat varsayilmaz.
        val lpg = YakitHesabi.ozet(y.dolumlar, YakitTuru.LPG, h.sayacKm, null).kmBasi; val benzin = YakitHesabi.ozet(y.dolumlar, YakitTuru.BENZIN, h.sayacKm, null).kmBasi
        if (lpg != null && benzin != null && benzin > lpg) { Spacer(Modifier.height(12.dp)); Yz("LPG, senin dolumlarına göre 100 kilometrede ${sayi((benzin - lpg) * 100, 0)} TL kazandırıyor.", 26, p.yazi, FontWeight.Medium, satir = 2) }
        Spacer(Modifier.height(22.dp)); Yatay(p)
        BilgiSatiri("Gösterge kilometresi", if (Yol.sayacGirildi(c)) "${sayi(h.sayacKm, 0)} km" else "Girilmedi", p) { form = "km" }
        if (tur == YakitTuru.LPG) BilgiSatiri("LPG tankı", y.lpgDepo?.let { "${sayi(it, 0)} L" } ?: "Girilmedi", p) { form = "depo" }
        val bicim = remember { SimpleDateFormat("d MMMM yyyy", Locale("tr")) }
        y.dolumlar.filter { it.tur == tur }.asReversed().take(30).forEach { d ->
            var sil by remember(d) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().height(84.dp).clickable(role = Role.Button) { sil = !sil }, verticalAlignment = Alignment.CenterVertically) {
                Yz(bicim.format(Date(d.ms)), 26, p.yazi, FontWeight.Medium, Modifier.weight(1.2f)); Yz("${sayi(d.litre)} L", 26, p.yazi, m = Modifier.weight(.7f)); Yz(if (d.tutar > 0) "${sayi(d.tutar, 0)} TL" else "", 26, p.soluk, m = Modifier.weight(.8f))
                if (sil) YzDugme("Sil", p, yuk = 76) { Yakit.sil(c, d) } else Yz("${sayi(d.km, 0)} km${if (d.tam) "" else ", eksik"}", 24, p.soluk, m = Modifier.weight(1.1f), hiza = TextAlign.End)
            }
            Yatay(p)
        }
    }
}

@Composable
private fun BilgiSatiri(ad: String, deger: String, p: Palet, tikla: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(80.dp).clickable(role = Role.Button, onClick = tikla), verticalAlignment = Alignment.CenterVertically) { Yz(ad, 28, p.yazi, m = Modifier.weight(1f)); Yz(deger, 28, p.soluk); Spacer(Modifier.width(12.dp)); Im(R.drawable.y_kalem, p.soluk, 26) }
    Yatay(p)
}

@Composable
internal fun Secim(ad: String, secili: Boolean, p: Palet, tikla: () -> Unit) = Box(Modifier.height(76.dp).clip(RoundedCornerShape(20.dp)).background(if (secili) p.ana else p.secili).clickable(role = Role.Button, onClick = tikla).padding(horizontal = 26.dp), contentAlignment = Alignment.Center) { Yz(ad, 26, if (secili) p.anaYazi else p.yazi, FontWeight.Medium) }

// --- Motor (OBD) ---
@Composable
private fun MotorBolumu(p: Palet) {
    val c = LocalContext.current
    val o by Obd.hal.collectAsState()
    var tur by remember { mutableStateOf(Obd.tur(c)) }
    DisposableEffect(Unit) { Obd.gorunur = true; onDispose { Obd.gorunur = false } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 32.dp)) {
        if (o.durum != Obd.Durum.BAGLI) {
            Baslik("Motor verileri", p, o.hata ?: "Devir, hararet, akü ve tüketim için OBD cihazı gerekir.")
            Spacer(Modifier.height(24.dp))
            YzDugme(if (o.durum == Obd.Durum.BAGLANIYOR) "Aranıyor" else "OBD cihazına bağlan", p, dolu = true, acik = o.durum == Obd.Durum.YOK) { Obd.bagla(c) }
            Spacer(Modifier.height(28.dp)); Yatay(p); Spacer(Modifier.height(22.dp))
            Yz("Hangi cihaz?", 30, p.yazi, FontWeight.Medium); Spacer(Modifier.height(8.dp))
            Yz("USB kablolu ELM327 al. Ekranın USB girişine takılır, CarPlay'i etkilemez. Wi-Fi'lı olanı alma, CarPlay ile aynı anda çalışmaz.", 26, p.soluk, satir = 4)
            Spacer(Modifier.height(18.dp)); Yz("Takmadan da hız, mesafe, yolculuk ve yakıt hesabın çalışır.", 26, p.soluk, satir = 2)
            return@Column
        }
        val v = o.veri
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Baslik("Motor", p, m = Modifier.weight(1f)); YakitTuru.entries.forEach { t -> Secim(t.ad, t == tur, p) { tur = t; Obd.turAyarla(c, t) } } }
        Spacer(Modifier.height(24.dp))
        listOfNotNull(
            v.devir?.let { Triple("Devir", sayi(it.toDouble(), 0), "d/dk") }, v.hararet?.let { Triple("Motor sıcaklığı", "$it°", null) }, v.aku?.let { Triple("Akü", sayi(it), "V") },
            v.maf?.let { Triple("Anlık tüketim", sayi(ElmCozucu.litreSaat(it, tur)), "L/sa") }, o.litre.takeIf { it > .05 }?.let { Triple("Harcanan yakıt", sayi(it, 2), "L") }, v.yuk?.let { Triple("Motor yükü", "%$it", null) },
            v.havaSicakligi?.let { Triple("Emilen hava", "$it°", null) }, v.depo?.let { Triple("Benzin deposu", "%$it", null) },
        ).chunked(3).forEach { s -> Row(Modifier.fillMaxWidth().padding(bottom = 22.dp)) { s.forEach { (a, b, k) -> Deger(a, b, k, p, Modifier.weight(1f), 52) }; repeat(3 - s.size) { Spacer(Modifier.weight(1f)) } } }
        if (v.uzunDuzeltme != null) {
            val t = v.uzunDuzeltme + (v.kisaDuzeltme ?: 0.0)
            Yatay(p); Spacer(Modifier.height(18.dp))
            Yz("Karışım düzeltmesi %${sayi(t)}", 30, p.yazi, FontWeight.Medium); Spacer(Modifier.height(4.dp))
            Yz(if (kotlin.math.abs(t) <= 10) "Motor bilgisayarı karışımı küçük düzeltmeyle tutturuyor." else "Düzeltme yüksek. LPG'deyken sürekli böyleyse LPG ayarını kontrol ettir.", 24, p.soluk, satir = 2)
            Spacer(Modifier.height(18.dp))
        }
        Yatay(p); Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 24.dp)) { Yz("Arıza kodları", 30, p.yazi, FontWeight.Medium); Yz(o.arizalar?.let { if (it.isEmpty()) "Kayıtlı arıza yok." else it.joinToString(", ") } ?: "Yalnızca okunur, silinmez.", 26, p.soluk, satir = 3) }
            YzDugme(if (o.arizaOkunuyor) "Okunuyor" else "Oku", p, acik = !o.arizaOkunuyor) { Obd.arizaOku() }
        }
        Spacer(Modifier.height(20.dp)); Yatay(p); Spacer(Modifier.height(20.dp)); YzDugme("Bağlantıyı kes", p) { Obd.kes(c) }
    }
}

// --- Bakim ---
@Composable
private fun BakimBolumu(p: Palet) {
    val c: Context = LocalContext.current
    remember { Servis.yukle(c); 0 }
    val l by Servis.hal.collectAsState()
    val h by Yol.hal.collectAsState()
    var form by remember { mutableStateOf<BakimTuru?>(null) }
    var km by remember { mutableStateOf(false) }
    val simdi = System.currentTimeMillis()
    if (km) return SayacFormu(p) { km = false }
    form?.let { t ->
        val b = l.first { it.tur == t }
        val alan = buildList { add(Alan("Kaç ay önce yapıldı", "ay", ilk = "0")); add(Alan("Kaç ayda bir", "ay", ilk = "${b.aralikAy}")); if (t.aralikKm != null) { add(Alan("Yapıldığı kilometre", "km", ilk = "${(b.sonKm ?: h.sayacKm).toLong()}")); add(Alan("Kaç km'de bir", "km", ilk = "${b.aralikKm}")) } }
        return SayiFormu(t.ad, alan, p, "Kaydet", { d -> d[0] != null && (d[1] ?: 0.0) >= 1 }, { form = null }) { d ->
            val z = Calendar.getInstance().run { add(Calendar.MONTH, -d[0]!!.toInt().coerceAtMost(120)); timeInMillis }
            Servis.aralik(c, t, d.getOrNull(3)?.toInt()?.takeIf { it > 0 }, d[1]!!.toInt().coerceIn(1, 120)); Servis.yapildi(c, t, z, d.getOrNull(2) ?: h.sayacKm); form = null
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 32.dp)) {
        Baslik("Bakım", p, "Aralıkları servis kitapçığına göre değiştirebilirsin.")
        Spacer(Modifier.height(22.dp)); Yatay(p)
        BilgiSatiri("Gösterge kilometresi", if (Yol.sayacGirildi(c)) "${sayi(h.sayacKm, 0)} km" else "Girilmedi", p) { km = true }
        l.forEach { b ->
            val gun = b.kalanGun(simdi); val k = b.kalanKm(h.sayacKm)?.takeIf { Yol.sayacGirildi(c) }
            val s = when {
                gun == null -> "Son tarihi gir, zamanı gelince haber verilsin."
                gun < 0 || (k ?: 1.0) < 0 -> "Zamanı geçti."
                else -> "Kalan: " + listOfNotNull(k?.let { "${sayi(it, 0)} km" }, if (gun > 60) "${gun / 30} ay" else "$gun gün").joinToString(" ya da ")
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 104.dp).clickable(role = Role.Button) { form = b.tur }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 20.dp)) { Yz(b.tur.ad, 30, p.yazi, FontWeight.Medium); Spacer(Modifier.height(4.dp)); Yz(s, 24, if (b.yaklasti(h.sayacKm, simdi)) uyariRengi(p) else p.soluk, satir = 2) }
                Im(R.drawable.y_kalem, p.soluk, 28)
            }
            Yatay(p)
        }
    }
}
