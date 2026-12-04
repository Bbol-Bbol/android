package com.bbolbbol.app.ui.home

import android.app.Application
import android.content.Context
import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.R
import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.draw.QuestDrawSheet
import com.bbolbbol.app.ui.guide.GiveUpDialog
import com.bbolbbol.app.ui.guide.SwipeToGiveUp
import com.bbolbbol.app.ui.map.ArrivalVibration
import com.bbolbbol.app.ui.map.ArriveButton
import com.bbolbbol.app.ui.map.PHOTO_BONUS_POINT
import com.bbolbbol.app.ui.map.QuestRow
import com.bbolbbol.app.ui.map.RecommendedSheet
import com.bbolbbol.app.ui.map.RowTag
import com.bbolbbol.app.ui.map.badgeTag
import com.bbolbbol.app.ui.map.questProgresses
import com.bbolbbol.app.ui.map.questStatus
import com.bbolbbol.app.ui.map.questTags
import com.bbolbbol.app.ui.map.rememberMyLocation
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.CardHeader
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.mypage.formatPoint
import com.bbolbbol.app.ui.mypage.formatPointGain
import com.bbolbbol.app.ui.theme.BbolSky
import com.bbolbbol.app.ui.theme.Celebration
import com.bbolbbol.app.ui.theme.FloatingErrorBanner
import com.bbolbbol.app.ui.theme.PawMascot
import com.bbolbbol.app.ui.userquest.HOME_PROGRESS_LIMIT
import com.bbolbbol.app.ui.userquest.HomeProgressRow
import com.bbolbbol.app.ui.userquest.ProgressKind
import com.bbolbbol.app.ui.userquest.ProgressQuestRow
import com.bbolbbol.app.ui.userquest.UserQuestHomeCard
import com.bbolbbol.app.ui.userquest.UserQuestProgressRow
import com.bbolbbol.app.ui.userquest.fetchActiveUserQuests
import com.bbolbbol.app.ui.userquest.fetchOpenParties
import com.bbolbbol.app.ui.userquest.homeProgressRows
import com.bbolbbol.app.ui.userquest.progressCardTitle
import com.bbolbbol.app.ui.userquest.resumedOnly
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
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
//   1) 인사 + [지도에서 퀘스트 찾기] [퀘스트 뽑기]. 뽑기는 내 위치 2km 안에서 한 곳을 골라 주는 시트 (ui/draw/)
//   2) 오늘: 완료한 곳 / 받은 점수 / 연속 참여
//   3) 사진 보너스 대기: 첫 방문 인증 뒤 1시간 안에 사진을 올리면 받는 보너스가 남아 있을 때만 보임
//   4) 진행 중인 퀘스트: 지도에서 [퀘스트 수락]을 누른 곳 (QuestStore)과 내 파티 퀘스트(ui/userquest/). 있을 때만 보임.
//      혼자 퀘스트 줄을 누르면 지도 탭에서 그 장소 쪽을 가리키는 길잡이 카드가 열림 (ui/guide/).
//      그 장소에 도착해 있으면 [도착 완료]가 생김 → 지도 탭으로 넘어가 도착 인증까지 함.
//      모든 줄에 종류 꼬리표: 혼자 퀘스트는 "개인"(회색), 파티 퀘스트는 "파티"(보라). 파티 줄을 누르면 그 상세.
//      최대 3줄, 더 있으면 [전체 보기] 시트 (UserQuestHomeRows.kt)
//   5) 파티 퀘스트: 모집 중인 공개 파티 2줄과 [코드로 참여]·[파티 만들기] (UserQuestHomeCard.kt)
//   6) 추천 퀘스트: 내 위치 기준 추천 장소(아직 수락 안 한 곳) + 오늘 완료한 곳. 앞의 2줄만 보임.
//      제목 줄을 누르면 지도의 [추천 퀘스트]와 같은 추천 목록 시트가 올라옴.
//      위치 권한이 없으면 추천 대신 지도 탭에서 위치를 허용하라는 안내를 보여줌
//   추천·사진 보너스 줄을 누르면 지도에서 그 장소의 상세 시트가 열림. 카드와 줄, 추천 목록 시트는 마이페이지·지도 화면의 것을 그대로 씀
//
// 업적(Achievement.kt)을 새로 달성했으면 폭죽과 함께 축하 창을 띄움
// =====================================================================================

/** 홈에 보여줄 추천 장소 수 */
private const val TODO_COUNT = 3

