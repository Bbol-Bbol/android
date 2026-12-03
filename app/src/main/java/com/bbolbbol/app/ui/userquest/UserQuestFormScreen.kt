package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceCandidate
import com.bbolbbol.app.data.UserQuestDetail
import com.bbolbbol.app.data.UserQuestNetwork
import com.bbolbbol.app.data.userQuestCall
import com.bbolbbol.app.ui.mypage.CenteredError
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.mypage.SubPageLayout
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 같이 퀘스트 만들기·수정 (목록의 [만들기], 지도 장소 시트의 [이 장소로 같이 퀘스트 만들기], 상세의 [수정] → 이 화면)
//
// "발자국 따라가기": 단계마다 왼쪽에 번호 동그라미, 오른쪽에 흰 질문 카드 (StepCard, 단계와 질문은 UserQuestLogic.kt의 FormStep).
// 동그라미는 채워진 단계면 보라, 아직이면 연보라, 오류가 있으면 연한 빨강 (stepMark).
//   (1) 어디서 만날까요?        장소. 만들기: 카카오 검색(서울 안만)으로 고르거나 지도에서 넘어온 장소. 수정: 바꿀 수 없음
//   (2) 이름을 지어 주세요      제목(2~30자), 설명(선택, 300자까지)
//   (3) 언제 만날까요?          [12.12 (토)] 에 만나요 / [12.11 (금)] 까지 모집해요. 날짜 알약을 누르면 달력 (고를 수 없는 날은 막음).
//                               수행일은 만들기만 고름(수정 불가). 모집 마감일은 모집 중일 때만 고칠 수 있음
//   (4) 몇 명이서 갈까요?       정원 알약 2~10 중 하나 (만든 사람 포함). 수정이면 지금 참여한 사람 수보다 적은 수는 흐리고 안 눌림
//   (5) 내 정보를 보여 줄까요?  내 연령대·성별·관심사를 다른 사용자에게 보여줄지 (퀘스트마다)
//   [퀘스트 만들기] / [수정하기]
//
// 홈 화면의 톤을 따름: 질문은 Jua 글꼴(typography.title*), 칸은 테두리 없는 연보라 알약 (QuestTextField, QuestFieldBox: UserQuestFields.kt).
// 화면 바탕이 연하늘이라 바탕 위에 흰 칸을 올리면 칸이 안 보여서 입력은 흰 카드 안에 둠
//
// 쓰는 API (UserQuestApi.kt):
//   GET user-quests/place-candidates  장소 검색
//   POST user-quests                  만들기 (성공하면 상세로)
//   GET user-quests/{id}              수정할 퀘스트의 지금 값
//   PATCH user-quests/{id}            수정 (바뀐 값만 보냄)
//   GET places/{id}                   지도에서 넘어온 장소 (팀 ApiService)
//
// 입력 규칙은 저장 전에 미리 안내하고(validateForm), 서버가 거절하면 서버가 준 칸별 이유를 그 칸에 보여줌
// =====================================================================================

data class UserQuestFormUiState(
    val editing: Boolean, // true = 수정, false = 만들기
    // 수정: 퀘스트를 받는 중. 만들기: 지도에서 넘어온 장소를 받는 중
    val loading: Boolean = false,
    val loadError: String? = null,
    val loadRetryable: Boolean = true, // 못 받은 이유가 다시 해도 같으면(없어짐, 고칠 수 없음) false → [다시 시도]를 안 보임
    val place: PickedPlace? = null,
    val title: String = "",
    val description: String = "",
    val questDate: LocalDate, // 수행일 (그날 장소에서 같이 인증)
    val recruitUntil: LocalDate, // 모집 마감일 (이날까지 참여를 받음)
    val recruitEditable: Boolean = true, // 모집 마감일을 고칠 수 있는지 (수정: 모집이 끝났으면 false)
    val capacity: Int = UserQuestRules.DEFAULT_CAPACITY,
    val showCreatorProfile: Boolean = true,
    val memberCount: Int = 0, // 수정할 때 지금 참여한 사람 수 (정원은 이보다 적게 못 정함)
    // 장소 검색 (만들기)
    val searchQuery: String = "",
    val searching: Boolean = false,
    val searchResults: List<PlaceCandidate>? = null, // 아직 검색하지 않았으면 null, 결과가 없으면 빈 목록
    val searchError: String? = null,
    val hasLocation: Boolean = false, // 내 위치를 알면 가까운 순으로 검색됨
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories). 검색 결과 줄에 씀
    // 저장
    val errors: FormErrors = FormErrors(), // 칸별 오류
    // 칸 오류가 생긴 횟수 (저장 전 검증이 막았거나 서버가 칸별 이유를 줄 때마다 +1). 화면이 맨 위 오류 카드로 스크롤할 때 이 값이 바뀐 것을 보고 움직임:
    // 같은 오류로 다시 눌러도 다시 스크롤되고, 사용자가 칸을 고쳐 오류가 지워질 때는 바뀌지 않아서 스크롤하지 않음
    val errorSeq: Int = 0,
    val formError: String? = null, // 어느 칸인지 모르는 오류 (하루 한도, 금칙어, 인터넷 끊김 등)
    val saving: Boolean = false, // 저장 요청이 나가 있음. 성공해도 화면이 떠날 때까지 풀지 않음 (afterSaved)
    val savedId: Long? = null, // 저장에 성공한 퀘스트. 화면이 알리고 이동함
)

