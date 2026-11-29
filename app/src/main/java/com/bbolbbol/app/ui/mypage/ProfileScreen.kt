package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.OnboardingRequest
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 내 프로필 수정 (마이페이지 "내 프로필" 카드의 [수정하기 >] → 이 화면)
//
//   ProfileEditUiState  : 화면 상태 (고르고 있는 성별·나이대·관심 카테고리)
//   ProfileEditViewModel: 아래 API 호출
//   ProfileEditScreen   : 화면 (AppNavHost의 composable<Route.ProfileEdit>에서 부름)
//   ※ 파일 이름은 ProfileScreen.kt지만 안에 있는 화면 이름은 ProfileEditScreen
//
// 온보딩에서 입력한 성별, 나이대, 관심 카테고리를 바꿈.
//   열 때: GET   /users/me/onboarding   지금 저장된 값으로 칩을 채움
//          GET   /place-categories      관심 카테고리 칩 목록
//   저장:  PATCH /users/me/onboarding   { ageGroup, gender, interests }
//          - api-docs "온보딩 저장": 보낸 필드만 바뀌고 interests는 통째로 바뀜, 최대 3개
//          - nickname은 안 보냄 (카카오 가입자의 첫 온보딩에서만 쓰는 값. 닉네임은 개인정보 관리에서 바꿈)
//          - 안 고른 성별/나이대는 온보딩 화면과 같이 UNDISCLOSED(선택 안 함)로 보냄
// 저장에 성공하면 onSaved로 마이페이지에 돌아가고, 마이페이지가 새로 불러와서 바뀐 값이 보임.
// =====================================================================================

/** 관심 카테고리는 최대 3개 (api-docs "온보딩 저장") */
private const val MAX_INTERESTS = 3
private const val UNDISCLOSED = "UNDISCLOSED"

data class ProfileEditUiState(
    val loading: Boolean = false, // 처음 값 받는 중
    val loadError: String? = null, // 처음 값 받기 실패. 화면 가운데에 문구를 보여줌 (다시 열면 새로 받음)
    val gender: String? = null, // 고르고 있는 성별. null이면 아무것도 안 고름
    val ageGroup: String? = null, // 고르고 있는 나이대
    val interests: List<String> = emptyList(), // 고르고 있는 관심 카테고리 코드 (최대 3개)
    val categories: List<Pair<String, String>> = emptyList(), // (코드, 이름) 전체 목록
    val saving: Boolean = false,
    val saveError: String? = null, // 저장 실패 문구. [저장] 버튼 위에 보여줌
)

class ProfileEditViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ProfileEditUiState())
    val ui = _ui.asStateFlow()

    init {
        // 화면을 열 때마다 새로 만들어지니까 init에서 한 번 불러오면 됨
        load()
    }

    /** 저장된 온보딩 값과 카테고리 목록을 동시에 받음 */
    fun load() {
        _ui.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            val onboardingCall = async { apiCall { Network.api.onboarding() } }
            val categoriesCall = async { fetchCategoryNames() } // 코드 → 이름, 서버 순서 그대로 (MyPageCommon.kt)
            val onboarding = onboardingCall.await()
            val categories = categoriesCall.await()

            // 둘 다 있어야 수정 화면을 그릴 수 있어서 하나라도 실패하면 에러
            val failure = onboarding.exceptionOrNull() ?: categories.exceptionOrNull()
            _ui.update { s ->
                val o = onboarding.getOrNull()
                s.copy(
                    loading = false,
                    loadError = failure?.message,
                    gender = o?.gender ?: s.gender,
                    ageGroup = o?.ageGroup ?: s.ageGroup,
                    interests = o?.interests ?: s.interests,
                    categories = categories.getOrNull()?.toList() ?: s.categories, // 칩 목록용 (코드, 이름) 쌍
                )
            }
        }
    }

    /** 같은 칩을 다시 누르면 선택 해제 (온보딩 화면과 같은 동작) */
    fun onGenderSelect(value: String) =
        _ui.update { it.copy(gender = if (it.gender == value) null else value, saveError = null) }

    fun onAgeGroupSelect(value: String) =
        _ui.update { it.copy(ageGroup = if (it.ageGroup == value) null else value, saveError = null) }

    /** 이미 3개면 새로 고르지 않음 (화면에서도 나머지 칩을 비활성화함) */
    fun toggleInterest(code: String) = _ui.update {
        when {
            code in it.interests -> it.copy(interests = it.interests - code, saveError = null)
            it.interests.size >= MAX_INTERESTS -> it
            else -> it.copy(interests = it.interests + code, saveError = null)
        }
    }

    /** PATCH /users/me/onboarding. 성공하면 onSaved (마이페이지로 돌아감) */
    fun save(onSaved: () -> Unit) {
        val s = _ui.value
        if (s.saving) return
        _ui.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            val request = OnboardingRequest(
                ageGroup = s.ageGroup ?: UNDISCLOSED,
                gender = s.gender ?: UNDISCLOSED,
                interests = s.interests,
            )
            apiCall { Network.api.saveOnboarding(request) }
                .onSuccess { onSaved() }
                .onFailure { e -> _ui.update { it.copy(saveError = e.message) } }
            _ui.update { it.copy(saving = false) }
        }
    }
}

