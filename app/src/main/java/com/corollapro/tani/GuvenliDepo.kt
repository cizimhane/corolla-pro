package com.corollapro.tani

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Jetonu cihazin anahtar kasasiyla sifreleyip saklar. Disari aktarilmaz, kayda yazilmaz. */
class GuvenliDepo(c: Context) : JetonDeposu {
    private val ayar = c.getSharedPreferences("baglanti", Context.MODE_PRIVATE)

    private fun anahtar(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(AD, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(AD, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
            )
        }.generateKey()
    }

    @Synchronized
    override fun oku(): Jeton? = try {
        ayar.getString("j", null)?.let {
            val b = Base64.getDecoder().decode(it)
            val s = Cipher.getInstance("AES/GCM/NoPadding")
            s.init(Cipher.DECRYPT_MODE, anahtar(), GCMParameterSpec(128, b, 0, 12))
            val j = JSONObject(String(s.doFinal(b, 12, b.size - 12)))
            Jeton(j.getString("e"), j.optString("y").ifEmpty { null }, j.getLong("b"))
        }
    } catch (_: Exception) {
        null
    }

    @Synchronized
    override fun yaz(j: Jeton?) {
        if (j == null) { ayar.edit().clear().commit(); return }
        val s = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, anahtar()) }
        val m = JSONObject().put("e", j.erisim).put("y", j.yenileme ?: "").put("b", j.bitisMs).toString()
        ayar.edit().putString("j", Base64.getEncoder().encodeToString(s.iv + s.doFinal(m.toByteArray()))).commit()
    }

    private companion object { const val AD = "corolla_baglanti" }
}
