package com.bbolbbol.app.ui.ranking

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceRank
import com.bbolbbol.app.data.StreakRank
import com.bbolbbol.app.data.UserRank
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.BbolSky
import com.bbolbbol.app.ui.theme.Confetti
import com.bbolbbol.app.ui.theme.CrownShade
import com.bbolbbol.app.ui.theme.MedalColors
import com.bbolbbol.app.ui.theme.PawAvatar
import com.bbolbbol.app.ui.theme.PawMascot
import com.bbolbbol.app.ui.theme.PillTabs
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
/** 랭킹 기간. 서버에는 이름(DAY, WEEK, MONTH)을 그대로 보냄 */
enum class Period(val label: String, val word: String) {
    DAY("일간", "오늘"),
    WEEK("주간", "이번 주"),
    MONTH("월간", "이번 달"),
}

/** 랭킹 종류. 탭에 보이는 순서대로 적음 */
enum class Kind(val label: String) {
    USER("유저"),
    PLACE("인기 장소"),
    STREAK("연속 참여"), // 지금 이어지고 있는 일수라서 기간이 없음
}

data class RankingUiState(
    val kind: Kind = Kind.USER,
    val period: Period = Period.WEEK,
    val users: List<UserRank> = emptyList(),
    val me: UserRank? = null, // 내 순위. 기간 동안 받은 포인트가 없으면 null
    val range: String = "", // 유저 랭킹의 집계 기간 (예: "11월 30일 ~ 12월 6일"). 시상대에 보여줌
    val places: List<PlaceRank> = emptyList(),
    val streaks: List<StreakRank> = emptyList(),
    val myStreak: StreakRank? = null, // 내 연속 참여 순위. 지금 이어지고 있는 게 없으면 null
    val loading: Boolean = false,
    val error: String? = null,
)

class RankingViewModel : ViewModel() {
    private val _ui = MutableStateFlow(RankingUiState())
    val ui = _ui.asStateFlow()
    private var loadJob: Job? = null

    /** 랭킹 종류나 기간을 바꾸고 다시 불러옴 */
    fun show(kind: Kind, period: Period) {
        _ui.update { it.copy(kind = kind, period = period) }
        load()
    }

    /** 지금 고른 종류와 기간의 랭킹을 불러옴. 랭킹 탭에 들어올 때마다 부름 (방금 인증한 점수가 반영되게) */
    fun load() {
        loadJob?.cancel() // 먼저 보낸 요청이 늦게 도착해서 새 결과를 덮어쓰지 않게
        val (kind, period) = _ui.value.let { it.kind to it.period }
        _ui.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            when (kind) {
                Kind.USER -> apiCall { Network.api.userRanking(period.name) }
                    .onSuccess { data ->
                        _ui.update { it.copy(users = data.rankings, me = data.me, range = rangeText(data.startDate, data.endDate)) }
                    }
                    .onFailure { e -> _ui.update { it.copy(users = emptyList(), me = null, error = e.message) } }
                Kind.PLACE -> apiCall { Network.api.placeRanking(period.name) }
                    .onSuccess { data -> _ui.update { it.copy(places = data.rankings) } }
                    .onFailure { e -> _ui.update { it.copy(places = emptyList(), error = e.message) } }
                Kind.STREAK -> apiCall { Network.api.streakRanking() }
                    .onSuccess { data -> _ui.update { it.copy(streaks = data.rankings, myStreak = data.me) } }
                    .onFailure { e -> _ui.update { it.copy(streaks = emptyList(), myStreak = null, error = e.message) } }
            }
            _ui.update { it.copy(loading = false) }
        }
    }
}