/** 홈 추천 퀘스트 카드에 보이는 줄 수 (추천 장소와 오늘 인증한 곳을 합쳐서). 나머지는 제목 줄을 눌러 추천 목록 시트에서 봄 */
private const val RECOMMEND_ROWS = 2

/** 서버의 "오늘"과 인증 시각은 한국 시간 기준 */
private val KST = ZoneId.of("Asia/Seoul")

internal data class HomeUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val nickname: String = "",
    // 아직 못 받은 값은 null이고 화면에는 "-"
    val doneCount: Int? = null, // 오늘 인증한 곳 수
    val todayPoint: Long? = null,
    val streakDays: Int? = null,
    val photoBonus: List<HomeQuest> = emptyList(), // 사진을 올리면 보너스를 받을 수 있는 인증
    val quests: List<HomeQuest> = emptyList(),
    val userQuests: List<UserQuestSummary> = emptyList(), // 진행 중인 퀘스트 카드에 섞을 내 파티 퀘스트 (아직 할 일이 남은 것)
    val parties: List<UserQuestSummary>? = null, // 파티 퀘스트 카드의 모집 중인 공개 파티. 아직 못 받았으면 null
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories). 추천 장소의 꼬리표에 씀
    val achieved: List<String> = emptyList(), // 새로 달성한 업적 문구. 비어 있지 않으면 축하 창을 띄움
    val locationKnown: Boolean = false, // 추천받을 내 위치를 앎. 모르면 추천 카드에 안내나 불러오는 중을 보여줌
    val recommendLoading: Boolean = false, // 홈 카드의 추천을 받는 중
    // 추천 목록 시트 (지도 화면의 MapUiState와 같음)
    val showRecommended: Boolean = false,
    val recommended: List<RecommendationSection>? = null, // 불러오는 중이거나 실패했으면 null
    val recommendedError: String? = null,
)

/**
 * 사진 보너스 대기, 추천 퀘스트의 한 줄.
 * deadline = 사진 보너스 마감 시각 (사진 보너스 대기 줄에만 있음).
 * tags = 추천 장소 줄에 붙이는 꼬리표 (homeTags)
 * category 장소 카테고리 코드. 줄 왼쪽 아이콘 색(PlaceIcon)
 */
internal data class HomeQuest(
    val placeId: Long,
    val name: String,
    val sub: String,
    val trailing: String,
    val done: Boolean,
    val deadline: LocalDateTime? = null,
    val tags: List<RowTag> = emptyList(),
    val category: String = "", //장소 카테고리 코드. 줄 왼쪽 아이콘 색(PlaceIcon)
)

/** 위경도 한 점. 홈이 추천을 받은 기준 위치를 기억할 때 씀 (단위 테스트에서도 쓰려고 android Location 대신) */
internal data class GeoPoint(val lat: Double, val lng: Double)

/** 홈 추천을 받은 곳에서 이만큼(m) 넘게 떨어진 위치가 오면 추천을 다시 받음 */
internal const val RECOMMEND_REFRESH_M = 500.0

/** 두 점 사이 거리(m). 하버사인 공식 (지구 반지름 6,371km) */
internal fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
    return 2 * 6_371_000 * asin(sqrt(h))
}

/**
 * 새 위치(now)가 오면 홈 추천을 다시 받아야 하는지. 아직 한 번도 안 받았으면(fetchedAt = null) 받고,
 * 받은 곳에서 RECOMMEND_REFRESH_M 넘게 떨어졌으면 다시 받음. 5초마다 오는 위치로 매번 부르지 않으려고 거리로만 봄
 */
internal fun needsRecommendRefresh(fetchedAt: GeoPoint?, now: GeoPoint): Boolean =
    fetchedAt == null || distanceMeters(fetchedAt, now) > RECOMMEND_REFRESH_M

/** 홈 추천 카드에 추천 대신 보여줄 것 */
internal enum class RecommendCard {
    READY, // 내 위치를 알아서 추천을 보여줌
    NEED_PERMISSION, // 위치 권한이 없음 → 지도에서 허용하라는 안내
    GPS_OFF, // 권한은 있는데 기기 위치(GPS)가 꺼져 있음 → 켜라는 안내
    FINDING, // 내 위치를 찾는 중 → 불러오는 중 표시
    NOT_FOUND, // 시간 안에 내 위치를 못 받음 → 다시 시도 버튼
}

/**
 * 추천 카드 상태. locationKnown = 추천받을 내 위치를 앎 (기기가 기억하는 마지막 위치 포함).
 * 위치를 알면 권한·GPS와 상관없이 추천을 보여줌. 대략적인 위치(coarse)만 허용돼도 추천은 받음
 */
