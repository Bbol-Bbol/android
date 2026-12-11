package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.dropUnlessResumed
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.course.CourseEntry
import com.bbolbbol.app.ui.course.CourseItem
import com.bbolbbol.app.ui.course.CourseNotice
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.CourseState
import com.bbolbbol.app.ui.course.INTEREST_COURSE_SIZE
import com.bbolbbol.app.ui.course.courseCardText
import com.bbolbbol.app.ui.course.courseEmptyText
import com.bbolbbol.app.ui.course.courseFarText
import com.bbolbbol.app.ui.course.courseNoticeText
import com.bbolbbol.app.ui.course.interestCourseKind
import com.bbolbbol.app.ui.theme.PawIcon

// =====================================================================================
// 마이페이지 "연작 퀘스트" 카드 (20단계). 규칙과 문구는 ui/course/ (CourseProgress.kt, InterestCourse.kt)
//
//   코스가 하나일 때 (관심사가 없거나 유적지뿐: 궁궐 순례만)
//   연작 퀘스트
//   (궁) 궁궐 순례                              1/5
//    (✓)     ( )     ( )     ( )    (준비 중)
//   경복궁   창덕궁   창경궁   덕수궁   경희궁
//   1/5 · 다음: 창덕궁
//   [          다음 목적지 길잡이          ]
//
//   코스가 둘 이상일 때 (관심사 코스가 있음): 제목 줄 자리에 코스 칩 줄. 칩을 누르면 그 코스로 바뀜
//   연작 퀘스트                                  2/5
//   [카페 탐방 관심사] [공원 산책 관심사] [궁궐 순례]    ← 넘치면 옆으로 밀어서 봄
//    (✓)     (✓)     ( )     ( )     ( )
//   (카페 이름 다섯, 두 줄까지)
//   2/5 · 다음: ○○
//   [          다음 목적지 길잡이          ]
//
// - 코스 칩: 내 관심 카테고리 순서대로, 궁궐 순례는 관심사에 유적지가 없으면 맨 끝. 관심사에서 온 칩에는 작은 "관심사" 표시.
//   고른 칩은 연보라 바탕 + 보라 테두리. 처음에는 코스가 실제로 있는 첫 자리 (ui/course/의 selectedEntry)
// - 도장 칸: 가 본 곳 = 보라로 채운 원 + 흰 체크, 안 가 본 곳 = 빈 원(다음 목적지는 보라 테두리), 서버에서 못 찾은 곳 = 회색 점선 원 "준비 중"
// - 찾은 장소의 칸을 누르면 지도 탭에서 그 장소의 의뢰서를 엶 (의뢰서에 연작 퀘스트 띠가 보임)
// - [다음 목적지 길잡이]: 다음 목적지를 진행 중인 퀘스트로 수락하고 지도 탭의 길잡이로 감. 다음 목적지가 없으면 버튼이 없음
// - 관심사 코스를 완주하면 "5/5 · 완주했어요!"와 [새 코스 받기]: 주변 추천을 다시 받아 안 가 본 곳으로 새 코스를 만듦. 궁궐 순례는 완주해도 그대로
// - 지금 있는 곳이 관심사 코스에서 멀면(3km 넘게) 완주 전에도 "2/5 · 지금 있는 곳에서 멀어요"와 [이 근처로 새 코스 받기]
// - 관심사 코스를 아직 못 만들었으면(내 위치를 모름, 주변에 장소가 적음) 옅은 빈 원 다섯 칸과 안내 한 줄. 추천 요청이 실패했으면 [다시 시도]
// - 카드 높이를 고정함: 도장 칸의 이름은 코스와 상관없이 늘 두 줄 자리, 코스를 만드는 중이거나 내 위치를 기다릴 때도 꺼진 버튼으로 버튼 자리를 잡음
//   → 칩을 바꾸거나 코스가 만들어질 때 아래 카드들이 오르내리지 않음
// - 쓰는 값: MyPageUiState.courseEntries / coursePicked / courseStates (마이 탭에 들어올 때마다 코스마다 GET /places 한 번, 캐시 없음)
// =====================================================================================

/** 도장 칸의 원 지름 */
private val STAMP_SIZE = 44.dp

/** 제목 줄 앞의 동그란 배지 크기 (코스가 하나일 때의 "(궁) 궁궐 순례") */
private val COURSE_BADGE_SIZE = 24.dp

/**
 * 도장 칸의 장소 이름 줄 수. 코스와 상관없이 늘 두 줄 자리를 잡음 (궁 이름처럼 한 줄인 이름도):
 * 관심사 코스의 가게 이름은 길어서 두 줄이 필요하고, 코스마다 줄 수가 다르면 칩을 바꿀 때 카드 높이가 달라짐
 */
