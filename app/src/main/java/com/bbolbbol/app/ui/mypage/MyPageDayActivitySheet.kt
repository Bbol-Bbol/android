package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.ui.theme.PlaceIcon
import java.time.LocalDate

// =====================================================================================
// 마이페이지 "하루 바텀시트"
//
// 바텀시트 = 화면 아래에서 위로 올라오는 판 (지도 화면 MapScreen.kt의 장소 시트와 같은 ModalBottomSheet).
// 달력의 발바닥 도장(날짜)을 누르면 올라와서 그날 다녀온 곳을 보여줌.
// - 부르는 곳: MyPageScreen.kt의 MyPageScreen → ModalBottomSheet { DayActivitySheet(...) }
//   (시트를 띄우고 닫는 부분과 그날 기록을 받는 ViewModel.openDay는 MyPageScreen.kt에 있음)
// - 쓰는 값: MyPageUiState.dayActivities / dayLoading / dayError
//            (GET /users/me/completions?from=그날&to=그날)
// - "전체 보기 >" → 활동 일지 (onSeeAll)
// - 사진 썸네일은 ActivityLogScreen.kt의 RemotePhoto를 같이 씀
// =====================================================================================

// ---------------- 3-1) 하루 바텀시트 ----------------

/** 바텀시트 한 줄의 사진(또는 발바닥 아이콘) 칸 크기. 활동 일지도 이 값을 같이 씀 */
private val DAY_PHOTO_SIZE = 64.dp

/** 사진을 줄여 읽는 긴 변 px. 활동 일지도 이 값을 같이 씀 */
private const val DAY_PHOTO_DECODE_PX = 384

/** 기록이 많을 때 바텀시트가 화면을 다 덮지 않게 목록 최대 높이 (넘치면 안에서 스크롤) */
private val DAY_LIST_MAX_HEIGHT = 420.dp

/**
 *   5일에는 3곳을 다녀왔어요!        전체 보기 >     ← 날짜와 개수만 보라색. 오른쪽 끝 작은 글자 링크 → 활동 일지
 *   [사진]  광장시장
 *           14:20  (+350점)
 *   [사진]  ...
 *
 * 지도 화면 장소 시트(MapScreen.kt의 PlaceSheet)와 같은 안쪽 여백(좌우 24dp, 아래 16dp)
 * internal: MyPageScreen.kt에서 불러 써야 해서 private 대신 internal
 */
