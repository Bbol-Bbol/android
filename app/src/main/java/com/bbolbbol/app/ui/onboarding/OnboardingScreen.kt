package com.bbolbbol.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// 화면 하나 = UiState + ViewModel + Screen. (LoginScreen.kt와 같은 모양)
// 한 화면에서 아래로 이어짐:
//   들어오면   GET /users/me          loginType == KAKAO 이고 첫 온보딩(onboardingCompleted=false)이면 닉네임 입력칸을 보여줌
//             GET /place-categories  관심 카테고리 칩 목록
//   [시작하기] PATCH /users/me/onboarding → 지도
//   [다른 계정으로 로그인] POST /auth/logout → 저장된 토큰 삭제 → AppNavHost가 시작 화면으로 보냄
// 연령대·성별은 서버에서 첫 온보딩 필수값이지만, 화면에서는 선택으로 두고 안 고르면 UNDISCLOSED(선택 안 함)로 보냄
//   → "선택 안 함" 칩은 따로 두지 않음. 아무것도 안 고른 상태(null) 하나만 UNDISCLOSED가 됨.
//     고른 칩을 다시 누르면 그 "안 고른 상태"로 돌아가는 것뿐이라 보내는 값의 경로는 하나임.

/** api-docs 규칙: 2~10자 한글·영문·숫자 */
private val NICKNAME_REGEX = Regex("^[가-힣a-zA-Z0-9]{2,10}$")
private const val MAX_INTERESTS = 3
private const val UNDISCLOSED = "UNDISCLOSED"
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

