package com.example.aivision

   import android.graphics.RectF

   /**
    * Data class representing a single detected object box.
    *
    * @param classIndex The index of the classified category matching labels.txt
    * @param className The readable label name (e.g. "person")
    * @param confidence Detection confidence score (0.0 to 1.0)
    * @param boundingBox Coordinates mapped to normalized screen coordinates [0, 1] or pixel coordinates
    */
   data class DetectionResult(
       val classIndex: Int,
       val className: String,
       val confidence: Float,
       val boundingBox: RectF
   )
