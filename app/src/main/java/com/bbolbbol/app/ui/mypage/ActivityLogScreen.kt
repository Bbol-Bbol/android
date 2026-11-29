package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// 활동 일지 (마이페이지 "내 활동" 카드의 [전체 보기 >] → 이 화면)
//
//   ActivityLogUiState  : 화면 상태 (목록 + 카테고리 이름)
//   ActivityLogViewModel: 아래 API 호출
//   ActivityLogScreen   : 화면 (AppNavHost의 composable<Route.ActivityLog>에서 부름)
//
// 쓰는 API (ApiService.kt, api-docs 기준):
//   GET /users/me/completions   활동 일지. 최신순, 방문 하나 = 한 줄. cursor로 20개씩 이어 받음
//                               earnedPoint = 기본 점수 + 사진 보너스, photoUrl은 사진 없으면 null
//   GET /place-categories       카테고리 코드 → 이름
// =====================================================================================

data class ActivityLogUiState(
    val completions: Paged<CompletionLogItem> = Paged(), // 활동 일지 (방문 하나 = 한 줄)
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories)
) {
    /** 카테고리 코드를 화면용 이름으로. 이름 목록을 아직 못 받았으면 코드 그대로 */
    fun categoryName(code: String) = categoryNames[code] ?: code
}

class ActivityLogViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ActivityLogUiState())
    val ui = _ui.asStateFlow()

    init {
        // 이 화면은 열 때마다 새로 만들어져서(뒤로 가면 사라짐) init에서 한 번만 불러오면 됨
        loadCategories()
        loadMoreCompletions()
    }

    /** 카테고리 이름. 실패해도 코드로 대신 보여주면 돼서 에러로 치지 않음 */
    private fun loadCategories() {
        viewModelScope.launch {
            fetchCategoryNames().onSuccess { names -> _ui.update { it.copy(categoryNames = names) } } // MyPageCommon.kt
        }
    }

    /** 활동 일지 다음 페이지. 기간 제한 없이 최신순으로 전부. 이미 받는 중이거나 끝까지 받았으면 아무것도 안 함 */
    fun loadMoreCompletions() {
        val cur = _ui.value.completions
        if (cur.loading || (cur.loaded && !cur.hasNext)) return
        _ui.update { it.copy(completions = it.completions.copy(loading = true, error = null)) }
        viewModelScope.launch {
            apiCall { Network.api.completionLog(cursor = cur.nextCursor) }
                .onSuccess { page ->
                    _ui.update {
                        it.copy(
                            completions = it.completions.copy(
                                items = it.completions.items + page.completions,
                                nextCursor = page.nextCursor,
                                hasNext = page.hasNext,
                                loaded = true,
                                loading = false,
                            ),
                        )
                    }
                }
                .onFailure { e ->
                    _ui.update { it.copy(completions = it.completions.copy(loading = false, error = e.message)) }
                }
        }
    }
}

/**
 * 활동 일지 화면.
 * onBack: 왼쪽 위 화살표. AppNavHost가 마이페이지로 돌려보냄
 */
@Composable
fun ActivityLogScreen(onBack: () -> Unit, vm: ActivityLogViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    val list = ui.completions
    SubPageLayout(
        title = "활동 일지",
        onBack = onBack,
        // 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에 (MyPageCommon.kt의 SubPageLayout)
        centerMessage = when {
            // 첫 페이지부터 실패 (인터넷 끊김 등). 뒤로 갔다가 다시 열면 처음부터 다시 받음
            list.firstPageError != null -> CenterMessage.Error(list.firstPageError.orEmpty())
            // 기록이 하나도 없음
            list.isEmptyLoaded -> CenterMessage.Empty("아직 도착 인증한 장소가 없어요.\n지도에서 가까운 장소를 찾아보세요!")
            else -> null
        },
    ) {
        // 기록이 길어질 수 있어서 LazyColumn
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            completionLogItems(ui, vm)
        }
    }
}

/** 한 카드 = 도착 인증 한 번(방문 하나). 점수는 기본 점수 + 사진 보너스 합계 */
private fun LazyListScope.completionLogItems(ui: ActivityLogUiState, vm: ActivityLogViewModel) {
    val list = ui.completions
    items(list.items, key = { "c${it.completionId}" }) { c ->
        // MyPageCommon.kt의 MyPageCard: 마이페이지 다른 카드와 같은 모양 (흰 바탕, shapes.medium, 테두리 없음)
        MyPageCard {
            Column(Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), verticalArrangement = Arrangement.spacedBy(4.dp)) { // 제목 줄 없는 카드 여백 (MyPageCommon.kt)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.placeName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatPointGain(c.earnedPoint), // "+15점" (MyPageCommon.kt)
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                // 사진은 이미지 라이브러리(Coil 등)가 아직 없어서 "사진 있음" 표시만 함
                val photo = if (c.photoUrl != null) " · 사진 있음" else ""
                Text(
                    "${ui.categoryName(c.category)} · ${formatDateTime(c.completedAt)}$photo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (c.address.isNotEmpty()) {
                    Text(c.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    // 목록 끝: 다음 페이지 자동 받기 / 로딩 / 중간 페이지 실패 문구.
    // 빈 목록 문구와 첫 페이지 실패 문구는 ActivityLogScreen의 centerMessage가 화면 가운데에 띄움
    pagingFooter(list, onLoadMore = vm::loadMoreCompletions)
}
