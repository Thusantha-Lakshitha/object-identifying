# PowerShell Setup Script for Android AI Vision Detector

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "Starting Android Mobile Project Setup..." -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

# 1. Create assets directory if it does not exist
$assetsFolder = "app\src\main\assets"
if (-not (Test-Path $assetsFolder)) {
    New-Item -ItemType Directory -Path $assetsFolder -Force | Out-Null
    Write-Host "[OK] Created assets directory at: $assetsFolder" -ForegroundColor Green
} else {
    Write-Host "[OK] Assets directory already exists." -ForegroundColor Green
}

# 2. Check and Download TFLite Model File
$modelFile = "app\src\main\assets\yolov8n.tflite"
if (-not (Test-Path $modelFile)) {
    Write-Host "Model file yolov8n.tflite is missing. Starting download manager..." -ForegroundColor Yellow
    $pythonExe = "..\object-detection-system\.venv\Scripts\python.exe"
    
    if (Test-Path $pythonExe) {
        & $pythonExe download_model.py
    } else {
        Write-Host "[!] Local Python virtual environment not found." -ForegroundColor Red
        Write-Host "Please place the yolov8n.tflite model in assets manually." -ForegroundColor Yellow
    }
} else {
    Write-Host "[OK] Model file yolov8n.tflite is already present in assets (12.2 MB)." -ForegroundColor Green
}

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "Setup Completed! Open Android Studio and run the project." -ForegroundColor Green
Write-Host "==========================================================" -ForegroundColor Cyan
