package com.pleurbebe.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pleurbebe.app.ui.PleurBebeRoute
import com.pleurbebe.app.ui.theme.PleurBebeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PleurBebeTheme(dynamicColor = false) {
                PleurBebeRoute()
            }
        }
    }
}
