package app.fluffy.remote

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.File

data class GeneratedSshKeyPair(
    val privateKeyFile: File,
    val publicKeyFile: File,
    val publicKey: String
)

object SshKeyGenerator {
    fun generateToDirectory(
        directory: File,
        baseName: String,
        comment: String
    ): GeneratedSshKeyPair {
        directory.mkdirs()
        require(directory.isDirectory) { "Key directory is not available: ${directory.path}" }
        val name = safeKeyBaseName(baseName)
        val privateKeyFile = File(directory, name)
        val publicKeyFile = File(directory, "$name.pub")
        val pair = KeyPair.genKeyPair(JSch(), KeyPair.RSA, 3072)
        try {
            privateKeyFile.outputStream().use { pair.writePrivateKey(it) }
            publicKeyFile.outputStream().use { pair.writePublicKey(it, comment.ifBlank { "fluffy" }) }
        } finally {
            pair.dispose()
        }
        privateKeyFile.restrictToOwner()
        publicKeyFile.restrictToOwner()
        return GeneratedSshKeyPair(
            privateKeyFile = privateKeyFile,
            publicKeyFile = publicKeyFile,
            publicKey = publicKeyFile.readText().trimEnd('\r', '\n')
        )
    }

    fun safeKeyBaseName(input: String): String {
        val safe = input.trim().lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "_")
            .trim('_', '.', '-')
        val random = java.util.UUID.randomUUID().toString().take(8)
        return "id_fluffy_${safe.ifBlank { "key" }}_$random"
    }

    private fun File.restrictToOwner() {
        setReadable(false, false)
        setWritable(false, false)
        setExecutable(false, false)
        setReadable(true, true)
        setWritable(true, true)
    }
}
