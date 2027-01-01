package com.corollapro.tani

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream

/**
 * Olaylari satir satir diske yazar. Kontak kapaninca surec zorla oldurulebildigi icin
 * her onemli olay diske hemen islenir (fsync); yarim kalan dosya sonraki acilista toplanir.
 */
object Kayitci {
    private const val PARCA = 512 * 1024L
    private const val KAPASITE = 150L * 1024 * 1024
    private val is_ = Executors.newSingleThreadExecutor()
    private lateinit var acik: File
    private lateinit var sistem: File
    lateinit var bekleyenKlasor: File
        private set
    private var akis: FileOutputStream? = null
    private var sistemAkis: FileOutputStream? = null
    @Volatile var kontakNo: String = "-"

    fun kur(c: Context) {
        val k = File(c.filesDir, "kayit").apply { mkdirs() }
        acik = File(k, "olay.jsonl")
        sistem = File(k, "sistem.txt")
        bekleyenKlasor = File(c.filesDir, "bekleyen").apply { mkdirs() }
        bekleyenKlasor.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
    }

    fun olay(tip: String, vararg alan: Pair<String, Any?>) {
        val duvar = System.currentTimeMillis()
        val gecen = SystemClock.elapsedRealtime()
        val no = kontakNo
        is_.execute {
            try {
                val j = JSONObject().put("z", zaman(duvar)).put("e", gecen).put("k", no).put("tip", tip)
                alan.forEach { (a, d) -> j.put(a, if (d is String) Maske.metin(d) else d ?: JSONObject.NULL) }
                val a = akis ?: FileOutputStream(acik, true).also { akis = it }
                a.write((j.toString() + "\n").toByteArray())
                a.fd.sync()
                if (acik.length() > PARCA) kapat()
            } catch (_: Exception) {
            }
        }
    }

    /** Sistem kaydi cok satirli oldugu icin fsync yapilmaz. */
    fun sistemSatirlari(satirlar: List<String>) {
        if (satirlar.isEmpty()) return
        is_.execute {
            try {
                val a = sistemAkis ?: FileOutputStream(sistem, true).also { sistemAkis = it }
                a.write(satirlar.joinToString("\n", postfix = "\n") { Maske.metin(it) }.toByteArray())
                if (sistem.length() > PARCA * 4) kapat()
            } catch (_: Exception) {
            }
        }
    }

    /** Acik dosyalari gonderilmeye hazir hale getirir. */
    fun parcala(bitince: () -> Unit = {}) = is_.execute { kapat(); bitince() }

    private fun kapat() {
        runCatching { akis?.close() }; akis = null
        runCatching { sistemAkis?.close() }; sistemAkis = null
        sikistir(acik, "olay", "jsonl")
        sikistir(sistem, "sistem", "txt")
        sinirla()
    }

    private fun sikistir(f: File, ad: String, uzanti: String) {
        if (!f.exists() || f.length() == 0L) return
        try {
            val hedef = File(bekleyenKlasor, "${damga()}-$ad.$uzanti.gz")
            val gecici = File(bekleyenKlasor, hedef.name + ".tmp")
            GZIPOutputStream(FileOutputStream(gecici)).use { g -> f.inputStream().use { it.copyTo(g) } }
            if (gecici.renameTo(hedef)) f.delete()
        } catch (_: Exception) {
        }
    }

    /** Bekleyen butun parcalari tek dosyada toplar; depoya tek seferde gider. */
    fun paket(): File? {
        // Buyuk paket bellegi zorlar; on bes megabaytta bolunur.
        var t = 0L
        val l = bekleyenler().takeWhile { f -> (t == 0L || t + f.length() < 15L * 1024 * 1024).also { t += f.length() } }
        if (l.isEmpty()) return null
        val gecici = File(bekleyenKlasor, "${damga()}-paket.zip.tmp")
        java.util.zip.ZipOutputStream(FileOutputStream(gecici)).use { z -> z.setLevel(0); for (f in l) { z.putNextEntry(java.util.zip.ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() } }
        val hedef = File(bekleyenKlasor, gecici.name.removeSuffix(".tmp"))
        return if (gecici.renameTo(hedef)) { l.forEach { it.delete() }; hedef } else null
    }

    fun paketler(): List<File> = bekleyenKlasor.listFiles { f -> f.name.endsWith(".zip") }?.sortedBy { it.name } ?: emptyList()

    /** Kendi ekranimizin goruntusu; telefon sayfalari hic alinmaz. */
    fun goruntu(ad: String, b: android.graphics.Bitmap) = is_.execute {
        runCatching { val g = File(bekleyenKlasor, "${damga()}-ekran-$ad.webp.gz.tmp"); GZIPOutputStream(FileOutputStream(g)).use { b.compress(@Suppress("DEPRECATION") android.graphics.Bitmap.CompressFormat.WEBP, 70, it) }; g.renameTo(File(bekleyenKlasor, g.name.removeSuffix(".tmp"))) }
    }

    fun metinDosyasi(ad: String, icerik: String) {
        val gecici = File(bekleyenKlasor, "${damga()}-$ad.gz.tmp")
        GZIPOutputStream(FileOutputStream(gecici)).use { it.write(icerik.toByteArray()) }
        gecici.renameTo(File(bekleyenKlasor, gecici.name.removeSuffix(".tmp")))
    }

    fun bekleyenler(): List<File> =
        bekleyenKlasor.listFiles { f -> f.name.endsWith(".gz") }?.sortedBy { it.name } ?: emptyList()

    private fun sinirla() {
        val l = bekleyenler().toMutableList()
        var toplam = l.sumOf { it.length() }
        while (toplam > KAPASITE && l.isNotEmpty()) l.removeAt(0).let { toplam -= it.length(); it.delete() }
    }

    private fun damga() = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
    fun zaman(ms: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date(ms))
}
