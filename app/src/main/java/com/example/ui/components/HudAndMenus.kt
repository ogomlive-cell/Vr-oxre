package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.model.InteractionMode
import com.example.model.PanelId
import com.example.model.VisionPresets
import com.example.model.WorldMode
import com.example.ui.VisionUiState
import com.example.ui.VisionViewModel
import com.example.ui.theme.AlertRed
import com.example.ui.theme.CyanDeep
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassChip
import com.example.ui.theme.GlassDark
import com.example.ui.theme.GlassElevated
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.util.SnapshotHelper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun SpatialHudOverlay(
    state: VisionUiState,
    viewModel: VisionViewModel,
    onSnapshot: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density

    Box(modifier = Modifier.fillMaxSize().zIndex(80f)) {
        // Top HUD Status Chip
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = GlassChip,
                border = BorderStroke(1.dp, GlassBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (state.trackedHands.isNotEmpty()) EmeraldOk else AlertRed)
                    )
                    val sides = state.trackedHands.map { it.side }.sorted().joinToString("+")
                    val handText = when {
                        state.handsPaused -> "Hands paused"
                        !state.handTrackingReady -> "Touch mode"
                        sides.isNotEmpty() -> "Hands: $sides · ${state.handFps} fps"
                        else -> "Show your hand · ${state.handFps} fps"
                    }
                    val motionText = if (state.motionActive) "Motion on" else "Touch look"
                    Text(
                        text = "$handText · $motionText",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary
                    )
                }
            }
        }

        // Contextual Mode Bars (Air Draw / Pop Game)
        AnimatedVisibility(
            visible = state.mode == InteractionMode.DRAW,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 56.dp, start = 12.dp, end = 12.dp)
        ) {
            DrawToolbar(state, viewModel)
        }

        AnimatedVisibility(
            visible = state.mode == InteractionMode.GAME,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 56.dp)
        ) {
            GameToolbar(state, viewModel)
        }

        // Toast Banner
        AnimatedVisibility(
            visible = state.toastMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 128.dp, start = 24.dp, end = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC090D16),
                border = BorderStroke(1.dp, CyanPrism.copy(alpha = 0.4f))
            ) {
                Text(
                    text = state.toastMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        // Radial Palm App Ring (all 17 apps)
        if (state.ringVisible) {
            val radiusPx = 132f * density
            Box(modifier = Modifier.fillMaxSize()) {
                VisionPresets.RING_APPS.forEachIndexed { idx, item ->
                    val ang = -PI / 2.0 + idx * 2.0 * PI / VisionPresets.RING_APPS.size
                    val ix = state.ringX + (cos(ang) * radiusPx).toFloat()
                    val iy = state.ringY + (sin(ang) * radiusPx).toFloat()
                    val hovered = state.hoveredRingIndex == idx
                    val sizeDp = if (hovered) 56.dp else 48.dp
                    val sizePx = sizeDp.value * density

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .offset { IntOffset((ix - sizePx * 0.5f).roundToInt(), (iy - sizePx * 0.5f).roundToInt()) }
                    ) {
                        Surface(
                            onClick = {
                                if (item.externalUrl != null) {
                                    viewModel.hideRing()
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.externalUrl)))
                                    }
                                } else {
                                    viewModel.runRingApp(item)
                                }
                            },
                            shape = CircleShape,
                            color = item.badgeColor,
                            border = BorderStroke(if (hovered) 2.5.dp else 1.5.dp, Color.White.copy(alpha = if (hovered) 1f else 0.45f)),
                            shadowElevation = 8.dp,
                            modifier = Modifier.size(sizeDp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = ringIconFor(item.iconName),
                                    contentDescription = item.label,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (hovered) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xCC000000),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Center Close Button
                Surface(
                    onClick = { viewModel.hideRing() },
                    shape = CircleShape,
                    color = Color(0xCC080C14),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .size(52.dp)
                        .offset {
                            IntOffset(
                                (state.ringX - 26f * density).roundToInt(),
                                (state.ringY - 26f * density).roundToInt()
                            )
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close app ring", tint = Color.White)
                    }
                }
            }
        }

        // Touch Mode Done Bar
        AnimatedVisibility(
            visible = state.flatPanelId != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = GlassElevated,
                border = BorderStroke(1.dp, CyanPrism.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Touch mode: tap inside the player",
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Button(
                        onClick = { viewModel.setFlatMode(null) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrism, contentColor = CyanDeep),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Done", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Menu Sheet
        AnimatedVisibility(
            visible = state.menuOpen,
            enter = slideInVertically { it / 2 } + fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioLowBouncy)),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = 84.dp)
        ) {
            MenuSheet(state, viewModel)
        }

        // Bottom Floating Control Dock
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DockIconButton(Icons.Outlined.CameraAlt, "Snapshot", "snapshot_button", onSnapshot)
                DockIconButton(Icons.AutoMirrored.Rounded.VolumeUp, "Enable sound", "sound_button") {
                    if (state.panels[PanelId.PS]?.visible == true) {
                        viewModel.enablePs5Sound()
                    } else {
                        viewModel.sendYouTubeCommand("unMute")
                        viewModel.setFlatMode(PanelId.VID)
                        viewModel.showToast("Tap unmute inside YouTube if muted, then Done")
                    }
                }
                DockIconButton(Icons.Rounded.GridView, "App ring", "ring_button") {
                    viewModel.showRingManually()
                }
            }

            Surface(
                onClick = { viewModel.toggleMenu() },
                shape = CircleShape,
                color = if (state.menuOpen) CyanPrism else GlassDark,
                border = BorderStroke(1.dp, if (state.menuOpen) CyanPrism else GlassBorder),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .height(54.dp)
                    .testTag("menu_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (state.menuOpen) Icons.Rounded.Close else Icons.Rounded.Menu,
                        contentDescription = "Menu",
                        tint = if (state.menuOpen) CyanDeep else InkPrimary
                    )
                    Text(
                        text = if (state.menuOpen) "Close" else "Menu",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.menuOpen) CyanDeep else InkPrimary
                    )
                }
            }
        }

        // Snapshot Preview Overlay
        val snap = state.snapshotBitmap
        if (snap != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE604060A))
                    .zIndex(120f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Image(
                            bitmap = snap.asImageBitmap(),
                            contentDescription = "SK Vision snapshot preview",
                            contentScale = ContentScale.Fit
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val ok = SnapshotHelper.saveToGallery(context, snap)
                                viewModel.showToast(if (ok) "Saved to Pictures/SK Vision" else "Could not save snapshot")
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPrism, contentColor = CyanDeep)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save")
                        }
                        Button(
                            onClick = { SnapshotHelper.shareBitmap(context, snap) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = GlassElevated, contentColor = InkPrimary)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        Button(
                            onClick = { viewModel.setSnapshotBitmap(null) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = GlassDark, contentColor = InkSecondary)
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockIconButton(
    icon: ImageVector,
    contentDescription: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = GlassDark,
        border = BorderStroke(1.dp, GlassBorder),
        shadowElevation = 8.dp,
        modifier = Modifier
            .size(54.dp)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = InkPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun DrawToolbar(state: VisionUiState, viewModel: VisionViewModel) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = GlassElevated,
        border = BorderStroke(1.dp, GlassBorder),
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VisionPresets.DRAW_COLORS.forEach { (hex, col) ->
                val selected = state.penColorHex.equals(hex, ignoreCase = true)
                Surface(
                    onClick = { viewModel.setPenColor(hex, col) },
                    shape = CircleShape,
                    color = col,
                    border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color(0x55FFFFFF)),
                    modifier = Modifier.size(48.dp)
                ) {}
            }
            MenuChip(if (state.penLineMode) "／ Line" else "✎ Free", selected = state.penLineMode) {
                viewModel.togglePenLineMode()
            }
            MenuChip("Undo") { viewModel.undoStroke() }
            MenuChip("Clear") { viewModel.clearDrawings() }
            MenuChip("Done", selected = true) { viewModel.exitMode() }
        }
    }
}

