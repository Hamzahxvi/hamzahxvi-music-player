package com.hamzahxvi.musicplayer.data

import com.hamzahxvi.musicplayer.model.LyricEntry

object LyricsParser {
    private const val PREFIX = "=== ["
    private const val SUFFIX = "] ==="

    fun parse(raw: String?): List<LyricEntry> {
        if (raw.isNullOrBlank()) return emptyList()

        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val entries = mutableListOf<LyricEntry>()
        var currentLang: String? = null
        val currentLines = mutableListOf<String>()
        var foundHeader = false

        for (line in normalized.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith(PREFIX) &&
                trimmed.endsWith(SUFFIX) &&
                trimmed.length > PREFIX.length + SUFFIX.length
            ) {
                foundHeader = true
                currentLang?.let { lang ->
                    entries.add(
                        LyricEntry(
                            language = lang,
                            content = currentLines.joinToString("\n").trim(),
                        )
                    )
                    currentLines.clear()
                }
                currentLang = trimmed
                    .substring(PREFIX.length, trimmed.length - SUFFIX.length)
                    .trim()
            } else if (foundHeader) {
                currentLines.add(line)
            }
        }

        currentLang?.let { lang ->
            entries.add(
                LyricEntry(
                    language = lang,
                    content = currentLines.joinToString("\n").trim(),
                )
            )
        }

        if (!foundHeader) {
            return listOf(
                LyricEntry(
                    language = "Original",
                    content = normalized.trim(),
                )
            )
        }

        return entries.filter { it.language.isNotBlank() && it.content.isNotBlank() }
    }
}
