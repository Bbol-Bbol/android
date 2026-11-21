package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.TokenStore
import kotlinx.coroutines.launch

// TODO(김세원): 내 정보, 포인트 요약·내역, 통계·활동 일지, 닉네임 변경, 회원 탈퇴
@Composable
fun MyPageScreen() {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("마이페이지")
        Button(onClick = {
            scope.launch {
                runCatching { Network.api.logout() } // 서버 응답과 상관없이
                TokenStore.clear() // 토큰을 지우면 로그인 화면으로 이동함
            }
        }) { Text("로그아웃") }
    }
}
