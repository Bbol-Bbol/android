package com.bbolbbol.app.ui.home

import android.app.Application
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.map.ArrivalVibration
import com.bbolbbol.app.ui.map.ArriveButton
import com.bbolbbol.app.ui.map.JONGNO
import com.bbolbbol.app.ui.map.PHOTO_BONUS_POINT
import com.bbolbbol.app.ui.map.QuestRow
import com.bbolbbol.app.ui.map.RecommendedSheet
import com.bbolbbol.app.ui.map.questProgresses
import com.bbolbbol.app.ui.map.questStatus
import com.bbolbbol.app.ui.map.rememberFineLocation
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.CardHeader
import com.bbolbbol.app.ui.theme.FloatingErrorBanner
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.mypage.StatCell
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.mypage.formatPoint
import com.bbolbbol.app.ui.mypage.formatPointGain
import com.bbolbbol.app.ui.theme.BbolSky
import com.bbolbbol.app.ui.theme.Celebration
import com.bbolbbol.app.ui.theme.PawMascot
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 홈 (아래 탭 "홈"). 로그인·온보딩을 마치면 처음 보이는 화면
//   1) 인사 + [지도에서 퀘스트 찾기]
//   2) 오늘: 완료한 곳 / 받은 점수 / 연속 참여
//   3) 진행 중인 퀘스트: 지도에서 [퀘스트 수락]을 누른 곳 (QuestStore). 있을 때만 보임.
//      그 장소에 도착해 있으면 [도착 완료]가 생김 → 지도 탭으로 넘어가 도착 인증까지 함
//   4) 사진 보너스 대기: 첫 방문 인증 뒤 1시간 안에 사진을 올리면 받는 보너스가 남아 있을 때만 보임
//   5) 오늘의 추천 퀘스트: 추천 장소(아직 수락 안 한 곳) + 오늘 완료한 곳.
//      제목 줄을 누르면 지도의 [오늘의 추천 퀘스트]와 같은 추천 목록 시트가 올라옴
//   퀘스트 한 줄을 누르면 지도에서 그 장소가 열림. 카드와 줄, 추천 목록 시트는 마이페이지·지도 화면의 것을 그대로 씀
//
// 업적(Achievement.kt)을 새로 달성했으면 폭죽과 함께 축하 창을 띄움
// =====================================================================================

/** 홈에 보여줄 추천 장소 수 */
private const val TODO_COUNT = 3

/** 서버의 "오늘"과 인증 시각은 한국 시간 기준 */
private val KST = ZoneId.of("Asia/Seoul")

data class HomeUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val nickname: String = "",
    // 아직 못 받은 값은 null이고 화면에는 "-"
    val doneCount: Int? = null, // 오늘 인증한 곳 수
    val todayPoint: Long? = null,
    val streakDays: Int? = null,
    val photoBonus: List<HomeQuest> = emptyList(), // 사진을 올리면 보너스를 받을 수 있는 인증
    val quests: List<HomeQuest> = emptyList(),
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories). 추천 장소의 꼬리표에 씀
    val achieved: List<String> = emptyList(), // 새로 달성한 업적 문구. 비어 있지 않으면 축하 창을 띄움
    // 추천 목록 시트 (지도 화면의 MapUiState와 같음)
    val showRecommended: Boolean = false,
    val recommended: List<RecommendedPlace>? = null, // 불러오는 중이거나 실패했으면 null
    val recommendedError: String? = null,
)

/**
 * 사진 보너스 대기, 오늘의 추천 퀘스트의 한 줄.
 * deadline = 사진 보너스 마감 시각 (사진 보너스 대기 줄에만 있음).
 * category(카테고리 이름), hot(뽈뽈 추천) = 추천 장소 줄에 붙이는 꼬리표
 */
data class HomeQuest(
    val placeId: Long,
    val name: String,
    val sub: String,
    val trailing: String,
    val done: Boolean,
    val deadline: LocalDateTime? = null,
    val category: String? = null,
    val hot: Boolean = false,
)

