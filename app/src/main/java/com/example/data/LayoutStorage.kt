package com.example.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.engine.Vec3
import com.example.model.DrawStroke
import com.example.model.ObjKind
import com.example.model.Object3D
import com.example.model.PanelId
import com.example.model.PanelState
import com.example.model.WorldMode
import org.json.JSONArray
import org.json.JSONObject

data class SavedLayoutData(
    val world: WorldMode,
    val youtubeId: String,
    val webUrl: String,
    val stockSymbol: String,
    val stockName: String,
    val stockOverviewMode: Boolean,
    val panels: Map<PanelId, PanelState>,
    val objects: List<Object3D>,
    val strokes: List<DrawStroke>
)

class LayoutStorage(context: Context) {
    private val prefs = context.getSharedPreferences("sk_vision_prefs", Context.MODE_PRIVATE)

    var bestScore: Int
        get() = prefs.getInt(KEY_BEST_SCORE, 0)
        set(value) { prefs.edit().putInt(KEY_BEST_SCORE, value).apply() }

    var keepDraw: Boolean
        get() = prefs.getBoolean(KEY_KEEP_DRAW, false)
        set(value) { prefs.edit().putBoolean(KEY_KEEP_DRAW, value).apply() }

    var swapLR: Boolean
        get() = prefs.getBoolean(KEY_SWAP_LR, false)
        set(value) { prefs.edit().putBoolean(KEY_SWAP_LR, value).apply() }

    fun saveLayout(
        world: WorldMode,
        youtubeId: String,
        webUrl: String,
        stockSymbol: String,
        stockName: String,
        stockOverviewMode: Boolean,
        panels: Map<PanelId, PanelState>,
        objects: List<Object3D>,
        strokes: List<DrawStroke>
    ) {
        val root = JSONObject().apply {
            put("world", world.name)
            put("yt", youtubeId)
            put("web", webUrl)
            put("stSym", stockSymbol)
            put("stName", stockName)
            put("stOv", stockOverviewMode)

            val pObj = JSONObject()
            for ((id, st) in panels) {
                pObj.put(id.name, JSONObject().apply {
                    put("px", st.position.x.toDouble())
                    put("py", st.position.y.toDouble())
                    put("pz", st.position.z.toDouble())
                    put("d", st.dist.toDouble())
                    put("v", st.visible)
                })
            }
            put("panels", pObj)

            val oArr = JSONArray()
            for (o in objects) {
                oArr.put(JSONObject().apply {
                    put("k", o.kind.name)
                    put("px", o.position.x.toDouble())
                    put("py", o.position.y.toDouble())
                    put("pz", o.position.z.toDouble())
                    put("s", o.scale.toDouble())
                    put("rx", o.rotX.toDouble())
                    put("ry", o.rotY.toDouble())
                })
            }
            put("objs", oArr)

            val sArr = JSONArray()
            if (keepDraw) {
                for (s in strokes.takeLast(80)) {
                    sArr.put(JSONObject().apply {
                        put("c", s.colorHex)
                        put("on", s.panelId?.name ?: "")
                        put("ln", s.isLine)
                        val pts = JSONArray()
                        for (pt in s.points) {
                            pts.put(JSONArray().put(pt.x.toDouble()).put(pt.y.toDouble()).put(pt.z.toDouble()))
                        }
                        put("pts", pts)
                    })
                }
            }
            put("strokes", sArr)
        }
        prefs.edit().putString(KEY_LAYOUT, root.toString()).apply()
    }

    fun loadLayout(): SavedLayoutData? {
        val raw = prefs.getString(KEY_LAYOUT, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val world = if (root.optString("world") == WorldMode.SPACE.name) WorldMode.SPACE else WorldMode.ROOM
            val yt = root.optString("yt").ifBlank { "aqz-KE-bpKQ" }
            val web = root.optString("web", "")
            val stSym = root.optString("stSym", "")
            val stName = root.optString("stName", "Markets")
            val stOv = root.optBoolean("stOv", true)

            val panels = mutableMapOf<PanelId, PanelState>()
            val pObj = root.optJSONObject("panels")
            if (pObj != null) {
                for (id in PanelId.entries) {
                    val item = pObj.optJSONObject(id.name) ?: continue
                    val pos = Vec3(
                        item.optDouble("px", 0.0).toFloat(),
                        item.optDouble("py", 0.0).toFloat(),
                        item.optDouble("pz", -id.defaultDist.toDouble()).toFloat()
                    )
                    val dist = item.optDouble("d", id.defaultDist.toDouble()).toFloat().coerceIn(420f, 3000f)
                    val vis = item.optBoolean("v", id != PanelId.WEB && id != PanelId.KB && id != PanelId.SP && id != PanelId.PS && id != PanelId.STOCKS)
                    panels[id] = PanelState(id = id, position = pos, dist = dist, visible = vis)
                }
            }

            val objects = mutableListOf<Object3D>()
            val oArr = root.optJSONArray("objs")
            if (oArr != null) {
                for (i in 0 until oArr.length()) {
                    val item = oArr.optJSONObject(i) ?: continue
                    val kind = runCatching { ObjKind.valueOf(item.getString("k")) }.getOrNull() ?: continue
                    objects.add(
                        Object3D(
                            id = i + 1,
                            kind = kind,
                            position = Vec3(
                                item.optDouble("px", 0.0).toFloat(),
                                item.optDouble("py", 0.0).toFloat(),
                                item.optDouble("pz", -850.0).toFloat()
                            ),
                            scale = item.optDouble("s", 0.75).toFloat().coerceIn(0.3f, 4f),
                            rotX = item.optDouble("rx", 0.3).toFloat(),
                            rotY = item.optDouble("ry", 0.0).toFloat()
                        )
                    )
                }
            }

            val strokes = mutableListOf<DrawStroke>()
            if (keepDraw) {
                val sArr = root.optJSONArray("strokes")
                if (sArr != null) {
                    for (i in 0 until sArr.length()) {
                        val item = sArr.optJSONObject(i) ?: continue
                        val hex = item.optString("c", "#5EE0FF")
                        val col = parseColorHex(hex)
                        val panelName = item.optString("on", "")
                        val panelId = if (panelName.isNotEmpty()) runCatching { PanelId.valueOf(panelName) }.getOrNull() else null
                        val isLine = item.optBoolean("ln", false)
                        val ptsArr = item.optJSONArray("pts") ?: continue
                        val pts = mutableListOf<Vec3>()
                        for (j in 0 until ptsArr.length()) {
                            val pa = ptsArr.optJSONArray(j) ?: continue
                            pts.add(Vec3(pa.optDouble(0).toFloat(), pa.optDouble(1).toFloat(), pa.optDouble(2).toFloat()))
                        }
                        if (pts.isNotEmpty()) {
                            strokes.add(DrawStroke(i + 1, col, hex, panelId, isLine, pts))
                        }
                    }
                }
            }

            SavedLayoutData(world, yt, web, stSym, stName, stOv, panels, objects, strokes)
        }.getOrNull()
    }

    fun clearLayout() {
        prefs.edit().remove(KEY_LAYOUT).apply()
    }

    private fun parseColorHex(hex: String): Color = runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(Color(0xFF5EE0FF))

    companion object {
        private const val KEY_LAYOUT = "skv-layout-v1"
        private const val KEY_BEST_SCORE = "skv-best"
        private const val KEY_KEEP_DRAW = "skv-keepdraw"
        private const val KEY_SWAP_LR = "skv-swaplr"
    }
}
