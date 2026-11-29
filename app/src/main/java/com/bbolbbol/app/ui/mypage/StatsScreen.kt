package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.StatsResponse
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.PillTabs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ======================================================================
// 통계 화면 (마이페이지 "통계" 카드의 [전체 보기 >] → 이 화면)
//
// 화면 하나 = UiState + ViewModel + Screen (LoginScreen.kt와 같은 모양)
//   StatsPeriod   : 주간 / 월간 / 연간 기간 선택
//   StatsUiState  : 화면 상태
//   StatsViewModel: GET /users/me/stats?period=..., GET /place-categories 호출
//   StatsScreen   : 화면 (AppNavHost의 composable<Route.Stats>에서 부름)
// ======================================================================

/**
 * 통계 기간. 서버에는 이름(WEEK, MONTH, YEAR)을 그대로 보냄.
 * WEEK는 월~일, MONTH는 1일~말일, YEAR는 1월~12월 (모두 한국 시간)
 */
enum class StatsPeriod(
    val label: String, // 버튼 이름
    val word: String, // "이번 주에는 아직 활동이 없어요"처럼 문장에 들어갈 말
    val previousWord: String, // 앞 기간 이름 ("지난주보다 +3회")
    val previousWith: String, // 앞 기간 + 와/과 (받침에 따라 달라서 따로 적음)
) {
    WEEK("주간", "이번 주", "지난주", "지난주와"),
    MONTH("월간", "이번 달", "지난달", "지난달과"),
    YEAR("연간", "올해", "작년", "작년과"),
}

data class StatsUiState(
    val statsPeriod: StatsPeriod = StatsPeriod.MONTH, // 마이페이지 카드("이번 달 n회 방문")와 이어지게 월간부터
    val stats: StatsResponse? = null, // 마지막으로 받은 통계. 기간을 바꾸면 새로 받을 때까지 로딩 표시
    val statsLoading: Boolean = false,
    val statsError: String? = null,
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories)
) {
    /** 카테고리 코드를 화면용 이름으로. 이름 목록을 아직 못 받았으면 코드 그대로 */
    fun categoryName(code: String) = categoryNames[code] ?: code
}

class StatsViewModel : ViewModel() {
    private val _ui = MutableStateFlow(StatsUiState())
    val ui = _ui.asStateFlow()

    // 기간을 빠르게 바꿨을 때 이전 기간 결과가 늦게 와서 덮어쓰지 않도록 취소하려고 들고 있음
    private var statsJob: Job? = null

    init {
        // 이 화면은 열 때마다 새로 만들어져서(뒤로 가면 사라짐) init에서 한 번만 불러오면 됨
        loadCategories()
        loadStats()
    }

    /** 카테고리 이름. 실패해도 코드로 대신 보여주면 돼서 에러로 치지 않음 */
    private fun loadCategories() {
        viewModelScope.launch {
            fetchCategoryNames().onSuccess { names -> _ui.update { it.copy(categoryNames = names) } } // MyPageCommon.kt
        }
    }

    fun selectStatsPeriod(period: StatsPeriod) {
        if (period == _ui.value.statsPeriod && _ui.value.stats != null) return
        _ui.update { it.copy(statsPeriod = period) }
        loadStats()
    }

    /** 지금 고른 기간(오늘이 들어 있는 주/달/해)의 통계 */
    fun loadStats() {
        statsJob?.cancel()
        val period = _ui.value.statsPeriod
        _ui.update { it.copy(statsLoading = true, statsError = null) }
        statsJob = viewModelScope.launch {
            apiCall { Network.api.stats(period.name) }
                .onSuccess { data -> _ui.update { it.copy(stats = data, statsLoading = false) } }
                .onFailure { e -> _ui.update { it.copy(statsLoading = false, statsError = e.message) } }
        }
    }
}

/**
 * 통계 화면.
 * onBack: 왼쪽 위 화살표. AppNavHost가 마이페이지로 돌려보냄
 */
