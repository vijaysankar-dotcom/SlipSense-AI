# SlipSense AI – AI-Powered Wet-Floor Detection and Smart Hazard Alert System

A BE Computer Science and Engineering mini project built from scratch using **Java 21**, **Java Swing**, **Maven**, **OpenCV**, **ONNX Runtime**, and an **ESP32-CAM** Wi-Fi alert controller.

> **Important Note:** SlipSense AI uses **AI-based image classification** on uploaded floor photographs. It does **not** claim to physically sense water, and does not use the OV2640 camera ribbon or any moisture sensor.

---

## 1. Project Architecture

1. **Java Swing Desktop Application (`src/main/java/com/slipsense/`):**
   - `Main.java` — Launches the Swing dashboard.
   - `ui/Dashboard.java` — Modern desktop UI (image upload & preview, AI analysis readout, hardware status badges, manual testing controls, detection history table, and ESP32 settings).
   - `ai/AIImageDetector.java` — Uses OpenCV to preprocess uploaded images and ONNX Runtime to classify them into `WET_FLOOR`, `DRY_FLOOR`, or `UNCERTAIN` (reports `MODEL NOT CONFIGURED` if no `.onnx` model is present).
   - `hardware/ESP32Communication.java` — Sends HTTP `GET /status` and `POST /alert` requests to the ESP32-CAM and parses JSON confirmations.
   - `alerts/AlertManager.java` — Maps AI classifications to ESP32 hardware outputs.
   - `model/DetectionResult.java` — Stores image name, classification, confidence score, timestamp, and alert status.
2. **ESP32-CAM Wi-Fi Controller (`firmware/SlipSense_ESP32.ino`):**
   - Connects to a 2.4 GHz Wi-Fi hotspot and hosts an HTTP server on port `80`.
   - Controls the Red LED, Green LED, and Passive Buzzer (via PWM + BC547 NPN transistor).

---

## 2. Hardware Components & Verified Pinout

### Components Used
- ESP32-CAM AI-Thinker board (used purely as a Wi-Fi controller)
- ESP32-CAM-MB USB programmer board (used for programming and 5V USB power)
- 830-point Breadboard
- Red LED + 220Ω resistor
- Green LED + 220Ω resistor
- Passive buzzer (`+` and `−` markings)
- BC547 NPN transistor + 1kΩ resistor
- Male-to-male jumper wires & USB-A to Micro-USB cable
- 5V USB power source (e.g., 5V USB charger)

### Verified GPIO Assignments
| Output | ESP32-CAM Pin | Driver Circuit | Behavior |
| :--- | :--- | :--- | :--- |
| **Red LED** | `GPIO13` | `220Ω` resistor → LED Anode (`+`), Cathode (`−`) → `GND` | ON for `WET_FLOOR` |
| **Green LED** | `GPIO14` | `220Ω` resistor → LED Anode (`+`), Cathode (`−`) → `GND` | ON for `DRY_FLOOR` |
| **Passive Buzzer** | `GPIO15` (PWM 2400 Hz) | `1kΩ` resistor → BC547 Base (middle); `3V3` → Buzzer `+`; Buzzer `−` → BC547 Collector (left); Emitter (right) → `GND` | Audible warning for `WET_FLOOR` |

*(Note: `GPIO4` was intentionally avoided because it is wired to the ESP32-CAM onboard white flash LED.)*

---

## 3. Running the Application

### Step 1: Power & Connect the ESP32-CAM
1. Connect your laptop and ESP32-CAM to the **same 2.4 GHz Wi-Fi / mobile hotspot**.
2. Power the ESP32-CAM on the breadboard using the **ESP32-CAM-MB** (`5V` → `5V`, `GND` → common breadboard `GND` rail).
3. Note the ESP32 IP address from your hotspot's **Connected Devices** list (or Serial Monitor at `115200` baud).

### Step 2: Configure the AI Model (Optional / Required for Classification)
1. Place your trained ONNX model at:
   `models/floor_classifier.onnx`
2. *(Optional)* Add class names in `models/labels.txt` (see `models/README.md` for details).
3. If no model is present, the app safely displays **`MODEL NOT CONFIGURED`** without generating fake predictions.

### Step 3: Build & Launch the Java App
```powershell
cd "C:\Users\Vijaya Sankar\.gemini\antigravity\scratch\SlipSenseAI_Project\SlipSenseAI"
mvn compile
mvn exec:java
```
*(Or use `"C:\Users\Vijaya Sankar\.maven\apache-maven-3.9.9\bin\mvn.cmd"` if `mvn` is not in PATH.)*

---

## 4. Demonstration & Verification Sequence (Tests 1–9)

| Test | What to Verify | Expected Result |
| :--- | :--- | :--- |
| **Test 1** | ESP32 Wi-Fi Connection | ESP32 connects to hotspot and obtains an IP address. |
| **Test 2** | `GET /status` | Browser or **Test Connection** shows `ESP32: CONNECTED` and all outputs `OFF`. |
| **Test 3** | **Test Red LED** | Physical Red LED turns ON; Red LED badge shows `ON`. |
| **Test 4** | **Test Green LED** | Physical Green LED turns ON; Green LED badge shows `ON`. |
| **Test 5** | **Test Buzzer** | Passive buzzer plays a steady 2400 Hz tone; Buzzer badge shows `ON`. |
| **Test 6** | Upload Wet-Floor Photo | Classification = `WET_FLOOR` → Red LED ON + Buzzer ON. |
| **Test 7** | Upload Dry-Floor Photo | Classification = `DRY_FLOOR` → Green LED ON + Buzzer OFF. |
| **Test 8** | Upload Unclear Photo | Classification = `UNCERTAIN` → All outputs remain OFF. |
| **Test 9** | Disconnect ESP32 / Wi-Fi | Java app reports connection failure and sets badges to `DISCONNECTED`. |
