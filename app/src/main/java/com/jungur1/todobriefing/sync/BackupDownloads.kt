package com.jungur1.todobriefing.sync

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object BackupDownloads {
    const val MIME = "application/json"
    val folder = "${Environment.DIRECTORY_DOWNLOADS}/투두브리핑 백업"
    private val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT)

    fun fileName(now: LocalDateTime = LocalDateTime.now()) = "todo-${timestamp.format(now)}.json"

    class SaveFailure(val reason: String, val bytes: ByteArray) : IOException(reason)

    private fun failure(error: Exception, bytes: ByteArray): SaveFailure {
        val causes = generateSequence<Throwable>(error) { it.cause }
        return SaveFailure(when {
            error is SecurityException -> "저장 위치에 쓰기 권한이 없습니다."
            causes.any { it is ErrnoException && it.errno == OsConstants.ENOSPC } ->
                "기기 저장 공간이 부족합니다."
            else -> "파일을 저장하지 못했습니다. 저장 공간과 폴더 접근 권한을 확인하세요."
        }, bytes)
    }

    private fun write(resolver: ContentResolver, uri: Uri, bytes: ByteArray) {
        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException()
        stream.use { it.write(bytes) }
    }

    // A provider may disambiguate a duplicate name. A failed lookup must not retry a completed save.
    private fun displayName(resolver: ContentResolver, uri: Uri): String? = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    fun save(resolver: ContentResolver, bytes: ByteArray, name: String = fileName()): String {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaColumns.DISPLAY_NAME, name)
            put(MediaColumns.MIME_TYPE, MIME)
            put(MediaColumns.RELATIVE_PATH, "$folder/")
            put(MediaColumns.IS_PENDING, 1)
        }
        // Always insert a fresh row. Never open a previous backup by path.
        val uri = try {
            resolver.insert(collection, values) ?: throw IOException()
        } catch (error: Exception) {
            throw failure(error, bytes)
        }
        try {
            write(resolver, uri, bytes)
            val publish = ContentValues().apply { put(MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, publish, null, null) != 1) throw IOException()
        } catch (error: Exception) {
            // Only discard our own unfinished insert.
            runCatching { resolver.delete(uri, null, null) }
            throw failure(error, bytes)
        }
        return displayName(resolver, uri)?.let { "$folder/$it" } ?: folder
    }

    fun saveAs(resolver: ContentResolver, uri: Uri, bytes: ByteArray): String {
        try {
            write(resolver, uri, bytes)
        } catch (error: Exception) {
            throw failure(error, bytes)
        }
        return displayName(resolver, uri) ?: "선택한 위치"
    }
}
