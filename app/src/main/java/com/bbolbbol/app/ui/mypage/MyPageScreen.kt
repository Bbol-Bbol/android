package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.StatsResponse
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.FloatingErrorBanner
import kotlinx.coroutines.Job
import com.bbolbbol.app.ui.theme.PawAvatar
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 마이페이지 (아래 탭 "마이")
//
// 와이어프레임 순서 (위 → 아래):
//   1) 프로필: 사진 | 닉네임 + 톱니바퀴(→ 개인정보 관리)
//      (이메일·로그인 방식은 마이페이지에서 빼고, 개인정보 관리 화면에서만 보여줌)
//   2) 포인트 카드:  포인트 ............ 1,300점 >        (→ 포인트 내역)
//   3) 내 프로필 카드: 성별 / 나이대 / 관심 카테고리, [수정하기 >] (→ 내 프로필 수정)
//   4) 내 활동 카드: 장소 이름 | +15점 | 2026.11.27, 없으면 "최근 퀘스트가 없습니다", [전체 보기 >] (→ 활동 일지)
//   5) 통계 카드: 이번 달 방문 / 포인트 / 장소 요약, [전체 보기 >] (→ 통계)
//
// 쓰는 API (ApiService.kt에 정의, api-docs 기준):
//   GET /users/me               닉네임
//   GET /users/me/points        totalPoint → 포인트 카드
//   GET /users/me/onboarding    ageGroup, gender, interests(카테고리 코드) → 내 프로필 카드
//   GET /place-categories       카테고리 코드 → 이름 (관심 카테고리를 글자로 보여주려고)
//   GET /users/me/completions   활동 일지(최신순). 앞에서 몇 개만 받아 최근 퀘스트로 씀
//   GET /users/me/stats?period=MONTH  이번 달 통계 → 통계 카드
//
// 프로필 사진은 서버에 사진 API가 없어서 지금은 발바닥 프로필(PawAvatar)만 보여줌
// (API가 생기면 ProfileHeader의 PawAvatar 자리만 바꾸면 됨)
// =====================================================================================

/** 내 활동 카드에 보여줄 최근 퀘스트 개수 */
private const val RECENT_QUEST_COUNT = 3

data class MyPageUiState(
    val loading: Boolean = false,
    val error: String? = null, // 불러오기 실패 문구. 화면 위쪽에 떠 있는 알림(FloatingErrorBanner)으로 보여줌

    // 1) 프로필 (GET /users/me)
    val nickname: String = "", // 닉네임이 없는 계정(온보딩 전 카카오 가입자)이면 빈 문자열

    // 2) 포인트 카드 (GET /users/me/points). 아직 못 받았으면 null이고 화면에는 "-"
    val totalPoint: Long? = null,

    // 3) 내 프로필 카드 (GET /users/me/onboarding). 온보딩 전이면 null / 빈 목록이고 화면에는 "-"
    val gender: String? = null, // MALE, FEMALE, UNDISCLOSED
    val ageGroup: String? = null, // TEENS, TWENTIES, ..., UNDISCLOSED
    val interests: List<String> = emptyList(), // 카테고리 코드 (최대 3개)
    val categoryNames: Map<String, String> = emptyMap(), // 코드 → 이름 (GET /place-categories)

    // 4) 내 활동 카드 (GET /users/me/completions). 인증한 적이 없으면 빈 목록
    val recentQuests: List<CompletionLogItem> = emptyList(),

    // 5) 통계 카드 (GET /users/me/stats?period=MONTH). 못 받았으면 null이고 칸마다 "-"
    val monthStats: StatsResponse? = null,
) {
    /** 관심 카테고리를 "카페, 맛집, 공원"처럼 이름으로. 이름 목록을 못 받았으면 코드 그대로. 없으면 "-" */
    val interestsText: String
        get() = if (interests.isEmpty()) "-"
        else interests.joinToString(", ") { categoryNames[it] ?: it }
}

class MyPageViewModel : ViewModel() {
    private val _ui = MutableStateFlow(MyPageUiState())
    val ui = _ui.asStateFlow()

