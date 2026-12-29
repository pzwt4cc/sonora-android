package io.github.pzwt4cc.sonora_android.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import coil.size.Dimension
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

internal const val LOCAL_ARTWORK_SCHEME = "sonora-art"

data class LocalTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val hasNamedAlbum: Boolean,
    val albumKey: String,
    val durationMs: Long,
    val contentUri: Uri,
    val albumArtUri: Uri,
    val relativePath: String = "",
    val dateAddedSec: Long = 0L,
    val trackNumber: Int = 0,
    val year: Int = 0,
    val filePath: String = "",
)

object LocalMusicScanner {
    private const val MIN_DURATION_MS = 5_000L
    private val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    private val GENERIC_FOLDER_ALBUMS = setOf(
        "audio",
        "audiobooks",
        "dcim",
        "documents",
        "download",
        "downloads",
        "music",
        "notifications",
        "podcasts",
        "recordings",
        "ringtones",
        "sound_recorder",
        "sounds",
        "telegram",
        "telegram audio",
        "voice recorder",
        "whatsapp audio",
    )

    private val noArtTrackIds = ConcurrentHashMap.newKeySet<Long>()

    @Volatile
    private var imageLoaderInstalled = false

    private fun isGenericFolderAlbum(rawAlbum: String): Boolean =
        rawAlbum.trim().lowercase() in GENERIC_FOLDER_ALBUMS

    private fun localArtworkUri(trackId: Long, albumId: Long, allowAlbumFallback: Boolean): Uri =
        Uri.Builder()
            .scheme(LOCAL_ARTWORK_SCHEME)
            .authority("local")
            .appendPath(trackId.toString())
            .appendQueryParameter("albumId", albumId.toString())
            .appendQueryParameter("fallback", if (allowAlbumFallback) "1" else "0")
            .build()

    fun normalizeFolderPath(raw: String): String {
        val clean = raw.replace('\\', '/').trim().trim('/')
        return if (clean.isEmpty()) "" else "$clean/"
    }

    fun discoverFolders(tracks: List<LocalTrack>): List<String> =
        tracks
            .map { normalizeFolderPath(it.relativePath) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase() }

    fun filterByFolders(tracks: List<LocalTrack>, includedFolders: Set<String>): List<LocalTrack> {
        val normalized = includedFolders.map(::normalizeFolderPath).filter { it.isNotEmpty() }
        if (normalized.isEmpty()) return tracks
        return tracks.filter { track ->
            val path = normalizeFolderPath(track.relativePath)
            normalized.any { folder -> path.startsWith(folder, ignoreCase = true) }
        }
    }

