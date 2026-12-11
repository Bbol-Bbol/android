package com.bbolbbol.app.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.ui.review.PHOTO_FAILED_NOTICE
import com.bbolbbol.app.ui.review.ReviewEditorSheet
import com.bbolbbol.app.ui.review.ReviewTagChip
import com.bbolbbol.app.ui.review.WRITTEN_NOTICE
import com.bbolbbol.app.ui.review.reviewToday
import com.bbolbbol.app.ui.theme.QuestRewardBg

// ======================================================================
// 퀘스트 의뢰서(QuestScroll.kt)에 끼우는 한줄평 그림. 상태와 문구 규칙은 QuestReview.kt
//
//   ReviewStrip        한줄평 띠 (목표 줄 아래, 큰 버튼 위). 한 줄짜리 낮은 띠
//     ┌──────────────────────────────────────────┐
//     │ 한줄평 12  (조용해요 5) (사진 명소 3)     › │  ← 연보라 둥근 칸. 키워드 칩은 많이 고른 순 2개. 띠 어디를 눌러도 한줄평 화면
//     └──────────────────────────────────────────┘
//     키워드 칩이 하나도 없으면 칩 자리에 최신 한 줄(“야경이 정말 예뻐요”)을 말줄임으로, 0개면 "아직 한줄평이 없어요",
//     받는 중·실패는 안내 한 줄. 어느 상태든 높이가 같아서 늦게 온 응답이 아래 버튼을 밀지 않음
//     (12-10까지는 둘째 줄에 최신 한 줄 + 쓴 사람 + "보기 ›"가 있는 두 줄 띠였고, "글이 많다"는 의견으로 한 줄로 줄임)
//   WriteReviewLine    인증 뒤 [한줄평 남기기] (테두리 버튼 한 줄), 남긴 뒤에는 "한줄평을 남겼어요"
//   QuestReviewEditor  [한줄평 남기기]로 여는 쓰기 시트. 지도 화면(MapScreen.kt)이 띄움
// ======================================================================

/**
 * 띠 높이 = 목표 줄(GoalRow)과 같은 44dp. 안의 가장 큰 것은 키워드 칩(22dp)과 글 한 줄(20dp)이라 위아래로 11dp씩 남음.
 * 내용에 맞춰 늘어나게 두지 않고 고정함: 종이 높이는 다 펼쳐진 크기로 재 두는데(QuestScroll.kt의 onSizeChanged),
 * 띠가 "받는 중"(글)에서 "있음"(칩)으로 바뀌며 높이가 달라지면 아래 버튼이 밀리고 종이가 튐
 */
private val REVIEW_STRIP_HEIGHT = 44.dp

/**
 * 한줄평 띠. 어디를 눌러도 onClick (그 장소의 한줄평 화면으로).
 *   content = 띠에 그릴 것 (QuestReview.kt의 reviewStripOf)
 */
