package com.corollapro.tani

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Bolum(val ad: String) { GORUNUM("Görünüm"), BAGLANTI("Bağlantı"), TELEFON("Telefonlar"), IZINLER("İzinler"), GUNCELLEME("Güncelleme") }

@Composable
internal fun AyarlarSayfasi(d: Durum.Ekran, p: Palet, gunduz: Boolean, tema: Tema, bolum: Bolum, surum: Int, i: Islem) = Row(Modifier.fillMaxSize().background(p.zemin)) {
    Column(Modifier.width(300.dp).fillMaxHeight().padding(top = 16.dp)) {
        Bolum.entries.forEach { b ->
            Box(Modifier.fillMaxWidth().weight(1f).background(if (b == bolum) p.secili else p.zemin).clickable(role = Role.Button) { i.bolum(b) }.padding(horizontal = 40.dp), contentAlignment = Alignment.CenterStart) { Yz(b.ad, 28, p.yazi, if (b == bolum) FontWeight.SemiBold else FontWeight.Normal) }
        }
        Row(Modifier.fillMaxWidth().weight(1f).clickable(role = Role.Button, onClick = i.ekranAyarlari).padding(horizontal = 40.dp), verticalAlignment = Alignment.CenterVertically) { Yz("Ekran ayarları", 28, p.yazi); Spacer(Modifier.width(10.dp)); Im(R.drawable.y_disari, p.soluk, 24) }
    }
    Dikey(p)
    key(bolum) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 32.dp)) {
            when (bolum) {
                Bolum.GORUNUM -> Gorunum(p, gunduz, tema, i)
                Bolum.BAGLANTI -> Baglanti(d, p, i)
                Bolum.TELEFON -> Telefonlar(d, p, i)
                Bolum.IZINLER -> IzinListesi(p, surum, i)
                Bolum.GUNCELLEME -> Guncel(d, p, i)
            }
        }
    }
}

@Composable
private fun Gorunum(p: Palet, gunduz: Boolean, secili: Tema, i: Islem) {
    Baslik("Ana ekranını seç", p)
    Spacer(Modifier.height(22.dp))
    val c = LocalContext.current
    Tema.entries.chunked(3).forEachIndexed { n, sira ->
        if (n == 1) { Spacer(Modifier.height(18.dp)); Yz("Önceki tasarımlar", 24, p.soluk); Spacer(Modifier.height(12.dp)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            sira.forEach { t ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { i.tema(t) }.semantics { contentDescription = t.ad }) {
                    Image(
                        painterResource(if (gunduz) t.gunduzSahne else t.geceSahne), null,
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).border(if (t == secili) 4.dp else 1.dp, if (t == secili) p.yazi else p.cizgi, RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop,
                    )
                    Row(Modifier.height(52.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) { Yz(t.ad, 26, p.yazi, if (t == secili) FontWeight.SemiBold else FontWeight.Normal); if (t == secili) { Spacer(Modifier.width(10.dp)); Im(R.drawable.y_tamam, p.yazi, 26) } }
                }
            }
        }
    }
    GorunumEk(p, c)
}

/** Direksiyondaki ileri ve geri tuslari ekrandan ekrana farkli kod yolladigi icin bir kez tanitilabilir. */
@Composable
private fun DireksiyonTuslari(p: Palet, c: Context) {
    val t by Radyo.tanitma.collectAsState()
    DisposableEffect(Unit) { onDispose { Radyo.tanitma.value = 0 } }
    Row(Modifier.fillMaxWidth().heightIn(min = 108.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 24.dp)) {
            Yz("Direksiyon tuşları", 30, p.yazi, FontWeight.Medium); Spacer(Modifier.height(4.dp))
            Yz(when (t) { 1 -> "Direksiyondaki ileri tuşuna bas."; 2 -> "Şimdi geri tuşuna bas."; 3 -> "Kaydedildi. Radyoda kanal değiştirir."; -1 -> "Tuş algılanmadı. Radyo çalarken yeniden dene."; else -> "Radyoda kanal değiştirmezse buradan tanıt." }, 24, if (t in 1..2) p.yazi else p.soluk, satir = 2)
        }
        YzDugme(if (t in 1..2) "Bekleniyor" else "Tanıt", p, acik = t !in 1..2) { if (!Radyo.hal.value.acik) Radyo.ac(c); Radyo.tuslariTanit(c) }
    }
}

