import threading
import time
import cv2
import numpy as np
from detector import YOLODetector

class CameraManager:
    def __init__(self, model_path="models/yolo11n.pt"):
        """
        Manages the camera input and runs YOLO inference in a background thread
        to maintain a consistent frame rate and prevent API route blocking.
        """
        self.detector = YOLODetector(model_path)
        self.cap = None
        self.is_running = False
        self.thread = None
        
        # Thread safety locks and storage
        self.lock = threading.Lock()
        self.latest_frame = None
        self.latest_annotated = None
        self.latest_detections = []
        
        # Telemetry metrics
        self.fps = 0.0
        self.inference_time_ms = 0.0
        self.is_camera_available = False
        self.use_simulation = False
        self.conf_threshold = 0.25
        
        # Simulation parameters (oscillating patterns)
        self.sim_angle = 0.0

    def start(self):
        """Starts the background frame capturing and detection loop."""
        with self.lock:
            if self.is_running:
                return
            self.is_running = True
            self.thread = threading.Thread(target=self._run_loop, daemon=True)
            self.thread.start()
            print("Webcam capture and detection thread started.")

    def stop(self):
        """Stops the background loop and releases camera resources."""
        with self.lock:
            self.is_running = False
        if self.thread:
            self.thread.join(timeout=1.5)
            self.thread = None
        self._release_camera()
        print("Webcam capture and detection thread stopped.")

    def _release_camera(self):
        if self.cap is not None:
            self.cap.release()
            self.cap = None
        self.is_camera_available = False

    def update_settings(self, conf_threshold):
        """Updates the confidence threshold on the fly."""
        with self.lock:
            self.conf_threshold = conf_threshold

    def toggle_simulation(self, force_sim):
        """Forces simulation mode on/off (useful for debugging)."""
        with self.lock:
            if force_sim:
                self.use_simulation = True
                self._release_camera()
            else:
                self.use_simulation = False
                # The loop will attempt to reopen the camera on next iteration

    def _run_loop(self):
        prev_time = time.time()
        
        while True:
            # Check run state thread-safely
            with self.lock:
                if not self.is_running:
                    break
                conf_thresh = self.conf_threshold
                force_sim = self.use_simulation
                
            start_loop_time = time.time()
            
            # 1. Capture/Get frame
            frame = None
            if not force_sim:
                # If camera is not opened, try to open it
                if self.cap is None or not self.cap.isOpened():
                    print("Attempting to open camera index 0...")
                    # cv2.CAP_DSHOW is faster on Windows, or just regular index
                    self.cap = cv2.VideoCapture(0)
                    if self.cap.isOpened():
                        self.is_camera_available = True
                        self.use_simulation = False
                        print("Camera successfully opened.")
                    else:
                        print("Could not open camera. Initializing simulation mode.")
                        self.is_camera_available = False
                        self.use_simulation = True
                        self._release_camera()
                
                if self.cap and self.cap.isOpened():
                    ret, frame = self.cap.read()
                    if not ret:
                        print("Webcam disconnected or failed to read frame. Falling back to simulation.")
                        self.use_simulation = True
                        self._release_camera()
                        
            # If simulation is active (either forced or because camera failed)
            if frame is None:
                frame = self._generate_simulation_frame()
                self.use_simulation = True
            
            # 2. Run Object Detection
            start_inference = time.time()
            if self.use_simulation:
                annotated_frame, detections = self._simulate_detection(frame, conf_thresh)
            else:
                try:
                    annotated_frame, detections = self.detector.detect(frame, conf_thresh)
                except Exception as e:
                    print(f"Error during YOLO detection: {e}")
                    annotated_frame = frame.copy()
                    detections = []
            
            inference_duration = (time.time() - start_inference) * 1000.0
            
            # 3. Calculate metrics and update state
            curr_time = time.time()
            elapsed_time = curr_time - prev_time
            prev_time = curr_time
            
            current_fps = 1.0 / elapsed_time if elapsed_time > 0 else 30.0
            
            with self.lock:
                self.latest_frame = frame
                self.latest_annotated = annotated_frame
                self.latest_detections = detections
                # Apply running average to smooth out FPS numbers
                self.fps = 0.9 * self.fps + 0.1 * current_fps if self.fps > 0 else current_fps
                self.inference_time_ms = inference_duration
            
            # Sleep to match ~30 FPS (33ms) so we don't hog CPU resources in idle cycles
            loop_elapsed = time.time() - start_loop_time
            sleep_duration = max(0.005, 0.033 - loop_elapsed)
            time.sleep(sleep_duration)

    def _generate_simulation_frame(self):
        """Generates an aesthetic digital dark dashboard feed for visual diagnostics."""
        h, w = 480, 640
        frame = np.zeros((h, w, 3), dtype=np.uint8)
        
        # 1. Dark-slate gradient backdrop
        for y in range(h):
            c_val = int(18 + 12 * (y / h))
            frame[y, :] = (c_val + 4, c_val, 12)  # Navy tint
            
        # 2. Cyan grid lines
        grid_size = 40
        grid_color = (25, 22, 18)
        for x in range(0, w, grid_size):
            cv2.line(frame, (x, 0), (x, h), grid_color, 1)
        for y in range(0, h, grid_size):
            cv2.line(frame, (0, y), (w, y), grid_color, 1)
            
        # 3. Concentric target reticle in center
        cx, cy = w // 2, h // 2
        cv2.circle(frame, (cx, cy), 140, (35, 30, 24), 1, cv2.LINE_AA)
        cv2.circle(frame, (cx, cy), 80, (30, 26, 20), 1, cv2.LINE_AA)
        cv2.circle(frame, (cx, cy), 5, (50, 45, 35), -1, cv2.LINE_AA)
        
        # 4. Moving diagonal radar sweep line
        self.sim_angle = (self.sim_angle + 2.0) % 360.0
        rad = np.radians(self.sim_angle)
        rx = int(cx + 140 * np.cos(rad))
        ry = int(cy + 140 * np.sin(rad))
        cv2.line(frame, (cx, cy), (rx, ry), (60, 50, 40), 1, cv2.LINE_AA)
        
        # 5. Glowing text overlay labels
        cv2.putText(frame, "DIAGNOSTIC SIMULATION ACTIVE", (30, 45), 
                    cv2.FONT_HERSHEY_SIMPLEX, 0.6, (0, 165, 255), 2, cv2.LINE_AA)
        cv2.putText(frame, "Webcam index 0 not available. Running simulated pipeline.", (30, 70), 
                    cv2.FONT_HERSHEY_SIMPLEX, 0.4, (150, 150, 150), 1, cv2.LINE_AA)
        
        return frame

    def _simulate_detection(self, frame, conf_thresh):
        """Simulates bounding box detections tracking across the screen."""
        t = time.time()
        detections = []
        annotated = frame.copy()
        
        # Simulated Object 1: Person (walking back and forth)
        px_center = 160 + int(60 * np.sin(t * 0.6))
        py_center = 240 + int(10 * np.cos(t * 0.3))
        pw, ph = 140, 220
        p_box = [px_center - pw//2, py_center - ph//2, px_center + pw//2, py_center + ph//2]
        p_conf = 0.87 + 0.03 * np.sin(t * 2)
        
        # Simulated Object 2: Laptop (stationary on table)
        lx, ly = 380, 220
        lw, lh = 170, 120
        l_box = [lx, ly, lx + lw, ly + lh]
        l_conf = 0.79 + 0.02 * np.cos(t * 0.5)
        
        # Simulated Object 3: Cup (slightly vibrating table simulation)
        cx = 360 + int(3 * np.sin(t * 5.0))
        cy = 310
        cw, ch = 35, 45
        c_box = [cx, cy, cx + cw, cy + ch]
        c_conf = 0.64 + 0.05 * np.cos(t * 3.0)
        
        sim_data = [
            ("person", p_conf, p_box, 0),
            ("laptop", l_conf, l_box, 1),
            ("cup", c_conf, c_box, 2)
        ]
        
        for class_name, conf, box, class_id in sim_data:
            if conf >= conf_thresh:
                detections.append({
                    "class_name": class_name,
                    "confidence": conf,
                    "box": box
                })
                
                # Draw box details
                color = self.detector.get_class_color(class_id)
                x1, y1, x2, y2 = box
                
                # Sleek rectangle
                cv2.rectangle(annotated, (x1, y1), (x2, y2), color, 2, cv2.LINE_AA)
                
                # Accentuate corners
                corner_len = 15
                cv2.line(annotated, (x1, y1), (x1 + corner_len, y1), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x1, y1), (x1, y1 + corner_len), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x2, y1), (x2 - corner_len, y1), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x2, y1), (x2, y1 + corner_len), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x1, y2), (x1 + corner_len, y2), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x1, y2), (x1, y2 - corner_len), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x2, y2), (x2 - corner_len, y2), color, 4, cv2.LINE_AA)
                cv2.line(annotated, (x2, y2), (x2, y2 - corner_len), color, 4, cv2.LINE_AA)
                
                # Text badge
                label = f"{class_name} {conf*100:.1f}%"
                font = cv2.FONT_HERSHEY_SIMPLEX
                font_scale = 0.4
                thickness = 1
                (w, h), baseline = cv2.getTextSize(label, font, font_scale, thickness)
                
                label_y1 = max(y1 - h - 10, 0)
                label_y2 = label_y1 + h + 8
                label_x1 = x1
                label_x2 = x1 + w + 12
                
                cv2.rectangle(annotated, (label_x1, label_y1), (label_x2, label_y2), color, -1)
                cv2.putText(
                    annotated, 
                    label, 
                    (label_x1 + 6, label_y2 - baseline - 1), 
                    font, 
                    font_scale, 
                    (255, 255, 255), 
                    thickness, 
                    cv2.LINE_AA
                )
                
        return annotated, detections

    def get_latest_frame_bytes(self):
        """Returns the current annotated frame encoded as JPEG bytes."""
        with self.lock:
            frame = self.latest_annotated
            
        if frame is None:
            # Fallback loading frame
            loading = np.zeros((480, 640, 3), dtype=np.uint8)
            cv2.putText(loading, "Awaiting Camera Stream...", (180, 240), 
                        cv2.FONT_HERSHEY_SIMPLEX, 0.6, (140, 140, 140), 1, cv2.LINE_AA)
            _, jpeg = cv2.imencode('.jpg', loading)
            return jpeg.tobytes()
            
        _, jpeg = cv2.imencode('.jpg', frame)
        return jpeg.tobytes()

    def get_state(self):
        """Returns current operational statistics of the manager."""
        with self.lock:
            return {
                "webcam_available": self.is_camera_available,
                "is_simulating": self.use_simulation,
                "fps": round(self.fps, 1),
                "inference_time_ms": round(self.inference_time_ms, 1),
                "detections": self.latest_detections,
                "conf_threshold": self.conf_threshold
            }
