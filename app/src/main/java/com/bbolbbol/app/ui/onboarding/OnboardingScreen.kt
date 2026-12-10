package com.bbolbbol.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Category
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.OnboardingRequest
import com.bbolbbol.app.data.TokenStore
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.mypage.ChipGroup
import com.bbolbbol.app.ui.mypage.CompactCardHeader
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.theme.CategoryColors
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.PillTextField
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// 화면 하나 = UiState + ViewModel + Screen. (LoginScreen.kt와 같은 모양)
// 온보딩을 두 단계로 나눔. 단계는 UiState.step 하나로만 바뀌고, 화면(라우트)은 그대로 하나임:
//   들어오면   GET /users/me          loginType == KAKAO 이고 첫 온보딩(onboardingCompleted=false)이면 닉네임 입력칸을 보여줌
//             GET /place-categories  2단계에 보여줄 관심 카테고리 목록 (기간 한정 행사는 뺌: interestOptions)
//   1단계 (PROFILE)   닉네임(카카오 첫 가입만) · 성별 · 연령대  →  [다음]  (성별·연령대 둘 다 골라야 켜짐)
//   2단계 (INTERESTS) 관심 카테고리 2열 타일 (최대 3개)       →  [시작하기] (1개 이상 골라야 켜짐)
//                     [시작하기] = PATCH /users/me/onboarding 한 번 → 홈
//                     (1단계에서 [다음]을 눌러도 서버에는 아무것도 보내지 않음. 마지막에 한꺼번에 보냄)
//   2단계에서 뒤로 가기(시스템 뒤로 또는 [이전])  → 1단계로 돌아감. 고른 값은 그대로 남아 있음
//   [다른 계정으로 로그인] POST /auth/logout → 저장된 토큰 삭제 → AppNavHost가 시작 화면으로 보냄
// 성별·연령대는 이제 반드시 골라야 하므로 UNDISCLOSED(선택 안 함)는 보내지 않음.

/** api-docs 규칙: 2~10자 한글·영문·숫자 */
private val NICKNAME_REGEX = Regex("^[가-힣a-zA-Z0-9]{2,10}$")
private const val MAX_INTERESTS = 3

/** 관심 카테고리로 고를 수 없는 카테고리: 기간 한정 행사 (ui/map/QuestEvent.kt의 EVENT_CATEGORY와 같은 코드) */
private const val INTEREST_EXCLUDED = "EVENT"

/**
 * 관심 카테고리로 고를 수 있는 카테고리인지. 기간 한정 행사(EVENT)만 뺌 (온보딩 2단계 타일, 개인정보 관리의 관심 카테고리 칩).
 * 행사를 관심사로 고르면 홈의 관심사 구역이 기간 한정 행사로만 채워지고 관심사 코스(ui/course/)는 만들어지지 않아서 고르는 목록에서 숨김.
 * 서버(GET /place-categories, PATCH /users/me/onboarding)는 그대로 행사를 주고받음: 앱에서 고르는 목록만 바뀜.
 * 지도 위 카테고리 버튼이나 활동 일지·한줄평의 카테고리 이름처럼 보여 주기만 하는 곳에는 행사가 그대로 나옴
 */
internal fun isInterestOption(code: String): Boolean = code != INTEREST_EXCLUDED

/** 서버가 준 카테고리 목록에서 관심 카테고리로 고를 수 있는 것만 남김 (서버 순서 그대로) */
internal fun interestOptions(categories: List<Category>): List<Category> = categories.filter { isInterestOption(it.code) }

/**
 * 저장돼 있던 관심 카테고리에서 이제 고를 수 없는 것(행사)을 뺌 (개인정보 관리 SettingScreen.kt).
 * 전에 행사를 골라 둔 사용자: 칩 목록에 행사가 없어서 그대로 두면 "고른 수 3/3"인데 켜진 칩은 2개이고, 행사를 끌 칩이 없어 다른 것도 못 고름.
 * 빼고 나면 보이는 칩과 고른 수가 맞고, [프로필 저장]을 누르면 행사 없이 저장됨. 행사만 골라 뒀으면 빈 목록 → 하나를 골라야 저장할 수 있음
 */
internal fun selectableInterests(saved: List<String>): List<String> = saved.filter(::isInterestOption)

