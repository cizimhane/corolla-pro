package com.corollapro.tani

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ZLink'in baglanti sayfasinin ustunde aracin farlariyla gorundugu sade ekran. CarPlay gelince kalkar.
 * Geri viteste, aramada, ZLink onde degilken ya da 25 saniye dolunca hic kalmaz; dokununca kapanir.
 */
class Perde(private val c: Context) {
    private val pencere = c.getSystemService(WindowManager::class.java)
    private var gorunum: FrameLayout? = null
    private var adimlar: List<Pair<TextView, View>> = emptyList()
    private var serit: LinearLayout? = null
    private var seritYazi = ""
    private var acilisMs = 0L
    private var kapaliMs = -1L
    private var dokunuldu = false

    fun basla(k: CoroutineScope) = k.launch(Dispatchers.Main) {
        while (true) {
            val d = Durum.akis.value
            runCatching { denetle() }; runCatching { rehber() }
            // Pencere yokken yalnizca durum degisince uyanir; CarPlay acikken bosuna donmez.
            if (gorunum != null || serit != null) delay(80) else withTimeoutOrNull(if (d.bagli) 60_000 else if (d.gecis != null || d.zlinkOnde) 400 else 2_000) { Durum.akis.first { it !== d } }
        }
    }

    private val olcek get() = c.resources.displayMetrics.density
    private fun px(x: Int) = (x * olcek).toInt()
    private fun yazi(s: String, boy: Int, font: Int, renk: Int) = TextView(c).apply { text = s; setTextColor(renk); setTextSize(TypedValue.COMPLEX_UNIT_PX, boy * olcek); typeface = ResourcesCompat.getFont(c, font); includeFontPadding = false }

