#!/usr/bin/env bash
# Скачивает YAMNet (TFLite, с метаданными) в assets приложения.
set -euo pipefail
DEST="$(dirname "$0")/../app/src/main/assets/yamnet.tflite"
URL="https://storage.googleapis.com/tfhub-lite-models/google/lite-model/yamnet/classification/tflite/1.tflite"
curl -fL "$URL" -o "$DEST"
echo "Saved: $DEST ($(du -h "$DEST" | cut -f1))"
