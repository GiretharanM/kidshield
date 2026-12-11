package com.example.kidshieldapp

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidshieldapp.data.UserRepository
import com.example.kidshieldapp.service.AppAccessMode
import com.example.kidshieldapp.service.AppMonitorService
import com.example.kidshieldapp.service.AppPolicyManager
import com.example.kidshieldapp.service.ForegroundAppDetector
import com.example.kidshieldapp.ui.AuthenticationScreen
import com.example.kidshieldapp.ui.ParentTimerSettingsScreen
import com.example.kidshieldapp.ui.RegisteredUsersScreen
import com.example.kidshieldapp.ui.RegistrationScreen
import com.example.kidshieldapp.ui.theme.KidshieldAppTheme

enum class AppScreen {
    AUTHENTICATE,
    PROFILES,
    REGISTER,
    SETTINGS,
    PROTECTION
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val userRepository = UserRepository(this)

        // Request POST_NOTIFICATIONS on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 100)
        }

        setContent {
            KidshieldAppTheme {
                val hasUser = remember { userRepository.getPrimaryUser() != null }
                var currentScreen by remember {
                    mutableStateOf(if (hasUser) AppScreen.AUTHENTICATE else AppScreen.REGISTER)
                }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = (currentScreen == AppScreen.AUTHENTICATE),
                                onClick = { currentScreen = AppScreen.AUTHENTICATE },
                                icon = { Icon(Icons.Default.CheckCircle, contentDescription = "Authenticate") },
                                label = { Text("Auth", fontWeight = FontWeight.SemiBold, fontSize = 11.sp) }
                            )
                            NavigationBarItem(
                                selected = (currentScreen == AppScreen.PROFILES),
                                onClick = { currentScreen = AppScreen.PROFILES },
                                icon = { Icon(Icons.Default.List, contentDescription = "Database Profiles") },
                                label = { Text("DB", fontWeight = FontWeight.SemiBold, fontSize = 11.sp) }
                            )
                            NavigationBarItem(
                                selected = (currentScreen == AppScreen.REGISTER),
                                onClick = { currentScreen = AppScreen.REGISTER },
                                icon = { Icon(Icons.Default.AddCircle, contentDescription = "Register Child") },
                                label = { Text("Register", fontWeight = FontWeight.SemiBold, fontSize = 11.sp) }
                            )
                            NavigationBarItem(
                                selected = (currentScreen == AppScreen.SETTINGS),
                                onClick = { currentScreen = AppScreen.SETTINGS },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "Timer Settings") },
                                label = { Text("Timer", fontWeight = FontWeight.SemiBold, fontSize = 11.sp) }
                            )
                            NavigationBarItem(
                                selected = (currentScreen == AppScreen.PROTECTION),
                                onClick = { currentScreen = AppScreen.PROTECTION },
                                icon = { Icon(Icons.Default.Lock, contentDescription = "Protection") },
                                label = { Text("Protect", fontWeight = FontWeight.SemiBold, fontSize = 11.sp) }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentScreen) {
                            AppScreen.AUTHENTICATE -> {
                                AuthenticationScreen(
                                    onBack = { currentScreen = AppScreen.REGISTER },
                                    onViewProfiles = { currentScreen = AppScreen.PROFILES }
                                )
                            }
                            AppScreen.PROFILES -> {
                                RegisteredUsersScreen(
                                    onNavigateToRegister = { currentScreen = AppScreen.REGISTER },
                                    onNavigateToAuth = { currentScreen = AppScreen.AUTHENTICATE }
                                )
                            }
                            AppScreen.REGISTER -> {
                                RegistrationScreen(
                                    onRegistrationSuccess = {
                                        currentScreen = AppScreen.PROFILES
                                    },
                                    onViewProfiles = { currentScreen = AppScreen.PROFILES }
                                )
                            }
                            AppScreen.SETTINGS -> {
                                ParentTimerSettingsScreen(
                                    onBack = { currentScreen = AppScreen.AUTHENTICATE }
                                )
                            }
                            AppScreen.PROTECTION -> {
                                ProtectionScreen()
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────

/**
 * Protection control screen — shows usage-access & overlay permission status,
 * service controls, and per-app parent access rules (Age-Based, Allow, Block, Timer).
 */
@Composable
private fun ProtectionScreen() {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var hasUsagePermission by remember {
        mutableStateOf(ForegroundAppDetector.hasUsageStatsPermission(context))
    }
    var hasOverlayPermission by remember {
        mutableStateOf(ForegroundAppDetector.hasOverlayPermission(context))
    }
    var isProtectionActive by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        hasUsagePermission = ForegroundAppDetector.hasUsageStatsPermission(context)
        hasOverlayPermission = ForegroundAppDetector.hasOverlayPermission(context)
    }

    val monitoredApps = remember {
        listOf(
            Triple("com.instagram.android", "Instagram", "Social Media"),
            Triple("com.facebook.katana", "Facebook", "Social Media"),
            Triple("com.twitter.android", "Twitter / X", "Social Media"),
            Triple("com.flipkart.android", "Flipkart", "E-Commerce"),
            Triple("in.amazon.mShop.android.shopping", "Amazon", "E-Commerce"),
            Triple("com.google.android.youtube", "YouTube", "Video Streaming")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "App Access Control",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = "Camera verifies age when opening monitored apps",
            fontSize = 13.sp,
            color = Color.Gray,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // ── 1. Permissions Card ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (hasUsagePermission && hasOverlayPermission) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Required Permissions",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFF1E293B)
                )
                Spacer(modifier = Modifier.height(8.dp))

                // Usage Access
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (hasUsagePermission) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (hasUsagePermission) Color(0xFF2E7D32) else Color(0xFFE65100),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasUsagePermission) "Usage Access: Granted" else "Usage Access: Needed",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!hasUsagePermission) {
                        TextButton(onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                            )
                        }) {
                            Text("Grant", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Appear on Top (Overlay)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (hasOverlayPermission) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (hasOverlayPermission) Color(0xFF2E7D32) else Color(0xFFE65100),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasOverlayPermission) "Appear on Top: Granted" else "Appear on Top: Needed",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!hasOverlayPermission) {
                        TextButton(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                                context.startActivity(intent)
                            }
                        }) {
                            Text("Grant", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (!hasUsagePermission || !hasOverlayPermission) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            hasUsagePermission = ForegroundAppDetector.hasUsageStatsPermission(context)
                            hasOverlayPermission = ForegroundAppDetector.hasOverlayPermission(context)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Refresh Permission Status", fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ── 2. Master Protection Switch ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isProtectionActive) "Protection is ACTIVE" else "Protection is OFF",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isProtectionActive) Color(0xFF2E7D32) else Color(0xFFB71C1C)
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (!isProtectionActive) {
                    Button(
                        onClick = {
                            if (hasUsagePermission && hasOverlayPermission) {
                                AppMonitorService.start(context)
                                isProtectionActive = true
                            }
                        },
                        enabled = hasUsagePermission && hasOverlayPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("START PROTECTION", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            AppMonitorService.stop(context)
                            isProtectionActive = false
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("STOP PROTECTION", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ── 3. Per-App Parent Rules (Allowed / Blocked / Timer / Age Policy) ──
        Text(
            text = "App Control Options (Parent Rules)",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )

        monitoredApps.forEach { (pkg, name, category) ->
            AppRuleRow(
                context = context,
                packageName = pkg,
                appName = name,
                category = category
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/**
 * Interactive card for each app allowing parent to pick:
 * - Age-Based (Default flow: 0-4 Block, 5-12 Block Social/Ecom, Video Timer)
 * - Allowed (Parent override: Always Allow)
 * - Blocked (Parent override: Always Block)
 * - Timer (Parent override: Timer duration)
 */
@Composable
private fun AppRuleRow(
    context: android.content.Context,
    packageName: String,
    appName: String,
    category: String
) {
    var selectedMode by remember {
        mutableStateOf(AppPolicyManager.getAppMode(context, packageName))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = appName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(text = category, fontSize = 11.sp, color = Color.Gray)
                }

                // Current Mode Badge
                val badgeColor = when (selectedMode) {
                    AppAccessMode.AGE_POLICY -> Color(0xFF1565C0)
                    AppAccessMode.ALWAYS_ALLOW -> Color(0xFF2E7D32)
                    AppAccessMode.ALWAYS_BLOCK -> Color(0xFFC62828)
                    AppAccessMode.TIMER -> Color(0xFFE65100)
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = selectedMode.label,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Option Selector Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    AppAccessMode.AGE_POLICY to "Age-Based",
                    AppAccessMode.ALWAYS_ALLOW to "Allow",
                    AppAccessMode.ALWAYS_BLOCK to "Block",
                    AppAccessMode.TIMER to "Timer"
                ).forEach { (mode, label) ->
                    val isSelected = (selectedMode == mode)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                selectedMode = mode
                                AppPolicyManager.setAppMode(context, packageName, mode)
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFFE2E8F0)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else Color(0xFF334155)
                            )
                        }
                    }
                }
            }
        }
    }
}
