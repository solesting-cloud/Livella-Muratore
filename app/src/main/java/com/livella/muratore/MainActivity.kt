package com.livella.muratore

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

class MainActivity : Activity(), SensorEventListener {

    private enum class LevelMode(val label: String) {
        AUTO("AUTO"),
        EDGE("LINEARE"),
        FLAT("PIANA")
    }

    private lateinit var sensorManager: SensorManager
    private var activeSensor: Sensor? = null
    private var sensorNameShort: String = "NESSUNO"

    private lateinit var levelView: SpiritLevelView
    private lateinit var btnMode: Button
    private lateinit var btnHold: Button
    private lateinit var btnCalibrate: Button
    private lateinit var btnSound: Button

    private var toneGenerator: ToneGenerator? = null

    // Stato filtri e misure
    private var hasFilterInit = false
    private val filteredG = FloatArray(3)
    private val alpha = 0.15f

    private var currentMode = LevelMode.AUTO
    private var isFlatActive = false
    private var isHeld = false
    private var isSoundEnabled = true
    private var wasInLevel = false

    // Orientamento corrente in modalità lineare (con isteresi)
    private var currentRefAngle = 0f

    // Ultime letture grezze (per calibrazione)
    private var lastRawEdgeAngle = 0f
    private var lastRawFlatX = 0f
    private var lastRawFlatY = 0f

    // Offset di calibrazione salvati
    private var edgeOffset = 0f
    private var flatOffsetX = 0f
    private var flatOffsetY = 0f

    companion object {
        private const val PREFS_NAME = "livella_muratore_prefs"
        private const val KEY_EDGE_OFFSET = "edge_offset"
        private const val KEY_FLAT_OFFSET_X = "flat_offset_x"
        private const val KEY_FLAT_OFFSET_Y = "flat_offset_y"
        private const val LEVEL_TOLERANCE_DEG = 0.2f
        private const val LEVEL_EXIT_TOLERANCE_DEG = 0.5f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Schermo sempre acceso durante l'uso in cantiere
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        loadCalibration()
        initSensors()
        initAudio()
        buildUi()
    }

