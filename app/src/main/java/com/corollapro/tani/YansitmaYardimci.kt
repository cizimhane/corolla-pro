package com.corollapro.tani

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay

/**
 * Disaridan komut kabul etmeyen iki dugmeye kullanicinin yerine dokunur: ZLink'in baglanti turu secimi
 * ve Android'in kucuk Wi-Fi penceresindeki anahtar. Yalnizca kullanici Yansit, CarPlay ya da Internet'e
 * bastiginda calisir, bunun disinda ekrandaki hicbir olayi islemez.
 */
class YansitmaYardimci : AccessibilityService() {
    override fun onServiceConnected() { ornek = this }
    override fun onUnbind(i: Intent?): Boolean { ornek = null; return super.onUnbind(i) }
    override fun onDestroy() { if (ornek === this) ornek = null; super.onDestroy() }
    override fun onInterrupt() = Unit
    override fun onAccessibilityEvent(e: AccessibilityEvent) = Unit

    private fun gez(n: AccessibilityNodeInfo?, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null) return
        f(n)
        for (i in 0 until n.childCount) gez(n.getChild(i), f)
    }

    private fun kok(paket: String): AccessibilityNodeInfo? = runCatching { rootInActiveWindow }.getOrNull()?.takeIf { it.packageName == paket }

    private fun bul(paket: String, kosul: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        var b: AccessibilityNodeInfo? = null
        gez(kok(paket)) { if (b == null && kosul(it)) b = it }
        return b
    }

    private fun kimlik(ad: String) = bul(ZLINK) { it.viewIdResourceName == "$ZLINK:id/$ad" }

    /** Oge ya da tiklanabilir ust ogesi; olmazsa ogenin ortasina gercek dokunus. */
    private fun dokun(n: AccessibilityNodeInfo?): Boolean {
        var x = n ?: return false
        val r = Rect().also { x.getBoundsInScreen(it) }
        while (!x.isClickable) x = x.parent ?: break
        if (x.isClickable && x.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        if (r.width() < 4 || r.height() < 4) return false
        val p = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null)
    }

    /** Secim basarisiz olursa bir sonraki surumde cozebilmek icin sayfadaki dugmeler kayda yazilir. */
    private fun sayfaYaz(paket: String) {
        val l = ArrayList<String>()
        gez(kok(paket)) { n ->
            if (n.isClickable || n.isCheckable || !n.text.isNullOrEmpty()) { val r = Rect().also { n.getBoundsInScreen(it) }; l += "${n.className?.toString()?.substringAfterLast('.')}|${n.viewIdResourceName?.substringAfter('/')}|${Maske.metin((n.text ?: n.contentDescription ?: "").toString().take(24))}|${r.toShortString()}|${n.isClickable}" }
        }
        Kayitci.olay("sayfa", "paket" to paket, "onde" to rootInActiveWindow?.packageName?.toString(), "ogeler" to l.take(50).joinToString(" ; "))
    }

    /** Gorunen sayfadaki yazilar ve acik/kapali durumlari. */
    fun metinler(paket: String): String {
        val l = LinkedHashSet<String>()
        gez(kok(paket)) { n ->
            val t = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) l += Maske.metin(t.take(60)) + if (n.isCheckable) (if (n.isChecked) " [açık]" else " [kapalı]") else ""
            else if (n.isCheckable) l += "${n.viewIdResourceName?.substringAfter('/')} " + if (n.isChecked) "[açık]" else "[kapalı]"
        }
        return l.take(90).joinToString(" | ")
    }

    companion object {
        const val ARAC_AYARLARI = "com.dofun.carsetting"
        @Volatile var ornek: YansitmaYardimci? = null
        private const val AYARLAR = "com.android.settings"
        private fun p(c: Context) = c.getSharedPreferences("yansitma", Context.MODE_PRIVATE)
        fun onayli(c: Context) = p(c).getBoolean("onay2", false)

        private suspend fun bekle(ms: Long, f: () -> Boolean): Boolean { var g = 0L; while (g < ms) { if (f()) return true; delay(100); g += 100 }; return f() }

        /** Onay verilmisse yardimciyi hazirlar. Uretici servisi kontak kapaninca uygulamayi durdurdugu icin her seferinde bakilir. */
        suspend fun hazirla(c: Context): YansitmaYardimci? {
            if (!onayli(c)) return null
            if (ornek == null) { etkinlestir(c); bekle(4_000) { ornek != null } }
            return ornek
        }

        /** ZLink'te CarPlay ya da yansitmayi secer. */
        suspend fun sec(c: Context, yansitma: Boolean, oldu: () -> Boolean): Boolean {
            if (oldu()) return true
            val o = hazirla(c)
            val no = if (yansitma) "3" else "1"
            var tur = 0
            if (o != null && bekle(6_000) { o.kimlik("more") != null }) while (tur < 3 && !oldu()) {
                tur++
                if (o.kimlik("link_$no")?.let { val r = Rect(); it.getBoundsInScreen(r); r.height() > 4 } != true) { o.dokun(o.kimlik("more")); delay(700) }
                // Numara baska surumde degisirse yaziya gore secilir.
                val yazi = o.bul(ZLINK) { it.viewIdResourceName.orEmpty().contains(Regex("link\\d_tv")) && it.text?.toString()?.trim()?.uppercase() in (if (yansitma) listOf("MIRROR", "YANSITMA") else listOf("CP", "CARPLAY")) }
                o.dokun(yazi ?: o.kimlik("link_$no"))
                bekle(2_500, oldu)
            }
            val sonuc = oldu()
            Kayitci.olay("zlink_sec", "yansitma" to yansitma, "oldu" to sonuc, "tur" to tur, "yardimci" to (o != null))
            if (!sonuc) o?.sayfaYaz(ZLINK)
            return sonuc
        }

        /** Android'in Wi-Fi penceresindeki anahtari acar ve pencereyi kapatir. */
        suspend fun wifiAnahtari(c: Context): Boolean {
            val o = ornek ?: return false
            fun anahtar() = o.bul(AYARLAR) { it.isCheckable && !it.isChecked && (it.className?.contains("Switch") == true || it.viewIdResourceName == "android:id/switch_widget") }
            val bulundu = bekle(4_000) { anahtar() != null }
            if (bulundu) o.dokun(anahtar())
            val acildi = bekle(3_000) { Bekci.wifiAcikMi(c) }
            Kayitci.olay("wifi_anahtari", "bulundu" to bulundu, "oldu" to acildi)
            if (acildi) { if (o.kok(AYARLAR) != null) o.performGlobalAction(GLOBAL_ACTION_BACK) } else o.sayfaYaz(AYARLAR)
            return acildi
        }

        private fun etkinlestir(c: Context): Boolean {
            val ad = ComponentName(c, YansitmaYardimci::class.java).flattenToString()
            val oldu = Bekci.guvenliYazma(c) && runCatching {
                val g = c.contentResolver
                val eski = Settings.Secure.getString(g, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').filter { it.isNotBlank() && it != ad }
                Settings.Secure.putString(g, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (eski + ad).joinToString(":"))
                Settings.Secure.putInt(g, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }.getOrDefault(false)
            Kayitci.olay("yardimci_ac", "oldu" to oldu)
            return oldu
        }

        /** Kullanici izin sayfasinda yardimciyi actiginda. */
        fun onayla(c: Context): Boolean { p(c).edit().putBoolean("onay2", true).apply(); return ornek != null || etkinlestir(c) }
    }
}