@Composable
fun StatsScreen(onBack: () -> Unit, vm: StatsViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    val error = ui.statsError
    val stats = ui.stats
    // 지금 고른 기간의 결과를 받았는데 활동이 하나도 없음 (인증 0회, 포인트 0)
    val noActivity = error == null && stats != null && stats.period == ui.statsPeriod.name &&
            stats.completionCount == 0 && stats.totalPoint == 0L

    SubPageLayout(
        title = "통계",
        onBack = onBack,
        // 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에 (MyPageCommon.kt의 SubPageLayout).
        // 기간 탭은 그대로 위에 있어서, 문구가 떠 있어도 다른 기간을 고를 수 있음
        centerMessage = when {
            // 실패: 기간 탭을 다시 누르거나 화면을 다시 열면 새로 받음
            error != null -> CenterMessage.Error(error)
            noActivity -> CenterMessage.Empty("${ui.statsPeriod.word}에는 아직 활동이 없어요.\n지도에서 가까운 장소를 인증해 보세요!")
            else -> null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 기간 탭은 스크롤 밖에 둬서 항상 위에 보임
            StatsPeriodTabs(ui, vm)

            // 에러나 "활동 없음"일 때는 내용을 비워 두고 가운데 문구만 보이게 함 (0만 가득한 그래프 대신)
            if (error == null && !noActivity) {
                // 내용이 한 화면보다 길 수 있어서 스크롤되게
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                ) {
                    StatsSection(ui)
                }
            }
        }
    }
}

// ---------------- 통계 내용 ----------------

/** 주간/월간/연간 고르는 알약 탭 */
@Composable
private fun StatsPeriodTabs(ui: StatsUiState, vm: StatsViewModel) {
    // 기간 탭. 랭킹 화면의 [일간][주간][월간]과 같은 알약 모양 (ui/theme/PillTabs.kt)
    // strong = false라서 글자 길이만큼만 차지하고, 고른 칸은 연보라로 칠해짐
    PillTabs(
        labels = StatsPeriod.entries.map { it.label },
        selected = ui.statsPeriod.ordinal,
        strong = false,
    ) { index -> vm.selectStatsPeriod(StatsPeriod.entries[index]) }
}

/** 통계 내용. 에러는 StatsScreen에서 따로 처리하고, 여기서는 로딩 중이거나 받은 내용만 그림 */
@Composable
private fun StatsSection(ui: StatsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val stats = ui.stats
        when {
            // 아직 없거나, 다른 기간을 고르고 새 결과를 기다리는 중
            stats == null || stats.period != ui.statsPeriod.name -> CenteredProgress()
            else -> StatsContent(stats, ui)
        }
    }
}

