package com.example.stabilization

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs

/**
 * Applies Horizon Lock rotation & Dynamic Crop Engine safe bounds to still captured Bitmaps
 * so Photos match the stabilized Preview and Video output without exposed edges.
 */
object PhotoStabilizer {

    fun stabilizeBitmap(
        source: Bitmap,
        rotationDegrees: Float,
        compensationRad: Float,
        stabilizationEnabled: Boolean,
        cropGuardEnabled: Boolean,
        maxCropScale: Float = DynamicCropEngine.DEFAULT_MAX_CROP_SCALE,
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
        val eval = DynamicCropEngine.computeStaticEvaluation(
            requestedCompensationRad = compensationRad,
            frameWidth = w,
            frameHeight = h,
            userMaxCropScale = maxCropScale,
            cropGuardEnabled = cropGuardEnabled,
            stabilizationEnabled = true,
        )

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawRGB(22, 19, 30) // #16131E boundary matte (never shown when cropGuardEnabled = true)

        // In Canvas (+Y down), positive rotation is clockwise.
        // For rear upright photo: tilt CW (+roll, -compensation) requires +roll CW rotation (-compensationDeg).
        // For unmirrored front photo: opposite rotation (+compensationDeg).
        val appliedCompRad = eval.appliedCompensationRad
        val canvasRotateDeg = if (isFrontCamera) {
            Math.toDegrees(appliedCompRad.toDouble()).toFloat()
        } else {
            Math.toDegrees(-appliedCompRad.toDouble()).toFloat()
        }

        val matrix = Matrix()
        matrix.postTranslate(-w / 2f, -h / 2f)
        matrix.postRotate(canvasRotateDeg)
        matrix.postScale(eval.appliedCropScale, eval.appliedCropScale)
        matrix.postTranslate(w / 2f, h / 2f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(upright, matrix, paint)

        if (upright !== source) {
            upright.recycle()
        }
        return result
    }
}