/**
 * 추천 장소 중 아직 안 한 곳을 먼저, 그 아래에 오늘 인증한 곳. 진행 중인 곳(acceptedIds)은 위 카드에 따로 보여서 뺌.
 * 추천 장소 줄에는 설명 대신 꼬리표를 붙임. 카테고리 이름을 모르면(categoryNames에 없음) 카테고리 꼬리표는 뺌
 */
internal fun homeQuests(
    recommended: List<RecommendedPlace>,
    done: List<CompletionLogItem>,
    acceptedIds: List<Long> = emptyList(),
    categoryNames: Map<String, String> = emptyMap(),
): List<HomeQuest> =
    recommended.filterNot { it.isCompleted || it.placeId in acceptedIds }.take(TODO_COUNT)
        .map {
            HomeQuest(it.placeId, it.name, sub = "", "${it.expectedPoint}점", done = false, category = categoryNames[it.category], hot = it.isHot)
        } +
        done.map {
            // completedAt 예: 2026-11-29T20:30:12 → "20:30"
            val time = it.completedAt.substringAfter('T').take(5)
            HomeQuest(it.placeId, it.placeName, "인증 완료 · $time", formatPointGain(it.earnedPoint), done = true)
        }

/** 사진 보너스 마감 시각(인증 + 1시간). 사진을 이미 올렸거나 마감이 지났으면 null */
internal fun photoDeadline(item: CompletionLogItem, now: LocalDateTime): LocalDateTime? {
    if (item.photoUrl != null) return null
    val deadline = runCatching { LocalDateTime.parse(item.completedAt) }.getOrNull()?.plusHours(1) ?: return null
    return deadline.takeIf { it.isAfter(now) }
}

/** 마감까지 남은 시간을 "분:초"로. 예: "42:15", "00:09". 마감이 지났으면 null */
internal fun countdownText(deadline: LocalDateTime, now: LocalDateTime): String? {
    val seconds = Duration.between(now, deadline).seconds
    return if (seconds <= 0) null else "%02d:%02d".format(seconds / 60, seconds % 60)
}

/**
 * 사진 보너스 대기 줄마다 지금 남은 시간을 넣음. 예: "42:15 안에 사진을 올리면 받아요". 마감이 지난 줄은 뺌.
 * ponytail: 마감은 서버 시각, 남은 시간은 폰 시계로 재서 폰 시계가 틀린 만큼 어긋남. 정확해야 하면 서버 시각과의 차이를 받아서 보정하기
 */
