import os
import shutil
import cv2
import numpy as np
from ultralytics import YOLO

class YOLODetector:
    def __init__(self, model_path="models/yolo11n.pt"):
        """
        Initializes the YOLOv11 detector.
        If the model is not present in model_path, downloads it and moves it there.
        """
        self.model_path = model_path
        
        # Resolve absolute path to models directory
        base_dir = os.path.dirname(os.path.abspath(__file__))
        self.abs_model_path = os.path.join(base_dir, model_path)
        os.makedirs(os.path.dirname(self.abs_model_path), exist_ok=True)
        
        print(f"Initializing YOLODetector with model: {self.abs_model_path}")
        
        # Check if the model is already in models/
        if not os.path.exists(self.abs_model_path):
            print(f"Model not found at {self.abs_model_path}. Downloading...")
            # Load default YOLO to download it (typically downloads to current working directory)
            model = YOLO("yolo11n.pt")
            
            # If it downloaded to the current working directory, move it to our target folder
            temp_path = os.path.join(os.getcwd(), "yolo11n.pt")
            if os.path.exists(temp_path) and os.path.abspath(temp_path) != os.path.abspath(self.abs_model_path):
                try:
                    shutil.move(temp_path, self.abs_model_path)
                    print(f"Successfully moved model to {self.abs_model_path}")
                except Exception as e:
                    print(f"Failed to move model: {e}. Loading from current directory instead.")
                    self.model = model
                    return
            
        self.model = YOLO(self.abs_model_path)
        
        # Neon-like BGR color palette for professional UI boxes
        self.colors = [
            (255, 59, 48),    # Neon Red
            (255, 149, 0),   # Neon Orange
            (255, 204, 0),   # Neon Yellow
            (76, 217, 100),  # Neon Green
            (90, 200, 250),  # Neon Cyan
            (52, 170, 220),  # Sky Blue
            (0, 122, 255),   # Royal Blue
            (88, 86, 214),   # Neon Violet
            (255, 45, 85),    # Hot Pink
            (142, 142, 147)  # Silver Slate
        ]

    def get_class_color(self, class_id):
        """Returns a premium BGR color based on class ID."""
        return self.colors[class_id % len(self.colors)]

    def detect(self, frame, conf_threshold=0.25):
        """
        Runs object detection on the frame.
        Returns:
            annotated_frame (np.ndarray): Frame with custom styled boxes and labels.
            detections (list): List of dicts with keys 'class_name', 'confidence', and 'box'.
        """
        # Run inference using YOLOv11
        results = self.model(frame, conf=conf_threshold, verbose=False)
        
        detections = []
        annotated_frame = frame.copy()
        
        if not results or len(results) == 0:
            return annotated_frame, detections
            
        result = results[0]
        boxes = result.boxes
        
        if boxes is not None:
            for box in boxes:
                # Extract coordinates
                xyxy = box.xyxy[0].cpu().numpy().tolist()
                x1, y1, x2, y2 = map(int, xyxy)
                
                # Extract confidence
                conf = float(box.conf[0].cpu().numpy())
                
                # Extract class id and label name
                class_id = int(box.cls[0].cpu().numpy())
                class_name = result.names[class_id]
                
                detections.append({
                    "class_name": class_name,
                    "confidence": conf,
                    "box": [x1, y1, x2, y2]
                })
                
                # ----------------- Premium Drawing Style -----------------
                color = self.get_class_color(class_id)
                
                # 1. Draw subtle bounding box
                cv2.rectangle(annotated_frame, (x1, y1), (x2, y2), color, 2, cv2.LINE_AA)
                
                # 2. Draw modern bounding box corner indicators for a techy feel
                corner_len = min(20, (x2 - x1) // 4, (y2 - y1) // 4)
                # Top-Left Corner
                cv2.line(annotated_frame, (x1, y1), (x1 + corner_len, y1), color, 4, cv2.LINE_AA)
                cv2.line(annotated_frame, (x1, y1), (x1, y1 + corner_len), color, 4, cv2.LINE_AA)
                # Top-Right Corner
                cv2.line(annotated_frame, (x2, y1), (x2 - corner_len, y1), color, 4, cv2.LINE_AA)
                cv2.line(annotated_frame, (x2, y1), (x2, y1 + corner_len), color, 4, cv2.LINE_AA)
                # Bottom-Left Corner
                cv2.line(annotated_frame, (x1, y2), (x1 + corner_len, y2), color, 4, cv2.LINE_AA)
                cv2.line(annotated_frame, (x1, y2), (x1, y2 - corner_len), color, 4, cv2.LINE_AA)
                # Bottom-Right Corner
                cv2.line(annotated_frame, (x2, y2), (x2 - corner_len, y2), color, 4, cv2.LINE_AA)
                cv2.line(annotated_frame, (x2, y2), (x2, y2 - corner_len), color, 4, cv2.LINE_AA)
                
                # 3. Draw sleek label badge
                label = f"{class_name} {conf*100:.1f}%"
                font = cv2.FONT_HERSHEY_SIMPLEX
                font_scale = 0.45
                thickness = 1
                
                # Calculate size of text for box placement
                (w, h), baseline = cv2.getTextSize(label, font, font_scale, thickness)
                
                # Ensure label stays within image boundary
                label_y1 = max(y1 - h - 10, 0)
                label_y2 = label_y1 + h + 8
                label_x1 = x1
                label_x2 = x1 + w + 12
                
                # Draw rounded-like rectangle background for label (solid fill)
                cv2.rectangle(annotated_frame, (label_x1, label_y1), (label_x2, label_y2), color, -1)
                
                # Put white text over the solid colored badge
                cv2.putText(
                    annotated_frame, 
                    label, 
                    (label_x1 + 6, label_y2 - baseline - 1), 
                    font, 
                    font_scale, 
                    (255, 255, 255), 
                    thickness, 
                    cv2.LINE_AA
                )
                
        return annotated_frame, detections
