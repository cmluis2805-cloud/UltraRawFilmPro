package com.ultraraw.filmpro.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.WindowManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import com.ultraraw.filmpro.ui.CaptureMode
class CameraController(private val context: Context) {

    interface StatusCallback {
        fun onLensesReady(lenses: List<LensInfo>)
        fun onError(message: String)
        fun onSaved(uri: String)
        fun onCaptureState(capturing: Boolean)
    }

    interface RendererSync {
        fun setSensorOrientation(degrees: Int)
        fun setLensMirrored(mirrored: Boolean)
        fun setPreviewBufferSize(width: Int, height: Int)
    }

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val rawSaver = RawDngSaver(context)

    private var statusCallback: StatusCallback? = null
    var rendererSync: RendererSync? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewSurface: Surface? = null
    private var imageReader: ImageReader? = null

    private val backgroundThread = HandlerThread("CameraBackground").apply { start() }
    private val backgroundHandler = Handler(backgroundThread.looper)
    private var sessionExecutor = Executors.newSingleThreadExecutor()

    private var lenses: List<LensInfo> = emptyList()
    private var logicalBackId: String = "0"
    private var currentLensInfo: LensInfo? = null
    private var manualState = ManualState()
    private var isCapturing = false

    private val capturePairLock = Any()
    private val pendingResults = ConcurrentHashMap<Long, TotalCaptureResult>()
    private val pendingImages = ConcurrentHashMap<Long, Image>()

    fun setStatusCallback(callback: StatusCallback) {
        statusCallback = callback
    }

    fun start() {
        try {
            val discovery = LensDiscovery(context).discover()
            lenses = discovery.lenses
            logicalBackId = discovery.logicalBackId
            statusCallback?.onLensesReady(lenses)

            val defaultLens = lenses.firstOrNull { it.type == LensType.WIDE } ?: lenses.firstOrNull()
            if (defaultLens != null) {
                currentLensInfo = defaultLens
            }
        } catch (t: Throwable) {
            statusCallback?.onError("Error descubriendo lentes: ${t.localizedMessage}")
        }
    }

    fun selectLens(lensType: LensType, surfaceTexture: SurfaceTexture) {
        isClosed = false
        closeCamera()
        val target = lenses.firstOrNull { it.type == lensType } ?: lenses.firstOrNull()
        if (target == null) {
            statusCallback?.onError("Lente $lensType no disponible")
            return
        }
        currentLensInfo = target
        openCameraAndCreateSession(target, surfaceTexture)
    }

    fun updateState(state: ManualState) {
        manualState = state
        applyManualParamsToSession()
    }

