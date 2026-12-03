package com.bbolbbol.app.ui.userquest

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.UserQuestListResponse
import com.bbolbbol.app.data.UserQuestNetwork
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.userQuestCall
import com.bbolbbol.app.ui.map.granted
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.CenteredError
import com.bbolbbol.app.ui.mypage.CenteredProgress
import com.bbolbbol.app.ui.mypage.MyPageCard
import com.bbolbbol.app.ui.mypage.Paged
import com.bbolbbol.app.ui.mypage.SubPageLayout
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.mypage.firstPageError
import com.bbolbbol.app.ui.mypage.pagingFooter
import com.bbolbbol.app.ui.theme.PillTabs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 같이 퀘스트 목록 (홈의 같이 퀘스트 카드 → 이 화면)
// 홈 카드의 [코드로 참여]·[만들기]로 들어오면 열리자마자 코드 창을 띄우거나 만들기로 넘어감 (UserQuestListEntry)
//
// 위에서 아래로:
//   1. 안내 카드   [만들기] [코드로 참여] [내 퀘스트]
//   2. 범위 탭     [근처] [전체]   내 위치를 알 때만 [근처]가 있음 (모르면 [전체]만)
//   3. 퀘스트 카드  모집 중인 공개 퀘스트를 최신순으로. 끝까지 내리면 자동으로 다음 쪽 (MyPageCommon.kt의 Paged, pagingFooter)
//
// 쓰는 API (UserQuestApi.kt):
//   GET user-quests               공개 목록. 위치를 보내면 반경 3km 안만 나오고 거리가 채워짐
//   GET user-quests/codes/{code}  [코드로 참여] (찾은 퀘스트의 상세에서 [참여하기])
//   GET place-categories          카테고리 코드 → 이름
//
// 내 위치는 권한이 이미 있을 때만 받음 (여기서는 권한을 요청하지 않음. 지도 탭이나 퀘스트 상세에서 요청함)
// =====================================================================================

/** 내 위치를 이만큼(ms) 기다려 보고, 못 알면 위치 없이 [전체]로 목록을 받음. 나중에 위치를 알게 되면 [근처]가 생김 */
private const val LOCATION_WAIT_MS = 1500L

data class UserQuestListUiState(
    val scope: ListScope = ListScope.ALL,
    val hasLocation: Boolean = false, // 내 위치를 아는지. 모르면 [근처]를 고를 수 없음
    val quests: Paged<UserQuestSummary> = Paged(),
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories)
    // [코드로 참여] 창
    val codeDialogOpen: Boolean = false,
    val code: String = "",
    val codeError: String? = null,
    val codeSearching: Boolean = false,
    val foundQuestId: Long? = null, // 코드로 찾은 퀘스트. 화면이 상세로 넘어가고 나면 비움 (consumeFound)
)

class UserQuestListViewModel : ViewModel() {
    private val _ui = MutableStateFlow(UserQuestListUiState())
    val ui = _ui.asStateFlow()

    private var lat: Double? = null
    private var lng: Double? = null
    private var started = false // 목록을 처음 받기 시작했는지 (start)

    // shouldRefreshOnResume이 보는 값. starts(화면이 보이기 시작한 횟수)는 위의 started(처음 받기)와 다름
    private var starts = 0
    private var resumedBefore = false

    // 먼저 보낸 요청의 응답이 늦게 와서 새 목록을 덮지 않도록 취소하려고 들고 있음.
    // 처음부터 받기와 이어 받기는 따로 둠: 하나를 같이 쓰면 이어 받기가 처음부터 받기의 Job을 덮어써서,
    // 범위를 바꿔도 취소되지 않은 예전 범위의 첫 쪽이 새 탭에 나타날 수 있음
    private var refreshJob: Job? = null
    private var moreJob: Job? = null
    private var codeJob: Job? = null

    init {
        // 카테고리 이름. 실패해도 코드로 대신 보여주면 돼서 에러로 치지 않음
        viewModelScope.launch {
            fetchCategoryNames().onSuccess { names -> _ui.update { it.copy(categoryNames = names) } }
        }
    }

    /** 화면이 보이는 동안 내 위치를 알 때마다 부름. 받은 값은 [근처]를 고르거나 다시 받을 때 씀 (목록을 새로 받지는 않음) */
    fun setLocation(lat: Double, lng: Double) {
        this.lat = lat
        this.lng = lng
        if (!_ui.value.hasLocation) _ui.update { it.copy(hasLocation = true) }
    }

