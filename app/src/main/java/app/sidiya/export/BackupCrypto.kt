package app.sidiya.export

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class NotABackupException : Exception()
class WrongPasswordException : Exception()

/** Spec §10. File: MAHFAZA1 | salt(16) | iv(12) | AES-256-GCM(gzip(json)) with its tag. */
object BackupCrypto {
    private val MAGIC = "MAHFAZA1".toByteArray(Charsets.US_ASCII)
    private const val SALT = 16
    private const val IV = 12
    private const val TAG = 16
    private const val ITERATIONS = 600_000

    fun encrypt(json: String, password: CharArray): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(json.toByteArray()) } }.toByteArray()
        return MAGIC + salt + iv + cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(packed)
    }

    fun decrypt(file: ByteArray, password: CharArray): String {
        if (!isBackup(file)) throw NotABackupException()
        val salt = file.copyOfRange(MAGIC.size, MAGIC.size + SALT)
        val iv = file.copyOfRange(MAGIC.size + SALT, MAGIC.size + SALT + IV)
        val body = file.copyOfRange(MAGIC.size + SALT + IV, file.size)
        val packed = try {
            cipher(Cipher.DECRYPT_MODE, password, salt, iv).doFinal(body)
        } catch (_: GeneralSecurityException) {
            throw WrongPasswordException() // or a changed file: GCM cannot tell them apart
        }
        return GZIPInputStream(ByteArrayInputStream(packed)).use { it.readBytes().decodeToString() }
    }

    fun isBackup(file: ByteArray): Boolean =
        file.size > MAGIC.size + SALT + IV + TAG && file.copyOf(MAGIC.size).contentEquals(MAGIC)

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG * 8, iv)) }
    }
}
