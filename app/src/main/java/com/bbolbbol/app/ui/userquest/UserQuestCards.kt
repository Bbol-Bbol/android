package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.ui.map.distanceText
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.MyPageCard

// 같이 퀘스트 화면들이 같이 쓰는 부품 (목록 카드, 상태 꼬리표, 확인 창).
// 카드·색·모서리는 마이페이지 화면들과 같은 부품(MyPageCard)과 테마(MaterialTheme)를 그대로 씀

/**
 * 퀘스트 목록 카드. 공개 목록과 내 목록이 같이 씀.
 *
 *   [상태]                                 350m
 *   퀘스트 제목
 *   장소 이름 · 카테고리
 *   12.12(토) 수행 · 12.11까지 모집 · 참여 2/3명
 *   만든 사람 닉네임 · 20대 · 여성
 *   참여 중                                   ← 내가 참여한 퀘스트에만 (myStateLine: "인증 완료 · 1명 더 인증하면 성공" 등)
 */
@Composable
internal fun QuestSummaryCard(q: UserQuestSummary, categoryNames: Map<String, String>, onClick: () -> Unit) {
    MyPageCard(onClick = onClick) {
        Column(
            Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(q.status)
                Spacer(Modifier.weight(1f))
                // 거리는 위치를 보내서 받은 공개 목록에만 있음 (내 목록은 늘 null)
                q.distance?.let {
                    Text(distanceText(it.toFloat()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                q.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                questPlaceLine(q, categoryNames),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(questMetaLine(q), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "만든 사람 ${creatorBriefLine(q.creator)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            myStateLine(q, todayInKorea())?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** 상태 꼬리표 ([모집 중] [모집 마감] [오늘 수행] [성공] [끝남] [모집 실패]). 색은 statusTone으로 정함 */
@Composable
internal fun StatusChip(status: String) {
    val colors = MaterialTheme.colorScheme
    when (statusTone(status)) {
        StatusTone.ACTIVE -> QuestChip(statusLabel(status), colors.primary, colors.onPrimary)
        StatusTone.WAITING -> QuestChip(statusLabel(status), colors.primaryContainer, colors.onPrimaryContainer)
        StatusTone.SUCCESS -> QuestChip(statusLabel(status), colors.tertiaryContainer, colors.onTertiaryContainer)
        StatusTone.MUTED -> QuestChip(statusLabel(status), colors.surfaceContainerHighest, colors.onSurfaceVariant)
    }
}

/** 알약 모양 꼬리표 하나. 지도 화면의 분류 꼬리표(PlaceSheet)와 같은 크기 */
@Composable
internal fun QuestChip(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * 되돌릴 수 없거나 헷갈리기 쉬운 동작(삭제, 내보내기, 참여 취소)을 하기 전에 한 번 더 묻는 창.
 * destructive가 true면 확인 글자가 빨강
 */
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
