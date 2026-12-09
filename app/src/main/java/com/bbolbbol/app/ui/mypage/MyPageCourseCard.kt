package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.dropUnlessResumed
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.course.CourseItem
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.QuestCourse
import com.bbolbbol.app.ui.course.courseCardText
import com.bbolbbol.app.ui.theme.PawIcon

// =====================================================================================
// 마이페이지 "연작 퀘스트" 카드 (20단계). 규칙과 문구는 ui/course/ (CourseProgress.kt)
//
//   연작 퀘스트
//   (궁) 궁궐 순례                              1/5
//    (✓)     ( )     ( )     ( )    (준비 중)
//   경복궁   창덕궁   창경궁   덕수궁   경희궁
//   1/5 · 다음: 창덕궁
//   [          다음 목적지 길잡이          ]
//
// - 도장 칸: 가 본 곳 = 보라로 채운 원 + 흰 체크, 안 가 본 곳 = 빈 원(다음 목적지는 보라 테두리), 서버에서 못 찾은 곳 = 회색 점선 원 "준비 중"
// - 찾은 장소의 칸을 누르면 지도 탭에서 그 궁의 의뢰서를 엶 (의뢰서에 연작 퀘스트 띠가 보임)
// - [다음 목적지 길잡이]: 다음 목적지를 진행 중인 퀘스트로 수락하고 지도 탭의 길잡이로 감. 완주했거나 다음 목적지가 없으면 버튼이 없음
// - 쓰는 값: MyPageUiState.courseProgress / courseLoading / courseFailed (마이 탭에 들어올 때마다 GET /places 한 번, 캐시 없음)
// =====================================================================================

/** 도장 칸의 원 지름 */
private val STAMP_SIZE = 44.dp

/**
 * 연작 퀘스트 카드.
 *   progress = 받은 진행률. 아직 못 받았으면 null이고 도장 칸은 옅은 빈 원
 *   loading / failed = 받는 중 / 요청이 실패함 ("불러오지 못했어요". 장소를 못 찾은 "준비 중"과 다름)
 *   onPlaceClick = 도장 칸을 누름 → 그 장소의 의뢰서
 *   onGuideNext  = [다음 목적지 길잡이] → 다음 목적지를 수락하고 길잡이
 */
