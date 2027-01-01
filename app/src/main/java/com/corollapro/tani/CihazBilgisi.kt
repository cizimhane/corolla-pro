package com.corollapro.tani

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.view.WindowManager
import org.json.JSONArray
import org.json.JSONObject

const val ZLINK = "com.zjinnova.zlink"

/** Ekranin donanim ve yazilim kunyesi. Seri no, MAC ve benzeri kimlikler alinmaz. */
object CihazBilgisi {
    fun topla(c: Context): String {
        val j = JSONObject()
        fun bolum(ad: String, f: () -> Any?) = j.put(ad, try { f() ?: JSONObject.NULL } catch (e: Exception) { "okunamadi: ${e.javaClass.simpleName}" })

        bolum("uygulama") { BuildConfig.VERSION_NAME }
        bolum("cihaz") {
            JSONObject().put("marka", Build.BRAND).put("model", Build.MODEL).put("urun", Build.PRODUCT).put("kart", Build.BOARD)
                .put("donanim", Build.HARDWARE).put("yonga", if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "")
                .put("android", Build.VERSION.RELEASE).put("api", Build.VERSION.SDK_INT).put("yama", Build.VERSION.SECURITY_PATCH)
                .put("yazilim", Build.DISPLAY).put("abi", JSONArray(Build.SUPPORTED_ABIS.toList()))
        }
        bolum("ekran") {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION") (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.let { d ->
                @Suppress("DEPRECATION") d.getRealMetrics(m)
                JSONObject().put("en", m.widthPixels).put("boy", m.heightPixels).put("dpi", m.densityDpi).put("hz", d.refreshRate.toDouble())
                    .put("yaziOlcegi", c.resources.configuration.fontScale.toDouble())
            }
        }
        bolum("bellek") {
            val m = ActivityManager.MemoryInfo().also { (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
            val s = StatFs(Environment.getDataDirectory().path)
            JSONObject().put("ramMb", m.totalMem shr 20).put("bosRamMb", m.availMem shr 20).put("alanMb", s.totalBytes shr 20).put("bosAlanMb", s.availableBytes shr 20)
        }
        bolum("ayarlar") {
            val g = c.contentResolver
            JSONObject()
                .put("gelistirici", Settings.Global.getInt(g, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, -1))
                .put("adb", Settings.Global.getInt(g, Settings.Global.ADB_ENABLED, -1))
                .put("adbKablosuz", Settings.Global.getInt(g, "adb_wifi_enabled", -1))
                .put("acilisSayisi", Settings.Global.getInt(g, Settings.Global.BOOT_COUNT, -1))
                .put("pilKisitsiz", (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName))
                .put("kayitOkuma", SistemKaydi.izinVar(c))
                .put("kullanimErisimi", Izinler.kullanim(c))
                .put("gelistiriciEkrani", Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).resolveActivity(c.packageManager)?.flattenToShortString() ?: "yok")
        }
        bolum("anaEkran") {
            c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.let { it.packageName + "/" + it.name }
        }
        bolum("sensorler") {
            JSONArray((c.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getSensorList(Sensor.TYPE_ALL).map { "${it.stringType} | ${it.name} | ${it.vendor}" })
        }
        bolum("ozellikler") { JSONArray(c.packageManager.systemAvailableFeatures.mapNotNull { it.name }.sorted()) }
        bolum("bluetooth") {
            // OBD icin: bu ekranda Android'in kendi Bluetooth'u var mi? Adres ve ad alinmaz.
            @Suppress("DEPRECATION") val a = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
            JSONObject().put("var", a != null).put("acik", runCatching { a?.isEnabled }.getOrNull() ?: false).put("eslesmis", runCatching { a?.bondedDevices?.size }.getOrNull() ?: -1)
        }
        bolum("usb") { JSONArray((c.getSystemService(Context.USB_SERVICE) as android.hardware.usb.UsbManager).deviceList.values.map { "%04x:%04x %s".format(it.vendorId, it.productId, it.productName ?: "") }) }
        bolum("aracAyarlari") { paket(c, "com.dofun.carsetting") }
        bolum("geriUygulamasi") { paket(c, "com.tw.reverse") }
        bolum("acilisUygulamasi") { paket(c, "com.tw.bootanimation") }
        bolum("zlink") { paket(c, ZLINK) }
        bolum("uygulamalar") {
            JSONArray(c.packageManager.getInstalledPackages(0).sortedBy { it.packageName }.map {
                val sistem = (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0
                @Suppress("DEPRECATION") "${it.packageName} ${it.versionName} (${it.versionCode})${if (sistem) " sistem" else ""}"
            })
        }
        bolum("izinler") {
            val p = c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_PERMISSIONS)
            JSONArray(p.requestedPermissions.orEmpty().filterIndexed { n, _ -> p.requestedPermissionsFlags!![n] and android.content.pm.PackageInfo.REQUESTED_PERMISSION_GRANTED != 0 }.map { it.substringAfterLast('.') } + if (Settings.System.canWrite(c)) listOf("ayar_yazma") else emptyList())
        }
        bolum("ekranAyarlari") {
            // Geri vites sesi ve ZLink turunun nerede tutuldugunu gormek icin yalnizca ilgili anahtarlar.
            val sec = Regex("zlink|zj|rever|back_?car|mute|volume|radar|^tw|_tw", RegexOption.IGNORE_CASE)
            JSONArray(listOf("system", "global", "secure").flatMap { t ->
                runCatching {
                    c.contentResolver.query(android.net.Uri.parse("content://settings/$t"), arrayOf("name", "value"), null, null, null)?.use { q ->
                        buildList { while (q.moveToNext()) { val n = q.getString(0).orEmpty(); if (sec.containsMatchIn(n) && !Maske.hassasAnahtar(n)) add("$t/$n=${Maske.metin(q.getString(1).orEmpty().take(60))}") } }
                    }.orEmpty()
                }.getOrDefault(emptyList())
            })
        }
        bolum("sistemOzellikleri") {
            val p = ProcessBuilder("getprop").redirectErrorStream(true).start()
            JSONArray(p.inputStream.bufferedReader().readLines().filter { s ->
                val k = s.substringAfter('[').substringBefore(']')
                !Maske.hassasAnahtar(k) && Regex("^(ro\\.(build|product|board|hardware|soc|vendor|boot\\.hardware|opengl|config)|persist|sys|vendor|init\\.svc|gsm\\.version)").containsMatchIn(k)
            }.map { Maske.metin(it) })
        }
        return j.toString(1)
    }

    private fun paket(c: Context, ad: String): JSONObject {
        val b = PackageManager.GET_ACTIVITIES or PackageManager.GET_RECEIVERS or PackageManager.GET_SERVICES or PackageManager.GET_PERMISSIONS
        val p = c.packageManager.getPackageInfo(ad, b)
        return JSONObject().put("surum", p.versionName).put("hedef", p.applicationInfo?.targetSdkVersion)
            .put("ekranlar", JSONArray(p.activities.orEmpty().map { "${it.name}${if (it.exported) " acik" else ""}" }))
            .put("alicilar", JSONArray(p.receivers.orEmpty().map { "${it.name}${if (it.exported) " acik" else ""}" }))
            .put("servisler", JSONArray(p.services.orEmpty().map { "${it.name}${if (it.exported) " acik" else ""}" }))
            .put("izinler", JSONArray(p.requestedPermissions.orEmpty().toList()))
    }
}