    /**
     * 마이 탭에 들어올 때마다 부름 (하위 화면에서 돌아올 때도 → 바뀐 닉네임/프로필이 바로 보임).
     * 서로 상관없는 요청이라 모두 동시에 보냄.
     * 지금 진행 중인 불러오기. 탭을 빠르게 오가서 refresh()가 겹치면 이전 것을 취소함
     * → 늦게 온 이전 응답이 새 값을 덮어쓰지 않음 (StatsScreen.kt의 statsJob, PointHistoryScreen.kt의 historyJob과 같은 방식)
     */
    private var refreshJob: Job? = null

    fun refresh() {
        refreshJob?.cancel() // 이전 요청 취소. 안의 async 6개도 같이 취소됨
        _ui.update { it.copy(loading = true, error = null) }
        refreshJob = viewModelScope.launch {
            val meCall = async { apiCall { Network.api.me() } }
            val pointCall = async { apiCall { Network.api.pointSummary() } }
            val onboardingCall = async { apiCall { Network.api.onboarding() } }
            val categoriesCall = async { fetchCategoryNames() } // 코드 → 이름 (MyPageCommon.kt)
            // 활동 일지는 최신순이라 앞에서 몇 개만 받으면 그게 가장 최근 퀘스트
            val recentCall = async { apiCall { Network.api.completionLog(size = RECENT_QUEST_COUNT) } }
            // 이번 달(오늘이 들어 있는 달) 통계. date를 안 보내면 서버가 오늘 기준으로 계산
            val statsCall = async { apiCall { Network.api.stats("MONTH") } }

            val me = meCall.await()
            val point = pointCall.await()
            val onboarding = onboardingCall.await()
            val categories = categoriesCall.await()
            val recent = recentCall.await()
            val stats = statsCall.await()

            // 화면 핵심(프로필, 포인트, 내 프로필, 내 활동) 중 하나라도 실패하면 위쪽에 에러를 보여줌.
            // 카테고리 이름·통계는 실패해도 코드나 "-"로 대신 보여줄 수 있어서 에러로 치지 않음.
            val failure = me.exceptionOrNull()
                ?: point.exceptionOrNull()
                ?: onboarding.exceptionOrNull()
                ?: recent.exceptionOrNull()

            _ui.update { s ->
                val m = me.getOrNull()
                val o = onboarding.getOrNull()
                s.copy(
                    loading = false,
                    error = failure?.message,
                    // 받기에 성공한 값만 바꾸고, 실패한 칸은 전에 보던 값을 그대로 둠
                    nickname = m?.nickname ?: s.nickname,
                    totalPoint = point.getOrNull()?.totalPoint ?: s.totalPoint,
                    gender = o?.gender ?: s.gender,
                    ageGroup = o?.ageGroup ?: s.ageGroup,
                    interests = o?.interests ?: s.interests,
                    categoryNames = categories.getOrNull() ?: s.categoryNames,
                    // 성공했으면 빈 목록(= 인증한 적 없음)도 그대로 반영해야 "최근 퀘스트가 없습니다"가 나옴
                    recentQuests = recent.getOrNull()?.completions?.take(RECENT_QUEST_COUNT) ?: s.recentQuests,
                    monthStats = stats.getOrNull() ?: s.monthStats,
                )
            }
        }
    }
}

/**
 * 누르면 다른 화면으로 가는 곳들. 실제 이동은 AppNavHost가 함
 *   onOpenPersonalInfo: 닉네임 옆 톱니바퀴 → 개인정보 관리 (닉네임 수정, 로그아웃, 탈퇴)
 *   onOpenPointHistory: 포인트 카드 → 포인트 내역
 *   onOpenProfileEdit : 내 프로필 [수정하기 >] → 내 프로필 수정 (성별, 나이대, 관심 카테고리)
 *   onOpenActivityLog : 내 활동 [전체 보기 >] → 활동 일지
 *   onOpenStats       : 통계 [전체 보기 >] → 통계
 */
