package com.corollapro.tani

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.SystemClock
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.util.UUID

/** Motor verileri. Aracin vermedigi deger null kalir ve ekranda hic gosterilmez. */
data class ObdVeri(
    val devir: Int? = null, val hiz: Int? = null, val hararet: Int? = null, val yuk: Int? = null, val aku: Double? = null, val havaSicakligi: Int? = null,
    val maf: Double? = null, val kisaDuzeltme: Double? = null, val uzunDuzeltme: Double? = null, val depo: Int? = null, val ms: Long = -1,
)

/** ELM327 yanitlarini cozer. Android'e bagli degildir; birim testleri burayi sinar. */
object ElmCozucu {
    private val hata = listOf("NO DATA", "UNABLE", "ERROR", "STOPPED", "BUS BUSY", "CAN ERROR", "?")

    /** Ham yaniti onaltilik satirlara ayirir; hata varsa bos doner. */
    fun satirlar(ham: String): List<String> {
        val t = ham.uppercase().replace("SEARCHING...", "").replace(">", "")
        if (hata.any { it in t }) return emptyList()
        return t.split('\r', '\n').map { it.replace(" ", "") }.filter { it.isNotEmpty() && it.all { c -> c in "0123456789ABCDEF:" } }
    }

    /** "41" + pid ile baslayan yanitin veri baytlari. */
    fun veri(ham: String, pid: String): IntArray? = satirlar(ham).firstOrNull { it.startsWith("41$pid") }?.drop(4)?.let { baytlar(it) }?.takeIf { it.isNotEmpty() }

    private fun baytlar(s: String) = IntArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16) }

    /** 0100, 0120, 0140 yanitlarindan desteklenen pid listesi. */
    fun destek(ham: String, taban: Int): Set<Int> {
        val b = satirlar(ham).filter { it.startsWith("41%02X".format(taban)) }.map { baytlar(it.drop(4)) }
        return b.flatMap { d -> d.take(4).flatMapIndexed { i, v -> (0..7).filter { v and (0x80 shr it) != 0 }.map { taban + i * 8 + it + 1 } } }.toSet()
    }

    fun isle(v: ObdVeri, pid: String, b: IntArray): ObdVeri {
        fun iki() = if (b.size >= 2) b[0] * 256 + b[1] else null
        return when (pid) {
            "0C" -> v.copy(devir = iki()?.div(4))
            "0D" -> v.copy(hiz = b[0])
            "05" -> v.copy(hararet = b[0] - 40)
            "04" -> v.copy(yuk = Math.round(b[0] * 100 / 255.0).toInt())
            "42" -> v.copy(aku = iki()?.div(1000.0))
            "0F" -> v.copy(havaSicakligi = b[0] - 40)
            "10" -> v.copy(maf = iki()?.div(100.0))
            "06" -> v.copy(kisaDuzeltme = (b[0] - 128) * 100 / 128.0)
            "07" -> v.copy(uzunDuzeltme = (b[0] - 128) * 100 / 128.0)
            "2F" -> v.copy(depo = Math.round(b[0] * 100 / 255.0).toInt())
            else -> v
        }
    }

    /** ATRV yaniti: "12.6V". */
    fun gerilim(ham: String): Double? = Regex("""(\d{1,2}\.\d)\s*V""", RegexOption.IGNORE_CASE).find(ham)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 6.0..18.0 }

    /** 03 yanitindan ariza kodlari. Tek cerceve "43 02 0133 0420", cok cerceve "0:43..." bicimindedir. */
    fun arizalar(ham: String): List<String> {
        val s = satirlar(ham)
        val parcali = s.filter { ':' in it }
        val govdeler = if (parcali.isNotEmpty()) listOf(parcali.joinToString("") { it.substringAfter(':') }) else s.filter { it.startsWith("43") }
        return govdeler.filter { it.startsWith("43") }.flatMap { g ->
            var d = g.drop(2)
            // CAN'de ilk bayt kod sayisidir; eski hatlarda yoktur. Cok cerceveli yanit her zaman CAN'dir ve sonu sifirla doldurulur.
            if (d.length >= 2 && (parcali.isNotEmpty() || d.length % 4 == 2)) { val n = d.take(2).toInt(16); d = d.drop(2).take(n * 4) }
            d.chunked(4).filter { it.length == 4 && it != "0000" }.map { k -> "PCBU"[k[0].digitToInt(16) shr 2].toString() + (k[0].digitToInt(16) and 3) + k.drop(1) }
        }.distinct()
    }

    /** Hava akisindan litre/saat. Yaklasiktir: karisimin dogru oldugu varsayilir. */
    fun litreSaat(maf: Double, tur: YakitTuru) = if (tur == YakitTuru.LPG) maf / 15.6 / 540 * 3600 else maf / 14.7 / 745 * 3600
}

interface Tasiyici { val ad: String; fun yaz(b: ByteArray); fun oku(ms: Int): ByteArray; fun kapat() }

/**
 * OBD baglantisi. Yalnizca okur: ariza silme ya da ayar degistirme komutu hic yoktur.
 * Ekranin tek Wi-Fi karti CarPlay'e ait oldugu icin Wi-Fi'li OBD cihazlari desteklenmez.
 */
