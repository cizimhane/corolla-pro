package com.corollapro.tani

import java.security.MessageDigest

/** Kisisel bilgiyi kayda yazmadan once gizler. */
object Maske {
    private val mac = Regex("""\b[0-9A-Fa-f]{2}([:-])(?:[0-9A-Fa-f]{2}\1){4}[0-9A-Fa-f]{2}\b""")
    private val eposta = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""")
    private val agAdi = Regex("""((?:\bB?SSID|\bssid|\bdeviceName|\bdevice_name|\bbt_?name|\bname)\s*[=:]\s*)("[^"]*"|[^,;\s\]}]+)""", RegexOption.IGNORE_CASE)
    private val parola = Regex("""((?:passphrase|passw(?:or)?d|\bpass|\bpsk|\btoken|\bpwd)\s*[=:]\s*)("[^"]*"|[^,;\s\]}]+)""", RegexOption.IGNORE_CASE)
    // Bluetooth yigini adresi ayracsiz yazar; ad ise parantez icinde gelir.
    private val duzMac = Regex("""(?<![0-9a-z])[A-Z]{0,3}?(?=[0-9A-F:]*[A-F])(?:[0-9A-F]{12}|[0-9A-F]{4}:[0-9A-F]{2}:[0-9A-F]{6})(?![0-9A-Fa-f])""")
    private val parantezAd = Regex("""(name\s*\()[^)]*(\))""", RegexOption.IGNORE_CASE)
    private val esAd = Regex("""(pair_name\b.*?\()SA[^)]*(\))""")
    private val telefon = Regex("""(?<![\w.:-])(?:(?:(?:\+|00)\d{1,3}[ ]?)?0?5\d{2}[ ]?\d{3}[ ]?\d{2}[ ]?\d{2}|(?:\+|00)\d{9,14}|0\d{10}|\d{15})(?![\w.:-])""")
    private val konum = Regex("""\b(-?\d{1,3}\.\d{4,})\s*,\s*(-?\d{1,3}\.\d{4,})\b""")
    private val jeton = Regex("""\bgh[a-z]_[A-Za-z0-9]{8,}""")

    fun metin(s: String): String = s
        .replace(jeton, "<jeton>")
        .replace(eposta, "<eposta>")
        .replace(parola) { it.groupValues[1] + "<gizli>" }
        .replace(agAdi) { it.groupValues[1] + "<ad>" }
        .replace(esAd) { it.groupValues[1] + "<ad>" + it.groupValues[2] }
        .replace(parantezAd) { it.groupValues[1] + "<ad>" + it.groupValues[2] }
        .replace(duzMac) { "<mac:" + iz(it.value) + ">" }
        .replace(mac) { "<mac:" + iz(it.value.uppercase()) + ">" }
        .replace(konum, "<konum>")
        .replace(telefon, "<no>")

    /** Ayni cihazi adini bilmeden ayirt etmeye yarayan kisa iz. */
    fun iz(s: String): String = MessageDigest.getInstance("SHA-256")
        .digest(("corolla" + s).toByteArray()).take(3).joinToString("") { "%02x".format(it) }

    private val hassas = Regex("serial|mfi|imei|imsi|iccid|macaddr|bdaddr|wifi.*mac|phone|operator.numeric|token|password", RegexOption.IGNORE_CASE)
    private val ekHassas = Regex("number|contact|address|serial|imei|mac$|token|password|ssid|(?<!package)(?<!class)name$", RegexOption.IGNORE_CASE)

    /** Yayin eklerinde kisisel olabilecek alanlar. phoneMode gibi teknik alanlar acik kalir. */
    fun ekGizli(k: String) = ekHassas.containsMatchIn(k)
    fun hassasAnahtar(k: String) = hassas.containsMatchIn(k)
}
