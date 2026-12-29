package app.airtime.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupException(val wrongPassphrase: Boolean) : Exception(if (wrongPassphrase) "Wrong passphrase" else "Not a backup file")

/** The encrypted backup file. All three apps read the same format; see shared/backup.schema.json. */
object Backup {
    const val ITERATIONS = 600_000
    private const val FORMAT = "airtime-backup"
    private val extra = "$FORMAT:1".toByteArray()

    fun seal(content: String, passphrase: String, iterations: Int = ITERATIONS): String {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        val data = cipher(Cipher.ENCRYPT_MODE, passphrase, salt, iterations, nonce).doFinal(content.toByteArray())
        val b64 = Base64.getEncoder()
        return buildJsonObject {
            put("format", FORMAT)
            put("version", 1)
            putJsonObject("kdf") { put("name", "PBKDF2-HMAC-SHA256"); put("iterations", iterations); put("salt", b64.encodeToString(salt)) }
            put("cipher", "AES-256-GCM")
            put("nonce", b64.encodeToString(nonce))
            put("data", b64.encodeToString(data))
        }.toString()
    }

    fun open(file: String, passphrase: String): String {
        val root = try { Json.parseToJsonElement(file) as JsonObject } catch (_: Exception) { throw BackupException(false) }
        val kdf = root.obj("kdf")
        val iterations = kdf?.int("iterations") ?: 0
        // The limit stops a prepared file from keeping the device busy for hours.
        if (root.text("format") != FORMAT || root.int("version") != 1 || iterations !in 1..5_000_000) throw BackupException(false)
        val b64 = Base64.getDecoder()
        fun bytes(from: JsonObject?, key: String) = try { b64.decode(from?.text(key)!!) } catch (_: Exception) { throw BackupException(false) }
        return try {
            String(cipher(Cipher.DECRYPT_MODE, passphrase, bytes(kdf, "salt"), iterations, bytes(root, "nonce")).doFinal(bytes(root, "data")))
        } catch (_: AEADBadTagException) {
            throw BackupException(true)
        }
    }

    private fun cipher(mode: Int, passphrase: String, salt: ByteArray, iterations: Int, nonce: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(deriveKey(passphrase, salt, iterations), "AES"), GCMParameterSpec(128, nonce))
            updateAAD(extra)
        }

    internal fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): ByteArray = try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)).encoded
    } catch (_: NoSuchAlgorithmException) {
        deriveKeyByHand(passphrase, salt, iterations) // Android 7
    }

    internal fun deriveKeyByHand(passphrase: String, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(passphrase.toByteArray(), "HmacSHA256")) }
        var block = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val key = block.copyOf()
        repeat(iterations - 1) {
            block = mac.doFinal(block)
            for (i in key.indices) key[i] = (key[i].toInt() xor block[i].toInt()).toByte()
        }
        return key
    }
}