object Obd {
    enum class Durum { YOK, BAGLANIYOR, BAGLI }
    data class Hal(val durum: Durum = Durum.YOK, val cihaz: String? = null, val hata: String? = null, val veri: ObdVeri = ObdVeri(), val arizalar: List<String>? = null, val arizaOkunuyor: Boolean = false, val litre: Double = 0.0)

    val hal = MutableStateFlow(Hal())
    @Volatile private var is_: Thread? = null
    @Volatile private var dur = false
    @Volatile private var arizaIste = false
    /** Sayfa gorunurken hizli okunur; degilken yalnizca tuketim hesabi icin saniyede bir. */
    @Volatile var gorunur = false

    private const val IZIN = "com.corollapro.tani.USB_IZIN"
    private fun p(c: Context) = c.getSharedPreferences("obd", Context.MODE_PRIVATE)
    fun tur(c: Context) = if (p(c).getString("tur", "LPG") == "BENZIN") YakitTuru.BENZIN else YakitTuru.LPG
    fun turAyarla(c: Context, t: YakitTuru) = p(c).edit().putString("tur", t.name).apply()

    /** Daha once basariyla baglanilmissa kontakta sessizce yeniden dener. */
    fun kendiliginden(c: Context) { if (p(c).getBoolean("tanidik", false)) basla(c.applicationContext, false) }

    fun bagla(c: Context) = basla(c.applicationContext, true)
    fun kes(c: Context) { dur = true; p(c).edit().putBoolean("tanidik", false).apply() }
    fun arizaOku() { if (hal.value.durum == Durum.BAGLI) { arizaIste = true; hal.value = hal.value.copy(arizaOkunuyor = true) } }

    private fun basla(c: Context, elle: Boolean) {
        if (is_?.isAlive == true) return
        dur = false
        hal.value = Hal(durum = Durum.BAGLANIYOR)
        is_ = Thread({
            val neden = runCatching { calis(c, elle) }.exceptionOrNull()
            Kayitci.olay("obd", "bitti" to true, "neden" to neden?.toString()?.take(160))
            hal.value = Hal(hata = if (dur || !elle && hal.value.durum != Durum.BAGLI) null else if (hal.value.durum == Durum.BAGLI) "OBD bağlantısı koptu." else (neden?.message ?: "OBD cihazı yanıt vermedi."))
        }, "obd").apply { isDaemon = true; start() }
    }

    private fun calis(c: Context, elle: Boolean) {
        val t = ac(c, elle)
        try {
            fun sor(k: String, ms: Int = 2_000): String {
                t.yaz("$k\r".toByteArray())
                val s = StringBuilder(); val son = SystemClock.elapsedRealtime() + ms
                while (SystemClock.elapsedRealtime() < son && !dur) { val b = t.oku(100); if (b.isNotEmpty()) { s.append(String(b, Charsets.ISO_8859_1)); if ('>' in s) break } }
                return s.toString()
            }
            for (k in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT1", "ATSP0")) sor(k)
            var destek = emptySet<Int>()
            // Ilk sorguda cihaz aracin hattini arar; kontak kapaliysa yanit gelmez.
            for (i in 1..3) { destek = ElmCozucu.destek(sor("0100", 12_000), 0); if (destek.isNotEmpty() || dur) break }
            if (destek.isEmpty()) throw IOException("Araç yanıt vermedi. Kontağın açık olduğundan emin ol.")
            if (0x20 in destek) destek = destek + ElmCozucu.destek(sor("0120"), 0x20)
            if (0x40 in destek) destek = destek + ElmCozucu.destek(sor("0140"), 0x40)
            p(c).edit().putBoolean("tanidik", true).apply()
            Kayitci.olay("obd", "bagli" to true, "cihaz" to t.ad, "destek" to destek.sorted().joinToString(",") { "%02X".format(it) })
            hal.value = Hal(Durum.BAGLI, t.ad)
            fun var_(pid: String) = pid.toInt(16) in destek
            val hizli = listOf("0C", "0D", "10").filter(::var_)
            val yavas = listOf("05", "04", "42", "0F", "06", "07", "2F").filter(::var_)
            var sira = 0; var bos = 0; var sonMaf = -1L
            while (!dur) {
                var v = hal.value.veri
                var geldi = false
                for (pid in hizli + (if (yavas.isEmpty()) emptyList() else listOf(yavas[sira % yavas.size]))) {
                    val b = ElmCozucu.veri(sor("01$pid", 1_500), pid) ?: continue
                    v = ElmCozucu.isle(v, pid, b); geldi = true
                }
                if ("42" !in yavas && sira % 20 == 0) ElmCozucu.gerilim(sor("ATRV"))?.let { v = v.copy(aku = it) }
                sira++
                bos = if (geldi) 0 else bos + 1
                if (bos > 8) throw IOException("yanit yok")
                val simdi = SystemClock.elapsedRealtime()
                var litre = hal.value.litre
                v.maf?.let { m -> if (geldi && sonMaf > 0 && simdi - sonMaf < 5_000) litre += ElmCozucu.litreSaat(m, tur(c)) * (simdi - sonMaf) / 3_600_000.0; sonMaf = simdi }
                hal.value = hal.value.copy(veri = if (geldi) v.copy(ms = simdi) else v, litre = litre)
                if (arizaIste) { arizaIste = false; val a = sor("03", 5_000); hal.value = hal.value.copy(arizalar = if ("43" in a || "NO DATA" in a) ElmCozucu.arizalar(a) else null, arizaOkunuyor = false) }
                Thread.sleep(if (gorunur) 120 else 1_000)
            }
        } finally { runCatching { t.kapat() } }
    }

    private fun ac(c: Context, elle: Boolean): Tasiyici {
        if (BuildConfig.DEBUG) deneme()?.let { return it }
        usb(c, elle)?.let { return it }
        bluetooth()?.let { return it }
        throw IOException("USB OBD cihazı bulunamadı. Takıp yeniden dene.")
    }

    // --- USB kablolu cihaz ---
    private fun usb(c: Context, elle: Boolean): Tasiyici? {
        val u = c.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        for (d in UsbSerialProber.getDefaultProber().findAllDrivers(u)) {
            if (!u.hasPermission(d.device) && !(elle && izinIste(c, u, d.device))) continue
            for (port in d.ports) for (baud in listOf(38_400, 115_200, 9_600)) {
                // Kapatilan port baglantiyi da kapatir; her deneme cihazi yeniden acar.
                val t = runCatching { port.open(u.openDevice(d.device)); port.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE); UsbTasiyici(port) }.getOrNull() ?: continue
                // Ayni kabloda baska bir cihaz olabilir; yalnizca ELM oldugunu soyleyen kabul edilir.
                if (elmMi(t)) return t
                t.kapat()
            }
        }
        return null
    }

