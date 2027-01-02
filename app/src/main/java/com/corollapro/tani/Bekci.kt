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
        Durum.ekran { copy(yansitma = false, gecisOlmadi = false) }
        if (!wifiKapatAcik(c) || !wifiAcikMi(c)) return
        Kayitci.olay("bekci_wifi", "kapatildi" to wifiAc(c, false))
    }

    /**
     * Kontagin basinda ZLink'i bir kez acar; uretici servisi uykuya girerken onu kapattigi icin
     * ana ekran acmazsa CarPlay kendiliginden baglanmaz. Geri viteste ve aramada acmaz.
     */
    fun carplayBaslat(c: Context, d: Durum.Ekran) {
        val k = d.kontaklar.lastOrNull() ?: return
        val ses = c.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        if (!Karar.carplayAcilsin(k, tercih(c).getString("otoKontak", null), android.os.SystemClock.elapsedRealtime(), d.geriVites, ses.mode != android.media.AudioManager.MODE_NORMAL)) return
        tercih(c).edit().putString("otoKontak", k.no).apply()
        Kayitci.olay("carplay_oto", "oldu" to ac(c, ZLINK))
        KayitServisi.baslat(c, "kontak", KayitServisi.KONTAK_CARPLAY)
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

    /** ZLink'in kendi baglanti sayfasi yerine ana ekrana doner. */
    fun evAc(c: Context) = runCatching { c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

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

enum class Uyari { KIP, TELEFON, WIFI, GMS, SURUM, INTERNET, BAKIM }

object Karar {
    private val yansitma = Regex("mirror|airplay|dlna|hicar|carlife", RegexOption.IGNORE_CASE)
    /** Yansitma kiplerinde CarPlay kurulmaz. Android Auto ve bilinmeyen kiplerde uyari verilmez. */
    fun kipYanlis(kip: String?) = kip != null && yansitma.containsMatchIn(kip)

    fun uyari(bagli: Boolean, kip: String?, wifiAcik: Boolean, gmsBozuk: Boolean, gecisOlmadi: Boolean = false): Uyari? = when {
        bagli -> null
        kipYanlis(kip) -> Uyari.KIP
        gecisOlmadi -> Uyari.TELEFON
        wifiAcik -> Uyari.WIFI
        gmsBozuk -> Uyari.GMS
        else -> null
    }

    /** CarPlay zaten baglanmissa da acilir: uretici servisi kontakta ana ekrani onun onune getirir. */
    fun carplayAcilsin(k: Kontak, sonAcilan: String?, simdiMs: Long, geriVites: Boolean, arama: Boolean) =
        k.no != sonAcilan && simdiMs - k.basMs < 90_000 && !geriVites && !arama

    /** Yolda kendiliginden kopan CarPlay yeniden baglanir; internet, yansitma ya da baska bir secim surerken karisilmaz. */
    fun yenidenBaglan(d: Durum.Ekran, deneme: Int) = deneme < 2 && !d.bagli && d.gecis == null && !d.yansitma && !d.wifiAcik && !d.internet && !d.gonderiliyor &&
        !d.geriVites && !d.arama && (d.zlinkKip == null || d.zlinkKip.contains("carplay", true))

    /** Yansitma bitince CarPlay'e yalnizca surucu hala yansitma sayfasinda ya da ana ekrandaysa donulur. */
    fun yansitmadanDon(d: Durum.Ekran, anaEkranOnde: Boolean) = d.yansitma && !d.yansiyor && !d.bagli && d.gecis == null && !d.geriVites && !d.arama && (d.zlinkOnde || anaEkranOnde)

    /** Baglanti sayfasinin ustu yalnizca baglanti suresince ve ZLink ondeyken kapatilir. */
    fun perde(d: Durum.Ekran, bagli: Boolean, simdiMs: Long, kapatildi: Boolean) =
        !bagli && d.zlinkOnde && !kipYanlis(d.zlinkKip) && !d.geriVites && !d.arama && !d.yansitma && !kapatildi &&
            (d.gecis == Yon.CARPLAY || (d.telefonBulunduMs >= 0 && simdiMs - d.telefonBulunduMs <= 15_000))

    /** Turkiye icin yaklasik gun dogumu ve batimi; konum gerektirmez. Saatler UTC+3. */
    fun gunduzMu(yilinGunu: Int, saat: Double): Boolean {
        val e = Math.toRadians(39.0)
        val d = Math.toRadians(-23.44 * Math.cos(2 * Math.PI * (yilinGunu + 10) / 365.0))
        val yari = Math.toDegrees(Math.acos((-Math.tan(e) * Math.tan(d)).coerceIn(-1.0, 1.0))) / 15
        val ogle = 12.75
        return saat in (ogle - yari)..(ogle + yari)
    }
}
