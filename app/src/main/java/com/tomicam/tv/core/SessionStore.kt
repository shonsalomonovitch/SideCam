package com.tomicam.tv.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.tomicam.tv.camera.Account
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

class SessionStore(context: Context) {
    private val preferences = context.getSharedPreferences("encrypted_session", Context.MODE_PRIVATE)
    private val keyStore get() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun save(account: Account) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, keyStore.getKey(ALIAS, null) as? SecretKey ?: createKey())
        cipher.updateAAD(AAD)
        val payload = JSONObject().put("id", account.id).put("token", account.token)
            .put("region", account.region).toString().encodeToByteArray()
        try {
            val value = Base64.encodeToString(cipher.iv + cipher.doFinal(payload), Base64.NO_WRAP)
            check(preferences.edit().putString("session", value).commit())
        } finally {
            payload.fill(0)
        }
    }

    fun load(): Account? {
        val stored = preferences.getString("session", null) ?: return null
        val value = Base64.decode(stored, Base64.NO_WRAP)
        val key = keyStore.getKey(ALIAS, null) as? SecretKey ?: error("Session key missing")
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, value.copyOfRange(0, IV_SIZE)))
        cipher.updateAAD(AAD)
        val bytes = cipher.doFinal(value, IV_SIZE, value.size - IV_SIZE)
        return try {
            val data = JSONObject(bytes.decodeToString())
            Account(data.getString("id"), data.getString("token"), data.getString("region"))
        } finally {
            bytes.fill(0)
        }
    }

    fun clear() {
        keyStore.deleteEntry(ALIAS)
        check(preferences.edit().clear().commit())
    }

    private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        .apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
        }.generateKey()

    private companion object {
        const val ALIAS = "com.tomicam.tv.xiaomi.session.v1"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        val AAD = ALIAS.encodeToByteArray()
    }
}
