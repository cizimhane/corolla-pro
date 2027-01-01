package com.corollapro.tani

import java.security.MessageDigest

/** Kisisel bilgiyi kayda yazmadan once gizler. */
object Maske {
    private val mac = Regex("""\b[0-9A-Fa-f]{2}([:-])(?:[0-9A-Fa-f]{2}\1){4}[0-9A-Fa-f]{2}\b""")
    private val eposta = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""")
    private val agAdi = Regex("""((?:\bB?SSID|\bssid|\bdeviceName|\bdevice_name|\bbt_?name|\bname)\s*[=:]\s*)("[^"]*"|[^,;\s\]}]+)""", RegexOption.IGNORE_CASE)
    private val parola = Regex("""((?:passphrase|password|\bpsk|\btoken|\bkey_mgmt_secret|\bpwd)\s*[=:]\s*)("[^"]*"|[^,;\s\]}]+)""", RegexOption.IGNORE_CASE)
    private val telefon = Regex("""(?<![\d.\-:])(?:\+|00)?\d(?:[ ]?\d){9,14}(?![\d.\-:])""")
    private val konum = Regex("""\b(-?\d{1,3}\.\d{4,})\s*,\s*(-?\d{1,3}\.\d{4,})\b""")
    private val jeton = Regex("""\bgh[a-z]_[A-Za-z0-9]{8,}""")

    fun metin(s: String): String = s
        .replace(jeton, "<jeton>")
        .replace(eposta, "<eposta>")
        .replace(parola) { it.groupValues[1] + "<gizli>" }
        .replace(agAdi) { it.groupValues[1] + "<ad>" }
        .replace(mac) { "<mac:" + iz(it.value.uppercase()) + ">" }
        .replace(konum, "<konum>")
        .replace(telefon, "<no>")

    /** Ayni cihazi adini bilmeden ayirt etmeye yarayan kisa iz. */
    fun iz(s: String): String = MessageDigest.getInstance("SHA-256")
        .digest(("corolla" + s).toByteArray()).take(3).joinToString("") { "%02x".format(it) }

    private val hassas = Regex("serial|imei|imsi|iccid|macaddr|bdaddr|wifi.*mac|phone|operator.numeric|token|password", RegexOption.IGNORE_CASE)
    private val ekHassas = Regex("number|contact|address|serial|imei|mac$|token|password|ssid|(?<!package)(?<!class)name$", RegexOption.IGNORE_CASE)

    /** Yayin eklerinde kisisel olabilecek alanlar. phoneMode gibi teknik alanlar acik kalir. */
    fun ekGizli(k: String) = ekHassas.containsMatchIn(k)
    fun hassasAnahtar(k: String) = hassas.containsMatchIn(k)
}
