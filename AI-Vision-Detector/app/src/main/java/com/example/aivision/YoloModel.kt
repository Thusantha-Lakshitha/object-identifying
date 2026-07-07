package com.example.aivision

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Model constants and assets configurations helper.
 */
object YoloModel {
    // Assets Filenames
    const val MODEL_FILE = "yolov8n.tflite"
    const val LABELS_FILE = "labels.txt"

    // YOLOv8 Nano Input Dimensions
    const val INPUT_WIDTH = 640
    const val INPUT_HEIGHT = 640
    
    // YOLOv8 Nano outputs 8400 candidate grid boxes
    const val NUM_CANDIDATE_BOXES = 8400 

    // IoU threshold for Non-Maximum Suppression (NMS)
    const val IOU_THRESHOLD = 0.45f

    /**
     * Reads the class labels file from Assets.
     */
    fun loadLabels(context: Context): List<String> {
        val labelList = mutableListOf<String>()
        try {
            context.assets.open(LABELS_FILE).use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        if (line.isNotBlank()) {
                            labelList.add(line.trim())
                        }
                        line = reader.readLine()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback default classes in case asset load fails
            return listOf("person", "car", "chair", "laptop", "cell phone")
        }
        return labelList
    }
}