@Composable
fun MyPageScreen(
    onOpenPersonalInfo: () -> Unit,
    onOpenPointHistory: () -> Unit,
    onOpenProfileEdit: () -> Unit,
    onOpenActivityLog: () -> Unit,
    onOpenStats: () -> Unit,
    vm: MyPageViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    // 이 화면이 그려질 때마다(탭 이동, 하위 화면에서 돌아옴) 새로 불러옴
    LaunchedEffect(Unit) { vm.refresh() }

    // Box로 겹쳐 그림: 아래층 = 카드들(스크롤), 위층 = 에러 알림(화면 위쪽 가운데에 떠 있음).
    // 예전에는 에러 문구가 카드들 사이(Column 안)에 끼어 있어서, 인터넷이 끊겨 문구가 생길 때마다
    // 그 높이만큼 아래 카드들이 밀려 내려갔음. 지도 화면(MapScreen.kt)의 "인터넷 연결을 확인해 주세요" 알림처럼
    // 카드 위에 띄우면 문구가 생기고 사라져도 카드 위치는 그대로임
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()) // 작은 폰에서도 통계 카드까지 내려갈 수 있게
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProfileHeader(ui, onOpenPersonalInfo = onOpenPersonalInfo)
            PointCard(ui.totalPoint, onClick = onOpenPointHistory)
            ProfileCard(ui, onEdit = onOpenProfileEdit)
            ActivityCard(ui, onSeeAll = onOpenActivityLog)
            StatsCard(ui.monthStats, onSeeAll = onOpenStats)
        }

        // 불러오기 실패 알림 (MyPageCommon.kt의 FloatingErrorBanner, 알약 모양. 글자 크기는 지도 화면 알림과 같음).
        // 다시 시도 버튼은 없음: 마이 탭에 다시 들어오면 위의 LaunchedEffect가 새로 불러옴.
        // 스크롤 Column 밖에 있어서 카드를 내려도 알림은 항상 화면 위쪽에 보임
        ui.error?.let {
            FloatingErrorBanner(
                it,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 12.dp, end = 12.dp, top = 68.dp, bottom = 12.dp),
            )
        }
    }
}

// ---------------- 1) 프로필 ----------------

/** 프로필 사진 동그라미 크기 */
private val PROFILE_PHOTO_SIZE = 88.dp

/** 톱니바퀴 버튼 크기. 고정이라 닉네임 길이와 상관없이 항상 같은 자리(오른쪽 끝)에 있음 */
private val SETTINGS_BUTTON_SIZE = 40.dp

/**
 *   (사진)  [닉네임][⚙]
 *     ↑ 사진, 닉네임, 톱니바퀴를 "한 Row"에 넣고 CenterVertically
 *       → 셋의 세로 가운데가 모두 사진의 가운데 선에 맞음
 *
 * - ★ 닉네임과 톱니바퀴는 안쪽 Row로 한 덩어리로 묶고 offset으로 조금 위로 올림
 *   (사진은 바깥 Row에 그대로 있어서 안 움직임. 눈으로 볼 때 사진보다 살짝 위에 있는 게 더 자연스러워서)
 * - 톱니바퀴는 닉네임 바로 옆에 붙음 (닉네임 칸은 weight(1f, fill = false))
 *   닉네임이 아주 길면 닉네임만 ...으로 줄고 톱니바퀴는 항상 보임
 */
