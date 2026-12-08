package com.bbolbbol.app.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

// =====================================================================================
// 한줄평 화면의 대화창 두 개
//   ReviewReportDialog  남의 한줄평 ⋮ → [신고하기]: 사유 5개 중 하나를 고르고 [신고하기]
//   ReviewDeleteDialog  내 한줄평 [삭제]: "한줄평을 지울까요?" 확인
// 둘 다 보내는 동안에는 버튼을 끄고 창이 닫히지 않음 (닫기 규칙은 PlaceReviewState.kt의 closeReport, closeDelete).
// 실패하면 창 안에 이유를 적고 다시 누를 수 있음
// =====================================================================================

/**
 * 신고 사유를 고르는 창 (같이 퀘스트 신고 창과 같은 모양). 사유를 고르면 [신고하기]가 켜짐.
 *   onSelect  사유를 누름 (서버 값: ReviewReportReason)
 *   onConfirm [신고하기]
 *   onDismiss [취소], 바깥 누름, 뒤로 가기
 */
@Composable
internal fun ReviewReportDialog(report: ReviewReportState, onSelect: (String) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("한줄평 신고") },
        text = {
            Column {
                Text(
                    "신고 이유를 골라 주세요. 여러 명이 신고하면 한줄평이 숨겨져요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                // selectableGroup: 화면 낭독이 한 묶음의 고르기로 읽음. 줄 전체가 눌리고 라디오는 그림만 그림(onClick = null)
                Column(Modifier.selectableGroup()) {
                    REVIEW_REPORT_REASONS.forEach { (code, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = report.reason == code,
                                    enabled = !report.sending,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(code) },
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = report.reason == code, onClick = null)
                            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                        }
                    }
                }
                DialogError(report.error)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = report.reason != null && !report.sending) {
                Text(if (report.sending) "신고하는 중..." else "신고하기")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !report.sending) { Text("취소") } },
    )
}

/**
 * 삭제 확인 창.
 *   onConfirm [삭제]
 *   onDismiss [취소], 바깥 누름, 뒤로 가기
 */
@Composable
internal fun ReviewDeleteDialog(delete: ReviewDeleteState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("한줄평을 지울까요?") },
        text = {
            Column {
                Text("지운 방문에는 다시 쓸 수 있어요.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                DialogError(delete.error)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !delete.sending) {
                // 지우는 버튼이라 빨간 글자. 꺼져 있을 때는 Material의 흐린 색 그대로
                Text(if (delete.sending) "지우는 중..." else "삭제", color = if (delete.sending) colors.onSurface.copy(alpha = 0.38f) else colors.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !delete.sending) { Text("취소") } },
    )
}

/** 창 안의 실패 이유 한 줄 (빨강). 없으면 아무것도 안 그림 */
@Composable
private fun DialogError(message: String?) {
    if (message == null) return
    Spacer(Modifier.height(8.dp))
    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}
