package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.InteractionMode
import com.example.model.WorldMode
import com.example.ui.components.EffectsCanvas
import com.example.ui.components.FloatingPanelsLayer
import com.example.ui.components.HandSkeletonCanvas
import com.example.ui.components.ObjectsAndBalloonsCanvas
import com.example.ui.components.SpaceBackdropCanvas
import com.example.ui.components.SpatialHudOverlay
import com.example.ui.components.StartScreen
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.VoidBlack
import com.example.util.SnapshotHelper
import com.google.android.gms.location.LocationServices

@SuppressLint("MissingPermission")
@Composable
fun VisionScreen(viewModel: VisionViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current.density

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    // Fetch last known location helper
    val fetchLocationAndStart: (Boolean, Boolean) -> Unit = remember {
        { camGranted, locGranted ->
            viewModel.onPermissionStatus(camGranted, locGranted)
            if (locGranted) {
                runCatching {
                    val fused = LocationServices.getFusedLocationProviderClient(context)
                    fused.lastLocation.addOnSuccessListener { loc ->
                        if (loc != null) {
                            viewModel.updateLocation(loc.latitude, loc.longitude)
                        }
                    }
                }
            }
            viewModel.startExperience()
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val cam = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val loc = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        fetchLocationAndStart(cam, loc)
    }

    val takeSnapshot: () -> Unit = {
        val baseBmp = if (state.world == WorldMode.ROOM) previewViewRef?.bitmap else null
        val vw = (previewViewRef?.width ?: 1080).coerceAtLeast(360)
        val vh = (previewViewRef?.height ?: 1920).coerceAtLeast(640)
        val shot = SnapshotHelper.createCompositeSnapshot(
            baseCameraBitmap = baseBmp,
            width = vw,
            height = vh,
            density = density,
            world = state.world,
            camQuat = state.camQuat,
            panels = state.panels,
            objects = state.objects,
            strokes = state.strokes,
            hands = state.trackedHands,
            weather = state.weather
        )
        viewModel.setSnapshotBitmap(shot)
    }

    // Trigger snapshot when invoked from radial Palm App Ring
    LaunchedEffect(state.layoutSavedNotice) {
        if (state.layoutSavedNotice > 0) {
            takeSnapshot()
        }
    }

    // Back button closes overlays cleanly before exiting
    BackHandler(enabled = state.started && (state.snapshotBitmap != null || state.flatPanelId != null || state.menuOpen || state.ringVisible || state.mode != InteractionMode.UI)) {
        when {
            state.snapshotBitmap != null -> viewModel.setSnapshotBitmap(null)
            state.flatPanelId != null -> viewModel.setFlatMode(null)
            state.menuOpen -> viewModel.toggleMenu(false)
            state.ringVisible -> viewModel.hideRing()
            state.mode != InteractionMode.UI -> viewModel.exitMode()
        }
    }

    if (!state.started) {
        StartScreen(
            starting = state.starting,
            statusText = state.startStatus,
            motionAvailable = state.motionAvailable,
            onStart = {
                val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                val locGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (camGranted && locGranted) {
                    fetchLocationAndStart(true, true)
                } else {
                    permissionsLauncher.launch(
                        arrayOf(
                            Manifest.permission.CAMERA,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val vpWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val vpHeightPx = with(LocalDensity.current) { maxHeight.toPx() }

        LaunchedEffect(vpWidthPx, vpHeightPx, density) {
            viewModel.updateViewport(vpWidthPx, vpHeightPx, density)
        }

        // Layer 1: Camera Passthrough OR Deep Space Starfield
        if (state.cameraPermissionGranted && state.world == WorldMode.ROOM) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        previewViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            DisposableEffect(lifecycleOwner, previewViewRef) {
                val pv = previewViewRef
                val providerFuture = ProcessCameraProvider.getInstance(context)
                val listener = Runnable {
                    val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@Runnable
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = pv?.surfaceProvider
                    }
                    val analysis = viewModel.handTracker.createImageAnalysis()
                    runCatching {
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis
                        )
                    }
                }
                providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
                onDispose {
                    runCatching { providerFuture.get().unbindAll() }
                }
            }
        } else if (state.world == WorldMode.SPACE) {
            SpaceBackdropCanvas(camQuat = state.camQuat, timeSec = state.timeSec)
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(DeepNavy, VoidBlack), radius = 1400f))
            )
        }

        // Layer 1.5: Touch gesture backdrop (spin 3D objects / touch-look in UI mode)
        if (state.mode == InteractionMode.UI && state.flatPanelId == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset -> viewModel.onCanvasDragStart(offset.x, offset.y) },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                viewModel.onCanvasDragMove(change.position.x, change.position.y, dragAmount.x, dragAmount.y)
                            },
                            onDragEnd = { viewModel.onCanvasDragEnd() },
                            onDragCancel = { viewModel.onCanvasDragEnd() }
                        )
                    }
            )
        }

        // Layer 2: Floating Spatial Glass Panels
        FloatingPanelsLayer(
            state = state,
            viewModel = viewModel,
            viewportWidth = vpWidthPx,
            viewportHeight = vpHeightPx
        )

        // Layer 2.5: In DRAW / GAME modes capture gestures over panels so you can draw on panels or pop balloons freely
        if (state.mode == InteractionMode.DRAW || state.mode == InteractionMode.GAME) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(state.mode) {
                        detectTapGestures { offset ->
                            viewModel.onCanvasTap(offset.x, offset.y)
                        }
                    }
                    .pointerInput(state.mode) {
                        detectDragGestures(
                            onDragStart = { offset -> viewModel.onCanvasDragStart(offset.x, offset.y) },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                viewModel.onCanvasDragMove(change.position.x, change.position.y, dragAmount.x, dragAmount.y)
                            },
                            onDragEnd = { viewModel.onCanvasDragEnd() },
                            onDragCancel = { viewModel.onCanvasDragEnd() }
                        )
                    }
            )
        }

        // Layer 3: 3D Objects & Pop Game Balloons
        ObjectsAndBalloonsCanvas(
            objects = state.objects,
            balloons = state.balloons,
            camQuat = state.camQuat,
            timeSec = state.timeSec
        )

        // Layer 4: Air Draw Neon Strokes & Balloon Pop Particles
        EffectsCanvas(
            strokes = state.strokes,
            particles = state.particles,
            panels = state.panels,
            camQuat = state.camQuat
        )

        // Layer 5: Hand Tracking Ghost Skeleton + Cursor + Dwell / Palm Progress Rings
        HandSkeletonCanvas(
            hands = state.trackedHands,
            showSkeleton = state.showSkeleton,
            cursorActive = state.cursorActive,
            cursorX = state.cursorX,
            cursorY = state.cursorY,
            isPinching = state.isPinching,
            isPointing = state.isPointing,
            mode = state.mode,
            penColor = state.penColor,
            aimedPanelId = state.aimedPanelId,
            hoveredRingIndex = state.hoveredRingIndex,
            dwellProgress = state.dwellProgress,
            palmProgress = state.palmProgress
        )

        // Layer 6: HUD Chip, Contextual Toolbars, Radial App Ring, Menu Sheet, Snapshot Modal
        SpatialHudOverlay(
            state = state,
            viewModel = viewModel,
            onSnapshot = takeSnapshot
        )
    }
}
