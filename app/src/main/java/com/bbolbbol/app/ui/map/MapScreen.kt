package com.bbolbbol.app.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// TODO(강성준): 카카오맵(AndroidView) + 주변 장소 마커, 위치 권한(거부 시 종로구 둘러보기),
//  장소 상세 바텀시트, 도착 인증, 사진 업로드
@Composable
fun MapScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("지도")
    }
}
