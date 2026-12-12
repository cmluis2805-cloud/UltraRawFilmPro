package com.ultraraw.filmpro.film

enum class FilmKind(val label: String) {
    NEG("Color"),
    SLIDE("Slide"),
    XPRO("X-Pro"),
    BW("B/N"),
    CINE("Cine")
}

enum class LutSpace { PHOTO, SRGB, LOGC3, SLOG3, SLOG3SG3, CINEON, REC709, LINEAR }

object HueIndex {
    const val RED = 0
    const val ORANGE = 1
    const val YELLOW = 2
    const val GREEN = 3
    const val CYAN = 4
    const val BLUE = 5
    const val MAGENTA = 6
}

data class HueShift(
    val from: Int,
    val to: Int,
    val amount: Float,
    val chroma: Float = 1f
)

data class Film(
    val key: String,
    val brand: String,
    val name: String,
    val iso: Int,
    val kind: FilmKind,
    val balance: Int = 5500,
    val slide: Boolean = (kind == FilmKind.SLIDE || kind == FilmKind.XPRO),
    val ev: Float = if (kind == FilmKind.NEG) 0.2f else 0f,
    val sat: Float = 1f,
    val contrast: FloatArray = if (slide) floatArrayOf(0.22f, 0.22f, 0.22f)
        else if (kind == FilmKind.BW) floatArrayOf(0.19f, 0.19f, 0.19f)
        else floatArrayOf(0.18f, 0.18f, 0.18f),
    val pivot: FloatArray = floatArrayOf(0f, 0f, 0f),
    val black: FloatArray = if (slide) floatArrayOf(0.015f, 0.015f, 0.015f)
        else floatArrayOf(0.03f, 0.03f, 0.03f),
    val white: FloatArray = if (slide) floatArrayOf(0.98f, 0.98f, 0.98f)
        else floatArrayOf(0.96f, 0.96f, 0.96f),
    val hues: List<HueShift> = emptyList(),
    val halation: Float = if (slide || kind == FilmKind.BW) 0.15f else 0.3f,
    val halThr: Float = 0.93f,
    val halTint: FloatArray = floatArrayOf(1f, 0.28f, 0.06f),
    val grain: Float? = null,
    val grainSize: Float? = null,
    val mono: FloatArray? = if (kind == FilmKind.BW) floatArrayOf(0.30f, 0.59f, 0.11f) else null,
    val lutAsset: String? = null,
    val lutSpace: LutSpace = LutSpace.PHOTO,
    val soft: Float = if (slide) 0.5f else 0.7f
) {
    val displayName: String get() = "$brand $name".trim()
    val label: String get() = "$displayName $iso"
    val process: String get() = when (kind) {
        FilmKind.NEG, FilmKind.CINE -> "C-41"
        FilmKind.SLIDE, FilmKind.XPRO -> "E-6"
        FilmKind.BW -> "B&W"
    }
    fun grainAmount(): Float = grain ?: grainFor(iso, kind)
    fun grainSizePxFactor(): Float = grainSize ?: grainSizeFor(iso)
    val isLut: Boolean get() = lutAsset != null

    companion object {
        private fun isoSteps(iso: Int): Float = when (iso) {
            25 -> 0f
            50 -> 1f
            64 -> 1.3f
            80 -> 1.6f
            100 -> 2f
            125 -> 2.3f
            160 -> 2.7f
            200 -> 3f
            400 -> 4f
            800 -> 5f
            1600 -> 6f
            3200 -> 7f
            else -> when {
                iso < 25 -> 0f
                iso < 50 -> 1f
                iso < 100 -> 2f
                iso < 200 -> 3f
                iso < 400 -> 4f
                iso < 800 -> 5f
                iso < 1600 -> 6f
                else -> 7f
            }
        }

        fun grainFor(iso: Int, kind: FilmKind): Float {
            val steps = isoSteps(iso)
            var amount = 0.006f + 0.0045f * steps
            if (kind == FilmKind.SLIDE || kind == FilmKind.XPRO) amount *= 0.7f
            return kotlin.math.round(amount * 10000f) / 10000f
        }

        fun grainSizeFor(iso: Int): Float {
            val steps = isoSteps(iso)
            return kotlin.math.round((0.7f + 0.11f * steps) * 100f) / 100f
        }
    }
}

