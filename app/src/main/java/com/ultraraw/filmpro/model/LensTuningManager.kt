package com.ultraraw.filmpro.model

import android.content.Context
import com.ultraraw.filmpro.camera.LensType
import org.json.JSONObject

data class LensTuneProfile(
    val focalMm: Int,
    val stackFrames: Int,
    val denoiseStrength: Float,
    val sharpenAmount: Float,
    val blackLevelOffset: Int,
    val ettrHeadroomEv: Float
)

object LensTuningManager {
    private val defaultProfile = LensTuneProfile(24, 1, 0.1f, 0.2f, 64, 1.3f)

    fun getProfile(context: Context, lens: LensType): LensTuneProfile {
        return try {
            val jsonStr = context.assets.open("lens_tuning.jsonc")
                .bufferedReader()
                .readText()
                .replace(Regex("//.*"), "")
                .replace(Regex("/\\*[^*]*\\*+(?:[^/][^*]*\\*+)*/"), "")
            
            val jsonObj = JSONObject(jsonStr)
            val lenses = jsonObj.getJSONObject("lenses")
            val key = when (lens) {
                LensType.ULTRA_WIDE -> "0.6x"
                LensType.WIDE -> "1x"
                LensType.TELE_3X -> "3x"
                LensType.TELE_10X -> "10x"
            }
            if (lenses.has(key)) {
                val obj = lenses.getJSONObject(key)
                LensTuneProfile(
                    focalMm = obj.optInt("focal", 24),
                    stackFrames = obj.optInt("stackCount", 1),
                    denoiseStrength = obj.optDouble("noiseThreshold", 0.02.toDouble()).toFloat(),
                    sharpenAmount = obj.optDouble("sharpenAmount", 0.2.toDouble()).toFloat(),
                    blackLevelOffset = obj.optInt("blackLevel", 64),
                    ettrHeadroomEv = 1.3f
                )
            } else defaultProfile
        } catch (_: Throwable) {
            defaultProfile
        }
    }
}
