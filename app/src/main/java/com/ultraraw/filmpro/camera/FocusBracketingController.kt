package com.ultraraw.filmpro.camera

object FocusBracketingController {
    var focusA: Float = 0.1f
    var focusB: Float = 0.9f
    var isEnabled: Boolean = false
    var totalSteps: Int = 7

    fun generateSteps(): List<Float> {
        if (!isEnabled) return listOf(focusA)
        val steps = mutableListOf<Float>()
        for (i in 0 until totalSteps) {
            val t = i.toFloat() / (totalSteps - 1).toFloat()
            steps.add(focusA + t * (focusB - focusA))
        }
        return steps
    }
}
