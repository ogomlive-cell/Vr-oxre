package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LayoutStorage
import com.example.data.WeatherRepository
import com.example.engine.Camera3D
import com.example.engine.Mesh3DRenderer
import com.example.engine.Quat
import com.example.engine.Vec3
import com.example.engine.intersectPanelLocal
import com.example.engine.localToWorldOnPanel
import com.example.engine.pointInQuad
import com.example.model.Balloon3D
import com.example.model.DrawStroke
import com.example.model.InteractionMode
import com.example.model.ObjKind
import com.example.model.Object3D
import com.example.model.PanelId
import com.example.model.PanelState
import com.example.model.Particle2D
import com.example.model.TrackedHand
import com.example.model.VisionPresets
import com.example.model.WeatherData
import com.example.model.WorldMode
import com.example.sensors.OrientationTracker
import com.example.tracking.HandTracker
import com.example.util.SoundHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class VisionUiState(
    val started: Boolean = false,
    val startStatus: String = "",
    val starting: Boolean = false,
    val world: WorldMode = WorldMode.ROOM,
    val mode: InteractionMode = InteractionMode.UI,
    val menuOpen: Boolean = false,
    val flatPanelId: PanelId? = null,
    val ringVisible: Boolean = false,
    val ringX: Float = 0f,
    val ringY: Float = 0f,
    val camQuat: Quat = Quat.IDENTITY,
    val motionAvailable: Boolean = false,
    val motionActive: Boolean = false,
    val showSkeleton: Boolean = true,
    val swapLR: Boolean = false,
    val handsPaused: Boolean = false,
    val handTrackingReady: Boolean = false,
    val trackedHands: List<TrackedHand> = emptyList(),
    val handFps: Int = 0,
    val cursorX: Float = 0f,
    val cursorY: Float = 0f,
    val cursorActive: Boolean = false,
    val isPinching: Boolean = false,
    val isPointing: Boolean = false,
    val dwellProgress: Float = 0f,
    val palmProgress: Float = 0f,
    val hoveredRingIndex: Int? = null,
    val aimedPanelId: PanelId? = null,
    val heldPanelId: PanelId? = null,
    val panels: Map<PanelId, PanelState> = emptyMap(),
    val objects: List<Object3D> = emptyList(),
    val strokes: List<DrawStroke> = emptyList(),
    val penColorHex: String = "#5EE0FF",
    val penColor: Color = Color(0xFF5EE0FF),
    val penLineMode: Boolean = false,
    val keepDraw: Boolean = false,
    val balloons: List<Balloon3D> = emptyList(),
    val particles: List<Particle2D> = emptyList(),
    val gameActive: Boolean = false,
    val gameScore: Int = 0,
    val gameTimeLeft: Float = 60f,
    val bestScore: Int = 0,
    val youtubeId: String = VisionPresets.DEFAULT_YOUTUBE_ID,
    val youtubePlaying: Boolean = false,
    val youtubeMuted: Boolean = true,
    val youtubeCommandSeq: Int = 0,
    val youtubeCommand: String = "",
    val webUrl: String = "https://en.m.wikipedia.org/wiki/Main_Page",
    val webHistory: List<String> = emptyList(),
    val webReloadSeq: Int = 0,
    val spotifyPlaylistId: String = VisionPresets.SPOTIFY_PLAYLISTS.first().value,
    val spotifyPlaying: Boolean = false,
    val spotifyCommandSeq: Int = 0,
    val spotifyCommand: String = "",
    val stockSymbol: String = "",
    val stockTitle: String = "Markets",
    val stockOverviewMode: Boolean = true,
    val ps5Code: String = "",
    val ps5ConnectSeq: Int = 0,
    val ps5Status: String = "Open cast.html on your Mac (Chrome is best), then enter the 4-digit code.",
    val ps5SoundEnabled: Boolean = false,
    val ps5SoundSeq: Int = 0,
    val keyboardText: String = "",
    val weather: WeatherData = WeatherData(),
    val toastMessage: String? = null,
    val snapshotBitmap: Bitmap? = null,
    val timeSec: Float = 0f,
    val cameraPermissionGranted: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val layoutSavedNotice: Int = 0
)

class VisionViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = LayoutStorage(application)
    private val weatherRepo = WeatherRepository()
    val orientationTracker = OrientationTracker(application)

    private val _state = MutableStateFlow(
        VisionUiState(
            motionAvailable = orientationTracker.isAvailable,
            bestScore = storage.bestScore,
            keepDraw = storage.keepDraw,
            swapLR = storage.swapLR,
            panels = createDefaultPanels(Quat.IDENTITY)
        )
    )
    val state: StateFlow<VisionUiState> = _state.asStateFlow()

    val handTracker = HandTracker(
        context = application,
        onResult = { hands, fps -> onHandResults(hands, fps) },
        onStatus = { msg ->
            if (!_state.value.started) {
                _state.update { it.copy(startStatus = msg) }
            }
        }
    )

    private var viewportW = 1080f
    private var viewportH = 2400f
    private var density = application.resources.displayMetrics.density
    private var nextObjId = 1
    private var nextObjKindIdx = 0
    private var nextStrokeId = 1
    private var nextBalloonId = 1
    private var gameSpawnTimer = 0f
    private var gameForward = Vec3.FORWARD
    private var activeStrokeId: Int? = null

    private var toastHideTime = 0L
    private var lastFrameMs = SystemClock.uptimeMillis()
    private var startTimeMs = lastFrameMs

    // Drag state (touch or hand)
    private var draggingPanelId: PanelId? = null
    private var draggingObjId: Int? = null
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragStartRotX = 0f
    private var dragStartRotY = 0f
    private var twoHandSpan0 = 0f
    private var twoHandVal0 = 0f

    // Hand gesture state machine
    @Volatile
    private var latestHands: List<TrackedHand> = emptyList()
    @Volatile
    private var latestFps: Int = 0
    private var pinching = false
    private var palmHoldSec = 0f
    private var palmAnchor: Pair<Float, Float>? = null
    private var ringKeepSec = 0f
    private var fistHoldSec = 0f
    private var dwellIndex: Int? = null
    private var dwellSec = 0f
    private var dwellFired = false
    private var lastPinchPanel: PanelId? = null
    private var lastPinchTimeMs = 0L
    private var saveTimerSec = 0f
    private var lastWeatherLat: Double? = null
    private var lastWeatherLon: Double? = null

    private val rng = Random(System.currentTimeMillis())

    init {
        handTracker.swapLR = storage.swapLR
        startSimulationLoop()
    }

    fun updateViewport(width: Float, height: Float, screenDensity: Float) {
        viewportW = width.coerceAtLeast(100f)
        viewportH = height.coerceAtLeast(100f)
        density = screenDensity
        handTracker.updateViewport(viewportW, viewportH)
    }

    fun onPermissionStatus(cameraGranted: Boolean, locationGranted: Boolean) {
        _state.update {
            it.copy(
                cameraPermissionGranted = cameraGranted,
                locationPermissionGranted = locationGranted
            )
        }
    }

    fun startExperience(lat: Double? = null, lon: Double? = null) {
        if (_state.value.starting || _state.value.started) return
        lastWeatherLat = lat
        lastWeatherLon = lon
        _state.update { it.copy(starting = true, startStatus = "Initializing spatial sensors…") }
        orientationTracker.start()

        viewModelScope.launch {
            val ready = if (_state.value.cameraPermissionGranted) {
                handTracker.initialize()
            } else {
                _state.update { it.copy(startStatus = "Camera off — launching in Space & Touch mode") }
                delay(350)
                false
            }
            val q = orientationTracker.getCombinedQuaternion()
            val saved = storage.loadLayout()
            val world = if (!_state.value.cameraPermissionGranted) WorldMode.SPACE else (saved?.world ?: WorldMode.ROOM)

            _state.update { current ->
                current.copy(
                    started = true,
                    starting = false,
                    handTrackingReady = ready,
                    world = world,
                    camQuat = q,
                    panels = saved?.panels?.takeIf { it.isNotEmpty() } ?: createDefaultPanels(q),
                    objects = saved?.objects ?: emptyList(),
                    strokes = if (storage.keepDraw) (saved?.strokes ?: emptyList()) else emptyList(),
                    youtubeId = saved?.youtubeId ?: VisionPresets.DEFAULT_YOUTUBE_ID,
                    webUrl = saved?.webUrl?.ifBlank { current.webUrl } ?: current.webUrl,
                    webHistory = if (!saved?.webUrl.isNullOrBlank()) listOf(saved!!.webUrl) else emptyList(),
                    stockSymbol = saved?.stockSymbol ?: "",
                    stockTitle = saved?.stockName ?: "Markets",
                    stockOverviewMode = saved?.stockOverviewMode ?: true
                )
            }
            nextObjId = (_state.value.objects.maxOfOrNull { it.id } ?: 0) + 1
            nextStrokeId = (_state.value.strokes.maxOfOrNull { it.id } ?: 0) + 1

            showToast(
                if (saved != null) "Welcome back. Layout restored!"
                else if (ready) "Show open palm for app ring · Pinch to interact"
                else "Drag panels, pinch or tap to interact!"
            )

            refreshWeather(lastWeatherLat, lastWeatherLon)
            launch {
                while (isActive) {
                    delay(15 * 60 * 1000L)
                    refreshWeather(lastWeatherLat, lastWeatherLon)
                }
            }
        }
    }

    fun updateLocation(lat: Double, lon: Double) {
        lastWeatherLat = lat
        lastWeatherLon = lon
        if (_state.value.started) {
            refreshWeather(lat, lon)
        }
    }

    private fun refreshWeather(lat: Double?, lon: Double?) {
        viewModelScope.launch {
            val data = weatherRepo.fetchWeather(lat, lon)
            _state.update { it.copy(weather = data) }
        }
    }

    private fun onHandResults(hands: List<TrackedHand>, fps: Int) {
        latestHands = hands
        latestFps = fps
    }

    private fun startSimulationLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(16L)
                if (!_state.value.started) continue
                val now = SystemClock.uptimeMillis()
                val dt = ((now - lastFrameMs) / 1000f).coerceIn(0.001f, 0.08f)
                lastFrameMs = now
                val tSec = (now - startTimeMs) / 1000f
                tick(dt, tSec, now)
            }
        }
    }

    private fun tick(dt: Float, tSec: Float, nowMs: Long) {
        val camQuat = orientationTracker.getCombinedQuaternion()
        val motionActive = orientationTracker.hasReading

        // Process hand tracking gestures
        val hands = if (_state.value.handsPaused) emptyList() else latestHands.sortedByDescending { it.side == "R" }
        processHands(dt, hands, camQuat, nowMs)

        // Update 3D objects spin
        val updatedObjs = _state.value.objects.map { o ->
            if (o.spin && draggingObjId != o.id) o.copy(rotY = o.rotY + dt * 0.5f) else o
        }

        // Update Pop Game balloons + particles
        var score = _state.value.gameScore
        var timeLeft = _state.value.gameTimeLeft
        var gameActive = _state.value.gameActive
        var mode = _state.value.mode
        var bestScore = _state.value.bestScore
        var balloons = _state.value.balloons
        val particles = _state.value.particles.mapNotNull { p ->
            val nl = p.life - dt
            if (nl <= 0f) null
            else p.copy(x = p.x + p.vx * dt, y = p.y + p.vy * dt, vy = p.vy + 520f * dt, life = nl)
        }.toMutableList()

        if (gameActive) {
            timeLeft -= dt
            gameSpawnTimer -= dt
            if (gameSpawnTimer <= 0f) {
                val hue = rng.nextFloat() * 360f
                val col = Color.hsl(hue, 0.85f, 0.58f)
                val dir = gameForward
                    .rotateAxisAngle(Vec3.UP, (rng.nextFloat() - 0.5f) * 1.9f)
                    .plus(Vec3(0f, rng.nextFloat() * 0.35f - 0.35f, 0f))
                    .normalized()
                val newB = Balloon3D(
                    id = nextBalloonId++,
                    position = dir * (900f + rng.nextFloat() * 480f),
                    vy = 48f + rng.nextFloat() * 52f,
                    life = 0f,
                    color = col,
                    phase = rng.nextFloat() * 6.28f
                )
                balloons = balloons + newB
                gameSpawnTimer = (0.95f - (60f - timeLeft) * 0.008f).coerceAtLeast(0.45f)
            }

            val tips = hands.mapNotNull { it.points.getOrNull(8) }
            val remaining = mutableListOf<Balloon3D>()
            for (b in balloons) {
                val nl = b.life + dt
                if (nl > 10f) continue
                val npos = b.position + Vec3(sin(nl * 2f + b.phase) * 14f * dt, b.vy * dt, 0f)
                val proj = Camera3D.project(npos, camQuat, viewportW, viewportH)
                val popped = if (proj != null && tips.isNotEmpty()) {
                    val r = (76f * proj.scale).coerceIn(30f, 150f) * 1.15f
                    tips.any { hypot(it.first - proj.x, it.second - proj.y) < r }
                } else false

                if (popped && proj != null) {
                    score++
                    SoundHelper.playPopSound()
                    spawnParticles(particles, proj.x, proj.y, b.color)
                } else {
                    remaining.add(b.copy(position = npos, life = nl))
                }
            }
            balloons = remaining

            if (timeLeft <= 0f) {
                gameActive = false
                mode = InteractionMode.UI
                balloons = emptyList()
                if (score > bestScore) {
                    bestScore = score
                    storage.bestScore = bestScore
                }
                showToast("Game over! $score popped · Best $bestScore")
            }
        }

        // Auto-clear toast
        val currentToast = if (_state.value.toastMessage != null && nowMs > toastHideTime) null else _state.value.toastMessage

        // Auto-save layout every 4s
        saveTimerSec += dt
        if (saveTimerSec >= 4f) {
            saveTimerSec = 0f
            persistLayout()
        }

        _state.update {
            it.copy(
                camQuat = camQuat,
                motionActive = motionActive,
                timeSec = tSec,
                trackedHands = hands,
                handFps = latestFps,
                objects = updatedObjs,
                balloons = balloons,
                particles = particles,
                gameScore = score,
                gameTimeLeft = timeLeft.coerceAtLeast(0f),
                gameActive = gameActive,
                mode = mode,
                bestScore = bestScore,
                toastMessage = currentToast
            )
        }
    }

    private fun processHands(dt: Float, hands: List<TrackedHand>, camQuat: Quat, nowMs: Long) {
        val st = _state.value
        if (hands.isEmpty()) {
            if (pinching) {
                pinching = false
                endDrag()
                activeStrokeId = null
            }
            palmHoldSec = 0f
            palmAnchor = null
            dwellSec = 0f
            dwellIndex = null
            dwellFired = false
            fistHoldSec = 0f
            var ringVis = st.ringVisible
            if (ringVis) {
                ringKeepSec -= dt
                if (ringKeepSec <= 0f) ringVis = false
            }
            _state.update {
                it.copy(
                    cursorActive = false,
                    isPinching = false,
                    isPointing = false,
                    dwellProgress = 0f,
                    palmProgress = 0f,
                    ringVisible = ringVis,
                    hoveredRingIndex = null,
                    aimedPanelId = null
                )
            }
            return
        }

        val p = hands[0].points
        val wrist = p[0]
        val midMcp = p[9]
        val size = dist(wrist, midMcp).coerceAtLeast(1f)
        val pd = dist(p[4], p[8]) / size
        fun ext(tip: Int, pip: Int) = dist(wrist, p[tip]) > dist(wrist, p[pip]) * 1.12f
        val pointing = ext(8, 6) && !ext(12, 10) && !ext(16, 14) && pd > 0.42f

        val tx = if (pointing) p[8].first else (p[4].first + p[8].first) * 0.5f
        val ty = if (pointing) p[8].second else (p[4].second + p[8].second) * 0.5f
        val k = if (pinching) 0.4f else 0.55f
        val cx = if (!st.cursorActive) tx else st.cursorX + (tx - st.cursorX) * k
        val cy = if (!st.cursorActive) ty else st.cursorY + (ty - st.cursorY) * k

        // Check pinch start / end
        val hoveredRing = if (st.ringVisible) findRingItemAt(cx, cy, st.ringX, st.ringY) else null
        if (!pinching && pd < 0.33f) {
            pinching = true
            if (hoveredRing != null) {
                runRingApp(VisionPresets.RING_APPS[hoveredRing])
            } else if (st.mode == InteractionMode.DRAW) {
                startStrokeAt(cx, cy, size, camQuat)
            } else if (st.mode == InteractionMode.UI) {
                val obj = Mesh3DRenderer.hitTestObject(st.objects, cx, cy, camQuat, viewportW, viewportH)
                if (obj != null) {
                    startObjectDrag(obj, cx, cy)
                } else {
                    val panelId = panelAtScreen(cx, cy, camQuat)
                    if (panelId != null) {
                        if (lastPinchPanel == panelId && nowMs - lastPinchTimeMs < 480L) {
                            lastPinchPanel = null
                            toggleFocusPanel(panelId)
                        } else {
                            lastPinchPanel = panelId
                            lastPinchTimeMs = nowMs
                            startPanelDrag(panelId, cx, cy, camQuat)
                        }
                    }
                }
            }
        } else if (pinching && pd > 0.50f) {
            pinching = false
            activeStrokeId = null
            endDrag()
        }

        // Continuing air draw stroke
        if (pinching && st.mode == InteractionMode.DRAW && activeStrokeId != null) {
            extendStrokeAt(cx, cy, size, camQuat)
        }

        // Continuing drag + two-hand scaling
        if (pinching && (draggingPanelId != null || draggingObjId != null)) {
            val h2 = hands.getOrNull(1)?.points
            if (h2 != null && dist(h2[4], h2[8]) / dist(h2[0], h2[9]).coerceAtLeast(1f) < 0.36f) {
                val h2x = (h2[4].first + h2[8].first) * 0.5f
                val h2y = (h2[4].second + h2[8].second) * 0.5f
                val span = hypot(cx - h2x, cy - h2y).coerceAtLeast(30f)
                applyTwoHandScale(span)
            } else {
                twoHandSpan0 = 0f
            }
            moveDragTo(cx, cy, camQuat)
        }

        // Dwell click on ring items
        var dwellProg = 0f
        if (pointing && !pinching && hoveredRing != null && !dwellFired) {
            if (dwellIndex == hoveredRing) dwellSec += dt else { dwellIndex = hoveredRing; dwellSec = 0f }
            dwellProg = (dwellSec / 0.42f).coerceIn(0f, 1f)
            if (dwellSec >= 0.42f) {
                runRingApp(VisionPresets.RING_APPS[hoveredRing])
                dwellFired = true
                dwellSec = 0f
            }
        } else {
            dwellSec = 0f
            if (hoveredRing == null) dwellFired = false
        }

        // Fist gesture closes ring & menu
        val anyFist = hands.any { h ->
            val hp = h.points
            val w0 = hp[0]
            listOf(8 to 6, 12 to 10, 16 to 14, 20 to 18).all { (t, pp) -> dist(w0, hp[t]) < dist(w0, hp[pp]) }
        }
        var menuOpen = st.menuOpen
        var ringVis = st.ringVisible
        var rx = st.ringX
        var ry = st.ringY
        if (anyFist) {
            fistHoldSec += dt
            if (fistHoldSec > 0.28f && (ringVis || menuOpen)) {
                ringVis = false
                menuOpen = false
                fistHoldSec = -1f
            }
        } else {
            fistHoldSec = 0f
        }

        // Open palm gesture summons radial app ring
        val openHand = hands.firstOrNull { h ->
            val hp = h.points
            val w0 = hp[0]
            val sz = dist(w0, hp[9]).coerceAtLeast(1f)
            val ext2 = { t: Int, pp: Int -> dist(w0, hp[t]) > dist(w0, hp[pp]) * 1.12f }
            dist(hp[4], hp[8]) / sz > 0.58f && listOf(8 to 6, 12 to 10, 16 to 14, 20 to 18).all { (t, pp) -> ext2(t, pp) }
        }
        var palmProg = 0f
        if (openHand != null && !pinching && st.flatPanelId == null) {
            val anchor = openHand.points[9]
            val sz = dist(openHand.points[0], anchor).coerceAtLeast(1f)
            val prev = palmAnchor
            if (prev != null && dist(prev, anchor) < sz * 0.38f) {
                palmHoldSec += dt
            } else {
                palmHoldSec = 0f
                palmAnchor = anchor
            }
            if (!ringVis) {
                palmProg = (palmHoldSec / 0.45f).coerceIn(0f, 1f)
                if (palmHoldSec >= 0.45f) {
                    ringVis = true
                    ringKeepSec = 3.5f
                    rx = clampRingX(anchor.first)
                    ry = clampRingY(anchor.second - sz * 0.3f)
                }
            } else {
                rx += (clampRingX(anchor.first) - rx) * 0.3f
                ry += (clampRingY(anchor.second - sz * 0.3f) - ry) * 0.3f
                ringKeepSec = 2.5f
            }
        } else {
            palmHoldSec = 0f
            palmAnchor = null
            if (ringVis) {
                ringKeepSec -= dt
                if (ringKeepSec <= 0f) ringVis = false
            }
        }

        val aimed = if (!pinching && st.mode == InteractionMode.UI && hoveredRing == null) {
            panelAtScreen(cx, cy, camQuat)
        } else draggingPanelId

        _state.update {
            it.copy(
                cursorX = cx,
                cursorY = cy,
                cursorActive = true,
                isPinching = pinching,
                isPointing = pointing,
                dwellProgress = dwellProg,
                palmProgress = palmProg,
                ringVisible = ringVis,
                ringX = rx,
                ringY = ry,
                hoveredRingIndex = hoveredRing,
                menuOpen = menuOpen,
                aimedPanelId = aimed
            )
        }
    }

    private fun clampRingX(x: Float): Float = x.coerceIn(170f * density, viewportW - 170f * density)
    private fun clampRingY(y: Float): Float = y.coerceIn(210f * density, viewportH - 190f * density)

    private fun findRingItemAt(x: Float, y: Float, rx: Float, ry: Float): Int? {
        val radius = 132f * density
        val n = VisionPresets.RING_APPS.size
        for (i in 0 until n) {
            val ang = -PI / 2.0 + i * 2.0 * PI / n
            val ix = rx + (cos(ang) * radius).toFloat()
            val iy = ry + (sin(ang) * radius).toFloat()
            if (hypot(x - ix, y - iy) < 34f * density) return i
        }
        return null
    }

    private fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>): Float =
        hypot(a.first - b.first, a.second - b.second)

    // ---------- Touch Interaction (Panels, 3D Objects, Draw, Pop Game) ----------
    fun onCanvasTap(x: Float, y: Float) {
        val st = _state.value
        if (st.mode == InteractionMode.GAME) {
            popBalloonAt(x, y)
            return
        }
    }

    fun onCanvasDragStart(x: Float, y: Float): Boolean {
        val st = _state.value
        if (st.mode == InteractionMode.DRAW) {
            startStrokeAt(x, y, 160f, st.camQuat)
            return true
        }
        if (st.mode == InteractionMode.GAME) {
            popBalloonAt(x, y)
            return true
        }
        val obj = Mesh3DRenderer.hitTestObject(st.objects, x, y, st.camQuat, viewportW, viewportH)
        if (obj != null) {
            startObjectDrag(obj, x, y)
            return true
        }
        return false
    }

    fun onCanvasDragMove(x: Float, y: Float, dx: Float, dy: Float) {
        val st = _state.value
        if (st.mode == InteractionMode.DRAW) {
            extendStrokeAt(x, y, 160f, st.camQuat)
            return
        }
        if (st.mode == InteractionMode.GAME) {
            popBalloonAt(x, y)
            return
        }
        if (draggingObjId != null || draggingPanelId != null) {
            moveDragTo(x, y, st.camQuat)
        } else {
            orientationTracker.applyTouchLook(dx, dy)
        }
    }

    fun onCanvasDragEnd() {
        activeStrokeId = null
        endDrag()
    }

    fun startPanelDrag(panelId: PanelId, screenX: Float, screenY: Float, camQuat: Quat = _state.value.camQuat) {
        val panel = _state.value.panels[panelId] ?: return
        val proj = Camera3D.project(panel.position, camQuat, viewportW, viewportH)
        draggingPanelId = panelId
        draggingObjId = null
        dragOffsetX = if (proj != null) proj.x - screenX else 0f
        dragOffsetY = if (proj != null) proj.y - screenY else 0f
        twoHandSpan0 = 0f
        _state.update { it.copy(heldPanelId = panelId) }
    }

    private fun startObjectDrag(obj: Object3D, screenX: Float, screenY: Float) {
        draggingObjId = obj.id
        draggingPanelId = null
        dragStartX = screenX
        dragStartY = screenY
        dragStartRotX = obj.rotX
        dragStartRotY = obj.rotY
        twoHandSpan0 = 0f
        _state.update {
            it.copy(objects = it.objects.map { o -> if (o.id == obj.id) o.copy(spin = false) else o })
        }
    }

    fun moveDragTo(screenX: Float, screenY: Float, camQuat: Quat = _state.value.camQuat) {
        val pid = draggingPanelId
        if (pid != null) {
            val dir = Camera3D.rayDir(screenX + dragOffsetX, screenY + dragOffsetY, camQuat, viewportW, viewportH)
            _state.update { st ->
                val cur = st.panels[pid] ?: return@update st
                st.copy(panels = st.panels + (pid to cur.copy(position = dir * cur.dist)))
            }
            return
        }
        val oid = draggingObjId
        if (oid != null) {
            val nry = dragStartRotY + (screenX - dragStartX) * 0.012f
            val nrx = dragStartRotX + (screenY - dragStartY) * 0.012f
            _state.update { st ->
                st.copy(objects = st.objects.map { o -> if (o.id == oid) o.copy(rotX = nrx, rotY = nry) else o })
            }
        }
    }

    private fun applyTwoHandScale(span: Float) {
        val pid = draggingPanelId
        val oid = draggingObjId
        if (twoHandSpan0 <= 0f) {
            twoHandSpan0 = span
            twoHandVal0 = when {
                pid != null -> _state.value.panels[pid]?.dist ?: 1300f
                oid != null -> _state.value.objects.firstOrNull { it.id == oid }?.scale ?: 0.75f
                else -> 1f
            }
            return
        }
        val k = span / twoHandSpan0
        if (pid != null) {
            val newDist = (twoHandVal0 / k).coerceIn(480f, 2800f)
            _state.update { st ->
                val cur = st.panels[pid] ?: return@update st
                st.copy(panels = st.panels + (pid to cur.copy(dist = newDist, position = cur.position.normalized() * newDist)))
            }
        } else if (oid != null) {
            val newScale = (twoHandVal0 * k).coerceIn(0.3f, 3.6f)
            _state.update { st ->
                st.copy(objects = st.objects.map { o -> if (o.id == oid) o.copy(scale = newScale) else o })
            }
        }
    }

    fun endDrag() {
        val oid = draggingObjId
        draggingPanelId = null
        draggingObjId = null
        twoHandSpan0 = 0f
        _state.update { it.copy(heldPanelId = null) }
        if (oid != null) {
            viewModelScope.launch {
                delay(2500L)
                _state.update { st ->
                    st.copy(objects = st.objects.map { o -> if (o.id == oid) o.copy(spin = true) else o })
                }
            }
        }
    }

    private fun panelAtScreen(x: Float, y: Float, camQuat: Quat): PanelId? {
        var best: PanelId? = null
        var bestDist = Float.MAX_VALUE
        for ((id, ps) in _state.value.panels) {
            if (!ps.visible) continue
            val centerProj = Camera3D.project(ps.position, camQuat, viewportW, viewportH) ?: continue
            val halfW = id.baseWidthDp * density * 0.52f * (centerProj.scale * 1.15f).coerceIn(0.35f, 1.35f)
            val halfH = id.baseHeightDp * density * 0.52f * (centerProj.scale * 1.15f).coerceIn(0.35f, 1.35f)
            val q0 = (centerProj.x - halfW) to (centerProj.y - halfH)
            val q1 = (centerProj.x + halfW) to (centerProj.y - halfH)
            val q2 = (centerProj.x + halfW) to (centerProj.y + halfH)
            val q3 = (centerProj.x - halfW) to (centerProj.y + halfH)
            if (pointInQuad(x, y, q0, q1, q2, q3)) {
                val d = hypot(centerProj.x - x, centerProj.y - y)
                if (d < bestDist) {
                    bestDist = d
                    best = id
                }
            }
        }
        return best
    }

    // ---------- Air Draw ----------
    private fun startStrokeAt(x: Float, y: Float, handSize: Float, camQuat: Quat) {
        val st = _state.value
        val pid = panelAtScreen(x, y, camQuat)
        val panelPos = pid?.let { st.panels[it]?.position }
        val localPt = if (pid != null && panelPos != null) {
            intersectPanelLocal(panelPos, x, y, camQuat, viewportW, viewportH)
        } else null
        val pt = localPt ?: Camera3D.rayDir(x, y, camQuat, viewportW, viewportH) * (110000f / handSize.coerceAtLeast(40f)).coerceIn(550f, 1600f)
        val id = nextStrokeId++
        activeStrokeId = id
        val stroke = DrawStroke(
            id = id,
            color = st.penColor,
            colorHex = st.penColorHex,
            panelId = if (localPt != null) pid else null,
            isLine = st.penLineMode,
            points = listOf(pt)
        )
        _state.update { it.copy(strokes = it.strokes + stroke) }
    }

    private fun extendStrokeAt(x: Float, y: Float, handSize: Float, camQuat: Quat) {
        val sid = activeStrokeId ?: return
        val st = _state.value
        val s = st.strokes.firstOrNull { it.id == sid } ?: return
        val panelPos = s.panelId?.let { st.panels[it]?.position }
        val np = if (s.panelId != null && panelPos != null) {
            intersectPanelLocal(panelPos, x, y, camQuat, viewportW, viewportH)
        } else {
            Camera3D.rayDir(x, y, camQuat, viewportW, viewportH) * (110000f / handSize.coerceAtLeast(40f)).coerceIn(550f, 1600f)
        } ?: return

        val updatedPts = if (s.isLine) {
            listOf(s.points.first(), np)
        } else {
            val lastWorld = if (s.panelId != null && panelPos != null) localToWorldOnPanel(panelPos, s.points.last()) else s.points.last()
            val lp = Camera3D.project(lastWorld, camQuat, viewportW, viewportH)
            if (lp != null && hypot(lp.x - x, lp.y - y) < 4f) return
            s.points + np
        }
        _state.update { cur ->
            cur.copy(strokes = cur.strokes.map { if (it.id == sid) it.copy(points = updatedPts) else it })
        }
    }

    // ---------- Pop Game ----------
    private fun popBalloonAt(x: Float, y: Float) {
        val st = _state.value
        if (!st.gameActive) return
        val camQuat = st.camQuat
        val hit = st.balloons.firstOrNull { b ->
            val p = Camera3D.project(b.position, camQuat, viewportW, viewportH) ?: return@firstOrNull false
            val r = (76f * p.scale).coerceIn(36f, 160f) * 1.25f
            hypot(x - p.x, y - p.y) <= r
        } ?: return
        val proj = Camera3D.project(hit.position, camQuat, viewportW, viewportH)
        val particles = st.particles.toMutableList()
        if (proj != null) spawnParticles(particles, proj.x, proj.y, hit.color)
        SoundHelper.playPopSound()
        _state.update {
            it.copy(
                balloons = it.balloons.filterNot { b -> b.id == hit.id },
                particles = particles,
                gameScore = it.gameScore + 1
            )
        }
    }

    private fun spawnParticles(list: MutableList<Particle2D>, x: Float, y: Float, color: Color) {
        repeat(16) {
            val a = rng.nextFloat() * (2f * PI.toFloat())
            val spd = 120f + rng.nextFloat() * 280f
            list.add(
                Particle2D(
                    x = x,
                    y = y,
                    vx = cos(a) * spd,
                    vy = sin(a) * spd,
                    life = 0.6f,
                    maxLife = 0.6f,
                    color = color
                )
            )
        }
    }

    // ---------- Actions ----------
    fun setWorld(mode: WorldMode) {
        _state.update { it.copy(world = mode) }
    }

    fun toggleWorld() {
        setWorld(if (_state.value.world == WorldMode.ROOM) WorldMode.SPACE else WorldMode.ROOM)
    }

    fun toggleMenu(open: Boolean? = null) {
        _state.update { it.copy(menuOpen = open ?: !it.menuOpen) }
    }

    fun showRingManually() {
        _state.update {
            it.copy(
                ringVisible = !it.ringVisible,
                ringX = viewportW * 0.5f,
                ringY = viewportH * 0.48f,
                menuOpen = false
            )
        }
        ringKeepSec = 6f
    }

    fun hideRing() {
        _state.update { it.copy(ringVisible = false, hoveredRingIndex = null) }
    }

    fun runRingApp(item: com.example.model.AppRingItem) {
        hideRing()
        SoundHelper.playClickSound()
        when (item.id) {
            "ytHere" -> bringToFront(PanelId.VID)
            "webHere" -> {
                if (_state.value.webHistory.isEmpty()) openWebUrl("https://en.m.wikipedia.org/wiki/Main_Page")
                bringToFront(PanelId.WEB)
            }
            "spotify" -> {
                bringToFront(PanelId.SP)
                showToast("Use Touch mode inside Spotify if playback needs a tap")
            }
            "maps" -> openWebUrl("https://maps.google.com/maps?q=Coimbatore&output=embed")
            "kb" -> bringToFront(PanelId.KB, yOff = -0.1f)
            "draw" -> startDrawMode()
            "game" -> startPopGame()
            "obj" -> add3DObject()
            "worldT" -> toggleWorld()
            "wxHere" -> bringToFront(PanelId.WX)
            "stHere" -> bringToFront(PanelId.STOCKS)
            "psHere" -> {
                bringToFront(PanelId.PS)
                showToast("Open cast.html on your Mac, then Menu → PS5 cast")
            }
            "snap" -> requestSnapshot()
            "menu" -> toggleMenu(true)
        }
    }

    private fun requestSnapshot() {
        // Triggered from UI screen which has access to camera PreviewView bitmap
        _state.update { it.copy(layoutSavedNotice = it.layoutSavedNotice + 1) }
    }

    fun setSnapshotBitmap(bitmap: Bitmap?) {
        _state.update { it.copy(snapshotBitmap = bitmap, ringVisible = false, menuOpen = false) }
    }

    fun startDrawMode() {
        endPopGameIfRunning()
        _state.update { it.copy(mode = InteractionMode.DRAW, menuOpen = false, flatPanelId = null) }
        showToast("Draw with your finger or pinch in the air!")
    }

    fun startPopGame() {
        gameForward = Camera3D.flatForward(_state.value.camQuat)
        gameSpawnTimer = 0f
        _state.update {
            it.copy(
                mode = InteractionMode.GAME,
                gameActive = true,
                gameScore = 0,
                gameTimeLeft = 60f,
                balloons = emptyList(),
                menuOpen = false,
                flatPanelId = null
            )
        }
        showToast("Pop balloons with your fingertip or tracked hand!")
    }

    fun exitMode() {
        endPopGameIfRunning()
        _state.update { it.copy(mode = InteractionMode.UI) }
    }

    private fun endPopGameIfRunning() {
        val st = _state.value
        if (st.gameActive) {
            var best = st.bestScore
            if (st.gameScore > best) {
                best = st.gameScore
                storage.bestScore = best
            }
            showToast("Game over! ${st.gameScore} popped · Best $best")
            _state.update { it.copy(gameActive = false, balloons = emptyList(), bestScore = best) }
        }
    }

    fun setPenColor(hex: String, color: Color) {
        _state.update { it.copy(penColorHex = hex, penColor = color) }
    }

    fun togglePenLineMode() {
        _state.update { it.copy(penLineMode = !it.penLineMode) }
        showToast(if (_state.value.penLineMode) "Line mode: drag from start to end" else "Free drawing")
    }

    fun undoStroke() {
        _state.update { st ->
            if (st.strokes.isEmpty()) st else st.copy(strokes = st.strokes.dropLast(1))
        }
    }

    fun clearDrawings() {
        _state.update { it.copy(strokes = emptyList()) }
        showToast("Drawings cleared")
    }

    fun toggleKeepDraw() {
        val next = !_state.value.keepDraw
        storage.keepDraw = next
        _state.update { it.copy(keepDraw = next) }
        showToast("Keep drawings: ${if (next) "On" else "Off"}")
    }

    fun add3DObject() {
        val kinds = ObjKind.entries
        val kind = kinds[nextObjKindIdx++ % kinds.size]
        val n = _state.value.objects.size
        val dir = Camera3D.forward(_state.value.camQuat)
            .rotateAxisAngle(Vec3.UP, ((n % 3) - 1) * 0.16f)
            .normalized()
        val obj = Object3D(
            id = nextObjId++,
            kind = kind,
            position = dir * 880f,
            scale = 0.78f,
            rotX = 0.25f,
            rotY = 0f,
            spin = true
        )
        _state.update { it.copy(objects = it.objects + obj, menuOpen = false) }
        showToast("${kind.label} added · Drag to spin it")
    }

    fun clear3DObjects() {
        _state.update { it.copy(objects = emptyList()) }
        showToast("3D objects removed")
    }

    fun bringToFront(id: PanelId, yOff: Float = 0f) {
        val dir = (Camera3D.forward(_state.value.camQuat) + Vec3(0f, yOff, 0f)).normalized()
        _state.update { st ->
            val cur = st.panels[id] ?: PanelState(id, dir * id.defaultDist)
            st.copy(
                panels = st.panels + (id to cur.copy(visible = true, position = dir * cur.dist)),
                menuOpen = false
            )
        }
    }

    fun hidePanel(id: PanelId) {
        _state.update { st ->
            val cur = st.panels[id] ?: return@update st
            st.copy(
                panels = st.panels + (id to cur.copy(visible = false)),
                flatPanelId = if (st.flatPanelId == id) null else st.flatPanelId
            )
        }
    }

    fun togglePanelVisible(id: PanelId) {
        val cur = _state.value.panels[id] ?: return
        if (cur.visible) hidePanel(id) else bringToFront(id)
    }

    fun toggleFocusPanel(id: PanelId) {
        val cur = _state.value.panels[id] ?: return
        if (cur.isFocused && cur.prevPosition != null && cur.prevDist != null) {
            _state.update { st ->
                st.copy(
                    panels = st.panels + (
                        id to cur.copy(
                            position = cur.prevPosition,
                            dist = cur.prevDist,
                            prevPosition = null,
                            prevDist = null,
                            isFocused = false
                        )
                    )
                )
            }
            showToast("Sent back")
        } else {
            val newDist = minOf(cur.dist, 1020f)
            val dir = Camera3D.forward(_state.value.camQuat)
            _state.update { st ->
                st.copy(
                    panels = st.panels + (
                        id to cur.copy(
                            visible = true,
                            prevPosition = cur.position,
                            prevDist = cur.dist,
                            dist = newDist,
                            position = dir * newDist,
                            isFocused = true
                        )
                    )
                )
            }
            showToast("In front · Double-tap again to send back")
        }
    }

    fun resizePanel(id: PanelId, factor: Float) {
        _state.update { st ->
            val cur = st.panels[id] ?: return@update st
            val nextDist = (cur.dist * factor).coerceIn(500f, 2800f)
            st.copy(
                panels = st.panels + (id to cur.copy(dist = nextDist, position = cur.position.normalized() * nextDist))
            )
        }
    }

    fun setFlatMode(panelId: PanelId?) {
        _state.update { st ->
            val updated = if (panelId != null) {
                val cur = st.panels[panelId]
                if (cur != null) st.panels + (panelId to cur.copy(visible = true)) else st.panels
            } else st.panels
            st.copy(flatPanelId = panelId, panels = updated, menuOpen = false, ringVisible = false)
        }
    }

    fun recenterAll() {
        orientationTracker.recenter()
        val q = orientationTracker.getCombinedQuaternion()
        val fresh = createDefaultPanels(q)
        _state.update { st ->
            val merged = fresh.mapValues { (id, f) ->
                val cur = st.panels[id]
                if (cur != null) f.copy(visible = cur.visible) else f
            }
            val fDir = Camera3D.flatForward(q)
            val objs = st.objects.mapIndexed { idx, o ->
                val yaw = (idx - (st.objects.size - 1) * 0.5f) * 0.35f
                o.copy(position = fDir.rotateAxisAngle(Vec3.UP, yaw) * 900f)
            }
            st.copy(panels = merged, objects = objs, menuOpen = false)
        }
        showToast("Brought everything in front of you")
    }

    fun resetLayout() {
        storage.clearLayout()
        orientationTracker.recenter()
        val q = orientationTracker.getCombinedQuaternion()
        _state.update {
            it.copy(
                panels = createDefaultPanels(q),
                objects = emptyList(),
                world = if (it.cameraPermissionGranted) WorldMode.ROOM else WorldMode.SPACE,
                menuOpen = false
            )
        }
        showToast("Layout reset")
    }

    fun toggleSkeleton() {
        _state.update { it.copy(showSkeleton = !it.showSkeleton) }
    }

    fun toggleSwapLR() {
        val next = !_state.value.swapLR
        storage.swapLR = next
        handTracker.swapLR = next
        _state.update { it.copy(swapLR = next) }
        showToast("Swapped left / right hand labels")
    }

    fun toggleGameMode() {
        val next = !_state.value.handsPaused
        handTracker.isPaused = next
        _state.update { it.copy(handsPaused = next) }
        showToast(if (next) "Hand tracking paused for low lag" else "Hand tracking back on")
    }

    fun soundTest() {
        SoundHelper.playTestBeep()
        showToast("Heard a beep? Volume is good!")
    }

    // ---------- YouTube ----------
    fun loadYouTube(rawInput: String) {
        val id = SoundHelper.parseYouTubeId(rawInput)
        if (id == null) {
            showToast("That does not look like a YouTube link")
            return
        }
        _state.update {
            it.copy(
                youtubeId = id,
                youtubePlaying = false,
                youtubeMuted = true,
                menuOpen = false
            )
        }
        bringToFront(PanelId.VID)
        showToast("Loaded YouTube video · Tap play or Touch mode")
    }

    fun sendYouTubeCommand(cmd: String) {
        _state.update {
            val nextMuted = when (cmd) {
                "mute" -> true
                "unMute" -> false
                else -> it.youtubeMuted
            }
            val nextPlaying = when (cmd) {
                "playVideo" -> true
                "pauseVideo" -> false
                else -> it.youtubePlaying
            }
            it.copy(
                youtubeCommand = cmd,
                youtubeCommandSeq = it.youtubeCommandSeq + 1,
                youtubeMuted = nextMuted,
                youtubePlaying = nextPlaying
            )
        }
    }

    // ---------- Browser ----------
    fun openWebUrl(raw: String, pushHistory: Boolean = true) {
        val url = SoundHelper.normalizeWebUrl(raw)
        _state.update {
            val hist = if (pushHistory) it.webHistory + url else it.webHistory
            it.copy(webUrl = url, webHistory = hist, menuOpen = false)
        }
        bringToFront(PanelId.WEB)
    }

    fun webBack() {
        val hist = _state.value.webHistory
        if (hist.size > 1) {
            val prev = hist.dropLast(1)
            _state.update { it.copy(webUrl = prev.last(), webHistory = prev) }
        } else {
            showToast("Nothing to go back to")
        }
    }

    fun webReload() {
        _state.update { it.copy(webReloadSeq = it.webReloadSeq + 1) }
    }

    // ---------- Spotify ----------
    fun selectSpotifyPlaylist(id: String) {
        _state.update { it.copy(spotifyPlaylistId = id) }
        bringToFront(PanelId.SP)
    }

    fun sendSpotifyCommand(cmd: String) {
        _state.update {
            val playing = if (cmd == "toggle") !it.spotifyPlaying else it.spotifyPlaying
            it.copy(
                spotifyCommand = cmd,
                spotifyCommandSeq = it.spotifyCommandSeq + 1,
                spotifyPlaying = playing
            )
        }
    }

    // ---------- Stocks ----------
    fun showStockChart(symbol: String, name: String) {
        _state.update { it.copy(stockSymbol = symbol, stockTitle = name, stockOverviewMode = false) }
        bringToFront(PanelId.STOCKS)
    }

    fun showStockOverview() {
        _state.update { it.copy(stockOverviewMode = true, stockTitle = "Markets") }
        bringToFront(PanelId.STOCKS)
    }

    // ---------- PS5 Cast ----------
    fun connectPs5Cast(code: String) {
        val clean = code.trim()
        if (!Regex("""^\d{4}$""").matches(clean)) {
            showToast("Type the 4-digit code shown on your Mac")
            return
        }
        _state.update {
            it.copy(
                ps5Code = clean,
                ps5ConnectSeq = it.ps5ConnectSeq + 1,
                ps5Status = "Connecting to $clean…",
                menuOpen = false
            )
        }
        bringToFront(PanelId.PS)
    }

    fun updatePs5Status(status: String) {
        _state.update { it.copy(ps5Status = status) }
    }

    fun enablePs5Sound() {
        _state.update { it.copy(ps5SoundEnabled = true, ps5SoundSeq = it.ps5SoundSeq + 1) }
        showToast("PS5 audio enabled")
    }

    // ---------- Spatial Keyboard ----------
    fun keyboardAppend(ch: String) {
        _state.update { it.copy(keyboardText = it.keyboardText + ch) }
    }

    fun keyboardBackspace() {
        _state.update { it.copy(keyboardText = it.keyboardText.dropLast(1)) }
    }

    fun keyboardClear() {
        _state.update { it.copy(keyboardText = "") }
    }

    fun keyboardSearchGo() {
        val t = _state.value.keyboardText.trim()
        if (t.isEmpty()) showToast("Type something first") else openWebUrl(t)
    }

    fun keyboardPlayYT() {
        val t = _state.value.keyboardText.trim()
        if (SoundHelper.parseYouTubeId(t) == null) showToast("Type or paste a YouTube link first")
        else loadYouTube(t)
    }

    fun keyboardStockChart() {
        val t = _state.value.keyboardText.trim().uppercase().replace(" ", "")
        if (t.isEmpty()) showToast("Type a stock symbol like AAPL or BTCUSD")
        else showStockChart(t, t)
    }

    fun showToast(msg: String) {
        toastHideTime = SystemClock.uptimeMillis() + 2600L
        _state.update { it.copy(toastMessage = msg) }
    }

    fun persistLayout() {
        val st = _state.value
        if (!st.started) return
        storage.saveLayout(
            world = st.world,
            youtubeId = st.youtubeId,
            webUrl = st.webUrl,
            stockSymbol = st.stockSymbol,
            stockName = st.stockTitle,
            stockOverviewMode = st.stockOverviewMode,
            panels = st.panels,
            objects = st.objects,
            strokes = st.strokes
        )
    }

    private fun createDefaultPanels(q: Quat): Map<PanelId, PanelState> {
        val f = Camera3D.flatForward(q)
        return mapOf(
            PanelId.VID to PanelState(PanelId.VID, f * PanelId.VID.defaultDist, PanelId.VID.defaultDist, visible = true),
            PanelId.INFO to PanelState(PanelId.INFO, f.rotateAxisAngle(Vec3.UP, -1.05f) * PanelId.INFO.defaultDist, PanelId.INFO.defaultDist, visible = true),
            PanelId.WEB to PanelState(PanelId.WEB, f.rotateAxisAngle(Vec3.UP, -0.58f) * PanelId.WEB.defaultDist, PanelId.WEB.defaultDist, visible = false),
            PanelId.KB to PanelState(PanelId.KB, (f + Vec3(0f, -0.18f, 0f)).normalized() * PanelId.KB.defaultDist, PanelId.KB.defaultDist, visible = false),
            PanelId.SP to PanelState(PanelId.SP, f.rotateAxisAngle(Vec3.UP, -0.35f) * PanelId.SP.defaultDist, PanelId.SP.defaultDist, visible = false),
            PanelId.PS to PanelState(PanelId.PS, f * PanelId.PS.defaultDist, PanelId.PS.defaultDist, visible = false),
            PanelId.STOCKS to PanelState(PanelId.STOCKS, f.rotateAxisAngle(Vec3.UP, 0.35f) * PanelId.STOCKS.defaultDist, PanelId.STOCKS.defaultDist, visible = false),
            PanelId.CLOCK to PanelState(PanelId.CLOCK, (f.rotateAxisAngle(Vec3.UP, 0.62f) + Vec3(0f, 0.24f, 0f)).normalized() * PanelId.CLOCK.defaultDist, PanelId.CLOCK.defaultDist, visible = true),
            PanelId.WX to PanelState(PanelId.WX, (f.rotateAxisAngle(Vec3.UP, 0.62f) + Vec3(0f, -0.20f, 0f)).normalized() * PanelId.WX.defaultDist, PanelId.WX.defaultDist, visible = true)
        )
    }

    override fun onCleared() {
        persistLayout()
        orientationTracker.stop()
        handTracker.close()
        super.onCleared()
    }
}