private fun f(vararg v: Float) = floatArrayOf(*v)

object FilmCatalog {
    // 9 peliculas base de mfilm (ml-dev/films/films.py)
    val base: List<Film> = listOf(
        Film(
            key = "portra400", brand = "Kodak", name = "Portra 400", iso = 400, kind = FilmKind.NEG,
            balance = 5500, ev = 0.3f, sat = 0.85f,
            contrast = f(0.165f, 0.17f, 0.158f), pivot = f(-0.15f, 0.0f, 0.1f),
            black = f(0.03f, 0.026f, 0.028f), white = f(0.97f, 0.955f, 0.92f),
            hues = listOf(
                HueShift(HueIndex.ORANGE, HueIndex.RED, 0.06f, 1.05f),
                HueShift(HueIndex.GREEN, HueIndex.YELLOW, 0.12f, 0.85f),
                HueShift(HueIndex.BLUE, HueIndex.CYAN, 0.08f, 0.85f)
            ),
            halation = 0.4f, halThr = 0.97f, grain = 0.014f, grainSize = 0.95f, soft = 0.7f
        ),
        Film(
            key = "cinestill800t", brand = "CineStill", name = "800T", iso = 800, kind = FilmKind.CINE,
            balance = 3200, ev = 0.0f, sat = 0.95f,
            contrast = f(0.18f, 0.18f, 0.172f), pivot = f(-0.05f, 0.0f, -0.05f),
            black = f(0.02f, 0.032f, 0.045f), white = f(0.97f, 0.96f, 0.95f),
            hues = listOf(
                HueShift(HueIndex.CYAN, HueIndex.BLUE, 0.1f, 1.0f),
                HueShift(HueIndex.RED, HueIndex.ORANGE, 0.08f, 1.05f)
            ),
            halation = 0.4f, halThr = 0.96f, grain = 0.026f, grainSize = 1.4f, soft = 0.8f
        ),
        Film(
            key = "ektar100", brand = "Kodak", name = "Ektar 100", iso = 100, kind = FilmKind.NEG,
            balance = 5500, ev = 0.0f, sat = 1.25f,
            contrast = f(0.19f, 0.19f, 0.186f), pivot = f(-0.05f, 0.0f, 0.05f),
            black = f(0.025f, 0.02f, 0.025f), white = f(0.98f, 0.97f, 0.95f),
            hues = listOf(
                HueShift(HueIndex.RED, HueIndex.MAGENTA, 0.05f, 1.1f),
                HueShift(HueIndex.BLUE, HueIndex.BLUE, 0.0f, 1.15f)
            ),
            halation = 0.2f, halThr = 0.96f, grain = 0.009f, grainSize = 0.8f, soft = 0.5f
        ),
        Film(
            key = "gold200", brand = "Kodak", name = "Gold 200", iso = 200, kind = FilmKind.NEG,
            balance = 5500, ev = 0.2f, sat = 1.08f,
            contrast = f(0.185f, 0.18f, 0.168f), pivot = f(-0.25f, -0.05f, 0.2f),
            black = f(0.035f, 0.028f, 0.022f), white = f(0.98f, 0.95f, 0.86f),
            hues = listOf(
                HueShift(HueIndex.YELLOW, HueIndex.ORANGE, 0.1f, 1.1f),
                HueShift(HueIndex.GREEN, HueIndex.YELLOW, 0.15f, 0.9f)
            ),
            halation = 0.3f, halThr = 0.96f, grain = 0.016f, grainSize = 1.1f, soft = 0.7f
        ),
        Film(
            key = "superia400", brand = "Fujicolor", name = "Superia 400", iso = 400, kind = FilmKind.NEG,
            balance = 5500, ev = 0.1f, sat = 1.05f,
            contrast = f(0.18f, 0.183f, 0.178f), pivot = f(0.05f, -0.1f, 0.0f),
            black = f(0.022f, 0.036f, 0.032f), white = f(0.96f, 0.97f, 0.95f),
            hues = listOf(
                HueShift(HueIndex.GREEN, HueIndex.CYAN, 0.18f, 1.05f),
                HueShift(HueIndex.RED, HueIndex.MAGENTA, 0.06f, 1.0f),
                HueShift(HueIndex.YELLOW, HueIndex.GREEN, 0.06f, 0.95f)
            ),
            halation = 0.4f, halThr = 0.91f, halTint = f(1.0f, 0.59f, 0.46f),
            grain = 0.02f, grainSize = 1.2f, soft = 0.7f
        ),
        Film(
            key = "velvia50", brand = "Fujichrome", name = "Velvia 50", iso = 50, kind = FilmKind.SLIDE,
            balance = 5500, slide = true, ev = -0.3f, sat = 1.45f,
            contrast = f(0.25f, 0.25f, 0.25f), pivot = f(0.0f, 0.0f, -0.05f),
            black = f(0.01f, 0.01f, 0.015f), white = f(0.98f, 0.98f, 0.98f),
            hues = listOf(
                HueShift(HueIndex.GREEN, HueIndex.GREEN, 0.0f, 1.15f),
                HueShift(HueIndex.BLUE, HueIndex.MAGENTA, 0.06f, 1.15f),
                HueShift(HueIndex.RED, HueIndex.MAGENTA, 0.06f, 1.1f)
            ),
            halation = 0.1f, halThr = 0.93f, grain = 0.007f, grainSize = 0.7f, soft = 0.5f
        ),
        Film(
            key = "hp5", brand = "Ilford", name = "HP5 Plus 400", iso = 400, kind = FilmKind.BW,
            balance = 5500, ev = 0.2f, sat = 0f,
            mono = f(0.30f, 0.60f, 0.10f),
            contrast = f(0.175f, 0.175f, 0.175f), pivot = f(0.0f, 0.0f, 0.0f),
            black = f(0.03f, 0.03f, 0.03f), white = f(0.96f, 0.96f, 0.96f),
            halation = 0.15f, halThr = 0.93f, grain = 0.028f, grainSize = 1.3f, soft = 0.7f
        ),
        Film(
            key = "trix400", brand = "Kodak", name = "Tri-X 400", iso = 400, kind = FilmKind.BW,
            balance = 5500, ev = 0.0f, sat = 0f,
            mono = f(0.42f, 0.48f, 0.10f),
            contrast = f(0.205f, 0.205f, 0.205f), pivot = f(0.1f, 0.1f, 0.1f),
            black = f(0.02f, 0.02f, 0.02f), white = f(0.97f, 0.97f, 0.97f),
            halation = 0.15f, halThr = 0.93f, grain = 0.036f, grainSize = 1.3f, soft = 0.6f
        ),
        Film(
            key = "cinestill400t", brand = "CineStill", name = "400T", iso = 400, kind = FilmKind.CINE,
            balance = 5500, ev = 0.0f, sat = 0.95f,
            contrast = f(0.175f, 0.175f, 0.168f), pivot = f(-0.05f, 0.0f, -0.05f),
            black = f(0.02f, 0.03f, 0.04f), white = f(0.97f, 0.96f, 0.95f),
            hues = listOf(
                HueShift(HueIndex.CYAN, HueIndex.BLUE, 0.1f, 1.0f),
                HueShift(HueIndex.RED, HueIndex.ORANGE, 0.08f, 1.05f)
            ),
            halation = 0.4f, halThr = 0.96f, grain = 0.022f, grainSize = 1.3f, soft = 0.75f,
            lutAsset = null, lutSpace = LutSpace.SLOG3
        )
    )

