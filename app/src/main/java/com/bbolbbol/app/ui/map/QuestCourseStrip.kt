package com.bbolbbol.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bbolbbol.app.ui.course.CourseStrip

// ======================================================================
// 퀘스트 의뢰서(QuestScroll.kt)에 끼우는 연작 퀘스트 띠 (20단계). 규칙과 문구는 ui/course/CourseProgress.kt
//
//   CourseStripRow   한줄평 띠 바로 위 한 줄 (코스 장소의 의뢰서에만: 궁궐 순례의 다섯 궁, 내 관심사 코스 "카페 탐방" 등의 장소)
//     ┌──────────────────────────────────────────┐
//     │ (궁) 궁궐 순례 2/5 · 다음: 창경궁 ›          │  ← 옅은 보라(primaryContainer) 둥근 띠
//     └──────────────────────────────────────────┘
//     "다음: ○○ ›"일 때만 눌림 → 그 장소를 진행 중인 퀘스트로 수락하고 길잡이를 엶 (MapScreen.kt의 onCourseNext).
//     "여기가 다음 목적지", 완주, 받는 중에는 눌리지 않음
//   칩 줄 바로 아래에 두지 않은 까닭: 12-10까지 그 자리가 CLEAR·임무 완료 도장(위에서 72~162dp)에 가렸음. 도장을 종이 위 모서리로 올린 뒤에도 자리는 그대로 둠
// ======================================================================

/**
 * 띠 높이. 받는 중과 받은 뒤가 같아서 늦게 온 진행률이 아래 버튼을 밀지 않음
 * (종이 높이는 다 펼쳐진 크기로 재 두므로 펼쳐지는 중에 높이가 바뀌면 종이가 튐. 한줄평 띠와 같은 방식)
 */
private val COURSE_STRIP_HEIGHT = 40.dp

/** 띠 앞의 동그란 배지 크기 */
private val COURSE_BADGE_SIZE = 24.dp

/**
 * 연작 퀘스트 띠.
 *   strip   = 띠에 그릴 것 (CourseUi.strip)
 *   onClick = "다음: ○○ ›"를 눌렀을 때. strip.clickable이 아니면 눌리지 않음
 */
@Composable
internal fun CourseStripRow(strip: CourseStrip, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // 휴대폰의 글자 크기 설정을 키웠으면 높이도 같은 비율로 늘림 (상태와 상관없는 값이라 높이는 여전히 모두 같음)
    val height = COURSE_STRIP_HEIGHT * maxOf(1f, LocalDensity.current.fontScale)
    Surface(
        onClick = onClick,
        enabled = strip.clickable,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
        // 눌리는 띠만 화면 낭독이 버튼으로 읽게
        modifier = Modifier.fillMaxWidth().height(height).then(if (strip.clickable) Modifier.semantics { role = Role.Button } else Modifier),
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // 작은 코스 표시: 진한 보라 원 안에 코스 이름의 첫 글자 ("궁", "카". 새 그림 파일 없이)
            Box(Modifier.size(COURSE_BADGE_SIZE).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Text(strip.badge, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.onPrimary, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            // 종이 안의 기본 글씨는 가운데 정렬이라 왼쪽 정렬을 따로 줌. 좁은 화면에서는 한 줄에 들어갈 때까지만 글자를 줄이고,
            // 가장 작게 줄여도 안 들어가면(큰 글자 설정) 글자가 중간에서 잘리지 않고 끝이 "…"으로 줄어듦
            Text(
                strip.text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
            )
        }
    }
}
