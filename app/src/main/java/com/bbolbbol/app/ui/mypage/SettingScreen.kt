package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.NicknameChangeRequest
import com.bbolbbol.app.data.OnboardingRequest
import com.bbolbbol.app.data.TokenStore
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.PillTextField
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// =====================================================================================
// 개인정보 관리 (마이페이지 닉네임 옆 톱니바퀴 → 이 화면)
//
//   SettingUiState  : 화면 상태 (계정 정보 + 내 프로필(성별·나이대·관심 카테고리) + 닉네임/탈퇴 다이얼로그)
//   SettingViewModel: 아래 API 호출
//   SettingScreen   : 화면 (AppNavHost의 composable<Route.Setting>에서 부름)
//
// 기능:
//   1. 닉네임 수정  PATCH  /users/me          (다이얼로그에서 입력)
//   2. 내 프로필 수정 PATCH /users/me/onboarding { ageGroup, gender, interests }
//      - 보낸 필드만 바뀌고 interests는 통째로 바뀜, 최대 3개
//      - nickname은 안 보냄 (카카오 가입자의 첫 온보딩에서만 쓰는 값. 닉네임은 1번으로 바꿈)
//      - 성별·나이대·관심 카테고리(1개 이상)는 온보딩처럼 반드시 골라야 함 (OnboardingScreen.kt의 canSubmit과 같은 조건)
//        UNDISCLOSED(선택 안 함)는 보내지 않고 칩에도 없음
//      - 한 화면에 다 보이게 프로필 카드들은 다른 카드보다 조금 작게 그림 (아래 "작은 카드" 상수들)
//   3. 로그아웃     POST   /auth/logout       → 저장된 토큰 삭제 → 시작 화면
//   4. 탈퇴        DELETE /users/me          (확인 다이얼로그) → 저장된 토큰 삭제 → 시작 화면
//
// 화면을 열 때 아래 3개를 동시에 받음:
//   GET /users/me             지금 닉네임, 이메일, 로그인 방식 → 계정 카드
//   GET /users/me/onboarding  지금 저장된 성별, 나이대, 관심 카테고리 → 칩 선택 상태
//   GET /place-categories     관심 카테고리 칩 목록 (코드, 이름)
//
// 토큰을 지우면 AppNavHost가 TokenStore.isLoggedIn 변화를 보고 알아서 시작 화면으로 보냄
// (그래서 이 화면은 로그아웃/탈퇴 뒤 이동을 직접 하지 않음).
// =====================================================================================

/** 안내 알림(닉네임을 바꿨어요 등)을 보여주는 시간. 다음에 바꿀 수 있는 날짜까지 읽을 수 있게 4초 */
private const val NOTICE_SHOW_MILLIS = 4_000L

/** api-docs 닉네임 규칙: 2~10자 한글·영문·숫자 (회원가입, 온보딩과 같은 규칙) */
private val NICKNAME_REGEX = Regex("^[가-힣a-zA-Z0-9]{2,10}$")

/** 관심 카테고리는 최대 3개 (api-docs "온보딩 저장") */
private const val MAX_INTERESTS = 3

/**
 * 예전 온보딩에서 성별/나이대를 안 고르면 저장되던 값.
 * 이제는 반드시 골라야 해서 보내지 않음. 서버에서 이 값이 오면 "안 고른 상태(null)"로 바꿔서 다시 고르게 함
 */
private const val UNDISCLOSED = "UNDISCLOSED"

/** 성별 칩 목록: MyPageCommon.kt의 GENDER_OPTIONS에서 "선택 안 함"만 뺌 (온보딩 화면의 GENDERS와 같음) */
private val REQUIRED_GENDER_OPTIONS = GENDER_OPTIONS.filter { it.first != UNDISCLOSED }

/** 나이대 칩 목록: AGE_GROUP_OPTIONS에서 "선택 안 함"만 뺌 (온보딩 화면의 AGE_GROUPS와 같음) */
private val REQUIRED_AGE_GROUP_OPTIONS = AGE_GROUP_OPTIONS.filter { it.first != UNDISCLOSED }

