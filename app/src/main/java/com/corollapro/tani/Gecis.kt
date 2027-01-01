package com.corollapro.tani

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

enum class Yon { CARPLAY, INTERNET }

/** CarPlay ile internet arasinda tek dokunusla gecis. Ekranin tek Wi-Fi karti ikisini ayni anda tasiyamaz. */
object Gecis {
    private var is_: Job? = null
    private var kontakIsi = false

    private fun tercih(c: Context) = c.getSharedPreferences("tercih", Context.MODE_PRIVATE)
    fun seciliTelefon(c: Context): String? = tercih(c).getString("telefon", null)
    fun telefonSec(c: Context, adres: String) = tercih(c).edit().putString("telefon", adres).apply()
    fun telefonlar(c: Context): List<EsliTelefon> = runCatching {
        val a = JSONArray(tercih(c).getString("telefonlar", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).run { EsliTelefon(getString("a"), getString("n")) } }
    }.getOrDefault(emptyList())

    private fun sakla(c: Context, l: List<EsliTelefon>) {
        if (l.isNotEmpty()) tercih(c).edit().putString("telefonlar", JSONArray(l.map { JSONObject().put("a", it.adres).put("n", it.ad) }).toString()).apply()
    }

    /** Secilen telefon listedeyse o, degilse modulun ilk siradaki telefonu. */
    fun hedef(liste: List<EsliTelefon>, secili: String?): EsliTelefon? = liste.firstOrNull { it.adres == secili } ?: liste.firstOrNull()

    private fun aramada(c: Context) = (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_RINGTONE }

    fun baslat(c: Context, k: CoroutineScope, yon: Yon, kontakta: Boolean) {
        if (yon == Yon.CARPLAY && Durum.akis.value.gecis == Yon.CARPLAY && (kontakta || !kontakIsi)) return
        kontakIsi = kontakta
        is_?.cancel()
        is_ = k.launch { if (yon == Yon.CARPLAY) carplay(c, kontakta) else internet(c) }
    }

    fun telefonlariTazele(c: Context, k: CoroutineScope) {
        if (is_?.isActive == true) return
        is_ = k.launch {
            val m = BtModul.ac() ?: return@launch
            try { m.sor(); withTimeoutOrNull(1500) { m.telefonlar.first { it.isNotEmpty() } }; delay(300); sakla(c, m.telefonlar.value) } finally { m.kapat() }
            Durum.ekran { copy(telefonSurum = telefonSurum + 1) }
        }
    }

