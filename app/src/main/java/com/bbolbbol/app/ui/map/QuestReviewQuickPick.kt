package com.bbolbbol.app.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.ReviewTagItem
import com.bbolbbol.app.data.ReviewTagListResponse
import com.bbolbbol.app.ui.review.ReviewEditorState
import com.bbolbbol.app.ui.theme.PillChip

// ======================================================================
// "퀘스트 달성!" 축하 창 안의 빠른 키워드 고르기 (ui/theme/Celebration.kt의 extra 자리).
// 도착 인증 직후가 한줄평을 남기기 가장 쉬운 때라서, 시트를 열지 않고 축하 창에서 키워드만 골라 바로 남김.
//
// 상태를 따로 두지 않고 의뢰서의 쓰기 시트와 같은 초안(MapUiState.review.editor)을 씀:
//   인증에 성공하면 MapViewModel이 방금 한 방문의 초안을 열어 둠 (startWrite) → 축하 창이 그 초안의 키워드를 고름
//   [남기기]                       그 초안을 그대로 보냄 (QuestReviewController.submit). 남겨지면 축하 창도 닫힘
//   [키워드 더 보기 · 한 줄 쓰기]   축하 창만 닫음 → 같은 초안으로 쓰기 시트가 뜸 (고른 키워드가 그대로 있음)
//   [건너뛰기], 카드 밖 누름        축하 창을 닫고 초안도 버림. 나중에 의뢰서의 [한줄평 남기기]로 쓸 수 있음
// 키워드 목록을 못 받았으면 축하 창은 예전처럼 [좋아요]만 보임 (MapScreen.kt)
// ======================================================================

/** 축하 창에서 바로 보여 줄 키워드 수. 더 고르려면 [키워드 더 보기 · 한 줄 쓰기] */
private const val QUICK_PICK_COUNT = 8

/**
 * 축하 창에서 바로 보여 줄 키워드: 이 장소에서 많이 고른 키워드(popular, 많은 순) 먼저, 모자라면 서버 순서(첫 분류부터)로 채움.
 * 키워드 목록에 없는 코드는 건너뜀
 */
internal fun quickPickTags(list: ReviewTagListResponse, popular: List<ReviewTagCount>, count: Int = QUICK_PICK_COUNT): List<ReviewTagItem> {
    val all = list.groups.flatMap { it.tags }
    val byCode = all.associateBy { it.code }
    return (popular.mapNotNull { byCode[it.code] } + all).distinct().take(count)
}

/**
 * 축하 창 안에 그리는 것: "○○, 어땠어요?" / 키워드 칩 / [키워드 더 보기 · 한 줄 쓰기] / [건너뛰기] [남기기].
 *   editor  = 방금 한 방문의 쓰기 초안 (고른 키워드, 보내는 중, 오류)
 *   tags    = 보여 줄 키워드 (quickPickTags), maxTags = 고를 수 있는 수. 다 고르면 안 고른 칩은 흐려지고 눌리지 않음
 *   onSubmit= [남기기]. 키워드를 하나라도 골라야 켜짐
 * 칩(36dp)이 여러 줄로 붙어 있어서, 칩마다 누르는 영역을 48dp로 넓히는 기본값을 꺼서 줄 사이가 벌어지지 않게 함 (쓰기 시트의 칩과 같음)
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
internal fun QuickReviewPick(
    placeName: String,
    editor: ReviewEditorState,
    tags: List<ReviewTagItem>,
    maxTags: Int,
    onToggle: (code: String) -> Unit,
    onMore: () -> Unit,
    onSkip: () -> Unit,
    onSubmit: () -> Unit,
) {
    val picked = editor.draft.tags
    Text("$placeName, 어땠어요?", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Text("${maxTags}개까지 골라요. 건너뛰어도 돼요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tags.forEach { tag ->
                val on = tag.code in picked
                PillChip(tag.name, selected = on, onClick = { onToggle(tag.code) }, enabled = on || picked.size < maxTags)
            }
        }
    }
    TextButton(onClick = onMore, enabled = !editor.sending) { Text("키워드 더 보기 · 한 줄 쓰기") }
    editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSkip, enabled = !editor.sending, modifier = Modifier.weight(1f).height(48.dp), shape = CircleShape) {
            Text("건너뛰기")
        }
        Button(
            onClick = onSubmit,
            enabled = picked.isNotEmpty() && !editor.sending,
            modifier = Modifier.weight(1f).height(48.dp),
            shape = CircleShape,
        ) { Text(if (editor.sending) "남기는 중..." else "남기기") }
    }
}
