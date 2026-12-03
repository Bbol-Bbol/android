package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.UserQuestListResponse
import com.bbolbbol.app.data.UserQuestNetwork
import com.bbolbbol.app.data.UserQuestRole
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.userQuestCall
import com.bbolbbol.app.ui.mypage.CenterMessage
import com.bbolbbol.app.ui.mypage.CenteredProgress
import com.bbolbbol.app.ui.mypage.Paged
import com.bbolbbol.app.ui.mypage.SubPageLayout
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.mypage.firstPageError
import com.bbolbbol.app.ui.mypage.pagingFooter
import com.bbolbbol.app.ui.theme.PillTabs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 내 같이 퀘스트 (마이페이지의 "내 같이 퀘스트" 줄, 같이 퀘스트 목록의 [내 퀘스트] → 이 화면)
//
//   [전체] [만든 것] [참여한 것]       ← 위 탭 (아래 목록 요청의 role 값)
//   퀘스트 카드들                    ← 끝났거나 성공한 퀘스트도 나옴. 최신순, 끝까지 내리면 자동으로 다음 쪽
//
// 쓰는 API (UserQuestApi.kt):
//   GET users/me/user-quests   내가 만들었거나 참여한 퀘스트. role = CREATED(만든 것) 또는 JOINED(참여한 것), 안 보내면 둘 다
//   GET place-categories       카테고리 코드 → 이름
// =====================================================================================

/** 목록 필터. role은 서버에 보내는 값 (null이면 보내지 않음 = 둘 다) */
enum class MineFilter(val label: String, val role: String?, val emptyText: String) {
    ALL("전체", null, "아직 만들거나 참여한 파티가 없어요.\n홈의 파티 퀘스트 카드에서 찾아보세요!"),
    CREATED("만든 것", UserQuestRole.CREATED, "내가 만든 퀘스트가 없어요."),
    JOINED("참여한 것", UserQuestRole.JOINED, "참여한 퀘스트가 없어요."),
}

data class UserQuestMineUiState(
    val filter: MineFilter = MineFilter.ALL,
    val quests: Paged<UserQuestSummary> = Paged(),
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories)
)

class UserQuestMineViewModel : ViewModel() {
    private val _ui = MutableStateFlow(UserQuestMineUiState())
    val ui = _ui.asStateFlow()

    // shouldRefreshOnResume이 보는 값: 화면이 보이기 시작한 횟수와, 전에 다시 보인 적이 있는지
    private var starts = 0
    private var resumedBefore = false

    // 먼저 보낸 요청의 응답이 늦게 와서 새 목록을 덮지 않도록 취소하려고 들고 있음.
    // 처음부터 받기와 이어 받기는 따로 둠 (하나를 같이 쓰면 이어 받기가 처음부터 받기의 Job을 덮어써서 취소가 새어 나감)
    private var refreshJob: Job? = null
    private var moreJob: Job? = null

    init {
        // 카테고리 이름. 실패해도 코드로 대신 보여주면 돼서 에러로 치지 않음
        viewModelScope.launch {
            fetchCategoryNames().onSuccess { names -> _ui.update { it.copy(categoryNames = names) } }
        }
        // 첫 쪽은 화면이 열리는 전환(약 0.7초)이 끝나기를 기다리지 않고 만들어질 때 바로 받음
        refresh(silent = false)
    }

    /** 화면이 보이기 시작할 때마다 부름 (ON_START). 전환이 끝나기 전에 떠났다 돌아온 것도 세려고 onResume과 따로 둠 */
    fun onStart() {
        starts++
    }

    /**
     * 화면이 보일 때마다 부름 (ON_RESUME). 처음 들어온 것은 받지 않음 (init에서 이미 받음).
     * 그 밖에(상세에서 돌아옴, 들어오자마자 떠났다 돌아옴 등)는 보이는 목록을 둔 채 조용히 다시 받음 (shouldRefreshOnResume)
     */
    fun onResume() {
        val due = shouldRefreshOnResume(starts, resumedBefore)
        resumedBefore = true
        if (due) refresh(silent = true)
    }

    /** 필터 탭. 같은 탭을 다시 누르면 아무것도 안 함. 다르면 목록을 비우고 첫 쪽부터 */
    fun selectFilter(filter: MineFilter) {
        if (filter == _ui.value.filter) return
        _ui.update { it.copy(filter = filter) }
        refresh(silent = false)
    }

    /** 첫 쪽 받기에 실패했을 때 [다시 시도] */
    fun retry() = refresh(silent = false)

    /**
     * 처음 쪽부터 다시 받음. silent이고 보이는 목록이 있으면 목록을 그대로 두었다가 응답이 오면 바꿔 끼움 (실패해도 목록을 그대로 둠).
     * 받던 쪽 요청은 모두 취소함 (이어 받기가 예전 목록 뒤에 붙는 것도, 예전 필터의 첫 쪽이 새 탭에 나타나는 것도 막음)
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

    /** 다음 쪽. pagingFooter가 목록 끝이 보일 때 부름. 이미 받는 중이거나 끝까지 받았으면 아무것도 안 함 */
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
        userQuestCall { UserQuestNetwork.api.mine(role = _ui.value.filter.role, cursor = cursor) }
}

/**
 * 내 같이 퀘스트 화면.
 *   onBack      : 왼쪽 위 화살표 (마이페이지나 목록으로)
 *   onOpenDetail: 퀘스트 카드 → 상세
 */
@Composable
fun UserQuestMineScreen(
    onBack: () -> Unit,
    onOpenDetail: (id: Long) -> Unit,
    vm: UserQuestMineViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    // 화면이 보일 때마다 부름: 처음 들어왔을 때는 ViewModel이 이미 받았으므로 건너뛰고, 상세에서 돌아오면(들어오자마자 떠났다 돌아온 것도) 조용히 다시 받음
    StartAndResumeEffect(onStart = vm::onStart, onResume = vm::onResume)

    val list = ui.quests
    SubPageLayout(
        title = "내 파티 퀘스트",
        onBack = onBack,
        // 받아 봤는데 정말 한 줄도 없을 때만 (빈 쪽이어도 hasNext면 아직 받는 중)
        centerMessage = if (isQuestListEmpty(list)) CenterMessage.Empty(ui.filter.emptyText) else null,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                PillTabs(
                    labels = MineFilter.entries.map { it.label },
                    selected = ui.filter.ordinal,
                    strong = false,
                ) { index -> vm.selectFilter(MineFilter.entries[index]) }
            }
            list.firstPageError?.let { error -> item { ErrorWithRetry(error, vm::retry) } }
            if (!list.loaded && list.error == null) item { CenteredProgress() }
            items(list.items, key = { it.userQuestId }) { q ->
                QuestSummaryCard(q, ui.categoryNames) { onOpenDetail(q.userQuestId) }
            }
            // 목록 끝: 다음 쪽 자동 받기, 로딩 동그라미, 중간 쪽 실패 문구
            pagingFooter(list, onLoadMore = vm::loadMore)
        }
    }
}
