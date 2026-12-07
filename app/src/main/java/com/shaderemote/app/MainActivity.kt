package com.shaderemote.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.shaderemote.app.data.SessionStorage
import com.shaderemote.app.service.MediaBridgeService
import com.shaderemote.app.ui.ConnectScreen
import com.shaderemote.app.ui.RemoteControlScreen
import com.shaderemote.app.ui.theme.ShadeRemoteTheme

class MainActivity : ComponentActivity() {

    private var activeUrlState = mutableStateOf<String?>(null)
    private var volumeTickState = mutableIntStateOf(0)
    private var volumeDirState = mutableIntStateOf(0)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val storage = SessionStorage(this)

        setContent {
            ShadeRemoteTheme {
                var savedProfiles by remember { mutableStateOf(storage.getProfiles()) }
                var keepScreenOn by remember { mutableStateOf(false) }
                val connectedUrl = activeUrlState.value

                LaunchedEffect(keepScreenOn) {
                    if (keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                if (connectedUrl == null) {
                    ConnectScreen(
                        initialUrl = storage.getLastUrl(),
                        savedProfiles = savedProfiles,
                        onConnect = { rawUrl ->
                            val normalized = SessionStorage.normalizeUrl(rawUrl)
                            storage.saveLastUrl(normalized)
                            savedProfiles = storage.getProfiles()
                            activeUrlState.value = normalized
                            startMediaBridgeService()
                        },
                        onDeleteProfile = { url ->
                            storage.removeProfile(url)
                            savedProfiles = storage.getProfiles()
                        }
                    )
                } else {
                    RemoteControlScreen(
                        targetUrl = connectedUrl,
                        keepScreenOn = keepScreenOn,
                        onToggleKeepScreenOn = { keepScreenOn = !keepScreenOn },
                        volumeSignalTick = volumeTickState.intValue,
                        lastVolumeDirection = volumeDirState.intValue,
                        onDisconnect = {
                            activeUrlState.value = null
                            stopService(Intent(this, MediaBridgeService::class.java))
                        }
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (activeUrlState.value != null && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumeDirState.intValue = 1
                    volumeTickState.intValue += 1
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumeDirState.intValue = -1
                    volumeTickState.intValue += 1
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun startMediaBridgeService() {
        val intent = Intent(this, MediaBridgeService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
