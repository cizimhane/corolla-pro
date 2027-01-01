package com.corollapro.tani

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

internal class Uyg(val paket: String, val ad: String, val simge: ImageBitmap)

/** Gizlenen ve basa alinan uygulamalar. */
internal object UygTercih {
    private fun p(c: Context) = c.getSharedPreferences("uygulamalar", Context.MODE_PRIVATE)
    fun gizli(c: Context): Set<String> = p(c).getStringSet("gizli", emptySet()).orEmpty()
    fun bas(c: Context): List<String> = p(c).getString("bas", "").orEmpty().split(',').filter { it.isNotEmpty() }
    fun gizle(c: Context, paket: String) = p(c).edit().putStringSet("gizli", gizli(c) + paket).apply()
    fun hepsiniGoster(c: Context) = p(c).edit().remove("gizli").apply()
    fun basaAl(c: Context, paket: String) = p(c).edit().putString("bas", (if (paket in bas(c)) bas(c) - paket else listOf(paket) + bas(c)).joinToString(",")).apply()
}

/** Kenarlari yumusak akan kare; butun simgeler ayni bicimde durur. */
private val Kare = GenericShape { b, _ ->
    val n = 5.0; val rx = b.width / 2.0; val ry = b.height / 2.0
    for (k in 0..120) {
        val a = k / 120.0 * 2 * Math.PI; val c = cos(a); val s = sin(a)
        val x = (rx + rx * sign(c) * abs(c).pow(2 / n)).toFloat(); val y = (ry + ry * sign(s) * abs(s).pow(2 / n)).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private const val SUTUN = 7
private const val SATIR = 3

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Cekmece(p: Palet, ac: (String) -> Unit, bilgi: (String) -> Unit) {
    val c = LocalContext.current
    var tazele by remember { mutableIntStateOf(0) }
    var secili by remember { mutableStateOf<Uyg?>(null) }
    val hepsi by produceState<List<Uyg>>(emptyList()) { value = withContext(Dispatchers.IO) { uygulamalar(c) } }
    val liste = remember(hepsi, tazele) { val g = UygTercih.gizli(c); val b = UygTercih.bas(c); hepsi.filter { it.paket !in g }.sortedBy { val k = b.indexOf(it.paket); if (k < 0) b.size else k } }
    val sayfalar = liste.chunked(SUTUN * SATIR)
    val durum = rememberPagerState { maxOf(1, sayfalar.size) }
    Box(Modifier.fillMaxSize().background(p.zemin)) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(durum, Modifier.fillMaxWidth().weight(1f)) { n ->
                Column(Modifier.fillMaxSize().padding(start = 36.dp, end = 36.dp, top = 24.dp)) {
                    val sayfa = sayfalar.getOrElse(n) { emptyList() }
                    repeat(SATIR) { y ->
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            repeat(SUTUN) { x ->
                                val u = sayfa.getOrNull(y * SUTUN + x)
                                if (u == null) Spacer(Modifier.weight(1f)) else Column(
                                    Modifier.weight(1f).fillMaxHeight().combinedClickable(remember { MutableInteractionSource() }, null, role = Role.Button, onLongClick = { secili = u }) { ac(u.paket) },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                                ) { Image(u.simge, null, Modifier.size(100.dp).clip(Kare)); Spacer(Modifier.height(10.dp)); Yz(u.ad, 24, p.yazi, hiza = TextAlign.Center, harf = -.4f, m = Modifier.padding(horizontal = 6.dp)) }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (sayfalar.size > 1) repeat(sayfalar.size) { Box(Modifier.padding(horizontal = 6.dp).size(10.dp).clip(CircleShape).background(if (it == durum.currentPage) p.yazi else p.cizgi)) }
            }
        }
        secili?.let { u ->
            Box(Modifier.fillMaxSize().background(Color(0xB3000000)).clickable(remember { MutableInteractionSource() }, null) { secili = null }, contentAlignment = Alignment.Center) {
                Column(Modifier.width(520.dp).clip(RoundedCornerShape(28.dp)).background(p.zemin).clickable(remember { MutableInteractionSource() }, null) {}) {
                    Row(Modifier.padding(28.dp), verticalAlignment = Alignment.CenterVertically) { Image(u.simge, null, Modifier.size(72.dp).clip(Kare)); Spacer(Modifier.width(20.dp)); Yz(u.ad, 34, p.yazi, FontWeight.Medium, baslik = true) }
                    listOf<Pair<String, () -> Unit>>(
                        (if (u.paket in UygTercih.bas(c)) "Baştan kaldır" else "En başa al") to { UygTercih.basaAl(c, u.paket) },
                        "Listeden gizle" to { UygTercih.gizle(c, u.paket) },
                        "Uygulama bilgisi" to { bilgi(u.paket) },
                    ).forEach { (ad, is_) -> Yatay(p); Box(Modifier.fillMaxWidth().height(88.dp).clickable(role = Role.Button) { is_(); tazele++; secili = null }.padding(horizontal = 28.dp), contentAlignment = Alignment.CenterStart) { Yz(ad, 28, p.yazi) } }
                }
            }
        }
    }
}

private fun uygulamalar(c: Context): List<Uyg> {
    val pm = c.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != c.packageName }.distinctBy { it.activityInfo.packageName }.mapNotNull { b ->
        runCatching { Uyg(b.activityInfo.packageName, b.loadLabel(pm).toString(), simge(b.loadIcon(pm)).asImageBitmap()) }.getOrNull()
    }.sortedWith(compareBy(java.text.Collator.getInstance(Locale("tr"))) { it.ad })
}

/** Uyarlanabilir simgeler kareyi tam doldurur; digerleri acik bir zemine ortalanir. */
private fun simge(g: android.graphics.drawable.Drawable): Bitmap {
    val b = 192
    val m = Bitmap.createBitmap(b, b, Bitmap.Config.ARGB_8888); val t = Canvas(m)
    if (g is AdaptiveIconDrawable) {
        val k = b / 4
        for (x in listOf(g.background, g.foreground)) { x ?: continue; x.setBounds(-k, -k, b + k, b + k); x.draw(t) }
        return m
    }
    g.setBounds(0, 0, b, b); g.draw(t)
    val dolu = listOf(b / 2 to 3, 3 to b / 2, b - 4 to b / 2, b / 2 to b - 4, b / 7 to b / 7, b - b / 7 to b - b / 7).count { (x, y) -> android.graphics.Color.alpha(m.getPixel(x, y)) > 200 } >= 5
    if (dolu) return m
    m.eraseColor(0xFFF3F5F7.toInt())
    val k = b * 13 / 100; g.setBounds(k, k, b - k, b - k); g.draw(t)
    return m
}
