package com.example.kidshieldapp.ui

import android.graphics.RectF
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.kidshieldapp.camera.CameraManager
import com.example.kidshieldapp.camera.ImageUtils
import com.example.kidshieldapp.data.UserRepository
import com.example.kidshieldapp.ml.LivenessResult
import com.example.kidshieldapp.ml.LvFaceRecognizer
import com.example.kidshieldapp.ml.VitLivenessDetector
import com.example.kidshieldapp.ml.YoloFaceDetector
import com.example.kidshieldapp.utils.Constants
import com.example.kidshieldapp.utils.EmbeddingUtils
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

private const val TAG = "KidShield-Liveness"

// Tuned movement thresholds for high speed while reliably rejecting static photos/screens
// Optimized for a user naturally looking at the mobile screen rather than directly at the camera hole
private const val HEAD_MOVEMENT_THRESHOLD_DEGREES = 6.0f // Natural slight head angle change (nod/tilt/turn while watching screen)
private const val EYE_OPEN_THRESHOLD = 0.38f             // Baseline open eye probability (accommodating downward gaze at screen)
private const val EYE_DIP_DELTA = 0.18f                  // Eye probability drop from baseline
private const val EYE_CLOSED_THRESHOLD = 0.30f           // Explicit closed eye probability
private const val STATIC_SPOOF_TIMEOUT_MS = 6_000L       // 6s static face without dynamic signals = SPOOF
private const val MAX_SESSION_TIMEOUT_MS = 15_000L       // Total challenge timeout

enum class LivenessChallenge {
    WAITING_FOR_FACE,
    CHECKING_CONCURRENT_LIVENESS,
    ACTIVE_LIVENESS_PASSED
}