private const val STAMP_NAME_LINES = 2

/** 카드 맨 아래 버튼 자리에 둘 것 (courseAction) */
internal enum class CourseAction {
    GUIDE, // [다음 목적지 길잡이]
    RENEW, // [새 코스 받기]: 관심사 코스를 완주했거나, 남은 곳이 모두 "준비 중"이라 더 갈 수 없거나, 지금 있는 곳에서 멂
    RETRY, // [다시 시도]: 추천 요청이 실패해 관심사 코스를 못 만듦 (같은 자리에서는 자동으로 다시 받지 않아서 버튼으로 다시 받음)
    WAIT, // 꺼진 [다음 목적지 길잡이]로 자리만 잡아 둠: 진행률을 처음 받는 중, 관심사 코스를 만드는 중, 코스를 만들 내 위치를 기다리는 중
    //      → 진행률이 오거나 코스가 만들어지면서 아래 카드들이 밀려 내려가지 않음
    NONE, // 버튼 없음: 주변에 장소가 적어 코스를 못 만듦, 진행률 요청 실패, 궁궐 순례 완주
}

/**
 * 코스 자리 entry와 그 상태 state로 버튼 자리에 둘 것을 정함.
 *   far = 지금 있는 곳이 그 코스에서 먼지 (MyPageUiState.courseFar). 관심사 코스만 봄: 멀면 완주 전에도 새 코스를 받을 수 있음
 */
internal fun courseAction(entry: CourseEntry, state: CourseState, far: Boolean = false): CourseAction {
    // 아직 못 만든 관심사 코스: 까닭이 없으면 만드는 중이거나 내 위치를 기다리는 중
    if (entry.course == null) return when (state.notice) {
        null -> CourseAction.WAIT
        CourseNotice.TOO_FEW -> CourseAction.NONE
        else -> CourseAction.RETRY // 추천 요청 실패, [다시 시도]를 눌렀는데 내 위치를 모름
    }
    if (state.failed) return CourseAction.NONE
    val progress = state.progress ?: return CourseAction.WAIT
    return when {
        entry.generated && (far || progress.nextPlace == null) -> CourseAction.RENEW
        progress.nextPlace != null -> CourseAction.GUIDE
        else -> CourseAction.NONE
    }
}

/** 관심사 코스가 지금 있는 곳에서 멀어서 카드가 "멀어요"로 바뀌는지: 다음 목적지가 남아 있을 때만 (완주했거나 막힌 코스는 그 문구가 먼저) */
private fun farLine(entry: CourseEntry, progress: CourseProgress, far: Boolean): Boolean =
    far && entry.generated && progress.nextPlace != null

/**
 * 도장 칸 아래의 진행 한 줄.
 *   코스를 아직 못 만듦 → 까닭이나 "만드는 중" (ui/course/의 courseEmptyText)
 *   진행률을 받음      → "1/5 · 다음: 창덕궁" / "5/5 · 완주했어요!" (courseCardText).
 *                       관심사 코스가 지금 있는 곳에서 멀면 "2/5 · 지금 있는 곳에서 멀어요" (courseFarText)
 *   요청이 실패함      → "불러오지 못했어요" (장소를 못 찾은 "준비 중"과 다름)
 *   그 밖             → 받는 중이거나 아직 받기 전
 *   progress = 카드에 보일 진행률 (실패했으면 전에 받은 값을 쓰지 않으므로 null)
 *   locationKnown = 코스를 만들 내 위치(새로 잰 위치)를 아는지, far = 지금 있는 곳이 그 코스에서 먼지
 */
internal fun courseLine(entry: CourseEntry, state: CourseState, progress: CourseProgress?, locationKnown: Boolean, far: Boolean = false): String = when {
    entry.course == null -> courseEmptyText(interestCourseKind(entry.category)?.placeWord.orEmpty(), state, locationKnown)
    progress != null -> if (farLine(entry, progress, far)) courseFarText(progress) else courseCardText(progress)
    state.failed -> "불러오지 못했어요. 마이 탭에 다시 들어와 주세요"
    else -> "진행 상황을 불러오는 중…"
}

/**
 * [새 코스 받기] 버튼의 글자. 받는 중이면 "새 코스를 받는 중…",
 * 지금 있는 곳에서 멀어서 완주 전에 연 버튼이면 "이 근처로 새 코스 받기", 그 밖(완주, 남은 곳이 모두 준비 중)에는 "새 코스 받기"
 */
internal fun courseRenewLabel(entry: CourseEntry, state: CourseState, far: Boolean): String {
    val progress = state.progress
    return when {
        state.making -> "새 코스를 받는 중…"
        progress != null && farLine(entry, progress, far) -> "이 근처로 새 코스 받기"
        else -> "새 코스 받기"
    }
}

