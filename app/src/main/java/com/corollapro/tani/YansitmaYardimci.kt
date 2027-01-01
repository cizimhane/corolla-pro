package com.corollapro.tani

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** ZLink ekraninda yapilan bir dokunusun izi. */
data class Dokunus(val ms: Long, val kimlik: String, val ad: String, val x: Int, val y: Int) {
    fun json(): JSONObject = JSONObject().put("k", kimlik).put("a", ad).put("x", x).put("y", y)
    companion object {
        fun oku(j: JSONObject) = Dokunus(0, j.optString("k"), j.optString("a"), j.getInt("x"), j.getInt("y"))

        /** Secimden onceki sekiz saniyenin son uc dokunusu. */
        fun secimYolu(l: List<Dokunus>, simdi: Long) = l.filter { simdi - it.ms in 0..8_000 }.takeLast(3)
    }
}

/**
 * ZLink'in yansitma ve CarPlay secimi disaridan verilemiyor. Kullanici secimi bir kez ZLink'te yapar,
 * bu yardimci dokunuslari ogrenir ve sonraki sefer kendisi yapar. Yalnizca ZLink penceresini gorur.
 */
class YansitmaYardimci : AccessibilityService() {
    private val son = ArrayDeque<Dokunus>()

    override fun onServiceConnected() { ornek = this; Kayitci.olay("yardimci", "acik" to true) }
    override fun onUnbind(i: Intent?): Boolean { ornek = null; return super.onUnbind(i) }
    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED || oynuyor) return
        val n = e.source ?: return
        val r = Rect().also { n.getBoundsInScreen(it) }
        synchronized(son) {
            son.addLast(Dokunus(SystemClock.elapsedRealtime(), n.viewIdResourceName.orEmpty(), (n.contentDescription ?: n.text)?.toString().orEmpty().take(40), r.centerX(), r.centerY()))
            while (son.size > 6) son.removeFirst()
        }
    }

    private fun gez(n: AccessibilityNodeInfo?, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null) return
        f(n)
        for (i in 0 until n.childCount) gez(n.getChild(i), f)
    }

    /** Ayni kimlikteki, yoksa ayni addaki ogeye; o da yoksa ayni noktaya dokunur. */
    private fun dokun(d: Dokunus): Boolean {
        var en: AccessibilityNodeInfo? = null; var uzak = Int.MAX_VALUE
        gez(rootInActiveWindow) { n ->
            val ayni = (d.kimlik.isNotEmpty() && n.viewIdResourceName == d.kimlik) || (d.kimlik.isEmpty() && d.ad.isNotEmpty() && (n.contentDescription ?: n.text)?.toString() == d.ad)
            if (ayni) {
                val r = Rect().also { n.getBoundsInScreen(it) }
                val m = Math.abs(r.centerX() - d.x) + Math.abs(r.centerY() - d.y)
                if (m < uzak) { uzak = m; en = n }
            }
        }
        if (uzak < 60 && en?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
        val p = Path().apply { moveTo(d.x.toFloat(), d.y.toFloat()) }
        return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null)
    }

    /** Taninmayan ZLink surumlerinde secimi cozmek icin sayfadaki dugmelerin yeri kayda yazilir. */
    private fun sayfaYaz() {
        val l = ArrayList<String>()
        gez(rootInActiveWindow) { n ->
            if (n.isClickable || !n.text.isNullOrEmpty()) { val r = Rect().also { n.getBoundsInScreen(it) }; l += "${n.className?.toString()?.substringAfterLast('.')}|${n.viewIdResourceName?.substringAfter('/')}|${Maske.metin((n.text ?: n.contentDescription ?: "").toString().take(24))}|${r.toShortString()}|${n.isClickable}" }
        }
        Kayitci.olay("zlink_sayfa", "ogeler" to l.take(40).joinToString(" ; "))
    }

    companion object {
        @Volatile var ornek: YansitmaYardimci? = null
        @Volatile private var oynuyor = false
        private fun p(c: Context) = c.getSharedPreferences("yansitma", Context.MODE_PRIVATE)
        fun adim(c: Context, kip: String): List<Dokunus> = runCatching { val a = JSONArray(p(c).getString(kip, "[]")); (0 until a.length()).map { Dokunus.oku(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        fun hazir(c: Context) = ornek != null && adim(c, "mirror").isNotEmpty()

        /** Secim degistiginde son dokunuslardan yolu ogrenir. */
        fun secildi(c: Context, kip: String, simdi: Long = SystemClock.elapsedRealtime()) {
            val o = ornek ?: return
            if (oynuyor) return
            val l = synchronized(o.son) { Dokunus.secimYolu(o.son.toList(), simdi) }
            Kayitci.olay("yansitma_ogren", "kip" to kip, "adim" to l.size)
            if (l.isNotEmpty()) p(c).edit().putString(kip, JSONArray(l.map { it.json() }).toString()).apply() else o.sayfaYaz()
        }

        suspend fun oynat(c: Context, kip: String, oldu: () -> Boolean): Boolean {
            val o = ornek ?: return false
            val l = adim(c, kip)
            if (l.isEmpty()) return false
            oynuyor = true
            try {
                for (d in l) { if (oldu()) break; o.dokun(d); delay(900) }
                for (i in 1..30) { if (oldu()) break; delay(100) }
                val sonuc = oldu()
                Kayitci.olay("yansitma_sec", "kip" to kip, "oldu" to sonuc)
                if (!sonuc) { o.sayfaYaz(); p(c).edit().remove(kip).apply() }
                return sonuc
            } finally { oynuyor = false }
        }

        /** Kullanici Yansit sayfasinda Basla'ya bastiginda acilir; izin yoksa Android'in erisilebilirlik sayfasi acilir. */
        fun ac(c: Context): Boolean {
            if (ornek != null) return true
            val ad = ComponentName(c, YansitmaYardimci::class.java).flattenToString()
            val oldu = Bekci.guvenliYazma(c) && runCatching {
                val eski = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').filter { it.isNotBlank() && it != ad }
                Settings.Secure.putString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (eski + ad).joinToString(":"))
                Settings.Secure.putInt(c.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }.getOrDefault(false)
            Kayitci.olay("yardimci_ac", "oldu" to oldu)
            return oldu
        }
    }
}