    @SuppressLint("MissingPermission")
    private fun openCameraAndCreateSession(lensInfo: LensInfo, surfaceTexture: SurfaceTexture) {
        // Mejora crítica 1: Establecer isClosed = false antes de abrir cámara para permitir cambios de lente
        isClosed = false
        
        closeCamera()
        try {
            cameraManager.openCamera(lensInfo.logicalCameraId, safeExecutor(), object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    createCaptureSession(lensInfo, surfaceTexture)
                }
                override fun onDisconnected(camera: CameraDevice) {
                    closeCamera()
                    statusCallback?.onError("Cámara desconectada")
                }
                override fun onError(camera: CameraDevice, error: Int) {
                    closeCamera()
                    statusCallback?.onError("Error de cámara: $error")
                }
            })
        } catch (t: Throwable) {
            statusCallback?.onError("No se pudo abrir cámara: ${t.localizedMessage}")
        }
    }

    @SuppressLint("Recycle")
    private fun createCaptureSession(lensInfo: LensInfo, surfaceTexture: SurfaceTexture) {
        val camera = cameraDevice ?: return
        try {
            val previewSize = getPreferredPreviewSize(lensInfo.characteristics)
            surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
            rendererSync?.setPreviewBufferSize(previewSize.width, previewSize.height)
            rendererSync?.setSensorOrientation(getSensorOrientation(lensInfo))
            rendererSync?.setLensMirrored(false)

            previewSurface = Surface(surfaceTexture)

            val rawSize = lensInfo.sensorSize
            imageReader?.close()
            imageReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2).apply {
                setOnImageAvailableListener({ imReader ->
                    val image = try {
                        imReader.acquireNextImage()
                    } catch (_: Throwable) {
                        null
                    } ?: return@setOnImageAvailableListener

                    val timestamp = image.timestamp
                    val matchingResult = synchronized(capturePairLock) {
                        pendingResults.remove(timestamp) ?: run {
                            pendingImages[timestamp] = image
                            null
                        }
                    }
                    if (matchingResult != null) {
                        saveMatchedRaw(image, matchingResult)
                    }
                }, backgroundHandler)
            }

            val previewConfig = OutputConfiguration(previewSurface!!)
            if (lensInfo.physicalCameraId != lensInfo.logicalCameraId) {
                previewConfig.setPhysicalCameraId(lensInfo.physicalCameraId)
            }

            val rawConfig = OutputConfiguration(imageReader!!.surface)
            if (lensInfo.physicalCameraId != lensInfo.logicalCameraId) {
                rawConfig.setPhysicalCameraId(lensInfo.physicalCameraId)
            }

            val sessionConfig = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                listOf(previewConfig, rawConfig),
                safeExecutor(),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        startPreview(session, lensInfo)
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        statusCallback?.onError("Falló configuración de sesión de cámara")
                    }
                }
            )
            camera.createCaptureSession(sessionConfig)
        } catch (t: Throwable) {
            statusCallback?.onError("Error creando sesión: ${t.localizedMessage}")
        }
    }

    private fun startPreview(session: CameraCaptureSession, lensInfo: LensInfo) {
        try {
            val camera = cameraDevice ?: return
            val requestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface!!)
                if (lensInfo.physicalCameraId != lensInfo.logicalCameraId) {
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                }
            }
            applyManualParams(requestBuilder, lensInfo)
            session.setRepeatingRequest(requestBuilder.build(), null, backgroundHandler)
        } catch (t: Throwable) {
            statusCallback?.onError("Error iniciando preview: ${t.localizedMessage}")
        }
    }

    private fun applyManualParams(builder: CaptureRequest.Builder, lensInfo: LensInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val zoomRange = lensInfo.zoomRatioRange
            val targetZoom = if (zoomRange != null) {
                lensInfo.opticalZoomRatio.coerceIn(zoomRange.lower, zoomRange.upper)
            } else {
                lensInfo.opticalZoomRatio
            }
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, targetZoom)
        }

        if (manualState.isoIndex > 0) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            val iso = ManualParams.ISO_VALUES.getOrElse(manualState.isoIndex) { 100 }
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
        }

        if (manualState.shutterIndex > 0) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            val nanos = ManualParams.SHUTTER_NANOS.getOrElse(manualState.shutterIndex) { 16666667L }
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, nanos)
        }

        if (manualState.evIndex != 0) {
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, manualState.evIndex)
        }

        if (manualState.focusManual) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, manualState.focusDistance * lensInfo.minFocusDistance)
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
        }

        if (manualState.wbManual) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
            val kelvin = ManualParams.KELVIN_VALUES.getOrElse(manualState.kelvinIndex) { 5600 }
            val gain = kelvinToRgbGain(kelvin)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, gain)
        } else {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
        }
    }

    private fun kelvinToRgbGain(kelvin: Int): android.hardware.camera2.params.RggbChannelVector {
        val t = kelvin.toFloat() / 100f
        val r = if (t <= 66f) 1f else (1.29293686f * Math.pow((t - 60f).toDouble(), -0.1332047592)).toFloat().coerceIn(0.5f, 2f)
        val g = if (t <= 66f) (0.3900815787 * Math.log(t.toDouble()) - 0.6318414437).toFloat().coerceIn(0.5f, 2f) else (1.12989086f * Math.pow((t - 60f).toDouble(), -0.0755148492)).toFloat().coerceIn(0.5f, 2f)
        val b = if (t >= 66f) 1f else if (t <= 19f) 0f else (0.543206789 * Math.log((t - 10).toDouble()) - 1.196254089).toFloat().coerceIn(0.5f, 2f)
        return android.hardware.camera2.params.RggbChannelVector(r, g, g, b)
    }

    private fun applyManualParamsToSession() {
        val session = captureSession ?: return
        val lens = currentLensInfo ?: return
        try {
            val camera = cameraDevice ?: return
            val requestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface!!)
            }
            applyManualParams(requestBuilder, lens)
            session.setRepeatingRequest(requestBuilder.build(), null, backgroundHandler)
        } catch (_: Throwable) {}
    }

    fun captureRaw() {
        val session = captureSession ?: return
        val lens = currentLensInfo ?: return
        val camera = cameraDevice ?: return
        val reader = imageReader ?: return
        if (isCapturing) return

        if (manualState.captureMode != CaptureMode.IMAGE_MODE) {
            // TODO: Implement other capture modes
            return
        }

        isCapturing = true
        statusCallback?.onCaptureState(true)

        try {
            val captureBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                addTarget(previewSurface!!)
            }
            applyManualParams(captureBuilder, lens)

            session.capture(captureBuilder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                    super.onCaptureCompleted(session, request, result)
                    val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP)
                    if (timestamp == null) {
                        isCapturing = false
                        statusCallback?.onCaptureState(false)
                        statusCallback?.onError("No hay metadatos para guardar DNG")
                        return
                    }
                    val matchingImage = synchronized(capturePairLock) {
                        pendingImages.remove(timestamp) ?: run {
                            pendingResults[timestamp] = result
                            null
                        }
                    }
                    if (matchingImage != null) {
                        saveMatchedRaw(matchingImage, result)
                    }
                }

                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                    super.onCaptureFailed(session, request, failure)
                    isCapturing = false
                    statusCallback?.onCaptureState(false)
                    statusCallback?.onError("Captura RAW fallida")
                }
            }, backgroundHandler)

        } catch (err: Throwable) {
            isCapturing = false
            statusCallback?.onCaptureState(false)
            statusCallback?.onError("Error al capturar: ${err.localizedMessage}")
        }
    }

    private fun saveMatchedRaw(image: Image, result: TotalCaptureResult) {
        val lens = currentLensInfo
        if (lens == null) {
            try { image.close() } catch (_: Throwable) {}
            isCapturing = false
            statusCallback?.onCaptureState(false)
            statusCallback?.onError("No hay metadatos para guardar DNG")
            return
        }
        try {
            val captureRotation = 270
            val uri = rawSaver.save(image, result, lens.characteristics, captureRotation)
            isCapturing = false
            statusCallback?.onCaptureState(false)
            statusCallback?.onSaved(uri.toString())
        } catch (err: Throwable) {
            isCapturing = false
            statusCallback?.onCaptureState(false)
            statusCallback?.onError("Error guardando DNG: ${err.localizedMessage}")
        } finally {
            try { image.close() } catch (_: Throwable) {}
        }
    }

    fun getDisplayRotationDegrees(): Int {
        val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }
        return when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }

    private fun getSensorOrientation(lensInfo: LensInfo): Int {
        return lensInfo.characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
    }

    private fun getPreferredPreviewSize(characteristics: CameraCharacteristics): android.util.Size {
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java) ?: emptyArray()
        return sizes.firstOrNull { it.width == 1920 && it.height == 1080 }
            ?: sizes.firstOrNull { it.width == 1440 && it.height == 1080 }
            ?: sizes.firstOrNull { it.width == 1280 && it.height == 720 }
            ?: sizes.firstOrNull()
            ?: android.util.Size(1920, 1080)
    }

    // Mejora crítica 1: ExecutorService único, no recrear en safeExecutor()
    private var _sessionExecutor: ExecutorService? = Executors.newSingleThreadExecutor()
    
    private fun safeExecutor(): ExecutorService {
        return _sessionExecutor ?: throw IllegalStateException("CameraController no inicializado")
    }

    // Estado para evitar RejectedExecutionException al cambiar de lente
    @Volatile var isClosed: Boolean = false
    
    fun stop() {
        closeCamera()
        stopBackgroundThread()
    }

    fun release() {
        try {
            _sessionExecutor?.shutdown()
            _sessionExecutor = null
        } catch (_: Throwable) {}
    }

    private fun closeCamera() {
        // Mejora crítica 1: Solo liberar si no está cerrado (evita RejectedExecutionException al cambiar lente)
        if (!isClosed && _sessionExecutor != null) {
            try {
                captureSession?.close()
            } catch (_: Throwable) {}
            captureSession = null
            try {
                cameraDevice?.close()
            } catch (_: Throwable) {}
            cameraDevice = null
            try {
                previewSurface?.release()
            } catch (_: Throwable) {}
            previewSurface = null
            try {
                imageReader?.close()
            } catch (_: Throwable) {}
            imageReader = null
            synchronized(capturePairLock) {
                pendingResults.clear()
                pendingImages.values.forEach { img ->
                    try { img.close() } catch (_: Throwable) {}
                }
                pendingImages.clear()
            }
            isCapturing = false
            
            // Solo cerrar executor en release(), no al cambiar de lente
        }
    }

    private fun stopBackgroundThread() {
        try {
            backgroundThread.quitSafely()
            backgroundThread.join(500)
        } catch (_: Throwable) {}
    }
}