// ---- 작은 카드 (성별·나이대·관심 카테고리 카드만. 계정 카드와 다른 화면 카드는 MyPageCommon.kt 값 그대로) ----
// 카드 3개 + 계정 카드 + 버튼이 스크롤 없이 한 화면에 들어가도록 위아래 여백만 줄임. 좌우 여백(CARD_H_PADDING)은 그대로라
// 글자 시작선은 다른 카드와 같음. 더 줄이거나 늘리고 싶으면 이 세 값만 고치면 됨

/** 작은 카드 제목 줄 위 여백 (보통 카드는 CARD_V_PADDING = 16dp) */
private val COMPACT_HEADER_TOP: Dp = 10.dp

/** 작은 카드 제목 줄 아래(구분선 위) 여백 (보통 카드는 12dp) */
private val COMPACT_HEADER_BOTTOM: Dp = 8.dp

/** 작은 카드 칩 줄의 위아래 여백 (보통 카드는 CARD_BODY_V_PADDING = 12dp) */
private val COMPACT_BODY_V: Dp = 8.dp

/** 카드와 카드 사이 간격 (예전 화면은 16dp) */
private val CARD_GAP: Dp = 12.dp

data class SettingUiState(
    val loading: Boolean = false,
    val error: String? = null, // 불러오기 실패. 화면 가운데에 문구를 보여줌 (다시 열면 새로 받음)
    val notice: String? = null, // 위쪽에 떠 있는 안내 알림 (예: "닉네임을 바꿨어요."). 몇 초 뒤 자동으로 사라짐

    // 계정 정보 (GET /users/me)
    val nickname: String = "", // 닉네임이 없는 계정이면 빈 문자열
    val email: String? = null, // 카카오 가입자가 이메일 제공에 동의 안 했으면 null
    val loginType: String = "", // EMAIL 또는 KAKAO

    // 내 프로필 (GET /users/me/onboarding + GET /place-categories). 예전 ProfileEditUiState에 있던 값들
    val profileLoaded: Boolean = false, // 두 요청이 다 성공해야 true. false면 칩 카드를 안 그림 (빈 칩을 고르고 저장하면 안 되니까)
    val gender: String? = null, // 고르고 있는 성별 (MALE, FEMALE). null이면 아직 안 고름 → 저장 못 함
    val ageGroup: String? = null, // 고르고 있는 나이대 (TEENS ~ FIFTIES_PLUS). null이면 아직 안 고름 → 저장 못 함
    val interests: List<String> = emptyList(), // 고르고 있는 관심 카테고리 코드 (1~3개)
    val categories: List<Pair<String, String>> = emptyList(), // (코드, 이름) 전체 목록. 서버 순서 그대로
    val profileSaving: Boolean = false, // [프로필 저장] 요청 중
    val profileSaveError: String? = null, // 저장 실패 문구. [프로필 저장] 버튼 위에 보여줌

    // 닉네임 변경 다이얼로그
    val nicknameDialogOpen: Boolean = false,
    val nicknameInput: String = "",
    val nicknameError: String? = null, // 입력칸 아래 문구 (중복, 금칙어, 30일 제한 등)
    val nicknameSaving: Boolean = false,

    // 로그아웃
    val loggingOut: Boolean = false,

    // 회원 탈퇴 확인 다이얼로그
    val withdrawDialogOpen: Boolean = false,
    val withdrawing: Boolean = false,
    val withdrawError: String? = null,
) {
    /** 입력한 닉네임이 규칙에 맞는지. 맞지 않으면 [저장] 버튼을 비활성화 */
    val nicknameValid: Boolean get() = NICKNAME_REGEX.matches(nicknameInput.trim())

    /**
     * [프로필 저장]을 누를 수 있는지: 성별·나이대를 골랐고 관심 카테고리가 1개 이상일 때만
     * (온보딩 화면 OnboardingScreen.kt의 canSubmit과 같은 조건)
     */
    val canSaveProfile: Boolean
        get() = profileLoaded && !profileSaving && gender != null && ageGroup != null && interests.isNotEmpty()

    /** 저장 버튼 위에 보여줄 안내. 다 골랐으면 null */
    val profileHint: String?
        get() = when {
            gender == null || ageGroup == null -> "성별과 나이대를 골라 주세요."
            interests.isEmpty() -> "관심 카테고리를 1개 이상 골라 주세요."
            else -> null
        }
}

