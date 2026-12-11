package com.example.kidshieldapp.ui

import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.kidshieldapp.camera.CameraManager
import com.example.kidshieldapp.camera.ImageUtils
import com.example.kidshieldapp.data.User
import com.example.kidshieldapp.data.UserRepository
import com.example.kidshieldapp.ml.LvFaceRecognizer
import com.example.kidshieldapp.ml.YoloFaceDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationScreen(
    onRegistrationSuccess: () -> Unit,
    onViewProfiles: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val userRepository = remember { UserRepository(context) }
    val yoloDetector = remember { YoloFaceDetector(context) }
    val faceRecognizer = remember { LvFaceRecognizer(context) }

    var name by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var ageCategory by remember { mutableStateOf("") }
    var capturedFace by remember { mutableStateOf<Bitmap?>(null) }
    var faceEmbedding by remember { mutableStateOf<FloatArray?>(null) }
    var isCameraOpen by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isRegistering by remember { mutableStateOf(false) }

    var isManualCaptureRequested by remember { mutableStateOf(false) }

    val genders = listOf("Male", "Female")
    val ageCategories = listOf("0 - 4", "5 - 8", "9 - 12")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "KidShield AI",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Register Child Profile",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onViewProfiles) {
                        Icon(
                            imageVector = Icons.Default.List,
                            contentDescription = "Database",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Profiles",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Card 1: Child Basic Details
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Child Information",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Child's Full Name") },
                        placeholder = { Text("e.g. Alex Smith") },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Gender",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        genders.forEach { item ->
                            FilterChip(
                                selected = (gender == item),
                                onClick = { gender = item },
                                label = { Text(item, fontWeight = FontWeight.Medium) },
                                leadingIcon = {
                                    if (gender == item) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Age Category",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ageCategories.forEach { item ->
                            FilterChip(
                                selected = (ageCategory == item),
                                onClick = { ageCategory = item },
                                label = { Text("$item yrs", fontWeight = FontWeight.Medium) },
                                leadingIcon = {
                                    if (ageCategory == item) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Card 2: Face Enrollment
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Face,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Face Biometrics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (isCameraOpen) {
                        // Live Camera Preview
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AndroidView(
                                    factory = { ctx ->
                                        PreviewView(ctx).apply {
                                            val analyzer = ImageAnalysis.Analyzer { imageProxy ->
                                                val bitmap = ImageUtils.imageProxyToBitmap(imageProxy)
                                                if (bitmap != null) {
                                                    val detections = yoloDetector.detect(bitmap)

                                                    if (detections.isNotEmpty() || isManualCaptureRequested) {
                                                        val face = if (detections.isNotEmpty()) {
                                                            detections.first()
                                                        } else {
                                                            com.example.kidshieldapp.ml.FaceDetectionResult(
                                                                android.graphics.RectF(
                                                                    bitmap.width * 0.1f, bitmap.height * 0.1f,
                                                                    bitmap.width * 0.9f, bitmap.height * 0.9f
                                                                ),
                                                                0.0f
                                                            )
                                                        }

                                                        val cropped = ImageUtils.cropFace(bitmap, face.boundingBox)
                                                        if (cropped != null) {
                                                            val embedding = faceRecognizer.extractEmbedding(cropped)
                                                            if (embedding != null) {
                                                                capturedFace = cropped
                                                                faceEmbedding = embedding
                                                                statusMessage = "Face captured successfully"
                                                                isCameraOpen = false
                                                                isManualCaptureRequested = false
                                                            }
                                                        }
                                                    } else {
                                                        statusMessage = "Position face in frame"
                                                    }
                                                }
                                                imageProxy.close()
                                            }
                                            val cameraManager = CameraManager(ctx, this, lifecycleOwner, analyzer)
                                            cameraManager.startCamera()
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Overlay guidance frame
                                Box(
                                    modifier = Modifier
                                        .size(190.dp)
                                        .align(Alignment.Center)
                                        .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { isManualCaptureRequested = true },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Text("SNAP PHOTO")
                            }

                            OutlinedButton(
                                onClick = { isCameraOpen = false },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("CANCEL")
                            }
                        }
                    } else {
                        // Camera closed state
                        if (capturedFace != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    bitmap = capturedFace!!.asImageBitmap(),
                                    contentDescription = "Captured Face",
                                    modifier = Modifier
                                        .size(90.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(2.dp, Color(0xFF4CAF50), RoundedCornerShape(12.dp))
                                )

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFE8F5E9)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF2E7D32),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Face Enrolled",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = Color(0xFF2E7D32)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "LVFace 512-dim embedding extracted",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            isCameraOpen = true
                                            capturedFace = null
                                            faceEmbedding = null
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("RE-TAKE", fontSize = 12.sp)
                                    }
                                }
                            }
                        } else {
                            // No face captured yet
                            Button(
                                onClick = {
                                    isCameraOpen = true
                                    statusMessage = "Position face in frame"
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("CAPTURE FACE PHOTO", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (statusMessage.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = statusMessage,
                            color = if (statusMessage.contains("success", ignoreCase = true)) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Submit Button
            Button(
                onClick = {
                    if (validate(name, gender, ageCategory, faceEmbedding, context)) {
                        isRegistering = true
                        coroutineScope.launch(Dispatchers.IO) {
                            val user = User(
                                name = name.trim(),
                                gender = gender,
                                ageCategory = ageCategory,
                                faceEmbedding = faceEmbedding!!,
                                createdAt = ""
                            )
                            userRepository.registerUser(user)
                            withContext(Dispatchers.Main) {
                                isRegistering = false
                                Toast.makeText(context, "Child Profile Registered Successfully!", Toast.LENGTH_SHORT).show()
                                onRegistrationSuccess()
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                enabled = !isRegistering
            ) {
                if (isRegistering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SAVE & REGISTER PROFILE", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Secondary button to view database
            OutlinedButton(
                onClick = onViewProfiles,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.List, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("VIEW ENROLLED PROFILES (DATABASE)", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

private fun validate(
    name: String,
    gender: String,
    age: String,
    embedding: FloatArray?,
    context: android.content.Context
): Boolean {
    if (name.isBlank()) {
        Toast.makeText(context, "Please enter the child's name", Toast.LENGTH_SHORT).show()
        return false
    }
    if (gender.isBlank()) {
        Toast.makeText(context, "Please select child's gender", Toast.LENGTH_SHORT).show()
        return false
    }
    if (age.isBlank()) {
        Toast.makeText(context, "Please select age category", Toast.LENGTH_SHORT).show()
        return false
    }
    if (embedding == null) {
        Toast.makeText(context, "Please capture the child's face", Toast.LENGTH_SHORT).show()
        return false
    }
    return true
}
