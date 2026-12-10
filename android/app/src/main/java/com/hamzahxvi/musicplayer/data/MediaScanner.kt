package com.hamzahxvi.musicplayer.data

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

sealed class DeleteTrackResult {
    data object Deleted : DeleteTrackResult()
    data class NeedsConfirmation(val intentSender: IntentSender) : DeleteTrackResult()
    data class Failed(val reason: String) : DeleteTrackResult()
}

object MediaScanner {
    private val SUPPORTED_EXT = setOf("mp3", "flac", "wav", "ogg", "m4a")
    private val IGNORED_SYSTEM_FOLDERS = setOf(
        "notifications",
        "ringtones",
        "alarms",
        "whatsapp voice notes",
        "whatsapp audio",
        "call",
        "call recordings",
        "recordings",
        "voice recorder",
        "audiobooks",
    )

    /**
     * Triggers Android MediaScanner on common audio folders so newly added or deleted
     * files from File Manager are refreshed in MediaStore before querying.
     */
    suspend fun triggerMediaStoreRefresh(context: Context) {
        val dirs = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        ).filter { it.exists() && it.isDirectory }

        val pathsToScan = mutableListOf<String>()
        for (dir in dirs) {
            pathsToScan.add(dir.absolutePath)
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    pathsToScan.add(child.absolutePath)
                }
            }
        }
        if (pathsToScan.isEmpty()) return

        scanPathsBlocking(context, pathsToScan)
    }

    /**
     * Resolves an Android SAF OpenDocumentTree URI (e.g. primary:Music/Japanese or primary:Download)
     * into (folderName, physicalDirOrNull) so it can be scanned and added to the library.
     */
    fun resolveFolderFromTreeUri(treeUri: Uri): Pair<String, File?>? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri) ?: return null
            val parts = docId.split(":", limit = 2)
            val volume = parts.getOrNull(0).orEmpty()
            val relPath = parts.getOrNull(1).orEmpty().trim('/')
            val folderName = relPath.substringAfterLast('/', "").ifBlank {
                if (volume.equals("primary", ignoreCase = true)) "Internal Storage" else volume
            }
            val dir = if (volume.equals("primary", ignoreCase = true)) {
                if (relPath.isEmpty()) {
                    Environment.getExternalStorageDirectory()
                } else {
                    File(Environment.getExternalStorageDirectory(), relPath)
                }
            } else {
                null
            }
            folderName to dir
        } catch (_: Exception) {
            null
        }
    }

    suspend fun scanDirectoryForAudio(context: Context, dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        val paths = mutableListOf(dir.absolutePath)
        dir.listFiles()?.forEach { child ->
            if (child.isFile) {
                val ext = child.extension.lowercase()
                if (ext in SUPPORTED_EXT) {
                    paths.add(child.absolutePath)
                }
            } else if (child.isDirectory) {
                paths.add(child.absolutePath)
            }
        }
        scanPathsBlocking(context, paths)
    }

    private suspend fun scanPathsBlocking(context: Context, pathsToScan: List<String>) {
        if (pathsToScan.isEmpty()) return
        withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine { cont ->
                val remaining = AtomicInteger(pathsToScan.size)
                MediaScannerConnection.scanFile(
                    context,
                    pathsToScan.toTypedArray(),
                    null,
                ) { _, _ ->
                    if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                        cont.resume(Unit)
                    }
                }
            }
        }
    }

    fun scanDeviceAudio(context: Context): List<Track> {
        val tracks = mutableListOf<Track>()
        val seenKeys = mutableSetOf<String>()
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
            MediaStore.Audio.Media.SIZE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection.add(MediaStore.Audio.Media.RELATIVE_PATH)
            projection.add(MediaStore.Audio.Media.IS_PENDING)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projection.add(MediaStore.Audio.Media.IS_TRASHED)
            projection.add(MediaStore.Audio.Media.GENRE)
        }

        val selectionParts = mutableListOf(
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 10000)",
            "${MediaStore.Audio.Media.SIZE} > 0",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selectionParts.add("${MediaStore.Audio.Media.IS_PENDING} = 0")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts.add("${MediaStore.Audio.Media.IS_TRASHED} = 0")
        }
        val selection = selectionParts.joinToString(" AND ")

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
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                if (displayName.startsWith(".trashed-", ignoreCase = true)) continue
                val ext = displayName.substringAfterLast('.', "").lowercase()
                if (ext !in SUPPORTED_EXT) continue

                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                val filePath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                val relPath = if (relCol >= 0) cursor.getString(relCol) ?: "" else ""
                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L

                // Verify the underlying file actually exists and wasn't deleted in File Manager
                if (!verifyAudioExists(context, uri, filePath)) {
                    continue
                }

                val folderName = extractFolderName(relPath, filePath)
                if (folderName.lowercase() in IGNORED_SYSTEM_FOLDERS) continue

                val relativeKey = buildPortableKey(folderName, displayName)
                if (!seenKeys.add(relativeKey.lowercase())) continue

                val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                val title = rawTitle.ifEmpty { displayName.substringBeforeLast('.') }
                val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                val artist = if (rawArtist.isEmpty() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                val album = if (rawAlbum.isEmpty() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum
                val rawGenre = if (genreCol >= 0) cursor.getString(genreCol)?.trim().orEmpty() else ""
                val genre = if (rawGenre == "<unknown>") "" else rawGenre

                tracks.add(
                    Track(
                        id = id,
                        contentUri = uri.toString(),
                        filePath = filePath,
                        relativeKey = relativeKey,
                        folderName = folderName,
                        title = title,
                        artist = artist,
                        album = album,
                        genre = genre,
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        dateAddedSec = cursor.getLong(addedCol),
                        sizeBytes = sizeBytes,
                        format = ext.uppercase(),
                    )
                )
            }
        }

        return tracks
    }

    /**
     * Checks whether a MediaStore audio entry still physically exists on storage.
     * Fixes Android's stale MediaStore cache after deleting songs in File Manager.
     */
    private fun verifyAudioExists(context: Context, uri: Uri, filePath: String): Boolean {
        if (filePath.isNotBlank()) {
            val f = File(filePath)
            // If direct path is readable by our app, trust physical existence immediately
            if (f.isFile) {
                return f.length() > 0L
            }
            // If parent directory exists and is readable, and the file is absent, it was deleted!
            val parent = f.parentFile
            if (parent != null && parent.exists() && parent.canRead() && !f.exists()) {
                return false
            }
        }
        // Scoped-storage safe check via ContentResolver
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                val len = afd.length
                val declared = afd.declaredLength
                len > 0L || declared > 0L || (len == -1L && afd.fileDescriptor.valid())
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Saves a local audio file cleanly into public Music/<folderName>/ via MediaStore so it
     * persists permanently on phone storage and plays 100% offline.
     */
    fun saveAudioFileToMusicStore(
        context: Context,
        sourceFile: File,
        folderName: String,
        displayName: String,
    ): Uri? {
        val cleanFolder = sanitizeFolderName(folderName)
        val mime = guessAudioMime(displayName)
        val isDownloadRoot = cleanFolder.equals("Download", ignoreCase = true) ||
            cleanFolder.equals("Downloads", ignoreCase = true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (isDownloadRoot) {
                val relPath = "${Environment.DIRECTORY_DOWNLOADS}/"
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                try {
                    context.contentResolver.delete(
                        collection,
                        "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?",
                        arrayOf(displayName, relPath),
                    )
                } catch (_: Exception) {
                }

                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val uri = context.contentResolver.insert(collection, values) ?: return null
                return try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { inp ->
                            inp.copyTo(out, bufferSize = 64 * 1024)
                        }
                    } ?: throw IllegalStateException("Could not open MediaStore Downloads output stream")

                    val done = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    context.contentResolver.update(uri, done, null, null)

                    // Trigger MediaScanner on the saved file so MediaStore.Audio indexes it immediately
                    val publicFile = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        displayName,
                    )
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(publicFile.absolutePath),
                        arrayOf(mime),
                        null,
                    )
                    uri
                } catch (e: Exception) {
                    try {
                        context.contentResolver.delete(uri, null, null)
                    } catch (_: Exception) {
                    }
                    null
                }
            }

            val relPath = if (cleanFolder.equals("Music", ignoreCase = true) || cleanFolder.isEmpty()) {
                "${Environment.DIRECTORY_MUSIC}/"
            } else {
                "${Environment.DIRECTORY_MUSIC}/$cleanFolder/"
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

            // Remove stale matching entry owned by our app if re-syncing
            try {
                context.contentResolver.delete(
                    collection,
                    "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} = ?",
                    arrayOf(displayName, relPath),
                )
            } catch (_: Exception) {
            }

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }

            val uri = context.contentResolver.insert(collection, values) ?: return null
            return try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { inp ->
                        inp.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Could not open MediaStore output stream")

                val done = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, done, null, null)
                uri
            } catch (e: Exception) {
                try {
                    context.contentResolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
                null
            }
        } else {
            val targetDir = if (isDownloadRoot) {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            } else {
                val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                if (cleanFolder.equals("Music", ignoreCase = true) || cleanFolder.isEmpty()) {
                    musicRoot
                } else {
                    File(musicRoot, cleanFolder)
                }
            }
            targetDir.mkdirs()
            val dest = File(targetDir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
            return Uri.fromFile(dest)
        }
    }

    /**
     * Moves an app-created audio track (such as a downloaded MP3) into Music/<targetFolder>/.
     */
    fun moveTrackToFolder(context: Context, track: Track, targetFolder: String): Boolean {
        val cleanFolder = sanitizeFolderName(targetFolder)
        val uri = Uri.parse(track.contentUri)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val newRelPath = if (cleanFolder.equals("Music", ignoreCase = true) || cleanFolder.isEmpty()) {
                "${Environment.DIRECTORY_MUSIC}/"
            } else {
                "${Environment.DIRECTORY_MUSIC}/$cleanFolder/"
            }
            return try {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, newRelPath)
                }
                val updated = context.contentResolver.update(uri, values, null, null)
                if (updated > 0) {
                    true
                } else {
                    // Fallback: copy into new folder if we didn't own the original MediaStore row
                    copyTrackToFolderFallback(context, track, cleanFolder)
                }
            } catch (_: Exception) {
                copyTrackToFolderFallback(context, track, cleanFolder)
            }
        } else {
            val src = File(track.filePath)
            if (!src.isFile) return false
            val musicRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val destDir = File(musicRoot, cleanFolder).apply { mkdirs() }
            val dest = File(destDir, src.name)
            val moved = src.renameTo(dest) || run {
                src.copyTo(dest, overwrite = true)
                src.delete()
            }
            if (moved) {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(src.absolutePath, dest.absolutePath),
                    null,
                    null,
                )
            }
            return moved
        }
    }

    private fun copyTrackToFolderFallback(context: Context, track: Track, cleanFolder: String): Boolean {
        val fileName = track.relativeKey.substringAfterLast('/')
        val tmp = File(context.cacheDir, "move_tmp_$fileName")
        return try {
            context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use { inp ->
                tmp.outputStream().use { out -> inp.copyTo(out) }
            } ?: return false
            val saved = saveAudioFileToMusicStore(context, tmp, cleanFolder, fileName)
            if (saved != null) {
                try {
                    context.contentResolver.delete(Uri.parse(track.contentUri), null, null)
                } catch (_: Exception) {
                }
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        } finally {
            tmp.delete()
        }
    }

    /**
     * Deletes an audio file from the phone cleanly across Android 8–15.
     * On Android 11+, non-app-owned MediaStore files return a system IntentSender confirmation.
     */
    fun deleteTrackFromDevice(context: Context, track: Track): DeleteTrackResult {
        val uri = Uri.parse(track.contentUri)
        try {
            val rows = context.contentResolver.delete(uri, null, null)
            if (rows > 0) {
                return DeleteTrackResult.Deleted
            }
        } catch (se: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pending = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                return DeleteTrackResult.NeedsConfirmation(pending.intentSender)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && se is RecoverableSecurityException) {
                return DeleteTrackResult.NeedsConfirmation(se.userAction.actionIntent.intentSender)
            }
        } catch (_: Exception) {
        }

        // Direct file fallback (for legacy storage or files outside MediaStore ownership)
        if (track.filePath.isNotBlank()) {
            val f = File(track.filePath)
            if (f.isFile && f.delete()) {
                MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), null, null)
                return DeleteTrackResult.Deleted
            }
        }

        // Final Android 11+ MediaStore confirmation fallback if rows == 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return try {
                val pending = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                DeleteTrackResult.NeedsConfirmation(pending.intentSender)
            } catch (e: Exception) {
                DeleteTrackResult.Failed(e.message ?: "Unable to delete track from device")
            }
        }

        return DeleteTrackResult.Failed("Android blocked deleting this file.")
    }

    internal fun sanitizeFolderName(name: String): String {
        return name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifEmpty { "Music" }
    }

    fun sanitizeFileStem(title: String): String {
        return title
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.')
            .take(120)
    }

    /**
     * Renames an audio file's filename to "<Title>.<ext>" via MediaStore DISPLAY_NAME
     * (or direct File.renameTo fallback). Returns Pair(newRelativeKey, newFilePath) on success.
     */
    fun renameTrackFileOnDevice(
        context: Context,
        track: Track,
        newTitle: String,
    ): Pair<String, String>? {
        val safeStem = sanitizeFileStem(newTitle)
        if (safeStem.isEmpty()) return null
        val ext = track.relativeKey.substringAfterLast('.', track.format.lowercase().ifBlank { "mp3" })
        val currentDisplay = track.relativeKey.substringAfterLast('/')
        val targetDisplay = "$safeStem.$ext"
        if (currentDisplay == targetDisplay) return null

        val uri = Uri.parse(track.contentUri)
        // 1. Try MediaStore DISPLAY_NAME update (cleanest on Android 10+)
        try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, targetDisplay)
                put(MediaStore.Audio.Media.TITLE, newTitle.trim())
            }
            val updatedRows = context.contentResolver.update(uri, values, null, null)
            if (updatedRows > 0) {
                val newRelKey = buildPortableKey(track.folderName, targetDisplay)
                val newPath = if (track.filePath.contains('/')) {
                    track.filePath.substringBeforeLast('/') + "/" + targetDisplay
                } else {
                    track.filePath
                }
                return newRelKey to newPath
            }
        } catch (_: Exception) {
        }

        // 2. Direct file rename fallback (works when app has direct filesystem access)
        if (track.filePath.isNotBlank()) {
            try {
                val oldFile = File(track.filePath)
                val parent = oldFile.parentFile
                if (oldFile.isFile && parent != null) {
                    var targetFile = File(parent, targetDisplay)
                    if (targetFile.exists() && !targetFile.absolutePath.equals(oldFile.absolutePath, ignoreCase = true)) {
                        var n = 2
                        while (targetFile.exists() && n < 500) {
                            targetFile = File(parent, "$safeStem ($n).$ext")
                            n++
                        }
                    }
                    if (oldFile.renameTo(targetFile)) {
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(oldFile.absolutePath, targetFile.absolutePath),
                            null,
                            null,
                        )
                        val newRelKey = buildPortableKey(track.folderName, targetFile.name)
                        return newRelKey to targetFile.absolutePath
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun guessAudioMime(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "m4a" -> "audio/mp4"
        else -> "audio/mpeg"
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
