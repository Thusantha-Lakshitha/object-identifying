/**
 * AI Vision Hub Dashboard Orchestration
 */

// API Endpoint configurations
const API_BASE = `${window.location.origin}/api`;
const STREAM_URL = `${API_BASE}/video_feed`;
const STATUS_URL = `${API_BASE}/status`;
const SETTINGS_URL = `${API_BASE}/settings`;

// UI Elements
const videoStream = document.getElementById('videoStream');
const streamOverlay = document.getElementById('streamOverlay');
const overlayMessage = document.getElementById('overlayMessage');
const retryButton = document.getElementById('retryButton');
const toggleStreamBtn = document.getElementById('toggleStreamBtn');
const refreshStreamBtn = document.getElementById('refreshStreamBtn');
const connectionStatus = document.getElementById('connectionStatus');
const sourceStatus = document.getElementById('sourceStatus');

const confSlider = document.getElementById('confSlider');
const confValue = document.getElementById('confValue');
const simToggle = document.getElementById('simToggle');

const detectionsList = document.getElementById('detectionsList');
const emptyListState = document.getElementById('emptyListState');
const detectionCount = document.getElementById('detectionCount');

const hudFps = document.getElementById('hudFps');
const hudLatency = document.getElementById('hudLatency');
const telLatency = document.getElementById('telLatency');
const telLatencyBar = document.getElementById('telLatencyBar');
const telSource = document.getElementById('telSource');
const telSourceSub = document.getElementById('telSourceSub');

// Help Modal Elements
const openDocs = document.getElementById('openDocs');
const docsModal = document.getElementById('docsModal');
const closeDocs = document.getElementById('closeDocs');

// Operational State
let isStreamActive = true;
let isConnected = false;
let pollingInterval = null;
let statusFailCount = 0;
const MAX_STATUS_FAILS = 3;

/**
 * 1. Initialize Application
 */
document.addEventListener('DOMContentLoaded', () => {
    // Start video feed stream
    startStream();
    
    // Start polling status
    startPolling();
    
    // Register listeners
    setupEventListeners();
});

/**
 * 2. Setup Event Listeners
 */
function setupEventListeners() {
    // Stream controls
    toggleStreamBtn.addEventListener('click', toggleStream);
    refreshStreamBtn.addEventListener('click', refreshStream);
    retryButton.addEventListener('click', () => {
        statusFailCount = 0;
        showOverlay(true, "Connecting to video pipeline...", true);
        startStream();
        startPolling();
    });
    
    // Settings controls
    let sliderDebounce;
    confSlider.addEventListener('input', (e) => {
        const val = e.target.value;
        confValue.innerText = `${val}%`;
        
        // Debounce updating backend by 180ms to avoid flooding requests
        clearTimeout(sliderDebounce);
        sliderDebounce = setTimeout(() => {
            sendSettings({ conf_threshold: val / 100 });
        }, 180);
    });
    
    simToggle.addEventListener('change', (e) => {
        sendSettings({ 
            conf_threshold: confSlider.value / 100, 
            force_simulation: e.target.checked 
        });
    });
    
    // Help Modal
    openDocs.addEventListener('click', (e) => {
        e.preventDefault();
        docsModal.classList.add('active');
    });
    closeDocs.addEventListener('click', () => docsModal.classList.remove('active'));
    docsModal.addEventListener('click', (e) => {
        if (e.target === docsModal) {
            docsModal.classList.remove('active');
        }
    });
}

/**
 * 3. Stream Controller
 */
function startStream() {
    isStreamActive = true;
    toggleStreamBtn.innerHTML = '<i class="fa-solid fa-pause"></i> Pause Stream';
    toggleStreamBtn.classList.remove('btn-secondary');
    toggleStreamBtn.classList.add('btn-primary');
    
    // Append timestamp query parameter to bypass browser caching
    videoStream.src = `${STREAM_URL}?t=${new Date().getTime()}`;
}

function stopStream() {
    isStreamActive = false;
    toggleStreamBtn.innerHTML = '<i class="fa-solid fa-play"></i> Resume Stream';
    toggleStreamBtn.classList.remove('btn-primary');
    toggleStreamBtn.classList.add('btn-secondary');
    
    // Detach src to stop active downloading
    videoStream.removeAttribute('src');
    showOverlay(true, "Stream Paused. Press Resume to reactivate camera input.", false);
}

function toggleStream() {
    if (isStreamActive) {
        stopStream();
    } else {
        showOverlay(false);
        startStream();
    }
}

function refreshStream() {
    showOverlay(true, "Restarting camera feed...", true);
    stopStream();
    setTimeout(() => {
        showOverlay(false);
        startStream();
    }, 800);
}

/**
 * 4. Polling Loop (API status telemetry)
 */
function startPolling() {
    if (pollingInterval) clearInterval(pollingInterval);
    
    // Poll telemetry at 4Hz (every 250ms)
    pollingInterval = setInterval(fetchStatus, 250);
    fetchStatus(); // First execution
}

function stopPolling() {
    if (pollingInterval) {
        clearInterval(pollingInterval);
        pollingInterval = null;
    }
}

async function fetchStatus() {
    try {
        const response = await fetch(STATUS_URL);
        if (!response.ok) throw new Error('API server status check failed');
        
        const data = await response.json();
        
        // Reset failures
        statusFailCount = 0;
        isConnected = true;
        
        // Update App Badges & Telemetry
        updateConnectionBadge(true);
        updateTelemetryUI(data);
        updateDetectionsList(data.detections);
        
        // Hide stream overlay loading spinner if stream should be running
        if (isStreamActive && streamOverlay.classList.contains('active')) {
            showOverlay(false);
        }
    } catch (error) {
        console.warn('Telemetry check failed:', error);
        statusFailCount++;
        
        if (statusFailCount >= MAX_STATUS_FAILS) {
            isConnected = false;
            updateConnectionBadge(false);
            stopPolling();
            stopStream();
            showOverlay(true, "API connection lost. Ensure Python server backend is active.", true);
        }
    }
}