@Composable
private fun ProfileHeader(ui: MyPageUiState, onOpenPersonalInfo: () -> Unit) {
    // 닉네임 글자: titleLarge(22sp)보다 조금 크게 headlineSmall(24sp).
    // centeredText(MyPageCommon.kt): 글자 위아래 여백을 잘라서 글자 모양이 사진·톱니바퀴의 가운데 선에 오게 함
    val nicknameStyle = centeredText(MaterialTheme.typography.headlineSmall)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically, // 사진, 닉네임, 톱니바퀴 모두 같은 가운데 선
    ) {
        // 프로필 사진 자리: 파스텔 동그라미 안의 발바닥 (ui/theme/Theme.kt의 PawAvatar).
        // 랭킹 화면의 프로필 동그라미와 같은 모양이라 앱 전체가 같은 그림으로 보임.
        // 바탕색은 BbolPastels[0](연하늘), 발바닥 크기는 PawAvatar가 동그라미의 55%로 알아서 맞춤.
        // 사진 API가 생기면 여기를 Image로 바꾸면 됨
        PawAvatar(BbolPastels[0], PROFILE_PHOTO_SIZE)
        Spacer(Modifier.width(16.dp))

        // ★ 닉네임 + 톱니바퀴 덩어리
        // - weight(1f): 사진 옆에 남는 폭을 이 덩어리가 전부 받음
        //   → 안쪽의 weight(1f, fill = false) 규칙(긴 닉네임은 ...으로 줄고 톱니바퀴는 항상 보임)이 그대로 작동
        // - offset(y = 음수): 그리는 위치만 위로 옮김. 줄 높이와 사진 위치는 안 바뀜
        //   더 올리려면 숫자를 키우면 됨 (-3.dp, -4.dp ...)
        Row(
            modifier = Modifier
                .weight(1f)
                .offset(y = (-10).dp),
            verticalAlignment = Alignment.CenterVertically, // 닉네임과 톱니바퀴끼리 같은 가운데 선
        ) {
            val noNickname = ui.nickname.isEmpty()
            OneLineText(
                when {
                    !noNickname -> ui.nickname
                    ui.loading -> "" // 불러오는 중에는 비워 둠 ("닉네임 없음"이 잠깐 깜빡이지 않게)
                    else -> "닉네임 없음"
                },
                style = nicknameStyle,
                color = if (noNickname) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                // fill = false: 닉네임 글자 길이만큼만 차지해서 톱니바퀴가 닉네임 바로 옆에 붙음.
                // 그래도 weight가 있어서 닉네임이 아주 길면 남는 폭 안에서 ...으로 줄고, 톱니바퀴는 화면 밖으로 안 밀려남
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(4.dp)) // 닉네임과 톱니바퀴 사이 간격 (IconButton 자체 여백이 있어서 조금만)

            IconButton(onClick = onOpenPersonalInfo, modifier = Modifier.size(SETTINGS_BUTTON_SIZE)) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "개인정보 관리",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

// ---------------- 2) 포인트 카드 ----------------

/**
 *   [포인트 ................. (weight 1f)][1,300점 (오른쪽 정렬)][>]
 *
 * 값은 화살표 바로 앞, 오른쪽 끝에 붙어 있어서 자릿수가 늘어도 오른쪽 끝선이 그대로임.
 * 카드 전체를 누르면 포인트 내역으로 감
 */
@Composable
private fun PointCard(totalPoint: Long?, onClick: () -> Unit) {
    MyPageCard(onClick = onClick) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), // 제목 줄 없는 카드 (MyPageCommon.kt)
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText(
                "포인트",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            OneLineText(
                totalPoint?.let { formatPoint(it) } ?: "-", // 1300 → "1,300점" (MyPageCommon.kt)
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.End,
            )
            Spacer(Modifier.width(4.dp))
            Chevron()
        }
    }
}

// ---------------- 3) 내 프로필 카드 ----------------

/**
 *   내 프로필                         수정하기 >
 *   ─────────────────────────────────────────
 *   성별        (고정 96dp)                여성
 *   나이대                                 20대
 *   관심 카테고리                  카페, 맛집, 공원
 *
 * 온보딩에서 고른 값. [수정하기 >]를 누르면 내 프로필 수정 화면으로 감
 */
@Composable
private fun ProfileCard(ui: MyPageUiState, onEdit: () -> Unit) {
    MyPageCard {
        Column {
            CardHeader(title = "내 프로필", action = "수정하기", onAction = onEdit)
            Column(
                modifier = Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING), // 제목 줄과 같은 좌우선
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoRow("성별", genderLabel(ui.gender))
                InfoRow("나이대", ageGroupLabel(ui.ageGroup))
                InfoRow("관심 카테고리", ui.interestsText)
            }
        }
    }
}

// ---------------- 4) 내 활동 카드 ----------------

/** 내 활동 줄에서 장소 이름과 점수 사이 간격 */
private val QUEST_NAME_POINT_GAP = 12.dp