@Composable
private fun GorunumEk(p: Palet, c: Context) {
    Spacer(Modifier.height(20.dp)); Yatay(p)
    val t = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
    var acilis by remember { mutableStateOf(t.getBoolean("acilis", true)) }
    Anahtar("Açılış ekranı", "Kontakta aracının farları yanarak açılır. CarPlay'i bekletmez.", acilis, p) { acilis = !acilis; t.edit().putBoolean("acilis", acilis).apply() }
    val logo = remember { android.content.Intent().setClassName(YansitmaYardimci.ARAC_AYARLARI, "com.dofun.carsetting.activity.LogoActivity").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
    if (remember { c.packageManager.resolveActivity(logo, 0)?.activityInfo?.exported == true }) {
        Yatay(p)
        Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 24.dp)) { Yz("Cihazın açılış logosu", 30, p.yazi, FontWeight.Medium); Spacer(Modifier.height(4.dp)); Yz("Ekran tamamen kapanıp açıldığında görünen logo. Üreticinin sayfasında seçilir.", 24, p.soluk, satir = 2) }
            YzDugme("Seç", p) { runCatching { c.startActivity(logo) } }
        }
    }
    var gizli by remember { mutableIntStateOf(UygTercih.gizli(c).size) }
    if (gizli > 0) { Yatay(p); Spacer(Modifier.height(20.dp)); YzDugme("Gizlenen $gizli uygulamayı geri getir", p) { UygTercih.hepsiniGoster(c); gizli = 0 } }
}

@Composable
private fun Baglanti(d: Durum.Ekran, p: Palet, i: Islem) {
    val c = LocalContext.current
    val s = d.sonSurus
    val son = d.kontaklar.takeLast(10)
    Baslik(if (d.bagli) "Bu sürüş" else "Son sürüş", p, s?.let { "CarPlay ${it.dakika} dakika açık kaldı." } ?: "CarPlay ile ilk sürüşten sonra burada sonuç görünür.")
    if (s != null) {
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth()) {
            val l = buildList {
                s.sesMs?.let { add("Ses gecikmesi" to String.format(Locale("tr"), "%.1f sn", it / 1000.0)) }
                add("Geç gelen görüntü" to "${s.gecKare} kez")
                s.agOrtMs?.let { add("Wi-Fi gecikmesi" to "$it ms") } ?: s.takilma?.let { add("Ses takılması" to if (it == 0) "Yok" else "%$it") }
            }
            l.forEach { (a, b) -> Column(Modifier.weight(1f)) { Yz(a, 24, p.soluk); Spacer(Modifier.height(4.dp)); Yz(b, 56, p.yazi, FontWeight.Light, baslik = true, harf = -1.5f, yukseklik = 1.1f) } }
        }
    }
    if (son.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        val sure = d.kontaklar.lastOrNull()?.carplaySn?.takeIf { it < 600 }?.let { " Bu kontakta ${Math.round(it)} saniyede bağlandı." }.orEmpty()
        Yz("Son ${son.size} kontağın ${son.count { it.carplaySn != null }} tanesinde CarPlay bağlandı.$sure", 24, p.soluk, satir = 2)
    }
    Spacer(Modifier.height(24.dp))
    Yatay(p)
    Secenek("CarPlay'e öncelik ver", "Açıkken uygulama arka planda en az işi yapar.", p, Oncelik.acik(c)) { Oncelik.ayarla(c, it) }
    Secenek("Geri viteste müzik sürsün", "Ses, park sensörü duyulacak kadar kısılır.", p, Ses.acik(c)) { Ses.ayarla(c, it) }
    Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Yz("Ses yine kesilirse Ekran ayarları'nı açıp bütün sekmeleri bir kez gez, sonra kaydı gönder.", 24, p.soluk, satir = 3, m = Modifier.weight(1f).padding(end = 24.dp))
        YzDugme("Ekran ayarları", p, tikla = i.ekranAyarlari)
    }
    Yatay(p)
    DireksiyonTuslari(p, c)
    Yatay(p)
    Secenek("Bağlanırken sade ekran", "ZLink'in bağlantı sayfası yerine aracın görünür.", p, Perde.acik(c)) { Perde.ayarla(c, it) }
    Secenek("Kontakta Wi-Fi'ı kapat", "Açık kalan Wi-Fi CarPlay'in bağlanmasını engeller.", p, Bekci.wifiKapatAcik(c)) { Bekci.wifiKapatAyarla(c, it) }
    Secenek("Hata pencerelerini gizle", "Ekranın \"durduruldu\" uyarıları çıkmaz.", p, Bekci.pencereGizleAcik(c), son = true) { Bekci.pencereGizleAyarla(c, it) }
}

@Composable
private fun Secenek(ad: String, aciklama: String, p: Palet, ilk: Boolean, son: Boolean = false, yaz: (Boolean) -> Unit) {
    var acik by remember { mutableStateOf(ilk) }
    Anahtar(ad, aciklama, acik, p) { acik = !acik; yaz(acik) }
    if (!son && ad != "Geri viteste müzik sürsün") Yatay(p)
}

