package com.corollapro.tani

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

/** READ_LOGS izni verilmisse ZLink, Wi-Fi ve cokme satirlarini suzerek kaydeder. */
class SistemKaydi(private val c: Context) {
    private var is_: Thread? = null
    @Volatile private var surec: Process? = null
    @Volatile private var dur = false

    fun basla() {
        if (is_?.isAlive == true || !izinVar(c)) return
        dur = false
        is_ = Thread({ while (!dur) { runCatching { oku() }; runCatching { Thread.sleep(5000) } } }, "sistem-kaydi").apply { isDaemon = true; start() }
        Kayitci.olay("sistem_kaydi_acik")
    }

    private fun oku() {
        val ayar = c.getSharedPreferences("sistem", Context.MODE_PRIVATE)
        val son = ayar.getString("son", null)
        val komut = mutableListOf("logcat", "-v", "threadtime", "-b", "main,system,crash,events")
        if (son != null) { komut += "-T"; komut += son }
        val p = ProcessBuilder(komut).redirectErrorStream(true).start().also { surec = it }
        val tampon = ArrayList<String>()
        var sonYazma = System.currentTimeMillis()
        var dakika = 0L
        var sayi = 0
        p.inputStream.bufferedReader().useLines { satirlar ->
            for (s in satirlar) {
                if (dur) break
                val simdi = System.currentTimeMillis()
                if (simdi / 60_000 != dakika) { dakika = simdi / 60_000; sayi = 0 }
                if (suz.containsMatchIn(s) && sayi++ < 3000) tampon += s.take(600)
                if (tampon.size >= 200 || (tampon.isNotEmpty() && simdi - sonYazma > 2000)) {
                    Kayitci.sistemSatirlari(tampon.toList())
                    Regex("""^\d\d-\d\d \d\d:\d\d:\d\d\.\d{3}""").find(tampon.last())?.let { ayar.edit().putString("son", it.value).apply() }
                    tampon.clear(); sonYazma = simdi
                }
            }
        }
    }

    fun durdur() { dur = true; surec?.destroy() }

    companion object {
        fun izinVar(c: Context) = c.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED
        val suz = Regex(
            "zlink|zjinnova|z-link|\\bzj_|carplay|iap2|airplay|link_mode|gocsdk|hostapd|wpa_supplicant|Wifi(Service|ClientMode|Native|P2p|Ap)|SoftAp|" +
                "ConnectivityService|NetworkAgent|BluetoothAdapter|a2dp|hfp|headsetclient|AndroidRuntime|FATAL|ANR in|am_kill|am_proc_died|am_crash|" +
                "lowmemorykiller|lmkd|Force stopping|Killing \\d+|com\\.corollapro",
            RegexOption.IGNORE_CASE,
        )
    }
}
