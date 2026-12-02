package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PointHistoryItem
import com.bbolbbol.app.data.PointSummary
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.categoryColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

// 포인트 내역 화면 ("통장 내역" 모양). 마이페이지 닉네임 아래 포인트 줄("1,300점 >")을 누르면 열림
// (AppNavHost의 Route.PointHistory). 아래 탭 바는 보이지 않고, 왼쪽 위 화살표(MyPageCommon.kt의 BackTopBar)로 돌아감.
//
// 화면 전체가 흰 카드 하나이고, 그 안에서 위에서 아래로:
//   1. 요약        누적 포인트
//                  1,300 점                    (숫자 크게, "점"은 작게)
//                  오늘 +350점 · 인증 6회       (보라색)                GET /users/me/points
//   2. 필터                               [전체 ⌄]  (누르면 전체 / 퀘스트 / 사진 보너스)  → 목록 요청의 type 값
//   3. 날짜별 목록  오늘 ............................ +350점   ← 그 날짜에 받은 합계
//                  [아이콘] 광장시장                   +50     ← 사진 보너스 한 건
//                           14:25 · 사진 보너스
//                  [아이콘] 광장시장                  +300     ← 도착 인증 한 건 (같은 방문이어도 따로 한 줄)
//                           14:20
//                  11월 28일 금 ..................... +150점
//                  ...                                         GET /users/me/point-histories
//                  커서로 20개씩, 끝까지 내리면 자동으로 다음 페이지 (MyPageCommon.kt의 Paged, pagingFooter)
//
// "적립 한 건 = 한 줄":
//   서버는 적립을 건마다 따로 줌 (도착 인증 QUEST_COMPLETE 한 건 + 사진 보너스 PHOTO_BONUS 한 건).
//   포인트 내역은 그 적립 건을 합치지 않고 그대로 한 줄씩 보여줌 (언제 몇 점이 들어왔는지 보는 화면).
//   한 방문에 받은 점수를 합쳐서 보는 건 활동 일지(ActivityLogScreen.kt, earnedPoint = 기본 + 보너스)의 몫.
//   서버 응답은 그대로 두고, 화면에 그리기 직전에 날짜로 묶음 (PointHistoryUiState.dayGroups)

/**
 * 목록 필터. type은 서버에 보내는 값 (null이면 보내지 않음 = 전체).
 * 서버 PointType과 같은 이름: QUEST_COMPLETE(도착 인증 기본 점수), PHOTO_BONUS(인증 사진 보너스)
 */
enum class PointFilter(val label: String, val type: String?) {
    ALL("전체", null),
    QUEST("퀘스트", "QUEST_COMPLETE"),
    PHOTO("사진 보너스", "PHOTO_BONUS"),
}

/**
 * 목록 한 줄 = 적립 한 건 (서버 PointHistoryItem 하나). 도착 인증과 사진 보너스는 따로 한 줄씩
 *   historyId     : 적립 ID. 목록 key로 씀 (같은 방문의 두 줄은 completionId가 같아서 key로 못 씀)
 *   completionId  : 이 적립이 붙은 도착 인증 ID (같은 방문이면 두 줄이 같은 값)
 *   placeId       : 장소 ID. 재방문인지 볼 때 씀
 *   point         : 이 적립 한 건의 점수 (도착 인증이면 기본 점수, 사진 보너스면 보너스 점수)
 *   createdAt     : 적립 시각 "2026-12-01T14:20:00" (사진 보너스는 사진을 올린 시각이라 도착 인증보다 늦음)
 *   isPhotoBonus  : true = 사진 보너스(PHOTO_BONUS), false = 도착 인증(QUEST_COMPLETE)
 *   isRevisit     : 재방문으로 보이는지 (서버가 알려 주지 않아서 화면에서 추정한 값. dayGroups 설명 참고).
 *                   도착 인증 줄에만 붙음
 */
data class PointVisit(
    val historyId: Long,
    val completionId: Long,
    val placeId: Long,
    val placeName: String,
    val category: String,
    val point: Int,
    val createdAt: String,
    val isPhotoBonus: Boolean,
    val isRevisit: Boolean = false,
)

/** 날짜 하나의 묶음. date = "2026-12-01" (서버 시각의 날짜 부분, 한국 시간) */
data class PointDay(val date: String, val visits: List<PointVisit>) {
    /** 날짜 오른쪽에 보이는 그날 합계 ("+350점"). 지금까지 받아 온 줄만 더함 */
    val total: Int get() = visits.sumOf { it.point }
}