data class OnboardingUiState(
    val initialLoading: Boolean = true, // 내 정보·카테고리를 처음 불러오는 중
    val loadError: String? = null, // 처음 불러오기 실패. [다시 시도] 버튼을 보여줌
    // 닉네임 입력칸을 보여줄지. 서버 OnboardingService의 takesNickname과 같은 기준:
    //   firstTime(onboardingCompleted == false) && loginType == KAKAO
    // 이메일 가입자는 서버가 nickname을 받지 않고 무시하므로(값이 와도 버림) 칸을 보여주지 않음.
    // (예: 시드 계정 demo2는 닉네임만 비어 있는 EMAIL 계정 → 칸이 안 보이는 게 맞음)
    val needsNickname: Boolean = false,
    val nickname: String = "",
    val nicknameError: String? = null,
    val ageGroup: String? = null, // null이면 UNDISCLOSED로 보냄
    val gender: String? = null, // null이면 UNDISCLOSED로 보냄
    val categories: List<Category> = emptyList(),
    val interests: List<String> = emptyList(), // 고른 카테고리 코드, 최대 3개
    val loading: Boolean = false, // 저장 중
    val switchingAccount: Boolean = false, // [다른 계정으로 로그인] 처리 중 (버튼 중복 클릭 막기)
    val error: String? = null,
) {
    val isNicknameFormatValid get() = NICKNAME_REGEX.matches(nickname)
    val canSubmit get() = !initialLoading && loadError == null && (!needsNickname || isNicknameFormatValid)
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
                    categories = categories.getOrNull()?.categories ?: state.categories,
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

    fun onNicknameChange(value: String) =
        _ui.update { it.copy(nickname = value, nicknameError = null, error = null) }

    /** 같은 칩을 다시 누르면 선택 해제 */
    fun onAgeGroupSelect(value: String) =
        _ui.update { it.copy(ageGroup = if (it.ageGroup == value) null else value, error = null) }

    fun onGenderSelect(value: String) =
        _ui.update { it.copy(gender = if (it.gender == value) null else value, error = null) }

    /** 이미 3개면 새로 고르지 않음 (화면에서도 나머지 칩을 비활성화함) */
    fun toggleInterest(code: String) = _ui.update {
        when {
            code in it.interests -> it.copy(interests = it.interests - code, error = null)
            it.interests.size >= MAX_INTERESTS -> it
            else -> it.copy(interests = it.interests + code, error = null)
        }
    }

    fun submit(onSuccess: () -> Unit) {
        val state = _ui.value
        if (!state.canSubmit) return

        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val request = OnboardingRequest(
                nickname = state.nickname.takeIf { state.needsNickname }, // 이메일 가입자는 보내지 않음(null이면 JSON에서 빠짐)
                ageGroup = state.ageGroup ?: UNDISCLOSED,
                gender = state.gender ?: UNDISCLOSED,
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
    private fun handleSubmitError(e: Throwable) {
        when ((e as? ApiException)?.code) {
            "USER4092" -> _ui.update { it.copy(nicknameError = "이미 사용 중인 닉네임이에요.") }
            "USER4001" -> _ui.update { it.copy(nicknameError = "쓸 수 없는 단어가 들어 있어요.") }
            else -> _ui.update { it.copy(error = e.message) }
        }
    }
}

/**
 * 온보딩 화면.
 * @param suggestedNickname 카카오 로그인 응답의 추천 닉네임. 있으면 닉네임 칸에 미리 채움 (없으면 null)
 * @param onDone 온보딩 저장 성공 시 호출 → 지도로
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
        Text("반가워요!", style = MaterialTheme.typography.headlineMedium)
        Text(
            "몇 가지만 알려주시면 뽈뽈을 시작할 수 있어요.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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

            else -> OnboardingForm(ui, vm, onDone)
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

@Composable
private fun OnboardingForm(ui: OnboardingUiState, vm: OnboardingViewModel, onDone: () -> Unit) {
    if (ui.needsNickname) {
        SectionTitle("닉네임")
        val formatInvalid = ui.nickname.isNotEmpty() && !ui.isNicknameFormatValid
        OutlinedTextField(
            value = ui.nickname,
            onValueChange = vm::onNicknameChange,
            label = { Text("닉네임") },
            singleLine = true,
            isError = ui.nicknameError != null || formatInvalid,
            supportingText = {
                Text(
                    ui.nicknameError
                        ?: if (formatInvalid) "2~10자 한글·영문·숫자만 쓸 수 있어요." else "2~10자 한글·영문·숫자",
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    // "선택 안 함" 칩 없이: 안 고르면 UNDISCLOSED로 보내고, 고른 칩을 다시 누르면 해제됨
    SectionTitle("연령대", "선택 · 다시 누르면 해제")
    ChipGroup(options = AGE_GROUPS, isSelected = { it == ui.ageGroup }, onClick = vm::onAgeGroupSelect)

    SectionTitle("성별", "선택 · 다시 누르면 해제")
    ChipGroup(options = GENDERS, isSelected = { it == ui.gender }, onClick = vm::onGenderSelect)

    SectionTitle("관심 카테고리", "최대 ${MAX_INTERESTS}개 · ${ui.interests.size}/${MAX_INTERESTS}")
    val full = ui.interests.size >= MAX_INTERESTS
    ChipGroup(
        options = ui.categories.map { it.code to it.name },
        isSelected = { it in ui.interests },
        isEnabled = { it in ui.interests || !full },
        onClick = vm::toggleInterest,
    )

    ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = { vm.submit(onDone) },
        enabled = !ui.loading && ui.canSubmit,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Text(if (ui.loading) "저장 중..." else "시작하기")
    }
}

@Composable
private fun SectionTitle(title: String, hint: String? = null) {
    Text(
        text = if (hint != null) "$title  ·  $hint" else title,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** (서버 값, 화면 문구) 목록을 칩으로 줄바꿈해서 늘어놓음 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(
    options: List<Pair<String, String>>,
    isSelected: (String) -> Boolean,
    onClick: (String) -> Unit,
    isEnabled: (String) -> Boolean = { true },
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = isSelected(value),
                onClick = { onClick(value) },
                enabled = isEnabled(value),
                label = { Text(label) },
            )
        }
    }
}
