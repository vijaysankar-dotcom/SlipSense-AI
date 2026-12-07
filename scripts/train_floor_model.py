"""
train_floor_model.py
Trains a real MobileNetV2 image classifier on your wet/dry floor photographs
and exports it to models/floor_classifier.onnx for SlipSense AI.

Usage:
  1. Put wet floor photos in:  training_data/WET_FLOOR/
  2. Put dry floor photos in:  training_data/DRY_FLOOR/
  3. Run:  python scripts/train_floor_model.py
"""

from pathlib import Path
import sys
import torch
import torch.nn as nn
from torch.utils.data import DataLoader
from torchvision import datasets, models, transforms

BASE_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = BASE_DIR / "training_data"
MODELS_DIR = BASE_DIR / "models"
ONNX_PATH = MODELS_DIR / "floor_classifier.onnx"
LABELS_PATH = MODELS_DIR / "labels.txt"

IMAGE_SIZE = 224
EPOCHS = 20
BATCH_SIZE = 8
LEARNING_RATE = 1e-3


class NormalizedClassifier(nn.Module):
    """Wraps MobileNetV2 with ImageNet normalization so Java can pass 0..1 RGB tensors."""

    def __init__(self, backbone: nn.Module):
        super().__init__()
        self.register_buffer("mean", torch.tensor([0.485, 0.456, 0.406]).view(1, 3, 1, 1))
        self.register_buffer("std", torch.tensor([0.229, 0.224, 0.225]).view(1, 3, 1, 1))
        self.backbone = backbone

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        x = (x - self.mean) / self.std
        return self.backbone(x)


def main() -> None:
    wet_dir = DATA_DIR / "WET_FLOOR"
    dry_dir = DATA_DIR / "DRY_FLOOR"
    wet_dir.mkdir(parents=True, exist_ok=True)
    dry_dir.mkdir(parents=True, exist_ok=True)

    train_tf = transforms.Compose([
        transforms.Resize((IMAGE_SIZE, IMAGE_SIZE)),
        transforms.RandomHorizontalFlip(),
        transforms.ColorJitter(brightness=0.15, contrast=0.15),
        transforms.ToTensor(),
    ])

    try:
        dataset = datasets.ImageFolder(root=str(DATA_DIR), transform=train_tf)
    except Exception as exc:
        print(f"[ERROR] Could not load images from {DATA_DIR}: {exc}")
        sys.exit(1)

    if len(dataset) < 4:
        print(f"[ERROR] Found only {len(dataset)} images in {DATA_DIR}.")
        print("Please add at least a few wet-floor photos to training_data/WET_FLOOR/")
        print("and dry-floor photos to training_data/DRY_FLOOR/ before training.")
        sys.exit(1)

    print(f"Found {len(dataset)} training images across classes: {dataset.classes}")
    loader = DataLoader(dataset, batch_size=min(BATCH_SIZE, len(dataset)), shuffle=True)

    backbone = models.mobilenet_v2(weights=models.MobileNet_V2_Weights.DEFAULT)
    for param in backbone.features.parameters():
        param.requires_grad = False
    backbone.classifier[1] = nn.Linear(backbone.last_channel, len(dataset.classes))

    model = NormalizedClassifier(backbone)
    criterion = nn.CrossEntropyLoss()
    optimizer = torch.optim.Adam(backbone.classifier.parameters(), lr=LEARNING_RATE)

    model.train()
    for epoch in range(1, EPOCHS + 1):
        running_loss = 0.0
        correct = 0
        total = 0
        for images, labels in loader:
            optimizer.zero_grad()
            outputs = model(images)
            loss = criterion(outputs, labels)
            loss.backward()
            optimizer.step()

            running_loss += loss.item() * images.size(0)
            preds = outputs.argmax(dim=1)
            correct += (preds == labels).sum().item()
            total += labels.size(0)

        acc = 100.0 * correct / max(1, total)
        print(f"Epoch {epoch}/{EPOCHS} - Loss: {running_loss / total:.4f} - Accuracy: {acc:.1f}%")

    model.eval()
    MODELS_DIR.mkdir(parents=True, exist_ok=True)

    dummy_input = torch.randn(1, 3, IMAGE_SIZE, IMAGE_SIZE)
    torch.onnx.export(
        model,
        dummy_input,
        str(ONNX_PATH),
        export_params=True,
        opset_version=13,
        input_names=["input"],
        output_names=["output"],
        dynamic_axes={"input": {0: "batch"}, "output": {0: "batch"}},
    )

    LABELS_PATH.write_text("\n".join(dataset.classes) + "\n", encoding="utf-8")
    print(f"\n[SUCCESS] Exported ONNX model to: {ONNX_PATH}")
    print(f"[SUCCESS] Saved class labels to:   {LABELS_PATH}")


if __name__ == "__main__":
    main()
