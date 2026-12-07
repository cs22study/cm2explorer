package com.cs22study.cm2explorer.core.security

import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Computes SHA-256 checksums for file integrity verification after atomic copy or snapshot restore.
 */
object HashVerifier {

    private const val BUFFER_SIZE = 8192

    fun sha256(file: File): String {
        require(file.isFile) { "Cannot hash non-regular file: ${file.absolutePath}" }
        FileInputStream(file).use { input ->
            return sha256(input)
        }
    }

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