/**
 * onBack : 왼쪽 위 화살표 → 저장하지 않고 마이페이지로
 * onSaved: 저장 성공 → 마이페이지로 (AppNavHost에서 둘 다 popBackStack)
 */
@Composable
fun ProfileEditScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    vm: ProfileEditViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    SubPageLayout(
        title = "내 프로필 수정",
        onBack = onBack,
        // 불러오기 실패 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에
        // (MyPageCommon.kt의 SubPageLayout)
        centerMessage = ui.loadError?.let { CenterMessage.Error(it) }, // 화면을 다시 열면 새로 받음
    ) {
        // 실패했으면 칩 카드 없이 가운데 문구만 보이게 함 (값이 없는 칩을 고르고 저장하면 안 되니까)
        if (ui.loadError != null) return@SubPageLayout

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                ui.loading -> CenteredProgress()
                else -> {
                    // 성별
                    MyPageCard {
                        Column {
                            CardHeader(title = "성별")
                            ChipGroup(
                                options = GENDER_OPTIONS,
                                isSelected = { it == ui.gender },
                                onClick = vm::onGenderSelect,
                            )
                        }
                    }
                    // 나이대
                    MyPageCard {
                        Column {
                            CardHeader(title = "나이대")
                            ChipGroup(
                                options = AGE_GROUP_OPTIONS,
                                isSelected = { it == ui.ageGroup },
                                onClick = vm::onAgeGroupSelect,
                            )
                        }
                    }
                    // 관심 카테고리. 제목 줄 오른쪽에 "선택 수/최대" (고정 위치)
                    MyPageCard {
                        Column {
                            InterestHeader(count = ui.interests.size)
                            val full = ui.interests.size >= MAX_INTERESTS
                            ChipGroup(
                                options = ui.categories,
                                isSelected = { it in ui.interests },
                                isEnabled = { it in ui.interests || !full }, // 3개 찼으면 고른 것만 누를 수 있음(해제용)
                                onClick = vm::toggleInterest,
                            )
                        }
                    }

                    ui.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(
                        onClick = { vm.save(onSaved) },
                        enabled = !ui.saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (ui.saving) "저장 중..." else "저장") }
                }
            }
        }
    }
}

/**
 * 관심 카테고리 카드 제목 줄. CardHeader와 같은 여백이고, 오른쪽에 "2/3"을 고정 폭으로 둠
 * (숫자가 바뀌어도 제목과 숫자 위치가 그대로)
 */
@Composable
private fun InterestHeader(count: Int) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING)
                .padding(top = CARD_V_PADDING, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText(
                "관심 카테고리 (최대 ${MAX_INTERESTS}개)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            OneLineText(
                "$count/$MAX_INTERESTS",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = CARD_H_PADDING),
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

/** (서버 값, 화면 문구) 목록을 칩으로 줄바꿈해서 늘어놓음. 카드 안쪽 여백은 다른 카드 내용과 같음 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(
    options: List<Pair<String, String>>,
    isSelected: (String) -> Boolean,
    onClick: (String) -> Unit,
    isEnabled: (String) -> Boolean = { true },
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CARD_H_PADDING, vertical = CARD_BODY_V_PADDING), // 제목 줄 아래 내용 (MyPageCommon.kt)
    ) {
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
