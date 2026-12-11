package com.example.kidshieldapp.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kidshieldapp.ml.ParentControlTimer

/**
 * Minimal settings screen where a parent can configure the allowed
 * video-streaming duration (in minutes) for children aged 5–12.
 *
 * The value is persisted in [SharedPreferences] via
 * [ParentControlTimer.saveDuration].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentTimerSettingsScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var durationText by remember {
        mutableStateOf(ParentControlTimer.getSavedDuration(context).toString())
    }
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Parent Timer Settings",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        Text(
            text = "Set the maximum video streaming time allowed " +
                    "for children aged 5–12 (in minutes).",
            fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        OutlinedTextField(
            value = durationText,
            onValueChange = {
                durationText = it
                saved = false
            },
            label = { Text("Duration (minutes)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val minutes = durationText.toIntOrNull()
                if (minutes != null && minutes > 0) {
                    ParentControlTimer.saveDuration(context, minutes)
                    saved = true
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save")
        }

        if (saved) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "✓ Saved! Streaming limit set to $durationText minutes.",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Preset buttons for quick selection
        Text(
            text = "Quick presets:",
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(15, 30, 45, 60).forEach { preset ->
                OutlinedButton(
                    onClick = {
                        durationText = preset.toString()
                        ParentControlTimer.saveDuration(context, preset)
                        saved = true
                    }
                ) {
                    Text("${preset}m")
                }
            }
        }
    }
}
