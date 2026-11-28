package de.mymadworld.sshactions.data.backup

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Verschlüsselung der Sicherungsdatei mit einem Export-Passwort (nur Android/Java-Bordmittel).
 *
 * Schlüssel: PBKDF2 mit HMAC-SHA256, zufälliges Salt (16 Byte), Iterationen siehe ITERATIONS.
 * Inhalt: AES-256-GCM, zufälliger IV (12 Byte), 128-Bit-Prüfsumme.
 * Salt, IV und Parameter stehen unverschlüsselt im Kopf der Datei ("kdf", "cipher").
 * Der Kopf wird als Zusatzdaten (AAD) in die Prüfsumme einbezogen: Wird er verändert,
 * scheitert das Entschlüsseln, statt falsche Werte zu verwenden.
 */
object BackupCrypto {

    const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"

    /** Empfehlung von OWASP für PBKDF2-HMAC-SHA256. Steht in der Datei, kann also später steigen. */
    const val ITERATIONS = 600_000

    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** Mindestlänge des Export-Passworts. */
    const val MIN_PASSWORD_LENGTH = 8

    private val base64 = Base64.getEncoder()

    /**
     * Verschlüsselt plain und ergänzt header um "kdf", "cipher" und "data".
     * header muss format, formatVersion, encrypted, createdAt und appVersion schon enthalten.
     */
    fun encryptInto(header: JSONObject, plain: ByteArray, password: CharArray) {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }

        header.put(
            "kdf", JSONObject()
                .put("algorithm", KDF_ALGORITHM)
                .put("iterations", ITERATIONS)
                .put("keyBits", KEY_BITS)
                .put("salt", base64.encodeToString(salt))
        )
        header.put(
            "cipher", JSONObject()
                .put("algorithm", CIPHER_ALGORITHM)
                .put("tagBits", TAG_BITS)
                .put("iv", base64.encodeToString(iv))
        )

        val key = deriveKey(password, salt, ITERATIONS, KEY_BITS)
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(associatedData(header))
        header.put("data", base64.encodeToString(cipher.doFinal(plain)))
    }

    /** Schlüssel aus dem Passwort ableiten. Dauert absichtlich etwas (Schutz gegen Durchprobieren). */
    internal fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int, keyBits: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, keyBits)
        try {
            val bytes = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Falsches Passwort oder veränderte Datei: die Prüfsumme stimmt nicht. */
    class WrongPasswordException : Exception()

    /**
     * Entschlüsselt "data" einer Sicherung mit dem Export-Passwort.
     * Wirft WrongPasswordException bei falschem Passwort (oder veränderter Datei)
     * und IllegalArgumentException bei unbekannten oder unsinnigen Parametern im Kopf.
     */
    fun decrypt(header: JSONObject, password: CharArray): ByteArray {
        val kdf = header.getJSONObject("kdf")
        val cipherInfo = header.getJSONObject("cipher")
        require(kdf.getString("algorithm") == KDF_ALGORITHM) { "Unbekanntes Verfahren" }
        require(cipherInfo.getString("algorithm") == CIPHER_ALGORITHM) { "Unbekanntes Verfahren" }
        val iterations = kdf.getInt("iterations")
        val keyBits = kdf.getInt("keyBits")
        val tagBits = cipherInfo.getInt("tagBits")
        // Grenzen, damit eine manipulierte Datei die App nicht minutenlang rechnen lässt
        require(iterations in 1..10_000_000) { "Ungültige Iterationen" }
        require(keyBits == KEY_BITS) { "Ungültige Schlüssellänge" }
        require(tagBits == TAG_BITS) { "Ungültige Prüfsumme" }

        val decoder = Base64.getDecoder()
        val salt = decoder.decode(kdf.getString("salt"))
        val iv = decoder.decode(cipherInfo.getString("iv"))
        val encrypted = decoder.decode(header.getString("data"))

        val key = deriveKey(password, salt, iterations, keyBits)
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(tagBits, iv))
        cipher.updateAAD(associatedData(header))
        return try {
            cipher.doFinal(encrypted)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    /**
     * Zusatzdaten für die Prüfsumme: alle Kopfwerte in fester Reihenfolge.
     * Beim Import wird derselbe Text aus dem Kopf der Datei gebildet.
     */
    internal fun associatedData(header: JSONObject): ByteArray {
        val kdf = header.getJSONObject("kdf")
        val cipher = header.getJSONObject("cipher")
        return listOf(
            header.getString("format"),
            header.getInt("formatVersion").toString(),
            header.getString("createdAt"),
            header.getString("appVersion"),
            kdf.getString("algorithm"),
            kdf.getInt("iterations").toString(),
            kdf.getInt("keyBits").toString(),
            kdf.getString("salt"),
            cipher.getString("algorithm"),
            cipher.getInt("tagBits").toString(),
            cipher.getString("iv")
        ).joinToString("\n").toByteArray(Charsets.UTF_8)
    }
}
