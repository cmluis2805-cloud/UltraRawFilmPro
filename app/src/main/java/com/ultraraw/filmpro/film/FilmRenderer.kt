package com.ultraraw.filmpro.film

import android.content.Context
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

class FilmRenderer(private val context: Context) : GLSurfaceView.Renderer {
    @Volatile var film: Film = FilmCatalog.base.first()
    @Volatile var intensity: Float = 1f
    @Volatile var grainEnabled: Boolean = true

    private var oesTexId = 0
    val surfaceTextureId: Int get() = oesTexId
    @Volatile var surfaceTexture: android.graphics.SurfaceTexture? = null
        private set

    // ---------------------------------------------------------------- orientación
    /** SENSOR_ORIENTATION de la lente activa (90 = retrato en la mayoría de móviles). */
    @Volatile var sensorOrientationDeg: Int = 90
    /** Rotación actual del display en grados: 0 / 90 / 180 / 270. */
    @Volatile var displayRotationDeg: Int = 0
    /** Cámaras frontales entregan la imagen espejada respecto del preview. */
    @Volatile var lensMirrored: Boolean = false
    /** Tamaño real del buffer del preview; define la relación de aspecto del visor. */
    @Volatile private var bufferWidth: Int = 1440
    @Volatile private var bufferHeight: Int = 1080

    /** Matriz del SurfaceTexture: se recaptura en cada onDrawFrame. */
    private val stMatrix = FloatArray(16)
    /** Compensación explícita de SENSOR_ORIENTATION en espacio NDC. */
    private val rotateMatrix = FloatArray(16)
    /** Corrección de relación de aspecto para no estirar la imagen. */
    private val aspectScale = FloatArray(2)

    private var viewWidth = 1080
    private var viewHeight = 1440

    // Programs
    private var halExtractProg = 0
    private var halBlurProg = 0
    private var finishProg = 0

    // 180x120 Halation FBOs
    private var halFboA = 0
    private var halTexA = 0
    private var halFboB = 0
    private var halTexB = 0

    // 3D LUT & Grain plate
    private var lutTexId = 0
    private var grainTexId = 0
    private var currentLutKey: String? = null
    private var currentLutIsNeutral = false
    private var currentLutSize = 17

    private lateinit var quad: FloatBuffer

    // Finish uniforms
    private var uFinTex = -1
    private var uFinHal = -1
    private var uFinLut = -1
    private var uFinGrain = -1
    private var uFinRes = -1
    private var uFinIntensity = -1
    private var uFinFrame = -1
    private var uFinUseLut = -1
    private var uFinLutSize = -1
    private var uFinEv = -1
    private var uFinSat = -1
    private var uFinContrast = -1
    private var uFinPivot = -1
    private var uFinBlack = -1
    private var uFinWhite = -1
    private var uFinMono = -1
    private var uFinUseMono = -1
    private var uFinHalation = -1
    private var uFinHalTint = -1
    private var uFinGrainAmt = -1
    private var uFinGrainSize = -1
    private var uFinGrainEnabled = -1
    private var uFinHueCount = -1
    private var uFinHueParams = -1

    // Halation extract / blur uniforms
    private var uExtTex = -1
    private var uExtThr = -1
    private var uBlurTex = -1
    private var uBlurDir = -1

    // Uniforms del vertex shader compartido (orientación + aspecto)
    private class VertexUniforms(val st: Int, val rot: Int, val scale: Int)
    private var vuExtract = VertexUniforms(-1, -1, -1)
    private var vuBlur = VertexUniforms(-1, -1, -1)
    private var vuFinish = VertexUniforms(-1, -1, -1)

    private var frame = 0

