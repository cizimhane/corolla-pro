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

internal val RedHat = FontFamily(Font(R.font.redhat_light, FontWeight.Light), Font(R.font.redhat_medium, FontWeight.Medium), Font(R.font.redhat_semibold, FontWeight.SemiBold))
private val Yazi = Color(0xFFF4F6F8)
private val Ikincil = Color(0xFFB4BEC7)

internal val LocalYazi = androidx.compose.runtime.staticCompositionLocalOf<FontFamily> { RedHat }

@Composable
internal fun Metin(s: String, boy: Int, renk: Color = Yazi, kalin: FontWeight = FontWeight.Medium, m: Modifier = Modifier, satir: Int = Int.MAX_VALUE, hiza: TextAlign = TextAlign.Start) =
    Text(s, m, style = TextStyle(color = renk, fontSize = boy.sp, lineHeight = (boy * 1.3f).sp, fontFamily = LocalYazi.current, fontWeight = kalin, textAlign = hiza), maxLines = satir, overflow = TextOverflow.Ellipsis)

@Composable
private fun Dugme(s: String, m: Modifier = Modifier, ana: Boolean = false, acik: Boolean = true, tikla: () -> Unit) = Box(
    m.heightIn(min = 76.dp).clip(RoundedCornerShape(20.dp)).background(if (ana) Yazi.copy(alpha = if (acik) 1f else .45f) else Color(0x24FFFFFF))
        .clickable(enabled = acik, role = Role.Button, onClick = tikla).padding(horizontal = 24.dp),
    contentAlignment = Alignment.Center,
) { Metin(s, 24, if (ana) Color(0xFF0E1216) else Yazi, if (ana) FontWeight.SemiBold else FontWeight.Medium, satir = 1) }

@Composable
internal fun KodEkrani(k: GitHub.Kod, kapat: () -> Unit) = Box(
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