    /** 위치를 알았거나, 기다릴 만큼 기다려서(위치 없이) 목록을 처음 받기 시작할 때 한 번 부름 */
    fun start() {
        if (started) return
        started = true
        _ui.update { it.copy(scope = startScope(hasLocation = lat != null)) }
        refresh(silent = false)
    }

    /** 화면이 보이기 시작할 때마다 부름 (ON_START). 전환이 끝나기 전에 떠났다 돌아온 것도 세려고 onResume과 따로 둠 */
    fun onStart() {
        starts++
    }

    /**
     * 화면이 보일 때마다 부름 (ON_RESUME). 처음 들어온 것은 받지 않음: 처음 받기는 start가 하므로 두 번 받지 않음
     * (위치 권한이 없으면 start가 먼저 나가는데, 화면 전환이 끝나고 오는 첫 ON_RESUME이 같은 요청을 또 보내던 것).
     * 그 밖에(상세에서 돌아옴, 들어오자마자 떠났다 돌아옴 등)는 보이는 목록을 둔 채 조용히 다시 받음 (shouldRefreshOnResume)
     */
    fun onResume() {
        val due = shouldRefreshOnResume(starts, resumedBefore)
        resumedBefore = true
        if (started && due) refresh(silent = true)
    }

    fun selectScope(next: ListScope) {
        val s = _ui.value
        if (next == s.scope || (next == ListScope.NEARBY && !s.hasLocation)) return
        _ui.update { it.copy(scope = next) }
        refresh(silent = false)
    }

    /** 첫 쪽 받기에 실패했을 때 [다시 시도] */
    fun retry() = refresh(silent = false)

    /**
     * 처음 쪽부터 다시 받음. silent이고 보이는 목록이 있으면 목록을 그대로 두었다가 응답이 오면 바꿔 끼움 (실패해도 목록을 그대로 둠).
     * 받던 쪽 요청은 모두 취소함: 이어 받기가 예전 목록 뒤에 붙는 것도, 예전 범위의 첫 쪽이 새 탭에 나타나는 것도 막음
     */
    private fun refresh(silent: Boolean) {
        val keep = silent && _ui.value.quests.items.isNotEmpty()
        refreshJob?.cancel()
        moreJob?.cancel()
        _ui.update { it.copy(quests = if (keep) it.quests.copy(loading = false, error = null) else Paged()) }
        refreshJob = viewModelScope.launch {
            fetch(cursor = null)
                .onSuccess { page ->
                    // 새로 받는 동안 이어 받기가 나갔다면(옛 목록의 다음 쪽) 그 응답은 새 목록에 붙으면 안 됨
                    moreJob?.cancel()
                    _ui.update { it.copy(quests = firstQuestPage(page)) }
                }
                .onFailure { e -> if (!keep) _ui.update { it.copy(quests = it.quests.copy(error = e.message)) } }
        }
    }

    /**
     * 다음 쪽. pagingFooter가 목록 끝이 보일 때 부름. 이미 받는 중이거나 끝까지 받았으면 아무것도 안 함.
     * 받은 쪽이 비어 있어도 hasNext면 목록 끝이 계속 보여서 또 부름 (공개 목록은 반경으로 거른 뒤 빈 쪽이 올 수 있음)
     */
    fun loadMore() {
        val cur = _ui.value.quests
        if (cur.loading || !cur.loaded || !cur.hasNext) return
        _ui.update { it.copy(quests = it.quests.copy(loading = true, error = null)) }
        moreJob = viewModelScope.launch {
            fetch(cur.nextCursor)
                .onSuccess { page -> _ui.update { it.copy(quests = it.quests.withNextPage(page)) } }
                .onFailure { e -> _ui.update { it.copy(quests = it.quests.copy(loading = false, error = e.message)) } }
        }
    }

    private suspend fun fetch(cursor: Long?): Result<UserQuestListResponse> =
        if (_ui.value.scope == ListScope.NEARBY && lat != null && lng != null) {
            userQuestCall { UserQuestNetwork.api.list(lat = lat, lng = lng, radius = UserQuestRules.NEAR_RADIUS_M, cursor = cursor) }
        } else {
            userQuestCall { UserQuestNetwork.api.list(cursor = cursor) }
        }

    // ---- 코드로 참여 (코드로 퀘스트를 찾아 상세를 엶. 참여는 상세의 [참여하기])

    fun openCodeDialog() {
        codeJob?.cancel()
        _ui.update { it.copy(codeDialogOpen = true, code = "", codeError = null, codeSearching = false) }
    }

    /** 창을 닫음. 찾는 중이던 요청은 취소해서, 늦게 온 응답이 닫은 뒤에 상세로 넘기지 못하게 함 */
    fun closeCodeDialog() {
        codeJob?.cancel()
        _ui.update { it.copy(codeDialogOpen = false, codeError = null, codeSearching = false) }
    }

