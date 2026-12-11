package com.example.kidshieldapp.utils

object Constants {
    const val FACE_MATCH_THRESHOLD = 0.28f
    
    // Model Paths
    const val YOLO_MODEL_PATH = "yolo11n.tflite" // Adjusted to existing file name
    const val VIT_MODEL_PATH = "vit_liveness.tflite"
    const val LVFACE_MODEL_PATH = "lvface_2025.tflite"
    const val MIVOLO_MODEL_PATH = "mivolo_age.tflite"
    const val MIVOLO_CHILD_AGE_WEIGHTS_PATH = "mivolo_child_age_weights.bin"

    // Model Input Sizes (Placeholders - adjust to actual models)
    const val YOLO_INPUT_SIZE = 640
    const val VIT_INPUT_SIZE = 224
    const val LVFACE_INPUT_SIZE = 112
    const val MIVOLO_INPUT_SIZE = 224
}