class SettingViewModel : ViewModel() {
    private val _ui = MutableStateFlow(SettingUiState())
    val ui = _ui.asStateFlow()

    init {
        // 이 화면은 열 때마다 새로 만들어져서(뒤로 가면 사라짐) init에서 한 번만 불러오면 됨
        load()
    }

    /**
     * 화면을 열 때(init) 부름. 서로 상관없는 요청 3개를 동시에 보냄
     *   GET /users/me, GET /users/me/onboarding, GET /place-categories
     * 하나라도 실패하면 가운데에 에러 문구. 성공한 값은 그대로 화면에 씀
     * (예: /users/me만 성공하면 계정 카드는 보이고, 칩 카드는 profileLoaded=false라 안 보임)
     */
    fun load() {
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val meCall = async { apiCall { Network.api.me() } }
            val onboardingCall = async { apiCall { Network.api.onboarding() } }
            val categoriesCall = async { fetchCategoryNames() } // 코드 → 이름, 서버 순서 그대로 (MyPageCommon.kt)
            val me = meCall.await()
            val onboarding = onboardingCall.await()
            val categories = categoriesCall.await()

            val failure = me.exceptionOrNull()
                ?: onboarding.exceptionOrNull()
                ?: categories.exceptionOrNull()

            _ui.update { s ->
                val m = me.getOrNull()
                val o = onboarding.getOrNull()
                val c = categories.getOrNull()
                s.copy(
                    loading = false,
                    error = failure?.message,
                    // 계정 카드: 받기에 성공한 값만 바꿈
                    nickname = m?.nickname ?: s.nickname,
                    email = m?.email ?: s.email,
                    loginType = m?.loginType ?: s.loginType,
                    // 내 프로필: 저장된 값 + 칩 목록이 둘 다 있어야 칩 카드를 그림
                    profileLoaded = o != null && c != null,
                    // 예전에 "선택 안 함"(UNDISCLOSED)으로 저장된 값은 안 고른 상태(null)로 바꿔서 칩이 비어 보이게 함
                    gender = o?.gender?.takeIf { it != UNDISCLOSED } ?: s.gender,
                    ageGroup = o?.ageGroup?.takeIf { it != UNDISCLOSED } ?: s.ageGroup,
                    interests = o?.interests ?: s.interests,
                    categories = c?.toList() ?: s.categories, // 칩 목록용 (코드, 이름) 쌍
                )
            }
        }
    }

    // ---------------- 1. 닉네임 수정 ----------------

    /** 다이얼로그를 열 때 지금 닉네임을 입력칸에 채워 둠 */
    fun openNicknameDialog() = _ui.update {
        it.copy(nicknameDialogOpen = true, nicknameInput = it.nickname, nicknameError = null, notice = null)
    }

    fun closeNicknameDialog() = _ui.update { it.copy(nicknameDialogOpen = false) }

    fun onNicknameInput(value: String) = _ui.update { it.copy(nicknameInput = value, nicknameError = null) }

    /**
     * PATCH /users/me { nickname }.
     * 성공하면 다이얼로그를 닫고, 응답의 nextChangeableAt(다음에 바꿀 수 있는 시각)을 안내함.
     * 형식 검사는 화면에서도 하지만(버튼 비활성화) 서버도 한 번 더 검사함.
     */
    fun saveNickname() {
        val s = _ui.value
        val input = s.nicknameInput.trim()
        if (!s.nicknameValid || s.nicknameSaving) return
        _ui.update { it.copy(nicknameSaving = true, nicknameError = null) }
        viewModelScope.launch {
            apiCall { Network.api.changeNickname(NicknameChangeRequest(input)) }
                .onSuccess { res ->
                    val next = res.nextChangeableAt?.let { " ${formatDateTime(it)}부터 다시 바꿀 수 있어요." } ?: ""
                    _ui.update {
                        it.copy(
                            nickname = res.nickname ?: input,
                            nicknameDialogOpen = false,
                            notice = "닉네임을 바꿨어요.$next",
                        )
                    }
                    showNoticeForAWhile()
                }
                .onFailure { e -> _ui.update { it.copy(nicknameError = nicknameErrorMessage(e)) } }
            _ui.update { it.copy(nicknameSaving = false) }
        }
    }

    // 안내 알림을 지우는 예약. 알림이 새로 뜨면 이전 예약은 취소하고 다시 셈
    private var noticeJob: Job? = null

    /** 안내 알림(notice)을 NOTICE_SHOW_MILLIS 동안만 보여주고 지움 (지도·마이페이지 에러 알림처럼 위에 떠 있다가 사라짐) */
    private fun showNoticeForAWhile() {
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(NOTICE_SHOW_MILLIS)
            _ui.update { it.copy(notice = null) }
        }
    }

    /**
     * 닉네임 관련 에러 코드만 화면용 문구로 바꿈 (ApiService.changeNickname 주석, API.numbers 에러 코드 표):
     *   USER4092 이미 사용 중 (지금 내 닉네임과 같은 값도 여기에 걸림)
     *   USER4001 금칙어 포함
     *   USER4002 바꾼 뒤 30일이 안 지남. data.nextChangeableAt에 바꿀 수 있는 시각이 옴
     * 나머지(네트워크 오류, 형식 오류 등)는 서버/apiCall 문구 그대로
     */
    private fun nicknameErrorMessage(e: Throwable): String? {
        val api = e as? ApiException
        return when (api?.code) {
            "USER4092" -> "이미 사용 중인 닉네임이에요."
            "USER4001" -> "쓸 수 없는 단어가 들어 있어요."
            "USER4002" -> {
                val next = runCatching {
                    api.data?.jsonObject?.get("nextChangeableAt")?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                if (next != null) "닉네임은 30일에 한 번 바꿀 수 있어요. ${formatDateTime(next)}부터 바꿀 수 있어요."
                else "닉네임은 30일에 한 번 바꿀 수 있어요."
            }
            else -> e.message
        }
    }

    // ---------------- 2. 내 프로필 수정 (예전 ProfileEditViewModel) ----------------

    /**
     * 성별·나이대는 필수라서 한 번 고르면 해제되지 않음 (라디오 버튼처럼 다른 칩을 눌러야 바뀜).
     * 같은 칩을 다시 눌러도 그대로 → 저장돼 있던 값을 실수로 비워서 저장 버튼이 꺼지는 일이 없음
     */
    fun onGenderSelect(value: String) =
        _ui.update { it.copy(gender = value, profileSaveError = null) }

    fun onAgeGroupSelect(value: String) =
        _ui.update { it.copy(ageGroup = value, profileSaveError = null) }

    /** 이미 3개면 새로 고르지 않음 (화면에서도 나머지 칩을 비활성화함) */
    fun toggleInterest(code: String) = _ui.update {
        when {
            code in it.interests -> it.copy(interests = it.interests - code, profileSaveError = null)
            it.interests.size >= MAX_INTERESTS -> it
            else -> it.copy(interests = it.interests + code, profileSaveError = null)
        }
    }

    /**
     * PATCH /users/me/onboarding { ageGroup, gender, interests }.
     * 저장 후 바로 마이페이지로 가지 않고 닉네임 변경과 같은 안내 알림("프로필을 저장했어요.")을 4초 동안 보여줌.
     * 실패하면 [프로필 저장] 버튼 위에 문구.
     */
    fun saveProfile() {
        val s = _ui.value
        if (!s.canSaveProfile) return
        // canSaveProfile 안에 null 검사가 있지만 컴파일러는 모르니 여기서 한 번 더 꺼냄 (온보딩 화면과 같은 방식)
        val gender = s.gender ?: return
        val ageGroup = s.ageGroup ?: return
        _ui.update { it.copy(profileSaving = true, profileSaveError = null, notice = null) }
        viewModelScope.launch {
            val request = OnboardingRequest(
                ageGroup = ageGroup,
                gender = gender,
                interests = s.interests,
            )
            apiCall { Network.api.saveOnboarding(request) }
                .onSuccess {
                    _ui.update { it.copy(notice = "프로필을 저장했어요.") }
                    showNoticeForAWhile()
                }
                .onFailure { e -> _ui.update { it.copy(profileSaveError = e.message) } }
            _ui.update { it.copy(profileSaving = false) }
        }
    }

    // ---------------- 3. 로그아웃 ----------------

    /**
     * POST /auth/logout 후 저장된 토큰을 지움.
     * 서버 요청이 실패해도(네트워크 등) 기기에서는 로그아웃되어야 하니까 결과와 상관없이 토큰을 지움.
     */
    fun logout() {
        if (_ui.value.loggingOut) return
        _ui.update { it.copy(loggingOut = true) }
        viewModelScope.launch {
            runCatching { Network.api.logout() }
            TokenStore.clear() // → AppNavHost가 시작 화면으로 보냄
        }
    }

    // ---------------- 4. 회원 탈퇴 ----------------

    fun openWithdrawDialog() = _ui.update { it.copy(withdrawDialogOpen = true, withdrawError = null) }

    fun closeWithdrawDialog() = _ui.update { it.copy(withdrawDialogOpen = false) }

    /**
     * DELETE /users/me. 되돌릴 수 없어서 확인 다이얼로그의 [탈퇴하기]에서만 부름.
     * 성공하면 서버가 모든 기기에서 로그아웃시키고, 앱은 저장된 토큰을 지움 → 시작 화면.
     * 실패하면 다이얼로그 안에 문구를 보여주고 그대로 둠.
     */
    fun withdraw() {
        if (_ui.value.withdrawing) return
        _ui.update { it.copy(withdrawing = true, withdrawError = null) }
        viewModelScope.launch {
            apiCall { Network.api.withdraw() }
                .onSuccess { TokenStore.clear() }
                .onFailure { e -> _ui.update { it.copy(withdrawError = e.message) } }
            _ui.update { it.copy(withdrawing = false) }
        }
    }
}

