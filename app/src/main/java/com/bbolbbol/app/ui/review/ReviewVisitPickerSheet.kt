package com.bbolbbol.app.ui.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.WritableVisit
import kotlinx.coroutines.launch
import java.time.LocalDate

// =====================================================================================
// 방문 고르기 시트 (한줄평 화면에서 [한줄평 쓰기]를 눌렀는데 한줄평을 안 쓴 방문이 2개 이상일 때만 뜸)
//
//   ┌────────────────────────────────────┐
//   │ 어느 방문의 한줄평인가요?             │
//   │ 경복궁에서 한줄평을 안 쓴 방문이에요   │
//   │ ┌ (●) 12월 7일 (월) 오후 2:10 ────┐ │  ← 고른 칸: 연보라 바탕 + 보라 테두리. 처음에는 가장 최근 방문
//   │ │     오늘 · 가장 최근 방문        │ │
//   │ └────────────────────────────────┘ │
//   │ ┌ ( ) 11월 30일 (월) 오전 10:30 ──┐ │
//   │ │     1주 전                      │ │
//   │ └────────────────────────────────┘ │
//   │ 12월 1일 방문에는 이미 한줄평을 ...   │  ← 목록 첫 쪽에 내 한줄평이 있을 때만
//   │ [        이 방문으로 쓰기         ]  │
//   └────────────────────────────────────┘
// 방문이 1개면 이 시트 없이 바로 쓰기 시트로 감 (ReviewLogic.kt의 writeStartOf).
// 고른 방문과 여닫는 규칙은 PlaceReviewState.kt (startWrite, pickVisit, writeForPickedVisit)
// =====================================================================================

/**
 * 방문 고르기 시트.
 *   placeName     "{장소 이름}에서 한줄평을 안 쓴 방문이에요"에 씀. 비었으면 장소 이름 없이 보임
 *   picker        쓸 수 있는 방문들(최신순)과 지금 고른 방문
 *   writtenNotice 이미 한줄평을 쓴 방문 안내 (ReviewLogic.kt의 writtenVisitsNotice). 없으면 null
 *   today         "오늘", "1주 전"을 셀 기준 날짜
 *   onPick        방문 하나를 누름 (completionId)
 *   onConfirm     [이 방문으로 쓰기]: 시트가 다 내려간 뒤 불림 → 고른 방문의 쓰기 시트가 열림
 *   onDismiss     끌어내림, 바깥 누름, 뒤로 가기
 */
@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
internal fun ReviewVisitPickerSheet(
    placeName: String,
    picker: VisitPickerState,
    writtenNotice: String?,
    today: LocalDate,
    onPick: (Long) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // 반만 열린 상태 없이 [이 방문으로 쓰기]까지 한 번에 보이게
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // hide()는 내려가는 애니메이션이 끝날 때까지 기다리는 suspend 함수라 코루틴에서 부름
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        // 안쪽 여백은 다른 바텀시트(프로필 꾸미기, 하루 활동)와 같게 좌우 24dp, 아래 16dp
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            Text("어느 방문의 한줄평인가요?", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(4.dp))
            Text(
                if (placeName.isBlank()) "한줄평을 안 쓴 방문이에요" else "${placeName.trim()}에서 한줄평을 안 쓴 방문이에요",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            // 방문이 많으면 이 칸만 스크롤 (제목과 아래 버튼은 늘 보임). selectableGroup: 화면 낭독이 한 묶음의 고르기로 읽음
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                picker.visits.forEachIndexed { index, visit ->
                    VisitRow(
                        visit = visit,
                        selected = visit.completionId == picker.selectedId,
                        latest = index == 0, // 서버가 최신순으로 줌
                        today = today,
                        onClick = { onPick(visit.completionId) },
                    )
                }
            }

            if (writtenNotice != null) {
                Spacer(Modifier.height(12.dp))
                Text(writtenNotice, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                // 시트를 아래로 내리는 애니메이션이 끝난 뒤 쓰기 시트로 바꿈 (마이페이지 바텀시트와 같은 방식).
                // 연타해도 두 번째는 방문 고르기가 이미 닫혀 있어서 아무 일도 안 함 (writeForPickedVisit)
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onConfirm() } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("이 방문으로 쓰기") }
        }
    }
}

/**
 * 방문 한 칸: 라디오 + "12월 7일 (월) 오후 2:10" + "오늘 · 가장 최근 방문".
 * 고른 칸은 연보라 바탕(primaryContainer) + 보라 테두리(primary), 나머지는 흰 바탕 + 연한 테두리.
 * 칸 전체가 눌리고(selectable), 라디오는 그림만 그림(onClick = null) → 화면 낭독이 칸 하나를 "라디오 버튼"으로 한 번만 읽음
 */
@Composable
private fun VisitRow(visit: WritableVisit, selected: Boolean, latest: Boolean, today: LocalDate, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surface,
        border = if (selected) BorderStroke(1.5.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    visitDateTimeLine(visit.visitedAt, today),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                Text(visitAgoLine(visit.visitedAt, today, latest), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
