package com.slipsense.ui;

import com.slipsense.ai.AIImageDetector;
import com.slipsense.alerts.AlertManager;
import com.slipsense.alerts.AlertManager.AlertDispatchOutcome;
import com.slipsense.hardware.ESP32Communication;
import com.slipsense.hardware.ESP32Communication.HardwareStatus;
import com.slipsense.model.DetectionResult;
import com.slipsense.model.DetectionResult.Classification;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.time.format.DateTimeFormatter;

/**
 * Main Swing dashboard for SlipSense AI.
 *
 * Stage 2: Provides the complete, modern desktop UI layout including:
 * - Header with project title, description, and ESP32 connection badge
 * - Image Analysis section (upload, analyze, preview, result, confidence, alert status)
 * - Hardware Status section (Red LED, Green LED, Buzzer, ESP32 connection)
 * - Manual Testing section (Test Red LED, Test Green LED, Test Buzzer, All Outputs OFF)
 * - Detection History table
 * - Settings section (ESP32 IP address, connection test, hardware settings)
 */
public class Dashboard extends JFrame {

    // Color palette for a clean, modern light theme
    private static final Color BG_MAIN = new Color(243, 246, 250);
    private static final Color BG_CARD = Color.WHITE;
    private static final Color BG_HEADER = new Color(18, 34, 58);
    private static final Color BORDER_COLOR = new Color(218, 225, 235);
    private static final Color TEXT_PRIMARY = new Color(25, 35, 50);
    private static final Color TEXT_MUTED = new Color(100, 114, 130);

    private static final Color ACCENT_BLUE = new Color(37, 99, 235);
    private static final Color STATUS_RED = new Color(220, 38, 38);
    private static final Color STATUS_GREEN = new Color(22, 163, 74);
    private static final Color STATUS_AMBER = new Color(217, 119, 6);
    private static final Color STATUS_NEUTRAL = new Color(100, 116, 139);

    // Typography
    private static final Font FONT_TITLE = new Font("Segoe UI", Font.BOLD, 22);
    private static final Font FONT_SUBTITLE = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FONT_CARD_TITLE = new Font("Segoe UI", Font.BOLD, 15);
    private static final Font FONT_LABEL = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FONT_VALUE = new Font("Segoe UI", Font.BOLD, 15);

    // Header & Connection components
    private JLabel headerConnectionBadge;

    // Image Analysis components
    private JLabel imagePreviewLabel;
    private JLabel selectedFileLabel;
    private JLabel detectionResultValue;
    private JLabel confidenceValue;
    private JLabel alertStatusValue;
    private JButton uploadButton;
    private JButton analyzeButton;

    // Hardware Status components
    private JLabel esp32StatusValue;
    private JLabel redLedStatusValue;
    private JLabel greenLedStatusValue;
    private JLabel buzzerStatusValue;

    // Manual Testing buttons
    private JButton testRedLedButton;
    private JButton testGreenLedButton;
    private JButton testBuzzerButton;
    private JButton allOffButton;

    // Detection History table
    private DefaultTableModel historyTableModel;
    private JTable historyTable;

    // Settings components
    private JTextField esp32IpField;
    private JTextField esp32PortField;
    private JCheckBox autoTriggerAlertCheckbox;
    private JButton testConnectionButton;
    private JButton saveSettingsButton;

    // Stage 3: Image upload & preview state
    private File selectedImageFile;
    private BufferedImage selectedBufferedImage;
    private File lastDirectory;

    // Stage 4: AI image detector
    private final AIImageDetector aiDetector = new AIImageDetector();
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // Stage 8: ESP32 HTTP communication & alert manager
    private final ESP32Communication esp32 = new ESP32Communication();
    private final AlertManager alertManager = new AlertManager(esp32);

    public Dashboard() {
        setTitle("SlipSense AI – AI-Powered Wet-Floor Detection & Smart Hazard Alert System");
        setSize(1240, 820);
        setMinimumSize(new Dimension(1050, 700));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(BG_MAIN);
        setContentPane(root);

        root.add(createHeaderPanel(), BorderLayout.NORTH);
        root.add(createMainContentPanel(), BorderLayout.CENTER);

        wireStage2PlaceholderActions();
    }

