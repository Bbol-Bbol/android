package com.bbolbbol.app.ui.ranking

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceRank
import com.bbolbbol.app.data.UserRank
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.PawAvatar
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

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("랭킹", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            PillTabs(Period.entries.map { it.label }, ui.period.ordinal, strong = false) {
                vm.show(ui.showPlaces, Period.entries[it])
            }
        }
        PillTabs(listOf("유저", "인기 장소"), if (ui.showPlaces) 1 else 0, strong = true, Modifier.fillMaxWidth()) {
            vm.show(it == 1, ui.period)
        }

        val empty = if (ui.showPlaces) ui.places.isEmpty() else ui.users.isEmpty()
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                ui.error != null -> Text(ui.error!!, color = MaterialTheme.colorScheme.error)
                empty && ui.loading -> Text("불러오는 중...")
                empty -> Text("${ui.period.word} 순위가 아직 없어요.")
                ui.showPlaces -> RankCard(Modifier.align(Alignment.TopCenter)) {
                    items(ui.places) {
                        RankRow(it.rank, it.placeName, it.address, "${it.completionCount}회 인증", onClick = { onPlaceClick(it.placeId) })
                    }
                }
                else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 세 명 이상이면 1~3위는 시상대에, 나머지는 아래 목록에 보여줌
                    val podium = ui.users.size >= 3
                    if (podium) Podium(ui.users.take(3))
                    val rest = if (podium) ui.users.drop(3) else ui.users
                    if (rest.isNotEmpty()) RankCard(Modifier.weight(1f, fill = false)) {
                        items(rest) {
                            RankRow(it.rank, it.nickname, "인증 ${it.completionCount}회", "${it.point}점", highlight = it.isMe)
                        }
                    }
                }
            }
        }

        // 내 순위는 목록을 스크롤해도 보이게 아래에 고정 (상위권 밖이어도 서버가 알려줌)
        if (!ui.showPlaces && ui.error == null && !(ui.loading && ui.users.isEmpty())) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PawAvatar(MaterialTheme.colorScheme.surface, 36.dp)
                    Text(myRankText(ui.me, ui.period), fontWeight = FontWeight.Medium)
                }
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

/** 알약 모양 탭. strong = 고른 칸을 진한 보라로 칠하고 칸을 같은 너비로 나눔(큰 탭). 아니면 연보라(작은 탭) */
@Composable
private fun PillTabs(
    labels: List<String>,
    selected: Int,
    strong: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, modifier = modifier) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEachIndexed { index, label ->
                val on = index == selected
                Surface(
                    selected = on,
                    onClick = { onSelect(index) },
                    shape = CircleShape,
                    color = if (!on) Color.Transparent else if (strong) colors.primary else colors.primaryContainer,
                    contentColor = if (!on) colors.onSurfaceVariant else if (strong) colors.onPrimary else colors.onPrimaryContainer,
                    modifier = if (strong) Modifier.weight(1f) else Modifier,
                ) {
                    Box(Modifier.height(40.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** 1~3위 시상대. 가운데가 1위 */
@Composable
private fun Podium(top: List<UserRank>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        // (top에서의 위치, 카드 높이) 순서대로 왼쪽부터: 2위, 1위, 3위
        listOf(1 to 150, 0 to 184, 2 to 138).forEach { (index, height) ->
            val user = top[index]
            val first = index == 0
            Surface(
                color = if (first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.weight(1f).height(height.dp),
            ) {
                Column(
                    Modifier.padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    PawAvatar(if (first) MaterialTheme.colorScheme.surface else BbolPastels[index + 1], if (first) 56.dp else 46.dp)
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                        Text("${user.rank}위", Modifier.padding(horizontal = 10.dp, vertical = 1.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        if (user.isMe) "${user.nickname} (나)" else user.nickname,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("${user.point}점", style = if (first) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** 랭킹 목록을 담는 흰 카드. 줄이 적으면 줄 수만큼만 차지하고, 많으면 카드 안에서 스크롤됨 */
@Composable
private fun RankCard(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
        LazyColumn(contentPadding = PaddingValues(vertical = 6.dp), content = content)
    }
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "$rank",
            Modifier.width(32.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PawAvatar(BbolPastels[rank % BbolPastels.size], 36.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (highlight) "$title (나)" else title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
