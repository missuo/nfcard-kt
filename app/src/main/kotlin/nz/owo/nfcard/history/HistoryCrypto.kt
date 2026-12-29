package nz.owo.nfcard.history

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts opaque history payloads before they touch internal storage.
 */
interface HistoryCipher {
    @Throws(GeneralSecurityException::class)
    fun encrypt(plaintext: ByteArray): ByteArray

    @Throws(GeneralSecurityException::class)
    fun decrypt(ciphertext: ByteArray): ByteArray
}

internal object AesGcmWireFormat {
    const val VERSION: Byte = 1
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val TAG_BITS = 128
    const val TAG_BYTES = TAG_BITS / 8
    const val MIN_IV_BYTES = 12
    const val MAX_IV_BYTES = 16

    fun pack(iv: ByteArray, encrypted: ByteArray): ByteArray {
        require(iv.size in MIN_IV_BYTES..MAX_IV_BYTES) { "Unexpected IV length: ${iv.size}" }
        val out = ByteArray(2 + iv.size + encrypted.size)
        out[0] = VERSION
        out[1] = iv.size.toByte()
        iv.copyInto(out, destinationOffset = 2)
        encrypted.copyInto(out, destinationOffset = 2 + iv.size)
        return out
    }

    fun unpack(payload: ByteArray): Pair<ByteArray, ByteArray> {
        if (payload.size < 2 + MIN_IV_BYTES + TAG_BYTES) {
            throw GeneralSecurityException("Encrypted payload too short")
        }
        if (payload[0] != VERSION) {
            throw GeneralSecurityException("Unsupported encryption format version: ${payload[0]}")
        }
        val ivLen = payload[1].toInt() and 0xFF
        if (ivLen !in MIN_IV_BYTES..MAX_IV_BYTES || payload.size < 2 + ivLen + TAG_BYTES) {
            throw GeneralSecurityException("Invalid IV length: $ivLen")
        }
        val iv = payload.copyOfRange(2, 2 + ivLen)
        val body = payload.copyOfRange(2 + ivLen, payload.size)
        return iv to body
    }
}

/**
 * Pure JCE AES-GCM cipher for JVM tests and callers supplying an explicit [SecretKey].
 */
class AesGcmCipher(
    private val secretKey: SecretKey,
    private val random: SecureRandom = SecureRandom(),
) : HistoryCipher {

    override fun encrypt(plaintext: ByteArray): ByteArray {
        val iv = ByteArray(AesGcmWireFormat.MIN_IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance(AesGcmWireFormat.TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(AesGcmWireFormat.TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext)
        return AesGcmWireFormat.pack(iv, encrypted)
    }

    override fun decrypt(ciphertext: ByteArray): ByteArray {
        val (iv, body) = AesGcmWireFormat.unpack(ciphertext)
        val cipher = Cipher.getInstance(AesGcmWireFormat.TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(AesGcmWireFormat.TAG_BITS, iv))
        return cipher.doFinal(body)
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher.
 * Android Keystore generates a fresh cryptographically random IV for every encrypt call.
 */
class AndroidKeystoreCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : HistoryCipher {

    private val lock = Any()

    override fun encrypt(plaintext: ByteArray): ByteArray = synchronized(lock) {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(AesGcmWireFormat.TRANSFORMATION)
        // Do not supply an explicit IV: AndroidKeyStore enforces randomized encryption.
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext)
        AesGcmWireFormat.pack(iv, encrypted)
    }

    override fun decrypt(ciphertext: ByteArray): ByteArray = synchronized(lock) {
        val key = getExistingKey()
            ?: throw GeneralSecurityException("History encryption key not found")
        val (iv, body) = AesGcmWireFormat.unpack(ciphertext)
        val cipher = Cipher.getInstance(AesGcmWireFormat.TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(AesGcmWireFormat.TAG_BITS, iv))
        cipher.doFinal(body)
    }

    private fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(keyAlias, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_KEY_ALIAS = "nfcard_history_aes256_gcm_v1"
    }
}

internal fun writeBytesAtomically(target: java.io.File, bytes: ByteArray) {
    val parent = target.parentFile
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
        throw IOException("Failed to create directory: ${parent.absolutePath}")
    }
    val tmp = java.io.File(parent, "${target.name}.tmp")
    tmp.outputStream().use { out ->
        out.write(bytes)
        out.fd.sync()
    }
    if (!tmp.renameTo(target)) {
        // Fallback if atomic rename failed across an existing file
        if (target.exists() && !target.delete()) {
            tmp.delete()
            throw IOException("Failed to replace file: ${target.name}")
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("Failed to move temp file into place: ${target.name}")
        }
    }
}