/**
 * 2단계 관심 카테고리 타일의 높이. 가로는 한 줄을 두 타일이 반씩 나눠 가지므로 화면 너비에 따라 정해짐.
 * 타일 크기를 바꾸려면 이 값만 고치면 됨 (아이콘·여백이 이 높이에 비례해서 따라감)
 */
private val TILE_HEIGHT = 100.dp

/** 타일 사이 간격 (가로·세로 같음) */
private val TILE_GAP = 10.dp

/** MeResponse.loginType 값 (EMAIL 또는 KAKAO). 서버 LoginType enum 이름 그대로 */
private const val LOGIN_TYPE_KAKAO = "KAKAO"

private val AGE_GROUPS = listOf(
    "TEENS" to "10대",
    "TWENTIES" to "20대",
    "THIRTIES" to "30대",
    "FORTIES" to "40대",
    "FIFTIES_PLUS" to "50대 이상",
)

private val GENDERS = listOf(
    "MALE" to "남성",
    "FEMALE" to "여성",
)

/** 온보딩 단계. PROFILE(성별·연령대) → INTERESTS(관심 카테고리) 순서로 넘어감 */
enum class OnboardingStep { PROFILE, INTERESTS }

data class OnboardingUiState(
    val initialLoading: Boolean = true, // 내 정보·카테고리를 처음 불러오는 중
    val loadError: String? = null, // 처음 불러오기 실패. [다시 시도] 버튼을 보여줌
    val step: OnboardingStep = OnboardingStep.PROFILE, // 지금 보여주는 단계
    // 닉네임 입력칸을 보여줄지. 서버 OnboardingService의 takesNickname과 같은 기준:
    //   firstTime(onboardingCompleted == false) && loginType == KAKAO
    // 이메일 가입자는 서버가 nickname을 받지 않고 무시하므로(값이 와도 버림) 칸을 보여주지 않음.
    // (예: 시드 계정 demo2는 닉네임만 비어 있는 EMAIL 계정 → 칸이 안 보이는 게 맞음)
    val needsNickname: Boolean = false,
    val nickname: String = "",
    val nicknameError: String? = null,
    val checkedNickname: String? = null, // 중복 확인을 통과한 닉네임. 입력이 이것과 다르면 다시 확인해야 함
    val checkingNickname: Boolean = false, // [중복 확인] 서버 응답 기다리는 중 (버튼 중복 클릭 막기)
    val ageGroup: String? = null, // 아직 안 골랐으면 null. 1단계 [다음]을 누르려면 꼭 골라야 함
    val gender: String? = null, // 아직 안 골랐으면 null. 1단계 [다음]을 누르려면 꼭 골라야 함
    val categories: List<Category> = emptyList(),
    val interests: List<String> = emptyList(), // 고른 카테고리 코드, 1~3개
    val loading: Boolean = false, // 저장 중
    val switchingAccount: Boolean = false, // [다른 계정으로 로그인] 처리 중 (버튼 중복 클릭 막기)
    val error: String? = null,
) {
    val isNicknameFormatValid get() = NICKNAME_REGEX.matches(nickname)

    /** 지금 입력한 닉네임이 [중복 확인]을 통과했는지. 확인 뒤 한 글자라도 바꾸면 false가 됨 (SignUpScreen.kt와 같음) */
    val isNicknameChecked get() = checkedNickname != null && checkedNickname == nickname

    /**
     * 1단계 [다음]: 불러오기가 끝났고, (카카오 첫 가입이면 닉네임 [중복 확인]을 통과했고) 성별·연령대를 둘 다 골랐을 때.
     * 예전에는 형식(2~10자)만 봐서 중복·금칙어 닉네임도 2단계로 넘어갔음 → 이제 서버 확인을 통과해야 넘어감
     */
    val canGoNext
        get() = !initialLoading && loadError == null &&
                (!needsNickname || isNicknameChecked) &&
                ageGroup != null && gender != null

    /** 2단계 [시작하기]: 1단계 조건을 그대로 만족하고 관심 카테고리를 1개 이상 골랐을 때 */
    val canSubmit get() = canGoNext && interests.isNotEmpty()
}

class OnboardingViewModel : ViewModel() {
    private val _ui = MutableStateFlow(OnboardingUiState())
    val ui = _ui.asStateFlow()

    init {
        viewModelScope.launch { TokenStore.setOnboardingPending(true) }
        load()
    }

