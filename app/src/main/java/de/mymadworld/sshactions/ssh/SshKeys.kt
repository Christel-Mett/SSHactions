package de.mymadworld.sshactions.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream

/** Ein Schlüsselpaar als Text: privat im OpenSSH-Format, öffentlich als eine authorized_keys-Zeile. */
class SshKeyPair(val privateKey: String, val publicKey: String) {
    // Verhindert, dass der private Schlüssel versehentlich im Log landet.
    override fun toString() = "SshKeyPair(publicKey=$publicKey, privateKey=***)"
}

/** Erzeugen und Lesen von SSH-Schlüsseln mit JSch (Ed25519 über Bouncy Castle). */
object SshKeys {

    /** Kommentar am Ende des öffentlichen Schlüssels, so erkennt man ihn in authorized_keys. */
    const val COMMENT = "SSH actions"

    /** Neues Ed25519-Schlüsselpaar. Der private Schlüssel ist nicht mit einer Passphrase geschützt. */
    fun generateEd25519(): SshKeyPair {
        val pair = KeyPair.genKeyPair(JSch(), KeyPair.ED25519)
        try {
            return toTextPair(pair)
        } finally {
            pair.dispose()
        }
    }

    /** Ergebnis beim Einlesen einer Schlüsseldatei. */
    sealed interface ImportResult {
        data class Ok(val pair: SshKeyPair, val wasProtected: Boolean) : ImportResult
        /** Mit Passphrase geschützt: erneut mit passphrase aufrufen. */
        data object NeedsPassphrase : ImportResult
        data object WrongPassphrase : ImportResult
        /** Kein lesbarer privater Schlüssel (z. B. öffentlicher Schlüssel, andere Datei). */
        data object Invalid : ImportResult
    }

    /**
     * Privaten Schlüssel aus einer Datei lesen: Ed25519, ECDSA, RSA im OpenSSH-, PEM-, PKCS#8-
     * oder PuTTY-Format, ggf. mit Passphrase. Ergebnis immer ohne Passphrase im OpenSSH-Format;
     * der Kommentar des Schlüssels bleibt erhalten (sonst "SSH actions").
     */
    fun importPrivateKey(bytes: ByteArray, passphrase: String?): ImportResult {
        val jsch = JSch()
        val pair = try {
            KeyPair.load(jsch, bytes, null)
        } catch (e: Exception) {
            return ImportResult.Invalid
        }
        try {
            val wasProtected = pair.isEncrypted
            if (wasProtected) {
                if (passphrase == null) return ImportResult.NeedsPassphrase
                if (!pair.decrypt(passphrase.toByteArray(Charsets.UTF_8))) return ImportResult.WrongPassphrase
            }
            val comment = pair.publicKeyComment?.trim()?.takeIf { it.isNotEmpty() } ?: COMMENT
            val text = toTextPair(pair, comment)
            // Gegenprobe: so, wie er gespeichert wird, muss JSch ihn auch zum Anmelden nehmen
            jsch.addIdentity("check", text.privateKey.toByteArray(Charsets.UTF_8), null, null)
            return ImportResult.Ok(text, wasProtected)
        } catch (e: Exception) {
            return ImportResult.Invalid
        } finally {
            pair.dispose()
        }
    }

    /**
     * Privat (ohne Passphrase) und öffentlich als Text.
     * Privat immer im neuen OpenSSH-Format: Das alte PEM-Format (writePrivateKey)
     * kann JSch für Ed25519 nicht schreiben.
     */
    internal fun toTextPair(pair: KeyPair, comment: String = COMMENT): SshKeyPair {
        val privateKey = ByteArrayOutputStream().also { pair.writeOpenSSHv1PrivateKey(it, null) }
            .toString(Charsets.UTF_8.name())
        val publicKey = ByteArrayOutputStream().also { pair.writePublicKey(it, comment) }
            .toString(Charsets.UTF_8.name()).trim()
        return SshKeyPair(privateKey, publicKey)
    }
}