/** onPlaceClick = 인기 장소를 눌렀을 때. 지도 탭으로 가서 그 장소를 엶 (AppNavHost) */
@Composable
fun RankingScreen(onPlaceClick: (placeId: Long) -> Unit = {}, vm: RankingViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 연속 참여는 기간이 없어서 기간 탭을 숨김. 그때도 줄 높이가 그대로이게 기간 탭 높이(56dp)를 잡아 둠
        Row(Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("랭킹", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            if (ui.kind != Kind.STREAK) PillTabs(Period.entries.map { it.label }, ui.period.ordinal, strong = false) {
                vm.show(ui.kind, Period.entries[it])
            }
        }
        PillTabs(Kind.entries.map { it.label }, ui.kind.ordinal, strong = true, Modifier.fillMaxWidth()) {
            vm.show(Kind.entries[it], ui.period)
        }

        val empty = when (ui.kind) {
            Kind.USER -> ui.users.isEmpty()
            Kind.PLACE -> ui.places.isEmpty()
            Kind.STREAK -> ui.streaks.isEmpty()
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                ui.error != null -> Text(ui.error!!, color = MaterialTheme.colorScheme.error)
                empty && ui.loading -> Text("불러오는 중...")
                empty && ui.kind == Kind.STREAK -> Text("아직 연속으로 참여 중인 사람이 없어요.")
                empty -> Text("${ui.period.word} 순위가 아직 없어요.")
                ui.kind == Kind.PLACE -> RankCard(Modifier.align(Alignment.TopCenter)) {
                    items(ui.places) {
                        RankRow(it.rank, it.placeName, it.address, "${it.completionCount}회 인증", onClick = { onPlaceClick(it.placeId) })
                    }
                }
                // 연속 참여는 같은 일수(같은 순위)가 많아서 시상대 없이 목록으로만 보여줌
                ui.kind == Kind.STREAK -> RankCard(Modifier.align(Alignment.TopCenter)) {
                    items(ui.streaks) {
                        RankRow(it.rank, it.nickname, null, "${it.streakDays}일", highlight = it.isMe)
                    }
                }
                // 시상대가 커서 작은 화면에서는 목록 자리가 모자람. 그래서 시상대와 목록을 한 번에 스크롤함
                // ponytail: 줄을 한꺼번에 다 그림 (LazyColumn 아님). 순위가 수백 줄로 늘어 느려지면 LazyColumn 하나로 합치기
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 세 명 이상이면 1~3위는 시상대에, 나머지는 아래 목록에 보여줌
                    val podium = ui.users.size >= 3
                    // 1~3위가 바뀌면(기간을 바꿨을 때 등) 단상이 솟는 움직임을 처음부터 다시 보여줌
                    if (podium) key(ui.users.take(3).map { it.nickname }) {
                        Podium(ui.users.take(3), "${ui.period.word} TOP 3", ui.range)
                    }
                    val rest = if (podium) ui.users.drop(3) else ui.users
                    if (rest.isNotEmpty()) Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            rest.forEach {
                                RankRow(it.rank, it.nickname, "인증 ${it.completionCount}회", "${it.point}점", highlight = it.isMe)
                            }
                        }
                    }
                }
            }
        }

        // 내 순위는 목록을 스크롤해도 보이게 아래에 고정 (상위권 밖이어도 서버가 알려줌)
        if (ui.kind != Kind.PLACE && ui.error == null && !(ui.loading && empty)) {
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
                    Text(
                        if (ui.kind == Kind.STREAK) myStreakText(ui.myStreak) else myRankText(ui.me, ui.period),
                        fontWeight = FontWeight.Medium,
                    )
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

/** 연속 참여 탭에서 화면 아래에 고정해서 보여주는 내 순위 문구 */
internal fun myStreakText(me: StreakRank?): String =
    if (me == null) {
        "오늘 퀘스트를 완료하고 연속 참여를 시작해 보세요."
    } else {
        "내 순위 ${me.rank}위 · ${me.streakDays}일 연속 · 최장 ${me.longestStreakDays}일"
    }

/** 시상대에 보여주는 집계 기간. "2026-11-30", "2026-12-06" → "11월 30일 ~ 12월 6일". 하루(일간)면 날짜 하나만, 날짜를 못 읽으면 빈 문자열 */
internal fun rangeText(start: String, end: String): String {
    fun day(s: String) = s.split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 }?.let { "${it[1]}월 ${it[2]}일" }
    val from = day(start) ?: return ""
    val to = day(end) ?: return from
    return if (from == to) from else "$from ~ $to"
}

/**
 * 1~3위 시상대 ("구름 무대"). 하늘색 무대에 계단 모양 단상을 세우고 그 위에 마스코트를 올림. 가운데가 1위.
 * 화면에 나타날 때 단상이 3위 → 2위 → 1위 순서로 솟고, 다 솟으면 1위에 왕관이 내려앉으면서 색종이가 한 번 터짐.
 * title = 무대 왼쪽 위 제목 (예: "이번 주 TOP 3"), range = 오른쪽 위 집계 기간 (rangeText)
 */
