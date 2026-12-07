package com.dedokistan.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.dedokistan.app.cuzdan.CihazKasasi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cüzdan şifresinin üstüne ikinci kilit: anahtarı telefonun güvenli donanımında duran AES-256 (dışarı çıkarılamaz). */
object AndroidKasasi : CihazKasasi {
    private const val AD = "dedokistan_cuzdan"

    private fun anahtar(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(AD, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(AD, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return g.generateKey()
    }

    override fun sifrele(veri: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, anahtar())
        return c.iv + c.doFinal(veri)
    }

    override fun coz(veri: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, anahtar(), GCMParameterSpec(128, veri, 0, 12))
        return c.doFinal(veri, 12, veri.size - 12)
    }

    /** Cihaz Keystore'u desteklemiyorsa null (o zaman yalnızca şifre korur). */
    fun kullanilabilir(): CihazKasasi? = runCatching {
        val d = byteArrayOf(1, 2, 3)
        check(coz(sifrele(d)).contentEquals(d)); this
    }.getOrNull()
}
