/*
 * SlipSense_ESP32.ino
 * SlipSense AI - ESP32-CAM Wi-Fi Hazard Alert Controller (Stage 6)
 *
 * Hardware Pin Assignments (Verified in Stage 5):
 *   - Red LED   : GPIO 13 (via 220 ohm resistor to GND)
 *   - Green LED : GPIO 14 (via 220 ohm resistor to GND)
 *   - Buzzer    : GPIO 15 (via 1k ohm resistor -> BC547 Base; passive buzzer PWM)
 *
 * NOTE: No camera (OV2640) or moisture sensor libraries are used.
 *       The ESP32-CAM acts purely as a Wi-Fi HTTP alert controller.
 */

#include <WiFi.h>
#include <WebServer.h>

// ============================================================================
// 1. WI-FI CONFIGURATION (Update with your Wi-Fi / Mobile Hotspot details)
// ============================================================================
const char* WIFI_SSID     = "AndroidAP";
const char* WIFI_PASSWORD = "vjvjvjvj";

// ============================================================================
// 2. GPIO PIN ASSIGNMENTS (Must match Stage 5 Breadboard Wiring)
// ============================================================================
const int RED_LED_PIN   = 13;
const int GREEN_LED_PIN = 14;
const int BUZZER_PIN    = 15;

// Passive buzzer PWM settings
const int BUZZER_FREQ_HZ    = 2400;  // Audible resonant tone for passive buzzer
const int BUZZER_RES_BITS   = 8;
const int BUZZER_CHANNEL    = 0;     // Used on ESP32 Arduino Core 2.x

// ============================================================================
// 3. STATE & SERVER OBJECTS
// ============================================================================
WebServer server(80);

bool redLedState   = false;
bool greenLedState = false;
bool buzzerState   = false;

unsigned long lastWifiCheckMs = 0;
const unsigned long WIFI_CHECK_INTERVAL_MS = 10000;

// ============================================================================
// 4. HARDWARE CONTROL HELPERS (Supports both ESP32 Core 2.x and 3.x)
// ============================================================================
void setupBuzzerPwm() {
#if defined(ESP_ARDUINO_VERSION_MAJOR) && ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcAttach(BUZZER_PIN, BUZZER_FREQ_HZ, BUZZER_RES_BITS);
  ledcWriteTone(BUZZER_PIN, 0);
#else
  ledcSetup(BUZZER_CHANNEL, BUZZER_FREQ_HZ, BUZZER_RES_BITS);
  ledcAttachPin(BUZZER_PIN, BUZZER_CHANNEL);
  ledcWriteTone(BUZZER_CHANNEL, 0);
#endif
}

void setBuzzer(bool on) {
  buzzerState = on;
#if defined(ESP_ARDUINO_VERSION_MAJOR) && ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcWriteTone(BUZZER_PIN, on ? BUZZER_FREQ_HZ : 0);
#else
  ledcWriteTone(BUZZER_CHANNEL, on ? BUZZER_FREQ_HZ : 0);
#endif
}

void applyOutputs(bool redOn, bool greenOn, bool buzzerOn) {
  redLedState   = redOn;
  greenLedState = greenOn;

  digitalWrite(RED_LED_PIN, redOn ? HIGH : LOW);
  digitalWrite(GREEN_LED_PIN, greenOn ? HIGH : LOW);
  setBuzzer(buzzerOn);

  Serial.printf("[OUTPUTS] Red LED: %s | Green LED: %s | Buzzer: %s\n",
                redLedState ? "ON" : "OFF",
                greenLedState ? "ON" : "OFF",
                buzzerState ? "ON" : "OFF");
}

void allOutputsOff() {
  applyOutputs(false, false, false);
}

// ============================================================================
// 5. JSON RESPONSE & PARSING HELPERS
// ============================================================================
String buildStatusJson(const String& message) {
  String json = "{";
  json += "\"device\":\"SlipSense-ESP32\",";
  json += "\"wifiConnected\":" + String(WiFi.status() == WL_CONNECTED ? "true" : "false") + ",";
  json += "\"ip\":\"" + WiFi.localIP().toString() + "\",";
  json += "\"rssi\":" + String(WiFi.RSSI()) + ",";
  json += "\"redLed\":" + String(redLedState ? "true" : "false") + ",";
  json += "\"greenLed\":" + String(greenLedState ? "true" : "false") + ",";
  json += "\"buzzer\":" + String(buzzerState ? "true" : "false") + ",";
  json += "\"message\":\"" + message + "\"";
  json += "}";
  return json;
}

bool parseBoolToken(String token, bool& outValue) {
  token.trim();
  token.toLowerCase();
  if (token == "1" || token == "on" || token == "true") {
    outValue = true;
    return true;
  }
  if (token == "0" || token == "off" || token == "false") {
    outValue = false;
    return true;
  }
  return false;
}

// Extracts a simple boolean field like "red":true or "red":false from a JSON body
bool extractJsonBool(const String& body, const String& key, bool& found, bool& outValue) {
  found = false;
  String pattern = "\"" + key + "\"";
  int keyPos = body.indexOf(pattern);
  if (keyPos < 0) return true;

  int colonPos = body.indexOf(':', keyPos + pattern.length());
  if (colonPos < 0) return false;

  int valStart = colonPos + 1;
  while (valStart < (int)body.length() && isspace(body[valStart])) valStart++;

  if (body.startsWith("true", valStart)) {
    found = true;
    outValue = true;
    return true;
  }
  if (body.startsWith("false", valStart)) {
    found = true;
    outValue = false;
    return true;
  }
  return false;
}

