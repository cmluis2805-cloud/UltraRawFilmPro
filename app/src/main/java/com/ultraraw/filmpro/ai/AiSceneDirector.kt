package com.ultraraw.filmpro.ai

import com.ultraraw.filmpro.camera.LensType
import com.ultraraw.filmpro.film.Film
import com.ultraraw.filmpro.film.FilmCatalog

data class AiSceneRecommendation(
    val sceneName: String,
    val recommendedLens: LensType,
    val recommendedFilm: Film,
    val evOffset: Float,
    val summary: String
)

object AiSceneDirector {
    fun classifyAndRecommend(brightness: Float, lens: LensType): AiSceneRecommendation {
        return when {
            brightness < 25f -> AiSceneRecommendation(
                sceneName = "IA · Escena Nocturna / Neón",
                recommendedLens = LensType.WIDE,
                recommendedFilm = FilmCatalog.all.firstOrNull { it.key.contains("cinestill") } ?: FilmCatalog.base.first(),
                evOffset = -0.7f,
                summary = "Sugerencia: Lente 1x · CineStill 800T · -0.7 EV"
            )
            brightness > 350f -> AiSceneRecommendation(
                sceneName = "IA · Paisaje Radiante",
                recommendedLens = LensType.ULTRA_WIDE,
                recommendedFilm = FilmCatalog.all.firstOrNull { it.key.contains("velvia") } ?: FilmCatalog.base.first(),
                evOffset = 0.0f,
                summary = "Sugerencia: Lente 0.6x · Velvia 50 · 0.0 EV"
            )
            else -> AiSceneRecommendation(
                sceneName = "IA · Retrato de Estudio",
                recommendedLens = LensType.TELE_3X,
                recommendedFilm = FilmCatalog.all.firstOrNull { it.key.contains("portra") } ?: FilmCatalog.base.first(),
                evOffset = +0.3f,
                summary = "Sugerencia: Lente 3x · Portra 400 · +0.3 EV"
            )
        }
    }
}