    /** 입력을 담음. 공유 문구를 통째로 붙여 넣으면 그 안의 코드를 뽑아 담음 (shareCodeFieldValue) */
    fun onCode(text: String) = _ui.update { it.copy(code = shareCodeFieldValue(text), codeError = null) }

    /**
     * 입력한 코드로 퀘스트를 찾음. 코드로 쓸 수 없는 이유가 있으면 서버를 부르지 않고 알림.
     * 찾으면 foundQuestId가 채워지고 화면이 상세로 넘어감
     */
    fun findByCode() {
        if (_ui.value.codeSearching) return
        val code = extractShareCode(_ui.value.code)
        val problem = shareCodeProblem(code)
        if (problem != null) {
            _ui.update { it.copy(codeError = problem) }
            return
        }
        _ui.update { it.copy(codeSearching = true, codeError = null) }
        codeJob?.cancel()
        codeJob = viewModelScope.launch {
            userQuestCall { UserQuestNetwork.api.detailByCode(code) }
                // 그 사이 창을 닫았거나 다시 열었으면(찾는 중 표시가 꺼졌음) 이 응답은 버림
                .onSuccess { d ->
                    _ui.update {
                        if (it.codeSearching) it.copy(codeSearching = false, codeDialogOpen = false, foundQuestId = d.userQuestId) else it
                    }
                }
                .onFailure { e ->
                    _ui.update { if (it.codeSearching) it.copy(codeSearching = false, codeError = codeLookupMessage(e)) else it }
                }
        }
    }

    fun consumeFound() = _ui.update { it.copy(foundQuestId = null) }
}

/**
 *   onOpenDetail: 퀘스트 카드, 코드로 찾은 퀘스트 → 상세
 *   onCreate    : [만들기] → 만들기 화면
 *   onOpenMine  : [내 퀘스트] → 내 퀘스트 화면
 */
