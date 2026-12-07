package com.cs22study.cm2explorer.core.storage

import com.cs22study.cm2explorer.core.security.HashVerifier
import com.cs22study.cm2explorer.core.security.PathSanitizer
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Pure [java.io.File] implementation of [StoragePort] compatible with Android 5.0 (API 21)
 * through Android 15+ (API 35) as well as JVM tests.
 */
class LocalFileStoragePort : StoragePort {

    override fun exists(path: String): Boolean {
        val safe = PathSanitizer.requireSafePath(path)
        return safe.exists()
    }

    override fun isDirectory(path: String): Boolean {
        val safe = PathSanitizer.requireSafePath(path)
        return safe.isDirectory
    }

    override fun isRegularFile(path: String): Boolean {
        val safe = PathSanitizer.requireSafePath(path)
        return safe.isFile
    }

    override fun fileSize(path: String): Long {
        val safe = PathSanitizer.requireSafePath(path)
        return if (safe.isFile) safe.length() else 0L
    }

    override fun lastModifiedMillis(path: String): Long {
        val safe = PathSanitizer.requireSafePath(path)
        return if (safe.exists()) safe.lastModified() else 0L
    }

    override fun mkdirs(dirPath: String) {
        val safe = PathSanitizer.requireSafePath(dirPath)
        if (!safe.exists() && !safe.mkdirs()) {
            // Re-check in case another thread created it concurrently
            if (!safe.isDirectory) {
                error("Failed to create directory: ${safe.absolutePath}")
            }
        }
    }

    override fun resolveChild(parentPath: String, childName: String): String {
        val safeParent = PathSanitizer.requireSafePath(parentPath)
        val safeChild = PathSanitizer.requireSafeFileName(childName)
        return File(safeParent, safeChild).absolutePath
    }

    override fun listEntries(dirPath: String): List<FileEntry> {
        val safeDir = PathSanitizer.requireSafePath(dirPath)
        if (!safeDir.isDirectory) return emptyList()

        val children = safeDir.listFiles() ?: return emptyList()
        return children.mapNotNull { child ->
            runCatching {
                val isDir = child.isDirectory
                FileEntry(
                    name = child.name,
                    path = child.absolutePath,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else child.length(),
                    lastModifiedEpochMs = child.lastModified(),
                )
            }.getOrNull()
        }.sortedWith(NATURAL_ENTRY_COMPARATOR)
    }

    override fun copyAtomic(sourceFilePath: String, targetFilePath: String): AtomicCopyResult {
        val source = PathSanitizer.requireSafePath(sourceFilePath)
        val target = PathSanitizer.requireSafePath(targetFilePath)

        require(source.isFile) { "Source file does not exist: ${source.absolutePath}" }
        val expectedSize = source.length()
        val sourceHash = HashVerifier.sha256(source)

        val parent = target.parentFile ?: error("Target file has no parent directory: ${target.absolutePath}")
        if (!parent.exists()) parent.mkdirs()

        val tempFile = File(parent, "${target.name}.cm2tmp.${UUID.randomUUID()}")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }
            val copiedSize = tempFile.length()
            val copiedHash = HashVerifier.sha256(tempFile)
            check(copiedSize == expectedSize && copiedHash == sourceHash) {
                "Integrity verification failed during copy from ${source.absolutePath} to ${target.absolutePath}"
            }

            moveReplacing(tempFile, target)
            return AtomicCopyResult(
                sourcePath = source.absolutePath,
                targetPath = target.absolutePath,
                bytesCopied = copiedSize,
                sha256 = copiedHash,
            )
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    override fun moveTo(sourcePath: String, targetPath: String) {
        val source = PathSanitizer.requireSafePath(sourcePath)
        val target = PathSanitizer.requireSafePath(targetPath)
        require(source.exists()) { "Source does not exist: ${source.absolutePath}" }
        target.parentFile?.let { if (!it.exists()) it.mkdirs() }
        moveReplacing(source, target)
    }

    override fun deleteRecursively(targetPath: String) {
        val safe = PathSanitizer.requireSafePath(targetPath)
        if (!safe.exists()) return
        safe.deleteRecursively()
    }

    override fun readText(filePath: String): String {
        val safe = PathSanitizer.requireSafePath(filePath)
        return safe.readText(StandardCharsets.UTF_8)
    }

    override fun writeText(filePath: String, content: String, append: Boolean) {
        val safe = PathSanitizer.requireSafePath(filePath)
        safe.parentFile?.let { if (!it.exists()) it.mkdirs() }
        if (append && safe.exists()) {
            safe.appendText(content, StandardCharsets.UTF_8)
        } else {
            safe.writeText(content, StandardCharsets.UTF_8)
        }
    }

    private fun moveReplacing(source: File, target: File) {
        if (source.renameTo(target)) return
        if (target.exists() && target.isFile) {
            target.delete()
            if (source.renameTo(target)) return
        }
        // Fallback across mount points
        if (source.isDirectory) {
            source.copyRecursively(target, overwrite = true)
            source.deleteRecursively()
        } else {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
    }

    companion object {
        private val CHUNK_REGEX = Regex("(\\d+|\\D+)")

        /**
         * Sorts directories before files, then compares names using natural numeric ordering
         * (e.g., `001.霖霖`, `002.HCX`, ..., `014.006`).
         */
        val NATURAL_ENTRY_COMPARATOR: Comparator<FileEntry> = Comparator { a, b ->
            if (a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            compareNatural(a.name, b.name)
        }

        fun compareNatural(left: String, right: String): Int {
            val leftChunks = CHUNK_REGEX.findAll(left).map { it.value }.toList()
            val rightChunks = CHUNK_REGEX.findAll(right).map { it.value }.toList()
            val count = minOf(leftChunks.size, rightChunks.size)
            for (i in 0 until count) {
                val l = leftChunks[i]
                val r = rightChunks[i]
                val lNum = l.toBigIntegerOrNull()
                val rNum = r.toBigIntegerOrNull()
                val cmp = if (lNum != null && rNum != null) {
                    lNum.compareTo(rNum)
                } else {
                    l.lowercase().compareTo(r.lowercase())
                }
                if (cmp != 0) return cmp
            }
            return leftChunks.size.compareTo(rightChunks.size)
        }
    }
}
