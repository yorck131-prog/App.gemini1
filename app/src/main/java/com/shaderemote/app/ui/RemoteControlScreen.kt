package com.shaderemote.app.ui

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.shaderemote.app.network.SubnetScanner
import com.shaderemote.app.service.MediaBridgeService
import com.shaderemote.app.ui.theme.*
import kotlinx.coroutines.delay

class ShadeJsBridge(
    private val onMetadataChanged: (title: String, artist: String, isPlaying: Boolean) -> Unit
) {
    @JavascriptInterface
    fun postTrackState(title: String, artist: String, isPlaying: Boolean) {
        onMetadataChanged(title, artist, isPlaying)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RemoteControlScreen(
    targetUrl: String,
    keepScreenOn: Boolean,
    onToggleKeepScreenOn: () -> Unit,
    volumeSignalTick: Int,
    lastVolumeDirection: Int,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var pingMs by remember { mutableStateOf<Long?>(null) }
    var showVolumeHud by remember { mutableStateOf(false) }

    // Periodic ping monitor
    LaunchedEffect(targetUrl) {
        while (true) {
            pingMs = SubnetScanner.measurePingMs(targetUrl)
            delay(4000)
        }
    }

    // Intercept physical volume keys from MainActivity
    LaunchedEffect(volumeSignalTick) {
        if (volumeSignalTick > 0 && lastVolumeDirection != 0) {
            showVolumeHud = true
            val jsCmd = if (lastVolumeDirection > 0) "VOL_UP" else "VOL_DOWN"
            webViewRef?.evaluateJavascript(buildControlJs(jsCmd), null)
            delay(1400)
            showVolumeHud = false
        }
    }

    // Listen to Lock-Screen / Media Notification commands
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val cmd = intent?.getStringExtra(MediaBridgeService.EXTRA_CMD) ?: return
                webViewRef?.evaluateJavascript(buildControlJs(cmd), null)
            }
        }
        val filter = IntentFilter(MediaBridgeService.BROADCAST_REMOTE_CMD)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top HUD Status Bar
        Surface(
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (connectionError == null) NeonEmerald else DangerRed)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (connectionError == null) "ShadeTube PC Conectado" else "Sin respuesta de PC",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(targetUrl.removePrefix("http://").substringBefore("/"))
                                if (pingMs != null) append("  •  ${pingMs}ms")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleKeepScreenOn) {
                        Icon(
                            imageVector = if (keepScreenOn) Icons.Rounded.LightMode else Icons.Rounded.Bedtime,
                            contentDescription = "Mantener pantalla encendida",
                            tint = if (keepScreenOn) NeonEmerald else TextSecondary
                        )
                    }
                    IconButton(onClick = {
                        connectionError = null
                        webViewRef?.reload()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Recargar",
                            tint = TextPrimary
                        )
                    }
                    IconButton(onClick = onDisconnect) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = "Desconectar",
                            tint = DangerRed
                        )
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = NeonEmerald,
                trackColor = SurfaceElevated
            )
        }

        // Main Remote Viewport + Error Fallback + Volume Overlay
        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.parseColor("#080A0F"))

                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            cacheMode = WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        }

                        addJavascriptInterface(
                            ShadeJsBridge { title, artist, playing ->
                                val svcIntent = Intent(ctx, MediaBridgeService::class.java).apply {
                                    action = MediaBridgeService.ACTION_UPDATE_METADATA
                                    putExtra(MediaBridgeService.EXTRA_TITLE, title)
                                    putExtra(MediaBridgeService.EXTRA_ARTIST, artist)
                                    putExtra(MediaBridgeService.EXTRA_IS_PLAYING, playing)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    ctx.startForegroundService(svcIntent)
                                } else {
                                    ctx.startService(svcIntent)
                                }
                            },
                            "AndroidBridge"
                        )

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                connectionError = null
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                view?.evaluateJavascript(METADATA_OBSERVER_JS, null)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    connectionError = error?.description?.toString()
                                        ?: "No se pudo conectar con ShadeTube en la PC."
                                }
                            }
                        }

                        loadUrl(targetUrl)
                        webViewRef = this
                    }
                }
            )

            if (connectionError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg.copy(alpha = 0.94f))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceCard)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No se pudo conectar a ShadeTube",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Verifica que:
