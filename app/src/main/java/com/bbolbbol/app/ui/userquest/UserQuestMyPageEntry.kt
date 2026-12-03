package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.Chevron
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.mypage.OneLineText

/**
 * 마이페이지의 "내 파티 퀘스트" 줄 (프로필 머리·포인트 줄 아래, 기간 탭 위). 누르면 내가 만들었거나 참여한 같이 퀘스트로 감 (AppNavHost가 이동함).
 * 제목 줄 없는 흰 카드 + 오른쪽 화살표
 */
@Composable
internal fun UserQuestMyPageEntry(onClick: () -> Unit) {
    // 지금 보이는 화면에서만 누름이 먹게 함: 연타해도 같은 화면이 두 겹 쌓이지 않음
    MyPageCard(onClick = dropUnlessResumed(block = onClick)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText("내 파티 퀘스트", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Chevron()
        }
    }
}