@Composable
fun UserQuestListScreen(
    onBack: () -> Unit,
    onOpenDetail: (id: Long) -> Unit,
    onCreate: () -> Unit,
    onOpenMine: () -> Unit,
    vm: UserQuestListViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 내 위치: 권한이 이미 있을 때만 받음. 있으면 처음 위치가 잡히는 것을 잠깐 기다려서 [근처]로 시작하고,
    // 못 잡으면 위치 없이 [전체]로 시작함. 권한이 없으면 기다릴 이유가 없어서 바로 시작함
    val myLocation = rememberFineLocation()
    val canLocate = remember { context.granted(Manifest.permission.ACCESS_FINE_LOCATION) }
    var waited by remember { mutableStateOf(!canLocate) }
    LaunchedEffect(canLocate) {
        if (canLocate) {
            delay(LOCATION_WAIT_MS)
            waited = true
        }
    }
    val lat = myLocation?.latitude
    val lng = myLocation?.longitude
    SideEffect { if (lat != null && lng != null) vm.setLocation(lat, lng) } // 5초마다 오는 새 위치로 갱신 (목록은 안 받음)
    LaunchedEffect(lat != null, waited) { if (lat != null || waited) vm.start() }

    // 상세에서 돌아왔을 때 조용히 다시 받음 (처음 들어왔을 때는 start가 받으므로 건너뜀. 들어오자마자 떠났다 돌아온 것도 다시 받음)
    StartAndResumeEffect(onStart = vm::onStart, onResume = vm::onResume)

    // 홈 카드의 [코드로 참여]·[만들기]로 들어왔으면 이어서 함 (처음 그려질 때 한 번. 꺼내면 비워져서 돌아와도 다시 안 함)
    LaunchedEffect(Unit) {
        when (UserQuestListEntry.take()) {
            ListEntryAction.JOIN_BY_CODE -> vm.openCodeDialog()
            ListEntryAction.CREATE -> onCreate()
            null -> Unit
        }
    }

    // 코드로 찾은 퀘스트가 있으면 상세로
    LaunchedEffect(ui.foundQuestId) {
        ui.foundQuestId?.let {
            vm.consumeFound()
            onOpenDetail(it)
        }
    }

    val list = ui.quests
    SubPageLayout(title = "파티 퀘스트", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { IntroCard(onCreate = onCreate, onFind = vm::openCodeDialog, onOpenMine = onOpenMine) }
            item {
                // 위치를 모르면 [전체]만 있음
                val scopes = if (ui.hasLocation) ListScope.entries else listOf(ListScope.ALL)
                PillTabs(
                    labels = scopes.map { it.label },
                    selected = scopes.indexOf(ui.scope).coerceAtLeast(0),
                    strong = false,
                ) { index -> vm.selectScope(scopes[index]) }
            }
            if (!ui.hasLocation && list.loaded) {
                item {
                    Text(
                        "내 위치를 알 수 없어서 전체 퀘스트만 보여요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // 첫 쪽을 받는 중, 실패, 비어 있음. 목록이 있으면 아래 카드들이 보임
            list.firstPageError?.let { error -> item { ErrorWithRetry(error, vm::retry) } }
            if (!list.loaded && list.error == null) item { CenteredProgress() }
            if (isQuestListEmpty(list)) {
                item { EmptyBlock(ui.scope, onShowAll = { vm.selectScope(ListScope.ALL) }) }
            }
            items(list.items, key = { it.userQuestId }) { q ->
                QuestSummaryCard(q, ui.categoryNames) { onOpenDetail(q.userQuestId) }
            }
            // 목록 끝: 다음 쪽 자동 받기, 로딩 동그라미, 중간 쪽 실패 문구. 빈 쪽이어도 hasNext면 계속 받음
            pagingFooter(list, onLoadMore = vm::loadMore)
        }
    }

    if (ui.codeDialogOpen) CodeDialog(ui, vm)
}

/** 맨 위 안내와 버튼들 */
@Composable
private fun IntroCard(onCreate: () -> Unit, onFind: () -> Unit, onOpenMine: () -> Unit) {
    MyPageCard {
        Column(
            Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("친구와 함께 도착해요", style = MaterialTheme.typography.titleMedium)
            Text(
                "장소와 수행일을 정해 초대 코드를 나누세요. 수행일에 장소에서 2명 이상 인증하면 인증한 사람 모두 +${UserQuestRules.BONUS_POINT}점을 받아요(하루 한 번).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) { Text("파티 만들기") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onFind, modifier = Modifier.weight(1f)) { Text("코드로 참여") }
                OutlinedButton(onClick = onOpenMine, modifier = Modifier.weight(1f)) { Text("내 파티") }
            }
        }
    }
}

/** 목록을 못 받았을 때: 빨간 문구와 [다시 시도] */
@Composable
internal fun ErrorWithRetry(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CenteredError(message)
        TextButton(onClick = onRetry) { Text("다시 시도") }
    }
}

/** 받아 봤는데 한 줄도 없을 때. 근처가 비었으면 [전체 보기]로 넓혀 볼 수 있음 */
@Composable
private fun EmptyBlock(scope: ListScope, onShowAll: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (scope == ListScope.NEARBY) "근처에 모집 중인 퀘스트가 없어요." else "아직 모집 중인 퀘스트가 없어요.\n직접 만들어 보세요!",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (scope == ListScope.NEARBY) TextButton(onClick = onShowAll) { Text("전체 보기") }
    }
}

/** [코드로 참여] 창. 코드로 퀘스트를 찾아 상세를 엶(참여는 상세의 [참여하기]). 쓸 수 없는 코드면 [찾기]를 누를 때 이유를 입력칸 아래에 알림 */
@Composable
private fun CodeDialog(ui: UserQuestListUiState, vm: UserQuestListViewModel) {
    // [찾기] 버튼과 키보드의 검색이 같은 조건으로 동작함 (꺼져 있을 때는 키보드의 검색도 아무 일 안 함)
    val canFind = ui.code.isNotBlank() && !ui.codeSearching
    AlertDialog(
        onDismissRequest = vm::closeCodeDialog,
        title = { Text("코드로 참여") },
        text = {
            QuestTextField(
                value = ui.code,
                onValueChange = vm::onCode,
                label = "초대 코드",
                modifier = Modifier.fillMaxWidth(),
                placeholder = "예: $SHARE_CODE_EXAMPLE",
                // 에러가 있으면 그것을, 없으면 입력 방법을 칸 아래에 보여줌
                error = ui.codeError,
                hint = "친구에게 받은 6자리 코드를 넣어 주세요. 공유 문구를 통째로 붙여 넣어도 돼요.",
                // 창 바탕이 이미 연보라(surfaceContainerHigh)라서 칸은 흰 알약으로 두고, 흰 칸이 창에서 보이게 평소에도 얇은 테두리를 둠
                containerColor = MaterialTheme.colorScheme.surface,
                restingBorder = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (canFind) vm.findByCode() }),
            )
        },
        confirmButton = {
            TextButton(onClick = vm::findByCode, enabled = canFind) {
                Text(if (ui.codeSearching) "찾는 중..." else "찾기")
            }
        },
        dismissButton = { TextButton(onClick = vm::closeCodeDialog) { Text("취소") } },
    )
}
