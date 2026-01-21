package com.example.mindgallery.data.media

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.example.mindgallery.domain.model.MediaItem
import com.example.mindgallery.domain.model.MediaType
import com.example.mindgallery.domain.model.Album
import android.net.Uri
import android.database.Cursor

class MediaStoreDataSource(private val ctx: Context) {

    fun queryAll(): List<MediaItem> = (queryImages() + queryVideos())
        .sortedByDescending { it.dateTaken }

    // Đặt bên trong class MediaStoreDataSource, dưới fun queryAll() cũng được

    /** Danh sách album/bucket (Camera, Screenshots, ...). */
    fun queryAlbums(): List<Album> {
        // Tích lũy theo bucketId
        data class Acc(
            var name: String,
            var coverId: Long,
            var coverIsVideo: Boolean,
            var latestDate: Long,
            var count: Int
        )
        val acc = mutableMapOf<Long, Acc>()

        // Ảnh
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.BUCKET_ID,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME
            ),
            null, null,
            "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        )?.use { c ->
            val idIx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dateIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val bidIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val bnameIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            while (c.moveToNext()) {
                val id = c.getLong(idIx)
                val bid = c.getLong(bidIx)
                val bname = c.getString(bnameIx) ?: "Unknown"
                val taken = c.getLong(dateIx)
                val a = acc.getOrPut(bid) { Acc(bname, id, false, taken, 0) }
                a.count++
                if (taken > a.latestDate) {
                    a.latestDate = taken
                    a.coverId = id
                    a.coverIsVideo = false
                    a.name = bname
                }
            }
        }

        // Video
        ctx.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DATE_TAKEN,
                MediaStore.Video.Media.BUCKET_ID,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME
            ),
            null, null,
            "${MediaStore.Video.Media.DATE_TAKEN} DESC"
        )?.use { c ->
            val idIx = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val dateIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
            val bidIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bnameIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            while (c.moveToNext()) {
                val id = c.getLong(idIx)
                val bid = c.getLong(bidIx)
                val bname = c.getString(bnameIx) ?: "Unknown"
                val taken = c.getLong(dateIx)
                val a = acc.getOrPut(bid) { Acc(bname, id, true, taken, 0) }
                a.count++
                if (taken > a.latestDate) {
                    a.latestDate = taken
                    a.coverId = id
                    a.coverIsVideo = true
                    a.name = bname
                }
            }
        }

        // Build list Album với cover là media mới nhất trong bucket
        return acc.map { (bid, a) ->
            val coverUri = if (a.coverIsVideo) {
                ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, a.coverId)
            } else {
                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, a.coverId)
            }
            Album(bucketId = bid, name = a.name, coverUri = coverUri, count = a.count)
        }.sortedByDescending { it.count } // hoặc sort theo thời gian mới nhất nếu muốn
    }

    /** Lấy toàn bộ media thuộc 1 bucketId (để mở album chi tiết). */
    fun queryByBucket(bucketId: Long): List<MediaItem> {
        val sel = "${MediaStore.MediaColumns.BUCKET_ID}=?"
        val args = arrayOf(bucketId.toString())
        val list = mutableListOf<MediaItem>()

        // Ảnh trong bucket
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT
            ),
            sel, args,
            "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        )?.use { c ->
            val idIx   = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val wIx    = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val hIx    = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            while (c.moveToNext()) {
                val id = c.getLong(idIx)
                list += MediaItem(
                    uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                    displayName = c.getString(nameIx) ?: "",
                    dateTaken = c.getLong(dateIx),
                    width = c.getInt(wIx),
                    height = c.getInt(hIx),
                    type = MediaType.IMAGE
                )
            }
        }

        // Video trong bucket
        ctx.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATE_TAKEN,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DURATION
            ),
            sel, args,
            "${MediaStore.Video.Media.DATE_TAKEN} DESC"
        )?.use { c ->
            val idIx   = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val dateIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
            val wIx    = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val hIx    = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val dIx    = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            while (c.moveToNext()) {
                val id = c.getLong(idIx)
                list += MediaItem(
                    uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                    displayName = c.getString(nameIx) ?: "",
                    dateTaken = c.getLong(dateIx),
                    width = c.getInt(wIx),
                    height = c.getInt(hIx),
                    durationMs = c.getLong(dIx),
                    type = MediaType.VIDEO
                )
            }
        }

        return list.sortedByDescending { it.dateTaken }
    }


    // Tab Photos
    private fun queryImages(): List<MediaItem> {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val cols = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        val out = mutableListOf<MediaItem>()
        ctx.contentResolver.query(
            uri, cols, null, null, "${MediaStore.Images.Media.DATE_TAKEN} DESC"
        )?.use { c ->
            val idIx   = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateIx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val wIx    = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val hIx    = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            while (c.moveToNext()) {
                val id = c.getLong(idIx)
                out += MediaItem(
                    uri = ContentUris.withAppendedId(uri, id),
                    displayName = c.getString(nameIx) ?: "",
                    dateTaken = c.getLong(dateIx),
                    width = c.getInt(wIx),
                    height = c.getInt(hIx),
                    type = MediaType.IMAGE
                )
            }
        }
        return out
    }

    private fun queryVideos(): List<MediaItem> {
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val cols = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_TAKEN,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION
        )
        val out = mutableListOf<MediaItem>()
        ctx.contentResolver.query(
            uri, cols, null, null, "${MediaStore.Video.Media.DATE_TAKEN} DESC"
        )?.use { c ->
            val idIx   = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val dateIx = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_TAKEN)
            val wIx    = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val hIx    = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val dIx    = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            while (c.moveToNext()) {
                val id = c.getLong(idIx)
                out += MediaItem(
                    uri = ContentUris.withAppendedId(uri, id),
                    displayName = c.getString(nameIx) ?: "",
                    dateTaken = c.getLong(dateIx),
                    width = c.getInt(wIx),
                    height = c.getInt(hIx),
                    durationMs = c.getLong(dIx),
                    type = MediaType.VIDEO
                )
            }
        }
        return out
    }

    // Tab Favourites: query theo tập URI
    suspend fun queryByUris(uris: Set<Uri>): List<MediaItem> {
        if (uris.isEmpty()) return emptyList()
        val cr = ctx.contentResolver
        val out = mutableListOf<MediaItem>()

        for (u in uris) {
            try {
                val mime = cr.getType(u) ?: ""
                if (mime.startsWith("video")) {
                    // ---- Video ----
                    val cols = arrayOf(
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DATE_TAKEN,
                        MediaStore.Video.Media.WIDTH,
                        MediaStore.Video.Media.HEIGHT,
                        MediaStore.Video.Media.DURATION
                    )
                    cr.query(u, cols, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            out += MediaItem(
                                uri = u,
                                displayName = getStringSafe(c, MediaStore.Video.Media.DISPLAY_NAME),
                                dateTaken = getLongSafe(c, MediaStore.Video.Media.DATE_TAKEN),
                                width = getIntSafe(c, MediaStore.Video.Media.WIDTH),
                                height = getIntSafe(c, MediaStore.Video.Media.HEIGHT),
                                durationMs = getLongSafe(c, MediaStore.Video.Media.DURATION),
                                type = MediaType.VIDEO
                            )
                        }
                    }
                } else {
                    // ---- Image (hoặc unknown => xem như ảnh) ----
                    val cols = arrayOf(
                        MediaStore.Images.Media.DISPLAY_NAME,
                        MediaStore.Images.Media.DATE_TAKEN,
                        MediaStore.Images.Media.WIDTH,
                        MediaStore.Images.Media.HEIGHT
                    )
                    cr.query(u, cols, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            out += MediaItem(
                                uri = u,
                                displayName = getStringSafe(c, MediaStore.Images.Media.DISPLAY_NAME),
                                dateTaken = getLongSafe(c, MediaStore.Images.Media.DATE_TAKEN),
                                width = getIntSafe(c, MediaStore.Images.Media.WIDTH),
                                height = getIntSafe(c, MediaStore.Images.Media.HEIGHT),
                                type = MediaType.IMAGE
                            )
                        }
                    }
                }
            } catch (_: SecurityException) {
                // quyền bị revoke -> bỏ qua
            } catch (_: Exception) {
                // file đã xóa/uri hỏng -> bỏ qua
            }
        }

        // sort theo thời điểm chụp
        return out.sortedByDescending { it.dateTaken }
    }

    // Helpers an toàn để lấy cột (tránh crash khi cột thiếu)
    private fun getStringSafe(c: Cursor, col: String): String {
        val ix = c.getColumnIndex(col)
        return if (ix >= 0 && !c.isNull(ix)) c.getString(ix) ?: "" else ""
    }

    private fun getLongSafe(c: Cursor, col: String): Long {
        val ix = c.getColumnIndex(col)
        return if (ix >= 0 && !c.isNull(ix)) c.getLong(ix) else 0L
    }

    private fun getIntSafe(c: Cursor, col: String): Int {
        val ix = c.getColumnIndex(col)
        return if (ix >= 0 && !c.isNull(ix)) c.getInt(ix) else 0
    }
}