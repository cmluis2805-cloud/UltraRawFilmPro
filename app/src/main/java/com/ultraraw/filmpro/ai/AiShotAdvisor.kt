package com.ultraraw.filmpro.ai

import com.ultraraw.filmpro.camera.LensType
import com.ultraraw.filmpro.film.Film
import com.ultraraw.filmpro.film.FilmCatalog

data class AiSuggestion(
    val sceneTitle: String,
    val recommendedLens: LensType,
    val recommendedFilm: Film,
    val rationale: String
)

object AiShotAdvisor {
    fun analyzeScene(ambientBrightness: Float, currentLens: LensType): AiSuggestion {
        return when {
            ambientBrightness < 20f -> AiSuggestion(
                sceneTitle = "Escena Nocturna / Neones",
                recommendedLens = LensType.WIDE,
                recommendedFilm = FilmCatalog.all.firstOrNull { it.key.contains("cinestill") } ?: FilmCatalog.base.first(),
                rationale = "Ideal para luces de tungsteno y halación cinemática."
            )
            ambientBrightness > 400f -> AiSuggestion(
                sceneTitle = "Paisaje / Luz Brillante",
                recommendedLens = LensType.ULTRA_WIDE,
                recommendedFilm = FilmCatalog.all.firstOrNull { it.key.contains("velvia") } ?: FilmCatalog.base.first(),
                rationale = "Saturación viva y contraste nítido para exteriores."
            )
            else -> AiSuggestion(
                sceneTitle = "Retrato Cálido",
                recommendedLens = LensType.TELE_3X,
                recommendedFilm = FilmCatalog.all.firstOrNull { it.key.contains("portra") } ?: FilmCatalog.base.first(),
                rationale = "Tonos de piel naturales con compresión de perspectiva de 70mm."
            )
        }
    }
}
