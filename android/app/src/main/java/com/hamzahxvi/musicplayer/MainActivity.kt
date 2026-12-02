package com.hamzahxvi.musicplayer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.hamzahxvi.musicplayer.ui.HamzahxviApp
import com.hamzahxvi.musicplayer.ui.HamzahxviTheme
import com.hamzahxvi.musicplayer.ui.PlayerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()
    private var hasAudioPermission by mutableStateOf(false)
    private var hasResumedOnce = false

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results[audioPermission] == true || checkAudioPermission()
        hasAudioPermission = granted
        if (granted) {
            viewModel.scanLibrary(triggerSystemScan = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        hasAudioPermission = checkAudioPermission()
        if (hasAudioPermission) {
            viewModel.scanLibrary(triggerSystemScan = false)
        } else {
            requestRequiredPermissions()
        }

        setContent {
            val ui by viewModel.ui.collectAsState()
            HamzahxviTheme(themeId = ui.themeId) {
                HamzahxviApp(
                    viewModel = viewModel,
                    hasAudioPermission = hasAudioPermission,
                    onRequestPermission = ::requestRequiredPermissions,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = checkAudioPermission()
        hasAudioPermission = granted
        // Automatically refresh when returning from File Manager so deleted/added songs update immediately
        if (granted && hasResumedOnce) {
            viewModel.scanLibrary(triggerSystemScan = false)
        }
        hasResumedOnce = true
    }

    override fun onPause() {
        super.onPause()
        viewModel.savePlaybackStateNow()
    }

    override fun onStop() {
        super.onStop()
        viewModel.savePlaybackStateNow()
    }

    private fun checkAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, audioPermission) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf(audioPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}
