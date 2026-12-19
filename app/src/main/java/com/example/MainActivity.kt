package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.BackgroundPermissionsHelper
import com.example.domain.model.AppPreferences
import com.example.ui.navigation.LibrixAppRoot
import com.example.ui.theme.LibrixTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private var lastAppliedRefreshHigh: Boolean? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as LibrixApplication).container

    setContent {
      val preferences by container.settingsDataStore.preferences.collectAsStateWithLifecycle(
        initialValue = AppPreferences()
      )
      val context = LocalContext.current
      val scope = rememberCoroutineScope()
      var showBgPermissionDialog by remember { mutableStateOf(false) }

      val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
      ) {}

      LaunchedEffect(preferences.forceHighRefreshRate) {
        if (lastAppliedRefreshHigh != preferences.forceHighRefreshRate) {
          lastAppliedRefreshHigh = preferences.forceHighRefreshRate
          applyRefreshRatePreference(preferences.forceHighRefreshRate)
        }
      }

      // One-time prompt for reliable background downloads, notifications & OEM Auto-Start
      LaunchedEffect(preferences.autoStartPromptShown) {
        if (!preferences.autoStartPromptShown) {
          val needsBattery = !BackgroundPermissionsHelper.isIgnoringBatteryOptimizations(context)
          val hasAutoStart = BackgroundPermissionsHelper.findAutoStartIntent(context) != null
          if (needsBattery || hasAutoStart) {
            showBgPermissionDialog = true
          } else {
            container.settingsDataStore.setAutoStartPromptShown(true)
          }
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
              context,
              Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
              notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          }
        }
      }

      LibrixTheme(preferences = preferences) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useRail = maxWidth >= 600.dp
          LibrixAppRoot(
            container = container,
            useNavigationRail = useRail
          )
        }

        if (showBgPermissionDialog) {
          AlertDialog(
            onDismissRequest = {
              showBgPermissionDialog = false
              scope.launch { container.settingsDataStore.setAutoStartPromptShown(true) }
            },
            title = { Text("Enable Background Downloads") },
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  "Allow Librix to run in the background and auto-start so your downloads and audio playback never stop when you switch apps.",
                  style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Button(
                  onClick = { BackgroundPermissionsHelper.openBatteryOptimizationRequest(context) },
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text("Allow Background Running")
                }
                if (BackgroundPermissionsHelper.findAutoStartIntent(context) != null) {
                  OutlinedButton(
                    onClick = { BackgroundPermissionsHelper.openAutoStartSettings(context) },
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Text("Open Auto-Start Settings")
                  }
                }
              }
            },
            confirmButton = {
              TextButton(onClick = {
                showBgPermissionDialog = false
                scope.launch { container.settingsDataStore.setAutoStartPromptShown(true) }
              }) {
                Text("Done")
              }
            }
          )
        }
      }
    }
  }

  private fun applyRefreshRatePreference(forceHigh: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    runCatching {
      val attrs = window.attributes
      if (!forceHigh) {
        if (attrs.preferredDisplayModeId != 0) {
          attrs.preferredDisplayModeId = 0
          window.attributes = attrs
        }
        return
      }
      @Suppress("DEPRECATION")
      val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager.defaultDisplay
      val modes = currentDisplay?.supportedModes ?: return
      val currentMode = currentDisplay.mode
      val sameResolutionModes = modes.filter {
        it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight
      }
      val bestMode = (if (sameResolutionModes.isNotEmpty()) sameResolutionModes else modes.toList())
        .maxByOrNull { it.refreshRate }
      if (bestMode != null && attrs.preferredDisplayModeId != bestMode.modeId) {
        attrs.preferredDisplayModeId = bestMode.modeId
        window.attributes = attrs
      }
    }
  }
}
