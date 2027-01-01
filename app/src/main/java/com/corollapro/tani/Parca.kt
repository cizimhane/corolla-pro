package com.corollapro.tani

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Yeni ekranlarin ortak renkleri: duz zemin, tek vurgu (dolu CarPlay dugmesi), ince cizgiler. */
internal class Palet(val zemin: Color, val yazi: Color, val soluk: Color, val cizgi: Color, val ana: Color, val anaYazi: Color, val anaSoluk: Color, val cubuk: Color, val secili: Color)

internal val Gece = Palet(Color(0xFF12161A), Color(0xFFF2F5F7), Color(0xFFAAB5BF), Color(0x26FFFFFF), Color(0xFFF2F5F7), Color(0xFF12161A), Color(0xFF47525C), Color(0xFF0C0F12), Color(0x1AFFFFFF))
internal val Gunduz = Palet(Color(0xFFE9ECEE), Color(0xFF14181C), Color(0xFF4A555F), Color(0x2E14181C), Color(0xFF14181C), Color(0xFFFFFFFF), Color(0xFFC3CCD4), Color(0xFFF6F8F9), Color(0x1414181C))
internal val StopKirmizi = Color(0xFFFF5A4D)
/** Yazida kullanilan uyari rengi; acik zeminde de okunur. */
internal fun uyariRengi(p: Palet) = if (p === Gunduz) Color(0xFFB3261E) else Color(0xFFFF7A6E)

/** Satir yuksekligi tasarimdaki gibi aynen uygulanir; yoksa buyuk saat altindaki yaziyi asagi iter. */
private val SatirBoyu = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Kucuk boylarda okunurlugu daha iyi olan kardes yazi tipi. */
internal val RedHatText = FontFamily(Font(R.font.redhattext_duz, FontWeight.Normal), Font(R.font.redhattext_orta, FontWeight.Medium), Font(R.font.redhattext_kalin, FontWeight.SemiBold))

@Composable
internal fun Yz(
    s: String, boy: Int, renk: Color, kalin: FontWeight = FontWeight.Normal, m: Modifier = Modifier, baslik: Boolean = false,
    satir: Int = 1, hiza: TextAlign = TextAlign.Start, harf: Float = 0f, yukseklik: Float = 1.25f,
) = androidx.compose.material3.Text(
    s, m, maxLines = satir, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color = renk, fontSize = boy.sp, lineHeight = (boy * yukseklik).sp, letterSpacing = harf.sp, fontFamily = if (baslik) RedHat else RedHatText, fontWeight = kalin, textAlign = hiza, lineHeightStyle = SatirBoyu),
)

@Composable
internal fun Im(r: Int, renk: Color, boy: Int = 34, m: Modifier = Modifier) = Image(painterResource(r), null, m.size(boy.dp), colorFilter = ColorFilter.tint(renk))

@Composable
internal fun Yatay(p: Palet, m: Modifier = Modifier) = Box(m.fillMaxWidth().height(1.dp).background(p.cizgi))

@Composable
internal fun Dikey(p: Palet) = Box(Modifier.width(1.dp).fillMaxHeight().background(p.cizgi))

/** Simgeli, adi yalnizca ekran okuyucuya soylenen dugme. */
@Composable
internal fun ImDugme(r: Int, ad: String, renk: Color, en: Int = 104, yuk: Int = 96, boy: Int = 40, tikla: () -> Unit) = Box(
    Modifier.size(en.dp, yuk.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = tikla).semantics { contentDescription = ad }, contentAlignment = Alignment.Center,
) { Im(r, renk, boy) }

/** Yazili dugme; dolu olan sayfanin tek ana isidir. */
@Composable
internal fun YzDugme(s: String, p: Palet, m: Modifier = Modifier, dolu: Boolean = false, acik: Boolean = true, yuk: Int = 88, tikla: () -> Unit) = Box(
    m.height(yuk.dp).clip(RoundedCornerShape(20.dp)).background(if (dolu) p.ana.copy(alpha = if (acik) 1f else .45f) else p.secili).clickable(enabled = acik, role = Role.Button, onClick = tikla).padding(horizontal = 30.dp),
    contentAlignment = Alignment.Center,
) { Yz(s, 28, if (dolu) p.anaYazi else p.yazi, if (dolu) FontWeight.SemiBold else FontWeight.Medium) }

@Composable
internal fun Anahtar(ad: String, aciklama: String?, acik: Boolean, p: Palet, degis: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 108.dp).clickable(role = Role.Switch, onClick = degis).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 32.dp)) { Yz(ad, 30, p.yazi, FontWeight.Medium); if (aciklama != null) { Spacer(Modifier.height(4.dp)); Yz(aciklama, 24, p.soluk, satir = 2) } }
    Box(Modifier.size(92.dp, 52.dp).clip(RoundedCornerShape(26.dp)).background(if (acik) p.ana else p.cizgi).padding(6.dp), contentAlignment = if (acik) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(if (acik) p.anaYazi else p.yazi))
    }
}

/** Kisa uyari; her ana ekranda aracin ve dugmelerin bos biraktigi yere konur. */
@Composable
internal fun UyariSeridi(s: String, dugme: String?, m: Modifier, tikla: () -> Unit) = Row(
    m.heightIn(min = 88.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF3A2E16)).padding(start = 24.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Yz(s, 24, Color(0xFFFFE2A8), FontWeight.Medium, Modifier.weight(1f).padding(end = 18.dp), satir = 3)
    if (dugme != null) Box(Modifier.height(76.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFE2A8)).clickable(role = Role.Button, onClick = tikla).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { Yz(dugme, 24, Color(0xFF2B1F06), FontWeight.SemiBold) }
}
