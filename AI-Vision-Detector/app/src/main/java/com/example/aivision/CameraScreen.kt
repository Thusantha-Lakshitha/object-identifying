package com.example.aivision

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: DetectorViewModel,
    objectDetector: ObjectDetector,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentDetections by viewModel.currentDetections
    val confThreshold by viewModel.confidenceThreshold
    val isTtsEnabled by viewModel.isTtsEnabled

    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    // Executor for background frame processing
    val cameraExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    
    // Track the latest bitmap for saving to history
    var latestBitmapForCapture by remember { mutableStateOf<Bitmap?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        
        // 1. Live Camera Preview Layer using AndroidView & CameraX
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    
                    val preview = Preview.Builder().build().apply {
                        setSurfaceProvider(previewView.surfaceProvider)
                    }

                    // Setup ImageAnalysis to parse frames in real time
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetRotation(previewView.display.rotation)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val bitmap = imageProxyToBitmap(imageProxy)
                        if (bitmap != null) {
                            latestBitmapForCapture = bitmap
                            val results = objectDetector.detect(bitmap, confThreshold)
                            viewModel.updateDetections(results)
                        }
                        imageProxy.close()
                    }

                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            cameraSelector,
                            preview,
                            imageAnalysis
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }, ContextCompat.getMainExecutor(ctx))
                
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Custom Canvas Bounding Box Overlays
        Canvas(modifier = Modifier.fillMaxSize()) {
            val screenWidth = size.width
            val screenHeight = size.height

            for (detection in currentDetections) {
                val box = detection.boundingBox
                
                // Translate normalized [0, 1] bounds to screen scale
                val left = box.left * screenWidth
                val top = box.top * screenHeight
                val right = box.right * screenWidth
                val bottom = box.bottom * screenHeight

                val boxWidth = right - left
                val boxHeight = bottom - top

                // Resolve neon styling color dynamically
                val boxColor = getClassBorderColor(detection.className)

                // Draw bounding box
                drawRect(
                    color = boxColor,
                    topLeft = Offset(left, top),
                    size = Size(boxWidth, boxHeight),
                    style = Stroke(width = 3.dp.toPx())
                )

                // Draw corner indicator ticks for techy look
                val tickLen = minOf(30.dp.toPx(), boxWidth / 4f, boxHeight / 4f)
                val strokePx = 5.dp.toPx()
                
                // Top Left Corners
                drawLine(boxColor, Offset(left, top), Offset(left + tickLen, top), strokePx)
                drawLine(boxColor, Offset(left, top), Offset(left, top + tickLen), strokePx)
                // Top Right Corners
                drawLine(boxColor, Offset(right, top), Offset(right - tickLen, top), strokePx)
                drawLine(boxColor, Offset(right, top), Offset(right, top + tickLen), strokePx)
                // Bottom Left Corners
                drawLine(boxColor, Offset(left, bottom), Offset(left + tickLen, bottom), strokePx)
                drawLine(boxColor, Offset(left, bottom), Offset(left, bottom - tickLen), strokePx)
                // Bottom Right Corners
                drawLine(boxColor, Offset(right, bottom), Offset(right - tickLen, bottom), strokePx)
                drawLine(boxColor, Offset(right, bottom), Offset(right, bottom - tickLen), strokePx)

                // Renders Label text over target boxes
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 14.sp.toPx()
                    typeface = android.graphics.Typeface.create("Outfit", android.graphics.Typeface.BOLD)
                }

                val bgPaint = android.graphics.Paint().apply {
                    color = boxColor.value.toInt()
                    style = android.graphics.Paint.Style.FILL
                }

                val label = "${detection.className} ${(detection.confidence * 100).toInt()}%"
                val textBounds = android.graphics.Rect()
                paint.getTextBounds(label, 0, label.length, textBounds)
                
                val textHeight = textBounds.height().toFloat()
                val textWidth = textBounds.width().toFloat()
                
                val labelTop = maxOf(top - textHeight - 14f, 0f)

                // Draw solid background badge
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    left, labelTop, left + textWidth + 20f, labelTop + textHeight + 14f,
                    8f, 8f, bgPaint
                )

                // Draw text inside badge
                drawContext.canvas.nativeCanvas.drawText(
                    label, left + 10f, labelTop + textHeight + 6f, paint
                )
            }
        }

        // 3. Top Action Buttons (HUD Control Bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Settings Button
            IconButton(
                onClick = { showSettings = !showSettings },
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
            }

            // Connection/Status Indicator
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (currentDetections.isNotEmpty()) Color.Green else Color.Gray)
                    )
                    Text(
                        text = if (currentDetections.isNotEmpty()) "Detecting ${currentDetections.size} objs" else "Scanning Environment",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // History Panel Toggle Button
            IconButton(
                onClick = { showHistory = !showHistory },
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Default.History, contentDescription = "History", tint = Color.White)
            }
        }

        // 4. Capture Frame Button (Floating Action)
        FloatingActionButton(
            onClick = { viewModel.saveDetectionsToHistory(latestBitmapForCapture) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp)
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = "Log Detections Snapshot")
        }

        // 5. Config Drawer Overlay (Sliding Settings Card)
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 80.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.85f)),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Detection Configuration", color = Color.White, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { viewModel.isTtsEnabled.value = !isTtsEnabled }) {
                            Icon(
                                imageVector = if (isTtsEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                contentDescription = "Toggle TTS",
                                tint = if (isTtsEnabled) Color.Green else Color.Red
                            )
                        }
                    }

                    // Confidence Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Confidence Threshold", color = Color.Gray, fontSize = 12.sp)
                            Text("${(confThreshold * 100).toInt()}%", color = Color.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = confThreshold,
                            onValueChange = { viewModel.confidenceThreshold.value = it },
                            valueRange = 0.1f..0.9f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.Cyan,
                                activeTrackColor = Color.Cyan
                            )
                        )
                    }
                }
            }
        }

        // 6. Sliding Detection History Drawer Panel (Bottom Sheet style)
        AnimatedVisibility(
            visible = showHistory,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
                .align(Alignment.BottomCenter)
        ) {
            Card(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Header Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Detection History Log",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick = { viewModel.clearHistory() }) {
                                Icon(Icons.Default.ClearAll, contentDescription = "Clear Log", tint = Color.Red)
                            }
                            Text(
                                "Close",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { showHistory = false }
                                    .padding(8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (viewModel.detectionHistory.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("History gallery empty. Tap the camera button above to log active detections.", color = Color.Gray, fontSize = 12.sp)
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(viewModel.detectionHistory, key = { it.id }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(0.5.dp, Color.LightGray.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Thumbnail preview
                                    if (item.image != null) {
                                        Image(
                                            bitmap = item.image.asImageBitmap(),
                                            contentDescription = "Capture preview",
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.Gray)
                                        )
                                    }

                                    // Item metadata
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.className.replaceFirstChar { it.titlecase() },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = "Confidence: ${(item.confidence * 100).toInt()}%",
                                            fontSize = 11.sp,
                                            color = Color.Gray
                                        )
                                    }

                                    // Timestamp log
                                    Text(
                                        text = item.timestamp,
                                        fontSize = 11.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.align(Alignment.Top)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * ImageProxy to Bitmap converter supporting direct RGBA_8888 parsing.
 */
private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    val planeProxy = image.planes.getOrNull(0) ?: return null
    val buffer = planeProxy.buffer
    buffer.rewind()
    
    val width = image.width
    val height = image.height
    
    // Copy buffers into native ARGB Bitmap
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bitmap.copyPixelsFromBuffer(buffer)

    // Handle internal camera rotation metadata
    val rotation = image.imageInfo.rotationDegrees
    return if (rotation != 0) {
        val matrix = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
    } else {
        bitmap
    }
}

/**
 * Maps common labels to specific neon styling colors.
 */
private fun getClassBorderColor(className: String): Color {
    return when (className) {
        "person" -> Color(0xFFFF2D55)      // Neon Hot Pink
        "car", "truck", "bus", "train" -> Color(0xFFFF9500) // Neon Orange
        "dog", "cat", "bird" -> Color(0xFF4CD964) // Neon Green
        "laptop", "mouse", "keyboard" -> Color(0xFF5AC8FA) // Neon Cyan
        "cell phone" -> Color(0xFF5856D6)   // Neon Purple
        "chair", "couch", "bed" -> Color(0xFF007AFF) // Royal Blue
        "bottle", "cup" -> Color(0xFFFFCC00) // Neon Yellow
        else -> Color(0xFF00E5FF)           // Neon Light Blue
    }
}
