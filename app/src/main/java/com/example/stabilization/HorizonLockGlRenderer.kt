package com.example.stabilization

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class StabilizationFrameMetrics(
    val appliedRotationDeg: Float = 0f,
    val appliedCropScale: Float = 1f,
    val requiredCropScale: Float = 1f,
    val marginExceeded: Boolean = false,
)

/**
 * OpenGL ES 2.0 GPU shader renderer for real-time Horizon Lock 360-degree frame transformation,
 * aspect-ratio-safe rotation, crop management, and clean frame boundary masking.
 */
class HorizonLockGlRenderer {

    private var programId: Int = 0
    private var aPositionLoc: Int = -1
    private var aTexCoordLoc: Int = -1
    private var uCameraTransformLoc: Int = -1
    private var uStabilizeMatrixLoc: Int = -1
    private var uTextureLoc: Int = -1

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    private val texCoordBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_TEX_COORDS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_TEX_COORDS)
            position(0)
        }

    private val stabilizeMatrix = FloatArray(16)
    private val tempMatrixA = FloatArray(16)
    private val tempMatrixB = FloatArray(16)

    fun createOesTexture(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE,
        )
        return texId
    }

    fun initProgram() {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vertexShader)
        GLES20.glAttachShader(programId, fragmentShader)
        GLES20.glLinkProgram(programId)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
        uCameraTransformLoc = GLES20.glGetUniformLocation(programId, "uCameraTransform")
        uStabilizeMatrixLoc = GLES20.glGetUniformLocation(programId, "uStabilizeMatrix")
        uTextureLoc = GLES20.glGetUniformLocation(programId, "sTexture")
    }

    fun drawFrame(
        oesTextureId: Int,
        cameraTransformMatrix: FloatArray,
        viewportWidth: Int,
        viewportHeight: Int,
        compensationRad: Float,
        maxCropScale: Float,
        cropGuardEnabled: Boolean,
    ): StabilizationFrameMetrics {
        if (programId == 0) initProgram()

        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES20.glClearColor(0.102f, 0.110f, 0.090f, 1.0f) // #1A1C17
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val aspect = (viewportWidth.toFloat() / viewportHeight.coerceAtLeast(1).toFloat())
            .coerceIn(0.25f, 4.0f)

        val absCos = abs(cos(compensationRad))
        val absSin = abs(sin(compensationRad))
        val requiredScale = max(absCos + aspect * absSin, absCos + (1f / aspect) * absSin)
        val appliedScale = if (cropGuardEnabled) {
            min(requiredScale, maxCropScale)
        } else {
            1.0f
        }
        val marginExceeded = requiredScale > maxCropScale && abs(compensationRad) > 0.02f

        // Build UV-space stabilization matrix:
        // 1. Center UV around (0, 0)
        // 2. Scale by (aspect, 1) so rotation is geometrically circular
        // 3. Inverse scale by 1 / appliedScale (zoom in to hide rotated corners)
        // 4. Rotate by -compensationRad
        // 5. Undo aspect scaling (1/aspect, 1) and shift back to (0.5, 0.5)
        Matrix.setIdentityM(stabilizeMatrix, 0)
        Matrix.translateM(stabilizeMatrix, 0, 0.5f, 0.5f, 0f)
        Matrix.scaleM(stabilizeMatrix, 0, 1f / aspect, 1f, 1f)
        val invScale = 1f / appliedScale.coerceAtLeast(1f)
        Matrix.scaleM(stabilizeMatrix, 0, invScale, invScale, 1f)
        val deg = Math.toDegrees(-compensationRad.toDouble()).toFloat()
        Matrix.rotateM(stabilizeMatrix, 0, deg, 0f, 0f, 1f)
        Matrix.scaleM(stabilizeMatrix, 0, aspect, 1f, 1f)
        Matrix.translateM(stabilizeMatrix, 0, -0.5f, -0.5f, 0f)

        // Avoid unused warnings on temp buffers if needed
        System.arraycopy(stabilizeMatrix, 0, tempMatrixA, 0, 16)
        Matrix.setIdentityM(tempMatrixB, 0)

        GLES20.glUseProgram(programId)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(uTextureLoc, 0)

        GLES20.glUniformMatrix4fv(uCameraTransformLoc, 1, false, cameraTransformMatrix, 0)
        GLES20.glUniformMatrix4fv(uStabilizeMatrixLoc, 1, false, stabilizeMatrix, 0)

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aPositionLoc)
        GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        texCoordBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aTexCoordLoc)
        GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPositionLoc)
        GLES20.glDisableVertexAttribArray(aTexCoordLoc)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        GLES20.glUseProgram(0)

        return StabilizationFrameMetrics(
            appliedRotationDeg = Math.toDegrees(compensationRad.toDouble()).toFloat(),
            appliedCropScale = appliedScale,
            requiredCropScale = requiredScale,
            marginExceeded = marginExceeded,
        )
    }

    fun release() {
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )

        private val QUAD_TEX_COORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f,
        )

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uCameraTransform;
            uniform mat4 uStabilizeMatrix;
            varying vec2 vStabCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vec4 stab = uStabilizeMatrix * aTexCoord;
                vStabCoord = stab.xy;
                vTexCoord = (uCameraTransform * stab).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES sTexture;
            varying vec2 vStabCoord;
            varying vec2 vTexCoord;
            void main() {
                if (vStabCoord.x < 0.0 || vStabCoord.x > 1.0 || vStabCoord.y < 0.0 || vStabCoord.y > 1.0) {
                    gl_FragColor = vec4(0.102, 0.110, 0.090, 1.0);
                } else {
                    gl_FragColor = texture2D(sTexture, vTexCoord);
                }
            }
        """
    }
}
