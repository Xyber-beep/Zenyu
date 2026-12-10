package com.example.stabilization

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Applies Horizon Lock rotation & aspect-aware crop to still captured Bitmaps
 * so Photos match the stabilized Preview and Video output.
 */
object PhotoStabilizer {

    fun stabilizeBitmap(
        source: Bitmap,
        rotationDegrees: Float,
        compensationRad: Float,
        stabilizationEnabled: Boolean,
        cropGuardEnabled: Boolean,
        maxCropScale: Float = 1.80f,
        isFrontCamera: Boolean = false,
    ): Bitmap {
        // First orient bitmap upright according to EXIF/CameraX ImageInfo rotation
        val upright = if (rotationDegrees != 0f) {
            val m = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
        } else {
            source
        }

        if (!stabilizationEnabled || abs(compensationRad) < 0.005f) {
            return upright
        }

        val w = upright.width
        val h = upright.height
        val aspect = (w.toFloat() / h.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
        val absCos = abs(cos(compensationRad))
        val absSin = abs(sin(compensationRad))
        val requiredScale = max(absCos + aspect * absSin, absCos + (1f / aspect) * absSin)
        val appliedScale = if (cropGuardEnabled) min(requiredScale, maxCropScale) else 1.0f

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawRGB(26, 28, 23) // #1A1C17 boundary matte

        // In Canvas (+Y down), positive rotation is clockwise.
        // For rear upright photo: tilt CW (+roll, -compensation) requires +roll CW rotation (-compensationDeg).
        // For unmirrored front photo: opposite rotation (+compensationDeg).
        val canvasRotateDeg = if (isFrontCamera) {
            Math.toDegrees(compensationRad.toDouble()).toFloat()
        } else {
            Math.toDegrees(-compensationRad.toDouble()).toFloat()
        }

        val matrix = Matrix()
        matrix.postTranslate(-w / 2f, -h / 2f)
        matrix.postRotate(canvasRotateDeg)
        matrix.postScale(appliedScale, appliedScale)
        matrix.postTranslate(w / 2f, h / 2f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(upright, matrix, paint)

        if (upright !== source) {
            upright.recycle()
        }
        return result
    }
}
