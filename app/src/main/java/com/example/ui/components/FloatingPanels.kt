package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.example.engine.Camera3D
import com.example.model.InteractionMode
import com.example.model.PanelId
import com.example.model.PanelState
import com.example.model.VisionPresets
import com.example.ui.VisionUiState
import com.example.ui.VisionViewModel
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderActive
import com.example.ui.theme.GlassDark
import com.example.ui.theme.GlassElevated
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.YouTubeRed
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FloatingPanelsLayer(
    state: VisionUiState,
    viewModel: VisionViewModel,
    viewportWidth: Float,
    viewportHeight: Float
) {
    val density = LocalDensity.current.density
    val flatId = state.flatPanelId

    // Sort panels back-to-front by camera depth
    val ordered = state.panels.values
        .filter { it.visible && (flatId == null || it.id == flatId) }
        .mapNotNull { ps ->
            if (flatId == ps.id) {
                ps to null
            } else {
                val proj = Camera3D.project(ps.position, state.camQuat, viewportWidth, viewportHeight)
                    ?: return@mapNotNull null
                ps to proj
            }
        }
        .sortedByDescending { it.second?.depth ?: 0f }

    Box(modifier = Modifier.fillMaxSize()) {
        for ((ps, proj) in ordered) {
            val isFlat = flatId == ps.id
            val isAimed = state.aimedPanelId == ps.id
            val isHeld = state.heldPanelId == ps.id
            val wDp = ps.id.baseWidthDp
            val scale = if (isFlat) {
                minOf((viewportWidth * 0.94f) / (wDp * density), (viewportHeight * 0.72f) / (ps.id.baseHeightDp * density))
                    .coerceIn(0.85f, 1.35f)
            } else {
                val raw = ((proj?.scale ?: 1f) * 1.15f).coerceIn(0.45f, 1.25f)
                raw
            }

            val cx = if (isFlat) viewportWidth * 0.5f else proj!!.x
            val cy = if (isFlat) viewportHeight * 0.46f else proj!!.y

            val borderColor = when {
                isHeld -> CyanPrism
                isAimed -> GlassBorderActive
                else -> GlassBorder
            }
            val borderWidth = if (isHeld) 2.5.dp else if (isAimed) 1.8.dp else 1.dp

            Box(
                modifier = Modifier
                    .zIndex(if (isFlat) 50f else if (isHeld) 20f else 10f - (proj?.depth ?: 1000f) / 10000f)
                    .offset {
                        IntOffset(
                            (cx - (wDp * density * 0.5f)).roundToInt(),
                            (cy - (ps.id.baseHeightDp * density * 0.5f)).roundToInt()
                        )
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .width(wDp.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    // Floating resize controls above panel (matching original .pctl)
                    if (!isFlat && ps.id != PanelId.VID && state.mode == InteractionMode.UI) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = 4.dp, end = 6.dp)
                        ) {
                            MiniGlassControl(Icons.Rounded.Remove, "Smaller") { viewModel.resizePanel(ps.id, 1.18f) }
                            MiniGlassControl(Icons.Rounded.Add, "Bigger") { viewModel.resizePanel(ps.id, 0.84f) }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!isFlat && state.mode == InteractionMode.UI) {
                                    Modifier.pointerInput(ps.id) {
                                        detectTapGestures(onDoubleTap = { viewModel.toggleFocusPanel(ps.id) })
                                    }
                                } else Modifier
                            ),
                        shape = RoundedCornerShape(24.dp),
                        color = GlassDark,
                        border = BorderStroke(borderWidth, borderColor),
                        tonalElevation = 10.dp,
                        shadowElevation = 18.dp
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            when (ps.id) {
                                PanelId.VID -> YouTubePanelContent(state, viewModel, isFlat)
                                PanelId.INFO -> InfoPanelContent()
                                PanelId.WEB -> BrowserPanelContent(state, viewModel, isFlat)
                                PanelId.KB -> KeyboardPanelContent(state, viewModel)
                                PanelId.SP -> SpotifyPanelContent(state, viewModel, isFlat)
                                PanelId.PS -> Ps5CastPanelContent(state, viewModel, isFlat)
                                PanelId.STOCKS -> StocksPanelContent(state, viewModel, isFlat)
                                PanelId.CLOCK -> ClockPanelContent()
                                PanelId.WX -> WeatherPanelContent(state)
                            }

                            // Grab bar to reposition panel in 3D space
                            if (!isFlat && state.mode == InteractionMode.UI) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                        .pointerInput(ps.id) {
                                            detectDragGestures(
                                                onDragStart = { off ->
                                                    viewModel.startPanelDrag(ps.id, cx - (wDp * density * 0.5f) + off.x, cy + (ps.id.baseHeightDp * density * 0.3f))
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val pState = viewModel.state.value.panels[ps.id]
                                                    val pProj = pState?.let { Camera3D.project(it.position, viewModel.state.value.camQuat, viewportWidth, viewportHeight) }
                                                    if (pProj != null) {
                                                        viewModel.moveDragTo(
                                                            pProj.x + change.position.x - (wDp * density * 0.5f),
                                                            pProj.y + change.position.y - 14f * density
                                                        )
                                                    }
                                                },
                                                onDragEnd = { viewModel.endDrag() },
                                                onDragCancel = { viewModel.endDrag() }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(96.dp)
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(if (isHeld) CyanPrism else Color(0x66FFFFFF))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniGlassControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = GlassElevated,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = InkPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PanelPillButton(
    label: String,
    selected: Boolean = false,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = when {
            accent -> CyanPrism
            selected -> CyanPrism.copy(alpha = 0.22f)
            else -> Color(0x1EFFFFFF)
        },
        border = BorderStroke(1.dp, if (selected || accent) CyanPrism else GlassBorder),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (accent) CyanDeep else if (selected) CyanPrism else InkPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun YouTubePanelContent(
    state: VisionUiState,
    viewModel: VisionViewModel,
    isFlat: Boolean
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(state.youtubeCommandSeq) {
        val cmd = state.youtubeCommand
        if (cmd.isBlank()) return@LaunchedEffect
        val js = when {
            cmd == "playVideo" -> "ytCmd('playVideo', [])"
            cmd == "pauseVideo" -> "ytCmd('pauseVideo', [])"
            cmd == "mute" -> "ytCmd('mute', [])"
            cmd == "unMute" -> "ytCmd('unMute', [])"
            cmd.startsWith("seek:") -> {
                val sec = cmd.removePrefix("seek:")
                "ytCmd('seekBy', [$sec])"
            }
            else -> return@LaunchedEffect
        }
        webViewRef?.evaluateJavascript(js, null)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(YouTubeRed)
            )
            Spacer(Modifier.width(8.dp))
            Text("YouTube", style = MaterialTheme.typography.titleMedium, color = InkPrimary, modifier = Modifier.weight(1f))
            PanelPillButton(if (isFlat) "Flat" else "Touch", selected = isFlat) {
                viewModel.setFlatMode(if (isFlat) null else PanelId.VID)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    createConfiguredWebView(ctx).also { wv ->
                        webViewRef = wv
                        wv.loadDataWithBaseURL(
                            "https://www.youtube.com",
                            buildYouTubeHtml(state.youtubeId),
                            "text/html",
                            "utf-8",
                            null
                        )
                    }
                },
                update = { wv ->
                    val tag = wv.tag as? String
                    if (tag != state.youtubeId) {
                        wv.tag = state.youtubeId
                        wv.loadDataWithBaseURL(
                            "https://www.youtube.com",
                            buildYouTubeHtml(state.youtubeId),
                            "text/html",
                            "utf-8",
                            null
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PanelPillButton("−10s") { viewModel.sendYouTubeCommand("seek:-10") }
            PanelPillButton(if (state.youtubePlaying) "Pause" else "Play", accent = true) {
                viewModel.sendYouTubeCommand(if (state.youtubePlaying) "pauseVideo" else "playVideo")
            }
            PanelPillButton("+10s") { viewModel.sendYouTubeCommand("seek:10") }
            PanelPillButton(if (state.youtubeMuted) "Sound on" else "Mute") {
                viewModel.sendYouTubeCommand(if (state.youtubeMuted) "unMute" else "mute")
            }
            PanelPillButton("Bigger") { viewModel.resizePanel(PanelId.VID, 0.84f) }
            PanelPillButton("Smaller") { viewModel.resizePanel(PanelId.VID, 1.18f) }
        }
    }
}

@Composable
private fun InfoPanelContent() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(4.dp)) {
        Text("Hand controls", style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
        ControlLine("Point", "index finger at a ring icon and hold to click")
        ControlLine("Pinch", "thumb + index clicks or grabs")
        ControlLine("Pinch + hold", "on a screen to move it, or 3D object to spin it")
        ControlLine("Both hands", "pinching and pulling apart resizes")
        ControlLine("Open palm", "hold still for the 17-app radial menu")
    }
}

@Composable
private fun ControlLine(bold: String, rest: String) {
    Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = CyanPrism, fontWeight = FontWeight.Bold))
            append(bold)
            pop()
            append(" ")
            append(rest)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = InkSecondary
    )
}

@Composable
private fun BrowserPanelContent(
    state: VisionUiState,
    viewModel: VisionViewModel,
    isFlat: Boolean
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(state.webReloadSeq) {
        if (state.webReloadSeq > 0) webViewRef?.reload()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.webBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = InkPrimary)
            }
            IconButton(onClick = { viewModel.webReload() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = InkPrimary)
            }
            IconButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.webUrl))) }
            }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open externally", tint = CyanPrism)
            }
            PanelPillButton("Touch", selected = isFlat) {
                viewModel.setFlatMode(if (isFlat) null else PanelId.WEB)
            }
            IconButton(onClick = { viewModel.hidePanel(PanelId.WEB) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close browser", tint = InkSecondary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
        ) {
            AndroidView(
                factory = { ctx ->
                    createConfiguredWebView(ctx).also { wv ->
                        webViewRef = wv
                        wv.tag = state.webUrl
                        wv.loadUrl(state.webUrl)
                    }
                },
                update = { wv ->
                    if (wv.tag != state.webUrl) {
                        wv.tag = state.webUrl
                        wv.loadUrl(state.webUrl)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VisionPresets.WEB_BOOKMARKS.forEach { bm ->
                PanelPillButton(bm.name) { viewModel.openWebUrl(bm.value) }
            }
        }
    }
}

@Composable
private fun SpotifyPanelContent(
    state: VisionUiState,
    viewModel: VisionViewModel,
    isFlat: Boolean
) {
    val embedUrl = "https://open.spotify.com/embed/playlist/${state.spotifyPlaylistId}?utm_source=generator&theme=0"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = SpotifyGreen, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Spotify", style = MaterialTheme.typography.titleMedium, color = InkPrimary, modifier = Modifier.weight(1f))
            PanelPillButton("Touch", selected = isFlat) {
                viewModel.setFlatMode(if (isFlat) null else PanelId.SP)
            }
            IconButton(onClick = { viewModel.hidePanel(PanelId.SP) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Spotify", tint = InkSecondary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF121212))
        ) {
            AndroidView(
                factory = { ctx ->
                    createConfiguredWebView(ctx).also { wv ->
                        wv.tag = embedUrl
                        wv.loadUrl(embedUrl)
                    }
                },
                update = { wv ->
                    if (wv.tag != embedUrl) {
                        wv.tag = embedUrl
                        wv.loadUrl(embedUrl)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VisionPresets.SPOTIFY_PLAYLISTS.forEach { pl ->
                PanelPillButton(pl.name, selected = pl.value == state.spotifyPlaylistId) {
                    viewModel.selectSpotifyPlaylist(pl.value)
                }
            }
        }
    }
}

@Composable
private fun Ps5CastPanelContent(
    state: VisionUiState,
    viewModel: VisionViewModel,
    isFlat: Boolean
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(state.ps5ConnectSeq) {
        if (state.ps5ConnectSeq > 0 && state.ps5Code.length == 4) {
            webViewRef?.evaluateJavascript("connectCast('${state.ps5Code}')", null)
        }
    }
    LaunchedEffect(state.ps5SoundSeq) {
        if (state.ps5SoundSeq > 0) {
            webViewRef?.evaluateJavascript("enableSound()", null)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = CyanPrism, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(4.dp))
            Text("PS5", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            Spacer(Modifier.width(8.dp))
            PanelPillButton("Code") { viewModel.toggleMenu(true) }
            PanelPillButton(if (state.handsPaused) "Game: ON" else "Game mode", selected = state.handsPaused) {
                viewModel.toggleGameMode()
            }
            PanelPillButton(if (state.ps5SoundEnabled) "Sound On" else "Sound") {
                viewModel.enablePs5Sound()
            }
            IconButton(onClick = { viewModel.hidePanel(PanelId.PS) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close PS5 Cast", tint = InkSecondary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    createConfiguredWebView(ctx).also { wv ->
                        webViewRef = wv
                        wv.loadDataWithBaseURL(
                            "https://skvision.local",
                            buildPs5CastReceiverHtml(),
                            "text/html",
                            "utf-8",
                            null
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Text(
            text = state.ps5Status,
            style = MaterialTheme.typography.bodyMedium,
            color = InkMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StocksPanelContent(
    state: VisionUiState,
    viewModel: VisionViewModel,
    isFlat: Boolean
) {
    val context = LocalContext.current
    val url = remember(state.stockOverviewMode, state.stockSymbol) {
        if (state.stockOverviewMode || state.stockSymbol.isBlank()) {
            val cfg = JSONObject().apply {
                put("colorTheme", "dark")
                put("dateRange", "1D")
                put("showChart", true)
                put("locale", "en")
                put("isTransparent", false)
                put("width", "100%")
                put("height", "100%")
                put(
                    "tabs", JSONArray().apply {
                        put(JSONObject().apply {
                            put("title", "US")
                            put("symbols", JSONArray().apply {
                                put(JSONObject().put("s", "NASDAQ:AAPL").put("d", "Apple"))
                                put(JSONObject().put("s", "NASDAQ:NVDA").put("d", "Nvidia"))
                                put(JSONObject().put("s", "NASDAQ:MSFT").put("d", "Microsoft"))
                                put(JSONObject().put("s", "NASDAQ:TSLA").put("d", "Tesla"))
                            })
                        })
                        put(JSONObject().apply {
                            put("title", "Crypto")
                            put("symbols", JSONArray().apply {
                                put(JSONObject().put("s", "BITSTAMP:BTCUSD").put("d", "Bitcoin"))
                                put(JSONObject().put("s", "BITSTAMP:ETHUSD").put("d", "Ethereum"))
                            })
                        })
                        put(JSONObject().apply {
                            put("title", "Forex & gold")
                            put("symbols", JSONArray().apply {
                                put(JSONObject().put("s", "FX_IDC:USDINR").put("d", "USD/INR"))
                                put(JSONObject().put("s", "FX:EURUSD").put("d", "EUR/USD"))
                                put(JSONObject().put("s", "TVC:GOLD").put("d", "Gold"))
                                put(JSONObject().put("s", "TVC:USOIL").put("d", "Crude oil"))
                            })
                        })
                    }
                )
            }
            "https://s.tradingview.com/embed-widget/market-overview/?locale=en#${URLEncoder.encode(cfg.toString(), "UTF-8")}"
        } else {
            "https://s.tradingview.com/widgetembed/?symbol=${URLEncoder.encode(state.stockSymbol, "UTF-8")}&interval=D&theme=dark&style=1&locale=in&hidesidetoolbar=1&symboledit=1&saveimage=0&withdateranges=1"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = Color(0xFF0F9D58), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(state.stockTitle, style = MaterialTheme.typography.titleMedium, color = InkPrimary, modifier = Modifier.weight(1f))
            PanelPillButton("Overview", selected = state.stockOverviewMode) { viewModel.showStockOverview() }
            IconButton(onClick = { viewModel.hidePanel(PanelId.STOCKS) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Markets", tint = InkSecondary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF131722))
        ) {
            AndroidView(
                factory = { ctx ->
                    createConfiguredWebView(ctx).also { wv ->
                        wv.tag = url
                        wv.loadUrl(url)
                    }
                },
                update = { wv ->
                    if (wv.tag != url) {
                        wv.tag = url
                        wv.loadUrl(url)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VisionPresets.STOCK_SYMBOLS.forEach { sym ->
                PanelPillButton(sym.name, selected = !state.stockOverviewMode && state.stockSymbol == sym.value) {
                    viewModel.showStockChart(sym.value, sym.name)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VisionPresets.INDIAN_STOCKS.forEach { sym ->
                PanelPillButton("${sym.name} ↗") {
                    val tvUrl = "https://www.tradingview.com/chart/?symbol=${URLEncoder.encode(sym.value, "UTF-8")}"
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tvUrl))) }
                }
            }
        }
    }
}

@Composable
private fun KeyboardPanelContent(
    state: VisionUiState,
    viewModel: VisionViewModel
) {
    val rows = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0x88000000),
            border = BorderStroke(1.dp, GlassBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.keyboardText.ifEmpty { "Type a URL, search, YT link, or ticker…" },
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                color = if (state.keyboardText.isEmpty()) InkMuted else CyanPrism,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { ch ->
                    Surface(
                        onClick = { viewModel.keyboardAppend(ch.toString()) },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0x22FFFFFF),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(ch.toString(), style = MaterialTheme.typography.labelMedium, color = InkPrimary)
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PanelPillButton(".") { viewModel.keyboardAppend(".") }
            PanelPillButton("/") { viewModel.keyboardAppend("/") }
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    onClick = { viewModel.keyboardAppend(" ") },
                    shape = CircleShape,
                    color = Color(0x22FFFFFF),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("space", style = MaterialTheme.typography.labelSmall, color = InkPrimary)
                    }
                }
            }
            PanelPillButton("-") { viewModel.keyboardAppend("-") }
            Surface(
                onClick = { viewModel.keyboardBackspace() },
                shape = CircleShape,
                color = Color(0x22FFFFFF),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace", tint = InkPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PanelPillButton("Clear") { viewModel.keyboardClear() }
            PanelPillButton("Search / Go", accent = true) { viewModel.keyboardSearchGo() }
            PanelPillButton("Play YT") { viewModel.keyboardPlayYT() }
            PanelPillButton("Stock") { viewModel.keyboardStockChart() }
            PanelPillButton("Close") { viewModel.hidePanel(PanelId.KB) }
        }
    }
}

@Composable
private fun ClockPanelContent() {
    var timeStr by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val tf = SimpleDateFormat("HH:mm", Locale.getDefault())
        val df = SimpleDateFormat("EEEE, d MMM", Locale.getDefault())
        while (true) {
            val now = Date()
            timeStr = tf.format(now)
            dateStr = df.format(now)
            delay(5000L)
        }
    }
    Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(
            text = timeStr.ifEmpty { "--:--" },
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 44.sp),
            color = InkPrimary
        )
        Text(
            text = dateStr,
            style = MaterialTheme.typography.bodyMedium,
            color = InkSecondary
        )
    }
}

@Composable
private fun WeatherPanelContent(state: VisionUiState) {
    val wx = state.weather
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (wx.tempC != null) "${wx.tempC}°" else "--°",
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 44.sp),
                color = InkPrimary
            )
            Text(text = wx.icon, fontSize = 36.sp)
        }
        Text(
            text = if (wx.highC != null && wx.lowC != null) {
                "${wx.condition} · H ${wx.highC}° L ${wx.lowC}°"
            } else wx.condition,
            style = MaterialTheme.typography.titleSmall,
            color = InkPrimary
        )
        if (wx.locationName.isNotBlank()) {
            Text(
                text = "${wx.locationName} · Humidity ${wx.humidity ?: 0}% · Wind ${wx.windKmh ?: 0} km/h",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (wx.hourly.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                wx.hourly.forEach { h ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x18FFFFFF))
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(h.hourLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = InkMuted)
                        Text(h.icon, fontSize = 15.sp)
                        Text("${h.tempC}°", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = InkPrimary)
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createConfiguredWebView(context: android.content.Context): WebView {
    return WebView(context).apply {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            userAgentString = settings.userAgentString
        }
        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }
        }
    }
}

private fun buildYouTubeHtml(videoId: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
  iframe{width:100%;height:100%;border:0}
</style>
</head>
<body>
<iframe id="yt" src="https://www.youtube.com/embed/$videoId?enablejsapi=1&playsinline=1&rel=0&mute=1"
  allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
<script>
  var curTime = 0;
  var f = document.getElementById('yt');
  f.onload = function(){ f.contentWindow.postMessage(JSON.stringify({event:'listening',id:1,channel:'widget'}), '*'); };
  window.addEventListener('message', function(e){
    try {
      var d = JSON.parse(e.data);
      if (d && d.info && typeof d.info.currentTime === 'number') curTime = d.info.currentTime;
    } catch(_){}
  });
  function ytCmd(func, args){
    if (func === 'seekBy'){
      var target = Math.max(0, curTime + (args[0] || 0));
      f.contentWindow.postMessage(JSON.stringify({event:'command',func:'seekTo',args:[target,true]}), '*');
    } else {
      f.contentWindow.postMessage(JSON.stringify({event:'command',func:func,args:args || []}), '*');
    }
  }
</script>
</body>
</html>
""".trimIndent()

private fun buildPs5CastReceiverHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
  html,body{margin:0;padding:0;width:100%;height:100%;background:#000;display:grid;place-items:center;color:#9fe9ff;font-family:system-ui,sans-serif;text-align:center}
  video{width:100%;height:100%;object-fit:contain;background:#000}
  #msg{position:absolute;padding:12px;font-size:13px;opacity:.85}
</style>
</head>
<body>
<video id="v" autoplay muted playsinline></video>
<div id="msg">Enter the 4-digit code from cast.html to receive PS5 Remote Play over WebRTC</div>
<script src="https://unpkg.com/peerjs@1.5.4/dist/peerjs.min.js"></script>
<script>
  var peer = null, v = document.getElementById('v'), msg = document.getElementById('msg');
  function connectCast(code){
    if (typeof Peer === 'undefined'){ msg.textContent = 'PeerJS failed to load — check internet'; return; }
    if (peer) peer.destroy();
    msg.textContent = 'Connecting to ' + code + '…';
    peer = new Peer({config:{iceServers:[{urls:'stun:stun.l.google.com:19302'}]}});
    peer.on('open', function(id){
      var c = peer.connect('skvision-cast-' + code, {reliable:true});
      c.on('open', function(){ c.send({hello:id}); msg.textContent = 'Connected. Waiting for Mac video…'; });
    });
    peer.on('call', function(call){
      call.answer();
      call.on('stream', function(st){
        try {
          call.peerConnection.getReceivers().forEach(function(r){
            if ('jitterBufferTarget' in r) r.jitterBufferTarget = 0;
            if ('playoutDelayHint' in r) r.playoutDelayHint = 0;
          });
        } catch(_){}
        v.srcObject = st; v.play().catch(function(){});
        msg.style.display = 'none';
      });
    });
    peer.on('error', function(e){ msg.style.display = 'block'; msg.textContent = 'Cast error: ' + e.type; });
  }
  function enableSound(){ v.muted = false; v.volume = 1; v.play().catch(function(){}); }
</script>
</body>
</html>
""".trimIndent()