internal fun photoBonusRows(waiting: List<HomeQuest>, now: LocalDateTime): List<HomeQuest> = waiting.mapNotNull { quest ->
    val left = quest.deadline?.let { countdownText(it, now) } ?: return@mapNotNull null
    quest.copy(sub = "$left 안에 사진을 올리면 받아요")
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    // 이미 축하한 업적 단계. 계정마다 따로 저장함 (키 = "유저ID_업적")
    // ponytail: 기기에만 저장해서 다른 기기에서는 한 번 더 축하함. 서버에 업적이 생기면 거기로 옮기기
    private val seen = app.getSharedPreferences("achievements", Context.MODE_PRIVATE)

    private val _ui = MutableStateFlow(HomeUiState())
    val ui = _ui.asStateFlow()

    private var refreshJob: Job? = null

    /** 홈 탭에 들어올 때마다 부름. 서로 상관없는 요청이라 동시에 보냄 (MyPageScreen.kt와 같은 방식) */
    fun refresh() {
        refreshJob?.cancel()
        _ui.update { it.copy(loading = true, error = null) }
        refreshJob = viewModelScope.launch {
            val today = LocalDate.now(KST).toString()
            val meCall = async { apiCall { Network.api.me() } }
            val pointCall = async { apiCall { Network.api.pointSummary() } }
            val streakCall = async { apiCall { Network.api.streakRanking() } }
            val doneCall = async { apiCall { Network.api.myCompletions(from = today, to = today) } }
            // ponytail: 홈은 위치 권한을 다루지 않아서 종로 가운데 기준으로 추천받음.
            // 내 위치 기준이 필요해지면 지도 화면처럼 위치를 받아서 넘기기
            val recommendedCall = async { apiCall { Network.api.recommendedPlaces(JONGNO.latitude, JONGNO.longitude) } }
            val rankCall = async { apiCall { Network.api.userRanking("WEEK") } } // 화면에는 안 보이고 업적에만 씀
            val categoryCall = async { fetchCategoryNames() } // 실패하면 카테고리 꼬리표만 안 보임

            val me = meCall.await()
            val point = pointCall.await()
            val streak = streakCall.await()
            val done = doneCall.await()
            val recommended = recommendedCall.await()

            // 사진 보너스는 첫 방문만 받는데 일지에는 첫 방문인지가 없음. 그래서 마감 전인 인증만 장소 상세를 받아
            // "받은 점수 == 장소 점수(전액)"이면 첫 방문으로 봄 (재방문은 절반만 받음)
            // ponytail: 23시대 인증은 자정이 지나면 "오늘" 기록에서 빠져 안 보임. 필요하면 어제 기록도 같이 받기
            val now = LocalDateTime.now(KST)
            val photoBonus = done.getOrNull()?.completions?.mapNotNull { c ->
                photoDeadline(c, now)?.let { deadline ->
                    async {
                        val reward = apiCall { Network.api.place(c.placeId) }.getOrNull()?.rewardPoint
                        if (c.earnedPoint != reward) return@async null
                        // sub(남은 시간)는 화면이 1초마다 채움 (photoBonusRows)
                        HomeQuest(c.placeId, c.placeName, sub = "", "+${PHOTO_BONUS_POINT}점", done = false, deadline = deadline)
                    }
                }
            }?.awaitAll()?.filterNotNull()

            // 업적: 전에 축하한 단계보다 올랐으면 축하하고 그 단계를 저장
            val values = buildMap {
                point.getOrNull()?.let { put(Achievement.QUEST, it.completionCount); put(Achievement.POINT, it.totalPoint) }
                rankCall.await().getOrNull()?.me?.let { put(Achievement.RANK, it.rank.toLong()) }
            }
            val userId = me.getOrNull()?.userId
            val achieved = if (userId == null) emptyList() else values.mapNotNull { (achievement, value) ->
                val key = "${userId}_${achievement.name}"
                val level = achievement.level(value)
                if (level <= seen.getInt(key, 0)) return@mapNotNull null
                seen.edit().putInt(key, level).apply()
                achievement.title(level)
            }

            val categoryNames = categoryCall.await().getOrNull()
            _ui.update { s ->
                s.copy(
                    loading = false,
                    error = listOf(me, point, streak, done, recommended).firstNotNullOfOrNull { it.exceptionOrNull() }?.message,
                    // 받기에 성공한 값만 바꾸고, 실패한 칸은 전에 보던 값을 그대로 둠
                    nickname = me.getOrNull()?.nickname ?: s.nickname,
                    doneCount = done.getOrNull()?.completions?.size ?: s.doneCount,
                    todayPoint = point.getOrNull()?.todayPoint ?: s.todayPoint,
                    // me가 null이면 지금 이어지는 연속 참여가 없는 것 → 0일
                    streakDays = streak.getOrNull()?.let { it.me?.streakDays ?: 0 } ?: s.streakDays,
                    photoBonus = photoBonus ?: s.photoBonus,
                    quests = if (recommended.isSuccess && done.isSuccess) {
                        homeQuests(
                            recommended.getOrThrow().places,
                            done.getOrThrow().completions,
                            QuestStore.accepted.value.map { it.placeId },
                            categoryNames ?: s.categoryNames,
                        )
                    } else s.quests,
                    categoryNames = categoryNames ?: s.categoryNames,
                    achieved = s.achieved + achieved,
                )
            }
        }
    }

    /** 카드의 "오늘의 추천 퀘스트" 줄을 누르면 부름. 지도 화면(MapViewModel.loadRecommended)과 같음 */
    fun loadRecommended(lat: Double, lng: Double) {
        _ui.update { it.copy(showRecommended = true, recommended = null, recommendedError = null) }
        viewModelScope.launch {
            apiCall { Network.api.recommendedPlaces(lat, lng) }
                .onSuccess { data -> _ui.update { it.copy(recommended = data.places) } }
                .onFailure { e -> _ui.update { it.copy(recommendedError = e.message) } }
        }
    }

    fun closeRecommended() = _ui.update { it.copy(showRecommended = false) }

    /** 축하 창을 닫음 */
    fun celebrated() = _ui.update { it.copy(achieved = emptyList()) }
}

