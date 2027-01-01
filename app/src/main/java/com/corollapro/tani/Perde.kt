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
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * ZLink'in baglanti sayfasinin ustunde sade bir "Telefon baglaniyor" ekrani. CarPlay gelince kalkar.
 * Geri viteste, aramada, ZLink onde degilken ya da 25 saniye dolunca hic kalmaz; dokununca kapanir.
 */
class Perde(private val c: Context) {
    private val pencere = c.getSystemService(WindowManager::class.java)
    private var gorunum: FrameLayout? = null
    private var serit: TextView? = null
    private var acilisMs = 0L
    private var kapaliMs = -1L

    fun basla(k: CoroutineScope) = k.launch(Dispatchers.Main) {
        while (true) { runCatching { denetle() }; runCatching { rehber() }; delay(if (gorunum != null || serit != null) 80 else 200) }
    }

    /** Yansitma adimini ZLink'in altinda dar bir seritte yazar; kameranin ve aramanin onunde durmaz, dokununca kapanir. */
    @SuppressLint("ClickableViewAccessibility")
    private fun rehber() {
        val d = Durum.akis.value
        val s = d.rehber?.takeIf { d.zlinkOnde && !d.yansiyor && !d.geriVites && !d.arama && GeriVites.cikildi() && izin(c) }
        val v = serit
        if (s == null) { if (v != null) { serit = null; runCatching { pencere.removeViewImmediate(v) } }; return }
        if (v != null) { if (v.text != s) v.text = s; return }
        val yogunluk = c.resources.displayMetrics.density
        fun px(x: Int) = (x * yogunluk).toInt()
        val t = TextView(c).apply {
            text = s; setTextColor(Color.rgb(18, 23, 27)); setTextSize(TypedValue.COMPLEX_UNIT_PX, 26 * yogunluk); gravity = Gravity.CENTER
            typeface = ResourcesCompat.getFont(c, R.font.redhat_medium); setPadding(px(32), px(16), px(32), px(16))
            background = GradientDrawable().apply { cornerRadius = px(26).toFloat(); setColor(Color.argb(245, 255, 255, 255)) }
            setOnTouchListener { _, e -> if (e.action == android.view.MotionEvent.ACTION_UP) Durum.ekran { copy(rehber = null) }; true }
        }
        pencere.addView(t, WindowManager.LayoutParams(px(1040), -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = px(96); title = "CorollaRehber"
        })
        serit = t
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
            gorunum != null && simdi - acilisMs > 25_000 -> { kapaliMs = simdi; kaldir("sure") }
            gorunum != null && !GeriVites.cikildi() -> kaldir("geri_vites")
        }
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun goster() {
        val t = Tema.oku(c)
        val gunduz = Calendar.getInstance(TimeZone.getTimeZone("GMT+3")).run { Karar.gunduzMu(get(Calendar.DAY_OF_YEAR), get(Calendar.HOUR_OF_DAY) + get(Calendar.MINUTE) / 60.0) }
        val g = FrameLayout(c)
        g.addView(ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageResource(if (gunduz) t.gunduzSahne else t.geceSahne) }, FrameLayout.LayoutParams(-1, -1))
        val yogunluk = c.resources.displayMetrics.density
        fun px(v: Int) = (v * yogunluk).toInt()
        fun yazi(s: String, boy: Int, kalin: Boolean, renk: Int) = TextView(c).apply {
            text = s; setTextColor(renk); setTextSize(TypedValue.COMPLEX_UNIT_PX, boy * yogunluk); gravity = Gravity.CENTER
            typeface = ResourcesCompat.getFont(c, when (t) { Tema.STUDYO -> if (kalin) R.font.redhat_semibold else R.font.redhat_medium; Tema.UFUK -> if (kalin) R.font.manrope_kalin else R.font.manrope_orta; Tema.FAR -> if (kalin) R.font.urbanist_kalin else R.font.urbanist_orta })
        }
        val kutu = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; setPadding(px(40), px(20), px(40), px(22))
            background = GradientDrawable().apply { cornerRadius = px(30).toFloat(); setColor(if (gunduz) Color.argb(235, 255, 255, 255) else Color.argb(225, 32, 38, 45)) }
            addView(yazi("Telefon bağlanıyor", 34, true, if (gunduz) Color.rgb(18, 23, 27) else Color.rgb(244, 246, 248)))
            addView(yazi("Kapatmak için ekrana dokun", 20, false, if (gunduz) Color.rgb(63, 74, 83) else Color.rgb(180, 190, 199)))
        }
        g.addView(kutu, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = px(40) })
        g.setOnTouchListener { _, _ -> kapaliMs = SystemClock.elapsedRealtime(); kaldir("dokunma"); true }
        val p = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE,
        )
        p.title = "CorollaPerde"
        pencere.addView(g, p)
        gorunum = g; acilisMs = SystemClock.elapsedRealtime()
        Kayitci.olay("perde", "acik" to true)
    }

    private fun kaldir(neden: String) {
        val g = gorunum ?: return
        gorunum = null
        runCatching { pencere.removeViewImmediate(g) }
        Kayitci.olay("perde", "acik" to false, "neden" to neden, "sure" to SystemClock.elapsedRealtime() - acilisMs)
    }

    fun bitir() { kaldir("servis"); serit?.let { runCatching { pencere.removeViewImmediate(it) } }; serit = null }

    companion object {
        private fun p(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
        fun acik(c: Context) = p(c).getBoolean("perde", true)
        fun ayarla(c: Context, v: Boolean) = p(c).edit().putBoolean("perde", v).apply()
        fun izin(c: Context) = Settings.canDrawOverlays(c)
    }
}