    /** 내 정보(가입 방식·온보딩 여부)와 카테고리 목록을 동시에 불러옴. 실패하면 [다시 시도]에서 또 부름 */
    fun load() {
        _ui.update { it.copy(initialLoading = true, loadError = null) }
        viewModelScope.launch {
            val meCall = async { apiCall { Network.api.me() } }
            val categoriesCall = async { apiCall { Network.api.placeCategories() } }
            val me = meCall.await()
            val categories = categoriesCall.await()

            val failure = me.exceptionOrNull() ?: categories.exceptionOrNull()
            _ui.update { state ->
                state.copy(
                    initialLoading = false,
                    loadError = failure?.message,
                    // 서버 기준과 같게: 카카오 가입자의 첫 온보딩일 때만 닉네임을 받음
                    needsNickname = me.getOrNull()
                        ?.let { it.loginType == LOGIN_TYPE_KAKAO && !it.onboardingCompleted }
                        ?: state.needsNickname,
                    // 관심 카테고리로 고를 수 없는 것(기간 한정 행사)은 타일 목록에서 뺌
                    categories = categories.getOrNull()?.categories?.let(::interestOptions) ?: state.categories,
                )
            }
        }
    }

    /**
     * 카카오 로그인 응답의 suggestedNickname(카카오 닉네임을 규칙에 맞게 다듬은 추천값)을 닉네임 칸에 미리 채움.
     * - 사용자가 이미 뭔가 입력했으면 덮어쓰지 않음 (화면 회전 등으로 다시 불려도 안전)
     * - null이면(추천값 없음, 앱을 다시 켜서 온보딩부터 시작한 경우 등) 아무것도 안 함
     * - 이메일 가입자는 닉네임 칸이 안 보이고 submit에서도 보내지 않으므로 채워져 있어도 영향 없음
     */
    fun prefillNickname(suggested: String?) {
        if (suggested.isNullOrBlank()) return
        _ui.update { if (it.nickname.isEmpty()) it.copy(nickname = suggested) else it }
    }

    // 입력이 바뀌면 checkedNickname과 달라져서 isNicknameChecked가 저절로 false → 다시 [중복 확인]을 눌러야 함
    fun onNicknameChange(value: String) =
        _ui.update { it.copy(nickname = value, nicknameError = null, error = null) }

    /**
     * [중복 확인]. GET /auth/nickname-availability 로 중복·금칙어·형식을 한 번에 확인함 (SignUpScreen.kt의 checkNickname과 같음)
     * - available = true  → checkedNickname에 기억 → [다음]이 켜짐
     * - available = false → reason을 화면 문구로 바꿔서 입력창 아래에 빨간 글자로 보여줌
     */
    fun checkNickname() {
        val nickname = _ui.value.nickname
        _ui.update { it.copy(checkingNickname = true, nicknameError = null) }
        viewModelScope.launch {
            apiCall { Network.api.nicknameAvailability(nickname) }
                .onSuccess { res ->
                    _ui.update {
                        when {
                            it.nickname != nickname -> it // 확인하는 사이 입력이 바뀜. 결과는 버림
                            res.available -> it.copy(checkedNickname = nickname)
                            else -> it.copy(nicknameError = nicknameReasonMessage(res.reason))
                        }
                    }
                }
                .onFailure { e -> _ui.update { it.copy(nicknameError = e.message) } }
            _ui.update { it.copy(checkingNickname = false) }
        }
    }

    /** 중복 확인 API의 reason(명세서 값)을 화면 문구로 바꿈. 문구는 회원가입 화면과 같음 */
    private fun nicknameReasonMessage(reason: String?) = when (reason) {
        "INVALID_FORMAT" -> "2~10자 한글·영문·숫자만 쓸 수 있어요."
        "FORBIDDEN_WORD" -> "쓸 수 없는 단어가 들어 있어요."
        "DUPLICATED" -> "이미 사용 중인 닉네임이에요."
        else -> "쓸 수 없는 닉네임이에요."
    }

    /**
     * 성별·연령대는 필수라서 한 번 고르면 해제되지 않음 (SettingScreen.kt와 같은 방식).
     * 같은 칩을 다시 눌러도 그대로이고, 다른 칩을 눌러야만 바뀜 → 라디오 버튼처럼 동작
     */
    fun onAgeGroupSelect(value: String) =
        _ui.update { it.copy(ageGroup = value, error = null) }

