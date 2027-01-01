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
    fun telefonSec(c: Context, adres: String) = tercih(c).edit().putString("telefon", adres).remove("sonIz").apply()
    fun telefonlar(c: Context): List<EsliTelefon> = runCatching {
        val a = JSONArray(tercih(c).getString("telefonlar", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).run { EsliTelefon(getString("a"), getString("n")) } }
    }.getOrDefault(emptyList())

    private fun sakla(c: Context, l: List<EsliTelefon>) {
        if (l.isNotEmpty()) tercih(c).edit().putString("telefonlar", JSONArray(l.map { JSONObject().put("a", it.adres).put("n", it.ad) }).toString()).apply()
    }

    /** Secilen telefon listedeyse o, degilse modulun ilk siradaki telefonu. */
    fun hedef(liste: List<EsliTelefon>, secili: String?): EsliTelefon? = liste.firstOrNull { it.adres == secili } ?: liste.firstOrNull()

    /** Denenecek telefonlar: gercekten en son baglanan, sonra secilen, sonra digerleri. */
    fun sira(liste: List<EsliTelefon>, sonIz: String?, secili: String?, iz: (String) -> String): List<EsliTelefon> =
        liste.sortedBy { if (sonIz != null && iz(it.adres) == sonIz) 0 else if (it.adres == secili) 1 else 2 }

    fun yayinAdi(c: Context, ad: String) { if (Durum.akis.value.yayinAdi == ad) return; tercih(c).edit().putString("yayinAdi", ad).apply(); Durum.ekran { copy(yayinAdi = ad) } }

    /** Ekran bir telefona baglaninca cagrilir; adresin kendisi degil ozeti saklanir. */
    fun telefonBaglandi(c: Context, adres: String) { val i = Maske.iz(adres); if (tercih(c).getString("sonIz", null) != i) tercih(c).edit().putString("sonIz", i).apply() }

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
            if (Karar.kipYanlis(d().zlinkKip)) {
                bekle(3_000) { d().zlinkOnde }
                // Tur degisince ZLink kendini yeniden baslatir; telefon ondan sonra cagrilir.
                if (YansitmaYardimci.sec(c, false) { !Karar.kipYanlis(d().zlinkKip) }) delay(2_000)
            }
            // ZLink'in telefonu dinlemeye baslamasi icin kisa sure; kontakta modul zaten kendisi baglanmayi dener.
            bekle(if (kontakta) 5_000 else 1_000) { bulundu() || bagli() }
            val adaylar = sira(telefonlar(c), tercih(c).getString("sonIz", null), seciliTelefon(c), Maske::iz)
            val bilinen = adaylar.firstOrNull()
            while (bilinen != null && deneme < 3 && !bulundu() && !bagli() && gecen() < 60_000) {
                if (d().geriVites || aramada(c)) { delay(500); continue }
                deneme++
                // Ilk telefon yanit vermezse digeri denenir: arabada baska bir iPhone olabilir.
                val t = adaylar[(deneme - 1) % adaylar.size]
                Kayitci.olay("gecis_baglan", "deneme" to deneme, "telefon" to Maske.iz(t.adres), "ms" to gecen())
                // Telefon zaten bagliysa ZLink gormeyebilir; ikinci denemede baglanti tazelenir.
                if (deneme > 1) { BtModul.sessiz { kes() }; delay(1_000) }
                if (!BtModul.sessiz { baglan(t.adres) }) break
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

    /**
     * iPhone ekranini yansitma: Wi-Fi acilir (CarPlay birakir), ZLink yansitmaya alinir ve iPhone'da
     * yapilacak tek adim ekranda yazar. Goruntu gelince ya da dokununca yazi kalkar.
     */
    fun yansit(c: Context, k: CoroutineScope) {
        is_?.cancel()
        is_ = k.launch {
            val t0 = SystemClock.elapsedRealtime()
            fun d() = Durum.akis.value
            fun kipte() = Karar.kipYanlis(d().zlinkKip)
            fun rehber(s: String?) = Durum.ekran { copy(rehber = s) }
            suspend fun bekle(ms: Long, f: () -> Boolean): Boolean { var g = 0L; while (g < ms) { if (f()) return true; delay(100); g += 100 }; return f() }
            Durum.ekran { copy(yansitma = true, yansiyor = false, gecis = null, gecisOlmadi = false, hata = null, yayinAdi = yayinAdi ?: tercih(c).getString("yayinAdi", null)) }
            try {
                rehber("Yansıtma hazırlanıyor")
                val wifi = Internet.wifiAc(c)
                bekle(4_000) { d().kontaklar.lastOrNull()?.bagli != true }
                Bekci.ac(c, ZLINK)
                bekle(3_000) { d().zlinkOnde }
                delay(600)
                val secildi = YansitmaYardimci.sec(c, true) { kipte() }
                if (!secildi) {
                    rehber("ZLink'te ortadaki ok simgesine, sonra MIRROR'a dokun.")
                    bekle(60_000) { kipte() || !d().yansitma }
                }
                if (!Internet.varMi(c)) {
                    rehber("iPhone'da Kişisel Erişim Noktası sayfasını aç ya da kabloyu tak.")
                    bekle(90_000) { Internet.varMi(c) || d().yansiyor || !d().yansitma || (d().usbBagli) }
                }
                // ZLink yayin adini tur degistikten birkac saniye sonra duyurur.
                bekle(5_000) { d().yayinAdi != null || d().yansiyor || !d().yansitma }
                fun adim() = "iPhone'da Denetim Merkezi'ni aç, Ekran Yansıtma'ya dokun, ${d().yayinAdi?.let { "“$it”" } ?: "araç ekranının adını"} seç. Kabloda yalnızca Güven'e dokun."
                if (!d().yansiyor && d().yansitma) rehber(adim())
                val geldi = bekle(120_000) { if (d().rehber != null && d().rehber != adim()) rehber(adim()); d().yansiyor || !d().yansitma || d().rehber == null } && d().yansiyor
                Kayitci.olay("yansit", "secildi" to secildi, "wifi" to wifi, "internet" to Internet.varMi(c), "adBilinen" to (d().yayinAdi != null), "geldi" to geldi, "ms" to SystemClock.elapsedRealtime() - t0)
            } finally { rehber(null) }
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
