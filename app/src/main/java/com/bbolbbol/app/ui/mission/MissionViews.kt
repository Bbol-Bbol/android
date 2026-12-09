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

/** "임무 완료" 도장이 기울어진 각도(도). CLEAR 도장(왼쪽으로 기울어짐)과 마주 보게 오른쪽으로 기울임 */
private const val MISSION_STAMP_TILT = 12f

/**
 * 보라색 "임무 완료" 도장. CLEAR 도장(QuestScroll.kt의 ClearStamp)과 같은 모양이고 색과 글만 다름:
 * 동그라미 두 겹 테두리 안에 발바닥 + "임무 완료". 크게 투명하게 시작해서 통통 튀며 제자리에 찍힘.
 * 임무를 해낸 사진을 올린 그 시트에서만 보이므로 늘 찍히는 동작을 보여 줌
 */
@Composable
internal fun MissionStamp(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val scale = remember { Animatable(2.4f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(0.9f, tween(150)) } // 살짝 비치게 0.9 (도장 잉크 느낌)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = MISSION_STAMP_TILT
            }
            .size(90.dp) // CLEAR 도장과 같은 크기 (12-10 70dp에서 키움)
            .border(3.dp, color, CircleShape) // 바깥 테두리
            .padding(5.dp)
            .border(1.5.dp, color, CircleShape), // 안쪽 얇은 테두리
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(PawIcon, contentDescription = null, Modifier.size(22.dp), tint = color)
            Text(
                "임무\n완료",
                color = color,
                fontSize = 16.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
        }
    }
}
