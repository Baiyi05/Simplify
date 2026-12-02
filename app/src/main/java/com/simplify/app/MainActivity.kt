package com.simplify.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.graphics.Color as AndroidColor
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.data.session.SessionStore
import com.simplify.app.ui.navigation.SimplifyApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SessionStore.init(this)
        // Light-only app. Each screen sets its status-bar icons (ScreenScaffold):
        // light over the green header, dark over cream. Start with light (Summary).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            SimplifyTheme {
                SimplifyApp()
            }
        }
    }
}
