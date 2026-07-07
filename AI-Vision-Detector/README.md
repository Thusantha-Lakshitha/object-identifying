# AI Vision Object Detector - Android Mobile Application

A complete, high-performance Android mobile application built using **Jetpack Compose UI**, **CameraX** for real-time live feed analysis, and **TensorFlow Lite** to execute local offline object detection using **YOLOv8** models.

---

## 📱 Features

1. **Live Camera Analysis:** Automatically captures frames via a lifecycle-bound CameraX provider and processes them on a dedicated background execution thread.
2. **YOLOv8 Object Detection:** Extracts bounding boxes, classification tags, and confidence percentages in real time.
3. **NMS Bounding Box Filter:** Implements a pure-Kotlin Non-Maximum Suppression (NMS) algorithm to clean up overlapping boundary predictions.
4. **Android Text-To-Speech (TTS):** Real-time spoken notification warnings (e.g. *"Person detected"*, *"Car detected"*). Throttled with a 3.5s cooldown per object category to prevent duplicate audio loops.
5. **Modern Material 3 HUD:** Fullscreen preview with floating canvas indicators, threshold slider controls, and voice feedback toggles.
6. **Capture Gallery Log:** Saves camera frame snapshots and classifications to an interactive history timeline panel.
7. **Offline Capability:** Runs entirely on-device; no internet connection or API keys are required.

---

## 📁 Project Structure

```text
AI-Vision-Detector/
│
├── app/
│   ├── build.gradle.kts         # Dependency mappings (Compose, CameraX, TFLite)
│   ├── src/
│   │   └── main/
│   │       ├── AndroidManifest.xml # Declares permissions (Camera, hardware access)
│   │       ├── assets/
│   │       │   ├── labels.txt      # COCO classes for predictions
│   │       │   └── yolov8n.tflite  # Place TFLite model file here (Download below)
│   │       ├── java/com/example/aivision/
│   │       │   ├── MainActivity.kt    # Entry Activity & Permission handlers
│   │       │   ├── CameraScreen.kt    # Compose Camera viewport & Canvas boxes
│   │       │   ├── ObjectDetector.kt  # TFLite Interpreter & Box parsing
│   │       │   ├── DetectionResult.kt # Data class representing box bounds
│   │       │   └── DetectorViewModel.kt # MVVM State Manager & History Tracker
│   │       └── res/
│   │           └── values/
│   │               └── themes.xml     # Fullscreen Activity Style resource
│   └── src/
├── build.gradle.kts             # Project level Gradle configs
├── settings.gradle.kts          # Maps app module to compilation pipeline
└── README.md                    # Setup and build instructions
```

---

## 🛠️ Step-by-Step Setup Guide

Follow these steps to build and run the application on your device using **Android Studio**:

### 1. Place the TFLite Model File
Because `.tflite` model files are binary assets, you must download or generate a YOLOv8 TFLite model:
* **Option A: Export manually in Python** (using `ultralytics` package):
  ```bash
  pip install ultralytics
  yolo export model=yolov8n.pt format=tflite
  ```
  This exports a file named `yolov8n.tflite`.
* **Option B: Download directly** from popular repositories or Google Coral models.
* **Target Directory:** Rename your model to **`yolov8n.tflite`** and place it in:
  `AI-Vision-Detector/app/src/main/assets/yolov8n.tflite`

*(Note: Create the `assets/` directory under `app/src/main/` if it does not already exist).*

### 2. Open Project in Android Studio
1. Launch **Android Studio**.
2. Click **File -> Open...** (or *Import Project*).
3. Navigate and select the **`AI-Vision-Detector/`** folder.
4. Allow Android Studio to sync the Gradle build files. It will automatically download CameraX, Compose, and TensorFlow Lite libraries.

### 3. Build & Run
1. Connect an Android phone to your PC via USB with **USB Debugging** enabled in Developer Options (or start an Android Virtual Device Emulator with camera bypass active).
2. Click the green **Run** button (`Shift + F10`) in Android Studio to build the APK and launch it on your target device.
3. Allow the **Camera Permission** prompt.
