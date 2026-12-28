package cvapps.startrack.cycle

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks what goes to the cloud with a password only she knows. Neither friends nor whoever looks after the app's cloud can read it, and a forgotten password cannot be brought back.
 * AES-256-GCM, with a key made from the password by PBKDF2. No Android in here, so it can be tested on a computer.
 */
class Vault private constructor(private val key: ByteArray) {
    private fun part(s: String) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(s.toByteArray()) }
    private val aes = SecretKeySpec(part("text"), "AES"); private val names = SecretKeySpec(part("names"), "HmacSHA256")

    fun lock(s: String): String { val iv = ByteArray(12).also { random.nextBytes(it) }; val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, aes, GCMParameterSpec(128, iv)); return Base64.getEncoder().encodeToString(iv + c.doFinal(s.toByteArray())) }
    /** Null when it was locked with another password, or changed on the way. */
    fun open(s: String): String? = runCatching { val b = Base64.getDecoder().decode(s); val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, aes, GCMParameterSpec(128, b, 0, 12)); String(c.doFinal(b, 12, b.size - 12)) }.getOrNull()
    /** What a day or a list is called in the cloud. Always the same, but it does not tell which day it is. */
    fun name(s: String): String = Mac.getInstance("HmacSHA256").run { init(names); doFinal(s.toByteArray()) }.take(10).joinToString("") { "%02x".format(it) }

    /** For this phone, so that the password is asked for only once. */
    fun save(): String = Base64.getEncoder().encodeToString(key)
    companion object {
        private val random = SecureRandom()
        fun salt(): ByteArray = ByteArray(16).also { random.nextBytes(it) }
        /** Takes a moment on purpose: guessing passwords then takes for ever. */
        fun of(password: String, salt: ByteArray, rounds: Int = 200_000) = Vault(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded)
        fun load(s: String?): Vault? = runCatching { Vault(Base64.getDecoder().decode(s!!).also { require(it.size == 32) }) }.getOrNull()
        /** Long enough to be worth it. */
        const val SHORTEST = 6
    }
}