    /**
     * Creates the top banner with title, project description, and live ESP32 connection status.
     */
    private JPanel createHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout(16, 4));
        header.setBackground(BG_HEADER);
        header.setBorder(new EmptyBorder(16, 24, 16, 24));

        JPanel titleBlock = new JPanel();
        titleBlock.setOpaque(false);
        titleBlock.setLayout(new BoxLayout(titleBlock, BoxLayout.Y_AXIS));

        JLabel titleLabel = new JLabel("SlipSense AI");
        titleLabel.setFont(FONT_TITLE);
        titleLabel.setForeground(Color.WHITE);

        JLabel descLabel = new JLabel(
                "AI-Powered Wet-Floor Detection and Smart Hazard Alert System (ESP32-CAM Wi-Fi Controller)"
        );
        descLabel.setFont(FONT_SUBTITLE);
        descLabel.setForeground(new Color(203, 213, 225));

        titleBlock.add(titleLabel);
        titleBlock.add(Box.createVerticalStrut(4));
        titleBlock.add(descLabel);

        headerConnectionBadge = createStatusBadge("ESP32: DISCONNECTED", STATUS_NEUTRAL);
        JPanel badgeWrapper = new JPanel(new GridBagLayout());
        badgeWrapper.setOpaque(false);
        badgeWrapper.add(headerConnectionBadge);

        header.add(titleBlock, BorderLayout.CENTER);
        header.add(badgeWrapper, BorderLayout.EAST);
        return header;
    }

    /**
     * Creates the main dashboard body:
     * Top area = Image Analysis (left) + Hardware Status, Manual Testing, and Settings (right).
     * Bottom area = Detection History table.
     */
    private JPanel createMainContentPanel() {
        JPanel container = new JPanel(new BorderLayout(12, 12));
        container.setOpaque(false);
        container.setBorder(new EmptyBorder(0, 16, 16, 16));

        JPanel rightColumn = new JPanel();
        rightColumn.setOpaque(false);
        rightColumn.setLayout(new BoxLayout(rightColumn, BoxLayout.Y_AXIS));
        rightColumn.add(createHardwareStatusPanel());
        rightColumn.add(Box.createVerticalStrut(12));
        rightColumn.add(createManualTestingPanel());
        rightColumn.add(Box.createVerticalStrut(12));
        rightColumn.add(createSettingsPanel());

        JPanel topGrid = new JPanel(new GridBagLayout());
        topGrid.setOpaque(false);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.gridy = 0;
        gbc.weighty = 1.0;

        gbc.gridx = 0;
        gbc.weightx = 0.58;
        gbc.insets = new Insets(0, 0, 0, 12);
        topGrid.add(createImageAnalysisPanel(), gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.42;
        gbc.insets = new Insets(0, 0, 0, 0);
        topGrid.add(rightColumn, gbc);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, topGrid, createHistoryPanel());
        splitPane.setResizeWeight(0.68);
        splitPane.setDividerSize(8);
        splitPane.setBorder(null);
        splitPane.setOpaque(false);

        container.add(splitPane, BorderLayout.CENTER);
        return container;
    }

    /**
     * Image Analysis card: Upload button, Analyze button, preview area, and classification readout.
     */
    private JPanel createImageAnalysisPanel() {
        JPanel card = createCard("Image Analysis");
        card.setLayout(new BorderLayout(12, 12));

        // Top toolbar
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        toolbar.setOpaque(false);

        uploadButton = createActionButton("Upload Floor Image", ACCENT_BLUE);
        analyzeButton = createActionButton("Analyze Image", new Color(15, 118, 110));
        analyzeButton.setEnabled(false);

        selectedFileLabel = new JLabel("No image selected");
        selectedFileLabel.setFont(FONT_LABEL);
        selectedFileLabel.setForeground(TEXT_MUTED);

        toolbar.add(uploadButton);
        toolbar.add(analyzeButton);
        toolbar.add(selectedFileLabel);

        // Center image preview
        imagePreviewLabel = new JLabel("Upload a floor photograph to preview it here", SwingConstants.CENTER);
        imagePreviewLabel.setFont(FONT_LABEL);
        imagePreviewLabel.setForeground(TEXT_MUTED);
        imagePreviewLabel.setOpaque(true);
        imagePreviewLabel.setBackground(new Color(248, 250, 252));
        imagePreviewLabel.setBorder(new LineBorder(BORDER_COLOR, 1));
        imagePreviewLabel.setPreferredSize(new Dimension(480, 280));
        imagePreviewLabel.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (selectedBufferedImage != null) {
                    updateImagePreview();
                }
            }
        });

        // Bottom result summary grid
        JPanel resultsPanel = new JPanel(new GridLayout(1, 3, 12, 0));
        resultsPanel.setOpaque(false);
        resultsPanel.setBorder(new EmptyBorder(6, 0, 0, 0));

        detectionResultValue = new JLabel("WAITING", SwingConstants.LEFT);
        confidenceValue = new JLabel("N/A", SwingConstants.LEFT);
        alertStatusValue = new JLabel("IDLE", SwingConstants.LEFT);

        resultsPanel.add(createMetricBox("Detection Result", detectionResultValue, TEXT_PRIMARY));
        resultsPanel.add(createMetricBox("Confidence Score", confidenceValue, TEXT_PRIMARY));
        resultsPanel.add(createMetricBox("Alert Status", alertStatusValue, STATUS_NEUTRAL));

        card.add(toolbar, BorderLayout.NORTH);
        card.add(imagePreviewLabel, BorderLayout.CENTER);
        card.add(resultsPanel, BorderLayout.SOUTH);
        return card;
    }

    /**
     * Hardware Status card: Red LED, Green LED, Buzzer, and ESP32 connection status.
     */
    private JPanel createHardwareStatusPanel() {
        JPanel card = createCard("Hardware Status");
        card.setLayout(new GridLayout(2, 2, 10, 10));

        esp32StatusValue = createStatusBadge("DISCONNECTED", STATUS_NEUTRAL);
        redLedStatusValue = createStatusBadge("OFF", STATUS_NEUTRAL);
        greenLedStatusValue = createStatusBadge("OFF", STATUS_NEUTRAL);
        buzzerStatusValue = createStatusBadge("OFF", STATUS_NEUTRAL);

        card.add(createStatusRow("ESP32 Connection", esp32StatusValue));
        card.add(createStatusRow("Red LED (Hazard)", redLedStatusValue));
        card.add(createStatusRow("Green LED (Safe)", greenLedStatusValue));
        card.add(createStatusRow("Passive Buzzer", buzzerStatusValue));
        return card;
    }

    /**
     * Manual Testing card: Individual buttons to test Red LED, Green LED, Buzzer, and All Outputs OFF.
     */
    private JPanel createManualTestingPanel() {
        JPanel card = createCard("Manual Hardware Testing");
        card.setLayout(new GridLayout(2, 2, 10, 10));

        testRedLedButton = createActionButton("Test Red LED", STATUS_RED);
        testGreenLedButton = createActionButton("Test Green LED", STATUS_GREEN);
        testBuzzerButton = createActionButton("Test Buzzer", STATUS_AMBER);
        allOffButton = createActionButton("All Outputs OFF", new Color(71, 85, 105));

        card.add(testRedLedButton);
        card.add(testGreenLedButton);
        card.add(testBuzzerButton);
        card.add(allOffButton);
        return card;
    }

    /**
     * Settings card: ESP32 IP address, port, connection test, and hardware alert behavior.
     */
    private JPanel createSettingsPanel() {
        JPanel card = createCard("Settings");
        card.setLayout(new GridBagLayout());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        JLabel ipLabel = new JLabel("ESP32 IP Address:");
        ipLabel.setFont(FONT_LABEL);
        esp32IpField = new JTextField("10.221.100.209");
        esp32IpField.setFont(FONT_LABEL);

        JLabel portLabel = new JLabel("Port:");
        portLabel.setFont(FONT_LABEL);
        esp32PortField = new JTextField("80", 5);
        esp32PortField.setFont(FONT_LABEL);

        autoTriggerAlertCheckbox = new JCheckBox("Automatically trigger ESP32 alert after analysis", true);
        autoTriggerAlertCheckbox.setFont(FONT_LABEL);
        autoTriggerAlertCheckbox.setOpaque(false);

        testConnectionButton = createActionButton("Test Connection", ACCENT_BLUE);
        saveSettingsButton = createActionButton("Save Settings", new Color(51, 65, 85));

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        card.add(ipLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(esp32IpField, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0;
        card.add(portLabel, gbc);

        gbc.gridx = 3;
        gbc.weightx = 0.25;
        card.add(esp32PortField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 4;
        gbc.weightx = 1.0;
        card.add(autoTriggerAlertCheckbox, gbc);

        JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttonRow.setOpaque(false);
        buttonRow.add(saveSettingsButton);
        buttonRow.add(testConnectionButton);

        gbc.gridy = 2;
        card.add(buttonRow, gbc);
        return card;
    }

    /**
     * Detection History card: Table displaying past floor analyses and alert statuses.
     */
    private JPanel createHistoryPanel() {
        JPanel card = createCard("Detection History");
        card.setLayout(new BorderLayout());

        String[] columns = {
                "Image Name",
                "Detection Result",
                "Confidence Score",
                "Date & Time",
                "Alert Status"
        };

        historyTableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        historyTable = new JTable(historyTableModel);
        historyTable.setFont(FONT_LABEL);
        historyTable.setRowHeight(26);
        historyTable.getTableHeader().setFont(FONT_BOLD);
        historyTable.setFillsViewportHeight(true);

        JScrollPane scrollPane = new JScrollPane(historyTable);
        scrollPane.setBorder(new LineBorder(BORDER_COLOR, 1));
        card.add(scrollPane, BorderLayout.CENTER);
        return card;
    }

    /**
     * Wires all UI button actions across Image Analysis, Manual Testing, and Settings.
     */
    private void wireStage2PlaceholderActions() {
        uploadButton.addActionListener(e -> handleUploadImage());
        analyzeButton.addActionListener(e -> handleAnalyzeImage());
        testRedLedButton.addActionListener(e -> sendManualCommand(true, false, false));
        testGreenLedButton.addActionListener(e -> sendManualCommand(false, true, false));
        testBuzzerButton.addActionListener(e -> sendManualCommand(false, false, true));
        allOffButton.addActionListener(e -> sendManualCommand(false, false, false));
        testConnectionButton.addActionListener(e -> handleTestConnection());
        saveSettingsButton.addActionListener(e -> {
            if (applySettingsToEsp32()) {
                showStageInfo("Settings saved (http://" + esp32.getIpAddress() + ":" + esp32.getPort() + ").");
            }
        });
    }

    /**
     * Validates and applies the IP address and port from Settings to ESP32Communication.
     */
    private boolean applySettingsToEsp32() {
        String ip = esp32IpField.getText().trim();
        String portText = esp32PortField.getText().trim();
        if (ip.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter a valid ESP32 IP address.", "Invalid Settings", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        int port;
        try {
            port = Integer.parseInt(portText);
            if (port < 1 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Port must be a number between 1 and 65535.", "Invalid Port", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        esp32.setIpAddress(ip);
        esp32.setPort(port);
        return true;
    }

    /**
     * Tests connectivity with GET /status and updates Hardware Status badges only if confirmed.
     */
    private void handleTestConnection() {
        if (!applySettingsToEsp32()) return;
        testConnectionButton.setEnabled(false);

        SwingWorker<HardwareStatus, Void> worker = new SwingWorker<>() {
            @Override
            protected HardwareStatus doInBackground() {
                return esp32.getStatus();
            }

            @Override
            protected void done() {
                testConnectionButton.setEnabled(true);
                try {
                    HardwareStatus status = get();
                    updateHardwareBadges(status);
                    if (status.connected()) {
                        showStageInfo("Connected to ESP32 at " + status.ip() + " (Wi-Fi RSSI: " + status.rssi() + " dBm).");
                    } else {
                        JOptionPane.showMessageDialog(
                                Dashboard.this,
                                "Unable to reach ESP32 at http://" + esp32.getIpAddress() + ":" + esp32.getPort()
                                        + "\n\n" + status.errorMessage(),
                                "ESP32 Connection Failed",
                                JOptionPane.ERROR_MESSAGE
                        );
                    }
                } catch (Exception ex) {
                    updateHardwareBadges(HardwareStatus.error(ex.getMessage()));
                }
            }
        };
        worker.execute();
    }

    /**
     * Sends a manual Red LED / Green LED / Buzzer command to the ESP32 and updates badges on confirmation.
     */
    private void sendManualCommand(boolean redOn, boolean greenOn, boolean buzzerOn) {
        if (!applySettingsToEsp32()) return;
        setManualButtonsEnabled(false);

        SwingWorker<HardwareStatus, Void> worker = new SwingWorker<>() {
            @Override
            protected HardwareStatus doInBackground() {
                return esp32.sendOutputs(redOn, greenOn, buzzerOn);
            }

            @Override
            protected void done() {
                setManualButtonsEnabled(true);
                try {
                    HardwareStatus status = get();
                    updateHardwareBadges(status);
                    if (!status.connected()) {
                        JOptionPane.showMessageDialog(
                                Dashboard.this,
                                "ESP32 command failed:\n" + status.errorMessage(),
                                "Hardware Communication Error",
                                JOptionPane.ERROR_MESSAGE
                        );
                    }
                } catch (Exception ex) {
                    updateHardwareBadges(HardwareStatus.error(ex.getMessage()));
                }
            }
        };
        worker.execute();
    }

    private void setManualButtonsEnabled(boolean enabled) {
        testRedLedButton.setEnabled(enabled);
        testGreenLedButton.setEnabled(enabled);
        testBuzzerButton.setEnabled(enabled);
        allOffButton.setEnabled(enabled);
    }

    /**
     * Updates the header and Hardware Status badges strictly from a confirmed ESP32 response.
     */
    private void updateHardwareBadges(HardwareStatus status) {
        if (status == null || !status.connected()) {
            headerConnectionBadge.setText("ESP32: DISCONNECTED");
            headerConnectionBadge.setBackground(STATUS_RED);
            esp32StatusValue.setText("DISCONNECTED");
            esp32StatusValue.setBackground(STATUS_RED);
            redLedStatusValue.setText("UNKNOWN");
            redLedStatusValue.setBackground(STATUS_NEUTRAL);
            greenLedStatusValue.setText("UNKNOWN");
            greenLedStatusValue.setBackground(STATUS_NEUTRAL);
            buzzerStatusValue.setText("UNKNOWN");
            buzzerStatusValue.setBackground(STATUS_NEUTRAL);
            return;
        }

        headerConnectionBadge.setText("ESP32: CONNECTED (" + status.ip() + ")");
        headerConnectionBadge.setBackground(STATUS_GREEN);
        esp32StatusValue.setText("CONNECTED");
        esp32StatusValue.setBackground(STATUS_GREEN);

        redLedStatusValue.setText(status.redLed() ? "ON" : "OFF");
        redLedStatusValue.setBackground(status.redLed() ? STATUS_RED : STATUS_NEUTRAL);

        greenLedStatusValue.setText(status.greenLed() ? "ON" : "OFF");
        greenLedStatusValue.setBackground(status.greenLed() ? STATUS_GREEN : STATUS_NEUTRAL);

        buzzerStatusValue.setText(status.buzzer() ? "ON" : "OFF");
        buzzerStatusValue.setBackground(status.buzzer() ? STATUS_AMBER : STATUS_NEUTRAL);
    }

    /**
     * Runs AI classification on the uploaded image in a background thread, then dispatches
     * the hardware alert to the ESP32 if auto-trigger is enabled.
     */
    private void handleAnalyzeImage() {
        if (selectedImageFile == null) {
            showStageInfo("Please upload a floor photograph first.");
            return;
        }
        applySettingsToEsp32();

        analyzeButton.setEnabled(false);
        detectionResultValue.setText("ANALYZING...");
        detectionResultValue.setForeground(TEXT_MUTED);
        confidenceValue.setText("...");
        alertStatusValue.setText("PENDING");
        alertStatusValue.setForeground(STATUS_NEUTRAL);

        final boolean autoAlert = autoTriggerAlertCheckbox.isSelected();

        SwingWorker<AnalysisAndAlert, Void> worker = new SwingWorker<>() {
            @Override
            protected AnalysisAndAlert doInBackground() {
                if (!aiDetector.isModelConfigured()) {
                    aiDetector.initialize();
                }
                DetectionResult aiResult = aiDetector.analyze(selectedImageFile);
                AlertDispatchOutcome alertOutcome = null;
                if (autoAlert && aiResult.getClassification() != Classification.MODEL_NOT_CONFIGURED) {
                    alertOutcome = alertManager.dispatchForClassification(aiResult.getClassification());
                }
                return new AnalysisAndAlert(aiResult, alertOutcome);
            }

            @Override
            protected void done() {
                analyzeButton.setEnabled(true);
                try {
                    AnalysisAndAlert combined = get();
                    DetectionResult result = combined.result();
                    AlertDispatchOutcome outcome = combined.alertOutcome();

                    String finalAlertStatus = result.getAlertStatus();
                    if (outcome != null) {
                        finalAlertStatus = outcome.statusText();
                        updateHardwareBadges(outcome.hardwareStatus());
                    } else if (!autoAlert && result.getClassification() != Classification.MODEL_NOT_CONFIGURED) {
                        finalAlertStatus = "Auto-Alert Disabled";
                    }

                    DetectionResult updated = new DetectionResult(
                            result.getImageName(),
                            result.getClassification(),
                            result.getConfidence(),
                            result.getTimestamp(),
                            finalAlertStatus
                    );
                    displayDetectionResult(updated);
                } catch (Exception ex) {
                    detectionResultValue.setText("ERROR");
                    detectionResultValue.setForeground(STATUS_RED);
                    confidenceValue.setText("N/A");
                    alertStatusValue.setText("Analysis Failed");
                }
            }
        };
        worker.execute();
    }

    private record AnalysisAndAlert(DetectionResult result, AlertDispatchOutcome alertOutcome) {
    }

    /**
     * Updates the UI readouts and Detection History table with the classification outcome.
     */
    private void displayDetectionResult(DetectionResult result) {
        Classification classification = result.getClassification();
        String resultText;
        Color resultColor;

        switch (classification) {
            case WET_FLOOR -> {
                resultText = "WET_FLOOR";
                resultColor = STATUS_RED;
            }
            case DRY_FLOOR -> {
                resultText = "DRY_FLOOR";
                resultColor = STATUS_GREEN;
            }
            case UNCERTAIN -> {
                resultText = "UNCERTAIN";
                resultColor = STATUS_AMBER;
            }
            case MODEL_NOT_CONFIGURED -> {
                resultText = "MODEL NOT CONFIGURED";
                resultColor = STATUS_AMBER;
            }
            default -> {
                resultText = "UNKNOWN";
                resultColor = STATUS_NEUTRAL;
            }
        }

        String confidenceText = (result.getConfidence() != null)
                ? String.format("%.1f%%", result.getConfidence() * 100.0)
                : "N/A";

        detectionResultValue.setText(resultText);
        detectionResultValue.setForeground(resultColor);
        confidenceValue.setText(confidenceText);
        alertStatusValue.setText(result.getAlertStatus());
        alertStatusValue.setForeground(STATUS_NEUTRAL);

        historyTableModel.insertRow(0, new Object[]{
                result.getImageName(),
                resultText,
                confidenceText,
                result.getTimestamp().format(TIME_FORMATTER),
                result.getAlertStatus()
        });

        if (classification == Classification.MODEL_NOT_CONFIGURED) {
            JOptionPane.showMessageDialog(
                    this,
                    "MODEL NOT CONFIGURED\n\n"
                            + "No trained ONNX model was found.\n"
                            + "To enable AI classification:\n"
                            + "1. Place a compatible model at: models/floor_classifier.onnx\n"
                            + "2. (Optional) Add class names in: models/labels.txt\n"
                            + "3. Click Analyze Image again.\n\n"
                            + "Details: " + aiDetector.getConfigurationNote(),
                    "AI Model Not Configured",
                    JOptionPane.WARNING_MESSAGE
            );
        }
    }

    /**
     * Opens a file chooser to select a floor photograph from computer storage or transferred mobile photos,
     * validates that it is a readable image, and renders an aspect-ratio-preserving preview.
     */
    private void handleUploadImage() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Select Floor Photograph");
        fileChooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        fileChooser.setAcceptAllFileFilterUsed(true);
        fileChooser.setFileFilter(new FileNameExtensionFilter(
                "Image Files (*.jpg, *.jpeg, *.png, *.bmp, *.gif)",
                "jpg", "jpeg", "png", "bmp", "gif"
        ));

        if (lastDirectory != null && lastDirectory.isDirectory()) {
            fileChooser.setCurrentDirectory(lastDirectory);
        }

        int choice = fileChooser.showOpenDialog(this);
        if (choice != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File chosenFile = fileChooser.getSelectedFile();
        lastDirectory = chosenFile.getParentFile();

        try {
            BufferedImage loadedImage = ImageIO.read(chosenFile);
            if (loadedImage == null) {
                JOptionPane.showMessageDialog(
                        this,
                        "The selected file could not be read as a supported image.\n"
                                + "Please choose a JPG, JPEG, PNG, BMP, or GIF photograph.",
                        "Unsupported Image Format",
                        JOptionPane.WARNING_MESSAGE
                );
                return;
            }

            selectedImageFile = chosenFile;
            selectedBufferedImage = loadedImage;

            selectedFileLabel.setText(String.format(
                    "%s (%d x %d px)",
                    chosenFile.getName(),
                    loadedImage.getWidth(),
                    loadedImage.getHeight()
            ));
            selectedFileLabel.setForeground(TEXT_PRIMARY);

            updateImagePreview();

            // Reset analysis readout for the newly uploaded image
            detectionResultValue.setText("READY");
            detectionResultValue.setForeground(TEXT_PRIMARY);
            confidenceValue.setText("N/A");
            alertStatusValue.setText("IDLE");
            alertStatusValue.setForeground(STATUS_NEUTRAL);

            analyzeButton.setEnabled(true);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(
                    this,
                    "Failed to load image: " + ex.getMessage(),
                    "Image Load Error",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    /**
     * Scales the loaded image to fit the preview label while preserving its aspect ratio.
     */
    private void updateImagePreview() {
        if (selectedBufferedImage == null) {
            return;
        }

        int boxWidth = Math.max(imagePreviewLabel.getWidth() - 12, 200);
        int boxHeight = Math.max(imagePreviewLabel.getHeight() - 12, 160);

        int imgWidth = selectedBufferedImage.getWidth();
        int imgHeight = selectedBufferedImage.getHeight();

        double scale = Math.min((double) boxWidth / imgWidth, (double) boxHeight / imgHeight);
        int targetWidth = Math.max(1, (int) Math.round(imgWidth * scale));
        int targetHeight = Math.max(1, (int) Math.round(imgHeight * scale));

        BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = scaled.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.drawImage(selectedBufferedImage, 0, 0, targetWidth, targetHeight, null);
        g2d.dispose();

        imagePreviewLabel.setText("");
        imagePreviewLabel.setIcon(new ImageIcon(scaled));
    }

    private void showStageInfo(String message) {
        JOptionPane.showMessageDialog(this, message, "SlipSense AI", JOptionPane.INFORMATION_MESSAGE);
    }

    // --- UI Helper Methods ---

    private JPanel createCard(String title) {
        JPanel card = new JPanel();
        card.setBackground(BG_CARD);
        card.setBorder(new CompoundBorder(
                BorderFactory.createTitledBorder(
                        new LineBorder(BORDER_COLOR, 1, true),
                        title,
                        javax.swing.border.TitledBorder.LEFT,
                        javax.swing.border.TitledBorder.TOP,
                        FONT_CARD_TITLE,
                        TEXT_PRIMARY
                ),
                new EmptyBorder(6, 10, 10, 10)
        ));
        return card;
    }

    private JPanel createMetricBox(String label, JLabel valueLabel, Color valueColor) {
        JPanel box = new JPanel(new BorderLayout(0, 4));
        box.setBackground(new Color(248, 250, 252));
        box.setBorder(new CompoundBorder(
                new LineBorder(BORDER_COLOR, 1),
                new EmptyBorder(8, 10, 8, 10)
        ));

        JLabel title = new JLabel(label);
        title.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        title.setForeground(TEXT_MUTED);

        valueLabel.setFont(FONT_VALUE);
        valueLabel.setForeground(valueColor);

        box.add(title, BorderLayout.NORTH);
        box.add(valueLabel, BorderLayout.CENTER);
        return box;
    }

    private JPanel createStatusRow(String label, JLabel badge) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setBackground(new Color(248, 250, 252));
        row.setBorder(new CompoundBorder(
                new LineBorder(BORDER_COLOR, 1),
                new EmptyBorder(8, 10, 8, 10)
        ));

        JLabel name = new JLabel(label);
        name.setFont(FONT_LABEL);
        name.setForeground(TEXT_PRIMARY);

        row.add(name, BorderLayout.CENTER);
        row.add(badge, BorderLayout.EAST);
        return row;
    }

    private JLabel createStatusBadge(String text, Color bgColor) {
        JLabel badge = new JLabel(text, SwingConstants.CENTER);
        badge.setFont(new Font("Segoe UI", Font.BOLD, 11));
        badge.setForeground(Color.WHITE);
        badge.setOpaque(true);
        badge.setBackground(bgColor);
        badge.setBorder(new EmptyBorder(4, 10, 4, 10));
        return badge;
    }

    private JButton createActionButton(String text, Color bgColor) {
        JButton button = new JButton(text);
        button.setFont(FONT_BOLD);
        button.setForeground(Color.WHITE);
        button.setBackground(bgColor);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        button.setBorder(new EmptyBorder(8, 14, 8, 14));
        button.setAlignmentX(Component.CENTER_ALIGNMENT);
        return button;
    }
}