/**
 * onBack: 왼쪽 위 화살표 → 마이페이지 (마이페이지는 돌아오면 새로 불러와서 바뀐 닉네임이 바로 보임)
 */
@Composable
fun SettingScreen(
    onBack: () -> Unit,
    vm: SettingViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    SubPageLayout(
        title = "개인정보 관리",
        onBack = onBack,
        // 불러오기 실패 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에
        // (MyPageCommon.kt의 SubPageLayout). 위의 계정 카드 칸은 실패하면 "-"로 보임
        centerMessage = ui.error?.let { CenterMessage.Error(it) }, // 화면을 다시 열면 새로 받음
        // 닉네임 변경/프로필 저장 성공 안내: 인터넷 에러 알림과 같은 알약 모양으로 위쪽에 떠 있다가 4초 뒤 사라짐
        notice = ui.notice,
    ) {
        //   [계정 카드]
        //   [성별 카드] [나이대 카드] [관심 카테고리 카드] [프로필 저장]
        //   (남는 공간 weight 1f)
        //   [로그아웃][회원 탈퇴]  ← 내용이 짧으면 화면 맨 아래, 길면 내용 맨 끝
        //
        // 카드가 늘어서 작은 폰에서는 넘치니까 스크롤되게 함.
        // BoxWithConstraints로 이 영역 높이(maxHeight)를 알아내서 Column 최소 높이로 줌(heightIn(min)).
        // → 스크롤 안에서도 Spacer(weight 1f)가 "최소 높이까지 남는 공간"을 채워서 버튼이 맨 아래로 감
        //   (Compose Column은 최대 높이가 무한대이면 weight를 최소 높이 기준으로 나눔)
        BoxWithConstraints {
            val areaHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = areaHeight)
                    // bottom 24dp: 맨 아래 버튼이 화면 끝에 딱 붙지 않게.
                    // 시스템 내비게이션 바 높이는 AppNavHost의 Scaffold padding이 이미 빼 줘서 따로 안 더함
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp), // 맨 아래 여백 24 → 16dp
                verticalArrangement = Arrangement.spacedBy(CARD_GAP), // 카드 사이 12dp (예전 16dp)
            ) {
                AccountCard(ui, onEditNickname = vm::openNicknameDialog)

                // 내 프로필 칩 카드들. 두 요청(온보딩 값, 카테고리 목록)이 다 성공했을 때만 그림
                when {
                    ui.loading -> CenteredProgress()
                    ui.profileLoaded -> ProfileEditSection(ui, vm)
                }

                // 위 내용과 버튼 사이 남는 공간을 전부 차지해서 버튼을 맨 아래로 밀어 줌
                Spacer(Modifier.weight(1f))

                // 로그아웃 / 회원 탈퇴: 같은 모양의 테두리 버튼 두 개를 맨 아래 가운데에 나란히.
                // 버튼 폭은 fillMaxWidth를 빼서 글자 길이 + 좌우 여백(ACCOUNT_BUTTON_PADDING)만큼만 차지함
                Row(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AccountButton(
                        text = if (ui.loggingOut) "로그아웃 중..." else "로그아웃",
                        enabled = !ui.loggingOut,
                        onClick = vm::logout,
                    )
                    // 누르면 바로 탈퇴하지 않고 확인 다이얼로그(WithdrawDialog)를 먼저 띄움
                    AccountButton(
                        text = "회원 탈퇴",
                        onClick = vm::openWithdrawDialog,
                    )
                }
            }
        }
    }

    if (ui.nicknameDialogOpen) NicknameDialog(ui, vm)
    if (ui.withdrawDialogOpen) WithdrawDialog(ui, vm)
}