@Composable
private fun Podium(top: List<UserRank>, title: String, range: String) {
    // 단상마다 솟은 정도 (0 = 바닥, 1 = 다 솟음). top과 같은 순서 (1위, 2위, 3위)
    val rise = remember { List(3) { Animatable(0f) } }
    var landed by remember { mutableStateOf(false) } // 단상이 다 솟았는지
    LaunchedEffect(Unit) {
        coroutineScope {
            // 3위부터 0.2초 간격으로 출발. 살짝 튀어 올랐다가 자리 잡음
            listOf(2, 1, 0).forEachIndexed { step, index ->
                launch {
                    delay(step * 200L)
                    rise[index].animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                }
            }
        }
        landed = true
    }
    // 왕관이 내려앉은 정도 (0 = 위에서 안 보임, 1 = 머리 위)
    val crown by animateFloatAsState(
        if (landed) 1f else 0f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "crown",
    )
    // 구름 색. 반투명 흰색으로 그리면 겹친 자리가 진해져서, 하늘색에 흰색을 섞은 색으로 그림
    val cloud = lerp(BbolSky, Color.White, 0.6f)

    Surface(color = BbolSky, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(276.dp)) {
        Box(
            Modifier.drawBehind {
                // 무대 뒤 구름 두 덩이 (왼쪽, 오른쪽). 꾸밈이라 자리는 눈대중
                fun puff(x: Dp, y: Dp, width: Dp, height: Dp) =
                    drawRoundRect(cloud, Offset(x.toPx(), y.toPx()), Size(width.toPx(), height.toPx()), CornerRadius(height.toPx() / 2))
                val right = size.width.toDp()
                puff((-34).dp, 96.dp, 120.dp, 56.dp)
                puff(14.dp, 76.dp, 64.dp, 52.dp)
                puff(right - 86.dp, 124.dp, 116.dp, 52.dp)
                puff(right - 80.dp, 106.dp, 60.dp, 48.dp)
            },
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // (top에서의 위치, 단상 높이, 마스코트 크기) 순서대로 왼쪽부터: 2위, 1위, 3위
                listOf(Triple(1, 110, 68), Triple(0, 136, 88), Triple(2, 92, 62)).forEach { (index, height, mascot) ->
                    val user = top[index]
                    val first = index == 0
                    // 화면 낭독기가 순위, 이름, 점수를 한 사람 단위로 읽게 묶음
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (first) Crown(
                            // 아래 마스코트의 발가락에 걸치게 내려 그림. 내려앉기 전에는 그보다 위에서 투명하게 시작
                            Modifier.size(40.dp, 27.dp).zIndex(1f).graphicsLayer {
                                translationY = (30 - 36 * (1 - crown)).dp.toPx()
                                alpha = crown.coerceIn(0f, 1f)
                            },
                        )
                        // 마스코트 아래 그림자(크기의 11.5%)만큼 내려서 그림자가 단상에 가려지게 함 (단상에 올라선 것처럼 보이게)
                        PawMascot(Modifier.size(mascot.dp).offset(y = mascot.dp * 0.115f))
                        Surface(
                            color = if (first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
                            modifier = Modifier.fillMaxWidth().height(height.dp * rise[index].value),
                        ) {
                            // 솟는 동안에도 글자가 눌리지 않게 원래 크기로 놓음. 단상 밖으로 나간 부분은 Surface가 잘라 냄
                            Column(
                                Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(start = 6.dp, end = 6.dp, top = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                // 메달. 동점이면 같은 순위라 같은 색이 됨
                                Box(
                                    Modifier.size(if (first) 32.dp else 28.dp).background(MedalColors[(user.rank - 1).coerceIn(0, 2)], CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("${user.rank}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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
            if (landed) Confetti(Modifier.matchParentSize())
        }
    }
}

/** 1위 마스코트가 쓰는 왕관. 48x32 기준으로 그리고 너비에 맞춰 늘이거나 줄임 */
@Composable
private fun Crown(modifier: Modifier = Modifier) {
    val body = remember { PathParser().parsePathString("M5 27L2 8L14 17L24 3L34 17L46 8L43 27z").toPath() }
    Canvas(modifier) {
        scale(size.width / 48f, pivot = Offset.Zero) {
            drawPath(body, MedalColors[0])
            drawRoundRect(CrownShade, Offset(5f, 25f), Size(38f, 5f), CornerRadius(2.5f)) // 아래 띠
            drawCircle(CrownShade, 2.5f, Offset(2.5f, 7.5f)) // 뾰족한 끝의 구슬 3개
            drawCircle(CrownShade, 3f, Offset(24f, 3f))
            drawCircle(CrownShade, 2.5f, Offset(45.5f, 7.5f))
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

/** 랭킹 한 줄: 순위, 이름(아래에 작은 설명. null이면 없음), 오른쪽에 값. highlight = 내 줄, onClick이 있으면 누를 수 있음 */
@Composable
private fun RankRow(
    rank: Int,
    title: String,
    subtitle: String?,
    value: String,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .padding(horizontal = 6.dp) // 흰 카드 안쪽으로 6dp 들여서 보라색 둥근 모서리가 보이게
            .clip(MaterialTheme.shapes.medium) // 누를 때 물결도 이 모양 안에서만
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(if (highlight) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 10.dp), // 6 + 10 = 16dp라 글자 위치는 지금과 같음
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "$rank",
            Modifier.width(28.dp), // 순위 칸. 세 자리(100위)까지 들어가는 폭
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PawAvatar(BbolPastels[rank % BbolPastels.size], 36.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (highlight) "$title (나)" else title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) Text(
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
