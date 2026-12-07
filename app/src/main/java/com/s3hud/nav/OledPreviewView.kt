package com.s3hud.nav

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class OledPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var nav = NavPacket()
    private var cfg = HudConfig()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun render(navPacket: NavPacket, hudConfig: HudConfig) {
        nav = navPacket
        cfg = hudConfig
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val scale = minOf(w / 128f, h / 64f)
        canvas.save()
        canvas.translate((w - 128f * scale) / 2f, (h - 64f * scale) / 2f)
        canvas.scale(scale, scale)
        if (cfg.flip180) canvas.rotate(180f, 64f, 32f)

        val alphaFactor = (110 + (cfg.brightness / 255f * 145f)).toInt().coerceIn(80, 255)
        val oledBlue = Color.argb(alphaFactor, 56, 182, 255)
        val oledDark = Color.rgb(4, 11, 20)
        bgPaint.color = if (cfg.invertColor) oledBlue else oledDark
        val fgColor = if (cfg.invertColor) oledDark else oledBlue

        canvas.drawRoundRect(RectF(0f, 0f, 128f, 64f), 3f, 3f, bgPaint)
        fgPaint.color = fgColor; fgPaint.style = Paint.Style.FILL
        strokePaint.color = fgColor; strokePaint.style = Paint.Style.STROKE; strokePaint.strokeWidth = 1.2f
        textPaint.color = fgColor; textPaint.typeface = Typeface.MONOSPACE; textPaint.isFakeBoldText = true

        if (!nav.active) drawIdleScreen(canvas) else when (cfg.layoutMode) {
            1 -> drawSpeedFocusLayout(canvas)
            2 -> drawMinimalNavLayout(canvas)
            else -> drawApprovedClassicLayout(canvas)
        }
        canvas.restore()
    }

    private fun drawApprovedClassicLayout(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 25f, 14f, 22f)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 7.5f
        canvas.drawText(nav.distance.ifEmpty { "380 m" }, 25f, 36f, textPaint)
        textPaint.textSize = 7.2f
        canvas.drawText(nav.actionText.take(10), 25f, 47f, textPaint)

        if (cfg.showDivider) { strokePaint.strokeWidth = 0.6f; canvas.drawLine(52f, 3f, 52f, 49f, strokePaint) }

        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 8.2f
        canvas.drawText(nav.timeStr, if (cfg.showBtIcon) 114f else 124f, 11f, textPaint)
        if (cfg.showBtIcon) drawBluetoothIcon(canvas, 118f, 4f, nav.bleConnected)

        textPaint.textSize = 24f
        canvas.drawText("${nav.speedKmh}", 98f, 39f, textPaint)

        if (cfg.showGpsIcon) {
            drawGpsPinIcon(canvas, 108f, 18f)
            textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 5.2f
            canvas.drawText("GPS", 112f, 29f, textPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.2f
        canvas.drawText("km/h", 101f, 39f, textPaint)

        if (cfg.showProgressBar) {
            strokePaint.strokeWidth = 0.7f
            canvas.drawRect(3f, 50.5f, 125f, 52.5f, strokePaint)
            canvas.drawRect(3f, 50.5f, 82f, 52.5f, fgPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.8f
        canvas.drawText(nav.street.take(22), 3f, 61f, textPaint)
    }

    private fun drawSpeedFocusLayout(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 18f, 18f, 20f)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 7.5f
        canvas.drawText(nav.distance, 18f, 40f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 31f
        canvas.drawText("${nav.speedKmh}", 104f, 38f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7f
        canvas.drawText("km/h", 106f, 38f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 7.5f
        canvas.drawText(nav.timeStr, 114f, 10f, textPaint)
        if (cfg.showBtIcon) drawBluetoothIcon(canvas, 118f, 3f, nav.bleConnected)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.8f
        canvas.drawText(nav.street.take(22), 3f, 60f, textPaint)
    }

    private fun drawMinimalNavLayout(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 22f, 24f, 28f)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 13f
        canvas.drawText(nav.distance, 46f, 20f, textPaint)
        textPaint.textSize = 8f
        canvas.drawText(nav.actionText, 46f, 32f, textPaint)
        canvas.drawText(nav.street.take(15), 46f, 43f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 7.5f
        canvas.drawText("${nav.speedKmh} km/h  ${nav.timeStr}", 124f, 60f, textPaint)
    }

    private fun drawIdleScreen(canvas: Canvas) {
        if (cfg.showBtIcon) drawBluetoothIcon(canvas, 118f, 4f, nav.bleConnected)
        if (cfg.showGpsIcon) drawGpsPinIcon(canvas, 6f, 4f)
        textPaint.textAlign = Paint.Align.CENTER
        if (cfg.idleMode == 0) {
            textPaint.textSize = 22f; canvas.drawText(nav.timeStr, 64f, 32f, textPaint)
            textPaint.textSize = 11f; canvas.drawText("${nav.speedKmh} km/h", 64f, 52f, textPaint)
        } else {
            textPaint.textSize = 26f; canvas.drawText(nav.timeStr, 64f, 41f, textPaint)
        }
    }

    private fun drawManeuverArrow(canvas: Canvas, m: Maneuver, cx: Float, cy: Float, size: Float) {
        val r = size / 2f; val p = Path(); val thick = cfg.arrowStyle != 1
        when (m) {
            Maneuver.RIGHT, Maneuver.SLIGHT_RIGHT, Maneuver.SHARP_RIGHT -> {
                p.moveTo(cx - r * 0.45f, cy + r * 0.9f); p.lineTo(cx - r * 0.45f, cy - r * 0.1f)
                p.quadTo(cx - r * 0.45f, cy - r * 0.45f, cx - r * 0.1f, cy - r * 0.45f)
                p.lineTo(cx + r * 0.35f, cy - r * 0.45f); p.lineTo(cx + r * 0.35f, cy - r * 0.8f)
                p.lineTo(cx + r * 0.9f, cy - r * 0.3f); p.lineTo(cx + r * 0.35f, cy + r * 0.2f)
                p.lineTo(cx + r * 0.35f, cy - r * 0.15f); p.lineTo(cx - r * 0.05f, cy - r * 0.15f)
                p.lineTo(cx - r * 0.05f, cy + r * 0.9f); p.close()
            }
            Maneuver.LEFT, Maneuver.SLIGHT_LEFT, Maneuver.SHARP_LEFT -> {
                p.moveTo(cx + r * 0.45f, cy + r * 0.9f); p.lineTo(cx + r * 0.45f, cy - r * 0.1f)
                p.quadTo(cx + r * 0.45f, cy - r * 0.45f, cx + r * 0.1f, cy - r * 0.45f)
                p.lineTo(cx - r * 0.35f, cy - r * 0.45f); p.lineTo(cx - r * 0.35f, cy - r * 0.8f)
                p.lineTo(cx - r * 0.9f, cy - r * 0.3f); p.lineTo(cx - r * 0.35f, cy + r * 0.2f)
                p.lineTo(cx - r * 0.35f, cy - r * 0.15f); p.lineTo(cx + r * 0.05f, cy - r * 0.15f)
                p.lineTo(cx + r * 0.05f, cy + r * 0.9f); p.close()
            }
            Maneuver.UTURN_LEFT, Maneuver.UTURN_RIGHT -> {
                p.moveTo(cx + r * 0.45f, cy + r * 0.9f); p.lineTo(cx + r * 0.45f, cy - r * 0.35f)
                p.quadTo(cx, cy - r * 0.95f, cx - r * 0.45f, cy - r * 0.35f)
                p.lineTo(cx - r * 0.45f, cy + r * 0.25f); p.lineTo(cx - r * 0.8f, cy + r * 0.25f)
                p.lineTo(cx - r * 0.3f, cy + r * 0.75f); p.lineTo(cx + r * 0.15f, cy + r * 0.25f)
                p.lineTo(cx - r * 0.15f, cy + r * 0.25f); p.lineTo(cx - r * 0.15f, cy - r * 0.25f)
                p.quadTo(cx, cy - r * 0.55f, cx + r * 0.15f, cy - r * 0.25f)
                p.lineTo(cx + r * 0.15f, cy + r * 0.9f); p.close()
            }
            Maneuver.ROUNDABOUT -> {
                strokePaint.strokeWidth = 2.2f; canvas.drawCircle(cx, cy, r * 0.55f, strokePaint)
                p.moveTo(cx, cy - r * 0.95f); p.lineTo(cx - r * 0.35f, cy - r * 0.55f); p.lineTo(cx + r * 0.35f, cy - r * 0.55f); p.close()
            }
            else -> {
                p.moveTo(cx - r * 0.2f, cy + r * 0.9f); p.lineTo(cx - r * 0.2f, cy - r * 0.25f)
                p.lineTo(cx - r * 0.6f, cy - r * 0.25f); p.lineTo(cx, cy - r * 0.9f)
                p.lineTo(cx + r * 0.6f, cy - r * 0.25f); p.lineTo(cx + r * 0.2f, cy - r * 0.25f)
                p.lineTo(cx + r * 0.2f, cy + r * 0.9f); p.close()
            }
        }
        if (thick) canvas.drawPath(p, fgPaint) else { strokePaint.strokeWidth = 1.2f; canvas.drawPath(p, strokePaint) }
    }

    private fun drawBluetoothIcon(canvas: Canvas, x: Float, y: Float, connected: Boolean) {
        strokePaint.strokeWidth = 0.8f
        canvas.drawLine(x + 2.5f, y, x + 2.5f, y + 7f, strokePaint)
        canvas.drawLine(x + 2.5f, y, x + 5f, y + 2f, strokePaint)
        canvas.drawLine(x + 5f, y + 2f, x, y + 5f, strokePaint)
        canvas.drawLine(x, y + 2f, x + 5f, y + 5f, strokePaint)
        canvas.drawLine(x + 5f, y + 5f, x + 2.5f, y + 7f, strokePaint)
        if (connected) canvas.drawCircle(x + 6.5f, y + 3.5f, 0.9f, fgPaint)
    }

    private fun drawGpsPinIcon(canvas: Canvas, x: Float, y: Float) {
        strokePaint.strokeWidth = 0.9f
        canvas.drawCircle(x + 3.5f, y + 2.5f, 2.2f, strokePaint)
        canvas.drawLine(x + 1.8f, y + 4.2f, x + 3.5f, y + 7f, strokePaint)
        canvas.drawLine(x + 5.2f, y + 4.2f, x + 3.5f, y + 7f, strokePaint)
    }
}
