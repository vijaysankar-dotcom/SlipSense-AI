# AI Models Directory

Place your trained ONNX floor-classification model in this folder as:

```
models/floor_classifier.onnx
```

## Model Requirements

- **Format:** `.onnx` (compatible with ONNX Runtime)
- **Input Tensor:** 4D `float32` RGB image tensor (`[1, 3, H, W]` or `[1, H, W, 3]`, e.g. `224x224`), pixel values normalized to `0.0 - 1.0`.
- **Output Tensor:** Class logits or probabilities (`[1, 2]` or `[1, 3]`).
- **Optional Labels File:** Create `models/labels.txt` with one class name per line matching your model's output indices, for example:
  ```
  WET_FLOOR
  DRY_FLOOR
  UNCERTAIN
  ```
  If `labels.txt` is omitted:
  - For 3-class models: index `0` = `WET_FLOOR`, index `1` = `DRY_FLOOR`, index `2` = `UNCERTAIN`.
  - For 2-class models: index `0` = `DRY_FLOOR`, index `1` = `WET_FLOOR`.
- **Uncertainty Threshold:** Predictions with confidence below `60%` are automatically classified as `UNCERTAIN` so all hardware outputs remain safely OFF.

## Behavior When No Model Is Configured

If `models/floor_classifier.onnx` is missing:
- The application displays **MODEL NOT CONFIGURED**.
- No fake predictions or invented confidence scores are generated.
