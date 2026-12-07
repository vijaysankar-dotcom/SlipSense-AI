package com.slipsense.ai;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;
import com.slipsense.model.DetectionResult;
import com.slipsense.model.DetectionResult.Classification;
import nu.pattern.OpenCV;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

import java.io.File;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Performs AI-based floor image classification using OpenCV for image preprocessing
 * and ONNX Runtime for model inference.
 *
 * If no compatible ONNX model is present in the models/ directory, this class
 * honestly reports MODEL_NOT_CONFIGURED and never fabricates predictions or scores.
 */
public class AIImageDetector implements AutoCloseable {

    private static final String DEFAULT_MODEL_PATH = "models/floor_classifier.onnx";
    private static final String DEFAULT_LABELS_PATH = "models/labels.txt";
    private static final double UNCERTAINTY_THRESHOLD = 0.60;

    private static boolean openCvLoaded = false;

    private final Path modelPath;
    private final Path labelsPath;
    private OrtEnvironment ortEnv;
    private OrtSession ortSession;
    private String configurationNote = "No ONNX model found at " + DEFAULT_MODEL_PATH;

    public AIImageDetector() {
        this(Paths.get(DEFAULT_MODEL_PATH), Paths.get(DEFAULT_LABELS_PATH));
    }

    public AIImageDetector(Path modelPath, Path labelsPath) {
        this.modelPath = modelPath;
        this.labelsPath = labelsPath;
        initialize();
    }

    private static synchronized void ensureOpenCvLoaded() {
        if (!openCvLoaded) {
            OpenCV.loadLocally();
            openCvLoaded = true;
        }
    }

    /**
     * Attempts to load the ONNX model if it exists on disk.
     */
    public final void initialize() {
        closeSession();

        if (!Files.exists(modelPath) || !Files.isRegularFile(modelPath)) {
            configurationNote = "Model file not found at: " + modelPath.toAbsolutePath();
            return;
        }

        try {
            ensureOpenCvLoaded();
            ortEnv = OrtEnvironment.getEnvironment();
            ortSession = ortEnv.createSession(modelPath.toAbsolutePath().toString(), new OrtSession.SessionOptions());
            configurationNote = "Loaded ONNX model: " + modelPath.getFileName();
        } catch (Exception ex) {
            closeSession();
            configurationNote = "Failed to load ONNX model: " + ex.getMessage();
        }
    }

    public boolean isModelConfigured() {
        return ortSession != null;
    }

    public String getConfigurationNote() {
        return configurationNote;
    }

