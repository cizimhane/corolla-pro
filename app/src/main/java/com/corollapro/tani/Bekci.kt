package com.corollapro.tani

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings

/** CarPlay'in onundeki bilinen engelleri kaldirir. Sistem uygulamalarini silmez, kapatmaz. */
object Bekci {
    private fun tercih(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
    fun wifiKapatAcik(c: Context) = tercih(c).getBoolean("wifiKapat", true)
    fun pencereGizleAcik(c: Context) = tercih(c).getBoolean("pencereGizle", true)
    fun wifiKapatAyarla(c: Context, v: Boolean) = tercih(c).edit().putBoolean("wifiKapat", v).apply()
    fun pencereGizleAyarla(c: Context, v: Boolean) { tercih(c).edit().putBoolean("pencereGizle", v).apply(); pencereleriUygula(c) }

    private fun wifi(c: Context) = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    @Suppress("DEPRECATION")
    fun wifiAc(c: Context, acik: Boolean): Boolean = runCatching { wifi(c).setWifiEnabled(acik) }.getOrDefault(false)
    fun wifiAcikMi(c: Context) = runCatching { wifi(c).isWifiEnabled }.getOrDefault(false)

    /** Kontagin basinda bir kez: ekranin tek Wi-Fi karti CarPlay'e kalsin. */
    fun kontakBasi(c: Context) {
        Durum.ekran { copy(yansitma = false) }
        if (!wifiKapatAcik(c) || !wifiAcikMi(c)) return
        Kayitci.olay("bekci_wifi", "kapatildi" to wifiAc(c, false))
    }

    fun guvenliYazma(c: Context) = c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** "... durduruldu" pencerelerini Android'in kendi ayariyla gizler; tercih kapaninca eski haline doner. */
    fun pencereleriUygula(c: Context) {
        val istenen = if (pencereGizleAcik(c)) 1 else 0
        val simdi = Settings.Global.getInt(c.contentResolver, GIZLE, 0)
        if (simdi == istenen) return
        val oldu = guvenliYazma(c) && runCatching { Settings.Global.putInt(c.contentResolver, GIZLE, istenen) }.getOrDefault(false)
        Kayitci.olay("bekci_pencere", "istenen" to istenen, "oldu" to oldu)
    }

    fun uygulamaAyari(c: Context, paket: String) = runCatching {
        c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$paket")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun ac(c: Context, paket: String): Boolean = runCatching {
        c.startActivity(c.packageManager.getLaunchIntentForPackage(paket)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    private const val GIZLE = "hide_error_dialogs"
    const val GMS = "com.google.android.gms"
}

/** Kisa surede art arda coken uygulamayi yakalar. */
class CokmeSayaci(private val esik: Int = 4, private val pencereMs: Long = 60_000) {
    private val anlar = HashMap<String, ArrayDeque<Long>>()
    @Synchronized
    fun ekle(paket: String, ms: Long): Boolean {
        val q = anlar.getOrPut(paket) { ArrayDeque() }
        q.addLast(ms)
        while (q.isNotEmpty() && ms - q.first() > pencereMs) q.removeFirst()
        return q.size >= esik
    }
}

enum class Uyari { KIP, WIFI, GMS }

object Karar {
    private val yansitma = Regex("mirror|airplay|dlna|hicar|carlife", RegexOption.IGNORE_CASE)
    /** Yansitma kiplerinde CarPlay kurulmaz. Android Auto ve bilinmeyen kiplerde uyari verilmez. */
    fun kipYanlis(kip: String?) = kip != null && yansitma.containsMatchIn(kip)

    fun uyari(bagli: Boolean, kip: String?, wifiAcik: Boolean, gmsBozuk: Boolean): Uyari? = when {
        bagli -> null
        kipYanlis(kip) -> Uyari.KIP
        wifiAcik -> Uyari.WIFI
        gmsBozuk -> Uyari.GMS
        else -> null
    }

    /** Turkiye icin yaklasik gun dogumu ve batimi; konum gerektirmez. Saatler UTC+3. */
    fun gunduzMu(yilinGunu: Int, saat: Double): Boolean {
        val e = Math.toRadians(39.0)
        val d = Math.toRadians(-23.44 * Math.cos(2 * Math.PI * (yilinGunu + 10) / 365.0))
        val yari = Math.toDegrees(Math.acos((-Math.tan(e) * Math.tan(d)).coerceIn(-1.0, 1.0))) / 15
        val ogle = 12.75
        return saat in (ogle - yari)..(ogle + yari)
    }
}
