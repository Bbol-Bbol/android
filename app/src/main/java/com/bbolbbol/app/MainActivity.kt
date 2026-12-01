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
        AppIcon.sync() // 재부팅 등으로 알람을 놓쳤어도 여기서 아이콘을 다시 맞춤
        setContent {
            BbolTheme {
                AppNavHost()
            }
        }
    }
}
