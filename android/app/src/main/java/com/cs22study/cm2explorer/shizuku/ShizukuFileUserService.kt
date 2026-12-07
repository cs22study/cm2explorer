package com.cs22study.cm2explorer.shizuku

import android.system.Os
import androidx.annotation.Keep
import com.cs22study.cm2explorer.core.security.HashVerifier
import com.cs22study.cm2explorer.core.security.PathSanitizer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService running in Shell (UID 2000) or Root (UID 0) context.
 * Enables full read/write access to `/storage/emulated/0/Android/data` on Android 11-15+
 * (including Xiaomi HyperOS 2.0 / Redmi Pad SE) while preserving existing file UID/inode
 * via in-place truncation overwrite when replacing game save files.
 */
@Keep
class ShizukuFileUserService : IShizukuFileService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = runCatching { Os.getuid() }.getOrDefault(-1)

    override fun exists(path: String): Boolean {
        return runCatching {
            PathSanitizer.requireSafePath(path).exists()
        }.getOrDefault(false)
    }

    override fun isDirectory(path: String): Boolean {
        return runCatching {
            PathSanitizer.requireSafePath(path).isDirectory
        }.getOrDefault(false)
    }

    override fun isRegularFile(path: String): Boolean {
        return runCatching {
            PathSanitizer.requireSafePath(path).isFile
        }.getOrDefault(false)
    }

    override fun fileSize(path: String): Long {
        return runCatching {
            val f = PathSanitizer.requireSafePath(path)
            if (f.isFile) f.length() else 0L
        }.getOrDefault(0L)
    }

    override fun lastModifiedMillis(path: String): Long {
        return runCatching {
            val f = PathSanitizer.requireSafePath(path)
            if (f.exists()) f.lastModified() else 0L
        }.getOrDefault(0L)
    }

    override fun mkdirs(dirPath: String): Boolean {
        return runCatching {
            val safe = PathSanitizer.requireSafePath(dirPath)
            safe.isDirectory || safe.mkdirs() || safe.isDirectory
        }.getOrDefault(false)
    }

    override fun listEntriesJson(dirPath: String): String {
        return try {
            val safeDir = PathSanitizer.requireSafePath(dirPath)
            if (!safeDir.exists() || !safeDir.isDirectory) {
                return JSONObject().put("ok", true).put("entries", JSONArray()).toString()
            }
            val children = safeDir.listFiles()
                ?: return JSONObject()
                    .put("ok", false)
                    .put("error", "Shizuku 無法列出目錄：${safeDir.absolutePath}")
                    .toString()

            val arr = JSONArray()
            for (child in children) {
                runCatching {
                    val isDir = child.isDirectory
                    arr.put(
                        JSONObject()
                            .put("name", child.name)
                            .put("path", child.absolutePath)
                            .put("isDirectory", isDir)
                            .put("sizeBytes", if (isDir) 0L else child.length())
                            .put("lastModifiedEpochMs", child.lastModified()),
                    )
                }
            }
            JSONObject().put("ok", true).put("entries", arr).toString()
        } catch (ex: Exception) {
            JSONObject()
                .put("ok", false)
                .put("error", ex.message ?: ex.javaClass.simpleName)
                .toString()
        }
    }

    override fun copyFileAtomic(sourcePath: String, targetPath: String): String {
        return try {
            val source = PathSanitizer.requireSafePath(sourcePath)
            val target = PathSanitizer.requireSafePath(targetPath)
            require(source.isFile) { "Source file does not exist: ${source.absolutePath}" }

            val expectedSize = source.length()
            val expectedHash = HashVerifier.sha256(source)

            val parent = target.parentFile
                ?: error("Target file has no parent directory: ${target.absolutePath}")
            if (!parent.exists()) parent.mkdirs()

            if (target.exists() && target.isFile) {
                // Overwrite in-place (O_TRUNC) to preserve original game UID/inode on Android 13-15 FUSE.
                streamCopyAndSync(source, target)
            } else {
                val tempFile = File(parent, "${target.name}.cm2tmp.${UUID.randomUUID()}")
                try {
                    streamCopyAndSync(source, tempFile)
                    val tmpHash = HashVerifier.sha256(tempFile)
                    check(tempFile.length() == expectedSize && tmpHash == expectedHash) {
                        "Shizuku temp copy SHA-256 mismatch for ${target.absolutePath}"
                    }
                    if (!tempFile.renameTo(target)) {
                        streamCopyAndSync(tempFile, target)
                    }
                    runCatching { Os.chmod(target.absolutePath, 432) } // 0660
                } finally {
                    if (tempFile.exists()) tempFile.delete()
                }
            }

            val finalSize = target.length()
            val finalHash = HashVerifier.sha256(target)
            check(finalSize == expectedSize && finalHash == expectedHash) {
                "Shizuku SHA-256 verification failed for ${target.absolutePath}"
            }

            JSONObject()
                .put("ok", true)
                .put("sourcePath", source.absolutePath)
                .put("targetPath", target.absolutePath)
                .put("bytesCopied", finalSize)
                .put("sha256", finalHash)
                .toString()
        } catch (ex: Exception) {
            JSONObject()
                .put("ok", false)
                .put("error", ex.message ?: ex.javaClass.simpleName)
                .toString()
        }
    }

    override fun movePath(sourcePath: String, targetPath: String): String {
        return try {
            val source = PathSanitizer.requireSafePath(sourcePath)
            val target = PathSanitizer.requireSafePath(targetPath)
            require(source.exists()) { "Source does not exist: ${source.absolutePath}" }
            target.parentFile?.let { if (!it.exists()) it.mkdirs() }

            if (!source.renameTo(target)) {
                if (source.isDirectory) {
                    source.copyRecursively(target, overwrite = true)
                    source.deleteRecursively()
                } else {
                    if (target.exists() && target.isFile) {
                        streamCopyAndSync(source, target)
                        source.delete()
                    } else {
                        source.copyTo(target, overwrite = true)
                        source.delete()
                    }
                }
            }
            JSONObject().put("ok", true).toString()
        } catch (ex: Exception) {
            JSONObject()
                .put("ok", false)
                .put("error", ex.message ?: ex.javaClass.simpleName)
                .toString()
        }
    }

    override fun deleteRecursively(targetPath: String): Boolean {
        return runCatching {
            val safe = PathSanitizer.requireSafePath(targetPath)
            if (!safe.exists()) true else safe.deleteRecursively()
        }.getOrDefault(false)
    }

    override fun readChunk(filePath: String, offset: Long, maxLength: Int): ByteArray? {
        return runCatching {
            val safe = PathSanitizer.requireSafePath(filePath)
            if (!safe.isFile) return null
            val capped = maxLength.coerceIn(1, MAX_CHUNK_BYTES)
            RandomAccessFile(safe, "r").use { raf ->
                if (offset >= raf.length()) return ByteArray(0)
                raf.seek(offset)
                val remaining = (raf.length() - offset).coerceAtMost(capped.toLong()).toInt()
                val buf = ByteArray(remaining)
                val read = raf.read(buf)
                if (read <= 0) ByteArray(0) else if (read == buf.size) buf else buf.copyOf(read)
            }
        }.getOrNull()
    }

    override fun writeChunk(filePath: String, offset: Long, data: ByteArray, truncateFirst: Boolean): Boolean {
        return runCatching {
            val safe = PathSanitizer.requireSafePath(filePath)
            safe.parentFile?.let { if (!it.exists()) it.mkdirs() }
            RandomAccessFile(safe, "rw").use { raf ->
                if (truncateFirst) {
                    raf.setLength(0L)
                }
                raf.seek(offset)
                if (data.isNotEmpty()) {
                    raf.write(data)
                }
                raf.fd.sync()
            }
            true
        }.getOrDefault(false)
    }

    override fun finalizeTargetFromTemp(tempPath: String, targetPath: String, expectedSha256: String): String {
        return try {
            val tempFile = PathSanitizer.requireSafePath(tempPath)
            val target = PathSanitizer.requireSafePath(targetPath)
            require(tempFile.isFile) { "Missing Shizuku temp file: ${tempFile.absolutePath}" }

            val tempHash = HashVerifier.sha256(tempFile)
            check(tempHash == expectedSha256) { "Temp file SHA-256 mismatch before finalize" }

            target.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val finalSize = tempFile.length()

            if (target.exists() && target.isFile) {
                streamCopyAndSync(tempFile, target)
                tempFile.delete()
            } else {
                if (!tempFile.renameTo(target)) {
                    streamCopyAndSync(tempFile, target)
                    tempFile.delete()
                }
                runCatching { Os.chmod(target.absolutePath, 432) } // 0660
            }

            val finalHash = HashVerifier.sha256(target)
            check(target.length() == finalSize && finalHash == expectedSha256) {
                "Finalized SHA-256 verification failed for ${target.absolutePath}"
            }

            JSONObject()
                .put("ok", true)
                .put("bytesCopied", finalSize)
                .put("sha256", finalHash)
                .toString()
        } catch (ex: Exception) {
            runCatching { PathSanitizer.requireSafePath(tempPath).delete() }
            JSONObject()
                .put("ok", false)
                .put("error", ex.message ?: ex.javaClass.simpleName)
                .toString()
        }
    }

    override fun computeSha256(filePath: String): String? {
        return runCatching {
            val safe = PathSanitizer.requireSafePath(filePath)
            if (!safe.isFile) return null
            HashVerifier.sha256(safe)
        }.getOrNull()
    }

    private fun streamCopyAndSync(source: File, target: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(target, false).use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
                output.fd.sync()
            }
        }
    }

    companion object {
        private const val BUFFER_SIZE = 16384
        private const val MAX_CHUNK_BYTES = 256 * 1024
    }
}