    private fun elmMi(t: Tasiyici): Boolean = runCatching {
        t.yaz("\r".toByteArray()); Thread.sleep(80); t.oku(100)
        t.yaz("ATI\r".toByteArray())
        val s = StringBuilder(); for (i in 1..12) { s.append(String(t.oku(100), Charsets.ISO_8859_1)); if ('>' in s) break }
        listOf("ELM", "OBD", "STN", "VGATE").any { it in s.toString().uppercase() }
    }.getOrDefault(false)

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun izinIste(c: Context, u: UsbManager, d: android.hardware.usb.UsbDevice): Boolean {
        val kilit = Object(); var bitti = false
        val a = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { synchronized(kilit) { bitti = true; kilit.notifyAll() } } }
        c.registerReceiver(a, IntentFilter(IZIN))
        u.requestPermission(d, PendingIntent.getBroadcast(c, 0, Intent(IZIN).setPackage(c.packageName), if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
        synchronized(kilit) { if (!bitti) kilit.wait(30_000) }
        runCatching { c.unregisterReceiver(a) }
        return u.hasPermission(d)
    }

    private class UsbTasiyici(private val port: UsbSerialPort) : Tasiyici {
        override val ad = "USB"
        private val tampon = ByteArray(512)
        override fun yaz(b: ByteArray) = port.write(b, 500)
        override fun oku(ms: Int): ByteArray { val n = port.read(tampon, ms); return tampon.copyOf(maxOf(0, n)) }
        override fun kapat() { runCatching { port.close() } }
    }

    // --- Android Bluetooth'u olan ekranlarda eslesmis cihaz ---
    @SuppressLint("MissingPermission")
    private fun bluetooth(): Tasiyici? {
        val a = runCatching { @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter() }.getOrNull() ?: return null
        val d = runCatching { a.bondedDevices }.getOrNull().orEmpty().filter { x -> listOf("OBD", "ELM", "VLINK", "V-LINK", "VGATE", "VEEPEAK").any { it in x.name.orEmpty().uppercase() } }
        for (x in d) runCatching {
            val s = x.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")); s.connect()
            return akisTasiyici("Bluetooth", s.inputStream, s.outputStream) { s.close() }
        }
        return null
    }

    private fun akisTasiyici(isim: String, g: java.io.InputStream, c: java.io.OutputStream, son: () -> Unit) = object : Tasiyici {
        override val ad = isim
        private val tampon = ByteArray(512)
        override fun yaz(b: ByteArray) { c.write(b); c.flush() }
        override fun oku(ms: Int): ByteArray { var k = ms; while (g.available() == 0 && k > 0) { Thread.sleep(10); k -= 10 }; return if (g.available() == 0) ByteArray(0) else tampon.copyOf(maxOf(0, g.read(tampon))) }
        override fun kapat() = son()
    }

    /** Sanal cihaz denemesi: sahte ELM327 sunucusu. Yayinlanan surumde calismaz. */
    private fun deneme(): Tasiyici? = runCatching {
        val s = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "debug.corolla.obd") as String
        if (':' !in s) return null
        val k = java.net.Socket().apply { connect(java.net.InetSocketAddress(s.substringBefore(':'), s.substringAfter(':').toInt()), 3_000) }
        akisTasiyici("Deneme", k.getInputStream(), k.getOutputStream()) { k.close() }
    }.getOrNull()
}
