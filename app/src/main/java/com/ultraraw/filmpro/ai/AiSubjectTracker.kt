package com.ultraraw.filmpro.ai

import android.graphics.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AiSubjectTracker {
    private val _trackedSubject = MutableStateFlow<Rect?>(null)
    val trackedSubject: StateFlow<Rect?> = _trackedSubject

    fun updateTracking(detectedRect: Rect?) {
        _trackedSubject.value = detectedRect
    }

    fun clear() {
        _trackedSubject.value = null
    }
}
