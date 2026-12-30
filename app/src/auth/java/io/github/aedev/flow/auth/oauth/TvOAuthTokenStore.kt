package io.github.aedev.flow.auth.oauth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flow.data.profile.ActiveProfile
import io.github.aedev.flow.data.profile.ProfileFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hardware-backed encrypted storage for the per-profile YouTube TV OAuth token.
 * Stored inside the profile's no-backup folder so tokens are never backed up or synced.
 */
@Singleton
class TvOAuthTokenStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val lock = Any()
        private val _token = MutableStateFlow<StoredTvOAuthToken?>(null)
        val token: StateFlow<StoredTvOAuthToken?> = _token.asStateFlow()

        @Volatile
        private var loaded = false

        fun current(): StoredTvOAuthToken? {
            if (!loaded) load()
            return _token.value
        }

        fun load(): StoredTvOAuthToken? =
            synchronized(lock) {
                loaded = true
                val file = tokenFile()
                if (!file.baseFile.exists()) {
                    _token.value = null
                    return null
                }
                val parsed =
                    try {
                        val raw = file.readFully()
                        val decrypted = decrypt(raw)
                        json.decodeFromString(StoredTvOAuthToken.serializer(), decrypted.decodeToString())
                    } catch (_: Exception) {
                        null
                    }
                _token.value = parsed
                parsed
            }

        fun save(token: StoredTvOAuthToken) =
            synchronized(lock) {
                val file = tokenFile()
                file.baseFile.parentFile?.mkdirs()
                val plaintext = json.encodeToString(StoredTvOAuthToken.serializer(), token).encodeToByteArray()
                val encrypted = encrypt(plaintext)
                val out = file.startWrite()
                try {
                    out.write(encrypted)
                    file.finishWrite(out)
                } catch (e: Exception) {
                    file.failWrite(out)
                    throw e
                }
                loaded = true
                _token.value = token
            }

        fun clear() =
            synchronized(lock) {
                tokenFile().delete()
                loaded = true
                _token.value = null
            }

        private fun tokenFile(): AtomicFile = AtomicFile(File(ProfileFiles.noBackupRoot(context), "youtube_tv_oauth.bin"))

        private fun keyAlias(): String = "flow_yt_tv_oauth_v1_${ActiveProfile.get(context).id}"

        private fun secretKey(): SecretKey {
            val alias = keyAlias()
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(alias, null) as? SecretKey
            if (existing != null) return existing
            val spec =
                KeyGenParameterSpec
                    .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            return KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
                .apply { init(spec) }
                .generateKey()
        }

        private fun encrypt(plaintext: ByteArray): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = cipher.iv
            val body = cipher.doFinal(plaintext)
            return ByteBuffer
                .allocate(Int.SIZE_BYTES + iv.size + body.size)
                .putInt(iv.size)
                .put(iv)
                .put(body)
                .array()
        }

        private fun decrypt(payload: ByteArray): ByteArray {
            val buf = ByteBuffer.wrap(payload)
            val ivLength = buf.int
            val iv = ByteArray(ivLength)
            buf.get(iv)
            val body = ByteArray(buf.remaining())
            buf.get(body)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            return cipher.doFinal(body)
        }

        private companion object {
            const val KEYSTORE_PROVIDER = "AndroidKeyStore"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val GCM_TAG_BITS = 128
        }
    }
