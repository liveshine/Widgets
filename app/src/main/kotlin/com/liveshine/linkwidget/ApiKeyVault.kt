package com.liveshine.linkwidget

import android.content.Context
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the user's Gemini API key encrypted at rest.
 *
 * AES-256-GCM encrypts the value; the AES key itself is generated and held by
 * Android Keystore and is never written into the app's preferences.
 */
object ApiKeyVault {
    private const val KEY_ALIAS = "com.liveshine.linkwidget.gemini_key_v1"
    private const val PREFS_NAME = "secure_api_credentials"
    private const val VALUE_KEY = "gemini_api_key_ciphertext"
    private const val IV_KEY = "gemini_api_key_iv"

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasSavedKey(context: Context): Boolean =
        preferences(context).contains(VALUE_KEY) && preferences(context).contains(IV_KEY)

    @Synchronized
    fun save(context: Context, apiKey: String) {
        require(apiKey.isNotBlank()) { "Enter an API key before saving." }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))

        val saved = preferences(context).edit()
            .putString(VALUE_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()

        if (!saved) throw IllegalStateException("Android could not save the encrypted API key.")
    }

    @Synchronized
    fun read(context: Context): String? {
        val prefs = preferences(context)
        val encryptedText = prefs.getString(VALUE_KEY, null) ?: return null
        val ivText = prefs.getString(IV_KEY, null)
            ?: throw IllegalStateException("Saved API key data is incomplete. Save the key again.")

        return try {
            val encrypted = Base64.decode(encryptedText, Base64.NO_WRAP)
            val iv = Base64.decode(ivText, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(128, iv)
            )
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (error: Exception) {
            throw IllegalStateException(
                "The saved API key could not be decrypted. Remove it and save it again.",
                error
            )
        }
    }

    @Synchronized
    fun clear(context: Context) {
        preferences(context).edit().remove(VALUE_KEY).remove(IV_KEY).commit()
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        generator.init(spec)
        return generator.generateKey()
    }
}
