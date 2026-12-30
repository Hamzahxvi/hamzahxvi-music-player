package com.hamzahxvi.musicplayer.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.hamzahxvi.musicplayer.model.PersistedLibraryState
import com.hamzahxvi.musicplayer.model.Playlist
import com.hamzahxvi.musicplayer.model.SyncBundleDto
import com.hamzahxvi.musicplayer.model.SyncImportResult
import com.hamzahxvi.musicplayer.model.SyncPlaylistDto
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class LibraryStore(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val stateFile: File get() = File(context.filesDir, "library_state.json")
    private val coversDir: File get() = File(context.filesDir, "playlist_covers").apply { mkdirs() }

    fun loadState(): PersistedLibraryState {
        if (!stateFile.isFile) return PersistedLibraryState()
        return try {
            val loaded = json.decodeFromString<PersistedLibraryState>(stateFile.readText())
            val coercedTheme = com.hamzahxvi.musicplayer.ui.coerceThemeId(loaded.themeId)
            if (loaded.themeId == coercedTheme) loaded else loaded.copy(themeId = coercedTheme)
        } catch (_: Exception) {
            PersistedLibraryState()
        }
    }

    fun saveState(state: PersistedLibraryState) {
        try {
            stateFile.writeText(json.encodeToString(state))
        } catch (_: Exception) {
        }
    }

    fun getPlaylistCoverFile(fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val f = File(coversDir, fileName)
        return if (f.isFile) f else null
    }

    fun saveCoverFromUri(uri: Uri): String? {
        return try {
            val mime = context.contentResolver.getType(uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return null
            saveCoverBytes(bytes, mime)
        } catch (_: Exception) {
            null
        }
    }

    fun saveCoverBytes(bytes: ByteArray, mime: String?): String? {
        if (bytes.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        val ext = when {
            mime?.contains("png", ignoreCase = true) == true -> "png"
            mime?.contains("gif", ignoreCase = true) == true -> "gif"
            else -> "jpg"
        }
        val name = "$hex.$ext"
        val out = File(coversDir, name)
        if (!out.exists()) {
            out.writeBytes(bytes)
        }
        return name
    }

    fun importSyncBundle(
        bundle: SyncBundleDto,
        tracks: List<Track>,
        currentState: PersistedLibraryState,
    ): Pair<PersistedLibraryState, SyncImportResult> {
        return mergeSyncBundle(
            bundle = bundle,
            tracks = tracks,
            currentState = currentState,
            saveCover = { b64, mime ->
                try {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    saveCoverBytes(bytes, mime)
                } catch (_: Exception) {
                    null
                }
            },
        )
    }

    fun importSyncJson(
        rawJson: String,
        tracks: List<Track>,
        currentState: PersistedLibraryState,
    ): Pair<PersistedLibraryState, SyncImportResult> {
        val bundle = json.decodeFromString<SyncBundleDto>(rawJson)
        return importSyncBundle(bundle, tracks, currentState)
    }

    fun exportSyncJson(
        state: PersistedLibraryState,
        tracks: List<Track>,
    ): String {
        val validKeys = tracks.map { it.relativeKey }.toSet()
        val ordered = buildList {
            val seen = mutableSetOf<String>()
            for (k in state.customTrackOrder) {
                if (k in validKeys && seen.add(k)) add(k)
            }
            for (t in tracks) {
                if (seen.add(t.relativeKey)) add(t.relativeKey)
            }
        }

        val playlists = state.playlists.map { pl ->
            val coverFile = getPlaylistCoverFile(pl.coverFileName)
            val coverB64 = coverFile?.let {
                try {
                    Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)
                } catch (_: Exception) {
                    null
                }
            }
            val mime = when (coverFile?.extension?.lowercase()) {
                "png" -> "image/png"
                "gif" -> "image/gif"
                else -> if (coverB64 != null) "image/jpeg" else null
            }
            SyncPlaylistDto(
                name = pl.name,
                description = pl.description,
                coverBase64 = coverB64,
                coverMime = mime,
                trackKeys = pl.trackKeys,
            )
        }

        val bundle = SyncBundleDto(
            version = 1,
            exportedAt = System.currentTimeMillis() / 1000L,
            favourites = state.favourites,
            playlists = playlists,
            customTrackOrder = ordered,
        )
        return json.encodeToString(bundle)
    }

    companion object {
        fun mergeSyncBundle(
            bundle: SyncBundleDto,
            tracks: List<Track>,
            currentState: PersistedLibraryState,
            saveCover: (String, String?) -> String? = { _, _ -> null },
        ): Pair<PersistedLibraryState, SyncImportResult> {
            val exactMap = mutableMapOf<String, String>()
            val fnameCounts = mutableMapOf<String, Int>()
            val fnameMap = mutableMapOf<String, String>()

            for (t in tracks) {
                exactMap[t.relativeKey.replace('\\', '/').lowercase()] = t.relativeKey
                val fname = t.relativeKey.substringAfterLast('/').lowercase()
                fnameCounts[fname] = (fnameCounts[fname] ?: 0) + 1
                fnameMap[fname] = t.relativeKey
            }

            fun resolveKey(key: String): String? {
                val norm = key.replace('\\', '/').lowercase()
                exactMap[norm]?.let { return it }
                val fname = norm.substringAfterLast('/')
                if (fnameCounts[fname] == 1) {
                    return fnameMap[fname]
                }
                return null
            }

            val matchedKeys = mutableSetOf<String>()
            val unmatchedKeys = mutableSetOf<String>()

            // 1. Merge favourites
            val favSet = currentState.favourites.toMutableSet()
            var favRestored = 0
            for (rawKey in bundle.favourites) {
                val resolved = resolveKey(rawKey)
                if (resolved != null) {
                    matchedKeys.add(resolved)
                    if (favSet.add(resolved)) favRestored++
                } else {
                    unmatchedKeys.add(rawKey)
                }
            }

            // 2. Merge playlists by name
            val existingByName = currentState.playlists
                .associateBy { it.name.lowercase() }
                .toMutableMap()
            val mergedPlaylists = mutableListOf<Playlist>()
            var playlistsMerged = 0

            for (sp in bundle.playlists) {
                val existing = existingByName.remove(sp.name.lowercase())
                val coverFileName = sp.coverBase64?.let { saveCover(it, sp.coverMime) }
                    ?: existing?.coverFileName

                val resolvedTracks = mutableListOf<String>()
                val seenInPl = mutableSetOf<String>()
                for (k in sp.trackKeys) {
                    val resolved = resolveKey(k)
                    if (resolved != null) {
                        matchedKeys.add(resolved)
                        if (seenInPl.add(resolved)) resolvedTracks.add(resolved)
                    } else {
                        unmatchedKeys.add(k)
                    }
                }
                existing?.trackKeys?.forEach { localK ->
                    if (seenInPl.add(localK)) resolvedTracks.add(localK)
                }

                mergedPlaylists.add(
                    Playlist(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        name = sp.name,
                        description = sp.description,
                        coverFileName = coverFileName,
                        trackKeys = resolvedTracks,
                    )
                )
                playlistsMerged++
            }
            mergedPlaylists.addAll(existingByName.values)

            // 3. Apply custom track order
            val newOrder = mutableListOf<String>()
            val seenOrder = mutableSetOf<String>()
            for (k in bundle.customTrackOrder) {
                val resolved = resolveKey(k)
                if (resolved != null) {
                    matchedKeys.add(resolved)
                    if (seenOrder.add(resolved)) newOrder.add(resolved)
                } else {
                    unmatchedKeys.add(k)
                }
            }
            for (t in tracks) {
                if (seenOrder.add(t.relativeKey)) newOrder.add(t.relativeKey)
            }

            val nextState = currentState.copy(
                favourites = favSet.toList(),
                playlists = mergedPlaylists,
                customTrackOrder = newOrder,
            )

            return nextState to SyncImportResult(
                playlistsMerged = playlistsMerged,
                favouritesRestored = favRestored,
                tracksMatched = matchedKeys.size,
                tracksUnmatched = unmatchedKeys.size,
            )
        }
    }
}