    // Excepciones GRAIN y GLOW de filmluts.py
    private val grainOverrides = mapOf(
        "pro400h" to (0.016f to 1.0f),
        "portra400nc" to (0.018f to 1.05f),
        "portra400vc" to (0.018f to 1.05f),
        "portra400uc" to (0.018f to 1.05f)
    )

    private data class GlowOverride(val halation: Float, val halThr: Float, val halTint: FloatArray? = null)
    private val glowOverrides = mapOf(
        "portra160" to GlowOverride(0.3f, 0.93f, f(1.0f, 0.52f, 0.38f)),
        "hie" to GlowOverride(0.4f, 0.75f, null)
    )

    private fun lut(
        key: String,
        cubeFile: String,
        brand: String,
        name: String,
        iso: Int,
        kind: FilmKind
    ): Film {
        val g = grainOverrides[key]
        val glow = glowOverrides[key]
        val isSlide = (kind == FilmKind.SLIDE || kind == FilmKind.XPRO)
        val isBw = (kind == FilmKind.BW)
        return Film(
            key = key,
            brand = brand,
            name = name,
            iso = iso,
            kind = kind,
            balance = 5500,
            slide = isSlide,
            ev = if (kind == FilmKind.NEG) 0.2f else 0.0f,
            sat = if (isBw) 0f else 1.0f,
            contrast = when {
                isSlide -> f(0.22f, 0.22f, 0.22f)
                isBw -> f(0.19f, 0.19f, 0.19f)
                else -> f(0.18f, 0.18f, 0.18f)
            },
            pivot = f(0f, 0f, 0f),
            black = if (isSlide) f(0.015f, 0.015f, 0.015f) else f(0.03f, 0.03f, 0.03f),
            white = if (isSlide) f(0.98f, 0.98f, 0.98f) else f(0.96f, 0.96f, 0.96f),
            halation = glow?.halation ?: if (isSlide || isBw) 0.15f else 0.3f,
            halThr = glow?.halThr ?: 0.93f,
            halTint = glow?.halTint ?: f(1.0f, 0.28f, 0.06f),
            grain = g?.first ?: Film.grainFor(iso, kind),
            grainSize = g?.second ?: Film.grainSizeFor(iso),
            mono = if (isBw) f(0.30f, 0.59f, 0.11f) else null,
            lutAsset = "filmluts/$cubeFile",
            lutSpace = LutSpace.PHOTO,
            soft = if (isSlide) 0.5f else 0.7f
        )
    }

