package com.bbolbbol.app.ui.ranking

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceRank
import com.bbolbbol.app.data.UserRank
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 랭킹 기간. 서버에는 이름(DAY, WEEK, MONTH)을 그대로 보냄 */
enum class Period(val label: String, val word: String) {
    DAY("일간", "오늘"),
    WEEK("주간", "이번 주"),
    MONTH("월간", "이번 달"),
}

data class RankingUiState(
    val showPlaces: Boolean = false, // false = 유저 랭킹, true = 인기 장소 랭킹
    val period: Period = Period.WEEK,
    val users: List<UserRank> = emptyList(),
    val me: UserRank? = null, // 내 순위. 기간 동안 받은 포인트가 없으면 null
    val places: List<PlaceRank> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class RankingViewModel : ViewModel() {
    private val _ui = MutableStateFlow(RankingUiState())
    val ui = _ui.asStateFlow()
    private var loadJob: Job? = null

    /** 유저/인기 장소나 기간을 바꾸고 다시 불러옴 */
    fun show(showPlaces: Boolean, period: Period) {
        _ui.update { it.copy(showPlaces = showPlaces, period = period) }
        load()
    }

    /** 지금 고른 종류와 기간의 랭킹을 불러옴. 랭킹 탭에 들어올 때마다 부름 (방금 인증한 점수가 반영되게) */
    fun load() {
        loadJob?.cancel() // 먼저 보낸 요청이 늦게 도착해서 새 결과를 덮어쓰지 않게
        val (showPlaces, period) = _ui.value.let { it.showPlaces to it.period }
        _ui.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            if (showPlaces) {
                apiCall { Network.api.placeRanking(period.name) }
                    .onSuccess { data -> _ui.update { it.copy(places = data.rankings) } }
                    .onFailure { e -> _ui.update { it.copy(places = emptyList(), error = e.message) } }
            } else {
                apiCall { Network.api.userRanking(period.name) }
                    .onSuccess { data -> _ui.update { it.copy(users = data.rankings, me = data.me) } }
                    .onFailure { e -> _ui.update { it.copy(users = emptyList(), me = null, error = e.message) } }
            }
            _ui.update { it.copy(loading = false) }
        }
    }
}

// TODO(강성준): 연속 참여 랭킹(선택)
/** onPlaceClick = 인기 장소를 눌렀을 때. 지도 탭으로 가서 그 장소를 엶 (AppNavHost) */
@Composable
fun RankingScreen(onPlaceClick: (placeId: Long) -> Unit = {}, vm: RankingViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }

    Column(Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            listOf("유저", "인기 장소").forEachIndexed { index, label ->
                SegmentedButton(
                    selected = ui.showPlaces == (index == 1),
                    onClick = { vm.show(index == 1, ui.period) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                ) { Text(label) }
            }
        }
        TabRow(selectedTabIndex = ui.period.ordinal) {
            Period.entries.forEach { period ->
                Tab(
                    selected = ui.period == period,
                    onClick = { vm.show(ui.showPlaces, period) },
                    text = { Text(period.label) },
                )
            }
        }

        val empty = if (ui.showPlaces) ui.places.isEmpty() else ui.users.isEmpty()
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                ui.error != null -> Text(ui.error!!, color = MaterialTheme.colorScheme.error)
                empty && ui.loading -> Text("불러오는 중...")
                empty -> Text("${ui.period.word} 순위가 아직 없어요.")
                ui.showPlaces -> LazyColumn(Modifier.fillMaxSize()) {
                    items(ui.places) {
                        RankRow(it.rank, it.placeName, it.address, "${it.completionCount}회 인증", onClick = { onPlaceClick(it.placeId) })
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(ui.users) {
                        RankRow(it.rank, it.nickname, "인증 ${it.completionCount}회", "${it.point}점", highlight = it.isMe)
                    }
                }
            }
        }

        // 내 순위는 목록을 스크롤해도 보이게 아래에 고정 (상위권 밖이어도 서버가 알려줌)
        if (!ui.showPlaces && ui.error == null && !(ui.loading && ui.users.isEmpty())) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Text(myRankText(ui.me, ui.period), Modifier.padding(16.dp), fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** 화면 아래에 고정해서 보여주는 내 순위 문구 */
internal fun myRankText(me: UserRank?, period: Period): String =
    if (me == null) {
        "${period.word} 첫 퀘스트를 완료하고 랭킹에 올라가 보세요."
    } else {
        "내 순위 ${me.rank}위 · ${me.point}점 · 인증 ${me.completionCount}회"
    }

/** 랭킹 한 줄: 순위, 이름(아래에 작은 설명), 오른쪽에 값. highlight = 내 줄, onClick이 있으면 누를 수 있음 */
@Composable
private fun RankRow(
    rank: Int,
    title: String,
    subtitle: String,
    value: String,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(if (highlight) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$rank", Modifier.width(40.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f)) {
            Text(if (highlight) "$title (나)" else title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