@OptIn(ExperimentalGetImage::class)
@Composable
fun AuthenticationScreen(
    onBack: () -> Unit,
    onViewProfiles: () -> Unit = {},
    onAuthResult: ((com.example.kidshieldapp.ml.AgeGroup) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    
    val userRepository = remember { UserRepository(context) }
    val yoloDetector = remember { YoloFaceDetector(context) }
    val livenessDetector = remember { VitLivenessDetector(context) }
    val faceRecognizer = remember { LvFaceRecognizer(context) }
    val ageEstimator = remember { com.example.kidshieldapp.ml.AgeEstimator(context) }
    val allUsers = remember { userRepository.getAllUsers() }
    val primaryUser = remember { userRepository.getPrimaryUser() }

    val mlKitDetector = remember {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .build()
        FaceDetection.getClient(options)
    }

    var liveEstimatedAgeRange by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Position your face inside the frame") }
    var resultText by remember { mutableStateOf("") }
    var statusColor by remember { mutableStateOf(Color.Unspecified) }
    var resultColor by remember { mutableStateOf(Color.Unspecified) }

    var isProcessing by remember { mutableStateOf(false) }
    var isAuthSuccessful by remember { mutableStateOf(false) }

    // Concurrent Liveness State
    var currentChallenge by remember { mutableStateOf(LivenessChallenge.WAITING_FOR_FACE) }
    var hasBlinked by remember { mutableStateOf(false) }
    var hasMovedHead by remember { mutableStateOf(false) }
    var blinkState by remember { mutableIntStateOf(0) } // 0 = baseline open, 1 = dip detected, 2 = recovery
    var baselineEyeOpen by remember { mutableFloatStateOf(0f) }
    var initialYaw by remember { mutableStateOf<Float?>(null) }
    var maxYawDiff by remember { mutableFloatStateOf(0f) }
    var initialPitch by remember { mutableStateOf<Float?>(null) }
    var maxPitchDiff by remember { mutableFloatStateOf(0f) }
    var livenessStatusMessage by remember { mutableStateOf("Look at screen naturally") }
    var challengeStartTime by remember { mutableLongStateOf(0L) }
    var consecutiveMissedFrames by remember { mutableIntStateOf(0) }
    var recognitionAttempts by remember { mutableIntStateOf(0) }

    fun resetLiveness(reason: String) {
        if (currentChallenge != LivenessChallenge.WAITING_FOR_FACE) {
            Log.d(TAG, "RESETTING LIVENESS STATE. Reason: $reason")
        }
        currentChallenge = LivenessChallenge.WAITING_FOR_FACE
        hasBlinked = false
        hasMovedHead = false
        blinkState = 0
        baselineEyeOpen = 0f
        initialYaw = null
        maxYawDiff = 0f
        initialPitch = null
        maxPitchDiff = 0f
        livenessStatusMessage = "Look at screen naturally"
        challengeStartTime = 0L
        consecutiveMissedFrames = 0
        recognitionAttempts = 0
        ageEstimator.reset()
    }

    fun retryAuthentication() {
        isAuthSuccessful = false
        isProcessing = false
        liveEstimatedAgeRange = null
        status = "Position your face inside the frame"
        resultText = ""
        statusColor = Color.Unspecified
        resultColor = Color.Unspecified
        recognitionAttempts = 0
        resetLiveness("User retry")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "KidShield AI",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Live Face Authentication",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            IconButton(onClick = onViewProfiles) {
                Icon(
                    imageVector = Icons.Default.List,
                    contentDescription = "Profiles",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Active Child Profile Card (from Database)
        if (primaryUser != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = primaryUser.name.take(1).uppercase(),
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = primaryUser.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "TARGET",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Enrolled Age: ${primaryUser.ageCategory} yrs • Gender: ${primaryUser.gender}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = "No profile in database. Please register a child first.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                    fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Camera Viewport with rounded corners and facial alignment guide
        Card(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            val analyzer = ImageAnalysis.Analyzer { imageProxy ->
                                if (isProcessing || isAuthSuccessful) {
                                    imageProxy.close()
                                    return@Analyzer
                                }

                                val t0 = System.currentTimeMillis()
                                val mediaImage = imageProxy.image
                                if (mediaImage == null) {
                                    imageProxy.close()
                                    return@Analyzer
                                }

                                isProcessing = true
                                val rotation = imageProxy.imageInfo.rotationDegrees
                                val frameW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                                val frameH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

                                val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                                mlKitDetector.process(inputImage)
                                    .addOnSuccessListener { faces ->
                                        val tMlKit = System.currentTimeMillis() - t0
                                        handleConcurrentLivenessAndRecognition(
                                            imageProxy = imageProxy,
                                            frameW = frameW,
                                            frameH = frameH,
                                            mlFaces = faces,
                                            yoloDetector = yoloDetector,
                                            primaryUser = primaryUser,
                                            allUsers = allUsers,
                                            livenessDetector = livenessDetector,
                                            faceRecognizer = faceRecognizer,
                                            ageEstimator = ageEstimator,
                                            currentChallenge = currentChallenge,
                                            hasBlinked = hasBlinked,
                                            hasMovedHead = hasMovedHead,
                                            blinkState = blinkState,
                                            baselineEyeOpen = baselineEyeOpen,
                                            initialYaw = initialYaw,
                                            maxYawDiff = maxYawDiff,
                                            initialPitch = initialPitch,
                                            maxPitchDiff = maxPitchDiff,
                                            challengeStartTime = challengeStartTime,
                                            consecutiveMissedFrames = consecutiveMissedFrames,
                                            recognitionAttempts = recognitionAttempts,
                                            tMlKit = tMlKit,
                                            onChallengeUpdate = { currentChallenge = it },
                                            onBlinkDetected = { hasBlinked = it },
                                            onHeadTurnDetected = { hasMovedHead = it },
                                            onBlinkStateUpdate = { blinkState = it },
                                            onBaselineEyeUpdate = { baselineEyeOpen = it },
                                            onYawUpdate = { initialYaw = it },
                                            onMaxYawDiffUpdate = { maxYawDiff = it },
                                            onPitchUpdate = { initialPitch = it },
                                            onMaxPitchDiffUpdate = { maxPitchDiff = it },
                                            onStartTimeUpdate = { challengeStartTime = it },
                                            onMissedFramesUpdate = { consecutiveMissedFrames = it },
                                            onRecognitionAttemptsUpdate = { recognitionAttempts = it },
                                            onStatusUpdate = { s, c -> status = s; statusColor = c },
                                            onResultUpdate = { r, c -> resultText = r; resultColor = c },
                                            onLivenessMsgUpdate = { livenessStatusMessage = it },
                                            onLiveAgeUpdate = { liveEstimatedAgeRange = it },
                                            onAuthSuccess = { ageGroup ->
                                                isAuthSuccessful = true
                                                onAuthResult?.invoke(ageGroup)
                                            },
                                            onReset = { resetLiveness(it) }
                                        )
                                    }
                                    .addOnCompleteListener {
                                        isProcessing = false
                                        imageProxy.close()
                                    }
                            }
                            val cameraManager = CameraManager(ctx, this, lifecycleOwner, analyzer)
                            cameraManager.startCamera()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Face Alignment Ring
                Box(
                    modifier = Modifier
                        .size(width = 220.dp, height = 280.dp)
                        .border(
                            width = 2.dp,
                            color = if (hasBlinked && hasMovedHead) Color(0xFF4CAF50) else Color.White.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(110.dp)
                        )
                )

                // Live Detected Age Range Overlay Badge
                liveEstimatedAgeRange?.let { range ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Face,
                                contentDescription = null,
                                tint = Color(0xFFFFD54F),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Age Range: $range",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Dual Liveness Indicators (Blink & Movement)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Blink check chip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (hasBlinked) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (hasBlinked) Icons.Default.Check else Icons.Default.Face,
                        contentDescription = null,
                        tint = if (hasBlinked) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (hasBlinked) "Blink Verified" else "Blink Eyes",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasBlinked) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Head movement chip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (hasMovedHead) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (hasMovedHead) Icons.Default.Check else Icons.Default.Refresh,
                        contentDescription = null,
                        tint = if (hasMovedHead) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (hasMovedHead) "Motion Verified" else "Nod / Turn Head",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasMovedHead) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Status & Result Display Card
        val isAllowed = resultText.contains("ALLOW", ignoreCase = true)
        val isDenied = resultText.contains("DENIED", ignoreCase = true)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isAllowed -> Color(0xFFE8F5E9)
                    isDenied -> Color(0xFFFFEBEE)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "STATUS: $status",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isAllowed -> Color(0xFF2E7D32)
                        isDenied -> Color(0xFFC62828)
                        else -> MaterialTheme.colorScheme.primary
                    }
                )

                if (resultText.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(
                        color = if (isAllowed) Color(0xFF81C784) else if (isDenied) Color(0xFFE57373) else MaterialTheme.colorScheme.outlineVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = resultText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isAllowed) Color(0xFF1B5E20) else Color(0xFFB71C1C)
                    )
                }

                if (isAuthSuccessful || isDenied) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { retryAuthentication() },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAllowed) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AUTHENTICATE AGAIN", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun handleConcurrentLivenessAndRecognition(
    imageProxy: ImageProxy,
    frameW: Int,
    frameH: Int,
    mlFaces: List<com.google.mlkit.vision.face.Face>,
    yoloDetector: YoloFaceDetector,
    primaryUser: com.example.kidshieldapp.data.User?,
    allUsers: List<com.example.kidshieldapp.data.User>,
    livenessDetector: VitLivenessDetector,
    faceRecognizer: LvFaceRecognizer,
    ageEstimator: com.example.kidshieldapp.ml.AgeEstimator,
    currentChallenge: LivenessChallenge,
    hasBlinked: Boolean,
    hasMovedHead: Boolean,
    blinkState: Int,
    baselineEyeOpen: Float,
    initialYaw: Float?,
    maxYawDiff: Float,
    initialPitch: Float?,
    maxPitchDiff: Float,
    challengeStartTime: Long,
    consecutiveMissedFrames: Int,
    recognitionAttempts: Int,
    tMlKit: Long,
    onChallengeUpdate: (LivenessChallenge) -> Unit,
    onBlinkDetected: (Boolean) -> Unit,
    onHeadTurnDetected: (Boolean) -> Unit,
    onBlinkStateUpdate: (Int) -> Unit,
    onBaselineEyeUpdate: (Float) -> Unit,
    onYawUpdate: (Float?) -> Unit,
    onMaxYawDiffUpdate: (Float) -> Unit,
    onPitchUpdate: (Float?) -> Unit,
    onMaxPitchDiffUpdate: (Float) -> Unit,
    onStartTimeUpdate: (Long) -> Unit,
    onMissedFramesUpdate: (Int) -> Unit,
    onRecognitionAttemptsUpdate: (Int) -> Unit,
    onStatusUpdate: (String, Color) -> Unit,
    onResultUpdate: (String, Color) -> Unit,
    onLivenessMsgUpdate: (String) -> Unit,
    onLiveAgeUpdate: (String) -> Unit,
    onAuthSuccess: (com.example.kidshieldapp.ml.AgeGroup) -> Unit,
    onReset: (String) -> Unit
) {
    val currentTime = System.currentTimeMillis()

    // 1. Presence & Multi-face Guard
    if (mlFaces.isEmpty()) {
        val newMissed = consecutiveMissedFrames + 1
        onMissedFramesUpdate(newMissed)
        Log.d(TAG, "No face detected in frame (missed count=$newMissed, state=$currentChallenge)")
        if (newMissed >= 6) {
            onStatusUpdate("NO FACE DETECTED", Color.Red)
            onReset("No faces found for consecutive frames")
        }
        return
    }

    if (consecutiveMissedFrames > 0) {
        onMissedFramesUpdate(0)
    }

    if (mlFaces.size > 1) {
        onStatusUpdate("Multiple Faces Detected", Color.Blue)
        onLivenessMsgUpdate("Please show only one face")
        onReset("Multiple faces detected")
        return
    }

    val mlFace = mlFaces.first()

    // Fast Craniofacial Landmark Age Ratio (Zero Bitmap Allocation)
    val leftEye = mlFace.getLandmark(com.google.mlkit.vision.face.FaceLandmark.LEFT_EYE)?.position
    val rightEye = mlFace.getLandmark(com.google.mlkit.vision.face.FaceLandmark.RIGHT_EYE)?.position
    val noseBase = mlFace.getLandmark(com.google.mlkit.vision.face.FaceLandmark.NOSE_BASE)?.position
    val bottomMouth = mlFace.getLandmark(com.google.mlkit.vision.face.FaceLandmark.MOUTH_BOTTOM)?.position
    val mouthLeft = mlFace.getLandmark(com.google.mlkit.vision.face.FaceLandmark.MOUTH_LEFT)?.position
    val mouthRight = mlFace.getLandmark(com.google.mlkit.vision.face.FaceLandmark.MOUTH_RIGHT)?.position
    val mouthY = bottomMouth?.y ?: if (mouthLeft != null && mouthRight != null) (mouthLeft.y + mouthRight.y) / 2f else null

    if (leftEye != null && rightEye != null && noseBase != null && mouthY != null) {
        val eyeMidY = (leftEye.y + rightEye.y) / 2f
        val eyeToMouthDist = mouthY - eyeMidY
        val noseToMouthDist = mouthY - noseBase.y
        if (eyeToMouthDist > 10f) {
            val rLower = (noseToMouthDist / eyeToMouthDist).coerceIn(0.20f, 0.65f)
            val liveBand = when {
                rLower <= 0.37f -> "0–4 years"
                rLower <= 0.43f -> "5–8 years"
                rLower <= 0.48f -> "9–12 years"
                else -> "18+ years"
            }
            onLiveAgeUpdate(liveBand)
        }
    }

    // 2. Quality Gate: Face Size and Centering (checked without Bitmap allocation)
    val box = mlFace.boundingBox
    val faceWidth = box.width()

    if (faceWidth < 80 || faceWidth.toFloat() / frameW < 0.08f) {
        onLivenessMsgUpdate("Please move closer to the camera")
        return
    }

    val centerX = box.centerX()
    val centerY = box.centerY()
    if (centerX < frameW * 0.05f || centerX > frameW * 0.95f ||
        centerY < frameH * 0.05f || centerY > frameH * 0.95f) {
        onLivenessMsgUpdate("Center your face in the camera frame")
        return
    }

    // 3. Challenge Timer Tracking
    if (challengeStartTime == 0L && currentChallenge != LivenessChallenge.WAITING_FOR_FACE) {
        onStartTimeUpdate(currentTime)
    }

    // 4. Anti-Spoofing Guarantee: Static Photo Detection Timeout
    if (challengeStartTime > 0 && currentTime - challengeStartTime > STATIC_SPOOF_TIMEOUT_MS) {
        if (!hasBlinked || !hasMovedHead) {
            // A static photo or replay screen held steadily will have 0 yaw/pitch variance and 0 blink dynamics
            Log.w(TAG, "Static Spoof Timeout: Continuous face present for ${(currentTime - challengeStartTime)/1000}s without live signals (Blink=$hasBlinked, Head=$hasMovedHead). Rejecting as SPOOF.")
            onStatusUpdate("SPOOF FACE DETECTED", Color.Red)
            onResultUpdate("DENIED\nStatic Photo / Spoof Detected", Color.Red)
            onReset("Static Spoof")
            return
        }
    }

    if (challengeStartTime > 0 && currentTime - challengeStartTime > MAX_SESSION_TIMEOUT_MS) {
        Log.w(TAG, "Session Timeout after ${(currentTime - challengeStartTime)/1000}s.")
        onStatusUpdate("CHALLENGE TIMEOUT", Color.Yellow)
        onResultUpdate("Try Again", Color.Yellow)
        onReset("Session Timeout")
        return
    }

    // 5. State Machine: Concurrent Evaluation
    when (currentChallenge) {
        LivenessChallenge.WAITING_FOR_FACE -> {
            onChallengeUpdate(LivenessChallenge.CHECKING_CONCURRENT_LIVENESS)
            onStartTimeUpdate(currentTime)
            onYawUpdate(mlFace.headEulerAngleY)
            onPitchUpdate(mlFace.headEulerAngleX)
            val leftProb = mlFace.leftEyeOpenProbability ?: 0.5f
            val rightProb = mlFace.rightEyeOpenProbability ?: 0.5f
            onBaselineEyeUpdate((leftProb + rightProb) / 2f)
            Log.d(TAG, "Initialized Concurrent Liveness at t=$currentTime, initialYaw=${mlFace.headEulerAngleY}, initialPitch=${mlFace.headEulerAngleX}")
        }

        LivenessChallenge.CHECKING_CONCURRENT_LIVENESS -> {
            val currentYaw = mlFace.headEulerAngleY
            val baseYaw = initialYaw ?: currentYaw
            val yawDiff = kotlin.math.abs(currentYaw - baseYaw)
            if (yawDiff > maxYawDiff) {
                onMaxYawDiffUpdate(yawDiff)
            }

            val currentPitch = mlFace.headEulerAngleX
            val basePitch = initialPitch ?: currentPitch
            val pitchDiff = kotlin.math.abs(currentPitch - basePitch)
            if (pitchDiff > maxPitchDiff) {
                onMaxPitchDiffUpdate(pitchDiff)
            }

            val leftProb = mlFace.leftEyeOpenProbability ?: 0.5f
            val rightProb = mlFace.rightEyeOpenProbability ?: 0.5f
            val avgEyeProb = (leftProb + rightProb) / 2f

            // Concurrent Head Movement Check (threshold = 6.0 degrees, accepts horizontal turn or vertical nod while watching screen)
            var currentHasMovedHead = hasMovedHead
            val isHeadTurn = (yawDiff >= HEAD_MOVEMENT_THRESHOLD_DEGREES || maxYawDiff >= HEAD_MOVEMENT_THRESHOLD_DEGREES)
            val isHeadNod = (pitchDiff >= HEAD_MOVEMENT_THRESHOLD_DEGREES || maxPitchDiff >= HEAD_MOVEMENT_THRESHOLD_DEGREES)
            if (!currentHasMovedHead && (isHeadTurn || isHeadNod)) {
                currentHasMovedHead = true
                onHeadTurnDetected(true)
                Log.d(TAG, "LIVE SIGNAL: Head movement confirmed! yawDiff=$yawDiff, pitchDiff=$pitchDiff >= $HEAD_MOVEMENT_THRESHOLD_DEGREES")
            }

            // Concurrent Blink Check (natural dip + recovery, supports normal screen-gaze eye openness)
            var currentHasBlinked = hasBlinked
            if (!currentHasBlinked) {
                when (blinkState) {
                    0 -> {
                        if (avgEyeProb >= EYE_OPEN_THRESHOLD) {
                            onBaselineEyeUpdate(avgEyeProb)
                            onBlinkStateUpdate(1)
                        }
                    }
                    1 -> {
                        val drop = baselineEyeOpen - avgEyeProb
                        if (avgEyeProb <= EYE_CLOSED_THRESHOLD || drop >= EYE_DIP_DELTA) {
                            onBlinkStateUpdate(2)
                            Log.d(TAG, "LIVE SIGNAL: Blink dip registered! avgEyeProb=$avgEyeProb, drop=$drop")
                        }
                    }
                    2 -> {
                        if (avgEyeProb >= EYE_OPEN_THRESHOLD) {
                            currentHasBlinked = true
                            onBlinkDetected(true)
                            Log.d(TAG, "LIVE SIGNAL: Blink recovery confirmed! avgEyeProb=$avgEyeProb")
                        }
                    }
                }
            }

            // Real-time Visual Progress Indicator
            val blinkIcon = if (currentHasBlinked) "[✓] Blink" else "[ ] Blink"
            val headIcon = if (currentHasMovedHead) "[✓] Move Head" else "[ ] Move Head"
            onLivenessMsgUpdate("Natural Check: $blinkIcon  $headIcon")
            onStatusUpdate("Look at screen naturally...", Color.Cyan)

            val elapsedMs = if (challengeStartTime > 0) currentTime - challengeStartTime else 0
            Log.d(TAG, "Frame (ZeroCopy MLKit=${tMlKit}ms) | Elapsed=${elapsedMs}ms | yawDiff=%.1f/pitchDiff=%.1f (thresh=%.1f) | eye=%.2f (step=$blinkState) | Blink=$currentHasBlinked Head=$currentHasMovedHead".format(
                yawDiff, pitchDiff, HEAD_MOVEMENT_THRESHOLD_DEGREES, avgEyeProb
            ))

            // Fast Completion: Once both checks are satisfied at any time in parallel
            if (currentHasBlinked && currentHasMovedHead) {
                Log.d(TAG, "CONCURRENT LIVENESS PASSED in ${elapsedMs}ms!")
                onChallengeUpdate(LivenessChallenge.ACTIVE_LIVENESS_PASSED)
            }
        }

        LivenessChallenge.ACTIVE_LIVENESS_PASSED -> {
            onStatusUpdate("Verifying face match...", Color.Cyan)

            // 1. Posture Stabilization Gate:
            // Ensure the user's face is settled, eyes are open after the blink, and face is facing the screen
            val leftProb = mlFace.leftEyeOpenProbability ?: 0.5f
            val rightProb = mlFace.rightEyeOpenProbability ?: 0.5f
            val avgEyeProb = (leftProb + rightProb) / 2f
            val currentYaw = kotlin.math.abs(mlFace.headEulerAngleY)
            val currentPitch = kotlin.math.abs(mlFace.headEulerAngleX)

            if (avgEyeProb < 0.28f || currentYaw > 18.0f || currentPitch > 20.0f) {
                Log.d(TAG, "Stabilizing face post-liveness (eye=%.2f, yaw=%.1f, pitch=%.1f)...".format(avgEyeProb, currentYaw, currentPitch))
                return
            }

            // Convert Bitmap on this verified passing frame for crop and embedding
            val bitmap = ImageUtils.imageProxyToBitmap(imageProxy)
            if (bitmap == null) {
                return
            }

            // Execute YOLO detection for high-precision face crop bounding box
            val yoloDetections = yoloDetector.detect(bitmap)
            val boundingBox = if (yoloDetections.isNotEmpty()) {
                yoloDetections.first().boundingBox
            } else {
                RectF(mlFace.boundingBox)
            }

            val croppedFace = ImageUtils.cropFace(bitmap, boundingBox)
            if (croppedFace != null) {
                // Evaluate passive digital screen, moiré, bezel, and glare artifacts
                val screenSpoofResult = livenessDetector.evaluateScreenSpoof(
                    fullFrame = bitmap,
                    faceCrop = croppedFace,
                    faceBoundingBox = boundingBox
                )

                val vitResult = livenessDetector.classify(croppedFace)
                Log.d(TAG, "ViT passive prediction = $vitResult, ScreenSpoof = $screenSpoofResult")

                // STRICT AND GATING: Must pass active liveness AND have NO screen/moiré/bezel/glare spoof signals
                if (screenSpoofResult.isSpoof || vitResult != LivenessResult.LIVE) {
                    val failureReason = if (screenSpoofResult.isSpoof) screenSpoofResult.reason else "Passive Model Spoof"
                    Log.w(TAG, "SECURITY ALERT: Spoof detected! Reason: $failureReason")
                    onStatusUpdate("SPOOF FACE DETECTED", Color.Red)
                    onResultUpdate("DENIED\nScreen / Video Replay: $failureReason", Color.Red)
                    onReset("Passive Spoof ($failureReason)")
                    return
                }

                val liveEmbedding = faceRecognizer.extractEmbedding(croppedFace)
                if (liveEmbedding != null) {
                    val previewAgeResult = ageEstimator.processFace(croppedFace, mlFace, null, liveEmbedding)
                    onLiveAgeUpdate(previewAgeResult.ageGroup.label)

                    // Match against enrolled profiles if available
                    val targetUsers = if (allUsers.isNotEmpty()) allUsers else listOfNotNull(primaryUser)
                    var bestMatchUser: com.example.kidshieldapp.data.User? = null
                    var maxSim = -1f

                    for (user in targetUsers) {
                        val sim = EmbeddingUtils.calculateCosineSimilarity(
                            user.faceEmbedding,
                            liveEmbedding
                        )
                        if (sim > maxSim) {
                            maxSim = sim
                            bestMatchUser = user
                        }
                    }

                    if (bestMatchUser != null && maxSim >= Constants.FACE_MATCH_THRESHOLD) {
                        Log.d(TAG, "LVFace Match: '${bestMatchUser.name}' similarity = $maxSim")
                        onStatusUpdate("FACE MATCHED", Color.Green)
                        val ageResult = ageEstimator.processFace(croppedFace, mlFace, bestMatchUser, liveEmbedding)
                        val rangeText = "Estimated Age Range: ${ageResult.ageGroup.label}"
                        onLiveAgeUpdate(ageResult.ageGroup.label)
                        onResultUpdate("ALLOW\nWelcome ${bestMatchUser.name}!\n$rangeText", Color.Green)
                        onAuthSuccess(ageResult.ageGroup)
                    } else {
                        val nextAttempt = recognitionAttempts + 1
                        onRecognitionAttemptsUpdate(nextAttempt)
                        if (nextAttempt < 3 && targetUsers.isNotEmpty()) {
                            onStatusUpdate("Verifying face (${nextAttempt}/3)...", Color.Cyan)
                        } else {
                            // Direct live age estimation from camera face
                            val liveAgeResult = ageEstimator.processFace(croppedFace, mlFace, null, liveEmbedding)
                            val rangeText = "Estimated Age Range: ${liveAgeResult.ageGroup.label}"
                            onLiveAgeUpdate(liveAgeResult.ageGroup.label)
                            val isAdult = liveAgeResult.ageGroup is com.example.kidshieldapp.ml.AgeGroup.Adult18To100
                            val statusColor = if (isAdult) Color.Green else Color(0xFFFF9800)
                            onStatusUpdate("AGE DETECTED: ${liveAgeResult.ageGroup.label}", statusColor)
                            onResultUpdate("Age Range: ${liveAgeResult.ageGroup.label}", statusColor)
                            onAuthSuccess(liveAgeResult.ageGroup)
                        }
                    }
                }
            }
        }
    }
}
