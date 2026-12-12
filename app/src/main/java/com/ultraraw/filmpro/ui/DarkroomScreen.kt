package com.ultraraw.filmpro.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultraraw.filmpro.film.DarkroomDeveloper
import com.ultraraw.filmpro.film.DngEntry
import com.ultraraw.filmpro.film.Film
import com.ultraraw.filmpro.film.FilmCatalog
import com.ultraraw.filmpro.film.FilmKind
import com.ultraraw.filmpro.ui.theme.Accent
import com.ultraraw.filmpro.ui.theme.AccentDim
import com.ultraraw.filmpro.ui.theme.TextDim
import com.ultraraw.filmpro.ui.theme.TextWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DarkroomScreen(
    images: List<DngEntry>,
    initialFilm: Film,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeFilm by remember { mutableStateOf(initialFilm) }
    var activeCategory by remember { mutableStateOf(initialFilm.kind) }
    var grainEnabled by remember { mutableStateOf(true) }

    // Mapa uri -> Bitmap revelado (miniatura de hoja de contactos)
    val developedThumbs = remember { mutableStateMapOf<String, Bitmap>() }
    val rawThumbs = remember { mutableStateMapOf<String, Bitmap>() }
    var developingAll by remember { mutableStateOf(false) }

    // Frame seleccionado para vista Lupa / Revelado completo
    var selectedEntry by remember { mutableStateOf<DngEntry?>(null) }

    // Cargar miniaturas RAW en segundo plano
    LaunchedEffect(images) {
        withContext(Dispatchers.IO) {
            images.forEach { entry ->
                val key = entry.uri.toString()
                if (!rawThumbs.containsKey(key)) {
                    DarkroomDeveloper.loadDngBitmap(context, entry.uri, 360)?.let { bmp ->
                        withContext(Dispatchers.Main) { rawThumbs[key] = bmp }
                    }
                }
            }
        }
    }

    if (selectedEntry != null) {
        DarkroomLoupeView(
            entry = selectedEntry!!,
            film = activeFilm,
            grainEnabled = grainEnabled,
            onFilmChange = { activeFilm = it },
            onToggleGrain = { grainEnabled = !grainEnabled },
            onBack = { selectedEntry = null }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0907))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        // Cabecera Cuarto Oscuro
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column {
                Text("Cuarto Oscuro", color = Accent, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Hoja de contactos · ${images.size} negativos DNG",
                    color = TextDim,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (developingAll) Color(0xFF332600) else Color(0xFF2A1F00))
                    .border(1.dp, AccentDim, RoundedCornerShape(8.dp))
                    .clickable(enabled = !developingAll && images.isNotEmpty()) {
                        developingAll = true
                        scope.launch {
                            withContext(Dispatchers.Default) {
                                images.forEach { entry ->
                                    val key = entry.uri.toString()
                                    val raw = rawThumbs[key]
                                        ?: DarkroomDeveloper.loadDngBitmap(context, entry.uri, 360)
                                    if (raw != null) {
                                        val dev = DarkroomDeveloper.develop(context, raw, activeFilm, grainEnabled)
                                        withContext(Dispatchers.Main) {
                                            rawThumbs[key] = raw
                                            developedThumbs[key] = dev
                                        }
                                    }
                                }
                            }
                            developingAll = false
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    if (developingAll) "REVELANDO..." else "REVELAR HOJA",
                    color = Accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2B2B2B))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("CERRAR", color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Selector compacto de pelicula para la hoja de contactos
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilmKind.entries.forEach { k ->
                val active = k == activeCategory
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) Color(0xFF3A3200) else Color(0xFF1E1D1A))
                        .border(1.dp, if (active) Accent else Color(0xFF38352F), RoundedCornerShape(8.dp))
                        .clickable { activeCategory = k }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(k.label, color = if (active) Accent else TextDim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (grainEnabled) Accent else Color(0xFF282828))
                    .clickable { grainEnabled = !grainEnabled }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("GRANO", color = if (grainEnabled) Color.Black else TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyRow {
            items(FilmCatalog.byCategory[activeCategory].orEmpty(), key = { it.key }) { f ->
                val isSel = f.key == activeFilm.key
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) Color(0xFF3A2D00) else Color(0xFF191815))
                        .border(1.dp, if (isSel) Accent else Color(0xFF33302B), RoundedCornerShape(8.dp))
                        .clickable { activeFilm = f }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        "${f.brand} ${f.name}",
                        color = if (isSel) Accent else TextWhite,
                        fontSize = 10.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (images.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No hay DNGs en DCIM/UltraRawFilmPro todavía.",
                    color = TextDim,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(images.size) { idx ->
                    val entry = images[idx]
                    val key = entry.uri.toString()
                    val devBmp = developedThumbs[key]
                    val rawBmp = rawThumbs[key]
                    val frameLabel = "${(idx + 1).toString().padStart(2, '0')}A"

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF141310))
                            .border(
                                1.dp,
                                if (devBmp != null) AccentDim else Color(0xFF2D2A24),
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                if (devBmp == null && rawBmp != null) {
                                    scope.launch {
                                        val dev = withContext(Dispatchers.Default) {
                                            DarkroomDeveloper.develop(context, rawBmp, activeFilm, grainEnabled)
                                        }
                                        developedThumbs[key] = dev
                                    }
                                } else {
                                    selectedEntry = entry
                                }
                            }
                            .padding(6.dp)
                    ) {
                        // Perforaciones de pelicula 35mm superiores
                        SprocketRow(frameLabel = frameLabel, developed = devBmp != null)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFF22170E)),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = devBmp ?: rawBmp
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = entry.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (devBmp == null) {
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .background(Color(0xBB000000), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text("RAW", color = Color(0xFFFFB74D), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Text("DNG", color = Color(0xFFFFCC80), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        SprocketRow(frameLabel = null, developed = devBmp != null)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                entry.name,
                                color = if (devBmp != null) TextWhite else TextDim,
                                fontSize = 8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "LUPA",
                                color = Accent,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { selectedEntry = entry }
                                    .padding(start = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SprocketRow(frameLabel: String?, developed: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(4) {
            Box(
                Modifier
                    .size(width = 8.dp, height = 5.dp)
                    .background(Color(0xFF070706), RoundedCornerShape(1.dp))
            )
        }
        if (frameLabel != null) {
            Text(
                frameLabel,
                color = if (developed) Accent else Color(0xFF9E7B4F),
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        repeat(4) {
            Box(
                Modifier
                    .size(width = 8.dp, height = 5.dp)
                    .background(Color(0xFF070706), RoundedCornerShape(1.dp))
            )
        }
    }
}

@Composable
private fun DarkroomLoupeView(
    entry: DngEntry,
    film: Film,
    grainEnabled: Boolean,
    onFilmChange: (Film) -> Unit,
    onToggleGrain: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawBitmap by remember(entry.uri) { mutableStateOf<Bitmap?>(null) }
    var devBitmap by remember(entry.uri) { mutableStateOf<Bitmap?>(null) }
    var showRaw by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf(film.kind) }

    LaunchedEffect(entry.uri) {
        busy = true
        val loaded = withContext(Dispatchers.IO) {
            DarkroomDeveloper.loadDngBitmap(context, entry.uri, 1440)
        }
        rawBitmap = loaded
        if (loaded != null) {
            devBitmap = withContext(Dispatchers.Default) {
                DarkroomDeveloper.develop(context, loaded, film, grainEnabled)
            }
        }
        busy = false
    }

    LaunchedEffect(film.key, grainEnabled, rawBitmap) {
        val raw = rawBitmap ?: return@LaunchedEffect
        busy = true
        devBitmap = withContext(Dispatchers.Default) {
            DarkroomDeveloper.develop(context, raw, film, grainEnabled)
        }
        busy = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080705))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF282828))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text("VOLVER", color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${film.displayName} · ISO ${film.iso} · ${film.process}", color = Accent, fontSize = 10.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (showRaw) Accent else Color(0xFF252525))
                    .clickable { showRaw = !showRaw }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(if (showRaw) "RAW" else "REVELADO", color = if (showRaw) Color.Black else TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val shown = if (showRaw) rawBitmap else (devBitmap ?: rawBitmap)
            if (shown != null) {
                Image(
                    bitmap = shown.asImageBitmap(),
                    contentDescription = entry.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (busy) {
                Box(
                    Modifier
                        .background(Color(0xAA000000), RoundedCornerShape(10.dp))
                        .padding(14.dp)
                ) {
                    CircularProgressIndicator(color = Accent, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            FilmKind.entries.forEach { k ->
                val active = k == category
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) Color(0xFF3A3200) else Color(0xFF1E1D1A))
                        .border(1.dp, if (active) Accent else Color(0xFF38352F), RoundedCornerShape(8.dp))
                        .clickable { category = k }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(k.label, color = if (active) Accent else TextDim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (grainEnabled) Accent else Color(0xFF282828))
                    .clickable(onClick = onToggleGrain)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("GRANO", color = if (grainEnabled) Color.Black else TextDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyRow {
            items(FilmCatalog.byCategory[category].orEmpty(), key = { it.key }) { f ->
                val isSel = f.key == film.key
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) Color(0xFF3A2D00) else Color(0xFF191815))
                        .border(1.dp, if (isSel) Accent else Color(0xFF33302B), RoundedCornerShape(8.dp))
                        .clickable { onFilmChange(f) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("${f.brand} ${f.name}", color = if (isSel) Accent else TextWhite, fontSize = 10.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (saving || devBitmap == null) Color(0xFF4A3B00) else Accent)
                .clickable(enabled = !saving && devBitmap != null) {
                    val bmp = devBitmap ?: return@clickable
                    saving = true
                    scope.launch {
                        val savedUri = withContext(Dispatchers.IO) {
                            DarkroomDeveloper.saveDevelopedJpeg(context, bmp, film, entry.name)
                        }
                        saving = false
                        val msg = if (savedUri != null) {
                            "JPEG revelado guardado en Pictures/UltraRawFilmPro"
                        } else {
                            "Error al guardar JPEG revelado"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (saving) "EXPORTANDO JPEG..." else "GUARDAR COPIA REVELADA (JPEG)",
                color = Color.Black,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