    /** Debe llamarse al abrir cada lente para que el aspecto use el tamaño real del buffer. */
    fun setPreviewBufferSize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            bufferWidth = width
            bufferHeight = height
        }
    }

    /**
     * SENSOR_ORIENTATION de la lente recién seleccionada (0/90/180/270).
     * Se normaliza porque cada sub-lente del S21 Ultra puede reportar un valor distinto.
     */
    fun setSensorOrientation(degrees: Int) {
        sensorOrientationDeg = ((degrees % 360) + 360) % 360
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        oesTexId = createOesTexture()
        surfaceTexture = android.graphics.SurfaceTexture(oesTexId)

        // Matriz identidad hasta que el primer frame entregue la transformación real.
        Matrix.setIdentityM(stMatrix, 0)
        Matrix.setIdentityM(rotateMatrix, 0)
        aspectScale[0] = 1f
        aspectScale[1] = 1f

        halExtractProg = createProgram(VERT, HAL_EXTRACT_FRAG)
        halBlurProg = createProgram(VERT, HAL_BLUR_FRAG)
        finishProg = createProgram(VERT, FINISH_FRAG)
        cacheLocations()

        quad = makeQuad()
        val a = createHalFbo(HAL_W, HAL_H)
        halFboA = a.first; halTexA = a.second
        val b = createHalFbo(HAL_W, HAL_H)
        halFboB = b.first; halTexB = b.second

        grainTexId = createGrainTexture(256)
        ensureLut(FilmCatalog.base.first())
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = max(1, width)
        viewHeight = max(1, height)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        val st = surfaceTexture ?: return
        try { st.updateTexImage() } catch (_: Throwable) { return }

        // 1) Transformación del SurfaceTexture (crop / flip del buffer OES) en CADA frame.
        //    Sin esto el samplerExternalOES lee coordenadas equivocadas y la imagen sale girada.
        st.getTransformMatrix(stMatrix)
        updateOrientationTransform()

        val f = film
        ensureLut(f)

        // Pass 1: Extract highlights > uHalThr in linear space -> 180x120 FBO A
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, halFboA)
        GLES30.glViewport(0, 0, HAL_W, HAL_H)
        GLES30.glUseProgram(halExtractProg)
        bindVertexUniforms(vuExtract)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES30.glUniform1i(uExtTex, 0)
        GLES30.glUniform1f(uExtThr, f.halThr)
        drawQuad()

        // Pass 2: Horizontal separable blur [1 2 1]/4 -> 180x120 FBO B
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, halFboB)
        GLES30.glUseProgram(halBlurProg)
        bindVertexUniforms(vuBlur)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, halTexA)
        GLES30.glUniform1i(uBlurTex, 0)
        GLES30.glUniform2f(uBlurDir, 1f / HAL_W, 0f)
        drawQuad()

        // Pass 3: Vertical separable blur [1 2 1]/4 -> 180x120 FBO A
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, halFboA)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, halTexB)
        GLES30.glUniform2f(uBlurDir, 0f, 1f / HAL_H)
        drawQuad()

        // Pass 4: Finish pass (linear -> exposure -> halation -> photo curve / LUT / parametric -> grain -> sRGB)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewWidth, viewHeight)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(finishProg)
        bindVertexUniforms(vuFinish)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES30.glUniform1i(uFinTex, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexId)
        GLES30.glUniform1i(uFinLut, 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, grainTexId)
        GLES30.glUniform1i(uFinGrain, 2)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, halTexA)
        GLES30.glUniform1i(uFinHal, 3)

        GLES30.glUniform2f(uFinRes, viewWidth.toFloat(), viewHeight.toFloat())
        GLES30.glUniform1f(uFinIntensity, intensity.coerceIn(0f, 1f))
        GLES30.glUniform1f(uFinFrame, (frame % 1024).toFloat())
        GLES30.glUniform1i(uFinUseLut, if (f.isLut && !currentLutIsNeutral) 1 else 0)
        GLES30.glUniform1f(uFinLutSize, currentLutSize.toFloat())
        GLES30.glUniform1f(uFinEv, f.ev)
        GLES30.glUniform1f(uFinSat, f.sat)
        GLES30.glUniform3f(uFinContrast, f.contrast[0], f.contrast[1], f.contrast[2])
        GLES30.glUniform3f(uFinPivot, f.pivot[0], f.pivot[1], f.pivot[2])
        GLES30.glUniform3f(uFinBlack, f.black[0], f.black[1], f.black[2])
        GLES30.glUniform3f(uFinWhite, f.white[0], f.white[1], f.white[2])

        val mono = f.mono
        GLES30.glUniform1i(uFinUseMono, if (mono != null || f.kind == FilmKind.BW) 1 else 0)
        val m = mono ?: floatArrayOf(0.30f, 0.59f, 0.11f)
        GLES30.glUniform3f(uFinMono, m[0], m[1], m[2])

        GLES30.glUniform1f(uFinHalation, f.halation)
        GLES30.glUniform3f(uFinHalTint, f.halTint[0], f.halTint[1], f.halTint[2])
        GLES30.glUniform1f(uFinGrainAmt, f.grainAmount())
        GLES30.glUniform1f(uFinGrainSize, f.grainSizePxFactor())
        GLES30.glUniform1i(uFinGrainEnabled, if (grainEnabled) 1 else 0)

        val hues = f.hues.take(4)
        GLES30.glUniform1i(uFinHueCount, hues.size)
        val hueVecs = FloatArray(16)
        for (i in hues.indices) {
            hueVecs[i * 4 + 0] = hues[i].from.toFloat()
            hueVecs[i * 4 + 1] = hues[i].to.toFloat()
            hueVecs[i * 4 + 2] = hues[i].amount
            hueVecs[i * 4 + 3] = hues[i].chroma
        }
        GLES30.glUniform4fv(uFinHueParams, 4, hueVecs, 0)

        drawQuad()
        frame++
    }

    private fun drawQuad() {
        quad.position(0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quad)
        quad.position(2)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quad)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    /**
     * Rotación "enderezada" en sentido horario según SENSOR_ORIENTATION y el display actual.
     * El sensor casi siempre reporta 90° (retrato): hay que girar 90° horario para que el
     * visor quede vertical. Para cámaras frontales se resta la rotación del display.
     */
    private fun uprightRotationDeg(): Int {
        val rel = if (lensMirrored) sensorOrientationDeg + displayRotationDeg else sensorOrientationDeg - displayRotationDeg
        return ((rel % 360) + 360) % 360
    }

    /**
     * Compone la compensación de orientación (una sola vez) y la escala de aspecto.
     * La rotación se aplica a la GEOMETRÍA, nunca al contenedor: GLSurfaceView no rota
     * por sí mismo, así que no existe doble rotación.
     */
    private fun updateOrientationTransform() {
        // Rotación de -90° (girada a la izquierda) confirmada por el usuario
        val cw = (uprightRotationDeg() - 90 + 360) % 360
        // Rotar la geometría en NDC gira el contenido en sentido antihorario en pantalla.
        val ccw = (360 - cw) % 360
        Matrix.setRotateM(rotateMatrix, 0, ccw.toFloat(), 0f, 0f, 1f)
        if (lensMirrored) Matrix.scaleM(rotateMatrix, 0, -1f, 1f, 1f)

        // Tamaño aparente de la imagen ya orientada.
        val swapped = cw % 180 != 0
        val imgW = if (swapped) bufferHeight else bufferWidth
        val imgH = if (swapped) bufferWidth else bufferHeight
        val imgAspect = imgW.toFloat() / imgH.toFloat()
        val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()

        // Recorte central (cover): conserva la relación de aspecto sin bandas negras.
        var sx = 1f
        var sy = 1f
        if (imgAspect > viewAspect) {
            sx = imgAspect / viewAspect
        } else {
            sy = viewAspect / imgAspect
        }
        aspectScale[0] = sx
        aspectScale[1] = sy
    }

    private fun bindVertexUniforms(u: VertexUniforms) {
        if (u.st >= 0) GLES30.glUniformMatrix4fv(u.st, 1, false, stMatrix, 0)
        if (u.rot >= 0) GLES30.glUniformMatrix4fv(u.rot, 1, false, rotateMatrix, 0)
        if (u.scale >= 0) GLES30.glUniform2f(u.scale, aspectScale[0], aspectScale[1])
    }

    private fun vertexUniformsOf(program: Int) = VertexUniforms(
        GLES30.glGetUniformLocation(program, "uSTMatrix"),
        GLES30.glGetUniformLocation(program, "uRotMatrix"),
        GLES30.glGetUniformLocation(program, "uAspectScale")
    )

    private fun ensureLut(f: Film) {
        val key = f.key
        if (key == currentLutKey) return
        val cube = tryLoadCube(f)
        if (cube != null) {
            lutTexId = createLut3DTexture(cube, lutTexId)
            currentLutSize = cube.size
            currentLutIsNeutral = false
        } else {
            if (lutTexId == 0 || !currentLutIsNeutral) {
                lutTexId = createNeutralLut(lutTexId)
            }
            currentLutSize = 17
            currentLutIsNeutral = true
        }
        currentLutKey = key
    }

    private fun tryLoadCube(f: Film): CubeLut? {
        val asset = f.lutAsset ?: return null
        return try {
            context.assets.open(asset).bufferedReader().use { CubeParser.parse(it.readText()) }
        } catch (t: Throwable) {
            Log.w("FilmRenderer", "LUT missing for ${f.key}: $asset (${t.message})")
            null
        }
    }

    private fun cacheLocations() {
        vuExtract = vertexUniformsOf(halExtractProg)
        vuBlur = vertexUniformsOf(halBlurProg)
        vuFinish = vertexUniformsOf(finishProg)

        uExtTex = GLES30.glGetUniformLocation(halExtractProg, "uTex")
        uExtThr = GLES30.glGetUniformLocation(halExtractProg, "uHalThr")

        uBlurTex = GLES30.glGetUniformLocation(halBlurProg, "uTex")
        uBlurDir = GLES30.glGetUniformLocation(halBlurProg, "uDir")

        uFinTex = GLES30.glGetUniformLocation(finishProg, "uTex")
        uFinHal = GLES30.glGetUniformLocation(finishProg, "uHalTex")
        uFinLut = GLES30.glGetUniformLocation(finishProg, "uLut")
        uFinGrain = GLES30.glGetUniformLocation(finishProg, "uGrainTex")
        uFinRes = GLES30.glGetUniformLocation(finishProg, "uResolution")
        uFinIntensity = GLES30.glGetUniformLocation(finishProg, "uIntensity")
        uFinFrame = GLES30.glGetUniformLocation(finishProg, "uFrame")
        uFinUseLut = GLES30.glGetUniformLocation(finishProg, "uUseLut")
        uFinLutSize = GLES30.glGetUniformLocation(finishProg, "uLutSize")
        uFinEv = GLES30.glGetUniformLocation(finishProg, "uEv")
        uFinSat = GLES30.glGetUniformLocation(finishProg, "uSat")
        uFinContrast = GLES30.glGetUniformLocation(finishProg, "uContrast")
        uFinPivot = GLES30.glGetUniformLocation(finishProg, "uPivot")
        uFinBlack = GLES30.glGetUniformLocation(finishProg, "uBlack")
        uFinWhite = GLES30.glGetUniformLocation(finishProg, "uWhite")
        uFinMono = GLES30.glGetUniformLocation(finishProg, "uMono")
        uFinUseMono = GLES30.glGetUniformLocation(finishProg, "uUseMono")
        uFinHalation = GLES30.glGetUniformLocation(finishProg, "uHalation")
        uFinHalTint = GLES30.glGetUniformLocation(finishProg, "uHalTint")
        uFinGrainAmt = GLES30.glGetUniformLocation(finishProg, "uGrainAmt")
        uFinGrainSize = GLES30.glGetUniformLocation(finishProg, "uGrainSize")
        uFinGrainEnabled = GLES30.glGetUniformLocation(finishProg, "uGrainEnabled")
        uFinHueCount = GLES30.glGetUniformLocation(finishProg, "uHueCount")
        uFinHueParams = GLES30.glGetUniformLocation(finishProg, "uHueParams")
    }

    private fun makeQuad(): FloatBuffer {
        val data = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )
        return ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data); position(0)
        }
    }

    companion object {
        const val HAL_W = 180
        const val HAL_H = 120

        private const val VERT = """
#version 300 es
layout(location=0) in vec2 aPos;
layout(location=1) in vec2 aUv;
uniform mat4 uSTMatrix;      // transformación del SurfaceTexture (crop/flip del buffer OES)
uniform mat4 uRotMatrix;     // compensación explícita de SENSOR_ORIENTATION (una sola vez)
uniform vec2 uAspectScale;   // corrección de relación de aspecto en NDC
out vec2 vUv;                // coordenada de muestreo de la cámara
out vec2 vScr;               // coordenada de pantalla (FBO de halación / viñeteado)
void main(){
  // 1) Coordenada de textura de la cámara: SIEMPRE pasa por la matriz del SurfaceTexture.
  vUv = (uSTMatrix * vec4(aUv, 0.0, 1.0)).xy;
  // 2) Posición: rotación de orientación + aspecto aplicado una única vez.
  vec2 pos = (uRotMatrix * vec4(aPos, 0.0, 1.0)).xy;
  gl_Position = vec4(pos * uAspectScale, 0.0, 1.0);
  vScr = aPos * 0.5 + 0.5;
}
"""

        private const val HAL_EXTRACT_FRAG = """
#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
in vec2 vUv;
out vec4 outColor;
uniform samplerExternalOES uTex;
uniform float uHalThr;

vec3 srgbToLinear(vec3 c) {
  vec3 lo = c / 12.92;
  vec3 hi = pow((c + 0.055) / 1.055, vec3(2.4));
  return mix(lo, hi, step(vec3(0.04045), c));
}
float luma709(vec3 c) { return dot(c, vec3(0.2126729, 0.7151522, 0.0721750)); }

void main() {
  vec3 src = clamp(texture(uTex, vUv).rgb, 0.0, 1.0);
  vec3 lin = srgbToLinear(src);
  float own = max(luma709(lin) - uHalThr, 0.0);
  // Escala x4 en RGBA8 para preservar precision en altas luces
  float encoded = clamp(own * 4.0, 0.0, 1.0);
  outColor = vec4(encoded, encoded, encoded, 1.0);
}
"""

        private const val HAL_BLUR_FRAG = """
#version 300 es
precision highp float;
in vec2 vUv;
in vec2 vScr;
out vec4 outColor;
uniform sampler2D uTex;
uniform vec2 uDir;

void main() {
  // Kernel separable [1 2 1] / 4 con clamp
  // Se muestrea por posición de pantalla: el FBO de halación está en espacio de clip,
  // no en espacio de textura de la cámara (que va rotado por aUv).
  float c0 = texture(uTex, clamp(vScr - uDir, 0.0, 1.0)).r;
  float c1 = texture(uTex, vScr).r;
  float c2 = texture(uTex, clamp(vScr + uDir, 0.0, 1.0)).r;
  float v = clamp((c0 + 2.0 * c1 + c2) * 0.25, 0.0, 1.0);
  outColor = vec4(v, v, v, 1.0);
}
"""

        private const val FINISH_FRAG = """
#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
precision highp sampler3D;
in vec2 vUv;
in vec2 vScr;
out vec4 outColor;

uniform samplerExternalOES uTex;
uniform sampler2D uHalTex;
uniform sampler3D uLut;
uniform sampler2D uGrainTex;

uniform vec2 uResolution;
uniform float uIntensity;
uniform float uFrame;
uniform int uUseLut;
uniform float uLutSize;

uniform float uEv;
uniform float uSat;
uniform vec3 uContrast;
uniform vec3 uPivot;
uniform vec3 uBlack;
uniform vec3 uWhite;
uniform vec3 uMono;
uniform int uUseMono;

uniform float uHalation;
uniform vec3 uHalTint;

uniform float uGrainAmt;
uniform float uGrainSize;
uniform int uGrainEnabled;

uniform int uHueCount;
uniform vec4 uHueParams[4]; // x=fromIdx, y=toIdx, z=amount, w=chroma

const float PHOTO_PIVOT = 0.11;
const float GRAIN_GAIN = 1.7320508; // sqrt(3)

vec3 srgbToLinear(vec3 c) {
  vec3 lo = c / 12.92;
  vec3 hi = pow((c + 0.055) / 1.055, vec3(2.4));
  return mix(lo, hi, step(vec3(0.04045), c));
}

float luma709(vec3 c) { return dot(c, vec3(0.2126729, 0.7151522, 0.0721750)); }

// Curva logistica "photo" de mfilm (lut.py / photocurve.py) con pivote 0.11
float photoCurve(float x) {
  float s = log2(max(x, 1e-6) / PHOTO_PIVOT);
  float y0 = 1.055 * pow(PHOTO_PIVOT, 1.0 / 2.4) - 0.055;
  float c0 = log(y0 / (1.0 - y0)); // -0.5504406
  float y = c0 + 0.7155 * s + 0.0256 * s * s + 0.0104 * s * s * s;
  return 1.0 / (1.0 + exp(-y));
}

vec3 photoEncode(vec3 lin) {
  return vec3(photoCurve(lin.r), photoCurve(lin.g), photoCurve(lin.b));
}

// Curva logistica parametrica en log2(x/0.18) de mfilm (fos_dev.c §3.3)
vec3 parametricCurve(vec3 lin) {
  vec3 s = log2(max(lin, vec3(1e-5)) / 0.18);
  vec3 span = max(uWhite - uBlack, vec3(0.05));
  vec3 k = 4.0 * uContrast / span;
  vec3 sig = 1.0 / (1.0 + exp(-k * (s - uPivot)));
  return clamp(mix(uBlack, uWhite, sig), 0.0, 1.0);
}

float hueAngleDeg(int idx) {
  if (idx == 0) return 0.0;    // red
  if (idx == 1) return 30.0;   // orange
  if (idx == 2) return 60.0;   // yellow
  if (idx == 3) return 120.0;  // green
  if (idx == 4) return 180.0;  // cyan
  if (idx == 5) return 240.0;  // blue
  return 300.0;                // magenta
}

vec3 rgbToHsl(vec3 c) {
  float mx = max(c.r, max(c.g, c.b));
  float mn = min(c.r, min(c.g, c.b));
  float d = mx - mn;
  float l = 0.5 * (mx + mn);
  float s = (d < 1e-5) ? 0.0 : d / (1.0 - abs(2.0 * l - 1.0));
  float h = 0.0;
  if (d >= 1e-5) {
    if (mx == c.r) h = mod((c.g - c.b) / d, 6.0);
    else if (mx == c.g) h = (c.b - c.r) / d + 2.0;
    else h = (c.r - c.g) / d + 4.0;
    h *= 60.0;
    if (h < 0.0) h += 360.0;
  }
  return vec3(h, s, l);
}

float hue2rgb(float p, float q, float t) {
  if (t < 0.0) t += 1.0;
  if (t > 1.0) t -= 1.0;
  if (t < 1.0 / 6.0) return p + (q - p) * 6.0 * t;
  if (t < 0.5) return q;
  if (t < 2.0 / 3.0) return p + (q - p) * (2.0 / 3.0 - t) * 6.0;
  return p;
}

vec3 hslToRgb(vec3 hsl) {
  float h = hsl.x / 360.0;
  float s = clamp(hsl.y, 0.0, 1.0);
  float l = clamp(hsl.z, 0.0, 1.0);
  if (s < 1e-5) return vec3(l);
  float q = (l < 0.5) ? l * (1.0 + s) : (l + s - l * s);
  float p = 2.0 * l - q;
  return vec3(hue2rgb(p, q, h + 1.0/3.0), hue2rgb(p, q, h), hue2rgb(p, q, h - 1.0/3.0));
}

vec3 applyHueShifts(vec3 lin) {
  if (uHueCount <= 0) return lin;
  vec3 hsl = rgbToHsl(clamp(lin, 0.0, 1.0));
  for (int i = 0; i < 4; i++) {
    if (i >= uHueCount) break;
    float fromH = hueAngleDeg(int(uHueParams[i].x + 0.5));
    float toH = hueAngleDeg(int(uHueParams[i].y + 0.5));
    float amt = uHueParams[i].z;
    float chroma = uHueParams[i].w;
    float diff = abs(mod(hsl.x - fromH + 180.0, 360.0) - 180.0);
    float w = max(0.0, 1.0 - diff / 45.0) * hsl.y;
    if (w > 0.001) {
      float delta = mod(toH - fromH + 180.0, 360.0) - 180.0;
      hsl.x = mod(hsl.x + delta * amt * w + 360.0, 360.0);
      hsl.y = clamp(hsl.y * mix(1.0, chroma, w), 0.0, 1.0);
    }
  }
  return hslToRgb(hsl);
}

void main() {
  vec2 uv = vUv;                 // muestreo de la cámara (ya rotado por uSTMatrix)
  vec2 scr = vScr;               // espacio de pantalla / FBO de halación
  vec3 src = clamp(texture(uTex, uv).rgb, 0.0, 1.0);

  // 1. Entrada a lineal de escena
  vec3 lin = srgbToLinear(src);

  // 2. Viñeteado optico en lineal: 1 - 0.12 * r^2 (siempre centrado en pantalla)
  vec2 centered = scr * 2.0 - 1.0;
  float r2 = dot(centered, centered) * 0.5;
  lin *= (1.0 - 0.12 * r2);

  // 3. Exposicion en pasos (lineal)
  lin *= pow(2.0, uEv);

  // 4. Halacion (blur 180x120 [1 2 1]/4) en lineal
  float glow = texture(uHalTex, scr).r * 0.25; // deshace escala x4
  lin += glow * uHalation * uHalTint;

  // 5. Color / Curva
  vec3 graded;
  if (uUseLut == 1) {
    vec3 photo = photoEncode(lin);
    vec3 lutCoord = (clamp(photo, 0.0, 1.0) * (uLutSize - 1.0) + 0.5) / uLutSize;
    graded = texture(uLut, lutCoord).rgb;
  } else {
    float l = luma709(lin);
    vec3 c = mix(vec3(l), lin, uSat);
    c = applyHueShifts(c);
    if (uUseMono == 1) {
      float m = dot(c, uMono / max(uMono.r + uMono.g + uMono.b, 1e-5));
      c = vec3(m);
    }
    graded = parametricCurve(c);
  }

  // 6. Grano procedural correlado (0.65 / 0.24 / 0.09 / 0.02)
  if (uGrainEnabled == 1 && uGrainAmt > 0.0001) {
    float shortSide = min(uResolution.x, uResolution.y);
    float stepPx = clamp(uGrainSize * shortSide / 3648.0, 0.35, 1.5);
    vec2 px = gl_FragCoord.xy + vec2(uFrame * 17.0, uFrame * 31.0);

    float n0 = texture(uGrainTex, fract(px / 256.0)).r - 0.5;
    float n1 = texture(uGrainTex, fract((px - vec2(stepPx, 0.0)) / 256.0)).r - 0.5;
    float n2 = texture(uGrainTex, fract((px - vec2(stepPx * 2.0, 0.0)) / 256.0)).r - 0.5;
    float n3 = texture(uGrainTex, fract((px - vec2(stepPx * 3.0, 0.0)) / 256.0)).r - 0.5;
    float nv = texture(uGrainTex, fract((px - vec2(0.0, stepPx)) / 256.0)).r - 0.5;

    float hCorr = n0 * 0.65 + n1 * 0.24 + n2 * 0.09 + n3 * 0.02;
    float g = (hCorr + nv * 0.70710678) / 1.2247449;

    float l = luma709(clamp(graded, 0.0, 1.0));
    float midWeight = clamp(l * (1.0 - l) / 0.25, 0.0, 1.0);
    graded += g * uGrainAmt * midWeight * GRAIN_GAIN;
  }

  vec3 outRgb = mix(src, clamp(graded, 0.0, 1.0), clamp(uIntensity, 0.0, 1.0));
  outColor = vec4(outRgb, 1.0);
}
"""

        fun createOesTexture(): Int {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            return ids[0]
        }

        private fun createHalFbo(w: Int, h: Int): Pair<Int, Int> {
            val tex = IntArray(1)
            GLES30.glGenTextures(1, tex, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)

            val fbo = IntArray(1)
            GLES30.glGenFramebuffers(1, fbo, 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex[0], 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            return fbo[0] to tex[0]
        }

        fun createProgram(vs: String, fs: String): Int {
            val v = compile(GLES30.GL_VERTEX_SHADER, vs)
            val f = compile(GLES30.GL_FRAGMENT_SHADER, fs)
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, v)
            GLES30.glAttachShader(p, f)
            GLES30.glLinkProgram(p)
            val ok = IntArray(1)
            GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
            if (ok[0] == 0) {
                val err = GLES30.glGetProgramInfoLog(p)
                GLES30.glDeleteProgram(p)
                throw RuntimeException("GL link failed: $err")
            }
            GLES30.glDeleteShader(v); GLES30.glDeleteShader(f)
            return p
        }

        private fun compile(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, src)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                val err = GLES30.glGetShaderInfoLog(s)
                GLES30.glDeleteShader(s)
                throw RuntimeException("GL compile failed: $err")
            }
            return s
        }

        fun createNeutralLut(existing: Int = 0): Int {
            val n = 17
            val data = ByteArray(n * n * n * 3)
            var i = 0
            for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
                data[i++] = ((r * 255f / (n - 1)).toInt().coerceIn(0, 255)).toByte()
                data[i++] = ((g * 255f / (n - 1)).toInt().coerceIn(0, 255)).toByte()
                data[i++] = ((b * 255f / (n - 1)).toInt().coerceIn(0, 255)).toByte()
            }
            return uploadLut3D(existing, n, ByteBuffer.wrap(data))
        }

        fun createLut3DTexture(cube: CubeLut, existing: Int = 0): Int {
            val n = cube.size
            // .cube ordena R mas rapido (b -> g -> r), igual que glTexImage3D (z=B, y=G, x=R)
            val buf = ByteBuffer.allocateDirect(n * n * n * 3).order(ByteOrder.nativeOrder())
            for (i in 0 until n * n * n * 3) {
                buf.put((cube.data[i] * 255f).toInt().coerceIn(0, 255).toByte())
            }
            buf.position(0)
            return uploadLut3D(existing, n, buf)
        }

        private fun uploadLut3D(existing: Int, n: Int, data: ByteBuffer): Int {
            val id = if (existing != 0) existing else {
                val ids = IntArray(1); GLES30.glGenTextures(1, ids, 0); ids[0]
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, id)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB8, n, n, n, 0, GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, data)
            return id
        }

        fun createGrainTexture(size: Int): Int {
            val rnd = java.util.Random(12345L)
            val data = ByteBuffer.allocateDirect(size * size).order(ByteOrder.nativeOrder())
            for (i in 0 until size * size) data.put((rnd.nextInt(256)).toByte())
            data.position(0)
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, size, size, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, data)
            return ids[0]
        }
    }
}

data class CubeLut(val size: Int, val data: FloatArray)

object CubeParser {
    fun parse(text: String): CubeLut {
        var size = 0
        val vals = ArrayList<Float>(33 * 33 * 33 * 3)
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith('#')) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0].uppercase()) {
                "TITLE", "DOMAIN_MIN", "DOMAIN_MAX" -> return@forEach
                "LUT_3D_SIZE" -> { size = parts.getOrNull(1)?.toIntOrNull() ?: 0; return@forEach }
                "LUT_1D_SIZE" -> throw IllegalArgumentException("1D LUT not supported")
            }
            if (parts.size >= 3) {
                val r = parts[0].toFloatOrNull() ?: return@forEach
                val g = parts[1].toFloatOrNull() ?: return@forEach
                val b = parts[2].toFloatOrNull() ?: return@forEach
                vals.add(r); vals.add(g); vals.add(b)
            }
        }
        if (size <= 0) {
            val n = Math.round(Math.cbrt((vals.size / 3).toDouble())).toInt()
            size = max(2, n)
        }
        val expected = size * size * size * 3
        if (vals.size < expected) throw IllegalArgumentException("LUT incomplete: ${vals.size} < $expected")
        return CubeLut(size, vals.take(expected).toFloatArray())
    }
}