data class PointHistoryUiState(
    // 요약 (GET /users/me/points). 아직 못 받았으면 null이고 숫자 자리에 "-"
    val summary: PointSummary? = null,
    val summaryError: String? = null, // 요약 받기 실패. 목록도 실패했으면 화면에는 목록 쪽 문구 하나만 보임 (summaryErrorVisible)

    // 필터와 목록. 필터를 바꾸면 목록을 비우고 첫 페이지부터 다시 받음
    val filter: PointFilter = PointFilter.ALL,
    val histories: Paged<PointHistoryItem> = Paged(),
) {
    /**
     * 요약 안에 에러 문구를 보여줄지.
     * 인터넷이 끊기면 요약과 목록이 같이 실패해서 같은 경고가 두 번 뜨므로,
     * 목록도 실패했으면 요약 쪽은 숨기고 화면 가운데 문구 하나만 보여줌.
     * 목록은 괜찮고 요약만 실패했을 때만 요약 아래에 보임
     */
    val summaryErrorVisible: Boolean
        get() = summaryError != null && histories.error == null

    /**
     * 받아 온 적립 목록을 날짜별로 묶은 것. 화면은 이것만 보고 그림.
     *  1) 적립 한 건 = 한 줄 (PointVisit). 도착 인증과 사진 보너스를 합치지 않음
     *  2) 재방문 추정: 포인트 내역 API(PointHistoryItem)에는 재방문인지 알려 주는 값이 없음
     *     (api-docs 기준. isFirstVisit은 도착 인증 응답에만 있음).
     *     그래서 받아 온 내역 안에서 "같은 장소(placeId)의 더 예전 도착 인증"이 있으면 재방문으로 봄.
     *     - 첫 방문 기록이 아직 안 받아 온 예전 페이지에 있으면, 그 페이지를 받기 전까지는 표시가 안 붙음
     *       (스크롤해서 더 받으면 다시 계산돼서 붙음). 반대로 첫 방문을 재방문으로 잘못 붙이는 일은 없음
     *     - 사진 보너스 줄은 방문 기록이 아니라서 따지지 않음
     *       (api-docs: 재방문은 사진 보너스가 0점이라, 보너스 줄은 항상 첫 방문 것)
     *  3) 적립 시각의 날짜로 묶고, 날짜·줄 모두 최신순으로 정렬.
     *     사진은 인증 후 1시간 안에만 올릴 수 있어서, 날짜가 갈리는 건 자정 근처뿐임.
     *     예: 11/30 23:30 도착 인증(+300) → 12/1 00:10 사진(+50) 이면
     *         +300 줄은 11월 30일 아래, +50 줄은 12월 1일 아래에 보임 (점수가 실제로 들어온 날 기준)
     * 페이지를 더 받으면 histories.items가 늘어나니 매번 다시 계산함 (한 페이지 20개라 가벼움)
     */
    val dayGroups: List<PointDay>
        get() = histories.items
            .map { h ->
                PointVisit(
                    historyId = h.historyId,
                    completionId = h.completionId,
                    placeId = h.placeId,
                    placeName = h.placeName,
                    category = h.category,
                    point = h.point,
                    createdAt = h.createdAt,
                    isPhotoBonus = h.type == "PHOTO_BONUS",
                )
            }
            // 재방문을 따지려고 먼저 오래된 순으로 ("2026-12-01T14:20:00" 모양이라 글자 순서 = 시간 순서).
            // 시각이 같으면 적립 ID 순 (먼저 쌓인 게 앞)
            .sortedWith(compareBy<PointVisit>({ it.createdAt }, { it.historyId }))
            .let { oldestFirst ->
                val seenPlaces = mutableSetOf<Long>() // 지금까지 도착 인증한 적 있는 장소들
                oldestFirst.map { visit ->
                    if (visit.isPhotoBonus) return@map visit // 사진 보너스 줄은 그대로
                    val revisit = !seenPlaces.add(visit.placeId) // add가 false = 이미 본 장소 = 재방문
                    visit.copy(isRevisit = revisit)
                }
            }
            .reversed() // 화면은 최신순
            .groupBy { it.createdAt.substringBefore('T') }
            .map { (date, visits) -> PointDay(date, visits) }
}