@Composable
private fun Telefonlar(d: Durum.Ekran, p: Palet, i: Islem) {
    val c = LocalContext.current
    val l = remember(d.telefonSurum) { Gecis.telefonlar(c) }
    var hedef by remember(d.telefonSurum) { mutableStateOf(Gecis.hedef(l, Gecis.seciliTelefon(c))?.adres) }
    Baslik("CarPlay'e bağlanacak telefon", p, if (l.isEmpty()) "Eşli telefonlar ilk bağlantıdan sonra burada görünür." else "Seçtiğin telefon önce denenir, yanıt vermezse diğerine geçilir.")
    Spacer(Modifier.height(24.dp))
    Yatay(p)
    l.forEach { t ->
        Row(Modifier.fillMaxWidth().height(92.dp).clickable(role = Role.Button) { hedef = t.adres; i.telefon(t.adres) }, verticalAlignment = Alignment.CenterVertically) {
            Im(R.drawable.y_telefon, p.yazi); Spacer(Modifier.width(18.dp)); Yz(t.ad, 30, p.yazi, if (t.adres == hedef) FontWeight.SemiBold else FontWeight.Normal, Modifier.weight(1f)); if (t.adres == hedef) Im(R.drawable.y_tamam, p.yazi)
        }
        Yatay(p)
    }
    Spacer(Modifier.height(28.dp))
    YzDugme("Bluetooth sayfasını aç", p, tikla = i.bluetooth)
}

@Composable
private fun IzinListesi(p: Palet, surum: Int, i: Islem) {
    val c = LocalContext.current
    fun satirlar() = listOf(
        IzinBilgi("Ana ekran", "Kontakta kendiliğinden açılması için. Açılan listede Corolla Pro'yu seç.", Izinler.anaEkranMi(c)) { Izinler.anaEkranAc(c) },
        IzinBilgi("Bağlantı ekranı", "ZLink'in bağlantı sayfası yerine aracın görünsün.", Perde.izin(c)) { Izinler.ustteAc(c) },
        IzinBilgi("Arka planda çalışma", "Bağlantı takibi yarıda kesilmesin.", Izinler.pil(c)) { Izinler.pilAc(c) },
        IzinBilgi("Wi-Fi'ı açma", "İnternet düğmesi tek dokunuşla çalışsın.", android.provider.Settings.System.canWrite(c)) { Izinler.ayarYazmaAc(c) },
        IzinBilgi("Yardımcı dokunuş", "Yalnızca ZLink'in bağlantı seçimine ve Wi-Fi penceresine dokunur.", YansitmaYardimci.onayli(c)) { i.izinYardimci() },
    )
    val l = remember(surum) { satirlar() }
    Baslik("İzinler", p, if (l.all { it.tamam }) "Hepsi tamam, yapman gereken bir şey yok." else "${l.count { !it.tamam }} izin eksik.")
    Spacer(Modifier.height(22.dp))
    Yatay(p)
    l.forEach { IzinSatiri(p, it.ad, it.aciklama, it.tamam, it.ver); Yatay(p) }
}

private class IzinBilgi(val ad: String, val aciklama: String, val tamam: Boolean, val ver: () -> Unit)

@Composable
private fun Guncel(d: Durum.Ekran, p: Palet, i: Islem) {
    val c: Context = LocalContext.current
    val b by Bakim.hal.collectAsState()
    Baslik("Sürüm ${BuildConfig.VERSION_NAME}", p, b.mesaj ?: d.yeniSurum?.let { "Sürüm ${it.ad} hazır. ${it.notlar}" } ?: "Güncelleme ana ekranda da haber verilir.", Modifier.heightIn(min = 130.dp))
    Spacer(Modifier.height(20.dp))
    YzDugme(if (b.mesgul) "Bekle" else if (d.yeniSurum != null) "Yükle" else "Güncelle", p, Modifier.width(300.dp), dolu = true, acik = !b.mesgul) { Bakim.guncelle(c) }
    Spacer(Modifier.height(36.dp))
    Yatay(p)
    Spacer(Modifier.height(28.dp))
    Yz("Kayıtlar", 36, p.yazi, FontWeight.Medium, baslik = true)
    Spacer(Modifier.height(8.dp))
    val bagli = Bakim.bagli(c)
    val son = if (d.sonGonderim > 0) "Son gönderim " + SimpleDateFormat("d MMMM HH:mm", Locale("tr")).format(Date(d.sonGonderim)) + "." else "Henüz gönderilmedi."
    Yz(d.hata ?: if (!bagli) "Yalnızca senin gizli deponuna gider. Ekranda çıkan kodu iPhone'dan gireceksin." else if (d.bekleyen > 0) "$son ${d.bekleyen} dosya sırada." else son, 26, p.soluk, satir = 3)
    Spacer(Modifier.height(22.dp))
    val oto = remember { mutableStateOf(Gonderici.otomatik(c)) }
    if (bagli) YzDugme(if (d.gonderiliyor) "Gönderiliyor" else "Kayıtları gönder", p, Modifier.width(300.dp), acik = !d.gonderiliyor, tikla = i.gonder)
    else YzDugme("GitHub'a bağlan", p, Modifier.width(300.dp)) { Bakim.githubBaglan(c) }
    Spacer(Modifier.height(20.dp)); Yatay(p)
    Anahtar("Kendiliğinden gönder", "Kapalıyken yalnızca düğmeye bastığında gider.", oto.value, p) { oto.value = !oto.value; Gonderici.otomatikAyarla(c, oto.value) }
}