@Composable
internal fun CourseCard(
    course: QuestCourse,
    progress: CourseProgress?,
    loading: Boolean,
    failed: Boolean,
    onPlaceClick: (placeId: Long) -> Unit,
    onGuideNext: (next: Place) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // 실패했으면 전에 받은 진행률을 쓰지 않음 (낡은 값을 지금 것처럼 보이지 않게)
    val shown = progress?.takeIf { !failed }
    MyPageCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING)) {
            OneLineText("연작 퀘스트", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            // 제목 줄: (궁) 궁궐 순례 ........ 1/5
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Text(course.badge, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.onPrimary, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                OneLineText(course.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                if (shown != null) {
                    OneLineText("${shown.done}/${shown.total}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = colors.primary)
                }
            }
            Spacer(Modifier.height(14.dp))
            // 도장 다섯 칸. 칸마다 같은 폭이라 장소 이름이 원 바로 아래 가운데에 옴
            Row(Modifier.fillMaxWidth()) {
                course.stops.forEachIndexed { index, stop ->
                    val item = shown?.items?.getOrNull(index)
                    CourseStamp(
                        name = stop.name,
                        state = stampState(item, isNext = item != null && item.stop == shown?.next),
                        // 찾은 장소만 눌림. dropUnlessResumed: 연타해도 지도 탭으로 한 번만 넘어감
                        onClick = item?.place?.let { place -> dropUnlessResumed { onPlaceClick(place.placeId) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            // 진행 한 줄: "1/5 · 다음: 창덕궁" / "5/5 · 완주했어요!" / 받는 중 / 실패.
            // 한 줄로 자르지 않음: 좁은 화면이나 큰 글자 설정에서 실패 안내가 "…"으로 잘리지 않고 다음 줄로 넘어가게
            Text(
                when {
                    shown != null -> courseCardText(shown)
                    failed -> "불러오지 못했어요. 마이 탭에 다시 들어와 주세요"
                    else -> "진행 상황을 불러오는 중…" // 받는 중이거나 아직 받기 전
                },
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    shown?.complete == true -> colors.primary
                    shown != null -> colors.onSurface
                    failed -> colors.error
                    else -> colors.onSurfaceVariant
                },
            )
            // 다음 목적지가 있을 때만. 완주했거나 못 찾은 곳만 남았으면 버튼이 없음.
            // 처음 받는 중에는 꺼진 버튼으로 자리를 잡아 둠 → 진행률이 오면서 아래 카드들이 밀려 내려가지 않음
            val next = shown?.nextPlace
            if (next != null || (shown == null && !failed)) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = dropUnlessResumed { next?.let(onGuideNext) },
                    enabled = next != null && !loading, // 다시 받는 중에도 잠깐 막음 (받고 나면 다음 목적지가 바뀔 수 있음)
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = CircleShape,
                ) {
                    Icon(PawIcon, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("다음 목적지 길잡이", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/** 도장 칸 하나의 모양 */
internal enum class StampState {
    VISITED, // 가 본 곳: 보라로 채운 원 + 흰 체크
    NEXT, // 다음 목적지: 보라 테두리 빈 원
    OPEN, // 아직 안 가 본 곳: 옅은 테두리 빈 원
    MISSING, // 서버에서 못 찾은 곳: 회색 점선 원 + "준비 중"
    UNKNOWN, // 진행률을 아직 못 받음(받는 중, 실패): 옅은 빈 원. 눌리지 않음
}

/** 도장 칸의 모양을 정함. item = 그 칸의 진행(못 받았으면 null), isNext = 다음 목적지인지 */
internal fun stampState(item: CourseItem?, isNext: Boolean): StampState = when {
    item == null -> StampState.UNKNOWN
    item.place == null -> StampState.MISSING
    item.visited -> StampState.VISITED
    isNext -> StampState.NEXT
    else -> StampState.OPEN
}

/**
 * 도장 칸: 원 + 아래 장소 이름.
 *   onClick = 눌렀을 때 (그 장소의 의뢰서). null이면 눌리지 않음 (못 찾은 곳, 아직 못 받음)
 */
@Composable
private fun CourseStamp(name: String, state: StampState, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        // 칸 전체(원 + 이름)가 눌림. 물결은 둥근 네모 안에만
        modifier
            .clip(MaterialTheme.shapes.small)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(STAMP_SIZE), contentAlignment = Alignment.Center) {
            when (state) {
                StampState.VISITED -> Box(Modifier.size(STAMP_SIZE).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, contentDescription = "가 본 곳", Modifier.size(26.dp), tint = colors.onPrimary)
                }
                StampState.NEXT -> Box(Modifier.size(STAMP_SIZE).border(2.dp, colors.primary, CircleShape))
                StampState.OPEN -> Box(Modifier.size(STAMP_SIZE).border(2.dp, colors.outline, CircleShape))
                StampState.UNKNOWN -> Box(Modifier.size(STAMP_SIZE).border(2.dp, colors.outlineVariant, CircleShape))
                StampState.MISSING -> {
                    // 회색 점선 원: 선 2dp, 4dp 긋고 3dp 띄움 (의뢰서 목표 줄의 점선 동그라미와 같은 무늬)
                    val dash = colors.outline
                    Canvas(Modifier.size(STAMP_SIZE)) {
                        val w = 2.dp.toPx()
                        drawCircle(
                            dash,
                            radius = (size.minDimension - w) / 2,
                            style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                        )
                    }
                    // 원 안에 들어갈 때까지 글자를 줄임 (큰 글자 설정에서도 점선 원 밖으로 넘치지 않게)
                    Text(
                        "준비 중",
                        modifier = Modifier.padding(horizontal = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 5.sp, maxFontSize = 11.sp, stepSize = 0.5.sp),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        OneLineText(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = when (state) {
                StampState.NEXT -> colors.primary
                StampState.MISSING, StampState.UNKNOWN -> colors.onSurfaceVariant
                else -> colors.onSurface
            },
            textAlign = TextAlign.Center,
        )
    }
}
