import os
import time
from contextlib import asynccontextmanager
from fastapi import FastAPI, HTTPException
from fastapi.responses import StreamingResponse
from fastapi.staticfiles import StaticFiles
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from camera import CameraManager

# Define global camera manager
camera_manager = None

@asynccontextmanager
async def lifespan(app: FastAPI):
    """Lifecycle context manager to start and stop the background camera thread cleanly."""
    global camera_manager
    # Initialize the camera manager using YOLOv11 nano model
    camera_manager = CameraManager(model_path="models/yolo11n.pt")
    camera_manager.start()
    yield
    # Cleanup camera resource on shutdown
    if camera_manager:
        camera_manager.stop()

# Initialize FastAPI with the lifecycle manager
app = FastAPI(
    title="Object Detection AI API",
    description="FastAPI backend providing real-time YOLOv11 object detection camera streams.",
    version="1.0.0",
    lifespan=lifespan
)

# Enable CORS for frontend development environments (e.g. Live Server or Vite)
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Request schema for updating settings
class SettingsUpdate(BaseModel):
    conf_threshold: float = Field(..., ge=0.0, le=1.0, description="Confidence threshold between 0.0 and 1.0")
    force_simulation: bool = Field(default=None, description="Force webcam simulation diagnostic mode on or off")

def frame_generator():
    """Generates continuous MJPEG frames from the camera manager."""
    global camera_manager
    while True:
        if camera_manager:
            frame_bytes = camera_manager.get_latest_frame_bytes()
            # Construct standard multipart boundary stream frame
            yield (b'--frame\r\n'
                   b'Content-Type: image/jpeg\r\n\r\n' + frame_bytes + b'\r\n')
        # Rate-limiting slightly to sync with webcam/inference tickrate
        time.sleep(0.03)

@app.get("/api/video_feed", summary="MJPEG stream of the active annotated camera feed.")
def get_video_feed():
    """Returns the continuous MJPEG stream of detections."""
    return StreamingResponse(
        frame_generator(), 
        media_type="multipart/x-mixed-replace; boundary=frame"
    )

@app.get("/api/status", summary="Gets the latest status of detection, telemetry, and camera availability.")
def get_status():
    """Returns the current state of camera, FPS, inference speed, and active detections list."""
    if not camera_manager:
        raise HTTPException(status_code=503, detail="Camera manager is starting up...")
    return camera_manager.get_state()

@app.post("/api/settings", summary="Update detection settings dynamically.")
def update_settings(settings: SettingsUpdate):
    """Updates confidence threshold and toggles diagnostic simulation mode."""
    if not camera_manager:
        raise HTTPException(status_code=503, detail="Camera manager is starting up...")
    
    # Update threshold
    camera_manager.update_settings(settings.conf_threshold)
    
    # Toggle simulation mode if requested
    if settings.force_simulation is not None:
        camera_manager.toggle_simulation(settings.force_simulation)
        
    return {
        "status": "success",
        "message": "Settings updated successfully",
        "settings": camera_manager.get_state()
    }

# Serving the frontend static files
# Resolves absolute path to frontend directory relative to this file
backend_dir = os.path.dirname(os.path.abspath(__file__))
frontend_dir = os.path.abspath(os.path.join(backend_dir, "../frontend"))

if os.path.exists(frontend_dir):
    # Mount static files under '/' AFTER api routes so API endpoints match first
    app.mount("/", StaticFiles(directory=frontend_dir, html=True), name="frontend")
else:
    print(f"Warning: Frontend directory '{frontend_dir}' was not found. Statically served landing page will be unavailable.")

if __name__ == "__main__":
    import uvicorn
    print("Launching Uvicorn backend server. Point your browser to http://127.0.0.1:8000")
    # run with reload=False to avoid reloading lockup of the camera hardware port
    uvicorn.run("app:app", host="127.0.0.1", port=8000, reload=False)
