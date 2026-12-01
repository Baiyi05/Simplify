package com.simplify.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.graphics.Color as AndroidColor
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.screens.themepreview.ThemeShowcaseScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light-only app: dark status-bar icons over cream, light icons over the green header
        // are chosen per screen later; start with light icons for the green header.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            SimplifyTheme {
                // Step 1: theme review. Replaced by the NavGraph in step 3.
                ThemeShowcaseScreen()
            }
        }
    }
}
