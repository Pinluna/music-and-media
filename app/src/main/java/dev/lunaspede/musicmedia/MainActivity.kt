package dev.lunaspede.musicmedia

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import dev.lunaspede.musicmedia.player.PlaybackService
import dev.lunaspede.musicmedia.player.PlayerController
import dev.lunaspede.musicmedia.ui.AppRoot
import dev.lunaspede.musicmedia.ui.theme.MusicMediaTheme

class MainActivity : FragmentActivity() {
    lateinit var playerController: PlayerController
        private set

    private var hasMediaPermission by mutableStateOf(false)
    private var openNowPlayingRequest by mutableStateOf(0)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasMediaPermission = checkMediaPermission()
        if (hasMediaPermission) {
            playerController.connect()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        playerController = PlayerController(applicationContext)
        hasMediaPermission = checkMediaPermission()
        if (hasMediaPermission) {
            playerController.connect()
        } else {
            requestNeededPermissions()
        }

        handleOpenNowPlayingIntent(intent)

        setContent {
            MusicMediaTheme {
                AppRoot(
                    hasPermission = hasMediaPermission,
                    onRequestPermission = { requestNeededPermissions() },
                    player = playerController,
                    openNowPlayingRequest = openNowPlayingRequest
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenNowPlayingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val granted = checkMediaPermission()
        if (granted && !hasMediaPermission) {
            hasMediaPermission = true
            playerController.connect()
        }
    }

    private fun handleOpenNowPlayingIntent(intent: Intent?) {
        if (intent?.action == PlaybackService.ACTION_OPEN_NOW_PLAYING ||
            intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_NOW_PLAYING, false) == true
        ) {
            openNowPlayingRequest++
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            playerController.release()
        }
    }

    private fun permissionsToRequest(): Array<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            perms += Manifest.permission.READ_MEDIA_AUDIO
            perms += Manifest.permission.READ_MEDIA_IMAGES
            perms += Manifest.permission.READ_MEDIA_VIDEO
            perms += Manifest.permission.POST_NOTIFICATIONS
        } else {
            perms += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return perms.toTypedArray()
    }

    private fun checkMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            val audio = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
            val images = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            val video = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            audio || images || video
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestNeededPermissions() {
        permissionLauncher.launch(permissionsToRequest())
    }
}