    fun onGenderSelect(value: String) =
        _ui.update { it.copy(gender = value, error = null) }

    /** 1단계 → 2단계. 조건이 안 맞으면(버튼이 꺼져 있을 때 등) 아무것도 안 함. 서버 호출 없음 */
    fun goNext() = _ui.update {
        if (it.canGoNext) it.copy(step = OnboardingStep.INTERESTS, error = null) else it
    }

    /** 2단계 → 1단계. 저장 중에는 돌아가지 않음. 고른 관심 카테고리는 지우지 않고 남겨 둠 */
    fun goBack() = _ui.update {
        if (it.loading) it else it.copy(step = OnboardingStep.PROFILE, error = null)
    }

    /** 이미 3개면 새로 고르지 않음 (화면에서도 나머지 줄을 흐리게 하고 못 누르게 함) */
    fun toggleInterest(code: String) = _ui.update {
        when {
            code in it.interests -> it.copy(interests = it.interests - code, error = null)
            it.interests.size >= MAX_INTERESTS -> it
            else -> it.copy(interests = it.interests + code, error = null)
        }
    }

    /** 2단계 [시작하기]. 두 단계에서 모은 값을 PATCH /users/me/onboarding 한 번으로 보냄 */
    fun submit(onSuccess: () -> Unit) {
        val state = _ui.value
        if (!state.canSubmit) return
        // canSubmit 안에 ageGroup != null, gender != null 검사가 있지만, 컴파일러가 그걸 모르니 여기서 한 번 더 꺼냄
        val ageGroup = state.ageGroup ?: return
        val gender = state.gender ?: return

        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val request = OnboardingRequest(
                nickname = state.nickname.takeIf { state.needsNickname }, // 이메일 가입자는 보내지 않음(null이면 JSON에서 빠짐)
                ageGroup = ageGroup,
                gender = gender,
                interests = state.interests,
            )
            apiCall { Network.api.saveOnboarding(request) }
                .onSuccess { res ->
                    if (res.onboardingCompleted) {
                        TokenStore.setOnboardingPending(false)
                        onSuccess()
                    } else {
                        _ui.update { it.copy(error = "저장하지 못했어요. 다시 시도해 주세요.") }
                    }
                }
                .onFailure(::handleSubmitError)
            _ui.update { it.copy(loading = false) }
        }
    }

    /**
     * [다른 계정으로 로그인]. 온보딩 전 계정은 앱을 켤 때마다 온보딩으로 오기 때문에, 여기서 나갈 길을 만들어 둠.
     * SettingViewModel.logout()과 같은 방식:
     *   1) POST /auth/logout 으로 서버의 refresh token을 지움 (실패해도 무시. 기기에서는 무조건 로그아웃돼야 하니까)
     *   2) TokenStore.clear()로 토큰과 "온보딩 중" 표시를 모두 지움
     *      → AppNavHost가 isLoggedIn == false를 보고 시작 화면으로 보냄 (온보딩은 로그아웃 상태 화면 목록에 없음)
     * 온보딩은 저장하지 않았으므로 서버에는 온보딩 전 상태로 남고, 이 계정으로 다시 로그인하면 또 온보딩부터 시작함.
     */
    fun switchAccount() {
        if (_ui.value.switchingAccount) return
        _ui.update { it.copy(switchingAccount = true) }
        viewModelScope.launch {
            runCatching { Network.api.logout() }
            TokenStore.clear()
        }
    }

    // 서버 문구는 명세서 말투라 닉네임 관련 코드만 화면용 문구로 바꿈. 나머지는 서버 문구 그대로
    // 닉네임 오류는 1단계에 있는 칸이라, 2단계에서 저장하다 걸리면 1단계로 되돌려서 칸 아래에 보여줌
    private fun handleSubmitError(e: Throwable) {
        when ((e as? ApiException)?.code) {
            // 중복 확인 뒤에 누가 먼저 그 닉네임을 쓴 경우 등 → 확인 기록을 지워서 다시 [중복 확인]을 누르게 함
            "USER4092" -> _ui.update {
                it.copy(
                    nicknameError = "이미 사용 중인 닉네임이에요.",
                    checkedNickname = null,
                    step = OnboardingStep.PROFILE
                )
            }

            "USER4001" -> _ui.update {
                it.copy(
                    nicknameError = "쓸 수 없는 단어가 들어 있어요.",
                    checkedNickname = null,
                    step = OnboardingStep.PROFILE
                )
            }

            else -> _ui.update { it.copy(error = e.message) }
        }
    }
}

