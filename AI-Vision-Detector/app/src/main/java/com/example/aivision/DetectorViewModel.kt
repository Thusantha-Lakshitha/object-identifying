package com.example.aivision

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Data class representing a saved item in the detection history list.
 */
data class HistoryItem(
    val id: Long,
    val className: String,
    val confidence: Float,
    val timestamp: String,
    val image: Bitmap? = null
)

class DetectorViewModel : ViewModel() {
    
    // Live detections in the active camera frame
    var currentDetections = mutableStateOf<List<DetectionResult>>(emptyList())
        private set

    // Saved capture history gallery items
    val detectionHistory = mutableStateListOf<HistoryItem>()

    // Threshold configurations
    var confidenceThreshold = mutableStateOf(0.35f)
    
    // Voice output toggle
    var isTtsEnabled = mutableStateOf(true)

    // SharedFlow to communicate speech requests to the MainActivity without importing Context/TTS here
    private val _speakFlow = MutableSharedFlow<String>()
    val speakFlow: SharedFlow<String> = _speakFlow.asSharedFlow()

    // Tracking map to prevent duplicate audio spamming
    private val spokenTimestamps = mutableMapOf<String, Long>()
    private const val SPEAK_COOLDOWN_MS = 3500L // 3.5 seconds cooldown per class

    /**
     * Updates active frame results and analyzes them to trigger voice feedback.
     */
    fun updateDetections(results: List<DetectionResult>) {
        currentDetections.value = results
        
        if (isTtsEnabled.value) {
            val now = System.currentTimeMillis()
            for (result in results) {
                val label = result.className
                val lastSpoken = spokenTimestamps[label] ?: 0L
                
                // Only request TTS if cooldown has expired for this specific object class
                if (now - lastSpoken > SPEAK_COOLDOWN_MS) {
                    spokenTimestamps[label] = now
                    viewModelScope.launch {
                        _speakFlow.emit("$label detected")
                    }
                }
            }
        }
    }

    /**
     * Saves the current detections and a snapshot bitmap into the history gallery.
     */
    fun saveDetectionsToHistory(bitmap: Bitmap?) {
        val activeDetections = currentDetections.value
        if (activeDetections.isEmpty()) return

        val currentTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        
        // Save each active detection into the history records list
        for (det in activeDetections) {
            val item = HistoryItem(
                id = System.currentTimeMillis() + det.classIndex,
                className = det.className,
                confidence = det.confidence,
                timestamp = currentTime,
                image = bitmap
            )
            detectionHistory.add(0, item) // Prepend to the top of the history list
        }
    }

    /**
     * Clears all saved snapshots in the history gallery.
     */
    fun clearHistory() {
        detectionHistory.clear()
    }
}