@Composable
internal fun DayActivitySheet(day: LocalDate, ui: MyPageUiState, onSeeAll: () -> Unit) {
    Column(Modifier
        .fillMaxWidth()
        .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val accent = SpanStyle(color = MaterialTheme.colorScheme.primary)
            // 제목: weight(1f)라 남는 폭을 쓰고, 오른쪽 "전체 보기 >"는 항상 끝에 붙어 있음
            Text(
                buildAnnotatedString {
                    withStyle(accent) { append("${day.dayOfMonth}일") }
                    append("에는 ")
                    if (ui.dayLoading) {
                        append("어디를 다녀왔을까요?") // 받는 중에는 개수 대신
                    } else {
                        withStyle(accent) { append("${ui.dayActivities.size}곳") }
                        append("을 다녀왔어요!")
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
            // 작은 글자 링크 (큰 버튼 없음). 카드 제목 줄(CardHeader)의 "전체 보기 >"와 같은 모양·누르는 영역
            Row(
                modifier = Modifier
                    .expandTouchArea(TOUCH_EXTRA_H, TOUCH_EXTRA_V)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = TOUCH_EXTRA_H, vertical = TOUCH_EXTRA_V),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OneLineText(
                    "전체 보기",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Chevron(tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))

        val error = ui.dayError
        when {
            ui.dayLoading -> CenteredProgress()
            error != null -> ErrorLine(error)
            // 달력엔 도장이 있는데 기록이 비어 있는 경우 (예: 자정 직전 인증 후 사진 보너스만 다음 날 적립)
            ui.dayActivities.isEmpty() -> EmptyText("이날 방문 기록이 없어요", Modifier.fillMaxWidth())
            else -> Column(
                modifier = Modifier
                    .heightIn(max = DAY_LIST_MAX_HEIGHT)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ui.dayActivities.forEach { DayActivityRow(it) }
            }
        }
    }
}

/**
 * 바텀시트 한 줄: [사진 또는 발바닥] 장소 이름 / 시간 + 받은 점수.
 * - 사진이 있으면 RemotePhoto(ActivityLogScreen.kt)로 받아서 정사각형으로 잘라 보여줌
 * - 사진이 없으면 포인트 내역처럼
 *   카테고리 색을 연하게 깐 둥근 네모 + 같은 색 발바닥 (ui/theme/Color.kt의 categoryColor)
 *
 * 활동 일지(ActivityLogScreen.kt)도 이 줄을 같이 씀 → internal.
 * 포인트 내역(PointHistoryScreen.kt의 VisitRow, 큰 점수 글자)과 모양을 일부러 다르게 둬서 두 화면을 구분함.
 *   modifier    : 줄 바깥 여백. 활동 일지는 LazyColumn이라 위아래 6dp씩 줘서 바텀시트(12dp 간격)와 맞춤
 *   subText     : 이름 아래 글자. null이면 방문 시각만 ("14:20") → 바텀시트.
 *                 활동 일지는 "14:20 · 카페 · 재방문"을 넘김
 *   onPhotoClick: 있으면 사진을 눌렀을 때 사진 주소를 넘겨줌 (활동 일지의 사진 크게 보기). null이면 못 누름
 *   onShare     : 있으면 오른쪽 끝에 공유 버튼을 그림 (활동 일지의 카드로 공유, ui/share/ShareCard.kt). null이면 안 그림
 */
@Composable
internal fun DayActivityRow(
    c: CompletionLogItem,
    modifier: Modifier = Modifier,
    subText: String? = null,
    onPhotoClick: ((String) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val photoModifier = Modifier
            .size(DAY_PHOTO_SIZE)
            .clip(MaterialTheme.shapes.medium) // 장소 아이콘(PlaceIcon)과 같은 모서리 (20dp)
        val url = c.photoUrl
        if (url != null) {
            RemotePhoto(
                url = url,
                contentScale = ContentScale.Crop, // 정사각형 칸을 꽉 채우고 넘치는 부분은 자름
                maxSide = DAY_PHOTO_DECODE_PX,
                // 누를 수 있을 때만 clickable을 붙임 (clip 다음이라 눌림 물결도 둥근 모서리 안에서만 보임)
                modifier = photoModifier
                    .then(if (onPhotoClick != null) Modifier.clickable { onPhotoClick(url) } else Modifier)
                    .background(MaterialTheme.colorScheme.surfaceVariant), // 받는 중/실패일 때 보이는 칸
            )
        } else {
            // 사진이 없으면 장소 아이콘 (theme/Paw.kt의 PlaceIcon). 홈·지도 퀘스트 줄, 포인트 내역과 같은 모양
            PlaceIcon(c.category, DAY_PHOTO_SIZE)
        }
        Spacer(Modifier.width(14.dp))

        // 장소 이름 + 시간 줄. weight(1f)라 이름이 길면 ...으로 줄어듦
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OneLineText(
                c.placeName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OneLineText(
                    // subText가 없으면 방문 시각만: "2026-11-05T14:20:00" → "14:20"
                    subText ?: c.completedAt.substringAfter('T', "").take(5),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                // 참고 이미지 2의 작은 알약 자리에 받은 점수 (사진 보너스 포함 합계)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    OneLineText(
                        formatPointGain(c.earnedPoint), // "+350점" (MyPageCommon.kt)
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (onShare != null) {
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "카드로 공유", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
