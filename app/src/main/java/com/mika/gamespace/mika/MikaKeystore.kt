package com.mika.gamespace.mika

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts user BYO AI & Cloud Voice API keys using Android Keystore (AES/GCM/NoPadding).
 * Plaintext keys are never stored on disk, never logged, and never passed into WebView JS.
 */
object MikaKeystore {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "mika_game_space_api_key_v1"
    private const val PREFS_NAME = "mika_ai_secure_prefs"
    private const val GCM_TAG_BITS = 128

    // Separate encrypted slots inside SharedPreferences
    private const val SLOT_AI = "api_key"
    private const val SLOT_VOICE_GEMINI = "voice_key_gemini"
    private const val SLOT_VOICE_ELEVEN = "voice_key_elevenlabs"

    @Volatile
    private var cachedSecretKey: SecretKey? = null
    private val slotCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        cachedSecretKey?.let { return it }
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) {
            cachedSecretKey = existing
            return existing
        }

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
            .also { cachedSecretKey = it }
    }

    private fun saveSlot(context: Context, slot: String, value: String): Boolean {
        val clean = value.trim()
        if (clean.isEmpty()) {
            clearSlot(context, slot)
            return true
        }
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs(context).edit()
                .putString("${slot}_ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("${slot}_iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            slotCache[slot] = clean
            true
        }.getOrDefault(false)
    }

    private fun readSlot(context: Context, slot: String): String? {
        slotCache[slot]?.let { return it }
        val sp = prefs(context)
        val ctB64 = sp.getString("${slot}_ciphertext", null) ?: return null
        val ivB64 = sp.getString("${slot}_iv", null) ?: return null
        return runCatching {
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8).also { slotCache[slot] = it }
        }.getOrNull()
    }

    private fun hasSlot(context: Context, slot: String): Boolean =
        slotCache.containsKey(slot) || !prefs(context).getString("${slot}_ciphertext", null).isNullOrBlank()

    private fun clearSlot(context: Context, slot: String) {
        slotCache.remove(slot)
        prefs(context).edit()
            .remove("${slot}_ciphertext")
            .remove("${slot}_iv")
            .apply()
    }

    // AI Brain key
    fun saveApiKey(context: Context, apiKey: String): Boolean = saveSlot(context, SLOT_AI, apiKey)
    fun readApiKey(context: Context): String? = readSlot(context, SLOT_AI)
    fun hasApiKey(context: Context): Boolean = hasSlot(context, SLOT_AI)
    fun clearApiKey(context: Context) = clearSlot(context, SLOT_AI)

    // Voice TTS keys (Android Keystore encrypted, never stored in WebView localStorage)
    fun saveVoiceKey(context: Context, provider: MikaVoiceProvider, apiKey: String): Boolean =
        when (provider) {
            MikaVoiceProvider.GEMINI -> saveSlot(context, SLOT_VOICE_GEMINI, apiKey)
            MikaVoiceProvider.ELEVENLABS -> saveSlot(context, SLOT_VOICE_ELEVEN, apiKey)
            MikaVoiceProvider.DEVICE -> true
        }

    fun readVoiceKey(context: Context, provider: MikaVoiceProvider): String? =
        when (provider) {
            MikaVoiceProvider.GEMINI -> readSlot(context, SLOT_VOICE_GEMINI)
            MikaVoiceProvider.ELEVENLABS -> readSlot(context, SLOT_VOICE_ELEVEN)
            MikaVoiceProvider.DEVICE -> null
        }

    fun hasVoiceKey(context: Context, provider: MikaVoiceProvider): Boolean =
        when (provider) {
            MikaVoiceProvider.GEMINI -> hasSlot(context, SLOT_VOICE_GEMINI)
            MikaVoiceProvider.ELEVENLABS -> hasSlot(context, SLOT_VOICE_ELEVEN)
            MikaVoiceProvider.DEVICE -> false
        }

    fun clearVoiceKey(context: Context, provider: MikaVoiceProvider) {
        when (provider) {
            MikaVoiceProvider.GEMINI -> clearSlot(context, SLOT_VOICE_GEMINI)
            MikaVoiceProvider.ELEVENLABS -> clearSlot(context, SLOT_VOICE_ELEVEN)
            MikaVoiceProvider.DEVICE -> Unit
        }
    }
}
