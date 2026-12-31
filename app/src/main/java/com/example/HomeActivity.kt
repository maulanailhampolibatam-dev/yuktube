package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.YukTubeApp
import com.example.ui.YukTubeViewModel

/**
 * Optional Custom Default Home Screen Launcher Activity (integrated from Umpetin)
 * registered with CATEGORY_HOME and CATEGORY_DEFAULT.
 */
class HomeActivity : ComponentActivity() {
    private val viewModel: YukTubeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            YukTubeApp(viewModel = viewModel, isHomeLauncher = true)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.onHomePressed()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAppsAndLauncherRole()
    }
}
