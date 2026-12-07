package com.slipsense.hardware;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Manages HTTP communication with the ESP32-CAM Wi-Fi alert controller.
 *
 * Strictly reports success only when the ESP32 returns HTTP 200 with a valid JSON payload.
 */
public class ESP32Communication {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(4);

    private final HttpClient httpClient;
    private final Gson gson;
    private String ipAddress = "10.221.100.209";
    private int port = 80;

    public ESP32Communication() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
        this.gson = new Gson();
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        if (ipAddress != null && !ipAddress.isBlank()) {
            this.ipAddress = ipAddress.trim();
        }
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        if (port > 0 && port <= 65535) {
            this.port = port;
        }
    }

    /**
     * Queries GET /status on the ESP32 to verify connectivity and read current output states.
     */
    public HardwareStatus getStatus() {
        String url = buildBaseUrl() + "/status";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        return executeAndParse(request);
    }

    /**
     * Sends explicit Red LED, Green LED, and Buzzer commands via POST /alert.
     */
    public HardwareStatus sendOutputs(boolean redOn, boolean greenOn, boolean buzzerOn) {
        String url = buildBaseUrl() + "/alert";
        JsonObject payload = new JsonObject();
        payload.addProperty("red", redOn);
        payload.addProperty("green", greenOn);
        payload.addProperty("buzzer", buzzerOn);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload)))
                .build();
        return executeAndParse(request);
    }

    /**
     * Turns all ESP32 outputs OFF.
     */
    public HardwareStatus allOutputsOff() {
        return sendOutputs(false, false, false);
    }

    private String buildBaseUrl() {
        return "http://" + ipAddress + ":" + port;
    }

    private HardwareStatus executeAndParse(HttpRequest request) {
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return HardwareStatus.error("HTTP " + response.statusCode() + ": " + response.body());
            }

            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            boolean wifiConnected = json.has("wifiConnected") && json.get("wifiConnected").getAsBoolean();
            boolean redLed = json.has("redLed") && json.get("redLed").getAsBoolean();
            boolean greenLed = json.has("greenLed") && json.get("greenLed").getAsBoolean();
            boolean buzzer = json.has("buzzer") && json.get("buzzer").getAsBoolean();
            String ip = json.has("ip") ? json.get("ip").getAsString() : ipAddress;
            int rssi = json.has("rssi") ? json.get("rssi").getAsInt() : 0;
            String message = json.has("message") ? json.get("message").getAsString() : "OK";

            return new HardwareStatus(true, wifiConnected, redLed, greenLed, buzzer, ip, rssi, message, null);
        } catch (Exception ex) {
            String msg = ex.getMessage();
            if (msg == null || msg.isBlank()) {
                msg = ex.getClass().getSimpleName();
            }
            return HardwareStatus.error("Connection failed: " + msg);
        }
    }

    /**
     * Immutable snapshot of the ESP32 hardware state confirmed by HTTP JSON response.
     */
    public record HardwareStatus(
            boolean connected,
            boolean wifiConnected,
            boolean redLed,
            boolean greenLed,
            boolean buzzer,
            String ip,
            int rssi,
            String message,
            String errorMessage
    ) {
        public static HardwareStatus error(String errorMessage) {
            return new HardwareStatus(false, false, false, false, false, "", 0, "", errorMessage);
        }
    }
}