/**
 * 온보딩 화면. 1단계(성별·연령대)와 2단계(관심 카테고리)를 ui.step에 따라 바꿔 보여줌.
 * @param suggestedNickname 카카오 로그인 응답의 추천 닉네임. 있으면 닉네임 칸에 미리 채움 (없으면 null)
 * @param onDone 온보딩 저장 성공 시 호출 → 홈으로
 */
@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    suggestedNickname: String? = null,
    vm: OnboardingViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // 처음 한 번만 추천 닉네임을 넣어 봄 (이미 입력값이 있으면 VM에서 무시)
    LaunchedEffect(suggestedNickname) { vm.prefillNickname(suggestedNickname) }
    // 2단계에서 시스템 뒤로 가기를 누르면 앱을 나가지 않고 1단계로 돌아감. 1단계에서는 원래 동작 그대로
    BackHandler(enabled = ui.step == OnboardingStep.INTERESTS) { vm.goBack() }
    // loadError를 지역 변수로 받아 두면 when 안에서 스마트 캐스트돼서 !! 없이 쓸 수 있음
    val loadError = ui.loadError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 몇 단계인지 위에 작게 보여줌 (예: 1 / 2)
        Text(
            "${ui.step.ordinal + 1} / ${OnboardingStep.entries.size}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        // 단계마다 제목·설명이 다름
        when (ui.step) {
            OnboardingStep.PROFILE -> {
                Text("반가워요!", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "몇 가지만 알려주시면 뽈뽈을 시작할 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OnboardingStep.INTERESTS -> {
                Text("어떤 장소를 좋아하나요?", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "최대 ${MAX_INTERESTS}개까지 고를 수 있어요. 마이페이지에서 언제든 바꿀 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            ui.initialLoading -> CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 48.dp),
            )

            loadError != null -> {
                Text(loadError, color = MaterialTheme.colorScheme.error)
                Button(onClick = vm::load, modifier = Modifier.fillMaxWidth()) { Text("다시 시도") }
            }

            ui.step == OnboardingStep.PROFILE -> ProfileStep(ui, vm)
            else -> InterestsStep(ui, vm, onDone)
        }

        // 온보딩 화면에서 나갈 수 있는 유일한 길. 불러오기에 실패했을 때도 나갈 수 있도록 when 밖(항상 보이는 자리)에 둠
        TextButton(
            onClick = vm::switchAccount,
            enabled = !ui.switchingAccount && !ui.loading,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text("다른 계정으로 로그인")
        }
    }
}

/** 1단계: 닉네임(카카오 첫 가입만) · 성별 · 연령대 → [다음] */
@Composable
private fun ProfileStep(ui: OnboardingUiState, vm: OnboardingViewModel) {
    // 성별·연령대는 설정 화면(개인정보 관리)과 같은 모양: 항목마다 흰 카드(MyPageCard) 하나 + 제목 줄(CompactCardHeader) + 칩
    // MyPageCard·CompactCardHeader·ChipGroup은 ui/mypage/MyPageCommon.kt 것을 그대로 가져다 씀

    // 닉네임 (카카오 첫 가입만). 회원가입 화면(SignUpScreen.kt)과 같은 모양:
    //   [흰 알약 입력창 ............][중복 확인]
    // 바탕(연하늘) 위에 흰 입력창이라 카드 없이도 잘 보이고, "닉네임" 라벨이 입력창 안에 있어서 제목 줄도 필요 없음
    if (ui.needsNickname) {
        val formatInvalid = ui.nickname.isNotEmpty() && !ui.isNicknameFormatValid
        // 입력창 아래 안내 문구: (문구, 빨간 글자인지, 보라 글자인지). 위에서부터 먼저 맞는 것 하나만 보여줌
        val (nicknameHint, hintIsError, hintIsOk) = when {
            ui.nicknameError != null -> Triple(
                ui.nicknameError,
                true,
                false
            ) // 서버가 알려준 문제 (중복·금칙어 등)
            formatInvalid -> Triple("2~10자 한글·영문·숫자만 쓸 수 있어요.", true, false)
            ui.isNicknameChecked -> Triple("사용할 수 있는 닉네임이에요.", false, true)
            ui.isNicknameFormatValid -> Triple("중복 확인을 해 주세요.", false, false)
            else -> Triple("2~10자 한글·영문·숫자", false, false)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top, // 입력창 아래 안내 문구가 있어도 버튼은 입력창 높이에 맞춰 위쪽에 붙음
        ) {
            PillTextField(
                value = ui.nickname,
                onValueChange = vm::onNicknameChange,
                label = { Text("닉네임") },
                singleLine = true,
                isError = hintIsError,
                supportingText = {
                    Text(
                        nicknameHint,
                        color = if (hintIsOk) MaterialTheme.colorScheme.primary else Color.Unspecified,
                    )
                },
                modifier = Modifier.weight(1f), // 버튼 자리를 빼고 남은 폭을 다 씀
            )
            // 형식이 맞고, 아직 확인 안 했고, 확인 중이 아닐 때만 누를 수 있음
            OutlinedButton(
                onClick = vm::checkNickname,
                enabled = !ui.checkingNickname && ui.isNicknameFormatValid && !ui.isNicknameChecked,
                modifier = Modifier.height(56.dp), // 입력창(56dp)과 같은 높이
            ) {
                Text(if (ui.checkingNickname) "확인 중" else "중복 확인")
            }
        }
    }

    // 성별·연령대는 둘 다 골라야 [다음]이 켜짐.
    // 성별: 흰 카드 하나. 제목 줄 오른쪽에 흐린 글자로 "필수"
    MyPageCard {
        Column {
            CompactCardHeader(
                title = "성별",
                trailing = "필수",
                trailingStyle = MaterialTheme.typography.labelSmall
            )
            ChipGroup(
                options = GENDERS,
                isSelected = { it == ui.gender },
                onClick = vm::onGenderSelect
            )
        }
    }

    // 연령대: 흰 카드 하나
    MyPageCard {
        Column {
            CompactCardHeader(
                title = "연령대",
                trailing = "필수",
                trailingStyle = MaterialTheme.typography.labelSmall
            )
            ChipGroup(
                options = AGE_GROUPS,
                isSelected = { it == ui.ageGroup },
                onClick = vm::onAgeGroupSelect
            )
        }
    }

    ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = vm::goNext,
        enabled = ui.canGoNext,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Text("다음")
    }
}