    fun treeUriToRelativePath(uri: Uri): String? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            ?: uri.lastPathSegment
            ?: return null
        val afterColon = if (':' in docId) docId.substringAfter(':') else docId
        return normalizeFolderPath(afterColon).takeIf { it.isNotEmpty() }
    }

    fun ensureImageLoader(context: Context) {
        if (imageLoaderInstalled) return
        synchronized(this) {
            if (imageLoaderInstalled) return
            val appContext = context.applicationContext
            Coil.setImageLoader(
                ImageLoader.Builder(appContext)
                    .components {
                        add(LocalArtworkFetcherFactory(appContext))
                    }
                    .build(),
            )
            imageLoaderInstalled = true
        }
    }

    fun loadLocalArtworkBitmap(context: Context, uri: Uri, maxEdgePx: Int = 1024): Bitmap? {
        if (uri.scheme != LOCAL_ARTWORK_SCHEME) return null
        val trackId = uri.lastPathSegment?.toLongOrNull() ?: return null
        if (trackId in noArtTrackIds) return null

        val albumId = uri.getQueryParameter("albumId")?.toLongOrNull() ?: -1L
        val allowFallback = uri.getQueryParameter("fallback") == "1"

        val audioUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, trackId)
        val embedded = extractEmbeddedPicture(context, audioUri)
        if (embedded != null) {
            val decoded = decodeSampledBitmap(embedded, maxEdgePx)
            if (decoded != null) return decoded
        }

        if (allowFallback && albumId > 0L) {
            val fallbackUri = ContentUris.withAppendedId(ALBUM_ART_URI, albumId)
            val fallbackBytes = runCatching {
                context.contentResolver.openInputStream(fallbackUri)?.use { input ->
                    val maxBytes = 8 * 1024 * 1024
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) return@use null
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
            }.getOrNull()
            if (fallbackBytes != null) {
                val decoded = decodeSampledBitmap(fallbackBytes, maxEdgePx)
                if (decoded != null) return decoded
            }
        }

        noArtTrackIds.add(trackId)
        return null
    }

    private fun extractEmbeddedPicture(context: Context, audioUri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, audioUri)
            retriever.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxEdgePx: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / (sampleSize * 2) >= maxEdgePx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    @Suppress("DEPRECATION")
    fun scan(contentResolver: ContentResolver): List<LocalTrack> {
        noArtTrackIds.clear()
        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList += MediaStore.Audio.Media.RELATIVE_PATH
        }
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val tracks = mutableListOf<LocalTrack>()
        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projectionList.toTypedArray(),
            selection,
            selectionArgs,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val title = cursor.getString(titleCol).orEmpty().ifBlank { "Unknown Title" }
                val rawArtist = cursor.getString(artistCol).orEmpty()
                val artist = if (rawArtist.isBlank() || rawArtist == MediaStore.UNKNOWN_STRING) {
                    "Unknown Artist"
                } else {
                    rawArtist
                }
                val rawAlbum = cursor.getString(albumCol).orEmpty().trim()
                val hasNamedAlbum = rawAlbum.isNotBlank() &&
                    rawAlbum != MediaStore.UNKNOWN_STRING &&
                    !isGenericFolderAlbum(rawAlbum)
                val album = if (rawAlbum.isBlank() || rawAlbum == MediaStore.UNKNOWN_STRING) {
                    "Unknown Album"
                } else {
                    rawAlbum
                }
                val albumKey = if (hasNamedAlbum && albumId > 0L) {
                    "id:$albumId"
                } else {
                    "none:${album.lowercase()}"
                }
                val durationMs = cursor.getLong(durationCol)
                val dateAddedSec = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                val rawTrackNum = if (trackCol >= 0) cursor.getInt(trackCol) else 0
                val trackNumber = if (rawTrackNum >= 1000) rawTrackNum % 1000 else rawTrackNum
                val year = if (yearCol >= 0) cursor.getInt(yearCol) else 0
                val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val rawRelPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                val derivedRelPath = if (rawRelPath.isNotBlank()) {
                    normalizeFolderPath(rawRelPath)
                } else if (filePath.isNotBlank()) {
                    deriveRelativeFolder(filePath)
                } else {
                    ""
                }

                tracks += LocalTrack(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = albumId,
                    hasNamedAlbum = hasNamedAlbum,
                    albumKey = albumKey,
                    durationMs = durationMs,
                    contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    ),
                    albumArtUri = localArtworkUri(id, albumId, hasNamedAlbum),
                    relativePath = derivedRelPath,
                    dateAddedSec = dateAddedSec,
                    trackNumber = trackNumber,
                    year = year,
                    filePath = filePath,
                )
            }
        }
        return tracks
    }

    private fun deriveRelativeFolder(filePath: String): String {
        val parent = File(filePath).parent?.replace('\\', '/').orEmpty()
        val marker = "/storage/emulated/0/"
        val idx = parent.indexOf(marker, ignoreCase = true)
        val trimmed = if (idx >= 0) {
            parent.substring(idx + marker.length)
        } else {
            File(filePath).parentFile?.name.orEmpty()
        }
        return normalizeFolderPath(trimmed)
    }
}

private class LocalArtworkFetcherFactory(
    private val context: Context,
) : Fetcher.Factory<Uri> {
    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        if (data.scheme != LOCAL_ARTWORK_SCHEME) return null
        return LocalArtworkFetcher(context, data, options)
    }
}

private class LocalArtworkFetcher(
    private val context: Context,
    private val uri: Uri,
    private val options: Options,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val targetPx = max(
            (options.size.width as? Dimension.Pixels)?.px ?: 1024,
            (options.size.height as? Dimension.Pixels)?.px ?: 1024,
        ).coerceIn(128, 1024)
        val bitmap = LocalMusicScanner.loadLocalArtworkBitmap(context, uri, targetPx)
            ?: throw NoSuchElementException("No local artwork for $uri")
        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }
}
