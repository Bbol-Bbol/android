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
import androidx.compose.runtime.Composable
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
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.bbolbbol.app.data.TokenStore

// 화면 하나 = UiState + ViewModel + Screen. (LoginScreen.kt와 같은 모양)
// 한 화면에서 아래로 이어짐:
//   들어오면   GET /users/me          닉네임이 null이면 카카오 가입자 → 닉네임 입력칸을 보여줌
//             GET /place-categories  관심 카테고리 칩 목록
//   [시작하기] PATCH /users/me/onboarding → 지도
// 연령대·성별은 서버에서 첫 온보딩 필수값이지만, 화면에서는 선택으로 두고 안 고르면 UNDISCLOSED(선택 안 함)로 보냄

/** api-docs 규칙: 2~10자 한글·영문·숫자 */
private val NICKNAME_REGEX = Regex("^[가-힣a-zA-Z0-9]{2,10}$")
private const val MAX_INTERESTS = 3
private const val UNDISCLOSED = "UNDISCLOSED"

private val AGE_GROUPS = listOf(
    "TEENS" to "10대",
    "TWENTIES" to "20대",
    "THIRTIES" to "30대",
    "FORTIES" to "40대",
    "FIFTIES_PLUS" to "50대 이상",
    UNDISCLOSED to "선택 안 함",
)

private val GENDERS = listOf(
    "MALE" to "남성",
    "FEMALE" to "여성",
    UNDISCLOSED to "선택 안 함",
)

data class OnboardingUiState(
    val initialLoading: Boolean = true, // 내 정보·카테고리를 처음 불러오는 중
    val loadError: String? = null, // 처음 불러오기 실패. [다시 시도] 버튼을 보여줌
    val needsNickname: Boolean = false, // 카카오 가입자(닉네임 없음)면 true
    val nickname: String = "",
    val nicknameError: String? = null,
    val ageGroup: String? = null, // null이면 UNDISCLOSED로 보냄
    val gender: String? = null, // null이면 UNDISCLOSED로 보냄
    val categories: List<Category> = emptyList(),
    val interests: List<String> = emptyList(), // 고른 카테고리 코드, 최대 3개
    val loading: Boolean = false, // 저장 중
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

    /** 내 정보(닉네임 유무)와 카테고리 목록을 동시에 불러옴. 실패하면 [다시 시도]에서 또 부름 */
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
                    needsNickname = me.getOrNull()?.let { it.nickname == null } ?: state.needsNickname,
                    categories = categories.getOrNull()?.categories ?: state.categories,
                )
            }
        }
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
                    }
                    else _ui.update { it.copy(error = "저장하지 못했어요. 다시 시도해 주세요.") }
                }
                .onFailure(::handleSubmitError)
            _ui.update { it.copy(loading = false) }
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

@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: OnboardingViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()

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

            ui.loadError != null -> {
                Text(ui.loadError!!, color = MaterialTheme.colorScheme.error)
                Button(onClick = vm::load, modifier = Modifier.fillMaxWidth()) { Text("다시 시도") }
            }

            else -> OnboardingForm(ui, vm, onDone)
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

    SectionTitle("연령대", "선택")
    ChipGroup(options = AGE_GROUPS, isSelected = { it == ui.ageGroup }, onClick = vm::onAgeGroupSelect)

    SectionTitle("성별", "선택")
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
