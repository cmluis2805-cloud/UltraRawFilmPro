package com.ultraraw.filmpro

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.ultraraw.filmpro.camera.*
import com.ultraraw.filmpro.film.FilmCatalog
import com.ultraraw.filmpro.film.FilmRenderer
import com.ultraraw.filmpro.film.RollState
import com.ultraraw.filmpro.film.DngEntry
import com.ultraraw.filmpro.ui.CameraScreen
import com.ultraraw.filmpro.ui.theme.UltraRawFilmProTheme
import com.ultraraw.filmpro.wear.HuaweiFitRemoteController

class MainActivity : ComponentActivity(), CameraController.StatusCallback {

    private lateinit var controller: CameraController
    private lateinit var huaweiRemote: HuaweiFitRemoteController
    private var glRenderer: FilmRenderer? = null
    private var glView: GLSurfaceView? = null
    private var lastOpenedLens: LensType? = null

    private val manualState = mutableStateOf(ManualState())
    private val lensesState = mutableStateOf<List<LensInfo>>(emptyList())
    private val statusState = mutableStateOf("Iniciando...")
    private val capturingState = mutableStateOf(false)
    private val hasPermission = mutableStateOf(false)
    private val selectedFilmState = mutableStateOf(FilmCatalog.base.first())
    private val rollState = mutableStateOf(RollState())
    private val showDarkroom = mutableStateOf(false)
    private val darkroomImages = mutableStateOf<List<DngEntry>>(emptyList())
    private val lastPhotoState = mutableStateOf<DngEntry?>(null)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.CAMERA] == true
        hasPermission.value = ok
        if (ok) startCamera() else statusState.value = "Permiso de cámara denegado"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        controller = CameraController(this)
        controller.setStatusCallback(this)

        huaweiRemote = HuaweiFitRemoteController(
            context = this,
            onCapture = { onCapturePressed() },
            onNextLens = {
                val types = listOf(LensType.ULTRA_WIDE, LensType.WIDE, LensType.TELE_3X, LensType.TELE_10X)
                val currentLens = manualState.value.lens
                val idx = types.indexOf(currentLens)
                val nextType = types[(idx + 1) % types.size]
                manualState.value = manualState.value.copy(lens = nextType)
                selectLens(nextType)
            },
            onToggleTimer = {
                Toast.makeText(this, "Huawei Watch: Temporizador alternado", Toast.LENGTH_SHORT).show()
            }
        )

        setContent {
            UltraRawFilmProTheme {
                val state by manualState
                val lenses by lensesState
                val status by statusState
                val capturing by capturingState
                val granted by hasPermission
                val film by selectedFilmState
                val roll by rollState
                val showDr by showDarkroom
                val darkImgs by darkroomImages
                val lastShot by lastPhotoState

                CameraScreen(
                    state = state,
                    lenses = lenses,
                    status = if (granted) status else "Permiso requerido",
                    capturing = capturing,
                    selectedFilm = film,
                    roll = roll,
                    showDarkroom = showDr,
                    darkroomImages = darkImgs,
                    onStateChange = { newState ->
                        val lensChanged = newState.lens != manualState.value.lens
                        manualState.value = newState
                        if (lensChanged) selectLens(newState.lens) else controller.updateState(newState)
                    },
                    onCapture = { onCapturePressed() },
                    onSelectLens = { lensType ->
                        val newState = manualState.value.copy(lens = lensType)
                        manualState.value = newState
                        selectLens(lensType)
                    },
                    onFilmSelected = { f ->
                        selectedFilmState.value = f
                        glRenderer?.film = f
                        rollState.value = rollState.value.copy(filmKey = f.key)
                    },
                    onToggleGrain = {
                        val next = !manualState.value.grainEnabled
                        manualState.value = manualState.value.copy(grainEnabled = next)
                        glRenderer?.grainEnabled = next
                    },
                    onRollChange = { rollState.value = it },
                    onOpenDarkroom = {
                        darkroomImages.value = loadRecentDngs()
                        showDarkroom.value = true
                    },
                    onCloseDarkroom = { showDarkroom.value = false },
                    lastPhoto = lastShot,
                    preview = { modifier -> CameraPreview(modifier = modifier, granted = granted) }
                )
            }
        }

        checkPermissions()
        lastPhotoState.value = loadRecentDngs().firstOrNull()
    }

    private fun onCapturePressed() {
        val roll = rollState.value
        if (roll.exhausted) {
            Toast.makeText(this, "Carrete lleno. Ve al darkroom o cambia rollo.", Toast.LENGTH_SHORT).show()
            return
        }
        controller.captureRaw()
        if (roll.enabled) {
            rollState.value = roll.copy(used = (roll.used + 1).coerceAtMost(roll.capacity))
        }
    }

    @Composable
    private fun CameraPreview(modifier: Modifier = Modifier, granted: Boolean) {
        if (!granted) {
            Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
                Text("Otorga permiso de cámara para usar UltraRaw Film Pro", color = Color.White)
            }
            return
        }
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    preserveEGLContextOnPause = true
                    val renderer = FilmRenderer(ctx)
                    renderer.film = selectedFilmState.value
                    glRenderer = renderer
                    controller.rendererSync = object : CameraController.RendererSync {
                        override fun setSensorOrientation(degrees: Int) {
                            renderer.setSensorOrientation(degrees)
                        }
                        override fun setLensMirrored(mirrored: Boolean) {
                            renderer.lensMirrored = mirrored
                        }
                        override fun setPreviewBufferSize(width: Int, height: Int) {
                            renderer.setPreviewBufferSize(width, height)
                        }
                    }
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    glView = this
                    post { attachSurfaceWhenReady(renderer, this) }
                }
            },
            update = {
                glRenderer?.film = selectedFilmState.value
                glRenderer?.displayRotationDeg = controller.getDisplayRotationDegrees()
            }
        )
    }

    private fun attachSurfaceWhenReady(renderer: FilmRenderer, view: GLSurfaceView) {
        val st = renderer.surfaceTexture
        if (st == null) {
            view.postDelayed({ attachSurfaceWhenReady(renderer, view) }, 50)
            return
        }
        if (lensesState.value.isEmpty()) {
            view.postDelayed({ attachSurfaceWhenReady(renderer, view) }, 100)
            return
        }
        val lensType = manualState.value.lens
        if (lastOpenedLens == lensType) return
        lastOpenedLens = lensType
        st.setOnFrameAvailableListener { view.requestRender() }
        controller.selectLens(lensType, st)
    }

    private fun selectLens(lensType: LensType) {
        val renderer = glRenderer ?: return
        val st = renderer.surfaceTexture ?: return
        lastOpenedLens = lensType
        controller.selectLens(lensType, st)
    }

    private fun loadRecentDngs(): List<DngEntry> {
        val out = mutableListOf<DngEntry>()
        try {
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.SIZE
            )
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("%UltraRawFilmPro%")
            contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, selection, args, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                while (c.moveToNext() && out.size < 60) {
                    val name = c.getString(nameIdx) ?: ""
                    if (name.endsWith(".dng", true)) {
                        val id = c.getLong(idIdx)
                        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        out.add(DngEntry(uri = uri, name = name, dateAdded = c.getLong(dateIdx), sizeBytes = c.getLong(sizeIdx)))
                    }
                }
            }
        } catch (_: Throwable) {}
        return out
    }

    private fun checkPermissions() {
        val needed = listOf(Manifest.permission.CAMERA)
        val missing = needed.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            hasPermission.value = true
            startCamera()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startCamera() {
        statusState.value = "Escaneando lentes..."
        controller.start()
    }

    override fun onLensesReady(lenses: List<LensInfo>) {
        lensesState.value = lenses
        val names = lenses.joinToString(" ") { it.type.zoomLabel }
        statusState.value = "Lentes: $names"
        val r = glRenderer
        val v = glView
        if (r != null && v != null) attachSurfaceWhenReady(r, v)
    }

    override fun onError(message: String) {
        statusState.value = message
        capturingState.value = false
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onSaved(uri: String) {
        statusState.value = "DNG guardado"
        capturingState.value = false
        lastPhotoState.value = loadRecentDngs().firstOrNull()
        Toast.makeText(this, "RAW DNG guardado", Toast.LENGTH_SHORT).show()
    }

    override fun onCaptureState(capturing: Boolean) {
        capturingState.value = capturing
        if (capturing) statusState.value = "Capturando RAW..."
    }

    override fun onResume() {
        super.onResume()
        glView?.onResume()
        huaweiRemote.start()
    }

    override fun onPause() {
        huaweiRemote.stop()
        glView?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        controller.stop()
        super.onDestroy()
    }
}
