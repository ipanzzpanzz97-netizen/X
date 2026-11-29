package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.configureAppCheck
import com.example.data.local.UserSettings
import com.example.ui.NovaApp
import com.example.ui.theme.NovaTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    enableEdgeToEdge()

    val container = (application as NovaApplication).container
    setContent {
      val settings by container.settingsStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = UserSettings())
      NovaTheme(themeMode = settings.themeMode) {
        NovaApp(container = container)
      }
    }
  }
}