/**
 * [만들기]·[수정하기]를 지금 눌러도 되는지. 받는 중이거나 못 받았거나 저장 요청이 나가 있거나 이미 저장했으면 안 됨.
 * 이미 저장했는데도 눌리면 상세로 넘어가는 전환 동안 요청이 또 나가 같은 퀘스트가 두 번 만들어지고 하루 한도(3개)도 씀
 */
internal fun UserQuestFormUiState.canSubmit(): Boolean = !saving && !loading && loadError == null && savedId == null

/**
 * 저장에 성공했을 때. saving을 풀지 않음: 풀면 화면이 상세로 넘어가는 동안(약 0.7초) 버튼이 다시 눌려 한 번 더 저장됨.
 * 이 화면은 곧 떠나므로 풀 필요가 없음
 */
internal fun UserQuestFormUiState.afterSaved(id: Long): UserQuestFormUiState = copy(savedId = id)

/** 저장 전 검증이 칸 오류로 막았을 때: 오류를 보이고, 화면이 그 칸으로 스크롤하게 errorSeq를 올림. 요청은 나가지 않았으니 saving은 그대로 */
internal fun UserQuestFormUiState.afterInvalidInput(errors: FormErrors): UserQuestFormUiState =
    copy(errors = errors, formError = null, errorSeq = errorSeq + 1)

/**
 * 저장이 실패했을 때(서버가 거절했거나 요청이 나가지 못함). saving을 풀어서 입력을 고친 뒤 다시 저장할 수 있게 함 (savedId는 없음).
 * 거절한 이유는 해당 칸에 보여주고(칸 오류가 있으면 화면이 그 칸으로 스크롤하게 errorSeq를 올림),
 * 칸을 알 수 없는 이유는 아래쪽에 보임 (formFailureOf)
 */
internal fun UserQuestFormUiState.afterSaveFailed(e: Throwable): UserQuestFormUiState {
    val failure = formFailureOf(e)
    return copy(
        saving = false,
        errors = failure.errors,
        formError = failure.message,
        errorSeq = if (failure.errors.any) errorSeq + 1 else errorSeq,
    )
}

/**
 * 장소 검색어를 바꿨을 때의 상태: 지난 검색 오류를 지우고, 나가 있던 검색은 취소되니 "검색 중" 표시도 끔
 * (끄지 않으면 취소된 검색의 [검색 중]이 영영 남음). 이미 나온 결과는 다음 검색까지 그대로 둠
 */
internal fun UserQuestFormUiState.withSearchQuery(v: String): UserQuestFormUiState = copy(searchQuery = v, searchError = null, searching = false)

class UserQuestFormViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val route = savedStateHandle.toRoute<UserQuestFormRoute>()
    private val editId = route.editId
    private val placeId = route.placeId

    private val _ui = MutableStateFlow(initialState())
    val ui = _ui.asStateFlow()

    /** 수정할 퀘스트의 원래 값 (바뀐 필드만 보내려고 들고 있음) */
    private var original: UserQuestDetail? = null

    // 늦게 온 응답이 새 결과를 덮지 않도록 취소하려고 들고 있음
    private var loadJob: Job? = null
    private var searchJob: Job? = null

    // 장소 검색에 쓰는 내 위치. lat과 lng는 늘 같이 있거나 같이 없음
    private var lat: Double? = null
    private var lng: Double? = null

    init {
        load()
        // 카테고리 이름. 실패해도 코드로 대신 보여주면 돼서 에러로 치지 않음
        viewModelScope.launch {
            fetchCategoryNames().onSuccess { names -> _ui.update { it.copy(categoryNames = names) } }
        }
    }

    private fun initialState(): UserQuestFormUiState {
        val today = todayInKorea()
        val questDate = today.plusDays(UserQuestRules.DEFAULT_QUEST_AHEAD_DAYS) // 사흘 뒤 (친구를 모을 시간)
        return UserQuestFormUiState(
            editing = editId != null,
            questDate = questDate,
            recruitUntil = defaultRecruitUntil(questDate, today), // 수행일 전날
        )
    }

    /** 수정이면 퀘스트를, 지도에서 고른 장소로 만들기면 그 장소를 받음. 그 밖의 만들기는 받을 것이 없음 */
    fun load() {
        loadJob?.cancel()
        when {
            editId != null -> {
                _ui.update { it.copy(loading = true, loadError = null, loadRetryable = true) }
                loadJob = viewModelScope.launch {
                    userQuestCall { UserQuestNetwork.api.detail(editId) }
                        .onSuccess { fill(it) }
                        .onFailure { e -> loadFailed(questErrorMessage(e), isRetryableLoad(e)) }
                }
            }
            placeId != null -> {
                _ui.update { it.copy(loading = true, loadError = null, loadRetryable = true) }
                loadJob = viewModelScope.launch {
                    userQuestCall { Network.api.place(placeId) }
                        .onSuccess { detail -> _ui.update { it.copy(loading = false, place = PickedPlace.from(detail)) } }
                        .onFailure { e -> loadFailed(questErrorMessage(e), isRetryableLoad(e)) }
                }
            }
        }
    }

    private fun loadFailed(message: String, retryable: Boolean) =
        _ui.update { it.copy(loading = false, loadError = message, loadRetryable = retryable) }

    /** 받은 퀘스트의 값을 입력칸에 채움. 고칠 수 없는 퀘스트(만든 사람이 아니거나 성공·끝남·모집 실패)면 이유만 알림 */
    private fun fill(d: UserQuestDetail) {
        val questDate = parseDate(d.questDate)
        val recruitUntil = parseDate(d.recruitUntil)
        when {
            !isEditable(d) -> loadFailed(NOT_EDITABLE_MESSAGE, retryable = false)
            questDate == null || recruitUntil == null -> loadFailed("잠시 후 다시 시도해 주세요.", retryable = true)
            else -> {
                original = d
                _ui.update {
                    it.copy(
                        loading = false,
                        place = PickedPlace(d.placeName, d.address, d.category, d.lat, d.lng, d.placeId, null),
                        title = d.title,
                        description = d.description,
                        questDate = questDate,
                        recruitUntil = recruitUntil,
                        recruitEditable = d.recruiting,
                        capacity = d.capacity,
                        showCreatorProfile = d.showCreatorProfile,
                        memberCount = d.memberCount,
                    )
                }
            }
        }
    }

    // ---- 입력. 고치면 그 칸의 오류와 아래쪽 오류 문구를 지움

    /** 제목은 한 줄: 붙여 넣은 줄바꿈·탭은 공백으로 바꿔 담음 (titleFieldValue) */
    fun onTitle(v: String) = _ui.update { it.copy(title = titleFieldValue(v), errors = it.errors.copy(title = null), formError = null) }

    fun onDescription(v: String) = _ui.update { it.copy(description = v, errors = it.errors.copy(description = null), formError = null) }

    /** 수행일을 바꾸면(만들기만) 모집 마감일도 새 수행일의 기본값(전날, 수행일이 오늘이면 오늘)으로 맞춤 */
    fun onQuestDate(d: LocalDate) = _ui.update {
        it.copy(questDate = d, recruitUntil = defaultRecruitUntil(d, todayInKorea()), errors = it.errors.copy(dates = null), formError = null)
    }

    fun onRecruitUntil(d: LocalDate) = _ui.update { it.copy(recruitUntil = d, errors = it.errors.copy(dates = null), formError = null) }

    /** 정원 알약: 고른 수로 바꿈. 범위 밖이면 changedCapacity가 가장 가까운 수로 맞춤 (화면은 범위 밖 알약을 누를 수 없게 함) */
    fun setCapacity(n: Int) = _ui.update {
        it.copy(
            capacity = changedCapacity(n, 0, it.editing, it.memberCount),
            errors = it.errors.copy(capacity = null),
            formError = null,
        )
    }

    fun onShowCreatorProfile(v: Boolean) = _ui.update { it.copy(showCreatorProfile = v, formError = null) }

    // ---- 장소 검색

    /** 화면이 보이는 동안 내 위치를 알 때마다 부름 (검색할 때 보냄) */
    fun setLocation(lat: Double, lng: Double) {
        this.lat = lat
        this.lng = lng
        if (!_ui.value.hasLocation) _ui.update { it.copy(hasLocation = true) }
    }

    /** 검색어를 바꿈. 이미 나간 검색은 취소함: 바뀌기 전 검색어의 응답이 늦게 와서 지금 검색어 아래에 보이지 않게 */
    fun onSearchQuery(v: String) {
        searchJob?.cancel()
        _ui.update { it.withSearchQuery(v) }
    }

    /** 입력한 이름으로 카카오에서 서울 안의 장소를 찾음 (최대 15곳). 내 위치를 알면 가까운 순 */
    fun search() {
        val query = _ui.value.searchQuery.trim()
        val problem = searchQueryProblem(query)
        if (problem != null) {
            _ui.update { it.copy(searchError = problem, searchResults = null) }
            return
        }
        searchJob?.cancel() // 먼저 보낸 검색의 응답이 늦게 와서 새 결과를 덮지 않게 함
        _ui.update { it.copy(searching = true, searchError = null) }
        searchJob = viewModelScope.launch {
            userQuestCall { UserQuestNetwork.api.placeCandidates(query, lat, lng) }
                .onSuccess { r -> _ui.update { it.copy(searching = false, searchResults = r.candidates) } }
                .onFailure { e -> _ui.update { it.copy(searching = false, searchResults = null, searchError = questErrorMessage(e)) } }
        }
    }

    /** 검색 결과에서 장소를 고름. 이름은 검색 결과의 name 그대로 보냄 (서버가 카카오에 다시 검색해 확인함) */
    fun pick(candidate: PlaceCandidate) {
        searchJob?.cancel()
        _ui.update {
            it.copy(
                place = PickedPlace.from(candidate),
                searching = false,
                searchResults = null,
                searchError = null,
                errors = it.errors.copy(place = null),
                formError = null,
            )
        }
    }

    /** 고른 장소를 비우고 다시 고름 (만들기만) */
    fun clearPlace() {
        if (!_ui.value.editing) _ui.update { it.copy(place = null) }
    }

    // ---- 저장

    fun submit() {
        val s = _ui.value
        if (!s.canSubmit()) return
        val input = FormInput(s.place, s.title, s.description, s.questDate, s.recruitUntil, s.capacity)
        val errors = validateForm(
            input,
            todayInKorea(),
            editing = s.editing,
            memberCount = s.memberCount,
            originalRecruitUntil = original?.recruitUntil?.let(::parseDate),
        )
        if (errors.any) {
            _ui.update { it.afterInvalidInput(errors) }
            return
        }
        // 수정이면 바뀐 값만 보냄. 하나도 안 바뀌었으면 서버가 COMMON400으로 거절하므로 보내지 않고 안내함
        val updateRequest = if (s.editing) updateRequestOf(original ?: return, input, s.showCreatorProfile) else null
        if (s.editing && updateRequest == null) {
            _ui.update { it.copy(errors = FormErrors(), formError = "바뀐 내용이 없어요.") }
            return
        }
        _ui.update { it.copy(errors = FormErrors(), formError = null, saving = true) }
        viewModelScope.launch {
            val result = if (updateRequest != null && editId != null) {
                userQuestCall { UserQuestNetwork.api.update(editId, updateRequest) }
            } else {
                userQuestCall { UserQuestNetwork.api.create(createRequestOf(input, s.showCreatorProfile)) }
            }
            result
                .onSuccess { d -> _ui.update { it.afterSaved(d.userQuestId) } }
                .onFailure { e -> _ui.update { it.afterSaveFailed(e) } }
        }
    }
}