@Composable
private fun GameToolbar(state: VisionUiState, viewModel: VisionViewModel) {
    Surface(
        shape = CircleShape,
        color = GlassElevated,
        border = BorderStroke(1.dp, CyanPrism.copy(alpha = 0.55f)),
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "${state.gameScore} popped · ${kotlin.math.ceil(state.gameTimeLeft).toInt()}s",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = CyanPrism
            )
            MenuChip("Quit game") { viewModel.exitMode() }
        }
    }
}

@Composable
private fun MenuSheet(state: VisionUiState, viewModel: VisionViewModel) {
    var castCode by remember { mutableStateOf("") }
    var webInput by remember { mutableStateOf("") }
    var ytInput by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .heightIn(max = 460.dp),
        shape = RoundedCornerShape(26.dp),
        color = GlassDark,
        border = BorderStroke(1.dp, GlassBorder),
        shadowElevation = 20.dp
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MenuSection("Play") {
                MenuChip("Air draw") { viewModel.startDrawMode() }
                MenuChip("Pop game") { viewModel.startPopGame() }
                MenuChip("Add 3D object") { viewModel.add3DObject() }
                MenuChip("Stocks") { viewModel.bringToFront(PanelId.STOCKS) }
                MenuChip("Spotify") { viewModel.bringToFront(PanelId.SP) }
                MenuChip("Keyboard") { viewModel.bringToFront(PanelId.KB, yOff = -0.1f) }
            }

            MenuSection("World") {
                MenuChip("My room", selected = state.world == WorldMode.ROOM) { viewModel.setWorld(WorldMode.ROOM) }
                MenuChip("Space", selected = state.world == WorldMode.SPACE) { viewModel.setWorld(WorldMode.SPACE) }
            }

            MenuSection("PS5 cast") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = castCode,
                        onValueChange = { if (it.length <= 4) castCode = it.filter(Char::isDigit) },
                        placeholder = { Text("4-digit code", color = InkMuted) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = menuInputColors(),
                        modifier = Modifier.weight(1f)
                    )
                    MenuChip("Connect", selected = true) { viewModel.connectPs5Cast(castCode) }
                }
            }

            MenuSection("Browser") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = webInput,
                        onValueChange = { webInput = it },
                        placeholder = { Text("Website or search", color = InkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = menuInputColors(),
                        modifier = Modifier.weight(1f)
                    )
                    MenuChip("Open", selected = true) {
                        if (webInput.isNotBlank()) viewModel.openWebUrl(webInput)
                    }
                }
            }

            MenuSection("Screens") {
                MenuChip("Bring all here") { viewModel.recenterAll() }
                val wxVisible = state.panels[PanelId.WX]?.visible == true
                MenuChip(if (wxVisible) "Hide weather" else "Show weather") { viewModel.togglePanelVisible(PanelId.WX) }
                MenuChip("Remove 3D objects") { viewModel.clear3DObjects() }
                MenuChip(if (state.showSkeleton) "Hide hands" else "Show hands") { viewModel.toggleSkeleton() }
                MenuChip("Swap L/R") { viewModel.toggleSwapLR() }
                MenuChip("Reset layout") { viewModel.resetLayout() }
                MenuChip("Sound test") { viewModel.soundTest() }
            }

            MenuSection("Drawings") {
                MenuChip("Clear drawings") { viewModel.clearDrawings() }
                MenuChip("Keep drawings: ${if (state.keepDraw) "On" else "Off"}", selected = state.keepDraw) {
                    viewModel.toggleKeepDraw()
                }
            }

            MenuSection("Play a YouTube link") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = ytInput,
                        onValueChange = { ytInput = it },
                        placeholder = { Text("Paste a YouTube link", color = InkMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = menuInputColors(),
                        modifier = Modifier.weight(1f)
                    )
                    MenuChip("Play", selected = true) { viewModel.loadYouTube(ytInput) }
                }
            }
        }
    }
}