/**
 * 2단계: 관심 카테고리를 2열 타일로 보여줌 (참고 이미지의 단축어 위젯 모양).
 *   ┌──────────────┐ ┌──────────────┐
 *   │            ✓ │ │              │
 *   │      🐾      │ │      🐾      │   ← 높이 TILE_HEIGHT 고정, 가운데 큰 아이콘
 *   │     카페     │ │     공원     │   ← 아래에 작은 이름
 *   └──────────────┘ └──────────────┘   가로는 두 타일이 줄을 반씩 나눔
 * - 서버(GET /place-categories)가 주는 카테고리를 두 개씩 묶어 한 줄에 놓음. 8개면 4줄
 * - 가로: 두 타일이 줄 너비를 반씩 나눔(weight). 세로: 맨 위 TILE_HEIGHT로 고정
 * - 아이콘·여백은 TILE_HEIGHT에 비례해서 따라감 (글씨는 labelLarge 고정)
 * - 아이콘은 지도 핀 가운데에 그려지는 것과 같은 발바닥(theme/Paw.kt의 PawIcon)
 * - 바깥 Column이 이미 스크롤되므로 LazyVerticalGrid 대신 chunked(2) + Row로 그림
 *   (스크롤되는 Column 안에 Lazy 목록을 넣으면 높이를 못 정해서 오류가 남)
 */
