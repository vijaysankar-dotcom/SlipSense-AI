package com.slipsense.alerts;

import com.slipsense.hardware.ESP32Communication;
import com.slipsense.hardware.ESP32Communication.HardwareStatus;
import com.slipsense.model.DetectionResult.Classification;

/**
 * Coordinates hardware alert commands on the ESP32-CAM based on AI classification results.
 */
public class AlertManager {

    private final ESP32Communication esp32;

    public AlertManager(ESP32Communication esp32) {
        this.esp32 = esp32;
    }

    public ESP32Communication getEsp32() {
        return esp32;
    }

    /**
     * Sends the appropriate Red LED, Green LED, and Buzzer command for the given classification.
     * Never reports success unless the ESP32 confirms the command via HTTP 200 JSON.
     */
    public AlertDispatchOutcome dispatchForClassification(Classification classification) {
        if (classification == Classification.MODEL_NOT_CONFIGURED) {
            return new AlertDispatchOutcome(null, "Model Not Configured (No Alert)");
        }

        HardwareStatus status = switch (classification) {
            case WET_FLOOR -> esp32.sendOutputs(true, false, true);
            case DRY_FLOOR -> esp32.sendOutputs(false, true, false);
            case UNCERTAIN -> esp32.allOutputsOff();
            default -> esp32.allOutputsOff();
        };

        if (!status.connected()) {
            return new AlertDispatchOutcome(status, "ESP32 Error: " + status.errorMessage());
        }

        String summary = switch (classification) {
            case WET_FLOOR -> "Confirmed: Red LED ON + Buzzer ON";
            case DRY_FLOOR -> "Confirmed: Green LED ON";
            case UNCERTAIN -> "Confirmed: All Outputs OFF";
            default -> "Confirmed";
        };
        return new AlertDispatchOutcome(status, summary);
    }

    public record AlertDispatchOutcome(HardwareStatus hardwareStatus, String statusText) {
    }
}
