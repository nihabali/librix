package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppPreferences
import com.example.ui.navigation.LibrixAppRoot
import com.example.ui.theme.LibrixTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as LibrixApplication).container

    setContent {
      val preferences by container.settingsDataStore.preferences.collectAsStateWithLifecycle(
        initialValue = AppPreferences()
      )

      LaunchedEffect(preferences.forceHighRefreshRate) {
        applyRefreshRatePreference(preferences.forceHighRefreshRate)
      }

      LibrixTheme(preferences = preferences) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useRail = maxWidth >= 600.dp
          LibrixAppRoot(
            container = container,
            useNavigationRail = useRail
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