internal fun recommendCard(locationKnown: Boolean, coarse: Boolean, gpsOn: Boolean, timedOut: Boolean): RecommendCard = when {
    locationKnown -> RecommendCard.READY
    !coarse -> RecommendCard.NEED_PERMISSION
    !gpsOn -> RecommendCard.GPS_OFF
    timedOut -> RecommendCard.NOT_FOUND
    else -> RecommendCard.FINDING
}

/** 모든 구역의 장소를 구역 순서대로 펼침. 한 장소가 여러 구역에 나오면 처음 나온 것만 남김 */
internal fun flattenSections(sections: List<RecommendationSection>): List<RecommendedPlace> =
    sections.flatMap { it.places }.distinctBy { it.placeId }

/**
 * 홈 추천 줄의 꼬리표 하나: 그 장소의 첫 배지(가장 앞선 추천 근거). 배지가 없으면 카테고리 이름.
 * 배지를 안 주는 옛 서버면 전처럼 "뽈뽈 추천" + 카테고리 이름 (questTags). 카테고리 이름을 모르면 카테고리 꼬리표는 뺌
 */
internal fun homeTags(place: RecommendedPlace, categoryNames: Map<String, String>): List<RowTag> =
    place.badges.firstOrNull()?.let { listOf(badgeTag(it)) }
        ?: questTags(emptyList(), place.isHot, categoryNames[place.category])

/**
 * 추천 장소 중 아직 안 한 곳을 먼저, 그 아래에 오늘 인증한 곳. 진행 중인 곳(acceptedIds)은 위 카드에 따로 보여서 뺌.
 * 추천 장소는 모든 구역을 펼치고 겹치는 장소를 뺀 뒤 앞에서부터 TODO_COUNT개. 줄에는 설명 대신 꼬리표를 붙임
 */
