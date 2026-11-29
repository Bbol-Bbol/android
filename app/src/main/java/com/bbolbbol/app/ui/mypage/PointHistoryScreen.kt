package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PointHistoryItem
import com.bbolbbol.app.data.PointSummary
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.PillTabs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// 포인트 내역 화면. 마이페이지의 포인트 카드("포인트   1,300점 >")를 누르면 열림 (AppNavHost의 Route.PointHistory).
// 아래 탭 바는 보이지 않고, 왼쪽 위 화살표(MyPageCommon.kt의 BackTopBar)로 마이페이지에 돌아감.
//
// 위에서 아래로:
//   1. 요약 카드   누적 포인트(크게) + 오늘 받은 포인트 + 도착 인증 횟수      GET /users/me/points
//   2. 필터 탭     [전체] [퀘스트] [사진 보너스]                            (아래 목록 요청의 type 값)
//   3. 적립 목록   "장소 이름                 +15점"                         GET /users/me/point-histories
//                  "퀘스트 완료 · 2026.11.27 14:30"
//                  커서로 20개씩, 끝까지 내리면 자동으로 다음 페이지 (MyPageCommon.kt의 Paged, pagingFooter)

/**
 * 목록 필터. type은 서버에 보내는 값 (null이면 보내지 않음 = 전체).
 * 서버 PointType과 같은 이름: QUEST_COMPLETE(도착 인증 기본 점수), PHOTO_BONUS(인증 사진 보너스)
 */
enum class PointFilter(val label: String, val type: String?) {
    ALL("전체", null),
    QUEST("퀘스트", "QUEST_COMPLETE"),
    PHOTO("사진 보너스", "PHOTO_BONUS"),
}

data class PointHistoryUiState(
    // 요약 카드 (GET /users/me/points). 아직 못 받았으면 null이고 숫자 자리에 "-"
    val summary: PointSummary? = null,
    val summaryError: String? = null, // 요약 받기 실패. 목록도 실패했으면 화면에는 목록 쪽 문구 하나만 보임 (summaryErrorVisible)

    // 필터와 목록. 필터를 바꾸면 목록을 비우고 첫 페이지부터 다시 받음
    val filter: PointFilter = PointFilter.ALL,
    val histories: Paged<PointHistoryItem> = Paged(),
) {
    /**
     * 요약 카드 안에 에러 문구를 보여줄지.
     * 인터넷이 끊기면 요약과 목록이 같이 실패해서 같은 경고가 두 번 뜨므로,
     * 목록도 실패했으면 요약 쪽은 숨기고 화면 가운데 문구 하나만 보여줌.
     * 목록은 괜찮고 요약만 실패했을 때만 카드 안에 보임
     */
    val summaryErrorVisible: Boolean
        get() = summaryError != null && histories.error == null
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

    /** 요약 카드: 누적·오늘 포인트와 인증 횟수. 실패하면 필터를 바꿀 때나 화면을 다시 열 때 또 부름 */
    fun loadSummary() {
        _ui.update { it.copy(summaryError = null) }
        viewModelScope.launch {
            apiCall { Network.api.pointSummary() }
                .onSuccess { data -> _ui.update { it.copy(summary = data) } }
                .onFailure { e -> _ui.update { it.copy(summaryError = e.message) } }
        }
    }

    /** 필터 칩. 같은 칩을 다시 누르면 아무것도 안 함. 다르면 목록을 비우고 첫 페이지부터 */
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
            apiCall { Network.api.pointHistories(cursor = cur.nextCursor, type = state.filter.type) }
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
                    _ui.update { it.copy(histories = it.histories.copy(loading = false, error = e.message)) }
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
        // 위의 요약 카드·탭과 겹치지 않고 그 아래 빈 곳에 보임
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
        // 요약 카드, 칩, 목록을 한 LazyColumn에 넣어서 같이 스크롤되게 함 (내역이 길어질 수 있음)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SummaryCard(ui) }
            item { FilterChips(ui.filter, onSelect = vm::selectFilter) }
            items(list.items, key = { "h${it.historyId}" }) { HistoryRow(it) }
            // 목록 끝 (MyPageCommon.kt의 pagingFooter): 다음 페이지 자동 받기, 로딩 동그라미, 중간 페이지 실패 문구.
            // 빈 목록 문구와 첫 페이지 실패 문구는 위의 centerMessage가 화면 가운데에 띄움.
            pagingFooter(list, onLoadMore = vm::loadMore)
        }
    }
}