@Composable
internal fun ReviewStrip(content: ReviewStripContent, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    // 휴대폰의 글자 크기 설정을 키웠으면 글자가 잘리지 않게 높이도 같은 비율로 늘림 (상태와 상관없는 값이라 높이는 여전히 모두 같음)
    val height = REVIEW_STRIP_HEIGHT * maxOf(1f, LocalDensity.current.fontScale)
    Surface(
        onClick = onClick,
        color = QuestRewardBg,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().height(height).semantics { role = Role.Button }, // 화면 낭독이 버튼으로 읽게
    ) {
        // 종이 안의 기본 글씨는 가운데 정렬이지만, 띠 안의 글은 style을 따로 줘서 왼쪽부터 놓임
        Row(Modifier.padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (content.title != null) {
                Text(content.title, style = typography.titleSmall, color = colors.onSurface, maxLines = 1, softWrap = false)
                if (content.count != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(content.count, style = typography.titleSmall, color = colors.primary, maxLines = 1, softWrap = false)
                }
            }
            // 가운데 칸: 키워드 칩, 칩이 없으면 옅은 글 한 줄(받는 중·실패의 안내, 최신 한 줄). 남은 폭을 다 써서 "›"를 오른쪽 끝으로 밀어 냄
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                // 칩은 남은 폭을 나눠 쓰고, 좁은 화면에서 모자라면 칩 안의 글자가 말줄임됨 (제목과 개수는 줄지 않음)
                content.chips.forEach { chip ->
                    Spacer(Modifier.width(6.dp))
                    ReviewTagChip(chip, Modifier.weight(1f, fill = false), compact = true)
                }
                if (content.chips.isEmpty() && content.line != null) {
                    if (content.title != null) Spacer(Modifier.width(8.dp))
                    Text(content.line, style = typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            // "보기" 글자는 빼고 "›"만 둠. 화면 낭독에는 전처럼 "보기"로 읽힘
            Text(
                "›",
                modifier = Modifier.semantics { contentDescription = REVIEW_STRIP_OPEN },
                style = typography.titleMedium,
                color = colors.primary,
                maxLines = 1,
            )
        }
    }
}

/** 띠 오른쪽 끝 "›"를 화면 낭독이 읽는 말 */
private const val REVIEW_STRIP_OPEN = "보기"

/**
 * 인증 뒤 [한줄평 남기기] 한 줄. [사진 올리기] 아래, 맨 아래 버튼 줄([카드 공유 | 파티 퀘스트 | 카카오맵]) 위.
 * 그 줄에 네 번째 버튼으로 넣으면 글자가 잘려서 따로 한 줄로 둠.
 * 진한 보라는 [사진 올리기] 하나만 쓰므로(지금 가장 먼저 할 일) 여기는 보라 테두리만 ([퀘스트 포기]와 같은 테두리 버튼, 높이는 아래 줄과 같은 40dp)
 *   row = 무엇을 그릴지 (QuestReview.kt의 writeReviewRow). HIDDEN이면 아무것도 그리지 않아서 줄 간격도 생기지 않음
 *   photoFailed = 한줄평은 남았는데 같이 고른 사진을 못 올림 → 남긴 뒤의 글을 그 안내로 바꿈 (드묾. 글이 길어 두 줄이 될 수 있음)
 */
@Composable
internal fun WriteReviewLine(row: WriteReviewRow, photoFailed: Boolean, onWrite: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    when (row) {
        WriteReviewRow.HIDDEN -> Unit
        WriteReviewRow.BUTTON -> OutlinedButton(
            onClick = onWrite,
            modifier = Modifier.fillMaxWidth().height(40.dp),
            shape = CircleShape,
            border = BorderStroke(1.dp, primary.copy(alpha = 0.6f)),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) { Text("한줄평 남기기", style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        // 남긴 뒤: 위의 "사진을 올렸어요."와 같은 모양의 한 줄 (종이의 기본 글씨, 가운데)
        // 버튼과 같은 40dp 칸에 둬서, 버튼이 이 글줄로 바뀔 때 종이 길이가 줄며 튀지 않게
        WriteReviewRow.WRITTEN -> Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            Text(if (photoFailed) PHOTO_FAILED_NOTICE else WRITTEN_NOTICE, color = primary, textAlign = TextAlign.Center)
        }
    }
}

/**
 * [한줄평 남기기]로 여는 쓰기 시트 (ui/review/ReviewEditorSheet.kt 그대로). 의뢰서를 닫지 않고 지도 화면 위에 띄움.
 * 적던 것이 있을 때 닫으면 버릴지 묻는 것도 그 시트가 함
 *   review  = MapUiState.review. editor가 null이면 아무것도 안 띄움
 *   actions = MapViewModel.reviewActions
 */
@Composable
internal fun QuestReviewEditor(review: QuestReviewUi, actions: QuestReviewController) {
    val editor = review.editor ?: return
    val today = remember { reviewToday() }
    ReviewEditorSheet(
        editor = editor,
        tagList = review.tagList,
        tagListError = review.tagListError,
        shareRow = review.shareRow, // "내 정보도 함께 보이기" 줄. 서버가 아는 기능인지는 띠 응답으로 정함
        today = today,
        onLoadTags = actions::loadTags,
        onLoadShareInfo = actions::loadShareInfo,
        onToggleTag = actions::toggleTag,
        onContentChange = actions::editContent,
        onShareProfileChange = actions::setShareProfile,
        onPhotoChange = actions::setPhoto,
        onSubmit = actions::submit,
        onDismiss = actions::closeEditor,
    )
}
