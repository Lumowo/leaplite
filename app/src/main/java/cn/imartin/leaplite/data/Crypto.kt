package cn.imartin.leaplite.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 本机敏感字段（操作密码、登录 token）加密。
 * 密钥放在系统 AndroidKeyStore，不随配置文件导出；密文以 "enc1:" 开头。
 * 读取到旧版明文时原样返回并在下次保存时自动转为密文，升级不丢登录态。
 */
object Crypto {
    private const val PREFIX = "enc1:"
    private const val ALIAS = "leaplite_store_key_v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    /** 加密成功返回密文；异常时回退原文，宁可暂时明文也不让登录/保存挂掉。 */
    fun encrypt(plain: String?): String? {
        if (plain == null) return null
        if (plain.startsWith(PREFIX)) return plain
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val bytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val bodyB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            PREFIX + ivB64 + ":" + bodyB64
        }.getOrDefault(plain)
    }

    /** 解密失败（例如换机恢复但密钥不存在）返回 null，走重新登录/重设密码流程。 */
    fun decrypt(raw: String?): String? {
        if (raw == null) return null
        if (!raw.startsWith(PREFIX)) return raw
        return runCatching {
            val parts = raw.removePrefix(PREFIX).split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val bytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(bytes), Charsets.UTF_8)
        }.getOrNull()
    }

    /** 如果字段还是明文且非空，返回对应密文（供自动迁移判断）。 */
    fun needsMigration(raw: String?): Boolean = raw != null && !raw.startsWith(PREFIX)
}
