package com.example.kidshieldapp.service

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidshieldapp.ml.AppAccessPolicy
import com.example.kidshieldapp.ml.AppCategoryClassifier
import com.example.kidshieldapp.ml.ParentControlTimer
import com.example.kidshieldapp.ml.PolicyResult
import com.example.kidshieldapp.ui.AuthenticationScreen
import com.example.kidshieldapp.ui.theme.KidshieldAppTheme

/**
 * Full-screen activity launched ON TOP of a monitored app when
 * the [AppMonitorService] detects it in the foreground.
 *
 * Flow:
 * 1. Shows the full face-auth pipeline ([AuthenticationScreen])
 * 2. On successful auth, evaluates [AppAccessPolicy]
 * 3. Based on [PolicyResult]: Allow, Block, or AllowWithTimer
 *
 * This activity uses `FLAG_ACTIVITY_NEW_TASK` and appears
 * immediately over the monitored app.
 */
class AppInterceptActivity : ComponentActivity() {

    companion object {
        private const val TAG = "KidShield-Intercept"
        const val EXTRA_INTERCEPTED_PACKAGE = "intercepted_package"
    }

    private var interceptedPackage: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        interceptedPackage = intent.getStringExtra(EXTRA_INTERCEPTED_PACKAGE) ?: ""
        Log.d(TAG, "Intercepting app: $interceptedPackage")

        if (interceptedPackage.isEmpty()) {
            Log.e(TAG, "No intercepted package provided, finishing")
            SessionManager.clearIntercepting(interceptedPackage)
            finish()
            return
        }

        setContent {
            KidshieldAppTheme {
                InterceptScreen(
                    interceptedPackage = interceptedPackage,
                    onPolicyResult = { result -> handlePolicyResult(result) },
                    onDenied = { handleDenied() }
                )
            }
        }
    }

    override fun onDestroy() {
        SessionManager.clearIntercepting(interceptedPackage)
        super.onDestroy()
    }

    override fun onBackPressed() {
        // Prevent the child from dismissing the auth screen with back button
        // Send to home instead
        goHome()
    }

    private fun handlePolicyResult(result: PolicyResult) {
        when (result) {
            is PolicyResult.Allow -> {
                Log.d(TAG, "Policy: ALLOW for $interceptedPackage")
                SessionManager.authorizeApp(interceptedPackage)
                SessionManager.clearIntercepting(interceptedPackage)
                finish() // Dismiss overlay, let the real app resume
            }

            is PolicyResult.Block -> {
                Log.d(TAG, "Policy: BLOCK for $interceptedPackage")
                SessionManager.clearIntercepting(interceptedPackage)
                goHome()
            }

            is PolicyResult.AllowWithTimer -> {
                Log.d(TAG, "Policy: ALLOW WITH TIMER (${result.durationMinutes}m) for $interceptedPackage")
                SessionManager.authorizeApp(interceptedPackage)
                SessionManager.clearIntercepting(interceptedPackage)

                // Start the parent control timer
                val timer = ParentControlTimer(
                    context = this,
                    onTimeLimitReached = {
                        Log.d(TAG, "Timer expired for $interceptedPackage — sending home")
                        SessionManager.revokeApp(interceptedPackage)
                        goHome()
                    }
                )
                timer.start(result.durationMinutes)
                lifecycle.addObserver(timer)

                finish() // Dismiss overlay, let the real app resume
            }
        }
    }

    private fun handleDenied() {
        Log.d(TAG, "Auth denied for $interceptedPackage — sending home")
        SessionManager.clearIntercepting(interceptedPackage)
        goHome()
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }
}

// ─────────────────────────────────────────────────────────────────────

/**
 * Compose UI for the intercept screen. Shows the face-auth pipeline
 * first, then evaluates the policy on success.
 */
@Composable
private fun InterceptScreen(
    interceptedPackage: String,
    onPolicyResult: (PolicyResult) -> Unit,
    onDenied: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var authCompleted by remember { mutableStateOf(false) }
    var policyEvaluated by remember { mutableStateOf(false) }
    var showBlockedMessage by remember { mutableStateOf(false) }
    var blockedMessage by remember { mutableStateOf("") }

    val appCategory = remember { AppCategoryClassifier.classifyApp(interceptedPackage) }
    val appName = remember {
        when (interceptedPackage) {
            "com.instagram.android" -> "Instagram"
            "com.facebook.katana" -> "Facebook"
            "com.twitter.android" -> "Twitter/X"
            "com.flipkart.android" -> "Flipkart"
            "in.amazon.mShop.android.shopping" -> "Amazon"
            "com.google.android.youtube" -> "YouTube"
            else -> interceptedPackage
        }
    }

    if (showBlockedMessage) {
        // Show the block screen
        BlockedScreen(
            appName = appName,
            message = blockedMessage,
            onGoHome = onDenied
        )
    } else {
        // Show info banner + the full auth camera flow
        Column(modifier = Modifier.fillMaxSize()) {
            // Info banner at the top
            Surface(
                color = Color(0xFF1565C0),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "KidShield — Verify identity to use $appName",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // The full existing auth screen
            AuthenticationScreen(
                onBack = { onDenied() },
                onViewProfiles = {},
                // This callback fires when face age is estimated — evaluate policy
                onAuthResult = { ageGroup ->
                    if (!policyEvaluated) {
                        policyEvaluated = true
                        val result = AppPolicyManager.evaluateAccess(
                            context = context,
                            packageName = interceptedPackage,
                            ageGroup = ageGroup
                        )

                        when (result) {
                            is PolicyResult.Allow -> onPolicyResult(result)
                            is PolicyResult.AllowWithTimer -> onPolicyResult(result)
                            is PolicyResult.Block -> {
                                blockedMessage = "Access Denied — $appName is restricted for your age group (${ageGroup.label})."
                                showBlockedMessage = true
                            }
                        }
                    }
                }
            )
        }
    }
}

/**
 * Full-screen "Access Denied" UI shown when the policy blocks the app.
 */
@Composable
private fun BlockedScreen(
    appName: String,
    message: String,
    onGoHome: () -> Unit
) {
    // Auto-redirect to home screen after 3 seconds so the child cannot bypass
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(3000L)
        onGoHome()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFD32F2F),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Access Blocked",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD32F2F)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = message,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    color = Color(0xFF424242)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onGoHome,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD32F2F)
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Go to Home Screen", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
