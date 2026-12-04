package com.bbolbbol.app.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

// =====================================================================================
// 진행 중인 퀘스트 바로 포기하기. 상세 시트까지 가지 않고 그 자리에서 포기함 (상세 시트의 [퀘스트 포기]와 같은 일: QuestStore.remove)
//   - 홈의 진행 중인 퀘스트 줄: 왼쪽으로 밀기, 꾹 누르기
//   - 지도의 진행 중 띠, 길잡이 카드: 꾹 누르기 (띠는 옆으로 밀어 다음 퀘스트로 넘기는 데 쓰므로 밀기는 안 씀)
// 어느 쪽이든 바로 지우지 않고 확인 창을 띄움. 파티 퀘스트는 포기가 아니라 "나가기"라서 여기 없음 (파티 상세에서)
// =====================================================================================

/** 퀘스트 포기 확인 창. name = 장소 이름 */
@Composable
internal fun GiveUpDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("퀘스트를 포기할까요?") },
        text = { Text("'$name' 퀘스트를 진행 중에서 뺄게요. 다시 수락하면 언제든 이어서 할 수 있어요.") },
        confirmButton = {
            TextButton(onClick = onConfirm, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text("포기")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/**
 * 왼쪽으로 밀면 뒤에서 빨간 "포기" 바탕이 드러나고, 끝까지 밀면 onSwiped(확인 창을 띄움).
 * 확인 창이 떠 있는 동안(asking)은 밀린 채로 두고, 창이 닫히면(취소) 제자리로 돌아옴. 포기하면 줄이 목록에서 빠짐.
 *   rowColor = 줄 바탕색. 밀 때 뒤의 빨간 바탕이 줄을 비쳐 보이지 않게 줄을 이 색으로 칠함 (카드나 시트의 바탕색)
 */
@Composable
internal fun SwipeToGiveUp(rowColor: Color, asking: Boolean, onSwiped: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(asking) {
        if (!asking && state.currentValue != SwipeToDismissBoxValue.Settled) state.reset()
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { onSwiped() },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Close, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                    Text("포기", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        },
    ) {
        Box(Modifier.background(rowColor)) { content() }
    }
}

/**
 * 꾹 누르면 onLongPress (짧게 진동). 짧게 누르는 것은 건드리지 않아서, 안에 있는 버튼은 그대로 눌림.
 * 지도의 길잡이 카드에 씀 (카드 바탕을 꾹 누르면 포기 확인 창)
 */
@Composable
internal fun Modifier.onLongPress(onLongPress: () -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(onLongPress) // 다시 그릴 때마다 손 감지를 새로 시작하지 않게
    return pointerInput(Unit) {
        detectTapGestures(onLongPress = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            current()
        })
    }
}