    // 59 peliculas Film-Luts exactas de ml-dev/films/filmluts.py (21 neg + 15 slide + 3 xpro + 20 bw)
    val lutFilms: List<Film> = listOf(
        // Negativo color (21)
        lut("portra160", "kodak_portra_160.cube", "Kodak", "Portra 160", 160, FilmKind.NEG),
        lut("portra800", "kodak_portra_800.cube", "Kodak", "Portra 800", 800, FilmKind.NEG),
        lut("portra160nc", "kodak_portra_160_nc.cube", "Kodak", "Portra 160NC", 160, FilmKind.NEG),
        lut("portra160vc", "kodak_portra_160_vc.cube", "Kodak", "Portra 160VC", 160, FilmKind.NEG),
        lut("portra400nc", "kodak_portra_400_nc.cube", "Kodak", "Portra 400NC", 400, FilmKind.NEG),
        lut("portra400vc", "kodak_portra_400_vc.cube", "Kodak", "Portra 400VC", 400, FilmKind.NEG),
        lut("portra400uc", "kodak_portra_400_uc.cube", "Kodak", "Portra 400UC", 400, FilmKind.NEG),
        lut("elite200", "kodak_elite_color_200.cube", "Kodak", "Elite Color 200", 200, FilmKind.NEG),
        lut("elite400", "kodak_elite_color_400.cube", "Kodak", "Elite Color 400", 400, FilmKind.NEG),
        lut("pro160c", "fuji_160c.cube", "Fujifilm", "Pro 160C", 160, FilmKind.NEG),
        lut("pro400h", "fuji_400h.cube", "Fujifilm", "Pro 400H", 400, FilmKind.NEG),
        lut("pro800z", "fuji_800z.cube", "Fujifilm", "Pro 800Z", 800, FilmKind.NEG),
        lut("reala100", "fuji_superia_reala_100.cube", "Fujifilm", "Reala 100", 100, FilmKind.NEG),
        lut("superia100", "fuji_superia_100.cube", "Fujifilm", "Superia 100", 100, FilmKind.NEG),
        lut("superia200", "fuji_superia_200.cube", "Fujifilm", "Superia 200", 200, FilmKind.NEG),
        lut("superia800", "fuji_superia_800.cube", "Fujifilm", "Superia 800", 800, FilmKind.NEG),
        lut("superia1600", "fuji_superia_1600.cube", "Fujifilm", "Superia 1600", 1600, FilmKind.NEG),
        lut("xtra800", "fuji_superia_x-tra_800.cube", "Fujifilm", "X-TRA 800", 800, FilmKind.NEG),
        lut("vista200", "agfa_vista_200.cube", "Agfa", "Vista 200", 200, FilmKind.NEG),
        lut("ultra100", "agfa_ultra_color_100.cube", "Agfa", "Ultra 100", 100, FilmKind.NEG),
        lut("redscale100", "lomography_redscale_100.cube", "Lomography", "Redscale 100", 100, FilmKind.NEG),

        // Reversible / Slide (15)
        lut("velvia100", "fuji_velvia_100_generic.cube", "Fujifilm", "Velvia 100", 100, FilmKind.SLIDE),
        lut("provia100f", "fuji_provia_100f.cube", "Fujifilm", "Provia 100F", 100, FilmKind.SLIDE),
        lut("provia400f", "fuji_provia_400f.cube", "Fujifilm", "Provia 400F", 400, FilmKind.SLIDE),
        lut("provia400x", "fuji_provia_400x.cube", "Fujifilm", "Provia 400X", 400, FilmKind.SLIDE),
        lut("astia100f", "fuji_astia_100f.cube", "Fujifilm", "Astia 100F", 100, FilmKind.SLIDE),
        lut("sensia100", "fuji_sensia_100.cube", "Fujifilm", "Sensia 100", 100, FilmKind.SLIDE),
        lut("kodachrome25", "kodak_kodachrome_25.cube", "Kodak", "Kodachrome 25", 25, FilmKind.SLIDE),
        lut("kodachrome64", "kodak_kodachrome_64.cube", "Kodak", "Kodachrome 64", 64, FilmKind.SLIDE),
        lut("kodachrome200", "kodak_kodachrome_200.cube", "Kodak", "Kodachrome 200", 200, FilmKind.SLIDE),
        lut("e100gx", "kodak_e-100_gx_ektachrome_100.cube", "Kodak", "Ektachrome E100GX", 100, FilmKind.SLIDE),
        lut("e100vs", "kodak_ektachrome_100_vs.cube", "Kodak", "Ektachrome E100VS", 100, FilmKind.SLIDE),
        lut("elitechrome200", "kodak_elite_chrome_200.cube", "Kodak", "Elite Chrome 200", 200, FilmKind.SLIDE),
        lut("elitechrome400", "kodak_elite_chrome_400.cube", "Kodak", "Elite Chrome 400", 400, FilmKind.SLIDE),
        lut("extracolor100", "kodak_elite_extracolor_100.cube", "Kodak", "ExtraColor 100", 100, FilmKind.SLIDE),
        lut("precisa100", "agfa_precisa_100.cube", "Agfa", "Precisa 100", 100, FilmKind.SLIDE),

        // Cross-processed (3)
        lut("elite100xpro", "kodak_elite_100_xpro.cube", "Kodak", "Elite 100 X-Pro", 100, FilmKind.XPRO),
        lut("superia200xpro", "fuji_superia_200_xpro.cube", "Fujifilm", "Superia 200 X-Pro", 200, FilmKind.XPRO),
        lut("xproslide200", "lomography_x-pro_slide_200.cube", "Lomography", "X-Pro Slide 200", 200, FilmKind.XPRO),

        // Blanco y negro (20)
        lut("tmax100", "kodak_t-max_100.cube", "Kodak", "T-MAX 100", 100, FilmKind.BW),
        lut("tmax400", "kodak_t-max_400.cube", "Kodak", "T-MAX 400", 400, FilmKind.BW),
        lut("tmax3200", "kodak_t-max_3200.cube", "Kodak", "T-MAX P3200", 3200, FilmKind.BW),
        lut("bw400cn", "kodak_bw_400_cn.cube", "Kodak", "BW400CN", 400, FilmKind.BW),
        lut("hie", "kodak_hie_hs_infra.cube", "Kodak", "HIE Infrared", 400, FilmKind.BW),
        lut("delta100", "ilford_delta_100.cube", "Ilford", "Delta 100", 100, FilmKind.BW),
        lut("delta400", "ilford_delta_400.cube", "Ilford", "Delta 400", 400, FilmKind.BW),
        lut("delta3200", "ilford_delta_3200.cube", "Ilford", "Delta 3200", 3200, FilmKind.BW),
        lut("fp4", "ilford_fp_4_plus_125.cube", "Ilford", "FP4 Plus", 125, FilmKind.BW),
        lut("panf50", "ilford_pan_f_plus_50.cube", "Ilford", "Pan F Plus", 50, FilmKind.BW),
        lut("hps800", "ilford_hps_800.cube", "Ilford", "HPS 800", 800, FilmKind.BW),
        lut("xp2", "ilford_xp_2.cube", "Ilford", "XP2 Super", 400, FilmKind.BW),
        lut("acros100", "fuji_neopan_acros_100.cube", "Fujifilm", "Acros 100", 100, FilmKind.BW),
        lut("neopan1600", "fuji_neopan_1600.cube", "Fujifilm", "Neopan 1600", 1600, FilmKind.BW),
        lut("apx25", "agfa_apx_25.cube", "Agfa", "APX 25", 25, FilmKind.BW),
        lut("apx100", "agfa_apx_100.cube", "Agfa", "APX 100", 100, FilmKind.BW),
        lut("retro80s", "rollei_retro_80s.cube", "Rollei", "Retro 80S", 80, FilmKind.BW),
        lut("retro100", "rollei_retro_100_tonal.cube", "Rollei", "Retro 100 Tonal", 100, FilmKind.BW),
        lut("ortho25", "rollei_ortho_25.cube", "Rollei", "Ortho 25", 25, FilmKind.BW),
        lut("ir400", "rollei_ir_400.cube", "Rollei", "Infrared 400", 400, FilmKind.BW)
    )

    val all: List<Film> = base + lutFilms // 9 + 59 = 68 stocks
    val byCategory: Map<FilmKind, List<Film>> = all.groupBy { it.kind }
    fun get(key: String): Film = all.firstOrNull { it.key == key } ?: base.first()
}

data class RollState(
    val enabled: Boolean = false,
    val capacity: Int = 24, // 12 / 24 / 36
    val used: Int = 0,
    val filmKey: String = FilmCatalog.base.first().key
) {
    val remaining: Int get() = (capacity - used).coerceAtLeast(0)
    val exhausted: Boolean get() = enabled && used >= capacity
    val label: String get() = if (!enabled) "OFF" else "${used.toString().padStart(2, '0')}/$capacity"
}