// ============================================================================
// 6. HTTP ROUTE HANDLERS
// ============================================================================
void handleStatus() {
  Serial.println("[HTTP] GET /status");
  server.send(200, "application/json", buildStatusJson("ESP32 ready"));
}

void handleAlert() {
  String method = (server.method() == HTTP_POST) ? "POST" : "GET";
  Serial.println("[HTTP] " + method + " /alert");

  bool nextRed    = redLedState;
  bool nextGreen  = greenLedState;
  bool nextBuzzer = buzzerState;
  bool hasValidParam = false;

  // Option A: High-level state preset (?state=WET_FLOOR | DRY_FLOOR | UNCERTAIN | OFF)
  if (server.hasArg("state")) {
    String state = server.arg("state");
    state.trim();
    state.toUpperCase();

    if (state == "WET_FLOOR" || state == "WET") {
      nextRed = true; nextGreen = false; nextBuzzer = true;
      hasValidParam = true;
    } else if (state == "DRY_FLOOR" || state == "DRY") {
      nextRed = false; nextGreen = true; nextBuzzer = false;
      hasValidParam = true;
    } else if (state == "UNCERTAIN" || state == "OFF" || state == "ALL_OFF") {
      nextRed = false; nextGreen = false; nextBuzzer = false;
      hasValidParam = true;
    } else {
      server.send(400, "application/json", "{\"error\":\"Invalid state value. Use WET_FLOOR, DRY_FLOOR, UNCERTAIN, or OFF.\"}");
      return;
    }
  }

  // Option B: Individual query parameters (?red=on&green=off&buzzer=on)
  if (server.hasArg("red")) {
    if (!parseBoolToken(server.arg("red"), nextRed)) {
      server.send(400, "application/json", "{\"error\":\"Invalid 'red' value. Use on/off/true/false/1/0.\"}");
      return;
    }
    hasValidParam = true;
  }
  if (server.hasArg("green")) {
    if (!parseBoolToken(server.arg("green"), nextGreen)) {
      server.send(400, "application/json", "{\"error\":\"Invalid 'green' value. Use on/off/true/false/1/0.\"}");
      return;
    }
    hasValidParam = true;
  }
  if (server.hasArg("buzzer")) {
    if (!parseBoolToken(server.arg("buzzer"), nextBuzzer)) {
      server.send(400, "application/json", "{\"error\":\"Invalid 'buzzer' value. Use on/off/true/false/1/0.\"}");
      return;
    }
    hasValidParam = true;
  }

  // Option C: JSON body on POST ({"red":true,"green":false,"buzzer":true})
  if (!hasValidParam && server.hasArg("plain")) {
    String body = server.arg("plain");
    bool fRed = false, fGreen = false, fBuzzer = false;
    if (!extractJsonBool(body, "red", fRed, nextRed) ||
        !extractJsonBool(body, "green", fGreen, nextGreen) ||
        !extractJsonBool(body, "buzzer", fBuzzer, nextBuzzer)) {
      server.send(400, "application/json", "{\"error\":\"Malformed JSON boolean fields.\"}");
      return;
    }
    if (fRed || fGreen || fBuzzer) {
      hasValidParam = true;
    }
  }

  if (!hasValidParam) {
    server.send(400, "application/json",
                "{\"error\":\"No valid command supplied. Use ?state=... or ?red=...&green=...&buzzer=...\"}");
    return;
  }

  applyOutputs(nextRed, nextGreen, nextBuzzer);
  server.send(200, "application/json", buildStatusJson("Alert command applied"));
}

void handleNotFound() {
  server.send(404, "application/json", "{\"error\":\"Endpoint not found. Use GET /status or GET/POST /alert.\"}");
}

// ============================================================================
// 7. WI-FI CONNECTION & ARDUINO SETUP / LOOP
// ============================================================================
void connectToWiFi() {
  Serial.println();
  Serial.print("[WIFI] Connecting to SSID: ");
  Serial.println(WIFI_SSID);

  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  unsigned long startMs = millis();
  while (WiFi.status() != WL_CONNECTED && (millis() - startMs) < 20000) {
    delay(500);
    Serial.print(".");
  }
  Serial.println();

  if (WiFi.status() == WL_CONNECTED) {
    Serial.println("[WIFI] Connected successfully!");
    Serial.print("[WIFI] ESP32 IP Address: ");
    Serial.println(WiFi.localIP());
  } else {
    Serial.println("[WIFI] Connection timed out. Check SSID/password and 2.4 GHz hotspot.");
  }
}

void setup() {
  Serial.begin(115200);
  delay(300);
  Serial.println("\n=== SlipSense AI - ESP32-CAM Alert Controller ===");

  // Initialize output pins and force all outputs OFF at startup
  pinMode(RED_LED_PIN, OUTPUT);
  pinMode(GREEN_LED_PIN, OUTPUT);
  setupBuzzerPwm();
  allOutputsOff();

  connectToWiFi();

  server.on("/status", HTTP_GET, handleStatus);
  server.on("/alert", HTTP_GET, handleAlert);
  server.on("/alert", HTTP_POST, handleAlert);
  server.onNotFound(handleNotFound);

  server.begin();
  Serial.println("[HTTP] Server started on port 80.");
  Serial.println("[HTTP] Endpoints: GET /status | GET/POST /alert");
}

void loop() {
  server.handleClient();

  // Periodically check Wi-Fi health and reconnect if dropped
  unsigned long now = millis();
  if (now - lastWifiCheckMs >= WIFI_CHECK_INTERVAL_MS) {
    lastWifiCheckMs = now;
    if (WiFi.status() != WL_CONNECTED) {
      Serial.println("[WIFI] Connection lost. Attempting reconnect...");
      WiFi.disconnect();
      WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
    }
  }
}
