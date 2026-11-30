package com.hamzahxvi.musicplayer

import android.app.Application
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DownloaderEngineState(
    val ready: Boolean = false,
    val initializing: Boolean = true,
    val error: String? = null,
)

class HamzahxviApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        initDownloaderEngine()
    }

    fun initDownloaderEngine() {
        appScope.launch {
            _downloaderState.value = DownloaderEngineState(ready = false, initializing = true, error = null)
            try {
                YoutubeDL.getInstance().init(this@HamzahxviApplication)
                FFmpeg.getInstance().init(this@HamzahxviApplication)
                _downloaderState.value = DownloaderEngineState(ready = true, initializing = false, error = null)

                // Silently keep yt-dlp up to date in background to prevent YouTube HTTP 403 errors
                try {
                    YoutubeDL.getInstance().updateYoutubeDL(
                        this@HamzahxviApplication,
                        YoutubeDL.UpdateChannel.NIGHTLY,
                    )
                } catch (_: Exception) {
                    try {
                        YoutubeDL.getInstance().updateYoutubeDL(
                            this@HamzahxviApplication,
                            YoutubeDL.UpdateChannel.STABLE,
                        )
                    } catch (_: Exception) {
                    }
                }
            } catch (e: Exception) {
                _downloaderState.value = DownloaderEngineState(
                    ready = false,
                    initializing = false,
                    error = e.message ?: "Failed to initialize yt-dlp / FFmpeg",
                )
            }
        }
    }

    companion object {
        private val _downloaderState = MutableStateFlow(DownloaderEngineState())
        val downloaderState: StateFlow<DownloaderEngineState> = _downloaderState.asStateFlow()
    }
}
