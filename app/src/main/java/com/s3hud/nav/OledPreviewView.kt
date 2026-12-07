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

    private val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG)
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

        bezelPaint.color = Color.parseColor("#0A1628")
        canvas.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 22f, 22f, bezelPaint)
        strokePaint.color = Color.parseColor("#1D3557"); strokePaint.style = Paint.Style.STROKE; strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(RectF(2f, 2f, w - 2f, h - 2f), 22f, 22f, strokePaint)

        holePaint.color = Color.parseColor("#050A14")
        val pad = 14f
        canvas.drawCircle(pad, pad, 5f, holePaint)
        canvas.drawCircle(w - pad, pad, 5f, holePaint)
        canvas.drawCircle(pad, h - pad, 5f, holePaint)
        canvas.drawCircle(w - pad, h - pad, 5f, holePaint)

        val innerW = w - 34f; val innerH = h - 22f
        val scale = minOf(innerW / 128f, innerH / 64f)
        canvas.save()
        canvas.translate((w - 128f * scale) / 2f, (h - 64f * scale) / 2f)
        canvas.scale(scale, scale)
        if (cfg.flip180) canvas.rotate(180f, 64f, 32f)

        val alphaFactor = (130 + (cfg.brightness / 255f * 125f)).toInt().coerceIn(110, 255)
        val oledBlue = Color.argb(alphaFactor, 64, 196, 255)
        val oledDark = Color.rgb(3, 9, 18)
        bgPaint.color = if (cfg.invertColor) oledBlue else oledDark
        val fgColor = if (cfg.invertColor) oledDark else oledBlue

        canvas.drawRoundRect(RectF(0f, 0f, 128f, 64f), 2.5f, 2.5f, bgPaint)
        fgPaint.color = fgColor; fgPaint.style = Paint.Style.FILL
        strokePaint.color = fgColor; strokePaint.style = Paint.Style.STROKE; strokePaint.strokeWidth = 1.2f
        textPaint.color = fgColor; textPaint.typeface = Typeface.MONOSPACE; textPaint.isFakeBoldText = true

        if (!nav.active) drawIdleScreen(canvas) else when (cfg.layoutMode) {
            1 -> drawLayout1BigSpeed(canvas)
            2 -> drawLayout2NavFocus(canvas)
            3 -> drawLayout3Cockpit(canvas)
            4 -> drawLayout4CenterGauge(canvas)
            5 -> drawLayout5BigDaylight(canvas)
            else -> drawLayout0Classic(canvas)
        }
        canvas.restore()
    }

    private fun drawLayout0Classic(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 25f, 13f, 22f)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 8f
        canvas.drawText(nav.distance.ifEmpty { "380 m" }, 25f, 36f, textPaint)
        textPaint.textSize = 7.4f
        canvas.drawText(nav.actionText.take(10), 25f, 47f, textPaint)

        if (cfg.showDivider) { strokePaint.strokeWidth = 0.7f; canvas.drawLine(52f, 2f, 52f, 48f, strokePaint) }

        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 8f
        canvas.drawText(nav.timeStr, if (cfg.showBtIcon) 111f else 124f, 10f, textPaint)
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 114f, 1f, nav.bleConnected)

        textPaint.textSize = 24f
        canvas.drawText("${nav.speedKmh}", 97f, 40f, textPaint)

        if (cfg.showGpsIcon) drawCrispGpsPin(canvas, 107f, 15f)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.2f
        canvas.drawText("km/h", 100f, 40f, textPaint)

        if (cfg.showProgressBar) {
            strokePaint.strokeWidth = 0.7f
            canvas.drawRect(2f, 50f, 126f, 52.5f, strokePaint)
            canvas.drawRect(2f, 50f, 82f, 52.5f, fgPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 8f
        canvas.drawText(nav.street.take(22), 2f, 62f, textPaint)
    }

    private fun drawLayout1BigSpeed(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 27f, 13f, 22f)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 8f
        canvas.drawText(nav.distance, 27f, 36f, textPaint)
        textPaint.textSize = 7.4f
        canvas.drawText(nav.actionText.take(10), 27f, 47f, textPaint)

        if (cfg.showDivider) { strokePaint.strokeWidth = 0.7f; canvas.drawLine(55f, 2f, 55f, 48f, strokePaint) }

        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 8f
        canvas.drawText(nav.timeStr, if (cfg.showBtIcon) 111f else 124f, 10f, textPaint)
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 114f, 1f, nav.bleConnected)

        textPaint.textSize = 29f
        canvas.drawText("${nav.speedKmh}", 101f, 42f, textPaint)
        if (cfg.showGpsIcon) drawCrispGpsPin(canvas, 109f, 16f)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7f
        canvas.drawText("km/h", 103f, 42f, textPaint)

        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 8f
        canvas.drawText(nav.street.take(22), 2f, 62f, textPaint)
    }

    private fun drawLayout2NavFocus(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 21f, 23f, 28f)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 12.5f
        canvas.drawText(nav.distance, 43f, 16f, textPaint)
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 114f, 3f, nav.bleConnected)

        textPaint.textSize = 8.2f
        canvas.drawText(nav.actionText, 43f, 30f, textPaint)
        canvas.drawText(nav.street.take(15), 43f, 43f, textPaint)

        strokePaint.strokeWidth = 0.7f
        canvas.drawLine(0f, 48f, 128f, 48f, strokePaint)
        textPaint.textSize = 9.5f
        canvas.drawText("${nav.speedKmh} km/h", 2f, 61f, textPaint)
        if (cfg.showGpsIcon) drawCrispGpsPin(canvas, 78f, 51f)
        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 8.2f
        canvas.drawText(nav.timeStr, 125f, 61f, textPaint)
    }

    private fun drawLayout3Cockpit(canvas: Canvas) {
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.8f
        canvas.drawText(nav.timeStr, 2f, 9f, textPaint)
        if (cfg.showGpsIcon) {
            drawCrispGpsPin(canvas, 52f, 0f)
            canvas.drawText("GPS", 64f, 9f, textPaint)
        }
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 114f, 0f, nav.bleConnected)

        strokePaint.strokeWidth = 0.8f
        canvas.drawRoundRect(RectF(0.5f, 12f, 54f, 49f), 3f, 3f, strokePaint)
        drawManeuverArrow(canvas, nav.maneuver, 27f, 24f, 18f)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 7.5f
        canvas.drawText(nav.distance, 27f, 46f, textPaint)

        canvas.drawRoundRect(RectF(56f, 12f, 127.5f, 49f), 3f, 3f, strokePaint)
        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 24f
        canvas.drawText("${nav.speedKmh}", 100f, 43f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.2f
        canvas.drawText("km/h", 102f, 43f, textPaint)

        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 7.8f
        canvas.drawText("${nav.actionText} - ${nav.street}".take(22), 2f, 62f, textPaint)
    }

    private fun drawLayout4CenterGauge(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 19f, 14f, 18f)
        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 7.2f
        canvas.drawText(nav.distance, 19f, 36f, textPaint)
        textPaint.textSize = 6.8f
        canvas.drawText(nav.actionText.take(8), 19f, 47f, textPaint)

        if (cfg.showDivider) {
            strokePaint.strokeWidth = 0.7f
            canvas.drawLine(39f, 2f, 39f, 48f, strokePaint)
            canvas.drawLine(91f, 2f, 91f, 48f, strokePaint)
        }

        textPaint.textAlign = Paint.Align.CENTER; textPaint.textSize = 27f
        canvas.drawText("${nav.speedKmh}", 65f, 34f, textPaint)
        textPaint.textSize = 7.2f
        canvas.drawText("KM/H", 65f, 46f, textPaint)

        textPaint.textSize = 7.5f
        canvas.drawText(nav.timeStr, 110f, 10f, textPaint)
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 104f, 16f, nav.bleConnected)
        if (cfg.showGpsIcon) drawCrispGpsPin(canvas, 105f, 32f)

        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 8f
        canvas.drawText(nav.street.take(22), 2f, 62f, textPaint)
    }

    private fun drawLayout5BigDaylight(canvas: Canvas) {
        drawManeuverArrow(canvas, nav.maneuver, 16f, 17f, 22f)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 12f
        canvas.drawText(nav.distance, 35f, 16f, textPaint)
        textPaint.textSize = 7.8f
        canvas.drawText(nav.timeStr, 35f, 30f, textPaint)
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 68f, 20f, nav.bleConnected)

        textPaint.textAlign = Paint.Align.RIGHT; textPaint.textSize = 25f
        canvas.drawText("${nav.speedKmh}", 113f, 31f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 6.8f
        canvas.drawText("KM", 115f, 15f, textPaint)
        canvas.drawText("/H", 115f, 28f, textPaint)

        strokePaint.strokeWidth = 0.8f
        canvas.drawLine(0f, 35f, 128f, 35f, strokePaint)
        textPaint.textSize = 8.2f
        canvas.drawText(nav.actionText.take(22), 2f, 48f, textPaint)
        canvas.drawText(nav.street.take(22), 2f, 61f, textPaint)
    }

    private fun drawIdleScreen(canvas: Canvas) {
        if (cfg.showBtIcon) drawCrispBluetooth(canvas, 114f, 2f, nav.bleConnected)
        if (cfg.showGpsIcon) drawCrispGpsPin(canvas, 4f, 2f)
        textPaint.textAlign = Paint.Align.CENTER
        if (cfg.idleMode == 0) {
            textPaint.textSize = 23f; canvas.drawText(nav.timeStr, 64f, 32f, textPaint)
            textPaint.textSize = 10f; canvas.drawText("${nav.speedKmh} km/h | 192.168.4.1", 64f, 53f, textPaint)
        } else {
            textPaint.textSize = 27f; canvas.drawText(nav.timeStr, 64f, 42f, textPaint)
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
                strokePaint.strokeWidth = 2.4f; canvas.drawCircle(cx, cy, r * 0.55f, strokePaint)
                p.moveTo(cx, cy - r * 0.95f); p.lineTo(cx - r * 0.35f, cy - r * 0.55f); p.lineTo(cx + r * 0.35f, cy - r * 0.55f); p.close()
            }
            else -> {
                p.moveTo(cx - r * 0.2f, cy + r * 0.9f); p.lineTo(cx - r * 0.2f, cy - r * 0.25f)
                p.lineTo(cx - r * 0.6f, cy - r * 0.25f); p.lineTo(cx, cy - r * 0.9f)
                p.lineTo(cx + r * 0.6f, cy - r * 0.25f); p.lineTo(cx + r * 0.2f, cy - r * 0.25f)
                p.lineTo(cx + r * 0.2f, cy + r * 0.9f); p.close()
            }
        }
        if (thick) canvas.drawPath(p, fgPaint) else { strokePaint.strokeWidth = 1.3f; canvas.drawPath(p, strokePaint) }
    }

    private fun drawCrispBluetooth(canvas: Canvas, x: Float, y: Float, connected: Boolean) {
        strokePaint.strokeWidth = 1.2f
        canvas.drawLine(x + 3.5f, y, x + 3.5f, y + 10f, strokePaint)
        canvas.drawLine(x + 3.5f, y, x + 7f, y + 3f, strokePaint)
        canvas.drawLine(x + 7f, y + 3f, x + 1f, y + 7.5f, strokePaint)
        canvas.drawLine(x + 1f, y + 2.5f, x + 7f, y + 7f, strokePaint)
        canvas.drawLine(x + 7f, y + 7f, x + 3.5f, y + 10f, strokePaint)
        if (connected) canvas.drawCircle(x + 9.5f, y + 5f, 1.4f, fgPaint)
    }

    private fun drawCrispGpsPin(canvas: Canvas, x: Float, y: Float) {
        canvas.drawCircle(x + 4f, y + 3.5f, 3.2f, fgPaint)
        val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgPaint.color }
        canvas.drawCircle(x + 4f, y + 3.5f, 1.2f, hole)
        val p = Path().apply {
            moveTo(x + 1.2f, y + 5.2f)
            lineTo(x + 6.8f, y + 5.2f)
            lineTo(x + 4f, y + 10.2f)
            close()
        }
        canvas.drawPath(p, fgPaint)
    }
}