    private fun loadCalibration() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        edgeOffset = prefs.getFloat(KEY_EDGE_OFFSET, 0f)
        flatOffsetX = prefs.getFloat(KEY_FLAT_OFFSET_X, 0f)
        flatOffsetY = prefs.getFloat(KEY_FLAT_OFFSET_Y, 0f)
    }

    private fun saveCalibration() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_EDGE_OFFSET, edgeOffset)
            .putFloat(KEY_FLAT_OFFSET_X, flatOffsetX)
            .putFloat(KEY_FLAT_OFFSET_Y, flatOffsetY)
            .apply()
    }

    private fun initSensors() {
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        if (gravity != null) {
            activeSensor = gravity
            sensorNameShort = "GRAVITY (FUSO)"
        } else {
            activeSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            sensorNameShort = if (activeSensor != null) "ACCEL" else "NO SENSORE"
        }
    }

    private fun initAudio() {
        toneGenerator = try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121417"))
        }

        // Gestione corretta di status bar e navigation bar (Android 15+ edge-to-edge)
        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom
                )
            }
            insets
        }

        levelView = SpiritLevelView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(levelView)

        val controlsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#1B1F24"))
            val pad = dp(10)
            setPadding(pad, pad, pad, pad)
        }

        btnMode = createControlButton("MODO:\nAUTO") {
            currentMode = when (currentMode) {
                LevelMode.AUTO -> LevelMode.EDGE
                LevelMode.EDGE -> LevelMode.FLAT
                LevelMode.FLAT -> LevelMode.AUTO
            }
            btnMode.text = "MODO:\n${currentMode.label}"
        }

        btnHold = createControlButton("HOLD\nOFF") {
            isHeld = !isHeld
            btnHold.text = if (isHeld) "HOLD\nON" else "HOLD\nOFF"
            styleButton(btnHold, isHeld)
            levelView.setHeld(isHeld)
        }

        btnCalibrate = createControlButton("TARA\n0°") {
            if (isFlatActive) {
                flatOffsetX = lastRawFlatX
                flatOffsetY = lastRawFlatY
            } else {
                edgeOffset = normalize180(lastRawEdgeAngle - currentRefAngle)
            }
            saveCalibration()
            updateCalibrationButtonStyle()
            Toast.makeText(
                this,
                "Tara salvata (tieni premuto per azzerare)",
                Toast.LENGTH_SHORT
            ).show()
        }

        btnCalibrate.setOnLongClickListener {
            edgeOffset = 0f
            flatOffsetX = 0f
            flatOffsetY = 0f
            saveCalibration()
            updateCalibrationButtonStyle()
            Toast.makeText(this, "Tara ripristinata a 0° di fabbrica", Toast.LENGTH_SHORT).show()
            true
        }

        btnSound = createControlButton("BEEP\nON") {
            isSoundEnabled = !isSoundEnabled
            btnSound.text = if (isSoundEnabled) "BEEP\nON" else "BEEP\nOFF"
            styleButton(btnSound, isSoundEnabled)
        }

        styleButton(btnSound, true)
        updateCalibrationButtonStyle()

        controlsBar.addView(btnMode)
        controlsBar.addView(btnHold)
        controlsBar.addView(btnCalibrate)
        controlsBar.addView(btnSound)

        root.addView(controlsBar)
        setContentView(root)
    }

    private fun createControlButton(text: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(Color.WHITE)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply {
                val m = dp(4)
                setMargins(m, 0, m, 0)
            }
            styleButton(this, false)
            setOnClickListener { onClick() }
        }
    }

    private fun styleButton(button: Button, active: Boolean) {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (active) Color.parseColor("#2E7D32") else Color.parseColor("#2A3038"))
            setStroke(dp(1), if (active) Color.parseColor("#69F0AE") else Color.parseColor("#3E4652"))
        }
        button.background = bg
    }

    private fun updateCalibrationButtonStyle() {
        val hasCal = abs(edgeOffset) > 0.01f || abs(flatOffsetX) > 0.01f || abs(flatOffsetY) > 0.01f
        styleButton(btnCalibrate, hasCal)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        hasFilterInit = false
        activeSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        toneGenerator?.release()
        toneGenerator = null
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Non necessario per l'uso corrente
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (isHeld) return

        if (!hasFilterInit) {
            filteredG[0] = event.values[0]
            filteredG[1] = event.values[1]
            filteredG[2] = event.values[2]
            hasFilterInit = true
        } else {
            filteredG[0] += alpha * (event.values[0] - filteredG[0])
            filteredG[1] += alpha * (event.values[1] - filteredG[1])
            filteredG[2] += alpha * (event.values[2] - filteredG[2])
        }

        val gx = filteredG[0]
        val gy = filteredG[1]
        val gz = filteredG[2]
        val gMag = sqrt(gx * gx + gy * gy + gz * gz)
        if (gMag < 1f) return

        // Selezione modalità con isteresi (evita sfarfallii intorno ai 40°)
        val zRatio = abs(gz) / gMag
        isFlatActive = when (currentMode) {
            LevelMode.FLAT -> true
            LevelMode.EDGE -> false
            LevelMode.AUTO -> {
                if (!isFlatActive && zRatio > 0.82f) true
                else if (isFlatActive && zRatio < 0.70f) false
                else isFlatActive
            }
        }

        // Calcoli per modalità piana (2D)
        lastRawFlatX = Math.toDegrees(atan2(gx.toDouble(), hypot(gy.toDouble(), gz.toDouble()))).toFloat()
        lastRawFlatY = Math.toDegrees(atan2(gy.toDouble(), hypot(gx.toDouble(), gz.toDouble()))).toFloat()

        // Calcoli per modalità lineare (1D nel piano dello schermo)
        lastRawEdgeAngle = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()

        if (isFlatActive) {
            val calX = lastRawFlatX - flatOffsetX
            val calY = lastRawFlatY - flatOffsetY
            val totalTilt = hypot(calX.toDouble(), calY.toDouble()).toFloat()
            val inLevel = totalTilt <= LEVEL_TOLERANCE_DEG
            val exitLevel = totalTilt > LEVEL_EXIT_TOLERANCE_DEG

            handleLevelFeedback(inLevel, exitLevel)

            val hasCal = abs(flatOffsetX) > 0.01f || abs(flatOffsetY) > 0.01f
            levelView.updateFlat(
                tiltX = calX,
                tiltY = calY,
                totalTilt = totalTilt,
                isLevel = inLevel,
                hasCalibration = hasCal,
                sensorLabel = sensorNameShort,
                modeLabel = "PIANA 2D"
            )
        } else {
            val calEdgeAngle = normalize180(lastRawEdgeAngle - edgeOffset)

            // Isteresi a 52° per permettere letture stabili anche a 45°
            if (abs(normalize180(calEdgeAngle - currentRefAngle)) > 52f) {
                currentRefAngle = when {
                    calEdgeAngle in -45f..45f -> 0f
                    calEdgeAngle > 45f && calEdgeAngle <= 135f -> 90f
                    calEdgeAngle < -45f && calEdgeAngle >= -135f -> -90f
                    else -> 180f
                }
            }

            val dev = normalize180(calEdgeAngle - currentRefAngle)
            val isZeroLevel = abs(dev) <= LEVEL_TOLERANCE_DEG
            val is45Level = abs(abs(dev) - 45f) <= LEVEL_TOLERANCE_DEG
            val inLevel = isZeroLevel || is45Level
            val exitLevel = abs(dev) > LEVEL_EXIT_TOLERANCE_DEG && abs(abs(dev) - 45f) > LEVEL_EXIT_TOLERANCE_DEG

            handleLevelFeedback(inLevel, exitLevel)

            val hasCal = abs(edgeOffset) > 0.01f
            levelView.updateEdge(
                devDeg = dev,
                refAngleDeg = currentRefAngle,
                isZeroLevel = isZeroLevel,
                is45Level = is45Level,
                hasCalibration = hasCal,
                sensorLabel = sensorNameShort,
                modeLabel = "LINEARE"
            )
        }
    }

    private fun handleLevelFeedback(inLevel: Boolean, exitLevel: Boolean) {
        if (inLevel && !wasInLevel) {
            wasInLevel = true
            if (isSoundEnabled) {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 70)
                } catch (_: Exception) {
                    // Ignora errori audio hardware
                }
                val hapticType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
                levelView.performHapticFeedback(hapticType)
            }
        } else if (exitLevel) {
            wasInLevel = false
        }
    }

    private fun normalize180(angle: Float): Float {
        var a = angle % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }
}