/**
 * 5. Dynamic Settings Poster
 */
async function sendSettings(payload) {
    try {
        const response = await fetch(SETTINGS_URL, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify(payload)
        });
        
        if (!response.ok) throw new Error("Could not update settings");
        
        const data = await response.json();
        // Sync telemetry immediately from returned payload
        updateTelemetryUI(data.settings);
    } catch (err) {
        console.error("Error writing settings:", err);
    }
}

/**
 * 6. UI Updates
 */
function updateConnectionBadge(connected) {
    if (connected) {
        connectionStatus.className = "status-badge status-online";
        connectionStatus.innerHTML = '<span class="dot"></span><span class="label">Connected</span>';
    } else {
        connectionStatus.className = "status-badge status-offline";
        connectionStatus.innerHTML = '<span class="dot"></span><span class="label">Offline</span>';
    }
}

function updateTelemetryUI(state) {
    // 1. Camera Input Source status badge
    if (state.webcam_available && !state.is_simulating) {
        sourceStatus.className = "status-badge status-online";
        sourceStatus.innerHTML = '<i class="fa-solid fa-camera"></i><span class="label">Live Webcam</span>';
        
        telSource.innerText = "Webcam Input";
        telSourceSub.innerText = "Camera Port 0";
        simToggle.checked = false;
    } else {
        sourceStatus.className = "status-badge status-connecting";
        sourceStatus.innerHTML = '<i class="fa-solid fa-triangle-exclamation"></i><span class="label">Simulation Mode</span>';
        
        telSource.innerText = "Simulation";
        telSourceSub.innerText = "Diagnostic Feed";
        simToggle.checked = true;
    }
    
    // 2. HUD Telemetry
    hudFps.innerText = state.fps !== undefined ? state.fps : '--';
    hudLatency.innerText = state.inference_time_ms !== undefined ? `${state.inference_time_ms} ms` : '-- ms';
    
    // 3. Sidebar stats
    telLatency.innerText = `${state.inference_time_ms} ms`;
    // Map inference cost to visual progress bar (cap visual range at 80ms)
    const latencyPct = Math.min(100, (state.inference_time_ms / 80) * 100);
    telLatencyBar.style.width = `${latencyPct}%`;
    
    // If latency is high, change progress indicator color
    if (state.inference_time_ms > 45) {
        telLatencyBar.style.backgroundColor = 'var(--color-warning)';
    } else {
        telLatencyBar.style.backgroundColor = 'var(--color-primary)';
    }
    
    // Sync slider threshold position if changed externally
    if (state.conf_threshold !== undefined && document.activeElement !== confSlider) {
        const pctVal = Math.round(state.conf_threshold * 100);
        confSlider.value = pctVal;
        confValue.innerText = `${pctVal}%`;
    }
}

function updateDetectionsList(detections) {
    detectionCount.innerText = detections.length;
    
    if (!detections || detections.length === 0) {
        detectionsList.innerHTML = '';
        emptyListState.style.display = 'flex';
        return;
    }
    
    emptyListState.style.display = 'none';
    
    // Build list items efficiently
    let itemsHTML = '';
    detections.forEach(det => {
        const confPercent = Math.round(det.confidence * 100);
        const color = getClassColor(det.class_name);
        
        itemsHTML += `
            <li class="detection-item">
                <div class="item-info">
                    <div class="item-name-group">
                        <span class="item-bullet" style="background-color: ${color}; box-shadow: 0 0 8px ${color}"></span>
                        <span class="item-label">${det.class_name}</span>
                    </div>
                    <span class="item-conf" style="color: ${color}; background-color: ${color}1a">${confPercent}%</span>
                </div>
                <div class="item-progress-track">
                    <div class="item-progress-fill" style="width: ${confPercent}%; background-color: ${color}"></div>
                </div>
            </li>
        `;
    });
    detectionsList.innerHTML = itemsHTML;
}

/**
 * Helper: Class name string mapping to specific neon colors
 */
function getClassColor(className) {
    // Preset neon palette matches backend indexes roughly
    const colors = [
        '#ff3b30', // Neon Red (Person, human features)
        '#ff9500', // Neon Orange (Vehicles)
        '#ffcc00', // Neon Yellow (Small items, keys, food)
        '#4cd964', // Neon Green (Animals)
        '#5ac8fa', // Neon Cyan (Computers/Tech)
        '#34aadc', // Sky Blue (Books, documents)
        '#5856d6', // Neon Violet (Furniture, chairs)
        '#ff2d55', // Hot Pink (Accessories, cups)
        '#8e8e93'  // Silver Slate (Miscellaneous)
    ];
    
    // Hash function to make any class name resolve to a stable color index
    let hash = 0;
    for (let i = 0; i < className.length; i++) {
        hash = className.charCodeAt(i) + ((hash << 5) - hash);
    }
    const idx = Math.abs(hash) % colors.length;
    return colors[idx];
}

/**
 * Helper: Toggle Stream Overlay messages
 */
function showOverlay(show, message = "", showSpinner = false) {
    if (show) {
        streamOverlay.classList.add('active');
        overlayMessage.innerText = message;
        
        const spinner = streamOverlay.querySelector('.overlay-spinner');
        if (showSpinner) {
            spinner.style.display = 'block';
            retryButton.style.display = 'none';
        } else {
            spinner.style.display = 'none';
            retryButton.style.display = 'inline-flex';
        }
    } else {
        streamOverlay.classList.remove('active');
    }
}
