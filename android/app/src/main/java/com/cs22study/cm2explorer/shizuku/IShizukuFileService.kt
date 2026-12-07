package com.cs22study.cm2explorer.shizuku

import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel

/**
 * Pure Kotlin Binder IPC contract for [ShizukuFileUserService].
 * Equivalent to an AIDL-generated interface while avoiding Windows `aidl.exe`
 * non-ASCII path encoding failures (`MalformedInputException`).
 */
interface IShizukuFileService : IInterface {

    fun destroy()
    fun getUid(): Int
    fun exists(path: String): Boolean
    fun isDirectory(path: String): Boolean
    fun isRegularFile(path: String): Boolean
    fun fileSize(path: String): Long
    fun lastModifiedMillis(path: String): Long
    fun mkdirs(dirPath: String): Boolean
    fun listEntriesJson(dirPath: String): String
    fun copyFileAtomic(sourcePath: String, targetPath: String): String
    fun movePath(sourcePath: String, targetPath: String): String
    fun deleteRecursively(targetPath: String): Boolean
    fun readChunk(filePath: String, offset: Long, maxLength: Int): ByteArray?
    fun writeChunk(filePath: String, offset: Long, data: ByteArray, truncateFirst: Boolean): Boolean
    fun finalizeTargetFromTemp(tempPath: String, targetPath: String, expectedSha256: String): String
    fun computeSha256(filePath: String): String?

    abstract class Stub : Binder(), IShizukuFileService {

        init {
            attachInterface(this, DESCRIPTOR)
        }

