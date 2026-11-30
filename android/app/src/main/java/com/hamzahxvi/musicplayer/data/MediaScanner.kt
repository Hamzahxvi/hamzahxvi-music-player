package com.hamzahxvi.musicplayer.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.hamzahxvi.musicplayer.model.Track

object MediaScanner {
    private val SUPPORTED_EXT = setOf("mp3", "flac", "wav", "ogg", "m4a")

    fun scanDeviceAudio(context: Context): List<Track> {
        val tracks = mutableListOf<Track>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 10000"

        context.contentResolver.query(
            collection,
            projection.toTypedArray(),
            selection,
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                val ext = displayName.substringAfterLast('.', "").lowercase()
                if (ext !in SUPPORTED_EXT) continue

                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id).toString()
                val filePath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                val relPath = if (relCol >= 0) cursor.getString(relCol) ?: "" else ""

                val folderName = extractFolderName(relPath, filePath)
                val relativeKey = buildPortableKey(folderName, displayName)

                val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                val title = rawTitle.ifEmpty { displayName.substringBeforeLast('.') }
                val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                val artist = if (rawArtist.isEmpty() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                val album = if (rawAlbum.isEmpty() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum

                tracks.add(
                    Track(
                        id = id,
                        contentUri = uri,
                        filePath = filePath,
                        relativeKey = relativeKey,
                        folderName = folderName,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        dateAddedSec = cursor.getLong(addedCol),
                        format = ext.uppercase(),
                    )
                )
            }
        }

        return tracks
    }

    internal fun extractFolderName(relativePath: String, filePath: String): String {
        val normRel = relativePath.replace('\\', '/').trim('/')
        if (normRel.isNotEmpty()) {
            return normRel.substringAfterLast('/')
        }
        val normFile = filePath.replace('\\', '/')
        val parent = normFile.substringBeforeLast('/', "")
        val folder = parent.substringAfterLast('/', "")
        return folder.ifEmpty { "Music" }
    }

    internal fun buildPortableKey(folderName: String, displayName: String): String {
        return "$folderName/$displayName"
    }
}
