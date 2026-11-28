package com.bbolbbol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bbolbbol.app.ui.AppNavHost
import com.bbolbbol.app.ui.theme.BbolTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BbolTheme {
                AppNavHost()
            }
        }
    }
}
