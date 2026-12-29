package app.airtime.tv.phone

import app.airtime.model.Backup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class Message(val data: JsonObject, val file: ByteArray = ByteArray(0))

/** The private channel to a phone. The other end is shared/phone/secure.js; both are checked with shared/fixtures/phone.json. */
class Channel(val code: String) {
    private val key = Backup.deriveKey(code.replace("-", ""), "airtime-phone:1".toByteArray(), 50_000)
    /** A one-way product of the key. It is the address of this setup, and can be seen without giving anything away. */
    val token: String = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal("token".toByteArray()) }.take(16).joinToString("") { "%02x".format(it) }

    fun seal(label: String, message: Message, nonce: ByteArray = ByteArray(12).also(SecureRandom()::nextBytes)): ByteArray {
        val head = message.data.toString().toByteArray()
        val plain = ByteBuffer.allocate(4 + head.size + message.file.size).putInt(head.size).put(head).put(message.file).array()
        return nonce + cipher(Cipher.ENCRYPT_MODE, nonce, label).doFinal(plain)
    }

    /** Throws when the message was changed, or sealed with another code or for another purpose. */
    fun open(label: String, bytes: ByteArray): Message {
        require(bytes.size > 28)
        val plain = ByteBuffer.wrap(cipher(Cipher.DECRYPT_MODE, bytes.copyOf(12), label).doFinal(bytes, 12, bytes.size - 12))
        val head = plain.getInt()
        require(head in 0..plain.remaining())
        return Message(Json.parseToJsonElement(String(ByteArray(head).also(plain::get))) as JsonObject, ByteArray(plain.remaining()).also(plain::get))
    }

    private fun cipher(mode: Int, nonce: ByteArray, label: String) =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce)); updateAAD(label.toByteArray()) }

    companion object {
        /** Digits and letters that are hard to mix up. */
        private const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

        /** Twelve of 32 characters: 60 bits, which nobody can guess in the minutes a code lives. */
        fun newCode(random: SecureRandom = SecureRandom()) = List(12) { LETTERS[random.nextInt(32)] }.chunked(4).joinToString("-") { it.joinToString("") }
    }
}