    private suspend fun carplay(c: Context, kontakta: Boolean) {
        val t0 = SystemClock.elapsedRealtime()
        fun gecen() = SystemClock.elapsedRealtime() - t0
        fun d() = Durum.akis.value
        fun bagli() = d().kontaklar.lastOrNull()?.bagli == true
        fun bulundu() = d().telefonBulunduMs >= t0
        suspend fun bekle(ms: Long, f: () -> Boolean): Boolean { val son = gecen() + ms; while (gecen() < son) { if (f()) return true; delay(100) }; return f() }
        if (bagli()) return
        Durum.ekran { copy(gecis = Yon.CARPLAY, yansitma = false, gecisOlmadi = false, hata = null) }
        var modul: BtModul? = null
        var deneme = 0
        try {
            if (Bekci.wifiAcikMi(c)) { Bekci.wifiAc(c, false); bekle(3_000) { !Bekci.wifiAcikMi(c) } }
            val wifiMs = gecen()
            if (Karar.kipYanlis(d().zlinkKip)) { bekle(3_000) { d().zlinkOnde }; delay(500); YansitmaYardimci.oynat(c, "carplay") { !Karar.kipYanlis(d().zlinkKip) } }
            // ZLink'in telefonu dinlemeye baslamasi icin kisa sure; kontakta modul zaten kendisi baglanmayi dener.
            bekle(if (kontakta) 5_000 else 1_000) { bulundu() || bagli() }
            val bilinen = hedef(telefonlar(c), seciliTelefon(c))
            while (bilinen != null && deneme < 3 && !bulundu() && !bagli() && gecen() < 60_000) {
                if (d().geriVites || aramada(c)) { delay(500); continue }
                deneme++
                Kayitci.olay("gecis_baglan", "deneme" to deneme, "telefon" to Maske.iz(bilinen.adres), "ms" to gecen())
                // Telefon zaten bagliysa ZLink gormeyebilir; ikinci denemede baglanti tazelenir.
                if (deneme > 1) { BtModul.sessiz { kes() }; delay(1_000) }
                if (!BtModul.sessiz { baglan(bilinen.adres) }) break
                bekle(if (deneme == 1) 6_500 else 9_000) { bulundu() || bagli() }
            }
            if (bilinen == null && !bulundu() && !bagli()) modul = BtModul.ac()
            modul?.let { m ->
                m.sor()
                withTimeoutOrNull(1_500) { m.telefonlar.first { it.isNotEmpty() } }
                delay(250)
                sakla(c, m.telefonlar.value)
                val t = hedef(m.telefonlar.value.ifEmpty { telefonlar(c) }, seciliTelefon(c))
                while (t != null && deneme < 3 && !bulundu() && !bagli()) {
                    if (d().geriVites || aramada(c) || m.durum.value == Bag.ARAMADA) { delay(1_000); if (gecen() > 60_000) break; continue }
                    if (m.durum.value == Bag.BAGLANIYOR && bekle(5_000) { bulundu() || m.durum.value != Bag.BAGLANIYOR } && bulundu()) break
                    if (m.durum.value == Bag.BAGLI) {
                        // Telefon bagli ama ZLink gormediyse baglanti tazelenir.
                        if (bekle(2_500) { bulundu() || bagli() }) break
                        m.kes(); bekle(2_500) { m.durum.value == Bag.KOPUK }; delay(400)
                    }
                    deneme++
                    Kayitci.olay("gecis_baglan", "deneme" to deneme, "telefon" to Maske.iz(t.adres), "ms" to gecen())
                    m.baglan(t.adres)
                    bekle(9_000) { bulundu() || bagli() }
                }
            }
            val oldu = bekle(if (bulundu()) 20_000 else if (deneme == 0) 15_000 else 1_000) { bagli() }
            Kayitci.olay("gecis_carplay", "oldu" to oldu, "ms" to gecen(), "wifiMs" to wifiMs, "deneme" to deneme, "modul" to (modul != null), "kontakta" to kontakta, "esli" to (modul?.telefonlar?.value?.size ?: -1))
            Durum.ekran { copy(gecisOlmadi = !oldu) }
        } finally {
            modul?.kapat()
            Durum.ekran { if (gecis == Yon.CARPLAY) copy(gecis = null) else this }
        }
    }

    /** ZLink'i yansitma kipine alir ve Wi-Fi'i acar. Yol bilinmiyorsa secimi kullanici yapar, uygulama ogrenir. */
    fun yansit(c: Context, k: CoroutineScope) {
        is_?.cancel()
        is_ = k.launch {
            Durum.ekran { copy(yansitma = true, gecis = null, gecisOlmadi = false, hata = null) }
            fun yansitmada() = Karar.kipYanlis(Durum.akis.value.zlinkKip)
            for (i in 1..30) { if (Durum.akis.value.zlinkOnde) break; delay(100) }
            delay(500)
            val kendi = yansitmada() || YansitmaYardimci.oynat(c, "mirror") { yansitmada() }
            for (i in 1..600) { if (yansitmada() || !Durum.akis.value.yansitma) break; delay(100) }
            val wifi = yansitmada() && Durum.akis.value.yansitma && Internet.wifiAc(c)
            Kayitci.olay("yansit", "kendi" to kendi, "kip" to Durum.akis.value.zlinkKip, "wifi" to wifi)
        }
    }

    private suspend fun internet(c: Context) {
        val t0 = SystemClock.elapsedRealtime()
        Durum.ekran { copy(gecis = Yon.INTERNET, gecisOlmadi = false, hata = null) }
        try {
            Internet.wifiAc(c)
            val oldu = Internet.bekle(c, 40_000)
            Kayitci.olay("gecis_internet", "oldu" to oldu, "ms" to SystemClock.elapsedRealtime() - t0)
            if (!oldu) Durum.ekran { copy(hata = Internet.YOK) }
        } finally {
            Durum.ekran { if (gecis == Yon.INTERNET) copy(gecis = null) else this }
        }
    }
}
