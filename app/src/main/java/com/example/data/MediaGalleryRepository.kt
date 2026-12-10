package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class MediaType {
    PHOTO,
    VIDEO,
}

data class ZenyuMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mediaType: MediaType,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val fps: Int?,
)

data class StorageSummary(
    val zenyuCount: Int = 0,
    val zenyuBytes: Long = 0L,
    val deviceAvailableBytes: Long = 0L,
    val deviceTotalBytes: Long = 0L,
)

/**
 * Manages ZENYU captured photos and videos via Android MediaStore without requesting
 * broad storage permissions (zero READ_MEDIA_* / READ_EXTERNAL_STORAGE).
 */
class MediaGalleryRepository(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    suspend fun loadZenyuMedia(): List<ZenyuMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<ZenyuMediaItem>()
        items += queryMediaCollection(
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.PHOTO,
        )
        items += queryMediaCollection(
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.VIDEO,
        )
        items.sortedByDescending { it.dateAddedSec }
    }

    private fun queryMediaCollection(
        collection: Uri,
        mediaType: MediaType,
    ): List<ZenyuMediaItem> {
        val result = mutableListOf<ZenyuMediaItem>()
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
        )
        if (mediaType == MediaType.VIDEO) {
            projection += MediaStore.Video.VideoColumns.DURATION
        }

        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("ZENYU_%")
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        try {
            resolver.query(
                collection,
                projection.toTypedArray(),
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val durCol = if (mediaType == MediaType.VIDEO) {
                    cursor.getColumnIndexOrThrow(MediaStore.Video.VideoColumns.DURATION)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val name = cursor.getString(nameCol) ?: "ZENYU_Media"
                    val dateAdded = cursor.getLong(dateCol)
                    val size = cursor.getLong(sizeCol)
                    val width = cursor.getInt(widthCol)
                    val height = cursor.getInt(heightCol)
                    val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L

                    result += ZenyuMediaItem(
                        id = id,
                        uri = uri,
                        displayName = name,
                        mediaType = mediaType,
                        dateAddedSec = dateAdded,
                        sizeBytes = size,
                        width = width,
                        height = height,
                        durationMs = duration,
                        fps = parseFpsFromName(name),
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun enrichVideoMetadata(item: ZenyuMediaItem): ZenyuMediaItem = withContext(Dispatchers.IO) {
        if (item.mediaType != MediaType.VIDEO) return@withContext item
        var fps = item.fps
        var width = item.width
        var height = item.height
        var duration = item.durationMs

        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, item.uri)
            if (width <= 0) {
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: width
            }
            if (height <= 0) {
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: height
            }
            if (duration <= 0L) {
                duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: duration
            }
            if (fps == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val frameRateStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                fps = frameRateStr?.toFloatOrNull()?.toInt()
            }
            retriever.release()
        } catch (_: Exception) {
        }

        if (fps == null) {
            fps = extractVideoFpsWithExtractor(item.uri)
        }

        item.copy(
            width = width,
            height = height,
            durationMs = duration,
            fps = fps,
        )
    }

    private fun extractVideoFpsWithExtractor(uri: Uri): Int? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    return format.getInteger(MediaFormat.KEY_FRAME_RATE)
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun loadVideoThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun saveStabilizedPhoto(bitmap: Bitmap, fileName: String): Uri? = withContext(Dispatchers.IO) {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ZENYU")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: return@withContext null

        try {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            uri
        } catch (_: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
            null
        }
    }

    fun buildVideoContentValues(fileName: String): ContentValues {
        return ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ZENYU")
            }
        }
    }

    suspend fun copyUriToDestination(sourceUri: Uri, destUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destUri)?.use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteMedia(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            resolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getStorageSummary(): StorageSummary = withContext(Dispatchers.IO) {
        val media = loadZenyuMedia()
        val zenyuBytes = media.sumOf { it.sizeBytes }
        val statDir: File = Environment.getDataDirectory()
        val statFs = StatFs(statDir.path)
        StorageSummary(
            zenyuCount = media.size,
            zenyuBytes = zenyuBytes,
            deviceAvailableBytes = statFs.availableBytes,
            deviceTotalBytes = statFs.totalBytes,
        )
    }

    private fun parseFpsFromName(name: String): Int? {
        val match = Regex("_(\\d{2,3})FPS", RegexOption.IGNORE_CASE).find(name)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }
}