internal fun homeQuests(
    sections: List<RecommendationSection>,
    done: List<CompletionLogItem>,
    acceptedIds: List<Long> = emptyList(),
    categoryNames: Map<String, String> = emptyMap(),
): List<HomeQuest> =
    flattenSections(sections).filterNot { it.isCompleted || it.placeId in acceptedIds }.take(TODO_COUNT)
        .map {
            HomeQuest(it.placeId, it.name, sub = "", "${it.expectedPoint}점", done = false, tags = homeTags(it, categoryNames), category = it.category)
        } +
        done.map {
            // completedAt 예: 2026-11-29T20:30:12 → "20:30"
            val time = it.completedAt.substringAfter('T').take(5)
            HomeQuest(it.placeId, it.placeName, "인증 완료 · $time", formatPointGain(it.earnedPoint), done = true, category = it.category)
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
    internal val ui = _ui.asStateFlow()

    private var refreshJob: Job? = null
    private var recommendJob: Job? = null // 홈 카드의 추천
    private var sheetJob: Job? = null // 추천 목록 시트

    // 홈이 마지막으로 받은 내 위치. 모르면 null (위치 권한이 없거나 아직 못 받음)
    private var myLocation: GeoPoint? = null
    // 홈 카드의 추천을 마지막으로 받은 기준 위치. 여기서 멀어지면 다시 받음 (needsRecommendRefresh)
    private var recommendedAt: GeoPoint? = null

    // 추천 카드를 다시 만들 때 쓰는, 마지막으로 받은 추천 구역과 오늘 인증 기록. 못 받았으면 null
    private var sections: List<RecommendationSection>? = null
    private var doneToday: List<CompletionLogItem>? = null

    /** 추천 카드의 줄. 오늘 인증 기록을 아직 못 받았으면 보던 줄을 그대로 둠. 추천을 못 받았으면 인증한 곳만 */
    private fun questsFor(s: HomeUiState, categoryNames: Map<String, String> = s.categoryNames): List<HomeQuest> {
        val done = doneToday ?: return s.quests
        return homeQuests(sections.orEmpty(), done, QuestStore.accepted.value.map { it.placeId }, categoryNames)
    }

    /**
     * 홈이 받는 내 위치가 바뀔 때마다 부름 (처음에는 기기가 기억하는 마지막 위치, 그 뒤로는 화면이 보이는 동안 5초마다).
     * 처음 알게 됐을 때와 추천을 받은 곳에서 RECOMMEND_REFRESH_M 넘게 떨어졌을 때만 추천을 다시 받음.
     * 그 밖에는 기준 위치만 바꿔 둠 (홈 탭에 다시 들어오면 refresh가 그 위치로 받음)
     */
    fun locationUpdated(location: Location) {
        val now = GeoPoint(location.latitude, location.longitude)
        myLocation = now
        if (needsRecommendRefresh(recommendedAt, now)) loadHomeRecommended()
    }

    /** 홈 카드에 보여줄 추천을 내 위치 기준으로 받음. 내 위치를 모르면 받지 않음 (카드에 안내를 보여줌) */
    private fun loadHomeRecommended() {
        val from = myLocation ?: return
        recommendedAt = from
        recommendJob?.cancel()
        _ui.update { it.copy(locationKnown = true, recommendLoading = true) }
        recommendJob = viewModelScope.launch {
            val result = apiCall { Network.api.recommendedPlaces(from.lat, from.lng) }
            result.onSuccess { sections = it.sections }
            _ui.update { s ->
                s.copy(
                    recommendLoading = false,
                    error = s.error ?: result.exceptionOrNull()?.message,
                    // 실패하면 전에 받은 추천을 그대로 둠
                    quests = questsFor(s),
                )
            }
        }
    }

    /** 홈 탭에 들어올 때마다 부름. 서로 상관없는 요청이라 동시에 보냄 (MyPageScreen.kt와 같은 방식) */
    fun refresh() {
        refreshJob?.cancel()
        _ui.update { it.copy(loading = true, error = null) }
        // 추천은 내 위치를 알 때만 따로 받음. 모르면 위치를 처음 받을 때 받음 (locationUpdated)
        loadHomeRecommended()
        refreshJob = viewModelScope.launch {
            val today = LocalDate.now(KST).toString()
            val meCall = async { apiCall { Network.api.me() } }
            val pointCall = async { apiCall { Network.api.pointSummary() } }
            val streakCall = async { apiCall { Network.api.streakRanking() } }
            val doneCall = async { apiCall { Network.api.myCompletions(from = today, to = today) } }
            val rankCall = async { apiCall { Network.api.userRanking("WEEK") } } // 화면에는 안 보이고 업적에만 씀
            val categoryCall = async { fetchCategoryNames() } // 실패하면 카테고리 꼬리표만 안 보임
            val userQuestCall = async { fetchActiveUserQuests() } // 실패하면(null) 오류 없이 전에 받은 파티 퀘스트를 그대로 둠
            val partyFrom = myLocation // 알면 근처 파티, 모르면 전체
            val partyCall = async { fetchOpenParties(partyFrom?.lat, partyFrom?.lng) } // 실패하면(null) 전에 받은 목록을 그대로 둠

            val me = meCall.await()
            val point = pointCall.await()
            val streak = streakCall.await()
            val done = doneCall.await()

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
                        HomeQuest(c.placeId, c.placeName, sub = "", "+${PHOTO_BONUS_POINT}점", done = false, deadline = deadline, category = c.category)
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
            val userQuests = userQuestCall.await()
            val parties = partyCall.await()
            done.onSuccess { doneToday = it.completions }
            _ui.update { s ->
                s.copy(
                    loading = false,
                    // 추천을 받다 실패한 문구(loadHomeRecommended)가 먼저 와 있으면 그대로 둠
                    error = listOf(me, point, streak, done).firstNotNullOfOrNull { it.exceptionOrNull() }?.message ?: s.error,
                    // 받기에 성공한 값만 바꾸고, 실패한 칸은 전에 보던 값을 그대로 둠
                    nickname = me.getOrNull()?.nickname ?: s.nickname,
                    doneCount = done.getOrNull()?.completions?.size ?: s.doneCount,
                    todayPoint = point.getOrNull()?.todayPoint ?: s.todayPoint,
                    // me가 null이면 지금 이어지는 연속 참여가 없는 것 → 0일
                    streakDays = streak.getOrNull()?.let { it.me?.streakDays ?: 0 } ?: s.streakDays,
                    photoBonus = photoBonus ?: s.photoBonus,
                    quests = questsFor(s, categoryNames ?: s.categoryNames),
                    categoryNames = categoryNames ?: s.categoryNames,
                    userQuests = userQuests ?: s.userQuests,
                    parties = parties ?: s.parties,
                    achieved = s.achieved + achieved,
                )
            }
        }
    }

    /**
     * 카드의 "추천 퀘스트" 줄을 누르면 부름. 지도 화면(MapViewModel.loadRecommended)과 같고, 기준은 내 위치.
     * 내 위치를 모르면 아무것도 안 함 (그때는 카드에 [전체 보기]가 없고 안내를 보여줌)
     */
    fun loadRecommended() {
        val from = myLocation ?: return
        sheetJob?.cancel() // 먼저 보낸 요청이 늦게 도착해서 새 결과를 덮어쓰지 않게
        _ui.update { it.copy(showRecommended = true, recommended = null, recommendedError = null) }
        sheetJob = viewModelScope.launch {
            apiCall { Network.api.recommendedPlaces(from.lat, from.lng) }
                .onSuccess { data -> _ui.update { it.copy(recommended = data.sections) } }
                .onFailure { e -> _ui.update { it.copy(recommendedError = e.message) } }
        }
    }

    fun closeRecommended() = _ui.update { it.copy(showRecommended = false) }

    /** 축하 창을 닫음 */
    fun celebrated() = _ui.update { it.copy(achieved = emptyList()) }
}

