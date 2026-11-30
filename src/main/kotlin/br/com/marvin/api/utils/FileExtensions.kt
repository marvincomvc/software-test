package br.com.marvin.api.utils

import br.com.marvin.api.domain.model.StoredFile
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat

fun InputStream.copyToTempFileWithSha256(prefix: String, suffix: String): StoredFile {
    val file = Files.createTempFile(prefix, suffix)
    val digest = MessageDigest.getInstance("SHA-256")
    try {
        DigestInputStream(this, digest).use { Files.copy(it, file, StandardCopyOption.REPLACE_EXISTING) }
    } catch (e: Exception) {
        Files.deleteIfExists(file)
        throw e
    }
    return StoredFile(file, Files.size(file), HexFormat.of().formatHex(digest.digest()))
}
