package com.hamzahxvi.musicplayer.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.hamzahxvi.musicplayer.data.OnlineLyricsClient
import com.hamzahxvi.musicplayer.model.LyricEntry
import com.hamzahxvi.musicplayer.model.Track
import kotlinx.coroutines.launch

private val QUICK_LANGUAGES = listOf("Japanese", "Romaji", "English", "Malay", "Korean", "Chinese")
private val TRANSLATE_TARGETS = listOf(
    "Romaji" to "romaji",
    "English" to "en",
    "Malay" to "ms",
    "Indonesian" to "id",
    "Japanese" to "ja",
    "Korean" to "ko",
    "Chinese" to "zh-CN",
    "Arabic" to "ar",
    "Spanish" to "es",
    "French" to "fr",
)

@Composable
fun EditTrackDetailsDialog(
    track: Track,
    initialLyrics: List<LyricEntry>,
    onDismiss: () -> Unit,
    onDeleteTrack: (() -> Unit)? = null,
    onSave: (
        title: String,
        artist: String,
        album: String,
        genre: String,
        newCoverUri: Uri?,
        removeCover: Boolean,
        lyrics: List<LyricEntry>,
    ) -> Unit,
) {
    var title by remember(track.relativeKey) { mutableStateOf(track.title) }
    var artist by remember(track.relativeKey) { mutableStateOf(track.artist) }
    var album by remember(track.relativeKey) { mutableStateOf(track.album) }
    var genre by remember(track.relativeKey) { mutableStateOf(track.genre) }
    var pickedCoverUri by remember(track.relativeKey) { mutableStateOf<Uri?>(null) }
    var pendingCropUri by remember(track.relativeKey) { mutableStateOf<Uri?>(null) }
    var removeCover by remember(track.relativeKey) { mutableStateOf(false) }

    var entries by remember(track.relativeKey, initialLyrics) {
        mutableStateOf(initialLyrics)
    }
    var activeLang by remember(track.relativeKey, initialLyrics) {
        mutableStateOf(initialLyrics.firstOrNull()?.language ?: "")
    }
    var showAddLangPrompt by remember { mutableStateOf(false) }
    var customLangInput by remember { mutableStateOf("") }
    var confirmDeleteLang by remember { mutableStateOf<String?>(null) }
    var confirmDeleteSong by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var selectedTranslateTarget by remember { mutableStateOf(TRANSLATE_TARGETS.first()) }
    var translateMenuExpanded by remember { mutableStateOf(false) }
    var translatingLyrics by remember { mutableStateOf(false) }
    var translateError by remember { mutableStateOf<String?>(null) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    fun addOrSelectLanguage(lang: String) {
        val clean = lang.trim()
        if (clean.isEmpty()) return
        val existing = entries.find { it.language.equals(clean, ignoreCase = true) }
        if (existing != null) {
            activeLang = existing.language
        } else {
            entries = entries + LyricEntry(clean, "")
            activeLang = clean
        }
    }

    val activeEntry = entries.find { it.language == activeLang }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        containerColor = GlassColors.ModalFill,
        shape = RoundedCornerShape(28.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Edit Music Details",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .frostedCapsule(fillColor = GlassColors.PillFill, borderColor = GlassColors.SubtleBorder)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(16.dp))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Album Art picker row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AlbumArtBox(
                        contentUri = if (removeCover) null else track.contentUri,
                        customCoverPath = if (removeCover) null else track.customCoverPath,
                        previewUri = if (removeCover) null else pickedCoverUri,
                        size = 64.dp,
                        cornerRadius = 14.dp,
                        maxDecodePx = 256,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .frostedPill(active = pickedCoverUri != null)
                                .clickable { coverPicker.launch("image/*") }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (pickedCoverUri != null) "New Cover Selected ✓" else "Choose Album Art",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        if (track.customCoverPath != null || pickedCoverUri != null) {
                            Text(
                                text = "Reset to original cover",
                                color = GlassColors.HeartPink,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable {
                                    pickedCoverUri = null
                                    removeCover = true
                                },
                            )
                        }
                    }
                }

                // Title / Artist / Album / Genre fields
                DetailField(label = "Title", value = title, onValueChange = { title = it })
                DetailField(label = "Artist", value = artist, onValueChange = { artist = it })
                DetailField(label = "Album", value = album, onValueChange = { album = it })
                DetailField(label = "Genre", value = genre, onValueChange = { genre = it })

                Spacer(modifier = Modifier.height(2.dp))

                // Multi-Language Lyrics section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "MULTI-LANGUAGE LYRICS (${entries.size})",
                        color = Color.White.copy(alpha = 0.50f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                    Row(
                        modifier = Modifier
                            .frostedPill(active = false)
                            .clickable { showAddLangPrompt = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Text("Add Language", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                // Quick language pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (e in entries) {
                        val selected = e.language == activeLang
                        Row(
                            modifier = Modifier
                                .frostedPill(active = selected)
                                .clickable { activeLang = e.language }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = e.language,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove ${e.language}",
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(13.dp)
                                    .clickable {
                                        confirmDeleteLang = e.language
                                    },
                            )
                        }
                    }

                    for (quick in QUICK_LANGUAGES) {
                        if (entries.none { it.language.equals(quick, ignoreCase = true) }) {
                            Box(
                                modifier = Modifier
                                    .frostedPill(active = false)
                                    .clickable { addOrSelectLanguage(quick) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text("+ $quick", color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
                            }
                        }
                    }
                }

                if (activeEntry != null) {
                    // Translate / Romaji Toolbar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .frostedPill(active = false)
                                    .clickable { translateMenuExpanded = true }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = selectedTranslateTarget.first,
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Target language",
                                    tint = Color.White.copy(alpha = 0.70f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = translateMenuExpanded,
                                onDismissRequest = { translateMenuExpanded = false },
                                containerColor = GlassColors.ModalFill,
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                for (target in TRANSLATE_TARGETS) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = target.first,
                                                color = if (selectedTranslateTarget == target) Color.White else Color.White.copy(alpha = 0.72f),
                                                fontSize = 12.sp,
                                                fontWeight = if (selectedTranslateTarget == target) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            selectedTranslateTarget = target
                                            translateMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .frostedPill(active = true)
                                .clickable(enabled = activeEntry.content.isNotBlank() && !translatingLyrics) {
                                    val srcText = activeEntry.content.trim()
                                    if (srcText.isNotEmpty() && !translatingLyrics) {
                                        translatingLyrics = true
                                        translateError = null
                                        scope.launch {
                                            try {
                                                val res = OnlineLyricsClient.translateLyrics(srcText, selectedTranslateTarget.second)
                                                val targetLabel = selectedTranslateTarget.first
                                                val existingIdx = entries.indexOfFirst { it.language.equals(targetLabel, ignoreCase = true) }
                                                entries = if (existingIdx >= 0) {
                                                    entries.mapIndexed { idx, item ->
                                                        if (idx == existingIdx) item.copy(content = res.translatedText) else item
                                                    }
                                                } else {
                                                    entries + LyricEntry(targetLabel, res.translatedText)
                                                }
                                                activeLang = entries.find { it.language.equals(targetLabel, ignoreCase = true) }?.language ?: targetLabel
                                            } catch (e: Exception) {
                                                translateError = e.message ?: "Translation failed. Check internet connection."
                                            } finally {
                                                translatingLyrics = false
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (translatingLyrics) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Translating...", color = Color.White, fontSize = 11.5.sp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Translate / Romaji",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (translateError != null) {
                        Text(
                            text = translateError ?: "",
                            color = GlassColors.HeartPink,
                            fontSize = 11.sp,
                        )
                    }

                    OutlinedTextField(
                        value = activeEntry.content,
                        onValueChange = { newText ->
                            entries = entries.map { e ->
                                if (e.language == activeEntry.language) e.copy(content = newText) else e
                            }
                        },
                        placeholder = {
                            Text("Paste or type ${activeEntry.language} lyrics...", color = Color.White.copy(alpha = 0.38f), fontSize = 12.sp)
                        },
                        minLines = 5,
                        maxLines = 10,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White.copy(alpha = 0.30f),
                            unfocusedBorderColor = GlassColors.SubtleBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = GlassColors.FieldFill,
                            unfocusedContainerColor = GlassColors.FieldFill,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (onDeleteTrack != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(GlassColors.DestructiveRed.copy(alpha = 0.12f))
                            .border(1.dp, GlassColors.DestructiveRed.copy(alpha = 0.30f), CircleShape)
                            .clickable { confirmDeleteSong = true }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = GlassColors.DestructiveRed,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Delete Song from Device",
                            color = GlassColors.DestructiveRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier
                    .frostedPill(active = true)
                    .clickable {
                        val cleanedLyrics = entries.filter { it.content.isNotBlank() }
                        onSave(
                            title.trim().ifEmpty { track.title },
                            artist.trim().ifEmpty { "Unknown Artist" },
                            album.trim().ifEmpty { "Unknown Album" },
                            genre.trim(),
                            pickedCoverUri,
                            removeCover,
                            cleanedLyrics,
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text("Save Tags", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Box(
                modifier = Modifier
                    .frostedPill(active = false)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text("Close", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        },
    )

    pendingCropUri?.let { cropSource ->
        ImageCropDialog(
            sourceUri = cropSource,
            title = "Crop Album Art",
            onConfirm = { croppedUri ->
                pickedCoverUri = croppedUri
                removeCover = false
                pendingCropUri = null
            },
            onCancel = { pendingCropUri = null },
        )
    }

    if (showAddLangPrompt) {
        AlertDialog(
            onDismissRequest = { showAddLangPrompt = false },
            containerColor = AppColors.Slate900,
            title = { Text("Add Lyrics Language", color = AppColors.Slate100, fontSize = 15.sp) },
            text = {
                OutlinedTextField(
                    value = customLangInput,
                    onValueChange = { customLangInput = it },
                    placeholder = { Text("e.g. Indonesian, Arabic, Romaji", color = AppColors.Slate500) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal500,
                        unfocusedBorderColor = AppColors.Slate700,
                        focusedTextColor = AppColors.Slate100,
                        unfocusedTextColor = AppColors.Slate100,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        addOrSelectLanguage(customLangInput)
                        customLangInput = ""
                        showAddLangPrompt = false
                    },
                ) {
                    Text("Add", color = AppColors.Teal400, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddLangPrompt = false }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }

    confirmDeleteLang?.let { langToDelete ->
        AlertDialog(
            onDismissRequest = { confirmDeleteLang = null },
            containerColor = AppColors.Slate900,
            title = {
                Text(
                    text = "Delete Lyrics?",
                    color = AppColors.Slate100,
                    fontSize = 16.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete the \"$langToDelete\" lyrics for \"${track.title}\"?",
                    color = AppColors.Slate300,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = entries.filterNot { it.language == langToDelete }
                        entries = next
                        if (activeLang == langToDelete) {
                            activeLang = next.firstOrNull()?.language ?: ""
                        }
                        confirmDeleteLang = null
                    },
                ) {
                    Text("Delete", color = AppColors.Rose400, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteLang = null }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }

    if (confirmDeleteSong && onDeleteTrack != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSong = false },
            containerColor = AppColors.Slate900,
            title = {
                Text(
                    text = "Delete Song?",
                    color = AppColors.Slate100,
                    fontSize = 16.sp,
                    fontFamily = EditorialSerif,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "Permanently delete \"${track.title}\" from your phone? This removes the audio file and removes it from your playlists.",
                    color = AppColors.Slate300,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteSong = false
                        onDeleteTrack()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Rose400,
                        contentColor = AppColors.Slate950,
                    ),
                ) {
                    Text("Delete Permanently", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSong = false }) {
                    Text("Cancel", color = AppColors.Slate400)
                }
            },
        )
    }
}

@Composable
private fun DetailField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.White.copy(alpha = 0.30f),
            unfocusedBorderColor = GlassColors.SubtleBorder,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = GlassColors.FieldFill,
            unfocusedContainerColor = GlassColors.FieldFill,
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
