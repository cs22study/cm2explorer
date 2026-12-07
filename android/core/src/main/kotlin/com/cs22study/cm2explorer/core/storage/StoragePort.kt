package com.cs22study.cm2explorer.core.storage

/**
 * Metadata representation of a file or directory across storage adapters (Direct File, SAF, Shizuku).
 */
data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedEpochMs: Long,
)

/**
 * Result of an atomic copy operation including cryptographic verification.
 */
data class AtomicCopyResult(
    val sourcePath: String,
    val targetPath: String,
    val bytesCopied: Long,
    val sha256: String,
)

/**
 * Unified storage interface so domain logic works identically across:
 * 1) Local JVM / Direct java.io.File (Android <= 10 or permissive OEMs)
 * 2) Android SAF DocumentFile (Android 11-13)
 * 3) Shizuku privileged service (Android 13-16+)
 */
interface StoragePort {
    fun exists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun isRegularFile(path: String): Boolean
    fun fileSize(path: String): Long
    fun lastModifiedMillis(path: String): Long
    fun mkdirs(dirPath: String)
    fun resolveChild(parentPath: String, childName: String): String
    fun listEntries(dirPath: String): List<FileEntry>
    fun copyAtomic(sourceFilePath: String, targetFilePath: String): AtomicCopyResult
    fun moveTo(sourcePath: String, targetPath: String)
    fun deleteRecursively(targetPath: String)
    fun readText(filePath: String): String
    fun writeText(filePath: String, content: String, append: Boolean = false)
}
