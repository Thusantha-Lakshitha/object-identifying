import os
import shutil
import sys
import subprocess

# Ensure huggingface_hub is installed in our virtual environment
try:
    from huggingface_hub import hf_hub_download
except ImportError:
    print("Installing huggingface_hub library...")
    subprocess.check_call([sys.executable, "-m", "pip", "install", "huggingface_hub"])
    from huggingface_hub import hf_hub_download

# Target assets path mapping
assets_dir = os.path.join("app", "src", "main", "assets")
os.makedirs(assets_dir, exist_ok=True)
model_path = os.path.join(assets_dir, "yolov8n.tflite")

try:
    print("Downloading YOLOv8 nano TFLite model from SpotLab/YOLOv8Detection...")
    # Pull the model file
    downloaded_file = hf_hub_download(
        repo_id="SpotLab/YOLOv8Detection",
        filename="tflite_model.tflite",
        local_dir=".",
        local_dir_use_symlinks=False
    )
    
    if os.path.exists("tflite_model.tflite"):
        shutil.move("tflite_model.tflite", model_path)
        print(f"\n[OK] Successfully downloaded and mapped model to: {model_path}")
    else:
        print("\n[!] File not found in local directory after download.")
except Exception as e:
    print(f"\n[!] Hugging Face SDK download failed: {e}")