class PointHistoryViewModel : ViewModel() {
    private val _ui = MutableStateFlow(PointHistoryUiState())
    val ui = _ui.asStateFlow()

    // 필터를 빠르게 바꿨을 때 이전 필터의 응답이 늦게 와서 새 목록에 섞이지 않도록 취소하려고 들고 있음
    private var historyJob: Job? = null

    init {
        // 이 화면은 열 때마다 새로 만들어져서(뒤로 가면 사라짐) init에서 한 번만 불러오면 됨
        loadSummary()
        loadMore()
    }

    /** 요약: 누적·오늘 포인트와 인증 횟수. 실패하면 필터를 바꿀 때나 화면을 다시 열 때 또 부름 */
    fun loadSummary() {
        _ui.update { it.copy(summaryError = null) }
        viewModelScope.launch {
            apiCall { Network.api.pointSummary() }
                .onSuccess { data -> _ui.update { it.copy(summary = data) } }
                .onFailure { e -> _ui.update { it.copy(summaryError = e.message) } }
        }
    }

    /** 필터 메뉴. 같은 항목을 다시 고르면 아무것도 안 함. 다르면 목록을 비우고 첫 페이지부터 */
    fun selectFilter(filter: PointFilter) {
        if (filter == _ui.value.filter) return
        historyJob?.cancel() // 이전 필터로 받던 페이지는 버림
        _ui.update { it.copy(filter = filter, histories = Paged()) }
        loadMore()
        // [다시 시도] 버튼이 없어서, 요약이 실패해 있었으면 필터를 바꿀 때 같이 다시 받아 봄
        if (_ui.value.summaryError != null) loadSummary()
    }

    /**
     * 목록 다음 페이지. pagingFooter가 목록 끝이 보일 때 부름.
     * 이미 받는 중이거나 끝까지 받았으면 아무것도 안 함
     */
    fun loadMore() {
        val state = _ui.value
        val cur = state.histories
        if (cur.loading || (cur.loaded && !cur.hasNext)) return
        _ui.update { it.copy(histories = it.histories.copy(loading = true, error = null)) }
        historyJob = viewModelScope.launch {
            apiCall {
                Network.api.pointHistories(
                    cursor = cur.nextCursor,
                    type = state.filter.type
                )
            }
                .onSuccess { page ->
                    _ui.update {
                        it.copy(
                            histories = it.histories.copy(
                                items = it.histories.items + page.histories, // 앞 페이지 뒤에 이어 붙임
                                nextCursor = page.nextCursor, // 다음 요청의 cursor
                                hasNext = page.hasNext, // false면 끝
                                loaded = true,
                                loading = false,
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(
                            histories = it.histories.copy(
                                loading = false,
                                error = e.message
                            )
                        )
                    }
                }
        }
    }
}

/**
 * 포인트 내역 화면.
 * onBack: 왼쪽 위 화살표. AppNavHost가 마이페이지로 돌려보냄
 */
@Composable
fun PointHistoryScreen(onBack: () -> Unit, vm: PointHistoryViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    val list = ui.histories
    SubPageLayout(
        title = "포인트 내역",
        onBack = onBack,
        // 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에 (MyPageCommon.kt의 SubPageLayout).
        // 흰 카드 위에 겹쳐서 그려짐
        centerMessage = when {
            // 첫 페이지부터 실패 (인터넷 끊김 등). 필터를 바꾸거나 화면을 다시 열면 새로 받음
            list.firstPageError != null -> CenterMessage.Error(list.firstPageError.orEmpty())
            // 받아 봤는데 한 줄도 없음. 필터마다 문구가 다름
            list.isEmptyLoaded -> CenterMessage.Empty(
                if (ui.filter == PointFilter.ALL) "아직 받은 포인트가 없어요.\n지도에서 가까운 장소를 인증해 보세요!"
                else "${ui.filter.label} 내역이 없어요.",
            )

            else -> null
        },
    ) {
        // ★ 화면 전체를 흰 카드 하나로
        // 카드(Surface) 안에 LazyColumn을 넣어서, 목록이 길어지면 카드 안에서 스크롤됨.
        // 카드 모양·색은 MyPageCard와 같음 (테마 shapes.medium, surfaceContainerLowest 흰색)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), // 다른 하위 화면과 같은 바깥 여백
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = CARD_H_PADDING,
                    vertical = 24.dp
                ), // 카드 안쪽 여백
            ) {
                item { SummarySection(ui) }
                item { FilterMenu(ui.filter, onSelect = vm::selectFilter) }
                ui.dayGroups.forEach { day ->
                    // 날짜 줄: "오늘 ............ +350점"
                    item(key = "d${day.date}") { DayHeader(day) }
                    // 그날의 방문들
                    items(day.visits, key = { "h${it.historyId}" }) { // key = 적립 ID (같은 방문 두 줄도 서로 다름)
                        // 한 줄 모양은 이 파일 아래쪽의 VisitRow (활동 일지·하루 바텀시트는 MyPageDaySheet.kt의 DayActivityRow로 모양이 다름)
                        VisitRow(category = it.category, placeName = it.placeName, detail = visitDetail(it), point = it.point)
                    }
                }
                // 목록 끝 (MyPageCommon.kt의 pagingFooter): 다음 페이지 자동 받기, 로딩 동그라미, 중간 페이지 실패 문구.
                // 빈 목록 문구와 첫 페이지 실패 문구는 위의 centerMessage가 화면 가운데에 띄움.
                pagingFooter(list, onLoadMore = vm::loadMore)
            }
        }
    }
}

