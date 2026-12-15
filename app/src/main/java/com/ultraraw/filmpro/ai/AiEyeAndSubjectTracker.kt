package com.ultraraw.filmpro.ai

import android.graphics.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AiEyeAndSubjectTracker {
    private val _targetRect = MutableStateFlow<Rect?>(null)
    val targetRect: StateFlow<Rect?> = _targetRect

    fun updateTarget(rect: Rect?) {
        _targetRect.value = rect
    }
}