@Composable
private fun MenuSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = InkMuted)
        FlowWrapRow { content() }
    }
}

@Composable
private fun FlowWrapRow(content: @Composable () -> Unit) {
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}

@Composable
private fun MenuChip(label: String, selected: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) CyanPrism.copy(alpha = 0.22f) else Color(0x1CFFFFFF),
        border = BorderStroke(1.dp, if (selected) CyanPrism else GlassBorder),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = if (selected) CyanPrism else InkPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun menuInputColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyanPrism,
    unfocusedBorderColor = GlassBorder,
    focusedTextColor = InkPrimary,
    unfocusedTextColor = InkPrimary,
    cursorColor = CyanPrism,
    focusedContainerColor = Color(0x33000000),
    unfocusedContainerColor = Color(0x26000000)
)

private fun ringIconFor(name: String): ImageVector = when (name) {
    "play" -> Icons.Rounded.PlayArrow
    "globe" -> Icons.Rounded.Language
    "music" -> Icons.Rounded.MusicNote
    "pin" -> Icons.Rounded.LocationOn
    "keyboard" -> Icons.Rounded.Keyboard
    "draw" -> Icons.Rounded.Brush
    "balloon" -> Icons.Rounded.Celebration
    "cube" -> Icons.Rounded.ViewInAr
    "sparkles" -> Icons.Rounded.AutoAwesome
    "sun" -> Icons.Rounded.WbSunny
    "camera" -> Icons.Outlined.CameraAlt
    "x" -> Icons.Rounded.Public
    "chart" -> Icons.Rounded.TrendingUp
    "netflix" -> Icons.Rounded.PlayArrow
    "snapshot" -> Icons.Outlined.CameraAlt
    "gamepad" -> Icons.Rounded.SportsEsports
    "settings" -> Icons.Rounded.Settings
    else -> Icons.Rounded.PanTool
}
