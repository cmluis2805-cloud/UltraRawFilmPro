package com.ultrarawfilmpro.model

enum class Kind { NEG, SLIDE, XPRO, BW, CINE }

data class HueShift(
    val from: Int,
    val to: Int,
    val amount: Float,
    val chroma: Float
)

data class Film(
    val key: String,
    val brand: String,
    val name: String,
    val iso: Int,
    val kind: Kind,
    val balance: Int = 5500,
    val ev: Float = if (kind == Kind.NEG) 0.2f else 0f,
    val sat: Float = 1f,
    val contrast: FloatArray = floatArrayOf(0.18f, 0.18f, 0.18f),
    val pivot: FloatArray = floatArrayOf(0f, 0f, 0f),
    val black: FloatArray = floatArrayOf(0.03f, 0.03f, 0.03f),
    val white: FloatArray = floatArrayOf(0.96f, 0.96f, 0.96f),
    val hues: List<HueShift> = emptyList(),
    val halation: Float = 0.3f,
    val halThr: Float = 0.93f,
    val halTint: FloatArray = floatArrayOf(1f, 0.28f, 0.06f),
    val grain: Float,
    val grainSize: Float,
    val mono: FloatArray? = null,
    val lutAsset: String? = null,
    val lutSpace: String = "photo",
    val soft: Float = 0.7f
)
