# Real-Time Object Detection AI System

A premium, responsive, web-based real-time object detection application. Built with a high-performance **FastAPI** backend running **YOLOv11** (Ultralytics) and **OpenCV** camera processing, combined with a modern **Glassmorphic dashboard** frontend.

---

## 🚀 Key Features

* **YOLOv11 Nano Integration:** Uses the state-of-the-art YOLOv11 nano model for fast and accurate real-time object classification and bounding box coordinates.
* **Asynchronous Camera Stream:** Spawns a background thread in python to capture and run inference on camera frames continuously without blocking the web server event loop.
* **Custom OpenCV Overlays:** Renders neon styled bounding boxes, corner indicators, and confidence tags directly on the stream.
* **Interactive Dashboard:**
  * Live-updating sidebar showing detected categories and confidence gauge bars.
  * Real-time HUD showing frames-per-second (FPS) and inference latency (ms).
  * Smooth confidence threshold slider to filter detections on the fly.
* **Fail-Safe Simulation Mode:** If a local webcam is blocked or unavailable, the backend automatically transitions to a diagnostic mode. This generates a simulated grid screen tracking objects to ensure frontend functionality is fully testable.
* **CORS Support:** Serving routes are structured so the backend can easily act as a standalone REST API for custom frontends.

---

## 📁 Project Structure

```text
object-detection-system/
│
├── backend/
│   ├── app.py          # FastAPI App (routing, streaming endpoints, static mounts)
│   ├── detector.py     # YOLODetector class (YOLOv11 wrapper & custom box drawing)
│   ├── camera.py       # CameraManager thread (OpenCV reader & simulation source)
│   ├── requirements.txt# Python backend dependencies
│   └── models/
│       └── yolo11n.pt  # YOLOv11 Model (auto-downloaded on first start)
│
├── frontend/
│   ├── index.html      # Responsive dashboard structure & help docs modal
│   ├── style.css       # Premium Glassmorphism CSS design system
│   └── script.js       # Dynamic UI updater, debounced controls, and polling logic
│
└── README.md           # Deployment & Setup guidelines
```

---

## 🛠️ Installation Instructions (Windows)

Follow these steps to set up and run the system locally on your Windows machine:

### 1. Clone or Move to the Directory
Ensure you are inside the `object-detection-system` directory:
```powershell
cd "e:\My project\object detect\object-detection-system"
```

### 2. Create a Virtual Environment
It is highly recommended to isolate Python dependencies:
```powershell
# Create virtual environment
python -m venv .venv

# Activate virtual environment
.venv\Scripts\activate
```

### 3. Install Python Dependencies
Install the required packages. 
*(Note: On first import, Ultralytics will download PyTorch automatically. This might take a few moments depending on your network speed.)*
```powershell
pip install -r backend/requirements.txt
```

---

## 🏃 Run Commands

Once installation is complete, start the application by running:

```powershell
python backend/app.py
```

After launching, point your web browser to:
👉 **[http://127.0.0.1:8000](http://127.0.0.1:8000)**

---

## 🔧 Troubleshooting & Webcam Support

### Webcam Access Denied or Locked
* **Close other apps**: Ensure Zoom, MS Teams, Skype, or Discord are not running in the background utilizing the webcam.
* **Privacy Permissions**: Ensure Windows permits desktop apps to access the camera:
  1. Open Windows **Settings** (`Win + I`).
  2. Navigate to **Privacy & Security** -> **Camera**.
  3. Toggle **Camera access** to `ON` and ensure **Let desktop apps access your camera** is also `ON`.
* **Multiple Cameras**: If you have multiple capture cards or cameras (e.g. an integrated laptop camera and an external USB camera), try changing the camera index in `backend/camera.py`:
  ```python
  # Change self.cap = cv2.VideoCapture(0) to:
  self.cap = cv2.VideoCapture(1) # Or 2, etc.
  ```

### YOLOv11 Model Download Failures
On first launch, the server attempts to download `yolo11n.pt` from GitHub. If you are behind a strict firewall:
1. Manually download `yolo11n.pt` from the [official Ultralytics Assets Release](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolo11n.pt).
2. Create the directory `backend/models` if it doesn't exist.
3. Paste the downloaded `yolo11n.pt` file directly into the `backend/models/` folder.