/** 숫자 3개(인증 횟수, 포인트, 장소 수) + 기간별 막대 + 카테고리별 막대 */
@Composable
private fun StatsContent(stats: StatsResponse, ui: StatsUiState) {
    val period = StatsPeriod.entries.firstOrNull { it.name == stats.period } ?: ui.statsPeriod
    Text(
        "${period.word} (${formatDate(stats.startDate)} ~ ${formatDate(stats.endDate)})",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    // previous = 바로 앞 기간(지난주, 지난달, 작년). 그것과 비교한 차이를 작게 보여줌
    Row(Modifier.fillMaxWidth()) {
        StatCell(
            "도착 인증", "${stats.completionCount}회",
            diffText(stats.completionCount.toLong() - stats.previous.completionCount, "회", period),
            Modifier.weight(1f),
        )
        StatCell(
            "받은 포인트", formatPoint(stats.totalPoint), // "1,300점" (MyPageCommon.kt)
            diffText(stats.totalPoint - stats.previous.totalPoint, "점", period),
            Modifier.weight(1f),
        )
        StatCell("방문한 장소", "${stats.placeCount}곳", null, Modifier.weight(1f))
    }

    // 날(또는 달)마다 인증 횟수. 서버가 활동 없는 날도 0으로 채워서 줌
    // MyPageCommon.kt의 MyPageCard: 마이페이지 다른 카드와 같은 모양 (흰 바탕, shapes.medium, 테두리 없음)
    MyPageCard {
        Column(Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), verticalArrangement = Arrangement.spacedBy(8.dp)) { // 제목 줄 없는 카드 여백 (MyPageCommon.kt)
            Text("인증 횟수", style = MaterialTheme.typography.titleSmall)
            TimelineBars(stats, period)
        }
    }

    // 카테고리별 횟수·포인트. 서버가 횟수 많은 순으로 줌
    // MyPageCommon.kt의 MyPageCard: 마이페이지 다른 카드와 같은 모양 (흰 바탕, shapes.medium, 테두리 없음)
    MyPageCard {
        Column(Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), verticalArrangement = Arrangement.spacedBy(8.dp)) { // 제목 줄 없는 카드 여백 (MyPageCommon.kt)
            Text("카테고리별", style = MaterialTheme.typography.titleSmall)
            if (stats.categories.isEmpty()) {
                Text("${period.word}에는 아직 활동이 없어요.", style = MaterialTheme.typography.bodyMedium)
            }
            // 가장 많은 카테고리를 꽉 찬 막대로 놓고 나머지는 비율로
            val maxCount = stats.categories.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
            stats.categories.forEach { c ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(ui.categoryName(c.category), style = MaterialTheme.typography.bodyMedium)
                        Text("${c.count}회 · ${formatPoint(c.point)}", style = MaterialTheme.typography.bodySmall)
                    }
                    // 사진 보너스만 받은 카테고리는 count가 0일 수 있어서(api-docs) 아주 짧은 막대라도 보이게
                    Box(
                        Modifier
                            .fillMaxWidth((c.count.toFloat() / maxCount).coerceAtLeast(0.02f))
                            .height(6.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, diff: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
        diff?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/**
 * 앞 기간과 비교한 문구. 예: "지난주보다 +3회", "지난달보다 -120점", "작년과 같아요"
 * unit은 숫자 바로 뒤에 붙음. 포인트는 formatPoint(MyPageCommon.kt)와 같게 띄어쓰기 없이 "점"을 넘김
 */
private fun diffText(diff: Long, unit: String, period: StatsPeriod): String = when {
    diff > 0 -> "${period.previousWord}보다 +%,d$unit".format(diff)
    diff < 0 -> "${period.previousWord}보다 -%,d$unit".format(-diff)
    else -> "${period.previousWith} 같아요"
}

private val WEEKDAYS = listOf("월", "화", "수", "목", "금", "토", "일")

/**
 * 기간별 막대 그래프. 가장 많은 날을 꽉 찬 높이로 놓고 나머지는 비율로.
 * 아래 이름: 주간은 요일(서버가 월요일부터 7개를 줌), 연간은 월(1~12),
 * 월간은 막대가 28~31개라 좁아서 처음과 끝 날짜만 보여줌
 */
@Composable
private fun TimelineBars(stats: StatsResponse, period: StatsPeriod) {
    val maxCount = stats.timeline.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    val gap = if (period == StatsPeriod.MONTH) 2.dp else 6.dp
    Row(
        Modifier
            .fillMaxWidth()
            .height(100.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.Bottom,
    ) {
        stats.timeline.forEach { bar ->
            Box(
                Modifier
                    .weight(1f)
                    // 0회인 날도 바닥에 얇은 선이 보이게 최소 3%
                    .fillMaxHeight((bar.count.toFloat() / maxCount).coerceAtLeast(0.03f))
                    .background(
                        if (bar.count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                    ),
            )
        }
    }
    if (period == StatsPeriod.MONTH) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AxisLabel(formatDate(stats.startDate))
            AxisLabel(formatDate(stats.endDate))
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            stats.timeline.forEachIndexed { i, bar ->
                val label = if (period == StatsPeriod.WEEK) {
                    WEEKDAYS.getOrElse(i) { "" }
                } else {
                    bar.label.substringAfterLast('-').trimStart('0') // YEAR의 label은 2026-03 → "3"
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AxisLabel(label) }
            }
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

/** "2026-11-25" → "11.25" */
private fun formatDate(s: String): String = s.split('-').let { if (it.size == 3) "${it[1]}.${it[2]}" else s }
