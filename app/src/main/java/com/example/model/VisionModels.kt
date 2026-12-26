package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.engine.Vec3
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.InstagramPink
import com.example.ui.theme.MapsGreen
import com.example.ui.theme.NeonLime
import com.example.ui.theme.NetflixRed
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.PsBlue
import com.example.ui.theme.SnapshotOrange
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceBlue
import com.example.ui.theme.SpaceViolet
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.YouTubeRed

enum class WorldMode { ROOM, SPACE }

enum class InteractionMode { UI, DRAW, GAME }

enum class PanelId(val title: String, val defaultDist: Float, val baseWidthDp: Float, val baseHeightDp: Float) {
    VID("YouTube", 1450f, 340f, 270f),
    INFO("Hand controls", 1320f, 255f, 250f),
    WEB("Browser", 1220f, 330f, 360f),
    KB("Keyboard", 1200f, 350f, 270f),
    SP("Spotify", 1260f, 325f, 340f),
    PS("PS5 Cast", 1420f, 350f, 290f),
    STOCKS("Markets", 1260f, 340f, 370f),
    CLOCK("Clock", 1320f, 215f, 118f),
    WX("Weather", 1320f, 255f, 225f)
}

data class PanelState(
    val id: PanelId,
    val position: Vec3,
    val dist: Float = id.defaultDist,
    val visible: Boolean = true,
    val prevPosition: Vec3? = null,
    val prevDist: Float? = null,
    val isFocused: Boolean = false
)

enum class ObjKind(val label: String) {
    PLANET("Planet"),
    ROCKET("Rocket"),
    KNOT("Knot"),
    CRYSTAL("Crystal"),
    DONUT("Donut")
}

data class Object3D(
    val id: Int,
    val kind: ObjKind,
    val position: Vec3,
    val scale: Float = 0.75f,
    val rotX: Float = 0.3f,
    val rotY: Float = 0f,
    val spin: Boolean = true
)

data class DrawStroke(
    val id: Int,
    val color: Color,
    val colorHex: String,
    val panelId: PanelId? = null,
    val isLine: Boolean = false,
    val points: List<Vec3>
)

data class Balloon3D(
    val id: Int,
    val position: Vec3,
    val vy: Float,
    val life: Float,
    val color: Color,
    val phase: Float
)

data class Particle2D(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val maxLife: Float,
    val color: Color
)

data class HourlyForecast(
    val hourLabel: String,
    val icon: String,
    val tempC: Int
)

data class WeatherData(
    val tempC: Int? = null,
    val condition: String = "Getting weather…",
    val icon: String = "⛅",
    val highC: Int? = null,
    val lowC: Int? = null,
    val locationName: String = "",
    val humidity: Int? = null,
    val windKmh: Int? = null,
    val hourly: List<HourlyForecast> = emptyList(),
    val unavailable: Boolean = false
)

data class TrackedHand(
    val points: List<Pair<Float, Float>>, // 21 screen-space landmarks
    val side: String // "L", "R", or "?"
)

data class PresetItem(val name: String, val value: String)

data class AppRingItem(
    val id: String,
    val label: String,
    val badgeColor: Color,
    val iconName: String,
    val externalUrl: String? = null
)

object VisionPresets {
    const val DEFAULT_YOUTUBE_ID = "aqz-KE-bpKQ"

    val DRAW_COLORS = listOf(
        "#5EE0FF" to CyanPrism,
        "#FF4F9A" to PlasmaMagenta,
        "#FFD23F" to SolarAmber,
        "#7DFF6A" to NeonLime
    )

    val SPOTIFY_PLAYLISTS = listOf(
        PresetItem("Top Hits", "37i9dQZF1DXcBWIGoYBM5M"),
        PresetItem("Top 50 India", "37i9dQZEVXbLZ52XmnySJg"),
        PresetItem("Top 50 Global", "37i9dQZEVXbMDoHDwVN2tF"),
        PresetItem("Lofi beats", "37i9dQZF1DWWQRwui0ExPn")
    )

    val WEB_BOOKMARKS = listOf(
        PresetItem("Wikipedia", "https://en.m.wikipedia.org/wiki/Virtual_reality"),
        PresetItem("Maps", "https://maps.google.com/maps?q=Coimbatore&output=embed"),
        PresetItem("OpenStreetMap", "https://www.openstreetmap.org/export/embed.html?bbox=76.90,10.98,77.02,11.06&layer=mapnik"),
        PresetItem("Hacker News", "https://news.ycombinator.com/"),
        PresetItem("Example", "https://example.com/")
    )

    val STOCK_SYMBOLS = listOf(
        PresetItem("Apple", "NASDAQ:AAPL"),
        PresetItem("Nvidia", "NASDAQ:NVDA"),
        PresetItem("Tesla", "NASDAQ:TSLA"),
        PresetItem("Bitcoin", "BITSTAMP:BTCUSD"),
        PresetItem("Ethereum", "BITSTAMP:ETHUSD"),
        PresetItem("USD/INR", "FX_IDC:USDINR"),
        PresetItem("Gold", "TVC:GOLD"),
        PresetItem("Crude oil", "TVC:USOIL")
    )

    val INDIAN_STOCKS = listOf(
        PresetItem("NIFTY 50", "NSE:NIFTY"),
        PresetItem("Bank Nifty", "NSE:BANKNIFTY"),
        PresetItem("Reliance", "NSE:RELIANCE"),
        PresetItem("TCS", "NSE:TCS"),
        PresetItem("HDFC Bank", "NSE:HDFCBANK")
    )

    val RING_APPS = listOf(
        AppRingItem("ytHere", "YouTube", YouTubeRed, "play"),
        AppRingItem("webHere", "Browser", SpaceBlue, "globe"),
        AppRingItem("spotify", "Spotify", SpotifyGreen, "music"),
        AppRingItem("maps", "Maps", MapsGreen, "pin"),
        AppRingItem("kb", "Keyboard", Color(0xFF6C7385), "keyboard"),
        AppRingItem("draw", "Draw", PlasmaMagenta, "draw"),
        AppRingItem("game", "Pop game", Color(0xFFFFB020), "balloon"),
        AppRingItem("obj", "3D", Color(0xFF14B8D6), "cube"),
        AppRingItem("worldT", "Space", SpaceViolet, "sparkles"),
        AppRingItem("wxHere", "Weather", Color(0xFFF5A623), "sun"),
        AppRingItem("ext", "Instagram", InstagramPink, "camera", "https://instagram.com"),
        AppRingItem("ext", "X", Color(0xFF232732), "x", "https://x.com"),
        AppRingItem("stHere", "Stocks", Color(0xFF0F9D58), "chart"),
        AppRingItem("ext", "Netflix", NetflixRed, "netflix", "https://www.netflix.com"),
        AppRingItem("snap", "Snapshot", SnapshotOrange, "snapshot"),
        AppRingItem("psHere", "PS5", PsBlue, "gamepad"),
        AppRingItem("menu", "Settings", Color(0xFF555B6E), "settings")
    )
}
