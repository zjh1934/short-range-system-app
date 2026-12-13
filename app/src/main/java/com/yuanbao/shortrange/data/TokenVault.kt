package com.yuanbao.shortrange.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 令牌加密存储：平台 AndroidKeyStore AES-256-GCM，不依赖已废弃的 androidx.security:security-crypto
 * （官方 2026-12-08 参考页标注 EncryptedSharedPreferences / MasterKey deprecated，建议直接用 KeyGenerator + AndroidKeyStore）。
 * 密文 = Base64(iv(12B) || ciphertext)；密钥不出 Keystore，明文不落 SharedPreferences。
 */
object TokenVault {
    private const val ALIAS = "shortrange_relay_token"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(spec); generateKey()
        }
        return (ks.getEntry(ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
    }

    fun encrypt(plain: String): String {
        if (plain.isBlank()) return ""
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = c.iv
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    fun decrypt(blob: String): String {
        if (blob.isBlank()) return ""
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        if (raw.size <= IV_LEN) return ""
        val c = Cipher.getInstance(TRANSFORMATION)
        c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, raw, 0, IV_LEN))
        return String(c.doFinal(raw, IV_LEN, raw.size - IV_LEN), Charsets.UTF_8)
    }

    /** 只给宿主看末 4 位，绝不回显全文。 */
    fun mask(plain: String): String {
        if (plain.length <= 4) return "****"
        return "****" + plain.takeLast(4)
    }
}
