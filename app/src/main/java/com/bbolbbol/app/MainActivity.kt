package com.bbolbbol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.bbolbbol.app.data.QuestStore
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

    override fun onStart() {
        super.onStart()
        // 앱 화면이 다시 보일 때마다: 그사이 기간이 끝난 행사 퀘스트를 진행 중에서 뺌 (앱을 켜 둔 채 날짜가 바뀐 경우)
        QuestStore.dropExpired()
    }
}