/** 내 활동 줄의 날짜 칸 고정 폭 ("2026.11.27"이 들어가는 폭) */
private val QUEST_DATE_WIDTH = 84.dp

/**
 *   내 활동                           전체 보기 >
 *   ─────────────────────────────────────────
 *   [장소 이름][12dp][+15점] ......(빈 공간)...... [2026.11.27 (84dp)]
 *
 * 최근 퀘스트가 없으면 가운데에 "최근 퀘스트가 없습니다".
 * 점수는 장소 이름 바로 뒤(12dp 띄움)에 붙어서, 이름 길이에 따라 줄마다 점수 위치가 달라짐.
 * 날짜는 고정 폭 + 오른쪽 정렬이라 줄마다 오른쪽 끝선이 같음
 */
@Composable
private fun ActivityCard(ui: MyPageUiState, onSeeAll: () -> Unit) {
    MyPageCard {
        Column {
            CardHeader(title = "내 활동", action = "전체 보기", onAction = onSeeAll)
            Column(
                modifier = Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING), // 제목 줄과 같은 좌우선
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    ui.recentQuests.isNotEmpty() -> ui.recentQuests.forEach { RecentQuestRow(it) }
                    // 불러오는 중에는 안내 문구를 숨김 (잠깐 "없습니다"가 깜빡이지 않게)
                    !ui.loading -> OneLineText(
                        "최근 퀘스트가 없습니다",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

/** 최근 퀘스트 한 줄. 점수는 이 방문으로 받은 합계(기본 + 사진 보너스 = earnedPoint) */
@Composable
private fun RecentQuestRow(quest: CompletionLogItem) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 왼쪽 덩어리 [장소 이름][간격][점수]: 날짜 칸을 뺀 남는 폭을 다 차지함 (weight 1f, fill = true).
        // 덩어리 안에서 왼쪽부터 채워서, 점수가 장소 이름 바로 뒤에 붙음
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            // 장소 이름: 글자 길이만큼만 차지 (fill = false). 너무 길면 점수 자리를 남기고 ...으로 줄어듦
            OneLineText(
                quest.placeName,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(QUEST_NAME_POINT_GAP)) // 장소 이름과 점수 사이 간격
            // 점수: 글자 길이만큼. weight가 없어서 이름이 길어도 줄어들지 않고 항상 다 보임
            OneLineText(
                formatPointGain(quest.earnedPoint), // "+15점" (MyPageCommon.kt)
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        // 날짜: 고정 폭, 오른쪽 정렬 → 카드 오른쪽 끝선(제목 줄의 ">"와 같은 선)에 맞음
        OneLineText(
            formatDateOnly(quest.completedAt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(QUEST_DATE_WIDTH),
        )
    }
}

// ---------------- 5) 통계 카드 ----------------

/**
 *   통계                              전체 보기 >
 *   ─────────────────────────────────────────
 *        방문          포인트          장소        ← 이번 달
 *        12회          150점           8곳
 *
 * 세 칸이 모두 weight(1f)라 폭이 똑같이 나뉘고, 칸 안에서 가운데 정렬 → 숫자 자릿수가 바뀌어도
 * 칸의 가운데 위치는 그대로. 이번 달 통계를 못 받았으면 숫자 대신 "-"
 */
@Composable
private fun StatsCard(stats: StatsResponse?, onSeeAll: () -> Unit) {
    MyPageCard {
        Column {
            CardHeader(title = "통계", action = "전체 보기", onAction = onSeeAll)
            Column(Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING)) {
                OneLineText(
                    "이번 달",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    StatCell("방문", stats?.let { "%,d회".format(it.completionCount) } ?: "-", Modifier.weight(1f))
                    StatCell("포인트", stats?.let { formatPoint(it.totalPoint) } ?: "-", Modifier.weight(1f))
                    StatCell("장소", stats?.let { "%,d곳".format(it.placeCount) } ?: "-", Modifier.weight(1f))
                }
            }
        }
    }
}

/** 통계 카드의 한 칸: 위에 이름(흐리게), 아래 값(굵게). 둘 다 칸 가운데 정렬. 홈 화면(HomeScreen.kt)도 같이 씀 */
@Composable
internal fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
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
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
