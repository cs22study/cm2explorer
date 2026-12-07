package com.cs22study.cm2explorer.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.cs22study.cm2explorer.core.security.HashVerifier
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.AtomicCopyResult
import com.cs22study.cm2explorer.core.storage.FileEntry
import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import com.cs22study.cm2explorer.core.storage.StoragePort
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Adaptive Android StoragePort supporting:
 * 1) Standard filesystem paths via [LocalFileStoragePort] (Android 5.0-10 & All Files Access).
 * 2) Android SAF `content://` tree URIs via [DocumentFile] (for Android 11-13 `Android/data`).
 */
class HybridStoragePort(
    private val context: Context,
    private val localPort: LocalFileStoragePort = LocalFileStoragePort(),
) : StoragePort {

    private data class SafRef(
        val treeUri: Uri,
        val childSegments: List<String>,
    )

    private fun isSaf(location: String): Boolean = PathSanitizer.isSafContentUri(location)

    private fun parseSafRef(location: String): SafRef {
        val validated = PathSanitizer.requireSafeLocation(location)
        val parts = validated.split("#cm2child=")
        val baseUri = Uri.parse(parts[0])
        val children = parts.drop(1).filter { it.isNotBlank() }
        return SafRef(baseUri, children)
    }

    private fun resolveDocumentFile(location: String): DocumentFile? {
        val ref = parseSafRef(location)
        var current = DocumentFile.fromTreeUri(context, ref.treeUri)
            ?: DocumentFile.fromSingleUri(context, ref.treeUri)
            ?: return null
        for (segment in ref.childSegments) {
            current = current.findFile(segment) ?: return null
        }
        return current
    }

    private fun resolveParentAndName(location: String): Pair<DocumentFile, String>? {
        val ref = parseSafRef(location)
        if (ref.childSegments.isEmpty()) return null
        var current = DocumentFile.fromTreeUri(context, ref.treeUri) ?: return null
        for (segment in ref.childSegments.dropLast(1)) {
            current = current.findFile(segment) ?: current.createDirectory(segment) ?: return null
        }
        return current to ref.childSegments.last()
    }

    override fun exists(path: String): Boolean {
        if (!isSaf(path)) return localPort.exists(path)
        return resolveDocumentFile(path)?.exists() == true
    }

    override fun isDirectory(path: String): Boolean {
        if (!isSaf(path)) return localPort.isDirectory(path)
        return resolveDocumentFile(path)?.isDirectory == true
    }

    override fun isRegularFile(path: String): Boolean {
        if (!isSaf(path)) return localPort.isRegularFile(path)
        return resolveDocumentFile(path)?.isFile == true
    }

    override fun fileSize(path: String): Long {
        if (!isSaf(path)) return localPort.fileSize(path)
        return resolveDocumentFile(path)?.length() ?: 0L
    }

    override fun lastModifiedMillis(path: String): Long {
        if (!isSaf(path)) return localPort.lastModifiedMillis(path)
        return resolveDocumentFile(path)?.lastModified() ?: 0L
    }

    override fun mkdirs(dirPath: String) {
        if (!isSaf(dirPath)) {
            localPort.mkdirs(dirPath)
            return
        }
        val ref = parseSafRef(dirPath)
        var current = DocumentFile.fromTreeUri(context, ref.treeUri)
            ?: error("Cannot access SAF root: ${ref.treeUri}")
        for (segment in ref.childSegments) {
            current = current.findFile(segment)
                ?: current.createDirectory(segment)
                ?: error("Failed to create SAF folder: $segment")
        }
    }

    override fun resolveChild(parentPath: String, childName: String): String {
        if (!isSaf(parentPath)) return localPort.resolveChild(parentPath, childName)
        val safeChild = PathSanitizer.requireSafeFileName(childName)
        return "$parentPath#cm2child=$safeChild"
    }

    override fun listEntries(dirPath: String): List<FileEntry> {
        if (!isSaf(dirPath)) return localPort.listEntries(dirPath)
        val doc = resolveDocumentFile(dirPath) ?: return emptyList()
        if (!doc.isDirectory) return emptyList()
        return doc.listFiles().mapNotNull { child ->
            val name = child.name ?: return@mapNotNull null
            FileEntry(
                name = name,
                path = "$dirPath#cm2child=$name",
                isDirectory = child.isDirectory,
                sizeBytes = if (child.isDirectory) 0L else child.length(),
                lastModifiedEpochMs = child.lastModified(),
            )
        }.sortedWith(LocalFileStoragePort.NATURAL_ENTRY_COMPARATOR)
    }

    override fun copyAtomic(sourceFilePath: String, targetFilePath: String): AtomicCopyResult {
        if (!isSaf(sourceFilePath) && !isSaf(targetFilePath)) {
            return localPort.copyAtomic(sourceFilePath, targetFilePath)
        }

        val expectedHash = openInputStream(sourceFilePath).use { HashVerifier.sha256(it) }
        val expectedSize = fileSize(sourceFilePath)

        if (!isSaf(targetFilePath)) {
            // SAF -> Local file (atomic via temp file in localPort)
            val safeTarget = PathSanitizer.requireSafePath(targetFilePath)
            val parent = safeTarget.parentFile ?: error("Missing parent for $targetFilePath")
            localPort.mkdirs(parent.absolutePath)
            val tmpFile = File(parent, "${safeTarget.name}.cm2tmp")
            try {
                openInputStream(sourceFilePath).use { input ->
                    tmpFile.outputStream().use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
                val copiedHash = HashVerifier.sha256(tmpFile)
                check(copiedHash == expectedHash) { "SAF->Local SHA-256 mismatch for $targetFilePath" }
                localPort.moveTo(tmpFile.absolutePath, targetFilePath)
                return AtomicCopyResult(sourceFilePath, targetFilePath, expectedSize, copiedHash)
            } finally {
                tmpFile.delete()
            }
        }

        // Local or SAF -> SAF target
        val (parentDoc, targetName) = resolveParentAndName(targetFilePath)
            ?: error("Invalid SAF target path: $targetFilePath")
        val tempName = "$targetName.cm2tmp"
        parentDoc.findFile(tempName)?.delete()
        val tempDoc = parentDoc.createFile("application/octet-stream", tempName)
            ?: error("Unable to create SAF temp file: $tempName")

        try {
            openInputStream(sourceFilePath).use { input ->
                openOutputStream(tempDoc.uri).use { output -> input.copyTo(output, BUFFER_SIZE) }
            }
            val verifyHash = openInputStream(tempDoc.uri).use { HashVerifier.sha256(it) }
            check(verifyHash == expectedHash) { "SAF write SHA-256 verification failed for $targetName" }

            parentDoc.findFile(targetName)?.delete()
            val renamed = tempDoc.renameTo(targetName)
            if (!renamed) {
                // Fallback for SAF providers that do not support renameTo
                val finalDoc = parentDoc.createFile("application/octet-stream", targetName)
                    ?: error("Unable to create SAF target file: $targetName")
                openInputStream(tempDoc.uri).use { input ->
                    openOutputStream(finalDoc.uri).use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
                tempDoc.delete()
            }
            return AtomicCopyResult(sourceFilePath, targetFilePath, expectedSize, verifyHash)
        } catch (ex: Exception) {
            tempDoc.delete()
            throw ex
        }
    }

    override fun moveTo(sourcePath: String, targetPath: String) {
        if (!isSaf(sourcePath) && !isSaf(targetPath)) {
            localPort.moveTo(sourcePath, targetPath)
            return
        }
        if (isDirectory(sourcePath)) {
            error("Cross-SAF directory move is not supported; use local filesystem mode.")
        }
        copyAtomic(sourcePath, targetPath)
        deleteRecursively(sourcePath)
    }

    override fun deleteRecursively(targetPath: String) {
        if (!isSaf(targetPath)) {
            localPort.deleteRecursively(targetPath)
            return
        }
        resolveDocumentFile(targetPath)?.delete()
    }

    override fun readText(filePath: String): String {
        if (!isSaf(filePath)) return localPort.readText(filePath)
        return openInputStream(filePath).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    override fun writeText(filePath: String, content: String, append: Boolean) {
        if (!isSaf(filePath)) {
            localPort.writeText(filePath, content, append)
            return
        }
        val (parentDoc, targetName) = resolveParentAndName(filePath)
            ?: error("Invalid SAF file path: $filePath")
        val existing = parentDoc.findFile(targetName)
        val doc = if (append && existing != null) {
            existing
        } else {
            existing?.delete()
            parentDoc.createFile("text/plain", targetName)
                ?: error("Cannot create SAF text file: $targetName")
        }
        val mode = if (append && existing != null) "wa" else "wt"
        val out = context.contentResolver.openOutputStream(doc.uri, mode)
            ?: error("Cannot open SAF output stream: ${doc.uri}")
        out.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
    }

    private fun openInputStream(location: String): InputStream {
        if (!isSaf(location)) return File(PathSanitizer.requireSafePath(location).toString()).inputStream()
        val doc = resolveDocumentFile(location) ?: error("SAF file not found: $location")
        return openInputStream(doc.uri)
    }

    private fun openInputStream(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri) ?: error("Cannot read SAF URI: $uri")

    private fun openOutputStream(uri: Uri): OutputStream =
        context.contentResolver.openOutputStream(uri, "wt") ?: error("Cannot write SAF URI: $uri")

    companion object {
        private const val BUFFER_SIZE = 8192
    }
}