/** 로그아웃/회원 탈퇴 버튼의 글자 좌우 여백. 기본값(24dp)보다 줄여서 버튼이 글자보다 조금만 크게 */
private val ACCOUNT_BUTTON_PADDING = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

/**
 * 로그아웃, 회원 탈퇴가 같이 쓰는 버튼. 두 버튼이 똑같은 모양이 되도록 한곳에서 정의함.
 * 폭을 지정하지 않아서(fillMaxWidth 없음) 글자 길이에 맞춰 줄어듦
 */
@Composable
private fun AccountButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = ACCOUNT_BUTTON_PADDING,
    ) { Text(text, maxLines = 1) }
}

/**
 *   계정
 *   ─────────────────────────────────────────
 *   닉네임   (고정 96dp)           뽈뽈이   변경
 *   이메일                    abc@example.com
 *   로그인 방식                    이메일 로그인
 *
 * InfoRow(MyPageCommon.kt)를 써서 이름 칸 고정, 값 칸 오른쪽 정렬 한 줄 → 값 길이와 상관없이 위치 고정
 */
@Composable
private fun AccountCard(ui: SettingUiState, onEditNickname: () -> Unit) {
    MyPageCard {
        Column {
            CardHeader(title = "계정")
            Column(
                modifier = Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING), // MyPageCommon.kt
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                InfoRow(
                    "닉네임",
                    ui.nickname.ifEmpty { "-" },
                    action = "변경",
                    actionEnabled = !ui.loading, // 지금 닉네임을 받기 전에는 못 누르게
                    onAction = onEditNickname,
                )
                InfoRow("이메일", ui.email ?: "-")
                InfoRow("로그인 방식", loginTypeLabel(ui.loginType).ifEmpty { "-" })
            }
        }
    }
}