/**
 * 연작 퀘스트 카드.
 *   entries = 코스 목록 (칩 줄). 하나뿐이면 칩 줄 없이 그 코스의 제목 줄을 보임
 *   shown   = 지금 보이는 코스 자리 (고른 칩)
 *   state   = 그 코스의 상태: 진행률(아직 못 받았으면 null이고 도장 칸은 옅은 빈 원), 받는 중, 실패, 만드는 중, 안내
 *   busy    = 어느 코스든 추천을 받아 만드는 중 → [새 코스 받기]와 [다시 시도]를 잠깐 막음 (한 번에 하나만 만듦)
 *   locationKnown = 코스를 만들 내 위치(새로 잰 위치)를 아는지. 관심사 코스를 못 만든 자리의 안내를 고름 (위치를 기다림 / 곧 만듦)
 *   far     = 지금 있는 곳이 보이는 코스에서 먼지 → 관심사 코스면 완주 전에도 [이 근처로 새 코스 받기]
 *   onSelect     = 코스 칩을 누름
 *   onPlaceClick = 도장 칸을 누름 → 그 장소의 의뢰서
 *   onGuideNext  = [다음 목적지 길잡이] → 다음 목적지를 수락하고 길잡이
 *   onRenew      = [새 코스 받기]
 *   onRetry      = [다시 시도] (못 만든 관심사 코스를 다시 만들어 봄)
 */
