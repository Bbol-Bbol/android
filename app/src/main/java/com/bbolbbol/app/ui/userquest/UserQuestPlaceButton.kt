package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed

/**
 * 지도 장소 시트의 [이 장소로 같이 퀘스트 만들기] 버튼 ([카카오맵에서 보기] 위).
 * 누르면 그 장소를 고른 채로 같이 퀘스트 만들기 화면으로 감 (이동은 MapScreen이 시트를 닫은 뒤 함)
 */
@Composable
internal fun UserQuestPlaceButton(onClick: () -> Unit) {
    // 지금 보이는 화면에서만 누름이 먹게 함: 연타해도 만들기 화면이 두 겹 쌓이지 않음
    OutlinedButton(onClick = dropUnlessResumed(block = onClick), modifier = Modifier.fillMaxWidth()) { Text("이 장소로 파티 퀘스트 만들기") }
}