/**
 *   onOpenMap      : [지도에서 퀘스트 찾기] → 지도 탭
 *   onPlaceClick   : 퀘스트 한 줄 → 지도 탭에서 그 장소를 엶
 *   onPlaceComplete: 진행 중인 퀘스트의 [도착 완료] → 지도 탭에서 그 장소를 열면서 도착 인증까지 함
 */
@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
fun HomeScreen(
    onOpenMap: () -> Unit,
    onPlaceClick: (placeId: Long) -> Unit,
    onPlaceComplete: (placeId: Long) -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val accepted by QuestStore.accepted.collectAsStateWithLifecycle()
    // 진행 중인 퀘스트에 도착했는지 보려고 내 위치를 받음. 위치 권한은 지도 탭에서만 요청하고, 없으면 거리 없이 보여줌
    val myLocation = rememberFineLocation()
    val quests = questProgresses(accepted, myLocation)
    ArrivalVibration(quests) // 도착하면 진동
    // 추천 목록 시트를 엶. 지도의 [오늘의 추천 퀘스트]처럼 내 위치를 아직 모르면 경복궁에서 가까운 순으로 받음
    val openRecommended = {
        vm.loadRecommended(myLocation?.latitude ?: JONGNO.latitude, myLocation?.longitude ?: JONGNO.longitude)
    }
    val scope = rememberCoroutineScope() // 추천 목록 시트에서 장소를 누를 때 씀 (아래)

    // 홈 탭이 그려질 때마다 새로 불러옴 (지도에서 인증하고 돌아오면 바로 반영됨)
    LaunchedEffect(Unit) { vm.refresh() }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1) 인사. 시작 화면과 같은 하늘색 + 마스코트
            Surface(shape = MaterialTheme.shapes.medium, color = BbolSky, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(CARD_H_PADDING), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            // 닉네임을 받기 전에도 두 줄이라 받은 뒤에 카드 높이가 바뀌지 않음
                            if (ui.nickname.isEmpty()) "오늘도 뽈뽈\n다녀볼까요?" else "${ui.nickname}님,\n오늘도 뽈뽈 다녀볼까요?",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Button(onClick = onOpenMap) { Text("지도에서 퀘스트 찾기") }
                    }
                    PawMascot(Modifier.size(96.dp))
                }
            }

            // 2) 오늘
            MyPageCard {
                Row(Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING)) {
                    StatCell("오늘 완료", ui.doneCount?.let { "${it}곳" } ?: "-", Modifier.weight(1f))
                    StatCell("오늘 포인트", ui.todayPoint?.let { formatPoint(it) } ?: "-", Modifier.weight(1f))
                    StatCell("연속 참여", ui.streakDays?.let { "${it}일" } ?: "-", Modifier.weight(1f))
                }
            }

            // 3) 진행 중인 퀘스트. 누르면 지도에서 그 장소가 열림. 도착해 있으면 [도착 완료]가 생김
            if (quests.isNotEmpty()) {
                MyPageCard {
                    Column(Modifier.padding(bottom = 6.dp)) {
                        CardHeader(title = "진행 중인 퀘스트")
                        quests.forEach { progress ->
                            val quest = progress.quest
                            QuestRow(
                                name = quest.name,
                                sub = questStatus(progress), // "여기서 350m", "도착했어요!"
                                trailing = "${quest.expectedPoint}점",
                                onClick = { onPlaceClick(quest.placeId) },
                                horizontalPadding = CARD_H_PADDING,
                                action = if (progress.arrived) ({ ArriveButton(onClick = { onPlaceComplete(quest.placeId) }) }) else null,
                            )
                        }
                    }
                }
            }

            // 4) 사진 보너스 대기. 누르면 지도에서 그 장소가 열리고, 거기서 [사진 올리기]를 누름
            if (ui.photoBonus.isNotEmpty()) {
                // 마감까지 남은 시간을 1초마다 다시 셈. 마감이 지난 줄은 사라지고, 다 사라지면 카드도 사라짐
                val now by produceState(LocalDateTime.now(KST)) {
                    while (true) {
                        delay(1000)
                        value = LocalDateTime.now(KST)
                    }
                }
                val waiting = photoBonusRows(ui.photoBonus, now)
                if (waiting.isNotEmpty()) {
                    MyPageCard {
                        Column(Modifier.padding(bottom = 6.dp)) {
                            CardHeader(title = "사진 보너스 대기")
                            waiting.forEach { HomeQuestRow(it, onPlaceClick) }
                        }
                    }
                }
            }

            // 5) 오늘의 추천 퀘스트. 제목 줄 어디를 눌러도 추천 목록 시트가 올라옴
            MyPageCard {
                Column(Modifier.padding(bottom = 6.dp)) {
                    Box(Modifier.clickable(onClick = openRecommended)) {
                        CardHeader(title = "오늘의 추천 퀘스트", action = "전체 보기", onAction = openRecommended)
                    }
                    ui.quests.forEach { HomeQuestRow(it, onPlaceClick) }
                    // 불러오는 중에는 안내 문구를 숨김 (잠깐 깜빡이지 않게)
                    if (ui.quests.isEmpty() && !ui.loading && ui.error == null) {
                        Text(
                            "추천할 장소가 아직 없어요.",
                            Modifier.padding(horizontal = CARD_H_PADDING, vertical = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        ui.error?.let { FloatingErrorBanner(it, Modifier.align(Alignment.TopCenter).padding(12.dp)) }
    }

    if (ui.showRecommended) {
        ModalBottomSheet(onDismissRequest = vm::closeRecommended) {
            RecommendedSheet(ui.recommended, ui.recommendedError, ui.categoryNames, myLocation, accepted.map { it.placeId }) { placeId ->
                scope.launch {
                    vm.closeRecommended()
                    // 시트가 빠진 화면이 한 번 그려진 뒤에 넘어감. 바로 넘어가면 홈이 상태를 더 받지 않아서
                    // (collectAsStateWithLifecycle) 탭이 바뀌는 동안 시트가 남아 비침
                    withFrameNanos { }
                    onPlaceClick(placeId) // 지도 탭에서 그 장소를 엶
                }
            }
        }
    }

    if (ui.achieved.isNotEmpty()) Celebration("업적 달성!", ui.achieved, vm::celebrated)
}

@Composable
private fun HomeQuestRow(quest: HomeQuest, onPlaceClick: (placeId: Long) -> Unit) = QuestRow(
    name = quest.name,
    sub = quest.sub,
    trailing = quest.trailing,
    onClick = { onPlaceClick(quest.placeId) },
    category = quest.category,
    hot = quest.hot,
    done = quest.done,
    horizontalPadding = CARD_H_PADDING,
)
