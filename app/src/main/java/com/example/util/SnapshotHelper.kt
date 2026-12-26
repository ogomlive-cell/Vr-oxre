package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.engine.Camera3D
import com.example.engine.Quat
import com.example.engine.Vec3
import com.example.engine.localToWorldOnPanel
import com.example.model.DrawStroke
import com.example.model.Object3D
import com.example.model.PanelId
import com.example.model.PanelState
import com.example.model.TrackedHand
import com.example.model.WeatherData
import com.example.model.WorldMode
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SnapshotHelper {
    private val HAND_BONES = listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 4,
        0 to 5, 5 to 6, 6 to 7, 7 to 8,
        5 to 9, 9 to 10, 10 to 11, 11 to 12,
        9 to 13, 13 to 14, 14 to 15, 15 to 16,
        13 to 17, 17 to 18, 18 to 19, 19 to 20, 0 to 17
    )

    fun createCompositeSnapshot(
        baseCameraBitmap: Bitmap?,
        width: Int,
        height: Int,
        density: Float,
        world: WorldMode,
        camQuat: Quat,
        panels: Map<PanelId, PanelState>,
        objects: List<Object3D>,
        strokes: List<DrawStroke>,
        hands: List<TrackedHand>,
        weather: WeatherData
    ): Bitmap {
        val w = width.coerceAtLeast(320)
        val h = height.coerceAtLeast(480)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Base background (camera frame or deep space backdrop)
        if (world == WorldMode.ROOM && baseCameraBitmap != null) {
            val scale = maxOf(w.toFloat() / baseCameraBitmap.width, h.toFloat() / baseCameraBitmap.height)
            val bw = baseCameraBitmap.width * scale
            val bh = baseCameraBitmap.height * scale
            val dst = RectF((w - bw) * 0.5f, (h - bh) * 0.5f, (w + bw) * 0.5f, (h + bh) * 0.5f)
            canvas.drawBitmap(baseCameraBitmap, null, dst, null)
        } else {
            canvas.drawColor(Color.rgb(5, 8, 18))
            val glow = Paint(Paint.ANTI_ALIAS_FLAG)
            glow.color = Color.argb(60, 94, 224, 255)
            canvas.drawCircle(w * 0.72f, h * 0.25f, w * 0.65f, glow)
            glow.color = Color.argb(48, 190, 110, 255)
            canvas.drawCircle(w * 0.2f, h * 0.65f, w * 0.55f, glow)
        }

        // Draw floating glass panel representations
        val panelFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(205, 16, 21, 32) }
        val panelBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        for ((id, st) in panels) {
            if (!st.visible) continue
            val p = Camera3D.project(st.position, camQuat, w.toFloat(), h.toFloat()) ?: continue
            val halfW = (id.baseWidthDp * density * 0.5f) * (p.scale * 1.15f).coerceIn(0.35f, 1.3f)
            val halfH = (id.baseHeightDp * density * 0.5f) * (p.scale * 1.15f).coerceIn(0.35f, 1.3f)
            val rect = RectF(p.x - halfW, p.y - halfH, p.x + halfW, p.y + halfH)
            canvas.drawRoundRect(rect, 28f, 28f, panelFill)
            canvas.drawRoundRect(rect, 28f, 28f, panelBorder)
            textPaint.textSize = (halfW * 0.22f).coerceIn(20f, 52f)
            val label = when (id) {
                PanelId.CLOCK -> timeText
                PanelId.WX -> if (weather.tempC != null) "${weather.icon} ${weather.tempC}°" else "Weather"
                PanelId.VID -> "▶ YouTube"
                PanelId.WEB -> "Browser"
                PanelId.SP -> "Spotify"
                PanelId.PS -> "PS5 Cast"
                PanelId.STOCKS -> "Markets"
                PanelId.KB -> "Keyboard"
                PanelId.INFO -> "Hand controls"
            }
            canvas.drawText(label, p.x, p.y + textPaint.textSize * 0.32f, textPaint)
        }

        // Draw 3D object markers
        val objPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 94, 224, 255)
        }
        for (o in objects) {
            val p = Camera3D.project(o.position, camQuat, w.toFloat(), h.toFloat()) ?: continue
            val r = (80f * o.scale * p.scale).coerceIn(18f, 95f)
            canvas.drawCircle(p.x, p.y, r, objPaint)
            textPaint.textSize = (r * 0.42f).coerceIn(16f, 34f)
            canvas.drawText(o.kind.label, p.x, p.y + 8f, textPaint)
        }

        // Draw neon air-draw strokes
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (s in strokes) {
            if (s.points.size < 2) continue
            val panelPos = s.panelId?.let { panels[it]?.position }
            val path = android.graphics.Path()
            var moved = false
            for (pt in s.points) {
                val wp = if (s.panelId != null && panelPos != null) localToWorldOnPanel(panelPos, pt) else pt
                val sp = Camera3D.project(wp, camQuat, w.toFloat(), h.toFloat()) ?: continue
                if (!moved) {
                    path.moveTo(sp.x, sp.y)
                    moved = true
                } else {
                    path.lineTo(sp.x, sp.y)
                }
            }
            val baseColor = runCatching { Color.parseColor(s.colorHex) }.getOrDefault(Color.CYAN)
            strokePaint.color = baseColor
            strokePaint.strokeWidth = 10f
            canvas.drawPath(path, strokePaint)
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 3.5f
            canvas.drawPath(path, strokePaint)
        }

        // Draw hands
        val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
        }
        for (hand in hands) {
            if (hand.points.size < 21) continue
            for ((a, b) in HAND_BONES) {
                val pa = hand.points[a]
                val pb = hand.points[b]
                canvas.drawLine(pa.first, pa.second, pb.first, pb.second, bonePaint)
            }
        }

        // Watermark badge
        val badgeRect = RectF(w - 240f, h - 86f, w - 28f, h - 28f)
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 0, 0, 0) }
        canvas.drawRoundRect(badgeRect, 18f, 18f, badgeBg)
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(94, 224, 255)
            textSize = 30f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("SK Vision", badgeRect.centerX(), badgeRect.centerY() + 10f, brandPaint)

        return out
    }

    fun saveToGallery(context: Context, bitmap: Bitmap): Boolean {
        val fileName = "SKVision_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SK Vision")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

    fun shareBitmap(context: Context, bitmap: Bitmap) {
        runCatching {
            val dir = File(context.cacheDir, "snapshots").apply { mkdirs() }
            val file = File(dir, "sk-vision-snapshot.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Captured in SK Vision")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share SK Vision snapshot"))
        }
    }
}
