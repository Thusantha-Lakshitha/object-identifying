package com.example.aivision

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.RectF
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class ObjectDetector(
    private val context: Context,
    private val labels: List<String>
) {
    private var interpreter: Interpreter? = null
    private var gpuDelegate: GpuDelegate? = null

    init {
        setupInterpreter()
    }

    /**
     * Initializes the TFLite interpreter.
     * Attempts to leverage GPU acceleration; falls back to 4 CPU threads on failure.
     */
    private fun setupInterpreter() {
        val options = Interpreter.Options()
        try {
            gpuDelegate = GpuDelegate()
            options.addDelegate(gpuDelegate)
            System.out.println("ObjectDetector: GPU acceleration enabled.")
        } catch (e: Exception) {
            // Fallback for emulators or hardware lacking GPU delegates
            options.setNumThreads(4)
            System.out.println("ObjectDetector: GPU fallback to CPU threads.")
        }

        try {
            val modelBuffer = loadModelFile()
            interpreter = Interpreter(modelBuffer, options)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Maps the TFLite model file from Assets directly into memory.
     */
    private fun loadModelFile(): ByteBuffer {
        val fileDescriptor: AssetFileDescriptor = context.assets.openFd(YoloModel.MODEL_FILE)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    /**
     * Executes object detection on the input Bitmap.
     * Resizes the image, converts to float buffer, and runs YOLOv8 box parser.
     */
    fun detect(bitmap: Bitmap, confThreshold: Float): List<DetectionResult> {
        val interp = interpreter ?: return emptyList()

        // 1. Rescale and convert input bitmap to float buffer [1, 640, 640, 3]
        val inputBuffer = convertBitmapToByteBuffer(bitmap)

        // 2. Prepare output tensor placeholder: shape is [1, 84, 8400]
        // 84 dimensions: 4 coordinates (cx, cy, w, h) + 80 class scores
        // 8400 candidate grid boxes
        val outputArray = Array(1) { Array(84) { FloatArray(YoloModel.NUM_CANDIDATE_BOXES) } }

        // 3. Run Inference
        try {
            interp.run(inputBuffer, outputArray)
        } catch (e: Exception) {
            e.printStackTrace()
            return emptyList()
        }

        // 4. Parse the output array into detection details
        val detections = parseBoxes(outputArray[0], confThreshold)

        // 5. Perform Non-Maximum Suppression (NMS) to eliminate overlaps
        return nms(detections)
    }

    /**
     * Converts a raw Bitmap into a normalized float ByteBuffer.
     */
    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val scaledBitmap = Bitmap.createScaledBitmap(
            bitmap, 
            YoloModel.INPUT_WIDTH, 
            YoloModel.INPUT_HEIGHT, 
            true
        )
        
        val byteBuffer = ByteBuffer.allocateDirect(1 * YoloModel.INPUT_WIDTH * YoloModel.INPUT_HEIGHT * 3 * 4)
        byteBuffer.order(ByteOrder.nativeOrder())
        
        val intValues = IntArray(YoloModel.INPUT_WIDTH * YoloModel.INPUT_HEIGHT)
        scaledBitmap.getPixels(intValues, 0, scaledBitmap.width, 0, 0, scaledBitmap.width, scaledBitmap.height)
        
        // Normalize channel bytes to float between [0f, 1f] (1 / 255f)
        for (pixelValue in intValues) {
            val r = ((pixelValue shr 16) and 0xFF) / 255f
            val g = ((pixelValue shr 8) and 0xFF) / 255f
            val b = (pixelValue and 0xFF) / 255f
            
            byteBuffer.putFloat(r)
            byteBuffer.putFloat(g)
            byteBuffer.putFloat(b)
        }
        return byteBuffer
    }

    /**
     * Parses candidate boxes and maps coordinates to normalized ratios [0f, 1f].
     */
    private fun parseBoxes(output: Array<FloatArray>, confThreshold: Float): List<DetectionResult> {
        val list = mutableListOf<DetectionResult>()

        for (i in 0 until YoloModel.NUM_CANDIDATE_BOXES) {
            // Find class index with the highest probability score
            var maxScore = 0.0f
            var classIndex = -1
            
            // Loop from index 4 (first class score) to index 83 (80th class score)
            for (c in 4 until 84) {
                val score = output[c][i]
                if (score > maxScore) {
                    maxScore = score
                    classIndex = c - 4
                }
            }

            // Keep boxes meeting our threshold criteria
            if (maxScore >= confThreshold && classIndex != -1 && classIndex < labels.size) {
                val cx = output[0][i] // Bounding box center X (model pixels scale)
                val cy = output[1][i] // Bounding box center Y
                val w = output[2][i]  // Bounding box width
                val h = output[3][i]  // Bounding box height

                // Convert to normalized bounds [0f, 1f]
                val x1 = (cx - w / 2f) / YoloModel.INPUT_WIDTH
                val y1 = (cy - h / 2f) / YoloModel.INPUT_HEIGHT
                val x2 = (cx + w / 2f) / YoloModel.INPUT_WIDTH
                val y2 = (cy + h / 2f) / YoloModel.INPUT_HEIGHT

                // Clamp values between 0.0 and 1.0 to prevent canvas spill
                val rect = RectF(
                    x1.coerceIn(0f, 1f),
                    y1.coerceIn(0f, 1f),
                    x2.coerceIn(0f, 1f),
                    y2.coerceIn(0f, 1f)
                )

                list.add(
                    DetectionResult(
                        classIndex = classIndex,
                        className = labels[classIndex],
                        confidence = maxScore,
                        boundingBox = rect
                    )
                )
            }
        }
        return list
    }

    /**
     * Standard Non-Maximum Suppression (NMS) to eliminate duplicate overlapping boxes.
     */
    private fun nms(detections: List<DetectionResult>): List<DetectionResult> {
        val sorted = detections.sortedByDescending { it.confidence }.toMutableList()
        val selected = mutableListOf<DetectionResult>()

        while (sorted.isNotEmpty()) {
            val first = sorted.first()
            selected.add(first)
            sorted.removeAt(0)

            val iterator = sorted.iterator()
            while (iterator.hasNext()) {
                val next = iterator.next()
                if (calculateIoU(first.boundingBox, next.boundingBox) >= YoloModel.IOU_THRESHOLD) {
                    iterator.remove()
                }
            }
        }
        return selected
    }

    private fun calculateIoU(box1: RectF, box2: RectF): Float {
        val intLeft = maxOf(box1.left, box2.left)
        val intTop = maxOf(box1.top, box2.top)
        val intRight = minOf(box1.right, box2.right)
        val intBottom = minOf(box1.bottom, box2.bottom)

        if (intLeft >= intRight || intTop >= intBottom) {
            return 0.0f
        }

        val intArea = (intRight - intLeft) * (intBottom - intTop)
        val box1Area = (box1.right - box1.left) * (box1.bottom - box1.top)
        val box2Area = (box2.right - box2.left) * (box2.bottom - box2.top)

        return intArea / (box1Area + box2Area - intArea)
    }

    fun close() {
        interpreter?.close()
        gpuDelegate?.close()
    }
}