// ---------------- 내 프로필 수정 (예전 ProfileEditScreen의 화면 부분) ----------------

/**
 *   [성별 카드]          남성 / 여성 칩 (필수)
 *   [나이대 카드]        10대 ~ 50대 이상 칩 (필수)
 *   [관심 카테고리 카드]  카테고리 칩 (1~3개, 제목 줄 오른쪽에 "2/3")
 *   (저장 실패 문구 또는 "성별과 나이대를 골라 주세요" 같은 안내)
 *   [프로필 저장]  ← 다 골라야 켜짐
 *
 * 세 카드는 CompactCardHeader + 칩 터치 여백 0으로 다른 카드보다 낮게 그림 (한 화면에 다 들어가게)
 *
 * 부모 Column의 spacedBy(16dp) 간격을 그대로 쓰려고 Column으로 감싸지 않고 바로 늘어놓음
 * (이 함수는 부모 Column 안에서 불리므로 카드들이 계정 카드와 같은 간격으로 쌓임)
 */
@Composable
private fun ProfileEditSection(ui: SettingUiState, vm: SettingViewModel) {
    // 성별
    MyPageCard {
        Column {
            CompactCardHeader(title = "성별")
            ChipGroup(
                options = REQUIRED_GENDER_OPTIONS, // 남성 / 여성 ("선택 안 함" 없음)
                isSelected = { it == ui.gender },
                onClick = vm::onGenderSelect,
            )
        }
    }
    // 나이대
    MyPageCard {
        Column {
            CompactCardHeader(title = "나이대")
            ChipGroup(
                options = REQUIRED_AGE_GROUP_OPTIONS, // 10대 ~ 50대 이상 ("선택 안 함" 없음)
                isSelected = { it == ui.ageGroup },
                onClick = vm::onAgeGroupSelect,
            )
        }
    }
    // 관심 카테고리. 제목 줄 오른쪽에 "선택 수/최대" (고정 위치)
    MyPageCard {
        Column {
            CompactCardHeader(
                title = "관심 카테고리 (최대 ${MAX_INTERESTS}개)",
                trailing = "${ui.interests.size}/$MAX_INTERESTS", // 오른쪽에 "고른 수/최대"
            )
            val full = ui.interests.size >= MAX_INTERESTS
            ChipGroup(
                options = ui.categories,
                isSelected = { it in ui.interests },
                isEnabled = { it in ui.interests || !full }, // 3개 찼으면 고른 것만 누를 수 있음(해제용)
                onClick = vm::toggleInterest,
            )
        }
    }

    // 저장 실패 문구가 있으면 빨간 글자로, 아직 덜 골랐으면 흐린 안내 글자로
    // (예전에 "선택 안 함"으로 저장한 사람은 처음 열면 "성별과 나이대를 골라 주세요."가 보임)
    val hint = ui.profileHint
    when {
        ui.profileSaveError != null -> Text(ui.profileSaveError, color = MaterialTheme.colorScheme.error)
        hint != null -> Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Button(
        onClick = vm::saveProfile,
        enabled = ui.canSaveProfile, // 다 골랐고 저장 중이 아닐 때만
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (ui.profileSaving) "저장 중..." else "프로필 저장") }
}