    /**
     * Classifies the given floor photograph into WET_FLOOR, DRY_FLOOR, or UNCERTAIN.
     * Returns MODEL_NOT_CONFIGURED with null confidence if no trained model is loaded.
     */
    public DetectionResult analyze(File imageFile) {
        String fileName = (imageFile != null) ? imageFile.getName() : "N/A";
        LocalDateTime now = LocalDateTime.now();

        if (!isModelConfigured()) {
            return new DetectionResult(
                    fileName,
                    Classification.MODEL_NOT_CONFIGURED,
                    null,
                    now,
                    "Model Not Configured"
            );
        }

        if (imageFile == null || !imageFile.exists()) {
            return new DetectionResult(
                    fileName,
                    Classification.UNCERTAIN,
                    null,
                    now,
                    "Image file missing"
            );
        }

        try {
            Mat bgrImage = Imgcodecs.imread(imageFile.getAbsolutePath());
            if (bgrImage.empty()) {
                return new DetectionResult(
                        fileName,
                        Classification.UNCERTAIN,
                        null,
                        now,
                        "Unreadable image"
                );
            }

            String inputName = ortSession.getInputNames().iterator().next();
            NodeInfo inputInfo = ortSession.getInputInfo().get(inputName);
            TensorInfo tensorInfo = (TensorInfo) inputInfo.getInfo();
            long[] shape = tensorInfo.getShape();

            // Determine layout: NCHW [1, 3, H, W] vs NHWC [1, H, W, 3]
            boolean isNchw = shape.length == 4 && (shape[1] == 3 || shape[1] == 1);
            int height = 224;
            int width = 224;
            if (shape.length == 4) {
                if (isNchw) {
                    if (shape[2] > 0) height = (int) shape[2];
                    if (shape[3] > 0) width = (int) shape[3];
                } else {
                    if (shape[1] > 0) height = (int) shape[1];
                    if (shape[2] > 0) width = (int) shape[2];
                }
            }

            float[] inputData = preprocessImage(bgrImage, width, height, isNchw);
            long[] inputShape = isNchw
                    ? new long[]{1, 3, height, width}
                    : new long[]{1, height, width, 3};

            try (OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(inputData), inputShape);
                 OrtSession.Result result = ortSession.run(Collections.singletonMap(inputName, inputTensor))) {

                float[] rawScores = extractOutputScores(result);
                if (rawScores == null || rawScores.length == 0) {
                    return new DetectionResult(fileName, Classification.UNCERTAIN, null, now, "Empty model output");
                }

                double[] probabilities = toProbabilities(rawScores);
                int bestIndex = 0;
                for (int i = 1; i < probabilities.length; i++) {
                    if (probabilities[i] > probabilities[bestIndex]) {
                        bestIndex = i;
                    }
                }

                double bestConfidence = probabilities[bestIndex];
                Classification classification = mapIndexToClassification(bestIndex, probabilities.length, bestConfidence);

                return new DetectionResult(
                        fileName,
                        classification,
                        bestConfidence,
                        now,
                        "Pending Alert Dispatch"
                );
            }
        } catch (OrtException | IOException ex) {
            return new DetectionResult(
                    fileName,
                    Classification.UNCERTAIN,
                    null,
                    now,
                    "Inference error: " + ex.getMessage()
            );
        }
    }

    private float[] preprocessImage(Mat bgrImage, int width, int height, boolean isNchw) {
        Mat resized = new Mat();
        Imgproc.resize(bgrImage, resized, new Size(width, height));

        Mat rgb = new Mat();
        Imgproc.cvtColor(resized, rgb, Imgproc.COLOR_BGR2RGB);

        int channels = 3;
        byte[] pixels = new byte[width * height * channels];
        rgb.get(0, 0, pixels);

        float[] tensorData = new float[width * height * channels];
        if (isNchw) {
            int planeSize = width * height;
            for (int i = 0; i < planeSize; i++) {
                int base = i * 3;
                tensorData[i] = (pixels[base] & 0xFF) / 255.0f;
                tensorData[planeSize + i] = (pixels[base + 1] & 0xFF) / 255.0f;
                tensorData[2 * planeSize + i] = (pixels[base + 2] & 0xFF) / 255.0f;
            }
        } else {
            for (int i = 0; i < pixels.length; i++) {
                tensorData[i] = (pixels[i] & 0xFF) / 255.0f;
            }
        }

        resized.release();
        rgb.release();
        return tensorData;
    }

    private float[] extractOutputScores(OrtSession.Result result) throws OrtException {
        for (Map.Entry<String, OnnxValue> entry : result) {
            Object value = entry.getValue().getValue();
            if (value instanceof float[][] matrix && matrix.length > 0) {
                return matrix[0];
            }
            if (value instanceof float[] vector) {
                return vector;
            }
        }
        return null;
    }

    private double[] toProbabilities(float[] raw) {
        double sum = 0.0;
        boolean alreadyProbabilities = true;
        for (float v : raw) {
            if (v < 0.0f || v > 1.0f) {
                alreadyProbabilities = false;
            }
            sum += v;
        }

        double[] probs = new double[raw.length];
        if (alreadyProbabilities && Math.abs(sum - 1.0) < 0.05) {
            for (int i = 0; i < raw.length; i++) {
                probs[i] = raw[i];
            }
            return probs;
        }

        // Apply softmax to raw logits
        double max = raw[0];
        for (int i = 1; i < raw.length; i++) {
            if (raw[i] > max) max = raw[i];
        }
        double expSum = 0.0;
        for (int i = 0; i < raw.length; i++) {
            probs[i] = Math.exp(raw[i] - max);
            expSum += probs[i];
        }
        for (int i = 0; i < raw.length; i++) {
            probs[i] /= expSum;
        }
        return probs;
    }

    private Classification mapIndexToClassification(int index, int numClasses, double confidence) throws IOException {
        if (confidence < UNCERTAINTY_THRESHOLD) {
            return Classification.UNCERTAIN;
        }

        if (Files.exists(labelsPath)) {
            List<String> labels = Files.readAllLines(labelsPath);
            if (index < labels.size()) {
                String label = labels.get(index).trim().toUpperCase();
                if (label.contains("WET")) return Classification.WET_FLOOR;
                if (label.contains("DRY")) return Classification.DRY_FLOOR;
                return Classification.UNCERTAIN;
            }
        }

        // Default class ordering if labels.txt is not provided
        if (numClasses == 2) {
            return (index == 1) ? Classification.WET_FLOOR : Classification.DRY_FLOOR;
        }
        return switch (index) {
            case 0 -> Classification.WET_FLOOR;
            case 1 -> Classification.DRY_FLOOR;
            default -> Classification.UNCERTAIN;
        };
    }

    private void closeSession() {
        if (ortSession != null) {
            try {
                ortSession.close();
            } catch (Exception ignored) {
            }
            ortSession = null;
        }
    }

    @Override
    public void close() {
        closeSession();
    }
}
