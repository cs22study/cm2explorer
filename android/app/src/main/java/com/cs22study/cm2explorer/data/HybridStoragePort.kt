package com.cs22study.cm2explorer.data

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import com.cs22study.cm2explorer.core.security.HashVerifier
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.AtomicCopyResult
import com.cs22study.cm2explorer.core.storage.FileEntry
import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import com.cs22study.cm2explorer.core.storage.StoragePort
import com.cs22study.cm2explorer.shizuku.ShizukuManager
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Adaptive Android StoragePort supporting:
 * 1) Standard filesystem paths via [LocalFileStoragePort] (Android 5.0-10 & All Files Access).
 * 2) Shizuku privileged `UserService` (Android 11-15+ / HyperOS `Android/data` & `Android/obb`).
 * 3) Android SAF `content://` tree URIs via [DocumentFile] (fallback for Android 11-12).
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

    fun isRestrictedScopedPath(path: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (isSaf(path)) return false
        val norm = path.replace('\\', '/').trimEnd('/').lowercase()
        val ownPkg = context.packageName.lowercase()
        if (norm.contains("/android/data/$ownPkg")) return false
        return norm.endsWith("/android/data") ||
            norm.contains("/android/data/") ||
            norm.endsWith("/android/obb") ||
            norm.contains("/android/obb/")
    }

    private fun isAppPrivatePath(path: String): Boolean {
        val norm = path.replace('\\', '/').lowercase()
        val filesDirNorm = context.filesDir.absolutePath.replace('\\', '/').lowercase()
        val cacheDirNorm = context.cacheDir.absolutePath.replace('\\', '/').lowercase()
        return norm.startsWith(filesDirNorm) ||
            norm.startsWith(cacheDirNorm) ||
            norm.startsWith("/data/user/") ||
            norm.startsWith("/data/data/")
    }

    private fun shizukuServiceIfNeeded(path: String) =
        if (isRestrictedScopedPath(path)) ShizukuManager.getOrBindService(context) else null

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
        if (isSaf(path)) return resolveDocumentFile(path)?.exists() == true
        shizukuServiceIfNeeded(path)?.let { svc ->
            return svc.exists(PathSanitizer.requireSafePath(path).absolutePath)
        }
        return localPort.exists(path)
    }

    override fun isDirectory(path: String): Boolean {
        if (isSaf(path)) return resolveDocumentFile(path)?.isDirectory == true
        shizukuServiceIfNeeded(path)?.let { svc ->
            return svc.isDirectory(PathSanitizer.requireSafePath(path).absolutePath)
        }
        return localPort.isDirectory(path)
    }

    override fun isRegularFile(path: String): Boolean {
        if (isSaf(path)) return resolveDocumentFile(path)?.isFile == true
        shizukuServiceIfNeeded(path)?.let { svc ->
            return svc.isRegularFile(PathSanitizer.requireSafePath(path).absolutePath)
        }
        return localPort.isRegularFile(path)
    }

    override fun fileSize(path: String): Long {
        if (isSaf(path)) return resolveDocumentFile(path)?.length() ?: 0L
        shizukuServiceIfNeeded(path)?.let { svc ->
            return svc.fileSize(PathSanitizer.requireSafePath(path).absolutePath)
        }
        return localPort.fileSize(path)
    }

    override fun lastModifiedMillis(path: String): Long {
        if (isSaf(path)) return resolveDocumentFile(path)?.lastModified() ?: 0L
        shizukuServiceIfNeeded(path)?.let { svc ->
            return svc.lastModifiedMillis(PathSanitizer.requireSafePath(path).absolutePath)
        }
        return localPort.lastModifiedMillis(path)
    }

    override fun mkdirs(dirPath: String) {
        if (isSaf(dirPath)) {
            val ref = parseSafRef(dirPath)
            var current = DocumentFile.fromTreeUri(context, ref.treeUri)
                ?: error("Cannot access SAF root: ${ref.treeUri}")
            for (segment in ref.childSegments) {
                current = current.findFile(segment)
                    ?: current.createDirectory(segment)
                    ?: error("Failed to create SAF folder: $segment")
            }
            return
        }
        if (isRestrictedScopedPath(dirPath)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null) {
                val safe = PathSanitizer.requireSafePath(dirPath).absolutePath
                check(svc.mkdirs(safe)) { "Shizuku 無法建立資料夾：$safe" }
                return
            }
        }
        localPort.mkdirs(dirPath)
    }

    override fun resolveChild(parentPath: String, childName: String): String {
        if (!isSaf(parentPath)) return localPort.resolveChild(parentPath, childName)
        val safeChild = PathSanitizer.requireSafeFileName(childName)
        return "$parentPath#cm2child=$safeChild"
    }

    override fun listEntries(dirPath: String): List<FileEntry> {
        if (isSaf(dirPath)) {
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

        if (isRestrictedScopedPath(dirPath)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null) {
                return ShizukuManager.listEntries(context, PathSanitizer.requireSafePath(dirPath).absolutePath)
            }
        }
        return localPort.listEntries(dirPath)
    }

    override fun copyAtomic(sourceFilePath: String, targetFilePath: String): AtomicCopyResult {
        val srcSaf = isSaf(sourceFilePath)
        val dstSaf = isSaf(targetFilePath)
        val srcShizuku = isRestrictedScopedPath(sourceFilePath)
        val dstShizuku = isRestrictedScopedPath(targetFilePath)

        if (!srcSaf && !dstSaf && !srcShizuku && !dstShizuku) {
            return localPort.copyAtomic(sourceFilePath, targetFilePath)
        }

        // Fast path: Shizuku handles direct file-to-file copy inside privileged service
        if (!srcSaf && !dstSaf && (srcShizuku || dstShizuku)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc == null) {
                // Attempt localPort as last resort; if it fails, surface clear Shizuku error
                return runCatching {
                    localPort.copyAtomic(sourceFilePath, targetFilePath)
                }.getOrElse {
                    error("無法存取 Android/data，請先於設定頁啟動並授權 Shizuku")
                }
            }
            val safeSrc = PathSanitizer.requireSafePath(sourceFilePath).absolutePath
            val safeDst = PathSanitizer.requireSafePath(targetFilePath).absolutePath

            val srcPrivate = isAppPrivatePath(safeSrc)
            val dstPrivate = isAppPrivatePath(safeDst)

            if (!srcPrivate && !dstPrivate && svc.isRegularFile(safeSrc)) {
                return ShizukuManager.copyDirectInService(context, safeSrc, safeDst)
            }

            if (srcPrivate) {
                // App-private -> Shizuku (chunked upload)
                val srcFile = PathSanitizer.requireSafePath(safeSrc)
                require(srcFile.isFile) { "Source file does not exist: $safeSrc" }
                val expectedHash = HashVerifier.sha256(srcFile)
                val expectedSize = srcFile.length()
                val res = srcFile.inputStream().use { input ->
                    ShizukuManager.writeAtomicViaChunks(context, input, expectedSize, expectedHash, safeDst)
                }
                return res.copy(sourcePath = safeSrc)
            }

            // Shizuku -> App-private (chunked download to temp + atomic move)
            require(svc.isRegularFile(safeSrc)) { "Source file does not exist: $safeSrc" }
            val expectedHash = svc.computeSha256(safeSrc)
                ?: error("Shizuku 無法計算來源檔 SHA-256：$safeSrc")
            val expectedSize = svc.fileSize(safeSrc)
            val safeTargetFile = PathSanitizer.requireSafePath(safeDst)
            val parent = safeTargetFile.parentFile ?: error("Missing parent for $safeDst")
            localPort.mkdirs(parent.absolutePath)
            val tmpFile = File(parent, "${safeTargetFile.name}.cm2tmp.${UUID.randomUUID()}")
            try {
                tmpFile.outputStream().use { output ->
                    ShizukuManager.readViaChunks(context, safeSrc, output)
                }
                val copiedHash = HashVerifier.sha256(tmpFile)
                check(tmpFile.length() == expectedSize && copiedHash == expectedHash) {
                    "Shizuku->Local SHA-256 mismatch for $safeDst"
                }
                localPort.moveTo(tmpFile.absolutePath, safeDst)
                return AtomicCopyResult(safeSrc, safeDst, expectedSize, copiedHash)
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }

        // SAF involved (SAF <-> Local or SAF <-> Shizuku or SAF <-> SAF)
        val expectedHash = computeSha256(sourceFilePath)
        val expectedSize = fileSize(sourceFilePath)

        if (!dstSaf && dstShizuku) {
            val svc = ShizukuManager.getOrBindService(context)
                ?: error("無法寫入 Android/data，請先啟動並授權 Shizuku")
            val safeDst = PathSanitizer.requireSafePath(targetFilePath).absolutePath
            val res = openInputStream(sourceFilePath).use { input ->
                ShizukuManager.writeAtomicViaChunks(context, input, expectedSize, expectedHash, safeDst)
            }
            return res.copy(sourcePath = sourceFilePath)
        }

        if (!dstSaf) {
            // SAF (or Shizuku) -> Local file
            val safeTarget = PathSanitizer.requireSafePath(targetFilePath)
            val parent = safeTarget.parentFile ?: error("Missing parent for $targetFilePath")
            localPort.mkdirs(parent.absolutePath)
            val tmpFile = File(parent, "${safeTarget.name}.cm2tmp.${UUID.randomUUID()}")
            try {
                if (srcShizuku && !srcSaf) {
                    tmpFile.outputStream().use { output ->
                        ShizukuManager.readViaChunks(context, PathSanitizer.requireSafePath(sourceFilePath).absolutePath, output)
                    }
                } else {
                    openInputStream(sourceFilePath).use { input ->
                        tmpFile.outputStream().use { output -> input.copyTo(output, BUFFER_SIZE) }
                    }
                }
                val copiedHash = HashVerifier.sha256(tmpFile)
                check(copiedHash == expectedHash) { "SAF->Local SHA-256 mismatch for $targetFilePath" }
                localPort.moveTo(tmpFile.absolutePath, targetFilePath)
                return AtomicCopyResult(sourceFilePath, targetFilePath, expectedSize, copiedHash)
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }

        // Any -> SAF target
        val (parentDoc, targetName) = resolveParentAndName(targetFilePath)
            ?: error("Invalid SAF target path: $targetFilePath")
        val tempName = "$targetName.cm2tmp"
        parentDoc.findFile(tempName)?.delete()
        val tempDoc = parentDoc.createFile("application/octet-stream", tempName)
            ?: error("Unable to create SAF temp file: $tempName")

        try {
            if (srcShizuku && !srcSaf) {
                openOutputStream(tempDoc.uri).use { output ->
                    ShizukuManager.readViaChunks(context, PathSanitizer.requireSafePath(sourceFilePath).absolutePath, output)
                }
            } else {
                openInputStream(sourceFilePath).use { input ->
                    openOutputStream(tempDoc.uri).use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
            }
            val verifyHash = openInputStream(tempDoc.uri).use { HashVerifier.sha256(it) }
            check(verifyHash == expectedHash) { "SAF write SHA-256 verification failed for $targetName" }

            parentDoc.findFile(targetName)?.delete()
            val renamed = tempDoc.renameTo(targetName)
            if (!renamed) {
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
        val srcSaf = isSaf(sourcePath)
        val dstSaf = isSaf(targetPath)
        val srcShizuku = isRestrictedScopedPath(sourcePath)
        val dstShizuku = isRestrictedScopedPath(targetPath)

        if (!srcSaf && !dstSaf && !srcShizuku && !dstShizuku) {
            localPort.moveTo(sourcePath, targetPath)
            return
        }

        if (!srcSaf && !dstSaf && (srcShizuku || dstShizuku)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null && !isAppPrivatePath(sourcePath) && !isAppPrivatePath(targetPath)) {
                ShizukuManager.moveInService(
                    context,
                    PathSanitizer.requireSafePath(sourcePath).absolutePath,
                    PathSanitizer.requireSafePath(targetPath).absolutePath,
                )
                return
            }
        }

        if (isDirectory(sourcePath)) {
            if (srcSaf || dstSaf) {
                error("Cross-SAF directory move is not supported; use local filesystem mode.")
            }
            copyDirectoryRecursive(sourcePath, targetPath)
            deleteRecursively(sourcePath)
            return
        }
        copyAtomic(sourcePath, targetPath)
        deleteRecursively(sourcePath)
    }

    override fun deleteRecursively(targetPath: String) {
        if (isSaf(targetPath)) {
            resolveDocumentFile(targetPath)?.delete()
            return
        }
        if (isRestrictedScopedPath(targetPath)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null) {
                val safe = PathSanitizer.requireSafePath(targetPath).absolutePath
                check(svc.deleteRecursively(safe)) { "Shizuku 無法刪除：$safe" }
                return
            }
        }
        localPort.deleteRecursively(targetPath)
    }

    override fun readText(filePath: String): String {
        if (isSaf(filePath)) {
            return openInputStream(filePath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
        if (isRestrictedScopedPath(filePath)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null) {
                return ShizukuManager.readText(context, PathSanitizer.requireSafePath(filePath).absolutePath)
            }
        }
        return localPort.readText(filePath)
    }

    override fun writeText(filePath: String, content: String, append: Boolean) {
        if (isSaf(filePath)) {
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
            return
        }
        if (isRestrictedScopedPath(filePath)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null) {
                ShizukuManager.writeText(
                    context,
                    PathSanitizer.requireSafePath(filePath).absolutePath,
                    content,
                    append,
                )
                return
            }
        }
        localPort.writeText(filePath, content, append)
    }

    private fun copyDirectoryRecursive(srcDir: String, dstDir: String) {
        mkdirs(dstDir)
        for (child in listEntries(srcDir)) {
            val childDst = resolveChild(dstDir, child.name)
            if (child.isDirectory) {
                copyDirectoryRecursive(child.path, childDst)
            } else {
                copyAtomic(child.path, childDst)
            }
        }
    }

    private fun computeSha256(location: String): String {
        if (!isSaf(location) && isRestrictedScopedPath(location)) {
            val svc = ShizukuManager.getOrBindService(context)
            if (svc != null) {
                return svc.computeSha256(PathSanitizer.requireSafePath(location).absolutePath)
                    ?: error("Shizuku 無法計算 SHA-256：$location")
            }
        }
        return openInputStream(location).use { HashVerifier.sha256(it) }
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
