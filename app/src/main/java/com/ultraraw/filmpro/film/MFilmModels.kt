package com.ultraraw.filmpro.film

import androidx.compose.ui.graphics.Color

enum class FilmCategory(val label: String) {
    COLOUR("COLOUR"),
    SLIDE("SLIDE"),
    BW("B&W"),
    CINE("CINE")
}

enum class FilmProcess(val label: String) {
    C41("C-41"),
    E6("E-6"),
    BW("B&W"),
    ECN2("ECN-2")
}

data class MFilmStock(
    val key: String,
    val brand: String,
    val name: String,
    val tagline: String,
    val category: FilmCategory,
    val process: FilmProcess,
    val nativeIso: Int,
    val canisterPrimaryColor: Color,
    val canisterAccentColor: Color,
    val canisterTextColor: Color,
    val cubeAsset: String? = null
) {
    val displayName: String get() = "$brand $name".trim()
}

object MFilmCatalog {
    val stocks: List<MFilmStock> = FilmCatalog.all.map { film ->
        val cat = when (film.kind) {
            FilmKind.SLIDE, FilmKind.XPRO -> FilmCategory.SLIDE
            FilmKind.BW -> FilmCategory.BW
            FilmKind.CINE -> FilmCategory.CINE
            else -> FilmCategory.COLOUR
        }
        val proc = when (film.kind) {
            FilmKind.SLIDE, FilmKind.XPRO -> FilmProcess.E6
            FilmKind.BW -> FilmProcess.BW
            FilmKind.CINE -> FilmProcess.ECN2
            else -> FilmProcess.C41
        }
        val (primary, accent, text) = canisterColorsFor(film)
        MFilmStock(
            key = film.key,
            brand = film.brand.uppercase(),
            name = film.name,
            tagline = tagLineFor(film.key),
            category = cat,
            process = proc,
            nativeIso = film.iso,
            canisterPrimaryColor = primary,
            canisterAccentColor = accent,
            canisterTextColor = text,
            cubeAsset = film.lutAsset
        )
    }

    fun find(key: String): MFilmStock = stocks.firstOrNull { it.key == key } ?: stocks.first()

    private fun canisterColorsFor(film: Film): Triple<Color, Color, Color> {
        val k = film.key.lowercase()
        val b = film.brand.lowercase()
        return when {
            k.contains("portra") -> Triple(Color(0xFFF4D06F), Color(0xFFC29B38), Color.Black)
            k.contains("gold") -> Triple(Color(0xFFF6C931), Color(0xFFD32F2F), Color.Black)
            k.contains("ektar") -> Triple(Color(0xFFD32F2F), Color(0xFFFFD600), Color.White)
            k.contains("cinestill") -> Triple(Color(0xFF26C6DA), Color(0xFF0D47A1), Color.Black)
            k.contains("velvia") || k.contains("provia") || k.contains("astia") -> Triple(Color(0xFF4CAF50), Color(0xFF1B5E20), Color.White)
            k.contains("tmax") || k.contains("delta") || k.contains("hp5") || k.contains("trix") || k.contains("acros") || film.kind == FilmKind.BW ->
                Triple(Color(0xFF1F1F1F), Color(0xFFCCCCCC), Color.White)
            b.contains("fuji") -> Triple(Color(0xFF2E7D32), Color(0xFFFFD600), Color.White)
            b.contains("agfa") -> Triple(Color(0xFFE64A19), Color(0xFFFFD600), Color.White)
            b.contains("ilford") -> Triple(Color(0xFF121212), Color(0xFFEEEEEE), Color.White)
            b.contains("rollei") -> Triple(Color(0xFF37474F), Color(0xFF90A4AE), Color.White)
            else -> Triple(Color(0xFFD4AF37), Color(0xFF3E2723), Color.Black)
        }
    }

    private fun tagLineFor(key: String): String = when {
        key.contains("portra") -> "Skin tones, natural warmth, versatile"
        key.contains("gold") -> "Golden hour, all day long"
        key.contains("ektar") -> "Ultra-vivid saturation, fine grain"
        key.contains("cinestill") -> "Halation glow, cinematic tungsten tones"
        key.contains("velvia") -> "Punchy landscape contrast, deep greens"
        key.contains("hp5") || key.contains("trix") -> "Classic documentary grain, rich shadows"
        else -> "Authentic analog film emulation"
    }
}
