package com.corollapro.tani

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

/** READ_LOGS izni verilmisse ZLink, Wi-Fi ve cokme satirlarini suzerek kaydeder. */
class SistemKaydi(
    private val c: Context,
    private val onPlan: (String) -> Unit,
    private val cokme: (String) -> Unit,
    private val geri: (Boolean) -> Unit,
    private val olcum: (String) -> Unit,
) {
    private var is_: Thread? = null
    @Volatile private var surec: Process? = null
    @Volatile private var dur = false
    @Volatile private var hafif = false

    fun basla() {
        if (is_?.isAlive == true || !izinVar(c)) return
        dur = false
        is_ = Thread({ while (!dur) { val h = hafif; runCatching { oku(h) }; runCatching { Thread.sleep(if (h != hafif) 200 else 5000) } } }, "sistem-kaydi").apply { isDaemon = true; start() }
        Kayitci.olay("sistem_kaydi_acik")
    }

    /** CarPlay acikken yalnizca gereken birkac etiket okunur; suzmeyi logcat'in kendisi yapar. */
    fun hafiflet(v: Boolean) { if (hafif == v) return; hafif = v; surec?.destroy() }

    private fun oku(hafif: Boolean) {
        val ayar = c.getSharedPreferences("sistem", Context.MODE_PRIVATE)
        val son = ayar.getString("son", null)
        val komut = mutableListOf("logcat", "-v", "threadtime", "-b", "main,system,crash,events")
        if (son != null) { komut += "-T"; komut += son }
        if (hafif) komut += listOf("wm_set_resumed_activity:I", "am_crash:I", "z-link:V", "zj:V", "AndroidRuntime:E", "*:S")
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
                if ("wm_set_resumed_activity" in s && yeni(s, simdi)) onde.find(s)?.let { onPlan(it.groupValues[1]) }
                // Bu yayin yalnizca ZLink'e gittigi icin kayittan izlenir.
                if ("ACKCAR_ST" in s && Ses.IZ !in s && yeni(s, simdi)) geri("BACKCAR_START" in s)
                // iPhone'un Ekran Yansitma listesinde gorecegi ad ve en son baglanan telefon; ikisi de yalnizca cihazda kalir.
                if ("advertiser name" in s) s.substringAfter("advertiser name").trimStart(' ', ':').trim().take(40).takeIf { it.isNotEmpty() }?.let { ad -> Gecis.yayinAdi(c, ad) }
                if ("send_hfp_connect_status" in s) baglanan.find(s)?.let { Gecis.telefonBaglandi(c, it.groupValues[1], it.groupValues[2]) }
                if ("z-link" in s && yeni(s, simdi)) olcum(s)
                if ("am_crash" in s && yeni(s, simdi)) coken.find(s)?.let { cokme(it.groupValues[1]) }
                if (suz.containsMatchIn(s) && !gurultu.containsMatchIn(s) && sayi++ < 3000) tampon += s.take(600)
                if (tampon.size >= 200 || (tampon.isNotEmpty() && simdi - sonYazma > 2000)) {
                    Kayitci.sistemSatirlari(tampon.toList())
                    Regex("""^\d\d-\d\d \d\d:\d\d:\d\d\.\d{3}""").find(tampon.last())?.let { ayar.edit().putString("son", it.value).apply() }
                    tampon.clear(); sonYazma = simdi
                }
            }
        }
    }

    /** Gecmis satirlar degil, yalnizca son on saniye canli sayilir. */
    private fun yeni(s: String, simdi: Long) = an(s)?.let { simdi - it in -2_000..10_000 } ?: false

    private fun an(s: String): Long? = Companion.an(s)

    fun durdur() { dur = true; surec?.destroy() }

    companion object {
        private fun an(s: String): Long? = runCatching {
            val yil = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).parse("$yil-${s.take(18)}")!!.time
        }.getOrNull()

        /** Kayit satirindan CarPlay durumu: baglandi, koptu ya da ZLink bastan basladi. Ilgisiz satirda null. */
        fun carplayDurumu(s: String): Boolean? = when {
            "AppEventsBroadcastSender" in s && "phoneMode=carplay" in s -> if ("status=CONNECTED" in s) true else if ("status=DISCONNECT" in s) false else null
            "---zlink" in s && " online " in s -> false
            else -> null
        }

        /**
         * Kontakta ZLink bizden once calisip CarPlay'i kurmus olabilir; o anki yayin bize ulasmaz.
         * Son iki dakikanin kaydindan son durum okunur. Hic iz yoksa null doner.
         */
        fun anlik(c: Context): Pair<Boolean, Long>? {
            if (!izinVar(c)) return null
            return runCatching {
                val t = java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date(System.currentTimeMillis() - 120_000))
                val p = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-b", "main", "-T", t, "zj:I", "btopt:D", "*:S").redirectErrorStream(true).start()
                var son: Pair<Boolean, Long>? = null
                p.inputStream.bufferedReader().useLines { l -> for (s in l) carplayDurumu(s)?.let { b -> an(s)?.let { son = b to it } } }
                son
            }.getOrNull()
        }

        fun izinVar(c: Context) = c.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED
        private val baglanan = Regex("""connect\(1\) addr\(([0-9A-Fa-f:]{12,17})\)(?:\s*name\(([^)]*)\))?""")
        private val coken = Regex("""am_crash\s*:\s*\[\d+,\d+,([\w.]+)""")
        private val onde = Regex("""wm_set_resumed_activity:\s*\[\d+,([\w.]+)/""")
        /** Isimize yaramayan ya da kisi bilgisi tasiyabilen satirlar. */
        val gurultu = Regex("avc: denied|NotificationIconArea|BroadcastQueue|input_interaction|\\bpbap|phonebook|CLIP:|CLCC:|CNUM:|sysui_multi_action|am_wtf", RegexOption.IGNORE_CASE)
        val suz = Regex(
            "zlink|zjinnova|z-link|\\bzj_|carplay|iap2|airplay|link_mode|gocsdk|hostapd|wpa_supplicant|Wifi(Service|ClientMode|Native|P2p|Ap)|SoftAp|" +
                "ConnectivityService|NetworkAgent|BluetoothAdapter|a2dp|hfp|headsetclient|AndroidRuntime|FATAL|ANR in|am_kill|am_proc_died|am_crash|com\\.tw\\.radio|am_proc_start: .*(gosterge|zlink|corolla)|" +
                "lowmemorykiller|lmkd|Force stopping|Killing \\d+|com\\.corollapro",
            RegexOption.IGNORE_CASE,
        )
    }
}