/**
 * 만들기·수정 화면.
 *   onBack : 왼쪽 위 화살표
 *   onSaved: 저장에 성공함. created가 true면 방금 만든 것이라 그 퀘스트 상세로, 아니면 수정이라 상세로 돌아감
 */
@Composable
fun UserQuestFormScreen(
    onBack: () -> Unit,
    onSaved: (id: Long, created: Boolean) -> Unit,
    vm: UserQuestFormViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    // 장소를 검색할 때 가까운 순으로 보여주려고 내 위치를 받음 (권한이 이미 있을 때만, 만들기만. 여기서는 권한을 요청하지 않음)
    if (!ui.editing) {
        val myLocation = rememberFineLocation()
        SideEffect { myLocation?.let { vm.setLocation(it.latitude, it.longitude) } }
    }

    // 저장에 성공하면 이동
    LaunchedEffect(ui.savedId) { ui.savedId?.let { onSaved(it, !ui.editing) } }

    SubPageLayout(title = formScreenTitle(ui.editing), onBack = onBack) {
        when {
            ui.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            ui.loadError != null -> Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CenteredError(ui.loadError.orEmpty())
                // 다시 해도 같은 이유(퀘스트가 없어짐, 고칠 수 없음)에는 버튼을 붙이지 않음
                if (ui.loadRetryable) TextButton(onClick = vm::load) { Text("다시 시도") }
            }
            else -> FormBody(ui, vm)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class) // FlowRow (날짜 알약)
@Composable
private fun FormBody(ui: UserQuestFormUiState, vm: UserQuestFormViewModel) {
    // remember로 고정하지 않음: 화면을 연 채 자정을 넘기면 날짜 선택 범위의 "오늘"도 따라 바뀌어야 함
    val today = todayInKorea()
    var showQuestDatePicker by rememberSaveable { mutableStateOf(false) }
    var showRecruitPicker by rememberSaveable { mutableStateOf(false) }

    // 저장을 눌렀는데 칸 오류가 생기면 맨 위 오류 카드가 보이게 한 번 스크롤함: 화면이 길어서 오류가 위쪽 밖에 생길 수 있음.
    // errorSeq가 바뀔 때만 움직임 (처음 열 때와, 사용자가 칸을 고쳐 오류가 지워질 때는 스크롤하지 않음)
    val requesters = remember { FormSection.entries.associateWith { BringIntoViewRequester() } }
    val anchor = { section: FormSection -> Modifier.bringIntoViewRequester(requesters.getValue(section)) }
    LaunchedEffect(ui.errorSeq) {
        if (ui.errorSeq > 0) firstErrorSection(ui.errors)?.let { requesters.getValue(it).bringIntoView() }
    }

    // 버튼·날짜 알약·정원 알약을 누르면 입력 포커스를 빼서 키보드를 내림: 키보드가 날짜 선택 창이나 오류 문구를 가리지 않게
    val focus = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            // 순서가 중요함: imePadding이 verticalScroll보다 먼저여야 키보드가 올라올 때 스크롤 영역이 줄어서,
            // 포커스한 칸이 키보드 위로 스크롤돼 올라옴 (뒤에 두면 영역이 안 줄어서 칸이 키보드에 가려짐. 팀의 온보딩 화면과 같은 순서)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PlaceSection(ui, vm, anchor(FormSection.PLACE))

        // 단계마다 번호 동그라미 + 질문 카드 (StepCard). 칸은 테두리 없는 연보라 알약 (UserQuestFields.kt)
        StepCard(FormStep.CONTENT, ui, modifier = anchor(FormSection.CONTENT)) {
            // 칸 위 라벨은 두지 않음 (카드의 질문이 라벨 노릇). 화면 낭독에는 "제목", "설명"으로 알려 줌
            QuestTextField(
                value = ui.title,
                onValueChange = vm::onTitle,
                label = null,
                modifier = Modifier.fillMaxWidth(),
                accessibleName = "제목",
                placeholder = "예: 주말에 함께 걸어요",
                error = ui.errors.title,
                counter = lengthCounter(ui.title, UserQuestRules.TITLE_MAX),
                counterOver = isOverLength(ui.title, UserQuestRules.TITLE_MAX),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), // 키보드의 [다음]은 설명 칸으로
            )
            QuestTextField(
                value = ui.description,
                onValueChange = vm::onDescription,
                label = null,
                modifier = Modifier.fillMaxWidth(),
                accessibleName = "설명",
                placeholder = "어떤 퀘스트인지 알려 주세요 (선택)",
                error = ui.errors.description,
                counter = lengthCounter(ui.description, UserQuestRules.DESCRIPTION_MAX),
                counterOver = isOverLength(ui.description, UserQuestRules.DESCRIPTION_MAX),
                singleLine = false,
                minLines = 3,
                shape = MaterialTheme.shapes.medium, // 여러 줄 칸은 알약이 어색해서 둥근 네모
            )
        }

        StepCard(FormStep.PERIOD, ui, modifier = anchor(FormSection.PERIOD)) {
            // [12.12 (토)] 에 만나요
            // [12.11 (금)] 까지 모집해요
            // 줄마다 FlowRow라 좁은 폰이나 큰 글꼴에서는 말이 다음 줄로 넘어감.
            // 날짜 오류는 두 날의 관계(마감 <= 수행일)가 틀린 것일 수 있어서 고칠 수 있는 알약 모두 오류 모양으로 보임
            val questDateEnabled = !ui.editing
            val recruitEnabled = !ui.editing || ui.recruitEditable
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                DatePill("수행일", ui.questDate, enabled = questDateEnabled, isError = questDateEnabled && ui.errors.dates != null) {
                    focus.clearFocus()
                    showQuestDatePicker = true
                }
                PillWord("에 만나요")
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                DatePill("모집 마감일", ui.recruitUntil, enabled = recruitEnabled, isError = recruitEnabled && ui.errors.dates != null) {
                    focus.clearFocus()
                    showRecruitPicker = true
                }
                PillWord("까지 모집해요")
            }
            ui.errors.dates?.let { ErrorText(it) }
            Text(
                periodHint(ui),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        StepCard(FormStep.CAPACITY, ui, modifier = anchor(FormSection.CAPACITY)) {
            CapacityPicker(ui) { n ->
                focus.clearFocus()
                vm.setCapacity(n)
            }
            Text("만든 사람 포함", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ui.errors.capacity?.let { ErrorText(it) }
        }

        StepCard(FormStep.PROFILE, ui) {
            // 줄 전체를 하나의 스위치로 묶음: 화면 낭독이 이름과 켜짐·꺼짐을 한 덩어리로 읽고, 줄 어디를 눌러도 바뀜.
            // 안의 Switch는 보이기만 하고(onCheckedChange = null) 누르는 것은 줄이 받음. 눌리는 높이는 최소 48dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small) // 눌렀을 때 물결이 둥근 모서리 안에만
                    .toggleable(value = ui.showCreatorProfile, role = Role.Switch, onValueChange = vm::onShowCreatorProfile),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(SHOW_PROFILE_LABEL, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = ui.showCreatorProfile, onCheckedChange = null)
            }
            Text(SHOW_PROFILE_HINT, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // 버튼 바로 위의 오류: 칸 오류가 있으면 어느 칸인지 요약하고(칸의 오류 문구는 긴 화면의 위쪽에 있어서 버튼 근처에는 변화가 없음),
        // 어느 칸인지 모르는 오류(하루 한도, 금칙어, 인터넷 끊김 등)가 있으면 그것도 보임
        val summary = formErrorSummary(ui.errors)
        if (summary != null || ui.formError != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                summary?.let { ErrorText(it) }
                ui.formError?.let { ErrorText(it) }
            }
        }
        Button(
            onClick = {
                focus.clearFocus()
                vm.submit()
            },
            enabled = ui.canSubmit(),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(
                when {
                    ui.saving || ui.savedId != null -> "저장하는 중..."
                    ui.editing -> "수정하기"
                    else -> "퀘스트 만들기"
                },
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }

    if (showQuestDatePicker) {
        DateDialog(ui.questDate, questDateRange(today), onPick = vm::onQuestDate, onDismiss = { showQuestDatePicker = false })
    }
    if (showRecruitPicker) {
        // 오늘부터 수행일까지 (수정도 같음: 지난 날로 당길 수 없음)
        DateDialog(ui.recruitUntil, recruitUntilRange(ui.questDate, today), onPick = vm::onRecruitUntil, onDismiss = { showRecruitPicker = false })
    }
}

/** 날짜 카드 아래 안내. 만들기는 고를 수 있는 범위, 수정은 무엇을 못 바꾸는지 */
private fun periodHint(ui: UserQuestFormUiState): String = when {
    !ui.editing ->
        "수행일은 오늘부터 ${UserQuestRules.MAX_QUEST_AHEAD_DAYS}일 안이에요. 모집 마감일은 수행일과 같거나 앞이어야 하고, 그때까지 함께할 친구가 없으면 모집에 실패해요."
    ui.recruitEditable -> "수행일은 바꿀 수 없어요. 모집 마감일은 오늘부터 수행일 사이로 바꿀 수 있어요."
    else -> "수행일은 바꿀 수 없어요. 모집이 끝나서 모집 마감일도 바꿀 수 없어요."
}

/** 번호 동그라미의 지름 */
private val STEP_BADGE_SIZE = 32.dp

/** 질문 줄 오른쪽에 글자 버튼(장소의 [다시 고르기])이 있을 때 질문 줄의 높이 (버튼의 눌리는 최소 높이) */
private val STEP_ACTION_ROW_HEIGHT = 48.dp

/** 질문 카드 안쪽 여백 (위아래·좌우 같음). 번호 동그라미가 폭을 써서 마이페이지 카드보다 좌우를 조금 좁힘 */
private val STEP_CARD_PADDING = 16.dp

/**
 * 한 단계: 왼쪽에 번호 동그라미(StepBadge), 오른쪽에 흰 질문 카드.
 *   카드 맨 위에 질문(step.question, Jua 글꼴), 그 아래 내용. 팀 CardHeader의 구분선은 양식처럼 보여서 쓰지 않음
 *   action/onAction  질문 줄 오른쪽의 글자 버튼 (장소의 [다시 고르기])
 *   spacing          내용 줄 사이의 간격
 * 동그라미의 모양은 stepMark(채워짐·오류)로 정함. modifier(오류로 스크롤할 자리)는 번호와 카드를 묶은 줄 전체에 걸림
 */
@Composable
private fun StepCard(
    step: FormStep,
    ui: UserQuestFormUiState,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
    spacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 질문 줄의 높이. 동그라미를 이 줄의 세로 가운데에 맞춤
    val titleRowHeight = if (action != null) STEP_ACTION_ROW_HEIGHT else STEP_BADGE_SIZE
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StepBadge(
            number = step.number,
            mark = stepMark(step, ui.place, ui.title, ui.errors),
            modifier = Modifier.padding(top = STEP_CARD_PADDING + (titleRowHeight - STEP_BADGE_SIZE) / 2),
        )
        MyPageCard(Modifier.weight(1f)) {
            Column(Modifier.padding(STEP_CARD_PADDING), verticalArrangement = Arrangement.spacedBy(spacing)) {
                Row(Modifier.fillMaxWidth().heightIn(min = titleRowHeight), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        step.question,
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (action != null) TextButton(onClick = onAction) { Text(action) }
                }
                content()
            }
        }
    }
}

/**
 * 단계 번호 동그라미 (32dp, 숫자는 Jua 글꼴). 채워졌으면 보라 바탕·흰 글자, 아직이면 연보라 바탕,
 * 오류가 있으면 연한 빨강 바탕·빨간 글자. 화면 낭독에는 장식이라 읽지 않음 (카드의 질문이 제목 노릇)
 */
@Composable
private fun StepBadge(number: Int, mark: StepMark, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (background, content) = when (mark) {
        StepMark.DONE -> scheme.primary to scheme.onPrimary
        StepMark.TODO -> scheme.primaryContainer to scheme.onPrimaryContainer
        StepMark.ERROR -> scheme.errorContainer to scheme.error
    }
    Box(
        modifier = modifier
            .size(STEP_BADGE_SIZE)
            .background(background, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { Text("$number", style = MaterialTheme.typography.titleSmall, color = content) }
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

/**
 * 1. 장소: 고른 장소는 이름·주소를 색 덩어리 칸으로 보여주고, 아직이면 검색칸과 검색 결과(줄 목록)를 보여줌. 둘 다 같은 카드 안
 */
@Composable
private fun PlaceSection(ui: UserQuestFormUiState, vm: UserQuestFormViewModel, modifier: Modifier = Modifier) {
    val place = ui.place
    if (place != null) {
        StepCard(
            FormStep.PLACE,
            ui,
            modifier = modifier,
            // 만들기에서만 다시 고를 수 있음 (수정은 장소를 못 바꿈)
            action = if (!ui.editing) "다시 고르기" else null,
            onAction = vm::clearPlace,
        ) {
            // 수정이면 고칠 수 없는 칸 모양 (바탕이 흐림). 서버가 이 장소를 거절했으면(장소 오류) 오류 모양
            QuestFieldBox(Modifier.fillMaxWidth(), enabled = !ui.editing, isError = ui.errors.place != null) {
                FieldIcon(Icons.Default.Place)
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        place.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (ui.editing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (place.address.isNotBlank()) {
                        Text(place.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (ui.editing) {
                Text("장소와 수행일은 바꿀 수 없어요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ui.errors.place?.let { ErrorText(it) }
        }
    } else {
        StepCard(FormStep.PLACE, ui, modifier = modifier) {
            SearchBar(ui, vm)
            ui.errors.place?.let { ErrorText(it) }
            SearchResults(ui, vm)
        }
    }
}

/**
 * 장소 검색칸: 알약 칸 하나, 오른쪽 끝 안쪽에 동그란 검색 버튼 (검색 중에는 그 자리에 작은 동그라미).
 * 검색하면 키보드를 내리고 포커스를 빼서 결과가 키보드에 가리지 않게 함
 */
@Composable
private fun SearchBar(ui: UserQuestFormUiState, vm: UserQuestFormViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val search = {
        keyboard?.hide()
        focus.clearFocus()
        vm.search()
    }
    QuestTextField(
        value = ui.searchQuery,
        onValueChange = vm::onSearchQuery,
        label = null, // 카드의 질문 제목이 라벨 노릇을 함. 화면 낭독 이름은 placeholder("장소 이름으로 찾기")
        modifier = Modifier.fillMaxWidth(),
        placeholder = "장소 이름으로 찾기",
        // 오류 문구는 아래 줄에 따로 보임. 장소를 안 골라서 생긴 오류(저장 전 검증)도 이 칸을 오류 모양으로
        isError = ui.searchError != null || ui.errors.place != null,
        trailingContent = { SearchButton(searching = ui.searching, onClick = search) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { if (!ui.searching) search() }), // 검색 버튼과 같은 조건
    )
    // 에러가 있으면 그것을, 없으면 안내를 보여줌
    val hint = if (ui.hasLocation) "서울 안의 장소만 고를 수 있어요. 가까운 순으로 보여 드려요." else "서울 안의 장소만 고를 수 있어요."
    Text(
        ui.searchError ?: hint,
        style = MaterialTheme.typography.bodySmall,
        color = if (ui.searchError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 검색 버튼의 지름 */
private val SEARCH_BUTTON_SIZE = 40.dp

/**
 * 검색칸 오른쪽 끝의 동그란 검색 버튼 (보라 바탕 + 흰 돋보기). 검색 중에는 같은 자리에 작은 동그라미.
 * 버튼 자리는 늘 48dp(눌리는 최소 크기)라서 검색 중으로 바뀌어도 칸 글자 폭이 흔들리지 않음.
 * 오른쪽 4dp 여백: 알약 칸의 둥근 끝과 버튼의 중심이 맞아서 버튼 둘레의 여백이 고르게 보임
 */
@Composable
private fun SearchButton(searching: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.padding(end = 4.dp).size(48.dp), contentAlignment = Alignment.Center) {
        if (searching) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp).semantics { contentDescription = "검색 중" },
                strokeWidth = 2.dp,
            )
        } else {
            FilledIconButton(
                onClick = onClick,
                modifier = Modifier.size(SEARCH_BUTTON_SIZE),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            ) { Icon(Icons.Default.Search, contentDescription = "검색") }
        }
    }
}

/**
 * 장소 검색 결과: 줄을 누르면 그 장소로 정함. 검색칸과 같은 카드 안에 줄 목록으로 그림 (카드 안에 카드를 넣지 않음).
 * 위의 검색칸·안내와 구분되게 맨 위에도 구분선을 둠
 */
@Composable
private fun SearchResults(ui: UserQuestFormUiState, vm: UserQuestFormViewModel) {
    val results = ui.searchResults ?: return
    if (results.isEmpty()) {
        Text(
            "검색 결과가 없어요. 다른 이름으로 찾아보세요.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column {
        results.forEach { c ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.fillMaxWidth().clickable { vm.pick(c) }.padding(vertical = 10.dp)) {
                Text(c.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    candidateLine(c, ui.categoryNames),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 날짜·정원 알약의 최소 크기 (눌리기 쉬운 크기). 정원 알약은 이 크기의 동그라미 */
private val PILL_MIN_SIZE = 44.dp

/** 고를 수 없는 알약(수정 화면의 수행일·모집이 끝난 마감일, 지금 참여 인원보다 적은 정원)의 투명도 */
private const val DISABLED_PILL_ALPHA = 0.5f

/**
 * 날짜 알약: 연보라 알약 안에 "12.03 (목)"(Jua 글꼴). 누르면 달력이 뜸.
 * 알약에는 연도를 뺀 짧은 표시(shortDateLabel)를 보이고, 화면 낭독에는 "수행일 2026.12.03 (목)"처럼 연도까지 읽어 줌(dateLabel).
 * enabled가 false면(수정 화면의 수행일, 모집이 끝난 퀘스트의 마감일) 흐리고 눌리지 않음. isError면 연한 빨강 바탕·빨간 글자
 */
@Composable
private fun DatePill(label: String, date: LocalDate, enabled: Boolean, isError: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = PILL_MIN_SIZE)
            .alpha(if (enabled) 1f else DISABLED_PILL_ALPHA)
            .clip(CircleShape)
            .background(if (isError) scheme.errorContainer else scheme.primaryContainer)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "$label 고르기", onClick = onClick)
            .semantics { contentDescription = "$label ${dateLabel(date)}" }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            shortDateLabel(date),
            style = MaterialTheme.typography.titleSmall,
            color = if (isError) scheme.error else scheme.onPrimaryContainer,
            maxLines = 1,
        )
    }
}

/** 날짜 알약 뒤의 말 ("에 만나요", "까지 모집해요") */
@Composable
private fun PillWord(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}

/**
 * 정원 고르기: 2~10 알약(CAPACITY_CHOICES)을 줄지어 놓고 하나를 고름. 좁으면 다음 줄로 넘어감.
 * 고른 것은 보라 바탕에 "4명", 나머지는 연보라 바탕에 숫자만. 고를 수 없는 수(isCapacitySelectable)는 흐리고 눌리지 않음.
 * 화면 낭독은 라디오 버튼 묶음으로 읽음 ("4명, 선택됨")
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun CapacityPicker(ui: UserQuestFormUiState, onPick: (Int) -> Unit) {
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CAPACITY_CHOICES.forEach { n ->
            CapacityPill(
                n = n,
                selected = n == ui.capacity,
                enabled = isCapacitySelectable(n, ui.editing, ui.memberCount),
                onClick = { onPick(n) },
            )
        }
    }
}

/** 정원 알약 하나. 크기는 최소 44dp 동그라미, 고른 것은 "4명" 글자만큼 넓어짐 */
@Composable
private fun CapacityPill(n: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = PILL_MIN_SIZE)
            .widthIn(min = PILL_MIN_SIZE)
            .alpha(if (enabled) 1f else DISABLED_PILL_ALPHA)
            .clip(CircleShape)
            .background(if (selected) scheme.primary else scheme.surfaceContainerHighest)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "${n}명" }
            .padding(horizontal = if (selected) 14.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (selected) "${n}명" else "$n",
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 달력으로 날짜 고르기. range 밖의 날은 누를 수 없음 */
@OptIn(ExperimentalMaterial3Api::class) // DatePicker
@Composable
private fun DateDialog(initial: LocalDate, range: DateRange, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toPickerMillis(),
        selectableDates = remember(range) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = isSelectableDay(utcTimeMillis, range)
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(pickerMillisToDate(it)) }
                    onDismiss()
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    ) {
        DatePicker(state = state, showModeToggle = false) // 달력만 (글자로 입력하는 모드는 뺌)
    }
}
