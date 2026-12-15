package com.ultraraw.filmpro.ai

object AiCompositionAdvisor {
    data class CompositionFeedback(
        val isLeveled: Boolean,
        val gridAligned: Boolean,
        val message: String
    )

    fun evaluate(rollAngle: Float, subjectCentered: Boolean): CompositionFeedback {
        val leveled = kotlin.math.abs(rollAngle) < 0.8f
        return CompositionFeedback(
            isLeveled = leveled,
            gridAligned = subjectCentered,
            message = if (leveled) "Horizonte perfecto · Regla de tercios activa" else "Nivelando horizonte..."
        )
    }
}
