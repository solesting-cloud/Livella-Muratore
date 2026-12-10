package com.livella.muratore

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.tan

class SpiritLevelView(context: Context) : View(context) {

    private var flatMode = false
    private var held = false
    private var hasCal = false
    private var sensorText = ""
    private var modeText = ""

    // Stato modalità lineare
    private var edgeDevDeg = 0f
    private var edgeRefAngleDeg = 0f
    private var edgeIsZeroLevel = false
    private var edgeIs45Level = false

    // Stato modalità piana
    private var flatTiltX = 0f
    private var flatTiltY = 0f
    private var flatTotalTilt = 0f
    private var flatIsLevel = false

    // Oggetti grafici pre-allocati (zero allocazioni in onDraw)
    private val rectF = RectF()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#121417")
    }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#232830")
    }

    private val bodyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.parseColor("#FFC107")
    }

    private val liquidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C6FF00")
    }

    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F5FFF0")
    }

    private val bubbleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#33691E")
    }

    private val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#111111")
    }

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.parseColor("#37474F")
    }

    private val mainAnglePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    private val subInfoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CFD8DC")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }

    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#90A4AE")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    fun setHeld(isHeld: Boolean) {
        held = isHeld
        invalidate()
    }

    fun updateEdge(
        devDeg: Float,
        refAngleDeg: Float,
        isZeroLevel: Boolean,
        is45Level: Boolean,
        hasCalibration: Boolean,
        sensorLabel: String,
        modeLabel: String
    ) {
        flatMode = false
        edgeDevDeg = devDeg
        edgeRefAngleDeg = refAngleDeg
        edgeIsZeroLevel = isZeroLevel
        edgeIs45Level = is45Level
        hasCal = hasCalibration
        sensorText = sensorLabel
        modeText = modeLabel
        invalidate()
    }

    fun updateFlat(
        tiltX: Float,
        tiltY: Float,
        totalTilt: Float,
        isLevel: Boolean,
        hasCalibration: Boolean,
        sensorLabel: String,
        modeLabel: String
    ) {
        flatMode = true
        flatTiltX = tiltX
        flatTiltY = tiltY
        flatTotalTilt = totalTilt
        flatIsLevel = isLevel
        hasCal = hasCalibration
        sensorText = sensorLabel
        modeText = modeLabel
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        if (width == 0 || height == 0) return

        val cx = width / 2f
        val cy = height / 2f

        if (flatMode) {
            drawFlatLevel(canvas, cx, cy)
        } else {
            drawEdgeLevel(canvas, cx, cy)
        }
    }

    private fun drawEdgeLevel(canvas: Canvas, cx: Float, cy: Float) {
        canvas.save()
        // Ruota il canvas per allineare fiala e testo al lato su cui è appoggiato il telefono
        canvas.rotate(edgeRefAngleDeg, cx, cy)

        val isLandscapeView = abs(edgeRefAngleDeg) == 90f
        val effW = if (isLandscapeView) height.toFloat() else width.toFloat()
        val effH = if (isLandscapeView) width.toFloat() else height.toFloat()

        // Colore liquido e stato in bolla
        val inTarget = edgeIsZeroLevel || edgeIs45Level
        liquidPaint.color = when {
            edgeIsZeroLevel -> Color.parseColor("#00E676") // Verde acceso: 0° / 90°
            edgeIs45Level -> Color.parseColor("#00E5FF")   // Ciano: 45°
            else -> Color.parseColor("#C6FF00")            // Giallo fluo classico da cantiere
        }
        bodyBorderPaint.color = when {
            edgeIsZeroLevel -> Color.parseColor("#00E676")
            edgeIs45Level -> Color.parseColor("#00E5FF")
            else -> Color.parseColor("#FFC107")
        }

        // Dimensioni della fiala
        val vialW = effW * 0.84f
        val vialH = min(effH * 0.19f, 150f)
        val vialLeft = cx - vialW / 2f
        val vialRight = cx + vialW / 2f
        val vialTop = cy - vialH / 2f
        val vialBottom = cy + vialH / 2f

        // Corpo esterno stile livella in alluminio
        val framePad = vialH * 0.22f
        rectF.set(vialLeft - framePad, vialTop - framePad, vialRight + framePad, vialBottom + framePad)
        canvas.drawRoundRect(rectF, vialH * 0.35f, vialH * 0.35f, bodyPaint)
        canvas.drawRoundRect(rectF, vialH * 0.35f, vialH * 0.35f, bodyBorderPaint)

        // Tubo del liquido
        rectF.set(vialLeft, vialTop, vialRight, vialBottom)
        canvas.drawRoundRect(rectF, vialH / 2f, vialH / 2f, liquidPaint)

        // Bolla d'aria (sensibilità: fondoscala a ±15° per grande precisione vicino allo zero)
        val bubbleW = vialH * 1.45f
        val bubbleH = vialH * 0.82f
        val maxShift = (vialW - bubbleW) / 2f - 10f
        val clampedDeg = edgeDevDeg.coerceIn(-15f, 15f)
        val bubbleCx = cx + (clampedDeg / 15f) * maxShift

        rectF.set(
            bubbleCx - bubbleW / 2f,
            cy - bubbleH / 2f,
            bubbleCx + bubbleW / 2f,
            cy + bubbleH / 2f
        )
        canvas.drawRoundRect(rectF, bubbleH / 2f, bubbleH / 2f, bubblePaint)
        canvas.drawRoundRect(rectF, bubbleH / 2f, bubbleH / 2f, bubbleBorderPaint)

        // Tacche nere di riscontro centrale (larghezza bolla)
        val markHalf = bubbleW / 2f + 4f
        canvas.drawLine(cx - markHalf, vialTop, cx - markHalf, vialBottom, hairlinePaint)
        canvas.drawLine(cx + markHalf, vialTop, cx + markHalf, vialBottom, hairlinePaint)

        // Tacche secondarie (±5° e ±10°)
        for (deg in listOf(-10f, -5f, 5f, 10f)) {
            val x = cx + (deg / 15f) * maxShift
            canvas.drawLine(x, vialTop + vialH * 0.2f, x, vialBottom - vialH * 0.2f, tickPaint)
        }

        // Lettura digitale principale (sopra la fiala)
        mainAnglePaint.textSize = min(effW * 0.14f, effH * 0.16f)
        mainAnglePaint.color = when {
            edgeIsZeroLevel -> Color.parseColor("#00E676")
            edgeIs45Level -> Color.parseColor("#00E5FF")
            else -> Color.WHITE
        }
        val sign = if (edgeDevDeg >= 0.05f) "+" else if (edgeDevDeg <= -0.05f) "-" else " "
        val angleStr = String.format(Locale.ITALY, "%s%.1f°", sign, abs(edgeDevDeg))
        canvas.drawText(angleStr, cx, vialTop - framePad - effH * 0.08f, mainAnglePaint)

        // Stato in alto
        statusPaint.textSize = min(effW * 0.036f, 34f)
        val badge = buildString {
            append(modeText)
            if (hasCal) append(" • TARA")
            if (held) append(" • BLOCCATO")
            if (edgeIsZeroLevel) append(" • IN BOLLA 0°/90°")
            else if (edgeIs45Level) append(" • IN BOLLA 45°")
        }
        statusPaint.color = if (inTarget) mainAnglePaint.color else Color.parseColor("#90A4AE")
        canvas.drawText(badge, cx, vialTop - framePad - effH * 0.24f, statusPaint)

        // Pendenza in % (cm/m) e mm/m sotto la fiala
        subInfoPaint.textSize = min(effW * 0.055f, effH * 0.065f)
        val slopeText = formatSlope(abs(edgeDevDeg))
        canvas.drawText(slopeText, cx, vialBottom + framePad + effH * 0.11f, subInfoPaint)

        // Info sensore in piccolo
        statusPaint.textSize = min(effW * 0.03f, 28f)
        statusPaint.color = Color.parseColor("#607D8B")
        canvas.drawText("Sensore: $sensorText", cx, vialBottom + framePad + effH * 0.21f, statusPaint)

        canvas.restore()
    }

    private fun drawFlatLevel(canvas: Canvas, cx: Float, cy: Float) {
        val minDim = min(width, height).toFloat()
        val radius = minDim * 0.36f
        val bullCy = cy - height * 0.03f

        liquidPaint.color = if (flatIsLevel) Color.parseColor("#00E676") else Color.parseColor("#C6FF00")
        bodyBorderPaint.color = if (flatIsLevel) Color.parseColor("#00E676") else Color.parseColor("#FFC107")

        // Ghiera esterna
        canvas.drawCircle(cx, bullCy, radius + 16f, bodyPaint)
        canvas.drawCircle(cx, bullCy, radius + 16f, bodyBorderPaint)

        // Liquido circolare
        canvas.drawCircle(cx, bullCy, radius, liquidPaint)

        // Cerchi concentrici (5° e 10°) e croce
        canvas.drawCircle(cx, bullCy, radius * 0.66f, tickPaint)
        canvas.drawCircle(cx, bullCy, radius * 0.33f, tickPaint)
        canvas.drawLine(cx - radius, bullCy, cx + radius, bullCy, tickPaint)
        canvas.drawLine(cx, bullCy - radius, cx, bullCy + radius, tickPaint)

        // Posizione bolla 2D (fondoscala 15°)
        val bubbleR = radius * 0.16f
        val maxDist = radius - bubbleR - 8f
        var dx = (flatTiltX / 15f) * maxDist
        var dy = (-flatTiltY / 15f) * maxDist // +Y sensore è verso l'alto, -Y su Canvas è verso l'alto
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist > maxDist && dist > 0f) {
            val scale = maxDist / dist
            dx *= scale
            dy *= scale
        }

        canvas.drawCircle(cx + dx, bullCy + dy, bubbleR, bubblePaint)
        canvas.drawCircle(cx + dx, bullCy + dy, bubbleR, bubbleBorderPaint)

        // Cerchio nero centrale di riscontro
        canvas.drawCircle(cx, bullCy, bubbleR + 5f, hairlinePaint)

        // Titolo / stato in alto
        statusPaint.textSize = minDim * 0.038f
        val badge = buildString {
            append(modeText)
            if (hasCal) append(" • TARA")
            if (held) append(" • BLOCCATO")
            if (flatIsLevel) append(" • IN PIANO")
        }
        statusPaint.color = if (flatIsLevel) Color.parseColor("#00E676") else Color.parseColor("#90A4AE")
        canvas.drawText(badge, cx, bullCy - radius - 60f, statusPaint)

        // Letture X / Y e pendenza sotto la bolla
        mainAnglePaint.textSize = minDim * 0.085f
        mainAnglePaint.color = if (flatIsLevel) Color.parseColor("#00E676") else Color.WHITE
        val xyText = String.format(Locale.ITALY, "X:%+.1f°  Y:%+.1f°", flatTiltX, flatTiltY)
        canvas.drawText(xyText, cx, bullCy + radius + minDim * 0.14f, mainAnglePaint)

        subInfoPaint.textSize = minDim * 0.052f
        val slopeText = formatSlope(flatTotalTilt)
        canvas.drawText(slopeText, cx, bullCy + radius + minDim * 0.23f, subInfoPaint)

        statusPaint.textSize = minDim * 0.03f
        statusPaint.color = Color.parseColor("#607D8B")
        canvas.drawText("Sensore: $sensorText", cx, bullCy + radius + minDim * 0.31f, statusPaint)
    }

    private fun formatSlope(absDeg: Float): String {
        if (absDeg > 45f) {
            return "Pendenza: >100% (parete ripida)"
        }
        val pct = tan(Math.toRadians(absDeg.toDouble())) * 100.0
        val mmPerM = pct * 10.0
        return String.format(Locale.ITALY, "Pendenza: %.1f%% (%.0f mm/m)", pct, mmPerM)
    }
}
