package com.bbolbbol.app.ui.mission

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.bbolbbol.app.ui.theme.BbolSky
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.PawMascot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

// ======================================================================
// 장소 임무의 그림 두 가지. 글과 규칙은 QuestMission.kt
//   MissionResultDialog  찍은 사진의 판정 결과 창 (지도 화면이 띄움)
//   MissionStamp         임무를 해낸 사진을 올리면 의뢰서 왼쪽 위에 찍히는 "임무 완료" 도장
// ======================================================================

/** 지금 시각을 다시 읽는 간격(ms) */
private const val NOW_TICK_MS = 30_000L

/**
 * 지금 시각(한국 시간). 화면이 떠 있는 동안 30초마다 다시 읽음.
 * 의뢰서를 열어 둔 채 임무 보너스 마감(인증 + 1시간)이 지나면 임무 칸이 "시간 지남"으로 바뀌게 하려고 씀
 */
@Composable
internal fun rememberSeoulNow(): State<LocalDateTime> = produceState(seoulNow()) {
    while (true) {
        delay(NOW_TICK_MS)
        value = seoulNow()
    }
}

/**
 * 판정 결과 창. 마스코트 + 제목("뽈뽈이 음료를 찾았어요!") + 안내 + 버튼 하나나 둘.
 *   text     = 글과 버튼 (missionDialogText)
 *   onAction = 버튼을 누름. 뒤로 가기는 LATER(창만 닫고 사진은 올리지 않음)
 * 바깥을 눌러서는 닫히지 않음: 통과한 사진을 실수로 버리지 않게
 */
@Composable
internal fun MissionResultDialog(text: MissionDialogText, onAction: (MissionDialogAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(MissionDialogAction.LATER) },
        // 마스코트가 흰색이라 하늘색 동그라미 위에 그림 (축하 창과 같은 모양, 크기만 작게)
        icon = {
            Box(Modifier.size(72.dp).background(BbolSky, CircleShape), contentAlignment = Alignment.Center) {
                PawMascot(Modifier.size(52.dp))
            }
        },
        title = { Text(text.title, textAlign = TextAlign.Center) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text.body)
                Text(
                    MISSION_PHOTO_NOTICE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(text.primary.action) }) { Text(text.primary.label) }
        },
        dismissButton = text.secondary?.let { button ->
            { TextButton(onClick = { onAction(button.action) }) { Text(button.label) } }
        },
        properties = DialogProperties(dismissOnClickOutside = false),
    )
}