// ---------------- 1. 요약 카드 ----------------

/** 요약 카드의 "이름 | 값" 줄에서 이름 칸 폭. "오늘 받은 포인트"(가장 긴 이름)가 한 줄에 다 들어가는 폭 */
private val SUMMARY_LABEL_WIDTH = 140.dp

/** 맨 위 카드: "누적 포인트 1,300점" 크게, 그 아래 오늘 받은 포인트와 인증 횟수 */
@Composable
private fun SummaryCard(ui: PointHistoryUiState) {
    MyPageCard {
        // 제목 줄 없는 카드 여백 (MyPageCommon.kt). 아래 목록 한 줄 카드와 글자 시작선이 같음
        Column(Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "누적 포인트",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val summary = ui.summary
            Text(
                summary?.let { formatPoint(it.totalPoint) } ?: "-", // "1,300점" (MyPageCommon.kt)
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            // 요약만 실패했을 때 빨간 문구 한 줄 (MyPageCommon.kt의 ErrorLine, 버튼 없음).
            // 목록도 실패했으면 화면 가운데에 같은 문구가 이미 있으니 여기서는 숨기고 숫자 자리에 "-"만 둠
            if (ui.summaryErrorVisible) ErrorLine(ui.summaryError.orEmpty())
            // 이름 칸 기본 폭(LABEL_COLUMN_WIDTH, 96dp)은 "성별"·"나이대" 같은 짧은 이름 기준이라
            // "오늘 받은 포인트"가 들어가지 않고 ...으로 잘림. 이 카드에서만 이름 칸을 넓게 씀.
            // 두 줄 모두 같은 폭을 줘야 값의 시작선이 줄마다 맞음 (값은 숫자 몇 글자라 남는 폭으로 충분)
            InfoRow("오늘 받은 포인트", summary?.let { formatPointGain(it.todayPoint) } ?: "-", labelWidth = SUMMARY_LABEL_WIDTH)
            InfoRow("도착 인증", summary?.let { "%,d회".format(it.completionCount) } ?: "-", labelWidth = SUMMARY_LABEL_WIDTH)
        }
    }
}

// ---------------- 2. 필터 칩 ----------------

/**
 * [전체] [퀘스트] [사진 보너스] 중 하나만 고름.
 * 랭킹 화면의 [일간][주간][월간]과 같은 알약 모양 탭 (ui/theme/PillTabs.kt).
 * strong = false라서 글자 길이만큼만 차지하고, 고른 칸은 연보라로 칠해짐.
 * 같은 칸을 다시 눌렀을 때 무시하는 건 ViewModel의 selectFilter가 해 줌
 */
@Composable
private fun FilterChips(selected: PointFilter, onSelect: (PointFilter) -> Unit) {
    PillTabs(
        labels = PointFilter.entries.map { it.label },
        selected = selected.ordinal,
        strong = false,
    ) { index -> onSelect(PointFilter.entries[index]) }
}

// ---------------- 3. 적립 목록 ----------------

/**
 * 적립 한 줄:
 *   "장소 이름                 +15점"
 *   "퀘스트 완료 · 2026.11.27 14:30"
 * 사진 보너스는 같은 장소라도 따로 한 줄이 더 생김 (서버가 적립을 건마다 따로 기록함)
 */
@Composable
private fun HistoryRow(item: PointHistoryItem) {
    // MyPageCommon.kt의 MyPageCard: 마이페이지 다른 카드와 같은 모양 (흰 바탕, shapes.medium, 테두리 없음)
    MyPageCard {
        Column(Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), verticalArrangement = Arrangement.spacedBy(4.dp)) { // 위 요약 카드와 같은 여백
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.placeName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f), // 이름이 길면 ...으로 줄이고 점수는 남김
                )
                Text(
                    formatPointGain(item.point), // "+15점"
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                "${pointTypeLabel(item.type)} · ${formatDateTime(item.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 서버 적립 종류를 화면 문구로. 모르는 값이 오면 그대로 보여줌 (서버에 종류가 추가돼도 깨지지 않게) */
private fun pointTypeLabel(type: String): String = when (type) {
    "QUEST_COMPLETE" -> "퀘스트 완료"
    "PHOTO_BONUS" -> "사진 보너스"
    else -> type
}
