package com.mindspace.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import org.json.JSONArray
import kotlin.math.cos
import kotlin.math.sin

class ThinkingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateOne(context, manager, it) }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ThinkingWidget::class.java))
            ids.forEach { updateOne(context, manager, it) }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            val prefs = context.getSharedPreferences("mind_v1", Context.MODE_PRIVATE)
            val entries = try { JSONArray(prefs.getString("entries", "[]")) } catch (_: Exception) { JSONArray() }
            val counts = linkedMapOf("Technology" to 0, "Business" to 0, "Human sciences" to 0, "Philosophy" to 0, "Practical skills" to 0, "Cooking" to 0)
            for (i in 0 until entries.length()) {
                val category = entries.optJSONObject(i)?.optString("category") ?: ""
                if (counts.containsKey(category)) counts[category] = counts.getValue(category) + 1
            }
            val bitmap = makeMapBitmap(counts)
            val launch = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "Map")
            }
            val pending = PendingIntent.getActivity(context, 21, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val captureIntent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("open_tab", "Capture") }
            val capturePending = PendingIntent.getActivity(context, 22, captureIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val views = RemoteViews(context.packageName, R.layout.widget_thinking)
            views.setImageViewBitmap(R.id.widget_map, bitmap)
            views.setTextViewText(R.id.widget_count, "${entries.length()} knowledge items · tap to explore")
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            views.setOnClickPendingIntent(R.id.widget_map, pending)
            views.setOnClickPendingIntent(R.id.widget_capture, capturePending)
            manager.updateAppWidget(id, views)
        }

        private fun makeMapBitmap(counts: Map<String, Int>): Bitmap {
            val width = 900; val height = 480
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF0B0B0B.toInt())
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF555555.toInt(); strokeWidth = 3f }
            val node = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEDEDED.toInt() }
            val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt() }
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F4F4.toInt(); textSize = 27f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
            val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFAAAAAA.toInt(); textSize = 20f; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
            val cx = width / 2f; val cy = height / 2f
            val names = counts.keys.toList()
            val points = names.mapIndexed { i, _ ->
                val a = (2.0 * Math.PI * i / names.size) - Math.PI / 2
                android.graphics.PointF((cx + 300 * cos(a)).toFloat(), (cy + 165 * sin(a)).toFloat())
            }
            points.forEach { canvas.drawLine(cx, cy, it.x, it.y, line) }
            val center = RectF(cx - 75, cy - 38, cx + 75, cy + 38)
            canvas.drawRoundRect(center, 22f, 22f, card)
            text.textSize = 34f; text.textAlign = Paint.Align.CENTER
            canvas.drawText("MIND", cx, cy + 12, text)
            names.forEachIndexed { i, name ->
                val point = points[i]
                val r = RectF(point.x - 112, point.y - 37, point.x + 112, point.y + 37)
                canvas.drawRoundRect(r, 18f, 18f, card)
                node.style = Paint.Style.FILL
                canvas.drawCircle(point.x - 92, point.y, 6f, node)
                text.textAlign = Paint.Align.LEFT; text.textSize = 21f
                canvas.drawText(name, point.x - 78, point.y - 2, text)
                small.textAlign = Paint.Align.LEFT
                canvas.drawText("${counts[name] ?: 0} items", point.x - 78, point.y + 23, small)
            }
            return bitmap
        }
    }
}