/**
 *   onOpenMap      : [지도에서 퀘스트 찾기] → 지도 탭
 *   onPlaceClick   : 추천·사진 보너스 줄, 추천 목록 시트의 줄, 퀘스트 뽑기 결과의 [자세히 보기] → 지도 탭에서 그 장소의 상세 시트를 엶
 *   onPlaceGuide   : 진행 중인 퀘스트의 혼자 퀘스트 줄(카드와 [전체 보기] 시트), 퀘스트 뽑기 결과의 [퀘스트 수락]
 *                    → 지도 탭에서 그 장소의 길잡이 카드를 엶
 *   onPlaceComplete: 진행 중인 퀘스트의 [도착 완료] → 지도 탭에서 그 장소를 열면서 도착 인증까지 함
 *   onOpenUserQuests: 파티 퀘스트 카드의 제목 줄·버튼 → 파티 퀘스트 목록 (ui/userquest/)
 *   onOpenUserQuest : 진행 중인 퀘스트의 파티 줄, 파티 퀘스트 카드의 파티 줄 → 그 파티 퀘스트 상세
 */
@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
fun HomeScreen(
    onOpenMap: () -> Unit,
    onPlaceClick: (placeId: Long) -> Unit,
    onPlaceGuide: (placeId: Long) -> Unit,
    onPlaceComplete: (placeId: Long) -> Unit,
    onOpenUserQuests: () -> Unit = {},
    onOpenUserQuest: (id: Long) -> Unit = {},
    vm: HomeViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val accepted by QuestStore.accepted.collectAsStateWithLifecycle()
    // 내 주변 추천을 받고, 진행 중인 퀘스트에 도착했는지 보려고 내 위치를 받음. 위치 권한은 지도 탭에서만 요청함.
    // 추천은 대략적인 위치만 허용돼도 받지만, 도착 판정은 정확한 위치(precise)로만 함. 위치를 모르면 거리 없이 보여줌
    var locationRetry by remember { mutableIntStateOf(0) } // [다시 시도]를 누르면 올려서 위치를 처음부터 다시 받음
    val myLocation = rememberMyLocation(locationRetry)
    val quests = questProgresses(accepted, myLocation.precise)
    ArrivalVibration(quests) // 도착하면 진동
    val scope = rememberCoroutineScope() // 추천 목록 시트에서 장소를 누를 때 씀 (아래)
    // 진행 중인 퀘스트: 혼자 퀘스트와 내 파티 퀘스트를 한 목록으로 (순서는 UserQuestHomeRows.kt)
    val today = LocalDate.now(KST)
    val inProgress = remember(quests, ui.userQuests, today) { homeProgressRows(quests, ui.userQuests, today) }
    var showInProgress by rememberSaveable { mutableStateOf(false) } // 진행 중인 퀘스트 [전체 보기] 시트 (추천 시트와 따로)
    var giveUp by remember { mutableStateOf<AcceptedQuest?>(null) } // 밀거나 꾹 눌러서 포기 확인 창을 띄운 퀘스트 (ui/guide/QuestGiveUp.kt)
    val openUserQuest = resumedOnly(onOpenUserQuest) // 연타해도 파티 퀘스트 상세가 두 겹 쌓이지 않게

    // 홈 탭이 그려질 때마다 새로 불러옴 (지도에서 인증하고 돌아오면 바로 반영됨). 추천은 그때 알고 있는 내 위치로 받음
    LaunchedEffect(Unit) { vm.refresh() }
    // 위치가 올 때마다 알려줌. 추천은 처음 알게 됐을 때와 멀리(500m 넘게) 이동했을 때만 다시 받음 (locationUpdated)
    LaunchedEffect(myLocation.location) { myLocation.location?.let(vm::locationUpdated) }
    // 내 위치 상태. 추천 퀘스트 카드와 퀘스트 뽑기 시트가 같은 안내를 보여줌
    val card = recommendCard(ui.locationKnown, myLocation.coarse, myLocation.gpsOn, myLocation.timedOut)
    var showDraw by rememberSaveable { mutableStateOf(false) } // 퀘스트 뽑기 시트 (ui/draw/)

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1) 인사. 시작 화면과 같은 하늘색 + 마스코트. 그 아래 카드 전체 폭에 [지도에서 퀘스트 찾기] + [퀘스트 뽑기].
            // 버튼을 인사 옆 칸에 두면 360dp 폰에서 두 버튼이 넘쳐서 카드 아래 줄로 내림
            Surface(shape = MaterialTheme.shapes.medium, color = BbolSky, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(CARD_H_PADDING), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            // 닉네임을 받기 전에도 두 줄이라 받은 뒤에 카드 높이가 바뀌지 않음
                            if (ui.nickname.isEmpty()) "오늘도 뽈뽈\n다녀볼까요?" else "${ui.nickname}님,\n오늘도 뽈뽈 다녀볼까요?",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        PawMascot(Modifier.size(96.dp))
                    }
                    // 버튼 안 여백을 줄이고, 그래도 넘치면 글자를 줄여서 한 줄로 (OneLineText)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenMap,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) { OneLineText("지도에서 퀘스트 찾기") }
                        // 퀘스트 뽑기: 흰 바탕 + 보라 테두리 (하늘색 카드 위에서 보이게)
                        OutlinedButton(
                            onClick = { showDraw = true },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_dice), contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            OneLineText("퀘스트 뽑기")
                        }
                    }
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

            // 3) 사진 보너스 대기. 누르면 지도에서 그 장소가 열리고, 거기서 [사진 올리기]를 누름.
            // 진행 중인 퀘스트·파티 퀘스트·추천 퀘스트가 이어 붙게 그 위로 올림 (마감이 1시간이라 위에 있어야 놓치지 않음)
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

            // 4) 진행 중인 퀘스트. 혼자 퀘스트는 누르면 지도에서 그 장소의 길잡이 카드가 열리고, 도착해 있으면 [도착 완료]가 생김.
            // 파티 퀘스트는 누르면 그 상세. 앞의 3줄만 보이고 더 있으면 [전체 보기]로 시트에서 전부 보임
            if (inProgress.isNotEmpty()) {
                MyPageCard {
                    Column(Modifier.padding(bottom = 6.dp)) {
                        val more = inProgress.size > HOME_PROGRESS_LIMIT
                        if (more) {
                            Box(Modifier.clickable { showInProgress = true }) {
                                CardHeader(title = progressCardTitle(inProgress.size), action = "전체 보기", onAction = { showInProgress = true })
                            }
                        } else {
                            CardHeader(title = progressCardTitle(inProgress.size))
                        }
                        inProgress.take(HOME_PROGRESS_LIMIT).forEach { row ->
                            key(row.rowKey) { // 한 줄이 빠지면 다음 줄이 그 줄의 밀린 상태를 물려받지 않게
                                InProgressRow(
                                    row,
                                    today,
                                    CARD_H_PADDING,
                                    onPlaceGuide,
                                    onPlaceComplete,
                                    openUserQuest,
                                    rowColor = MaterialTheme.colorScheme.surfaceContainerLowest, // MyPageCard 바탕
                                    asking = giveUp?.placeId,
                                    onGiveUp = { giveUp = it },
                                )
                            }
                        }
                    }
                }
            }

            // 5) 파티 퀘스트: 모집 중인 파티 2줄과 [코드로 참여]·[파티 만들기]. 제목 줄은 파티 목록, 파티 줄은 그 상세 (ui/userquest/)
            UserQuestHomeCard(open = ui.parties, mine = ui.userQuests, onOpenList = onOpenUserQuests, onOpenQuest = openUserQuest)

            // 6) 추천 퀘스트. 앞의 2줄만 보이고, 제목 줄 어디를 눌러도 추천 목록 시트가 올라옴.
            // 내 위치를 모르면 추천을 받을 기준이 없어서 [전체 보기] 대신 그 이유에 맞는 안내를 보여줌 (card는 위에서 정함)
            MyPageCard {
                Column(Modifier.padding(bottom = 6.dp)) {
                    if (card == RecommendCard.READY) {
                        Box(Modifier.clickable(onClick = vm::loadRecommended)) {
                            CardHeader(title = "추천 퀘스트", action = "전체 보기", onAction = vm::loadRecommended)
                        }
                    } else {
                        CardHeader(title = "추천 퀘스트")
                    }
                    when (card) {
                        RecommendCard.READY -> Unit
                        // 권한 요청은 지도 탭이 하므로 지도 탭으로 보냄
                        RecommendCard.NEED_PERMISSION -> LocationGuide("위치를 허용하면 내 주변 추천 퀘스트를 보여줘요", "지도에서 허용", onOpenMap)
                        // 알림창에서 위치를 켜면 화면이 다시 보이지 않을 수 있어서(resume 안 됨) 다시 확인하는 버튼을 둠
                        RecommendCard.GPS_OFF -> LocationGuide("휴대폰 위치(GPS)를 켜면 내 주변 추천을 보여줘요", "다시 확인") { locationRetry++ }
                        RecommendCard.NOT_FOUND -> LocationGuide("내 위치를 찾지 못했어요", "다시 시도") { locationRetry++ }
                        RecommendCard.FINDING -> FindingLocation()
                    }
                    ui.quests.take(RECOMMEND_ROWS).forEach { HomeQuestRow(it, onPlaceClick) } // 안 간 곳 먼저, 그다음 오늘 인증한 곳
                    // 불러오는 중이거나 내 위치를 모를 때는 안내 문구를 숨김 (잠깐 깜빡이지 않게)
                    if (ui.quests.isEmpty() && ui.locationKnown && !ui.loading && !ui.recommendLoading && ui.error == null) {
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
            RecommendedSheet(ui.recommended, ui.recommendedError, ui.categoryNames, myLocation.location, accepted.map { it.placeId }) { placeId ->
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

    // 시트에서 마지막 줄까지 포기하면 빈 시트가 남지 않게 닫음
    val noneInProgress = inProgress.isEmpty()
    LaunchedEffect(noneInProgress) { if (noneInProgress) showInProgress = false }

    if (showInProgress) {
        // 시트를 닫고 한 번 그려진 뒤에 넘어감 (추천 목록 시트와 같은 이유)
        val closeThen = { go: () -> Unit ->
            scope.launch {
                showInProgress = false
                withFrameNanos { }
                go()
            }
            Unit
        }
        ModalBottomSheet(onDismissRequest = { showInProgress = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                Text(
                    progressCardTitle(inProgress.size),
                    Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.headlineMedium,
                )
                inProgress.forEach { row ->
                    key(row.rowKey) {
                        InProgressRow(
                            row,
                            today,
                            horizontalPadding = 24.dp,
                            onPlaceGuide = { placeId -> closeThen { onPlaceGuide(placeId) } },
                            onPlaceComplete = { placeId -> closeThen { onPlaceComplete(placeId) } },
                            onOpenUserQuest = { id -> closeThen { openUserQuest(id) } },
                            rowColor = BottomSheetDefaults.ContainerColor,
                            asking = giveUp?.placeId,
                            onGiveUp = { giveUp = it }, // 시트는 그대로 두고 그 위에 확인 창
                        )
                    }
                }
            }
        }
    }

    if (showDraw) {
        // 시트를 닫고 한 번 그려진 뒤에 넘어감 (추천 목록 시트와 같은 이유)
        val closeDrawThen = { go: () -> Unit ->
            scope.launch {
                showDraw = false
                withFrameNanos { }
                go()
            }
            Unit
        }
        // 고르기·연출·결과가 한 시트에서 바뀌어서, 반만 펼친 상태 없이 내용 높이만큼 바로 펼침
        ModalBottomSheet(
            onDismissRequest = { showDraw = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            QuestDrawSheet(
                card = card,
                location = myLocation.location,
                categoryNames = ui.categoryNames,
                onAllowOnMap = { closeDrawThen(onOpenMap) }, // 위치 권한은 지도 탭이 요청함
                onRetryLocation = { locationRetry++ },
                onAcceptPlace = { placeId -> closeDrawThen { onPlaceGuide(placeId) } }, // 지도 탭에서 그 장소의 길잡이 카드를 엶
                onOpenPlace = { placeId -> closeDrawThen { onPlaceClick(placeId) } }, // 지도 탭에서 그 장소의 상세 시트를 엶
            )
        }
    }

    // 진행 중인 퀘스트 포기 확인 창. 포기하면 진행 중에서 빠짐 (지도 상세 시트의 [퀘스트 포기]와 같음)
    giveUp?.let { quest ->
        GiveUpDialog(
            name = quest.name,
            onConfirm = {
                QuestStore.remove(quest.placeId)
                giveUp = null
            },
            onDismiss = { giveUp = null },
        )
    }

    if (ui.achieved.isNotEmpty()) Celebration("업적 달성!", ui.achieved, vm::celebrated)
}

/** 한 줄에 안 들어가면 글자를 줄여서 한 줄로. 작은 폰에서 홈 맨 위 버튼 글자가 두 줄이 되지 않게 */
@Composable
private fun OneLineText(text: String) {
    val style = LocalTextStyle.current // 버튼 안이면 labelLarge
    BasicText(
        text,
        style = style.copy(color = LocalContentColor.current),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

/**
 * 진행 중인 퀘스트 한 줄. 두 종류가 섞여 보여서 모든 줄에 종류 꼬리표: 혼자 퀘스트는 "개인", 파티 퀘스트는 "파티" (UserQuestHomeRows.kt).
 * 혼자 퀘스트 줄을 누르면 길잡이(onPlaceGuide), 파티 퀘스트 줄을 누르면 그 파티 상세(onOpenUserQuest).
 * 혼자 퀘스트 줄은 왼쪽으로 밀거나 꾹 누르면 포기 확인 창(onGiveUp). rowColor = 줄 바탕색(밀 때 뒤의 빨간 바탕을 가림),
 * asking = 지금 확인 창을 띄운 퀘스트의 장소 id (그 줄은 창이 닫힐 때까지 밀린 채로 둠)
 */
@Composable
private fun InProgressRow(
    row: HomeProgressRow,
    today: LocalDate,
    horizontalPadding: Dp,
    onPlaceGuide: (placeId: Long) -> Unit,
    onPlaceComplete: (placeId: Long) -> Unit,
    onOpenUserQuest: (id: Long) -> Unit,
    rowColor: Color,
    asking: Long?,
    onGiveUp: (AcceptedQuest) -> Unit,
) = when (row) {
    is HomeProgressRow.Solo -> {
        val progress = row.progress
        val quest = progress.quest
        SwipeToGiveUp(rowColor, asking = asking == quest.placeId, onSwiped = { onGiveUp(quest) }) {
            ProgressQuestRow(
                kind = ProgressKind.PERSONAL,
                name = quest.name,
                sub = questStatus(progress), // "여기서 350m", "도착했어요!"
                trailing = "${quest.expectedPoint}점",
                onClick = { onPlaceGuide(quest.placeId) },
                horizontalPadding = horizontalPadding,
                category = quest.category, // 왼쪽 아이콘 색 (PlaceIcon)
                action = if (progress.arrived) ({ ArriveButton(onClick = { onPlaceComplete(quest.placeId) }) }) else null,
                onLongClick = { onGiveUp(quest) },
            )
        }
    }
    is HomeProgressRow.Together ->
        UserQuestProgressRow(row.quest, today, onClick = { onOpenUserQuest(row.quest.userQuestId) }, horizontalPadding = horizontalPadding)
}

/** 내 위치를 몰라서 추천을 못 보여줄 때 추천 카드에 보여주는 안내 한 줄과 버튼. 퀘스트 뽑기 시트(ui/draw/)도 같은 안내를 씀 */
@Composable
internal fun LocationGuide(message: String, action: String, onAction: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = CARD_H_PADDING, end = CARD_H_PADDING - 12.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(
        message,
        Modifier.weight(1f),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    TextButton(onClick = onAction) { Text(action) }
}

/** 위치 권한이 있고 기기 위치도 켜져 있는데 내 위치를 아직 못 받았을 때 추천 카드(와 퀘스트 뽑기 시트)에 보여줌 */
@Composable
internal fun FindingLocation() = Row(
    Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    Text("내 위치를 찾고 있어요", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun HomeQuestRow(quest: HomeQuest, onPlaceClick: (placeId: Long) -> Unit) = QuestRow(
    name = quest.name,
    sub = quest.sub,
    trailing = quest.trailing,
    onClick = { onPlaceClick(quest.placeId) },
    tags = quest.tags,
    done = quest.done,
    horizontalPadding = CARD_H_PADDING,
    category = quest.category, // 왼쪽 아이콘 색
)

/** 한 줄에 안 들어가면 글자를 줄여서 한 줄로. 홈 맨 위 버튼과 오늘 카드 숫자 칸(StatCell)이 씀 */
@Composable
private fun OneLineText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current, // 버튼 안이면 labelLarge
    color: Color = LocalContentColor.current,
    textAlign: TextAlign? = null,
) {
    BasicText(
        text,
        modifier,
        style = style.copy(color = color, textAlign = textAlign ?: style.textAlign),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

/** 숫자 칸 하나: 위에 이름(흐리게), 아래 값(굵게). 둘 다 칸 가운데 정렬. */
@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        OneLineText(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        OneLineText(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}