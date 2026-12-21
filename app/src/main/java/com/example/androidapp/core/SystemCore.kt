package com.example.androidapp.core

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object SystemCore {

    // =========================================================================
    // SECTION 1: KONSTANTA GESTURE & VISUAL
    // =========================================================================
    const val SWIPE_THRESHOLD_PX = 100f
    const val ANIM_DURATION_SHORT = 220L
    const val ANIM_DURATION_SPRING = 320L

    fun createRoundedDrawable(
        colorInt: Int,
        radiusDp: Float,
        context: Context,
        strokeColor: Int? = null,
        strokeWidthDp: Float = 0f
    ): GradientDrawable {
        val density = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * density
            setColor(colorInt)
            if (strokeColor != null && strokeWidthDp > 0f) {
                setStroke((strokeWidthDp * density).toInt(), strokeColor)
            }
        }
    }

    fun createWallpaperDrawable(topHex: String, bottomHex: String): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor(topHex), Color.parseColor(bottomHex))
        )
    }

    // =========================================================================
    // SECTION 2: FORMATTER WAKTU, TANGGAL, BATERAI, & TIMER
    // =========================================================================
    fun formatClockTime(timeMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(timeMillis))
    }

    fun formatLockDate(timeMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("EEEE, d MMMM", Locale("id", "ID"))
        return formatter.format(Date(timeMillis))
    }

    fun formatBatteryStatus(percent: Int, isCharging: Boolean): String {
        val clamped = percent.coerceIn(0, 100)
        return if (isCharging) "⚡ $clamped%" else "$clamped%"
    }

    fun formatStopwatch(elapsedMs: Long): String {
        val safeMs = elapsedMs.coerceAtLeast(0L)
        val minutes = (safeMs / 60000) % 60
        val seconds = (safeMs / 1000) % 60
        val centis = (safeMs % 1000) / 10
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }

    fun formatCountdown(remainingSeconds: Int): String {
        val safeSec = remainingSeconds.coerceAtLeast(0)
        val minutes = safeSec / 60
        val seconds = safeSec % 60
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    // =========================================================================
    // SECTION 3: HAPTIC FEEDBACK & ANIMASI BERGAYA iOS
    // =========================================================================
    @Suppress("DEPRECATION")
    fun triggerHaptic(context: Context, durationMs: Long = 18L) {
        try {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                vibrator.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Abaikan jika perangkat tidak mendukung atau izin dibatasi
        }
    }

    fun showOverlayWithSpring(view: View) {
        if (view.visibility == View.VISIBLE) return
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(ANIM_DURATION_SPRING)
            .setInterpolator(OvershootInterpolator(0.8f))
            .start()
    }

    fun hideOverlaySmooth(view: View, onEnd: (() -> Unit)? = null) {
        if (view.visibility != View.VISIBLE) {
            onEnd?.invoke()
            return
        }
        view.animate()
            .alpha(0f)
            .scaleX(0.96f)
            .scaleY(0.96f)
            .setDuration(ANIM_DURATION_SHORT)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                view.visibility = View.GONE
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
                onEnd?.invoke()
            }
            .start()
    }

    fun pulseDynamicIsland(view: View) {
        view.animate()
            .scaleX(1.08f)
            .scaleY(1.08f)
            .setDuration(140L)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(OvershootInterpolator(1.2f))
                    .start()
            }
            .start()
    }

    // =========================================================================
    // SECTION 4: CALCULATOR ENGINE (Murni Kotlin untuk Aplikasi & Unit Test)
    // =========================================================================
    class CalculatorEngine {
        private var currentInput: String = "0"
        private var storedValue: Double? = null
        private var pendingOp: String? = null
        private var resetOnNextDigit: Boolean = false

        fun displayText(): String = currentInput

        fun inputDigit(digit: String): String {
            if (resetOnNextDigit || currentInput == "0" || currentInput == "Error") {
                currentInput = digit
                resetOnNextDigit = false
            } else if (currentInput.length < 12) {
                currentInput += digit
            }
            return currentInput
        }

        fun inputDecimal(): String {
            if (resetOnNextDigit || currentInput == "Error") {
                currentInput = "0."
                resetOnNextDigit = false
            } else if (!currentInput.contains(".")) {
                currentInput += "."
            }
            return currentInput
        }

        fun toggleSign(): String {
            val value = currentInput.toDoubleOrNull() ?: return currentInput
            currentInput = formatNumber(-value)
            return currentInput
        }

        fun percent(): String {
            val value = currentInput.toDoubleOrNull() ?: return currentInput
            currentInput = formatNumber(value / 100.0)
            return currentInput
        }

        fun setOperator(op: String): String {
            val value = currentInput.toDoubleOrNull() ?: 0.0
            if (storedValue != null && pendingOp != null && !resetOnNextDigit) {
                evaluate()
            }
            storedValue = currentInput.toDoubleOrNull() ?: value
            pendingOp = op
            resetOnNextDigit = true
            return currentInput
        }

        fun evaluate(): String {
            val left = storedValue ?: return currentInput
            val op = pendingOp ?: return currentInput
            val right = currentInput.toDoubleOrNull() ?: return currentInput

            val result = when (op) {
                "+" -> left + right
                "-" -> left - right
                "×" -> left * right
                "÷" -> if (abs(right) < 1e-12) {
                    clear()
                    currentInput = "Error"
                    return currentInput
                } else {
                    left / right
                }
                else -> right
            }

            currentInput = formatNumber(result)
            storedValue = null
            pendingOp = null
            resetOnNextDigit = true
            return currentInput
        }

        fun clear(): String {
            currentInput = "0"
            storedValue = null
            pendingOp = null
            resetOnNextDigit = false
            return currentInput
        }

        private fun formatNumber(value: Double): String {
            return if (value % 1.0 == 0.0 && abs(value) < 1e12) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
            }
        }
    }
}