• Tu PC y teléfono estén en el mismo Wi-Fi.
• En ShadeTube PC esté activado Settings › Phone remote.
• El firewall de Windows permita ShadeTube.exe.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        connectionError = null
                                        webViewRef?.loadUrl(targetUrl)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonEmerald,
                                        contentColor = Color(0xFF04130D)
                                    )
                                ) {
                                    Text("Reintentar", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = onDisconnect) {
                                    Text("Cambiar IP / QR")
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showVolumeHud,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SurfaceElevated,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (lastVolumeDirection > 0) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeDown,
                            contentDescription = null,
                            tint = NeonEmerald
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (lastVolumeDirection > 0) "Volumen PC +" else "Volumen PC -",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Native Tactile Transport & Volume Deck
        Surface(
            color = SurfaceCard,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { webViewRef?.evaluateJavascript(buildControlJs("VOL_DOWN"), null) }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Bajar volumen", tint = TextSecondary)
                }
                IconButton(onClick = { webViewRef?.evaluateJavascript(buildControlJs("PREV"), null) }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior", tint = TextPrimary, modifier = Modifier.size(30.dp))
                }
                FilledIconButton(
                    onClick = { webViewRef?.evaluateJavascript(buildControlJs("PLAY_PAUSE"), null) },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = NeonEmerald,
                        contentColor = Color(0xFF04130D)
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play/Pausa", modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { webViewRef?.evaluateJavascript(buildControlJs("NEXT"), null) }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", tint = TextPrimary, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { webViewRef?.evaluateJavascript(buildControlJs("VOL_UP"), null) }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Subir volumen", tint = TextSecondary)
                }
                IconButton(onClick = { webViewRef?.evaluateJavascript(buildControlJs("MUTE"), null) }) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeMute, contentDescription = "Silenciar", tint = NeonCyan)
                }
            }
        }
    }
}

private const val METADATA_OBSERVER_JS = """
(function() {
  if (window.__shadeBridgeInstalled) return;
  window.__shadeBridgeInstalled = true;
  function syncMeta() {
    try {
      const titleEl = document.querySelector('[class*="title"], [id*="title"], h1, h2');
      const artistEl = document.querySelector('[class*="artist"], [id*="artist"], p');
      const pauseBtn = document.querySelector('[aria-label*="Pause" i], [title*="Pause" i], button[class*="pause" i]');
      const title = titleEl ? titleEl.innerText.trim() : document.title;
      const artist = artistEl ? artistEl.innerText.trim() : 'ShadeTube PC';
      const isPlaying = !!pauseBtn;
      if (window.AndroidBridge && title) {
        window.AndroidBridge.postTrackState(title.slice(0, 80), artist.slice(0, 80), isPlaying);
      }
    } catch (e) {}
  }
  setInterval(syncMeta, 2500);
  setTimeout(syncMeta, 800);
})();
"""

private fun buildControlJs(cmd: String): String {
    return """
    (function() {
      function clickByHint(hints) {
        const els = Array.from(document.querySelectorAll('button, [role="button"], input[type="range"]'));
        for (const h of hints) {
          const found = els.find(el => {
            const label = ((el.getAttribute('aria-label') || '') + ' ' + (el.getAttribute('title') || '') + ' ' + (el.id || '') + ' ' + (el.className || '') + ' ' + (el.innerText || '')).toLowerCase();
            return label.includes(h);
          });
          if (found) {
            found.click();
            return true;
          }
        }
        return false;
      }

      function adjustRangeVolume(delta) {
        const sliders = Array.from(document.querySelectorAll('input[type="range"]'));
        const volSlider = sliders.find(s => ((s.id || '') + (s.className || '') + (s.getAttribute('aria-label') || '')).toLowerCase().includes('vol')) || sliders[sliders.length - 1];
        if (volSlider) {
          const min = parseFloat(volSlider.min || '0');
          const max = parseFloat(volSlider.max || '100');
          const step = (max - min) * 0.08;
          const cur = parseFloat(volSlider.value || '50');
          volSlider.value = Math.min(max, Math.max(min, cur + (delta > 0 ? step : -step)));
          volSlider.dispatchEvent(new Event('input', { bubbles: true }));
          volSlider.dispatchEvent(new Event('change', { bubbles: true }));
          return true;
        }
        return false;
      }

      const cmd = '$cmd';
      if (cmd === 'PLAY_PAUSE') {
        if (!clickByHint(['pause', 'play', 'toggle'])) {
          document.dispatchEvent(new KeyboardEvent('keydown', { key: ' ', code: 'Space', bubbles: true }));
        }
      } else if (cmd === 'NEXT') {
        if (!clickByHint(['next', 'skip', 'forward', 'siguiente'])) {
          document.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', code: 'ArrowRight', bubbles: true }));
        }
      } else if (cmd === 'PREV') {
        if (!clickByHint(['prev', 'previous', 'back', 'anterior'])) {
          document.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft', code: 'ArrowLeft', bubbles: true }));
        }
      } else if (cmd === 'VOL_UP') {
        if (!adjustRangeVolume(1)) {
          clickByHint(['vol-up', 'volume-up', 'vol+']);
        }
      } else if (cmd === 'VOL_DOWN') {
        if (!adjustRangeVolume(-1)) {
          clickByHint(['vol-down', 'volume-down', 'vol-']);
        }
      } else if (cmd === 'MUTE') {
        clickByHint(['mute', 'unmute', 'silencio']);
      }
    })();
    """.trimIndent()
}