        override fun asBinder(): IBinder = this

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                INTERFACE_TRANSACTION -> {
                    reply?.writeString(DESCRIPTOR)
                    return true
                }
                TRANSACTION_DESTROY -> {
                    data.enforceInterface(DESCRIPTOR)
                    destroy()
                    reply?.writeNoException()
                    return true
                }
                TRANSACTION_GET_UID -> {
                    data.enforceInterface(DESCRIPTOR)
                    val res = getUid()
                    reply?.writeNoException()
                    reply?.writeInt(res)
                    return true
                }
                TRANSACTION_EXISTS -> {
                    data.enforceInterface(DESCRIPTOR)
                    val path = data.readString().orEmpty()
                    val res = exists(path)
                    reply?.writeNoException()
                    reply?.writeInt(if (res) 1 else 0)
                    return true
                }
                TRANSACTION_IS_DIRECTORY -> {
                    data.enforceInterface(DESCRIPTOR)
                    val path = data.readString().orEmpty()
                    val res = isDirectory(path)
                    reply?.writeNoException()
                    reply?.writeInt(if (res) 1 else 0)
                    return true
                }
                TRANSACTION_IS_REGULAR_FILE -> {
                    data.enforceInterface(DESCRIPTOR)
                    val path = data.readString().orEmpty()
                    val res = isRegularFile(path)
                    reply?.writeNoException()
                    reply?.writeInt(if (res) 1 else 0)
                    return true
                }
                TRANSACTION_FILE_SIZE -> {
                    data.enforceInterface(DESCRIPTOR)
                    val path = data.readString().orEmpty()
                    val res = fileSize(path)
                    reply?.writeNoException()
                    reply?.writeLong(res)
                    return true
                }
                TRANSACTION_LAST_MODIFIED -> {
                    data.enforceInterface(DESCRIPTOR)
                    val path = data.readString().orEmpty()
                    val res = lastModifiedMillis(path)
                    reply?.writeNoException()
                    reply?.writeLong(res)
                    return true
                }
                TRANSACTION_MKDIRS -> {
                    data.enforceInterface(DESCRIPTOR)
                    val dirPath = data.readString().orEmpty()
                    val res = mkdirs(dirPath)
                    reply?.writeNoException()
                    reply?.writeInt(if (res) 1 else 0)
                    return true
                }
                TRANSACTION_LIST_ENTRIES_JSON -> {
                    data.enforceInterface(DESCRIPTOR)
                    val dirPath = data.readString().orEmpty()
                    val res = listEntriesJson(dirPath)
                    reply?.writeNoException()
                    reply?.writeString(res)
                    return true
                }
                TRANSACTION_COPY_FILE_ATOMIC -> {
                    data.enforceInterface(DESCRIPTOR)
                    val src = data.readString().orEmpty()
                    val dst = data.readString().orEmpty()
                    val res = copyFileAtomic(src, dst)
                    reply?.writeNoException()
                    reply?.writeString(res)
                    return true
                }
                TRANSACTION_MOVE_PATH -> {
                    data.enforceInterface(DESCRIPTOR)
                    val src = data.readString().orEmpty()
                    val dst = data.readString().orEmpty()
                    val res = movePath(src, dst)
                    reply?.writeNoException()
                    reply?.writeString(res)
                    return true
                }
                TRANSACTION_DELETE_RECURSIVELY -> {
                    data.enforceInterface(DESCRIPTOR)
                    val target = data.readString().orEmpty()
                    val res = deleteRecursively(target)
                    reply?.writeNoException()
                    reply?.writeInt(if (res) 1 else 0)
                    return true
                }
                TRANSACTION_READ_CHUNK -> {
                    data.enforceInterface(DESCRIPTOR)
                    val filePath = data.readString().orEmpty()
                    val offset = data.readLong()
                    val maxLen = data.readInt()
                    val res = readChunk(filePath, offset, maxLen)
                    reply?.writeNoException()
                    reply?.writeByteArray(res)
                    return true
                }
                TRANSACTION_WRITE_CHUNK -> {
                    data.enforceInterface(DESCRIPTOR)
                    val filePath = data.readString().orEmpty()
                    val offset = data.readLong()
                    val bytes = data.createByteArray() ?: ByteArray(0)
                    val truncate = data.readInt() != 0
                    val res = writeChunk(filePath, offset, bytes, truncate)
                    reply?.writeNoException()
                    reply?.writeInt(if (res) 1 else 0)
                    return true
                }
                TRANSACTION_FINALIZE_TEMP -> {
                    data.enforceInterface(DESCRIPTOR)
                    val tempPath = data.readString().orEmpty()
                    val targetPath = data.readString().orEmpty()
                    val expectedSha = data.readString().orEmpty()
                    val res = finalizeTargetFromTemp(tempPath, targetPath, expectedSha)
                    reply?.writeNoException()
                    reply?.writeString(res)
                    return true
                }
                TRANSACTION_COMPUTE_SHA256 -> {
                    data.enforceInterface(DESCRIPTOR)
                    val filePath = data.readString().orEmpty()
                    val res = computeSha256(filePath)
                    reply?.writeNoException()
                    reply?.writeString(res)
                    return true
                }
                else -> return super.onTransact(code, data, reply, flags)
            }
        }

        private class Proxy(private val remote: IBinder) : IShizukuFileService {
            override fun asBinder(): IBinder = remote

            override fun destroy() {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    remote.transact(TRANSACTION_DESTROY, data, reply, 0)
                    reply.readException()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun getUid(): Int {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    remote.transact(TRANSACTION_GET_UID, data, reply, 0)
                    reply.readException()
                    reply.readInt()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun exists(path: String): Boolean = transactBoolean1(TRANSACTION_EXISTS, path)
            override fun isDirectory(path: String): Boolean = transactBoolean1(TRANSACTION_IS_DIRECTORY, path)
            override fun isRegularFile(path: String): Boolean = transactBoolean1(TRANSACTION_IS_REGULAR_FILE, path)

            override fun fileSize(path: String): Long = transactLong1(TRANSACTION_FILE_SIZE, path)
            override fun lastModifiedMillis(path: String): Long = transactLong1(TRANSACTION_LAST_MODIFIED, path)
            override fun mkdirs(dirPath: String): Boolean = transactBoolean1(TRANSACTION_MKDIRS, dirPath)

            override fun listEntriesJson(dirPath: String): String {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(dirPath)
                    remote.transact(TRANSACTION_LIST_ENTRIES_JSON, data, reply, 0)
                    reply.readException()
                    reply.readString().orEmpty()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun copyFileAtomic(sourcePath: String, targetPath: String): String {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(sourcePath)
                    data.writeString(targetPath)
                    remote.transact(TRANSACTION_COPY_FILE_ATOMIC, data, reply, 0)
                    reply.readException()
                    reply.readString().orEmpty()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun movePath(sourcePath: String, targetPath: String): String {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(sourcePath)
                    data.writeString(targetPath)
                    remote.transact(TRANSACTION_MOVE_PATH, data, reply, 0)
                    reply.readException()
                    reply.readString().orEmpty()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun deleteRecursively(targetPath: String): Boolean =
                transactBoolean1(TRANSACTION_DELETE_RECURSIVELY, targetPath)

            override fun readChunk(filePath: String, offset: Long, maxLength: Int): ByteArray? {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(filePath)
                    data.writeLong(offset)
                    data.writeInt(maxLength)
                    remote.transact(TRANSACTION_READ_CHUNK, data, reply, 0)
                    reply.readException()
                    reply.createByteArray()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun writeChunk(
                filePath: String,
                offset: Long,
                data: ByteArray,
                truncateFirst: Boolean,
            ): Boolean {
                val parcelData = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    parcelData.writeInterfaceToken(DESCRIPTOR)
                    parcelData.writeString(filePath)
                    parcelData.writeLong(offset)
                    parcelData.writeByteArray(data)
                    parcelData.writeInt(if (truncateFirst) 1 else 0)
                    remote.transact(TRANSACTION_WRITE_CHUNK, parcelData, reply, 0)
                    reply.readException()
                    reply.readInt() != 0
                } finally {
                    reply.recycle()
                    parcelData.recycle()
                }
            }

            override fun finalizeTargetFromTemp(
                tempPath: String,
                targetPath: String,
                expectedSha256: String,
            ): String {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(tempPath)
                    data.writeString(targetPath)
                    data.writeString(expectedSha256)
                    remote.transact(TRANSACTION_FINALIZE_TEMP, data, reply, 0)
                    reply.readException()
                    reply.readString().orEmpty()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun computeSha256(filePath: String): String? {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(filePath)
                    remote.transact(TRANSACTION_COMPUTE_SHA256, data, reply, 0)
                    reply.readException()
                    reply.readString()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            private fun transactBoolean1(code: Int, arg: String): Boolean {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(arg)
                    remote.transact(code, data, reply, 0)
                    reply.readException()
                    reply.readInt() != 0
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            private fun transactLong1(code: Int, arg: String): Long {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                return try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(arg)
                    remote.transact(code, data, reply, 0)
                    reply.readException()
                    reply.readLong()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }
        }

        companion object {
            private const val DESCRIPTOR = "com.cs22study.cm2explorer.shizuku.IShizukuFileService"
            private const val TRANSACTION_DESTROY = 16777114
            private const val TRANSACTION_GET_UID = IBinder.FIRST_CALL_TRANSACTION + 0
            private const val TRANSACTION_EXISTS = IBinder.FIRST_CALL_TRANSACTION + 1
            private const val TRANSACTION_IS_DIRECTORY = IBinder.FIRST_CALL_TRANSACTION + 2
            private const val TRANSACTION_IS_REGULAR_FILE = IBinder.FIRST_CALL_TRANSACTION + 3
            private const val TRANSACTION_FILE_SIZE = IBinder.FIRST_CALL_TRANSACTION + 4
            private const val TRANSACTION_LAST_MODIFIED = IBinder.FIRST_CALL_TRANSACTION + 5
            private const val TRANSACTION_MKDIRS = IBinder.FIRST_CALL_TRANSACTION + 6
            private const val TRANSACTION_LIST_ENTRIES_JSON = IBinder.FIRST_CALL_TRANSACTION + 7
            private const val TRANSACTION_COPY_FILE_ATOMIC = IBinder.FIRST_CALL_TRANSACTION + 8
            private const val TRANSACTION_MOVE_PATH = IBinder.FIRST_CALL_TRANSACTION + 9
            private const val TRANSACTION_DELETE_RECURSIVELY = IBinder.FIRST_CALL_TRANSACTION + 10
            private const val TRANSACTION_READ_CHUNK = IBinder.FIRST_CALL_TRANSACTION + 11
            private const val TRANSACTION_WRITE_CHUNK = IBinder.FIRST_CALL_TRANSACTION + 12
            private const val TRANSACTION_FINALIZE_TEMP = IBinder.FIRST_CALL_TRANSACTION + 13
            private const val TRANSACTION_COMPUTE_SHA256 = IBinder.FIRST_CALL_TRANSACTION + 14

            fun asInterface(obj: IBinder?): IShizukuFileService? {
                if (obj == null) return null
                val iin = obj.queryLocalInterface(DESCRIPTOR)
                if (iin != null && iin is IShizukuFileService) {
                    return iin
                }
                return Proxy(obj)
            }
        }
    }
}
