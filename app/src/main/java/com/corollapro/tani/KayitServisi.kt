package com.corollapro.tani

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.GnssStatus
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address

/** Kontak boyunca arka planda calisir; hicbir ekranin ustune pencere acmaz. */
class KayitServisi : Service() {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sistem by lazy { SistemKaydi(
            this,
            { p -> if (!Izinler.kullanim(this)) ondeDegisti(p, null, SystemClock.elapsedRealtime(), System.currentTimeMillis()) },
            { bagli, duvar ->
                val an = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - duvar)
                Durum.degistir(this) { if (an >= (simdiki?.basMs ?: 0)) carplay(bagli, an, "gecmis") }
            },
            { paket ->
                if (cokmeler.ekle(paket, SystemClock.elapsedRealtime()) && paket.startsWith(Bekci.GMS) && !Durum.akis.value.gmsBozuk) {
                    Kayitci.olay("bekci_gms", "paket" to paket)
                    Durum.ekran { copy(gmsBozuk = true) }
                }
            },
            { geriDegisti(it, "kayit") },
        )
    }
    private val cokmeler = CokmeSayaci()
    private val perde by lazy { Perde(this) }
    private val geri = GeriVites { geriDegisti(it, "denetleyici") }

    private fun geriDegisti(geride: Boolean, kaynak: String) {
        if (Durum.akis.value.geriVites == geride) return
        Kayitci.olay("geri_vites", "geride" to geride, "kaynak" to kaynak)
        Durum.ekran { copy(geriVites = geride) }
        Ses.geriVites(this, kapsam, geride)
    }
    private val gonderici by lazy { Gonderici(this, (application as TaniUygulamasi).gitHub) }
    private var kuruldu = false
    @Volatile private var onPlan = ""
    private val baglar = ArrayList<BroadcastReceiver>()
    private var agDinleyici: ConnectivityManager.NetworkCallback? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, b: Int, no: Int): Int {
        startForeground(1, bildirim())
        if (!kuruldu) { kuruldu = true; kur(i?.getStringExtra("neden") ?: "yeniden") }
        sistem.basla()
        when (i?.action) {
            GONDER -> kapsam.launch(Dispatchers.IO) { gonderici.wifiIleGonder() }
            CARPLAY -> Gecis.baslat(this, kapsam, Yon.CARPLAY, false)
            KONTAK_CARPLAY -> Gecis.baslat(this, kapsam, Yon.CARPLAY, true)
            INTERNET -> Gecis.baslat(this, kapsam, Yon.INTERNET, false)
            YANSIT -> Gecis.yansit(this, kapsam)
            TELEFONLAR -> Gecis.telefonlariTazele(this, kapsam)
        }
        return START_STICKY
    }

    private fun bildirim(): Notification {
        val y = getSystemService(NotificationManager::class.java)
        y.createNotificationChannel(NotificationChannel("kayit", "Kayıt", NotificationManager.IMPORTANCE_LOW))
        val p = PendingIntent.getActivity(this, 0, Intent(this, AnaEkran::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "kayit").setSmallIcon(R.drawable.ic_bildirim)
            .setContentTitle("Corolla Pro").setContentText("Kontak kaydı açık").setContentIntent(p).setOngoing(true).build()
    }

    private fun kur(neden: String) {
        val kontak = Durum.nabiz(this)
        Kayitci.olay("servis_basladi", "neden" to neden, "acilistanMs" to SystemClock.elapsedRealtime())
        Durum.ekran { copy(servis = true, zlinkSurum = runCatching { packageManager.getPackageInfo(ZLINK, 0).versionName }.getOrNull()) }
        if (kontak != null) Bekci.kontakBasi(this)
        Bekci.pencereleriUygula(this)
        agiDinle(); yayinlariDinle()
        geri.basla()
        Ses.basla()
        perde.basla(kapsam)
        kapsam.launch(Dispatchers.IO) {
            // Kontagin ilk saniyeleri CarPlay'in; agir isler sonra baslar.
            delay(if (kontak != null) 20_000 else 3_000)
            val a = getSharedPreferences("cihaz", MODE_PRIVATE)
            val anahtar = "${BuildConfig.VERSION_CODE}-${Izinler.kullanim(this@KayitServisi)}-${SistemKaydi.izinVar(this@KayitServisi)}-${Build.DISPLAY}"
            if (a.getString("son", "") != anahtar) {
                runCatching { Kayitci.metinDosyasi("cihaz.json", CihazBilgisi.topla(this@KayitServisi)) }.onSuccess { a.edit().putString("son", anahtar).apply() }
            }
        }
        kapsam.launch { nabizDongusu() }
        kapsam.launch { onPlanDongusu() }
        kapsam.launch { olcumDongusu() }
        kapsam.launch(Dispatchers.IO) { while (isActive) { delay(45_000); gonderici.gonder(false) } }
        gpsOlc()
    }

    private suspend fun nabizDongusu() {
        while (true) { delay(10_000); if (Durum.nabiz(this) != null) { Bekci.kontakBasi(this); gpsOlc() } }
    }

    // --- Ag ---
    private fun agiDinle() {
        val y = getSystemService(ConnectivityManager::class.java)
        val d = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n: Network) = Kayitci.olay("ag_geldi", "ag" to n.toString())
            override fun onLost(n: Network) {
                Kayitci.olay("ag_gitti", "ag" to n.toString(), "zlinkOnde" to (onPlan == ZLINK))
                Durum.ekran { copy(iphoneAgi = false, internet = false) }
                Durum.degistir(this@KayitServisi) { ag(false, it) }
            }

            override fun onLinkPropertiesChanged(n: Network, l: LinkProperties) {
                val iphone = iphoneAgi(l)
                Kayitci.olay("ag_adres", "ag" to n.toString(), "arayuz" to l.interfaceName, "iphoneAgi" to iphone)
                Durum.ekran { copy(iphoneAgi = iphone) }
                Durum.degistir(this@KayitServisi) { ag(iphone, it) }
            }

            private var son = ""
            override fun onCapabilitiesChanged(n: Network, k: NetworkCapabilities) {
                val internet = k.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val tur = when {
                    k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                    k.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "bluetooth"
                    k.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "hucresel"
                    else -> "diger"
                }
                Durum.ekran { copy(internet = internet) }
                "$n$internet$tur".let { if (it != son) { son = it; Kayitci.olay("ag_durum", "ag" to n.toString(), "tur" to tur, "internet" to internet) } }
            }
        }
        // Kontakta ag yoksa "iPhone agina bagli degil" bilgisi de kaydedilsin.
        if (y.activeNetwork == null) Durum.degistir(this) { ag(false, it) }
        y.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), d)
        agDinleyici = d
    }

    // --- Yayinlar ---
    private fun dinle(vararg eylem: String, f: (Intent) -> Unit) {
        val a = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { runCatching { f(i) } }
        }
        registerReceiver(a, IntentFilter().apply { eylem.forEach { addAction(it) } })
        baglar += a
    }

    @Suppress("DEPRECATION")
    private fun ekler(i: Intent): String = i.extras?.let { b -> b.keySet().joinToString("; ") { k -> if (Maske.ekGizli(k)) "$k=<gizli>" else "$k=${b.get(k)}" } }.orEmpty().take(800)

    @Suppress("DEPRECATION")
    private fun yayinlariDinle() {
        dinle("$ZLINK.action.BACKCAR_START", "$ZLINK.action.BACKCAR_STOP") { i ->
            geriDegisti(i.action!!.endsWith("START"), "yayin")
        }
        dinle(ZLINK, "$ZLINK.action.STATUS", "zjinnova.android.intent.action.ZLINK_STATUS") { i ->
            Kayitci.olay("zlink_yayin", "eylem" to i.action, "ekler" to ekler(i))
            val d = i.extras?.keySet().orEmpty().mapNotNull { k -> i.extras?.get(k)?.toString() }
            i.getStringExtra("phoneMode")?.takeIf { it.isNotBlank() }?.let { Durum.kip(this, it) }
            when (i.getStringExtra("status")) {
                "MAIN_AUDIO_START" -> { Durum.ekran { copy(zlinkSes = true) }; Radyo.baskaSes() }
                "MAIN_AUDIO_STOP" -> Durum.ekran { copy(zlinkSes = false) }
                "PHONE_CALL_ON", "PHONE_RING_ON" -> Durum.ekran { copy(arama = true) }
                "PHONE_CALL_OFF", "PHONE_RING_OFF", "DISCONNECT" -> Durum.ekran { copy(arama = false, zlinkSes = if (i.getStringExtra("status") == "DISCONNECT") false else zlinkSes) }
            }
            if ("ACTION_ZJ_PHONEFOUND" in d) Durum.ekran { copy(telefonBulunduMs = SystemClock.elapsedRealtime()) }
            val yansitma = Karar.kipYanlis(Durum.akis.value.zlinkKip)
            KontakDefteri.zlinkDurumu(d)?.let { b ->
                // Yansitma baglantisi CarPlay sayilmaz.
                if (yansitma && b) Durum.ekran { copy(yansiyor = true) }
                else { Durum.ekran { copy(yansiyor = false) }; Durum.degistir(this) { carplay(b, it, "yayin") } }
            }
        }
        dinle(Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_SHUTDOWN, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED) {
            Kayitci.olay("guc", "eylem" to it.action); Durum.nabiz(this)
        }
        dinle(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) { Kayitci.olay("saat_degisti", "eylem" to it.action) }
        dinle("android.intent.action.ACC_ON", "android.intent.action.ACC_OFF", "com.ts.main.ACC_ON", "com.ts.main.ACC_OFF", "com.unisoc.intent.action.ACC_ON", "com.unisoc.intent.action.ACC_OFF") {
            Kayitci.olay("acc", "eylem" to it.action, "ekler" to ekler(it))
        }
        dinle("android.net.wifi.WIFI_STATE_CHANGED", "android.net.wifi.WIFI_AP_STATE_CHANGED", "android.net.wifi.p2p.STATE_CHANGED", "android.net.wifi.p2p.CONNECTION_STATE_CHANGE") { i ->
            when (i.action) {
                "android.net.wifi.WIFI_STATE_CHANGED" -> Durum.ekran { copy(wifiAcik = i.getIntExtra("wifi_state", 1) in 2..3) }
                "android.net.wifi.WIFI_AP_STATE_CHANGED" -> Durum.ekran { copy(apAcik = i.getIntExtra("wifi_state", 11) in 12..13) }
            }
            Kayitci.olay("wifi", "eylem" to i.action?.substringAfterLast('.'), "durum" to i.getIntExtra("wifi_state", -1), "onceki" to i.getIntExtra("previous_wifi_state", -1), "p2p" to i.getIntExtra("wifi_p2p_state", -1))
        }
        dinle(
            BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
            "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED", "android.bluetooth.headsetclient.profile.action.CONNECTION_STATE_CHANGED",
        ) { i ->
            val c = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            val telefon = runCatching { c?.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PHONE }.getOrDefault(false)
            Kayitci.olay(
                "bluetooth", "eylem" to i.action?.removePrefix("android.bluetooth."), "telefon" to telefon, "cihaz" to c?.address?.let { Maske.iz(it) },
                "durum" to i.getIntExtra("android.bluetooth.profile.extra.STATE", i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)),
            )
            if (telefon && i.action == BluetoothDevice.ACTION_ACL_CONNECTED) Durum.degistir(this) { telefon(it) }
        }
        dinle("android.hardware.usb.action.USB_DEVICE_ATTACHED", "android.hardware.usb.action.USB_DEVICE_DETACHED", "android.hardware.usb.action.USB_STATE") {
            if (it.action!!.endsWith("TACHED")) Durum.ekran { copy(usbBagli = it.action!!.endsWith("ATTACHED") && !it.action!!.endsWith("DETACHED")) }
            Kayitci.olay("usb", "eylem" to it.action?.substringAfterLast('.'), "bagli" to it.getBooleanExtra("connected", false))
        }
        val paketler = IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package") }
        val a = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = Kayitci.olay("paket", "eylem" to i.action?.substringAfterLast('.'), "paket" to i.data?.schemeSpecificPart)
        }
        registerReceiver(a, paketler); baglar += a
    }

    // --- On plandaki uygulama ---
    /** Kullanim erisimi yoksa ayni bilgi sistem kaydindan gelir. */
    @Synchronized
    private fun ondeDegisti(paket: String, ekran: String?, gecenMs: Long, duvarMs: Long) {
        if (paket != onPlan) Kayitci.olay("on_plan", "paket" to paket, "ekran" to ekran, "an" to Kayitci.zaman(duvarMs))
        onPlan = paket
        Durum.ekran { copy(zlinkOnde = paket == ZLINK) }
        if (paket == ZLINK) Durum.degistir(this) { if (gecenMs >= (simdiki?.basMs ?: 0)) zlinkOnde(gecenMs) }
    }

    private suspend fun onPlanDongusu() {
        val y = getSystemService(UsageStatsManager::class.java)
        var son = System.currentTimeMillis() - SystemClock.elapsedRealtime().coerceAtMost(120_000)
        while (true) {
            if (Izinler.kullanim(this)) runCatching {
                val simdi = System.currentTimeMillis()
                val o = y.queryEvents(son, simdi)
                val e = UsageEvents.Event()
                while (o.hasNextEvent()) {
                    o.getNextEvent(e)
                    @Suppress("DEPRECATION")
                    if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.packageName != null) {
                        ondeDegisti(e.packageName, e.className, SystemClock.elapsedRealtime() - (simdi - e.timeStamp).coerceAtLeast(0), e.timeStamp)
                    }
                }
                son = simdi
            }
            delay(3_000)
        }
    }

    // --- Olcumler ---
    private suspend fun olcumDongusu() {
        while (true) {
            val m = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
            val p = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            Kayitci.olay(
                "olcum", "bosRamMb" to (m.availMem shr 20), "dusukRam" to m.lowMemory,
                "isi" to if (Build.VERSION.SDK_INT >= 29) getSystemService(PowerManager::class.java).currentThermalStatus else -1,
                "gerilimMv" to p?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1), "pilIsi" to p?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1),
            )
            delay(60_000)
        }
    }

    /** Kontagin ilk uc dakikasinda yalnizca uydu sayisi ve dogruluk olculur; konum kaydedilmez. */
    @SuppressLint("MissingPermission")
    private fun gpsOlc() {
        if (!Izinler.konum(this)) return
        val y = getSystemService(LocationManager::class.java)
        val el = Handler(Looper.getMainLooper())
        el.post {
            runCatching {
                if (LocationManager.GPS_PROVIDER !in y.allProviders) return@post
                var sonYazma = 0L
                var ilk = false
                val bas = SystemClock.elapsedRealtime()
                val uydu = object : GnssStatus.Callback() {
                    override fun onSatelliteStatusChanged(s: GnssStatus) {
                        val t = SystemClock.elapsedRealtime()
                        if (t - sonYazma < 15_000) return
                        sonYazma = t
                        Kayitci.olay("gps", "gorunen" to s.satelliteCount, "kullanilan" to (0 until s.satelliteCount).count { s.usedInFix(it) })
                    }
                }
                val konum = LocationListener { k ->
                    if (!ilk) { ilk = true; Kayitci.olay("gps_kilit", "sn" to (SystemClock.elapsedRealtime() - bas) / 1000, "dogrulukM" to k.accuracy.toInt()) }
                }
                y.registerGnssStatusCallback(uydu, el)
                y.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5_000L, 0f, konum, Looper.getMainLooper())
                el.postDelayed({ y.unregisterGnssStatusCallback(uydu); y.removeUpdates(konum); if (!ilk) Kayitci.olay("gps_kilit_yok") }, 180_000)
            }
        }
    }

    override fun onDestroy() {
        baglar.forEach { runCatching { unregisterReceiver(it) } }
        agDinleyici?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        sistem.durdur(); kapsam.cancel(); geri.dur(); Ses.dur(); perde.bitir()
        Durum.ekran { copy(servis = false) }
        super.onDestroy()
    }

    companion object {
        const val GONDER = "gonder"
        const val CARPLAY = "carplay"
        const val KONTAK_CARPLAY = "kontak_carplay"
        const val INTERNET = "internet"
        const val TELEFONLAR = "telefonlar"
        const val YANSIT = "yansit"

        fun baslat(c: Context, neden: String, eylem: String? = null) {
            val i = Intent(c, KayitServisi::class.java).putExtra("neden", neden).setAction(eylem)
            runCatching { c.startForegroundService(i) }
        }

        /** iPhone kisisel erisim noktasi her zaman 172.20.10.0/28 agini dagitir. */
        fun iphoneAgi(l: LinkProperties) = l.linkAddresses.any { a -> (a.address as? Inet4Address)?.hostAddress?.startsWith("172.20.10.") == true }
    }
}
