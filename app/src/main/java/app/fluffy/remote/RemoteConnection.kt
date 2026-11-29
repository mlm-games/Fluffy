package app.fluffy.remote

enum class RemoteProtocol {
    SFTP, FTP, SMB, WEBDAV;

    val scheme: String get() = when (this) {
        SFTP -> "sftp"
        FTP -> "ftp"
        SMB -> "smb"
        WEBDAV -> "webdav"
    }

    fun defaultPort(https: Boolean = false): Int = when (this) {
        SFTP -> 22
        FTP -> 21
        SMB -> 445
        WEBDAV -> if (https) 443 else 80
    }

    companion object {
        fun fromScheme(scheme: String?): RemoteProtocol? = when (scheme?.lowercase()) {
            "sftp" -> SFTP
            "ftp" -> FTP
            "smb" -> SMB
            "webdav", "webdavs" -> WEBDAV
            else -> null
        }
    }
}

data class RemoteConnection(
    val id: String,
    val name: String,
    val protocol: RemoteProtocol,
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val share: String = "",
    val domain: String = "",
    val startPath: String = "/",
    val https: Boolean = false,
    val privateKeyPath: String = ""
)
