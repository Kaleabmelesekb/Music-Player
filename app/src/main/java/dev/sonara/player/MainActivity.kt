package dev.sonara.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import dev.sonara.player.player.PlayerHub
import dev.sonara.player.ui.AppRoot
import dev.sonara.player.ui.SonaraTheme

class MainActivity : ComponentActivity() {
    private val vm: MusicViewModel by viewModels()

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private val askMedia = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.hasPermission = granted
        if (granted) vm.refresh()
    }

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        vm.hasPermission = ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (vm.hasPermission) {
            if (!vm.loaded) vm.refresh()
        } else {
            askMedia.launch(audioPermission)
        }
        val videoPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        vm.hasVideoPermission = ContextCompat.checkSelfPermission(this, videoPerm) == PackageManager.PERMISSION_GRANTED
        if (vm.hasVideoPermission) vm.refreshVideos()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val settings by vm.settings.collectAsState()
            SonaraTheme(settings) {
                AppRoot(vm, onRequestPermission = { askMedia.launch(audioPermission) })
            }
        }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** A tap on an audio file in a file manager or browser opens it here. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        var name = uri.lastPathSegment ?: "Audio"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { name = it }
            }
        } catch (_: Throwable) {
        }
        if (name.substringAfterLast('.', "").lowercase() in VlcSupport.onlyHere) {
            // A format the built-in player has no reader for: the VLC engine plays it.
            VlcSupport.startOne(this, uri, name.substringBeforeLast('.'))
            intent.action = null
            return
        }
        PlayerHub.playExternal(uri, name.substringBeforeLast('.'))
        intent.action = null // do not replay it after a rotation
    }
}