    /** Yansitma adimlarini ZLink'in ustunde dar bir seritte yazar; kameranin ve aramanin onunde durmaz, dokununca kapanir. */
    @SuppressLint("ClickableViewAccessibility")
    private fun rehber() {
        val d = Durum.akis.value
        val s = d.rehber?.takeIf { d.zlinkOnde && !d.yansiyor && !d.geriVites && !d.arama && GeriVites.cikildi() && izin(c) }
        serit?.let { v ->
            if (s == seritYazi) return
            serit = null; runCatching { pencere.removeViewImmediate(v) }
        }
        if (s == null) return
        val satirlar = s.split("\n")
        val l = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(px(14), px(16), px(14), px(16))
            background = GradientDrawable().apply { cornerRadius = px(20).toFloat(); setColor(Color.argb(244, 18, 22, 26)) }
            setOnTouchListener { _, e -> if (e.action == android.view.MotionEvent.ACTION_UP) Durum.ekran { copy(rehber = null) }; true }
        }
        satirlar.forEachIndexed { n, t ->
            val k = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = if (satirlar.size > 1) Gravity.CENTER_VERTICAL else Gravity.CENTER; setPadding(px(16), 0, px(16), 0) }
            if (satirlar.size > 1) k.addView(yazi("${n + 1}", 46, R.font.redhat_light, ACIK).apply { setPadding(0, 0, px(14), 0) })
            k.addView(yazi(t, 25, R.font.redhattext_orta, ACIK))
            l.addView(k, LinearLayout.LayoutParams(0, -2, 1f))
        }
        pencere.addView(l, WindowManager.LayoutParams(px(1180), -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = px(84); title = "CorollaRehber"
        })
        serit = l; seritYazi = s
    }

    private suspend fun denetle() {
        val d = Durum.akis.value
        val simdi = SystemClock.elapsedRealtime()
        val bagli = d.kontaklar.lastOrNull()?.bagli == true
        // Yeni bir baglanti denemesi basladiginda elle kapatma unutulur.
        if (d.gecis == null && simdi - d.telefonBulunduMs > 15_000) kapaliMs = -1
        val olsun = Karar.perde(d, bagli, simdi, kapaliMs >= 0) && acik(c) && izin(c)
        when {
            gorunum == null && olsun && GeriVites.cikildi() -> goster()
            gorunum != null && !olsun -> {
                // CarPlay goruntusu gelene kadar cok kisa bekler; diger nedenlerde aninda kalkar.
                if (bagli && !d.geriVites && !d.arama) { val son = simdi + 700; while (SystemClock.elapsedRealtime() < son) { val x = Durum.akis.value; if (x.geriVites || x.arama || !x.zlinkOnde) break; delay(50) } }
                kaldir(if (bagli) "carplay" else if (d.geriVites) "geri_vites" else if (d.arama) "arama" else "bitti")
            }
            // Gecis surdugu surece ZLink'in bekleme sayfasi gorunmesin; yine de sinirsiz kalmaz.
            gorunum != null && simdi - acilisMs > (if (d.gecis != null) 75_000 else 25_000) -> { kapaliMs = simdi; kaldir("sure") }
            gorunum != null && !GeriVites.cikildi() -> kaldir("geri_vites")
            gorunum != null -> adimlariYaz(d)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun goster() {
        val g = FrameLayout(c)
        g.setBackgroundColor(Color.rgb(12, 15, 18))
        g.addView(ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageResource(R.drawable.baglaniyor) }, FrameLayout.LayoutParams(-1, -1))
        val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        adimlar = List(2) { n ->
            val cizgi = View(c); val t = yazi("", 30, R.font.redhattext_orta, ACIK)
            satir.addView(LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                addView(cizgi, LinearLayout.LayoutParams(-1, px(4))); addView(t, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(18) })
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (n == 0) rightMargin = px(20) })
            t to cizgi
        }
        g.addView(satir, FrameLayout.LayoutParams(px(820), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = px(84) })
        g.addView(yazi("Ana ekrana dönmek için dokun, bağlantı arkada sürer", 24, R.font.redhattext_duz, SOLUK), FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = px(24) })
        g.setOnTouchListener { _, _ -> if (!dokunuldu) { dokunuldu = true; Bekci.evAc(c); g.postDelayed({ kapaliMs = SystemClock.elapsedRealtime(); kaldir("dokunma") }, 350) }; true }
        adimlariYaz(Durum.akis.value)
        val p = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE,
        )
        p.title = "CorollaPerde"
        pencere.addView(g, p)
        gorunum = g; acilisMs = SystemClock.elapsedRealtime(); dokunuldu = false
        Kayitci.olay("perde", "acik" to true)
    }

    /** Yalnizca ZLink'in gercekten bildirdigi asamalar yazilir. */
    private fun adimlariYaz(d: Durum.Ekran) {
        val bulundu = d.telefonBulunduMs >= 0 && SystemClock.elapsedRealtime() - d.telefonBulunduMs < 30_000
        adimlar.forEachIndexed { n, (t, cizgi) ->
            val s = if (n == 0) { if (bulundu) "iPhone bulundu" else "iPhone aranıyor" } else "CarPlay açılıyor"
            if (t.text.toString() != s) t.text = s
            val suren = (n == 0) != bulundu
            t.setTextColor(if (suren) ACIK else SOLUK)
            cizgi.setBackgroundColor(if (n == 0 && bulundu || suren) ACIK else Color.argb(60, 255, 255, 255))
        }
    }

    private fun kaldir(neden: String) {
        val g = gorunum ?: return
        gorunum = null
        runCatching { pencere.removeViewImmediate(g) }
        Kayitci.olay("perde", "acik" to false, "neden" to neden, "sure" to SystemClock.elapsedRealtime() - acilisMs)
    }

    fun bitir() { kaldir("servis"); serit?.let { runCatching { pencere.removeViewImmediate(it) } }; serit = null }

    companion object {
        private val ACIK = Color.rgb(242, 245, 247)
        private val SOLUK = Color.rgb(170, 181, 191)
        private fun p(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
        fun acik(c: Context) = p(c).getBoolean("perde", true)
        fun ayarla(c: Context, v: Boolean) = p(c).edit().putBoolean("perde", v).apply()
        fun izin(c: Context) = Settings.canDrawOverlays(c)
    }
}
