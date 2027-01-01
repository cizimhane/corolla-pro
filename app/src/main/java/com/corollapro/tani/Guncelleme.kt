package com.corollapro.tani

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class Surum(val kod: Int, val ad: String, val adres: String, val ozet: String, val notlar: String)

object Guncelleme {
    private fun ac(a: String) = (URL(a).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 60_000; useCaches = false }

    /** Yeni surum varsa bilgisini, yoksa null doner. */
    fun denetle(): Surum? {
        val c = ac(BuildConfig.SURUM_ADRESI + "?t=" + System.currentTimeMillis())
        if (c.responseCode != 200) throw IOException("Sürüm bilgisi alınamadı (${c.responseCode})")
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        return Surum(j.getInt("kod"), j.getString("ad"), j.getString("adres"), j.getString("sha256"), j.optString("notlar")).takeIf { it.kod > BuildConfig.VERSION_CODE }
    }

    fun indir(c: Context, s: Surum): File {
        require(s.adres.startsWith("https://")) { "Güvensiz adres" }
        val k = File(c.cacheDir, "guncelleme").apply { deleteRecursively(); mkdirs() }
        val f = File(k, "CorollaTani-${s.ad}.apk")
        ac(s.adres).inputStream.use { g -> f.outputStream().use { g.copyTo(it) } }
        val o = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
        if (!o.equals(s.ozet, true)) { f.delete(); throw IOException("İndirilen dosya bozuk") }
        return f
    }

    fun kur(c: Context, f: File) {
        val u = FileProvider.getUriForFile(c, "${c.packageName}.dosya", f)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
