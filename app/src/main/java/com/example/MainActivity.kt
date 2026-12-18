package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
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
}