@Composable
private fun InterestsStep(ui: OnboardingUiState, vm: OnboardingViewModel, onDone: () -> Unit) {
    SectionTitle("관심 카테고리", "${ui.interests.size}/${MAX_INTERESTS}")
    val full = ui.interests.size >= MAX_INTERESTS

    // 두 개씩 묶어 한 줄(Row)에 놓음. 각 타일은 weight(1f)로 줄 너비를 반씩 나눠 가져서 오른쪽 빈 공간이 없음.
    // 높이는 TILE_HEIGHT로 고정 → 가로로 긴 직사각형 타일이 됨
    Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
        ui.categories.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                pair.forEach { category ->
                    CategoryTile(
                        category = category,
                        // 지도 마커와 같은 카테고리 색 (theme/Color.kt의 CategoryColors).
                        // 표에 없는 새 카테고리가 서버에서 오면 앱 주 색으로 대신 칠함
                        color = CategoryColors[category.code] ?: MaterialTheme.colorScheme.primary,
                        selected = category.code in ui.interests,
                        // 3개를 다 골랐으면 안 고른 타일은 흐리게 하고 못 누르게 함 (고른 타일은 눌러서 해제 가능)
                        enabled = !ui.loading && (category.code in ui.interests || !full),
                        onClick = { vm.toggleInterest(category.code) },
                        modifier = Modifier.weight(1f), // 두 칸이 같은 너비
                    )
                }
                // 카테고리 수가 홀수면 마지막 줄 오른쪽을 빈 칸으로 채워서 왼쪽 타일이 반 너비를 유지하게 함
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1단계로 돌아가는 버튼. 시스템 뒤로 가기와 같은 동작
        TextButton(onClick = vm::goBack, enabled = !ui.loading) { Text("이전") }
        Button(
            onClick = { vm.submit(onDone) },
            enabled = !ui.loading && ui.canSubmit,
            modifier = Modifier.weight(1f),
        ) {
            Text(if (ui.loading) "저장 중..." else "시작하기")
        }
    }
}

/**
 * 관심 카테고리 타일 하나. 타일 전체를 눌러서 고르거나 해제함.
 * 크기: 높이는 TILE_HEIGHT 고정, 가로는 부르는 쪽(InterestsStep)의 weight(1f)로 정해짐.
 *       아이콘은 높이의 45%, 여백은 높이의 10%로 같이 따라감
 * 모양: 다른 화면 카드와 같은 MaterialTheme.shapes.medium (theme/Shape.kt, 20dp)
 * 안쪽: 가운데에 큰 발바닥 아이콘, 그 아래에 작은 글씨로 이름. 고르면 오른쪽 위 모서리에 체크
 * 색: color = 지도 마커와 같은 카테고리 색
 *   고른 타일    바탕을 카테고리 색으로 꽉 채우고, 아이콘·이름·체크는 흰색 (참고 이미지의 단축어 위젯처럼)
 *   안 고른 타일 바탕은 카테고리 색을 옅게(18%), 아이콘은 카테고리 색, 이름은 기본 글자색
 */
@Composable
private fun CategoryTile(
    category: Category,
    color: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // RoundedCornerShape(..)를 직접 적지 않고 테마에서 꺼냄 (Shape.kt 규칙)
    val shape = MaterialTheme.shapes.medium
    // 타일 높이에 비례해서 정함 → TILE_HEIGHT만 바꿔도 안쪽이 같은 비율로 맞춰짐
    val iconSize = TILE_HEIGHT * 0.45f
    val innerPadding = TILE_HEIGHT * 0.1f
    val background = if (selected) color else color.copy(alpha = 0.18f)
    val iconTint = if (selected) Color.White else color
    val textColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    // Box 하나에 두 가지를 겹쳐 그림: 가운데 [아이콘 + 이름] 묶음, 오른쪽 위 [체크]
    Box(
        modifier = modifier
            .height(TILE_HEIGHT) // 세로만 고정. 가로는 modifier로 받은 weight(1f)가 정함
            .alpha(if (enabled) 1f else 0.4f) // 3개를 다 골라서 못 누르는 타일은 흐리게
            .clip(shape) // 눌렀을 때 물결 효과도 둥근 모서리 안에서만 보이게
            .background(background, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(innerPadding),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // 지도 핀 가운데와 같은 발바닥 (theme/Paw.kt의 PawIcon). 타일 높이의 45% 크기로
            Icon(
                PawIcon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = iconTint
            )
            // 이름은 아이콘 아래에 글씨로
            Text(
                category.name,
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis, // 이름이 길어도 한 줄로, 넘치면 … 처리
            )
        }
        // 고른 타일에만 오른쪽 위에 흰 체크 표시 (안 고르면 아무것도 안 그림)
        if (selected) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = "선택됨",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, hint: String? = null) {
    Text(
        text = if (hint != null) "$title  ·  $hint" else title,
        style = MaterialTheme.typography.titleMedium, // 섹션 제목 16sp로 통일 (설정의 카드 제목과 같은 크기)
        modifier = Modifier.padding(top = 8.dp),
    )
}