/**
 * 작은 카드용 제목 줄 + 구분선. MyPageCommon.kt의 CardHeader와 모양은 같고 위아래 여백만 작음
 * (CardHeader는 다른 화면도 같이 써서 직접 고치지 않고 여기에 작은 버전을 따로 둠)
 *
 *   [제목 ..................... (weight 1f)][trailing (예: "2/3")]
 *   ───────────────────────────────────────────────
 *
 * trailing은 관심 카테고리의 "고른 수/최대"처럼 오른쪽 끝에 붙는 흐린 글자. 제목 칸이 weight(1f)라
 * 숫자가 바뀌어도 제목과 숫자 위치가 그대로
 */
@Composable
private fun CompactCardHeader(title: String, trailing: String? = null) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING)
                .padding(top = COMPACT_HEADER_TOP, bottom = COMPACT_HEADER_BOTTOM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                OneLineText(
                    trailing,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = CARD_H_PADDING),
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

/**
 * (서버 값, 화면 문구) 목록을 칩으로 줄바꿈해서 늘어놓음.
 * - 위아래 여백은 COMPACT_BODY_V(8dp)로 보통 카드(12dp)보다 작게
 * - LocalMinimumInteractiveComponentSize = 0: Material 칩은 기본으로 누르는 영역을 48dp 높이로 잡아서
 *   칩(32dp) 위아래에 8dp씩 빈칸이 생김. 이걸 꺼서 줄 높이를 32dp로 줄이고, 줄 사이는 verticalArrangement 6dp로 띄움
 *   (칩 사이가 6~8dp 떨어져 있어서 손가락으로 눌러도 옆 칩이 잘못 눌리지 않음)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(
    options: List<Pair<String, String>>,
    isSelected: (String) -> Boolean,
    onClick: (String) -> Unit,
    isEnabled: (String) -> Boolean = { true },
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), // 칩 줄이 넘어갈 때 줄 사이 간격
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING, vertical = COMPACT_BODY_V),
        ) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = isSelected(value),
                    onClick = { onClick(value) },
                    enabled = isEnabled(value),
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }
    }
}

/** 닉네임 변경 다이얼로그. 규칙에 안 맞으면 [저장] 비활성화 + 입력칸 아래 안내 */
@Composable
private fun NicknameDialog(ui: SettingUiState, vm: SettingViewModel) {
    AlertDialog(
        onDismissRequest = vm::closeNicknameDialog,
        title = { Text("닉네임 변경") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillTextField(
                    value = ui.nicknameInput,
                    onValueChange = vm::onNicknameInput,
                    label = { Text("새 닉네임") },
                    singleLine = true,
                    isError = ui.nicknameError != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 서버 에러가 있으면 그것을, 없으면 규칙 안내를 보여줌
                Text(
                    ui.nicknameError ?: "2~10자 한글·영문·숫자. 30일에 한 번 바꿀 수 있어요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ui.nicknameError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = vm::saveNickname,
                enabled = ui.nicknameValid && !ui.nicknameSaving,
            ) { Text(if (ui.nicknameSaving) "저장 중..." else "저장") }
        },
        dismissButton = { TextButton(onClick = vm::closeNicknameDialog) { Text("취소") } },
    )
}

/** 회원 탈퇴 확인 다이얼로그. 되돌릴 수 없다는 안내 후 [탈퇴하기]를 눌러야만 진행 */
@Composable
private fun WithdrawDialog(ui: SettingUiState, vm: SettingViewModel) {
    AlertDialog(
        onDismissRequest = { if (!ui.withdrawing) vm.closeWithdrawDialog() }, // 탈퇴 요청 중에는 바깥을 눌러도 안 닫힘
        title = { Text("정말 탈퇴할까요?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // api-docs "회원 탈퇴": 이메일·닉네임·비밀번호·연령대·성별·관심 카테고리는 바로 지우고, 모든 기기에서 로그아웃.
                // 도착 인증 기록과 포인트는 통계용으로 서버에 남음(사진·좌표는 지움). 그래서 "기록이 모두 사라진다"고 하면 틀림.
                // 탈퇴한 계정으로는 다시 로그인할 수 없으니 사용자 입장에서는 포인트와 기록을 다시 볼 수 없음
                Text("탈퇴하면 계정 정보가 바로 지워지고, 포인트와 활동 기록도 다시 볼 수 없어요. 되돌릴 수 없어요.")
                ui.withdrawError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = vm::withdraw, enabled = !ui.withdrawing) {
                Text(
                    if (ui.withdrawing) "탈퇴 중..." else "탈퇴하기",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = vm::closeWithdrawDialog, enabled = !ui.withdrawing) { Text("취소") }
        },
    )
}