// ---------------- 1. 요약 ----------------

/**
 *   누적 포인트                 ← 작고 흐리게
 *   1,300 점                    ← 숫자는 아주 크게(굵게), "점"은 작게. 바닥선(baseline)을 맞춤
 *   오늘 +350점 · 인증 6회       ← 보라색(primary)
 */
@Composable
private fun SummarySection(ui: PointHistoryUiState) {
    val summary = ui.summary
    Column {
        Text(
            "누적 포인트",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row {
            Text(
                summary?.let { "%,d".format(it.totalPoint) }
                    ?: "-", // 1300 → "1,300" (단위 "점"은 작게 옆에 따로)
                style = MaterialTheme.typography.displaySmall, // 36sp. 화면에서 가장 큰 글자
                fontWeight = FontWeight.Bold,
                modifier = Modifier.alignByBaseline(), // 옆의 작은 "점"과 글자 바닥선을 맞춤
            )
            if (summary != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "점",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        // 오늘 받은 포인트 · 도착 인증 횟수 (GET /users/me/points 의 todayPoint, completionCount)
        Text(
            summary?.let { "오늘 ${formatPointGain(it.todayPoint)} · 인증 %,d회".format(it.completionCount) }
                ?: "-",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        // 요약만 실패했을 때 빨간 문구 한 줄 (MyPageCommon.kt의 ErrorLine, 버튼 없음).
        // 목록도 실패했으면 화면 가운데에 같은 문구가 이미 있으니 여기서는 숨김
        if (ui.summaryErrorVisible) {
            Spacer(Modifier.height(4.dp))
            ErrorLine(ui.summaryError.orEmpty())
        }
    }
}

// ---------------- 2. 필터 메뉴 ----------------

/**
 *                                   [전체 ⌄]
 * 오른쪽 끝의 작은 글자 버튼. 누르면 아래로 메뉴가 열림: 전체 / 퀘스트 / 사진 보너스.
 * 같은 항목을 다시 골랐을 때 무시하는 건 ViewModel의 selectFilter가 해 줌
 */
@Composable
private fun FilterMenu(selected: PointFilter, onSelect: (PointFilter) -> Unit) {
    // 메뉴가 열려 있는지. 화면 안에서만 쓰는 값이라 ViewModel이 아니라 여기서 기억함
    var expanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 4.dp),
        contentAlignment = Alignment.CenterEnd, // 오른쪽 끝
    ) {
        // DropdownMenu는 이 Box(버튼과 같은 자리) 기준으로 열림
        Box {
            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable { expanded = true }
                    .padding(horizontal = 8.dp, vertical = 6.dp), // 손가락으로 누르기 쉽게 여백까지 눌리는 영역
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(selected.label, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "필터 고르기",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                PointFilter.entries.forEach { filter ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                filter.label,
                                // 지금 고른 항목은 굵게 + 보라색
                                fontWeight = if (filter == selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (filter == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(filter)
                        },
                    )
                }
            }
        }
    }
}

// ---------------- 3. 날짜별 목록 ----------------

/**
 *   오늘 ................................ +350점
 *   11월 28일 금 ......................... +150점
 * 왼쪽 = 날짜(오늘 / 어제 / "11월 28일 금"), 오른쪽 = 그날 받은 합계. 둘 다 흐린 글자
 */
@Composable
private fun DayHeader(day: PointDay) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 8.dp), // 위쪽을 넓게 띄워서 날짜끼리 구분됨
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            dayLabel(day.date),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            formatPointGain(day.total), // "+350점" (MyPageCommon.kt)
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 왼쪽 카테고리 아이콘(발바닥) 네모 크기 */
private val VISIT_ICON_BOX = 48.dp

/**
 *   [아이콘]  광장시장                     +300
 *            14:20 · 재방문
 *
 * 포인트 내역의 적립 한 줄. (활동 일지·하루 바텀시트는 MyPageDaySheet.kt의 DayActivityRow로 일부러 모양이 다름)
 * category : 카테고리 코드. 아이콘 색(ui/theme/Color.kt의 categoryColor, 지도 마커와 같은 색)
 * placeName: 장소 이름 (titleLarge). 길면 ...으로 줄고 오른쪽 점수는 항상 보임
 * detail   : 아래 줄 흐린 글자 (bodySmall). visitDetail()이 만듦
 * point    : 이 적립 한 건의 점수. 오른쪽 끝에 "+300"(단위 "점" 없이), 20sp 굵은 보라색
 *
 * ※ 점수에 Bold를 주는데, 제목 글꼴 Jua는 굵기가 하나뿐이라 기기가 억지로 굵게 그림 (폰트 점검에서 나온 문제. 원래 코드 그대로 둠)
 */
@Composable
private fun VisitRow(category: String, placeName: String, detail: String, point: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp), // 줄 위아래 여백. 줄끼리는 따로 간격을 두지 않음
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryPawBox(category)
        Spacer(Modifier.width(14.dp))

        // 장소 이름 + 아래 줄. weight(1f)라 이름이 길면 ...으로 줄고 오른쪽 점수는 항상 보임
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OneLineText(placeName, style = MaterialTheme.typography.titleLarge)
            OneLineText(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            "+%,d".format(point), // "+300"
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * 카테고리 색을 연하게 깐 48dp 둥근 네모 + 같은 색 24dp 발바닥 (ui/theme/Paw.kt의 PawIcon, 지도 화면 버튼과 같은 그림).
 * category: 카테고리 코드 (categoryColor로 색을 고름)
 */
@Composable
private fun CategoryPawBox(category: String) {
    val color = categoryColor(category)
    Box(
        Modifier
            .size(VISIT_ICON_BOX)
            .clip(MaterialTheme.shapes.medium)
            .background(color.copy(alpha = 0.18f)), // 카테고리 색을 연하게 깔기
        contentAlignment = Alignment.Center,
    ) {
        Icon(PawIcon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp)) // 뽈뽈 발바닥
    }
}

/** 적립 줄의 아래 글자: 도착 인증 "14:20" / "14:20 · 재방문", 사진 보너스 "14:25 · 사진 보너스" */
private fun visitDetail(visit: PointVisit): String {
    val time = visit.createdAt.substringAfter('T', "").take(5) // "2026-12-01T14:20:00" → "14:20"
    val extra = when {
        visit.isPhotoBonus -> "사진 보너스" // 사진을 올려서 받은 보너스 한 건
        visit.isRevisit -> "재방문" // 같은 장소의 예전 도착 인증이 있음
        else -> null // 첫 방문 도착 인증
    }
    return listOfNotNull(time.ifEmpty { null }, extra).joinToString(" · ")
}

/**
 * 날짜 "2026-11-28" → 화면 글자.
 *   오늘 → "오늘", 어제 → "어제", 올해 → "11월 28일 금", 다른 해 → "2025년 11월 28일 금"
 * 오늘 날짜는 한국 시간 기준 (서버 시각도 한국 시간). 모양이 이상한 값이 오면 그대로 보여줌
 * internal: 활동 일지(ActivityLogScreen.kt)의 날짜 카드 제목도 같은 글자로 보여주려고 private 대신 internal
 */
internal fun dayLabel(date: String): String {
    val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
    val today = LocalDate.now(ZoneId.of("Asia/Seoul"))
    if (d == today) return "오늘"
    if (d == today.minusDays(1)) return "어제"
    val week = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN) // "금"
    val md = "${d.monthValue}월 ${d.dayOfMonth}일 $week"
    return if (d.year == today.year) md else "${d.year}년 $md"
}