@Composable
internal fun CourseCard(
    entries: List<CourseEntry>,
    shown: CourseEntry,
    state: CourseState,
    busy: Boolean,
    locationKnown: Boolean,
    far: Boolean,
    onSelect: (code: String) -> Unit,
    onPlaceClick: (placeId: Long) -> Unit,
    onGuideNext: (next: Place) -> Unit,
    onRenew: (code: String) -> Unit,
    onRetry: (code: String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val course = shown.course
    // 실패했으면 전에 받은 진행률을 쓰지 않음 (낡은 값을 지금 것처럼 보이지 않게)
    val progress = state.progress?.takeIf { !state.failed && course != null }
    val count = progress?.let { "${it.done}/${it.total}" }
    val countStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val chips = entries.size > 1
    MyPageCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING)) {
            // 머리 줄: 연작 퀘스트 ........ 2/5 (수는 칩 줄이 있을 때만 여기에. 코스가 하나면 아래 제목 줄에 있음)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OneLineText("연작 퀘스트", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                // 수를 아직 모르면 빈 글자로 자리만 잡음 → 진행률이 오거나 칩을 바꿀 때 머리 줄 높이가 달라지지 않음
                if (chips) OneLineText(count.orEmpty(), style = countStyle, color = colors.primary)
            }
            if (chips) {
                Spacer(Modifier.height(8.dp))
                CourseChips(entries, shown, onSelect)
            } else {
                Spacer(Modifier.height(6.dp))
                // 제목 줄: (궁) 궁궐 순례 ........ 1/5
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CourseBadge(shown.badge)
                    Spacer(Modifier.width(8.dp))
                    OneLineText(shown.title, style = countStyle, modifier = Modifier.weight(1f))
                    if (count != null) OneLineText(count, style = countStyle, color = colors.primary)
                }
            }
            Spacer(Modifier.height(14.dp))
            // 도장 칸. 칸마다 같은 폭이라 장소 이름이 원 바로 아래 가운데에 옴. 이름은 늘 두 줄 자리 (STAMP_NAME_LINES)
            Row(Modifier.fillMaxWidth()) {
                if (course == null) {
                    // 아직 못 만든 관심사 코스: 옅은 빈 원만 (만든 코스와 같은 높이를 잡아 둠)
                    repeat(INTEREST_COURSE_SIZE) {
                        CourseStamp(name = "", state = StampState.UNKNOWN, onClick = null, modifier = Modifier.weight(1f))
                    }
                } else {
                    course.stops.forEachIndexed { index, stop ->
                        val item = progress?.items?.getOrNull(index)
                        CourseStamp(
                            name = stop.name,
                            state = stampState(item, isNext = item != null && item.stop == progress?.next),
                            // 찾은 장소만 눌림. dropUnlessResumed: 연타해도 지도 탭으로 한 번만 넘어감
                            onClick = item?.place?.let { place -> dropUnlessResumed { onPlaceClick(place.placeId) } },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            // 진행 한 줄: "1/5 · 다음: 창덕궁" / "5/5 · 완주했어요!" / "2/5 · 지금 있는 곳에서 멀어요" / 받는 중 / 실패 / 코스를 못 만든 까닭.
            // 한 줄로 자르지 않음: 좁은 화면이나 큰 글자 설정에서 안내가 "…"으로 잘리지 않고 다음 줄로 넘어가게
            Text(
                courseLine(shown, state, progress, locationKnown, far),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    progress?.complete == true -> colors.primary
                    progress != null -> colors.onSurface
                    course != null && state.failed -> colors.error
                    else -> colors.onSurfaceVariant
                },
            )
            // [새 코스 받기]를 눌렀는데 못 받은 까닭 (하던 코스는 그대로 보임)
            val notice = state.notice
            if (course != null && notice != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    courseNoticeText(notice, interestCourseKind(shown.category)?.placeWord.orEmpty(), renewing = true),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            when (courseAction(shown, state, far)) {
                CourseAction.GUIDE, CourseAction.WAIT -> {
                    val next = progress?.nextPlace
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = dropUnlessResumed { next?.let(onGuideNext) },
                        enabled = next != null && !state.loading, // 다시 받는 중에도 잠깐 막음 (받고 나면 다음 목적지가 바뀔 수 있음)
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = CircleShape,
                    ) {
                        Icon(PawIcon, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("다음 목적지 길잡이", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                CourseAction.RENEW -> {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onRenew(shown.code) },
                        enabled = !busy && !state.loading,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = CircleShape,
                    ) {
                        Text(courseRenewLabel(shown, state, far), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                CourseAction.RETRY -> {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onRetry(shown.code) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = CircleShape,
                    ) {
                        Text("다시 시도", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                CourseAction.NONE -> Unit
            }
        }
    }
}

/** 동그란 코스 배지: 진한 보라 원 안에 흰 글자 한 자 (의뢰서의 연작 퀘스트 띠와 같은 모양) */
@Composable
private fun CourseBadge(badge: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(COURSE_BADGE_SIZE).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
        Text(badge, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.onPrimary, maxLines = 1)
    }
}

/** 코스 칩 줄. 화면보다 길면(코스 넷, 큰 글자) 옆으로 밀어서 봄 */
@Composable
private fun CourseChips(entries: List<CourseEntry>, shown: CourseEntry, onSelect: (code: String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entries.forEach { entry -> CourseChip(entry, selected = entry.code == shown.code, onClick = { onSelect(entry.code) }) }
    }
}

/**
 * 코스 칩 하나: 카페 탐방 [관심사]. 고른 칩은 연보라 바탕 + 보라 테두리, 안 고른 칩은 옅은 테두리.
 * 관심사에서 온 코스에는 이름 뒤에 작은 "관심사" 표시 → 온보딩에서 고른 관심 카테고리로 만든 코스라는 것이 보임.
 * 칩에는 배지 원을 넣지 않음: 칩을 좁게 해서 좁은 화면(360dp)에서도 한 번에 여러 칩이 보이게 (넘치는 칩은 옆으로 밀어서 봄)
 */
@Composable
private fun CourseChip(entry: CourseEntry, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLowest)
            .border(1.dp, if (selected) colors.primary else colors.outlineVariant, CircleShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(start = 12.dp, end = if (entry.fromInterest) 8.dp else 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            entry.title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
        )
        if (entry.fromInterest) {
            Spacer(Modifier.width(4.dp))
            Text(
                "관심사",
                modifier = Modifier
                    .background(if (selected) colors.surfaceContainerLowest else colors.surfaceVariant, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 도장 칸 하나의 모양 */
internal enum class StampState {
    VISITED, // 가 본 곳: 보라로 채운 원 + 흰 체크
    NEXT, // 다음 목적지: 보라 테두리 빈 원
    OPEN, // 아직 안 가 본 곳: 옅은 테두리 빈 원
    MISSING, // 서버에서 못 찾은 곳: 회색 점선 원 + "준비 중"
    UNKNOWN, // 진행률을 아직 못 받음(받는 중, 실패)이거나 코스를 아직 못 만듦: 옅은 빈 원. 눌리지 않음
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
 * 도장 칸: 원 + 아래 장소 이름. 이름은 늘 STAMP_NAME_LINES줄 자리를 잡아서(짧은 이름도) 칸과 카드 높이가 이름 길이나 코스에 따라 달라지지 않음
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
        // 두 줄 자리 (궁 이름처럼 짧으면 첫 줄만 참). 넘치면 끝이 "…"
        Text(
            name,
            modifier = Modifier.padding(horizontal = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            color = when (state) {
                StampState.NEXT -> colors.primary
                StampState.MISSING, StampState.UNKNOWN -> colors.onSurfaceVariant
                else -> colors.onSurface
            },
            textAlign = TextAlign.Center,
            minLines = STAMP_NAME_LINES,
            maxLines = STAMP_NAME_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
