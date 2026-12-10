package com.bbolbbol.app.ui.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.toRoute
import com.bbolbbol.app.data.PlaceReviewItem
import com.bbolbbol.app.data.ReviewNetwork
import com.bbolbbol.app.data.ReviewReportRequest
import com.bbolbbol.app.data.reviewCall
import com.bbolbbol.app.data.reviewCallNoData
import com.bbolbbol.app.ui.mypage.CenteredError
import com.bbolbbol.app.ui.mypage.CenteredProgress
import com.bbolbbol.app.ui.mypage.EmptyText
import com.bbolbbol.app.ui.mypage.Paged
import com.bbolbbol.app.ui.mypage.PhotoViewerDialog
import com.bbolbbol.app.ui.mypage.PickedPhoto
import com.bbolbbol.app.ui.mypage.ProfileAvatar
import com.bbolbbol.app.ui.mypage.RemotePhoto
import com.bbolbbol.app.ui.mypage.SubPageLayout
import com.bbolbbol.app.ui.mypage.expandTouchArea
import com.bbolbbol.app.ui.mypage.firstPageError
import com.bbolbbol.app.ui.theme.QuestGoalDash
import com.bbolbbol.app.ui.theme.QuestRewardBg
import com.bbolbbol.app.ui.theme.QuestRewardInk
import com.bbolbbol.app.ui.theme.QuestRewardPink
import com.bbolbbol.app.ui.theme.QuestRod
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

// =====================================================================================
// 장소 한줄평 화면 (도착 인증한 사람만 방문 하나에 하나씩 남기는 키워드 + 한 줄 후기)
//
// 위에서 아래로:
//   ← {장소 이름} 한줄평
//   한줄평 12                      장소 전체의 한줄평 수 (숨긴 것 제외)
//   키워드 집계 카드               많이 고른 키워드 3개의 막대와 개수. 한줄평이 없으면 숨김
//   나와 취향이 비슷한 사람         자기 정보를 공개한 사람 중 나와 관심사가 겹치는 사람의 한줄평 3개까지 (연보라 카드). 없으면 숨김.
//                                  같은 한줄평이 아래 목록에도 그대로 나옴
//   안 쓴 방문 배너                "한줄평을 안 쓴 방문이 2번 있어요" [한줄평 쓰기]. 쓸 수 있는 방문이 있을 때만
//   한줄평 목록                    최신순. 끝에 닿으면 다음 쪽을 받음
//     남의 한줄평: 프로필, 닉네임, "12월 6일 방문", 내용, 사진(누르면 크게 보기), 키워드 칩, ⋮ → [신고하기]
//     내 한줄평  : 연보라 테두리와 "내 한줄평" 뱃지, [수정] [삭제]. 숨겨졌으면 "신고가 쌓여 다른 사람에게는 보이지 않아요"
//     쓴 사람이 자기 정보를 공개한 한줄평은 날짜 앞에 "20대 · 남성 · 카페 · "가 붙음 (나와 겹치는 관심사는 보라색)
//
// 시트와 창 (같은 폴더의 파일):
//   ReviewVisitPickerSheet.kt  방문 고르기 (쓸 수 있는 방문이 2개 이상일 때만)
//   ReviewEditorSheet.kt       쓰기·고치기
//   ReviewDialogs.kt           신고 사유 고르기, 삭제 확인
//
// 쓰는 API (ReviewApi.kt): 장소 한줄평, 키워드 목록, 쓰기, 고치기, 사진 올리기·떼기, 지우기, 신고
// 그 밖에 팀 API 둘: 카테고리 이름(쓴 사람의 관심사 글자), 내 온보딩 값(쓰기 시트의 "내 정보도 함께 보이기" 미리보기)
// 상태를 바꾸는 규칙은 PlaceReviewState.kt, 문구는 ReviewLogic.kt (둘 다 화면 없이 테스트함)
// =====================================================================================

/** 안내가 떠 있는 시간(ms) */
private const val NOTICE_MS = 4000L

/** SavedStateHandle에 적어 두는 표시: 쓰기로 바로 열기(writeCompletionId)를 이미 한 번 썼음 */
private const val KEY_WRITE_REQUEST_USED = "review.writeRequestUsed"

internal class PlaceReviewViewModel(private val savedStateHandle: SavedStateHandle) : ViewModel() {
    private val route = savedStateHandle.toRoute<PlaceReviewRoute>()

    private val _ui = MutableStateFlow(
        PlaceReviewUiState(
            placeName = route.placeName,
            // 앱이 죽었다 살아나 화면을 다시 만들 때 쓰기 시트가 또 열리지 않게, 이미 썼으면 넘기지 않음
            pendingWriteCompletionId = route.writeCompletionId.takeUnless { savedStateHandle.get<Boolean>(KEY_WRITE_REQUEST_USED) == true },
        ),
    )
    val ui = _ui.asStateFlow()

    // 목록 요청(첫 쪽, 다음 쪽)은 한 번에 하나만. 첫 쪽을 다시 받을 때 늦게 온 옛 쪽이 새 목록에 붙지 않게 취소하려고 들고 있음
    private var listJob: Job? = null
    private var noticeJob: Job? = null
    private var shareInfoJob: Job? = null

    init {
        loadTags()
        loadShareInfo()
        loadFirstPage(silent = false)
    }

    // ---- 목록

    /** 첫 쪽을 못 받았을 때 [다시 시도] */
    fun retry() = loadFirstPage(silent = false)

    /** silent면 보이는 목록을 둔 채 다시 받음 (쓰기·고치기·지우기 뒤, 목록이 어긋났을 때) */
    private fun loadFirstPage(silent: Boolean) {
        listJob?.cancel()
        _ui.update { if (silent) it.refreshingFirstPage() else it.loadingFirstPage() }
        listJob = viewModelScope.launch {
            reviewCall { ReviewNetwork.api.list(route.placeId) }
                .onSuccess { page ->
                    val noticeBefore = _ui.value.notice
                    _ui.update { it.withFirstPage(page) }
                    savedStateHandle[KEY_WRITE_REQUEST_USED] = true // 쓰기로 바로 열기는 여기서 한 번 쓰였음
                    // 첫 쪽이 안내를 띄웠으면(쓰기로 바로 열려던 방문에 이미 한줄평이 있음) 잠깐 뒤에 지움
                    if (_ui.value.notice != noticeBefore) clearNoticeLater()
                }
                .onFailure { e -> _ui.update { it.withFirstPageError(e) } }
        }
    }

    /** 목록 끝이 보이면 다음 쪽. 받는 중이거나 끝까지 받았으면 아무것도 안 함 */
    fun loadMore() {
        val next = _ui.value.startLoadingMore() ?: return
        _ui.value = next
        val cursor = next.list.nextCursor
        listJob = viewModelScope.launch {
            reviewCall { ReviewNetwork.api.list(route.placeId, cursor = cursor) }
                .onSuccess { page -> _ui.update { it.withMorePage(page) } }
                .onFailure { e -> _ui.update { it.withMorePageError(e) } }
        }
    }

    /** 키워드 목록과 한도. 이미 받았거나 받는 중이면 아무것도 안 함. 못 받았으면 쓰기 시트가 열릴 때와 시트의 [다시 시도]에서 다시 부름 */
    fun loadTags() {
        val cur = _ui.value
        if (cur.tagList != null || cur.tagListLoading) return
        _ui.update { it.copy(tagListLoading = true, tagListError = null) }
        viewModelScope.launch {
            reviewCall { ReviewNetwork.api.tags() }
                .onSuccess { list -> _ui.update { it.copy(tagList = list, tagListLoading = false) } }
                .onFailure { e -> _ui.update { it.copy(tagListLoading = false, tagListError = reviewErrorMessage(e)) } }
        }
    }

    /**
     * 쓴 사람 정보에 쓰는 값을 받음: 카테고리 이름(목록의 관심사 글자)과 내 온보딩 값(쓰기 시트의 미리보기).
     * 화면을 열 때와 쓰기 시트가 열릴 때마다 부름 (그 사이 개인정보 관리에서 온보딩을 고쳤으면 미리보기도 새 값이어야 함).
     * 받는 중이면 또 받지 않고, 카테고리 이름은 받아 둔 것이 있으면 다시 받지 않음. 못 받은 것은 지금 값을 그대로 둠
     */
    fun loadShareInfo() {
        if (shareInfoJob?.isActive == true) return
        shareInfoJob = viewModelScope.launch {
            val info = fetchShareInfo(withCategoryNames = _ui.value.categoryNames.isEmpty())
            _ui.update { it.withShareInfo(info.mine, info.categoryNames) }
        }
    }

    // ---- 쓰기, 고치기

    fun startWrite() = _ui.update { it.startWrite() }
    fun pickVisit(completionId: Long) = _ui.update { it.pickVisit(completionId) }
    fun writeForPickedVisit() = _ui.update { it.writeForPickedVisit() }
    fun closePicker() = _ui.update { it.closePicker() }
    fun startEdit(item: PlaceReviewItem) = _ui.update { it.startEdit(item) }
    fun editContent(text: String) = _ui.update { it.editContent(text) }
    fun toggleTag(code: String) = _ui.update { it.toggleTag(code) }
    fun setShareProfile(checked: Boolean) = _ui.update { it.editShareProfile(checked) }
    fun setPhoto(photo: PickedPhoto?) = _ui.update { it.editPhoto(photo) }
    fun closeEditor() = _ui.update { it.closeEditor() }

    /**
     * 쓰기 시트의 [남기기]. 보내기 전 검사에 걸리거나 이미 보내는 중이면 보내지 않음 (beginSubmit).
     * 한줄평을 보내고 사진을 골랐으면 이어서 올림 (ReviewEditorSheet.kt의 sendReview). 응답은 목록에 끼우지 않고 목록을 다시 받음
     */
    fun submit() {
        val started = _ui.value.beginSubmit()
        _ui.value = started.state
        val send = started.send ?: return
        viewModelScope.launch {
            val result = sendReview(send)
            finish(result.fold(onSuccess = { _ui.value.afterSubmitSuccess(photoDone = it) }, onFailure = { _ui.value.afterSubmitFailure(it) }))
        }
    }

    // ---- 지우기

    fun startDelete(item: PlaceReviewItem) = _ui.update { it.startDelete(item) }
    fun closeDelete() = _ui.update { it.closeDelete() }

    /** 삭제 확인 창의 [삭제] */
    fun confirmDelete() {
        val started = _ui.value.beginDelete()
        _ui.value = started.state
        val reviewId = started.send ?: return
        viewModelScope.launch {
            val result = reviewCallNoData { ReviewNetwork.api.delete(reviewId) }
            finish(result.fold(onSuccess = { _ui.value.afterDeleteSuccess() }, onFailure = { _ui.value.afterDeleteFailure(it) }))
        }
    }

    // ---- 신고

    fun startReport(item: PlaceReviewItem) = _ui.update { it.startReport(item) }
    fun pickReportReason(reason: String) = _ui.update { it.pickReportReason(reason) }
    fun closeReport() = _ui.update { it.closeReport() }

    /** 신고 창의 [신고하기] */
    fun confirmReport() {
        val started = _ui.value.beginReport()
        _ui.value = started.state
        val send = started.send ?: return
        viewModelScope.launch {
            val result = reviewCallNoData { ReviewNetwork.api.report(send.reviewId, ReviewReportRequest(send.reason)) }
            finish(
                result.fold(
                    onSuccess = { Outcome(_ui.value.afterReportSuccess(), reload = false) },
                    onFailure = { _ui.value.afterReportFailure(it) },
                ),
            )
        }
    }

    /** 동작이 끝난 상태를 반영하고, 안내가 있으면 잠깐 띄우고, 목록이 바뀌었으면 첫 쪽부터 다시 받음 */
    private fun finish(outcome: Outcome) {
        _ui.value = outcome.state
        clearNoticeLater()
        if (outcome.reload) loadFirstPage(silent = true)
    }

    /** 지금 떠 있는 안내를 잠깐 뒤에 지움. 그 사이 다른 안내로 바뀌었으면 그대로 둠 (새 안내가 자기 시간을 다시 잼) */
    private fun clearNoticeLater() {
        val shown = _ui.value.notice ?: return
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(NOTICE_MS)
            _ui.update { if (it.notice == shown) it.copy(notice = null) else it }
        }
    }
}

/**
 * 장소 한줄평 화면.
 * onBack: 왼쪽 위 화살표. 이 화면을 연 곳으로 돌아감 (ReviewRoutes.kt의 reviewGraph)
 */
@Composable
internal fun PlaceReviewScreen(onBack: () -> Unit, vm: PlaceReviewViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    // 오늘은 remember로 고정하지 않고 그릴 때마다 새로 봄 (화면을 연 채 자정을 넘겨도 다음에 그릴 때 "오늘", "어제"가 맞음)
    val today = reviewToday()

    SubPageLayout(title = reviewScreenTitle(ui.placeName), onBack = onBack, notice = ui.notice) {
        val error = ui.list.firstPageError
        when {
            // 없거나 닫힌 장소: 다시 시도해도 같아서 안내만
            ui.gone -> CenterArea { EmptyText(PLACE_GONE_MESSAGE) }
            error != null -> CenterArea { LoadError(error, onRetry = vm::retry) }
            // 첫 쪽을 받는 중. 다시 받는 중인데 보여 줄 목록이 없을 때도 동그라미
            // (빈 목록에서 첫 한줄평을 쓴 직후에 "아직 한줄평이 없어요"와 [한줄평 남기기]가 다시 보이지 않게)
            !ui.list.loaded || (ui.refreshing && ui.list.items.isEmpty()) -> CenterArea { CircularProgressIndicator(Modifier.size(28.dp)) }
            ui.list.items.isEmpty() -> CenterArea { EmptyReviews(canWrite = ui.canWrite, onWrite = vm::startWrite) }
            else -> ReviewList(
                ui = ui,
                today = today,
                onWrite = vm::startWrite,
                onEdit = vm::startEdit,
                onDelete = vm::startDelete,
                onReport = vm::startReport,
                onLoadMore = vm::loadMore,
            )
        }
    }

    // 방문 고르기 (쓸 수 있는 방문이 2개 이상일 때)
    ui.picker?.let { picker ->
        ReviewVisitPickerSheet(
            placeName = ui.placeName,
            picker = picker,
            writtenNotice = writtenVisitsNotice(ui.writtenVisits, today),
            today = today,
            onPick = vm::pickVisit,
            onConfirm = vm::writeForPickedVisit,
            onDismiss = vm::closePicker,
        )
    }

    // 쓰기·고치기
    ui.editor?.let { editor ->
        ReviewEditorSheet(
            editor = editor,
            tagList = ui.tagList,
            tagListError = ui.tagListError,
            shareRow = ui.shareRow,
            today = today,
            onLoadTags = vm::loadTags,
            onLoadShareInfo = vm::loadShareInfo,
            onToggleTag = vm::toggleTag,
            onContentChange = vm::editContent,
            onShareProfileChange = vm::setShareProfile,
            onPhotoChange = vm::setPhoto,
            onSubmit = vm::submit,
            onDismiss = vm::closeEditor,
        )
    }

    ui.report?.let { report ->
        ReviewReportDialog(report, onSelect = vm::pickReportReason, onConfirm = vm::confirmReport, onDismiss = vm::closeReport)
    }

    ui.delete?.let { delete ->
        ReviewDeleteDialog(delete, onConfirm = vm::confirmDelete, onDismiss = vm::closeDelete)
    }
}

// ---------------- 화면 가운데에 보이는 것 (받는 중, 실패, 빈 목록) ----------------

/** 상단 바 아래 영역의 정가운데 (좌우 20dp는 다른 하위 화면의 가운데 문구와 같은 여백) */
@Composable
private fun CenterArea(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { content() }
}

/** 첫 쪽을 못 받음: 이유와 [다시 시도] */
@Composable
private fun LoadError(message: String, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CenteredError(message)
        Button(onClick = onRetry) { Text("다시 시도") }
    }
}

/** 한줄평이 하나도 없음. 쓸 수 있는 방문이 있으면 [한줄평 남기기] */
@Composable
private fun EmptyReviews(canWrite: Boolean, onWrite: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EmptyText("아직 한줄평이 없어요.\n다녀온 첫 사람이 되어 보세요")
        if (canWrite) Button(onClick = onWrite) { Text("한줄평 남기기") }
    }
}

// ---------------- 목록 ----------------

@Composable
private fun ReviewList(
    ui: PlaceReviewUiState,
    today: LocalDate,
    onWrite: () -> Unit,
    onEdit: (PlaceReviewItem) -> Unit,
    onDelete: (PlaceReviewItem) -> Unit,
    onReport: (PlaceReviewItem) -> Unit,
    onLoadMore: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp), // 다른 하위 화면과 같은 바깥 여백
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (ui.totalCount > 0) item(key = "count") { ReviewCountLine(ui.totalCount) }
        if (ui.showTagCard) item(key = "tags") { TagCountCard(tagBars(ui.tagCounts)) }
        // 나와 취향이 비슷한 사람: 첫 쪽이 준 3개까지. 다음 쪽을 받아도 바뀌지 않음.
        // 같은 한줄평이 아래 목록에도 있어서 key를 따로 만듦 (similarRowKey. 같은 key가 둘이면 LazyColumn이 예외를 던짐)
        if (ui.showSimilar) {
            item(key = SIMILAR_TITLE_KEY) { SimilarTitle() }
            items(ui.similarItems, key = { similarRowKey(it.reviewId) }) { item ->
                ReviewCard(
                    item = item,
                    today = today,
                    categoryNames = ui.categoryNames,
                    similar = true,
                    onEdit = { onEdit(item) },
                    onDelete = { onDelete(item) },
                    onReport = { onReport(item) },
                )
            }
        }
        if (ui.showWriteBanner) {
            item(key = "banner") {
                WriteBanner(
                    title = writableBannerTitle(ui.writableVisits.size),
                    dates = writableBannerDates(ui.writableVisits, today),
                    enabled = !ui.refreshing,
                    onWrite = onWrite,
                )
            }
        }
        // key = 한줄평 id (다음 쪽이 오거나 목록을 다시 받아도 같은 줄로 알아봄)
        items(ui.list.items, key = { reviewRowKey(it.reviewId) }) { item ->
            ReviewCard(
                item = item,
                today = today,
                categoryNames = ui.categoryNames,
                similar = false,
                onEdit = { onEdit(item) },
                onDelete = { onDelete(item) },
                onReport = { onReport(item) },
            )
        }
        reviewListFooter(ui.list, onLoadMore)
    }
}

/**
 * 목록 끝: 다음 쪽이 있으면 이 줄이 보이는 순간 받고, 받는 중이면 동그라미, 다음 쪽을 못 받았으면 이유와 [다시 시도].
 * 세 경우의 key를 다르게 둬서, 받다가 실패한 뒤 다시 "다음 쪽 있음"이 되면 새 줄로 보고 다시 받음
 */
private fun LazyListScope.reviewListFooter(list: Paged<PlaceReviewItem>, onLoadMore: () -> Unit) {
    val error = list.error
    when {
        error != null -> item(key = "footer-error") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CenteredError(error, Modifier.padding(top = 8.dp))
                TextButton(onClick = onLoadMore) { Text("다시 시도") }
            }
        }
        list.loading -> item(key = "footer-loading") { CenteredProgress() }
        list.hasNext && list.nextCursor != null -> item(key = "footer-more") {
            LaunchedEffect(list.nextCursor) { onLoadMore() }
            CenteredProgress()
        }
    }
}

/** "한줄평 12": 장소 전체의 한줄평 수 (초안의 탭 글자 자리). 숫자만 보라색 */
@Composable
private fun ReviewCountLine(totalCount: Long) {
    val accent = SpanStyle(color = MaterialTheme.colorScheme.primary)
    Text(
        buildAnnotatedString {
            append("한줄평 ")
            withStyle(accent) { append("%,d".format(totalCount)) }
        },
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(start = 4.dp),
    )
}

/**
 * "나와 취향이 비슷한 사람" 칸의 제목. 바로 아래에 그 사람들의 한줄평이 연보라 카드로 이어짐 (ReviewCard의 similar).
 * "한줄평 12" 줄과 같은 왼쪽 선에 맞춤
 */
@Composable
private fun SimilarTitle() {
    Text(
        "나와 취향이 비슷한 사람",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

/** 집계 카드에서 키워드 이름 칸의 폭. 고정이라 이름 길이가 달라도 막대가 같은 선에서 시작함 */
private val TAG_NAME_WIDTH = 96.dp

/** 집계 카드에서 개수 칸의 폭. 고정이라 막대 끝선이 같음 */
private val TAG_COUNT_WIDTH = 36.dp

/**
 * 키워드 집계 카드: "방문한 사람들이 고른 키워드" + 많이 고른 3개의 막대와 개수.
 * 막대는 1위가 보라(primary), 나머지는 연보라(QuestGoalDash). 길이는 1위에 견준 비율
 */
@Composable
private fun TagCountCard(bars: List<TagBar>) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("방문한 사람들이 고른 키워드", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            bars.forEach { bar ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        bar.name,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(TAG_NAME_WIDTH),
                    )
                    Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(colors.surfaceVariant)) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(bar.fraction)
                                .clip(CircleShape)
                                .background(if (bar.top) colors.primary else QuestGoalDash),
                        )
                    }
                    Text(
                        "%,d".format(bar.count),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(TAG_COUNT_WIDTH),
                    )
                }
            }
        }
    }
}

/**
 * "한줄평을 안 쓴 방문이 2번 있어요 / 12월 7일 · 11월 30일 방문" + [한줄평 쓰기].
 * 의뢰서의 받은 점수 칸과 같은 톤 (분홍 바탕 QuestRewardPink, 진한 자주 글자 QuestRewardInk).
 * enabled: 목록을 다시 받는 중에는 false → 배너는 그대로 두고(깜빡이지 않게) 버튼만 끔. 그동안의 방문 목록은 옛 값이라
 *          눌러도 쓰기를 시작하지 않음 (PlaceReviewState.kt의 startWrite)
 */
@Composable
private fun WriteBanner(title: String, dates: String, enabled: Boolean, onWrite: () -> Unit) {
    Surface(color = QuestRewardPink, contentColor = QuestRewardInk, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                if (dates.isNotEmpty()) Text(dates, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onWrite, enabled = enabled) { Text("한줄평 쓰기", maxLines = 1) }
        }
    }
}

// ---------------- 한줄평 한 줄 ----------------

/** 프로필 동그라미 크기 */
private val AVATAR_SIZE = 40.dp

/** 한줄평 사진 썸네일 한 변 */
private val REVIEW_PHOTO_SIZE = 64.dp

/** 썸네일을 줄여 읽는 긴 변 px (활동 일지 썸네일과 같은 값). 쓰기 시트의 썸네일도 같이 씀 */
internal const val REVIEW_PHOTO_DECODE_PX = 384

/** [수정] [삭제] 글자 둘레에 더하는 누르는 여백. 두 글자 사이(16dp)의 절반이라 누르는 영역이 겹치지 않음 */
private val ACTION_TOUCH_H = 8.dp
private val ACTION_TOUCH_V = 14.dp

/**
 * 한줄평 카드 하나.
 *   남의 한줄평: 흰 카드, 오른쪽 위 ⋮ → [신고하기]
 *   내 한줄평  : 연보라 테두리(QuestRod) + "내 한줄평" 뱃지, 오른쪽 위 [수정] [삭제]. 숨겨졌으면 안내 칸
 *   similar    : "나와 취향이 비슷한 사람" 칸의 카드 → 연보라 바탕(QuestRewardBg)으로 아래 목록의 흰 카드와 구분.
 *                연보라가 화면 바탕(연하늘)과 밝기가 거의 같아 카드 끝이 안 보이므로 키워드 칩과 같은 옅은 선(outlineVariant)을 두름.
 *                진한 연보라 테두리(QuestRod)는 "내 한줄평" 표시라서 여기에는 쓰지 않음
 * 내용이 없으면(키워드만 고름) 내용 줄을, 키워드가 없으면 칩 줄을 안 그림. 사진이 있으면 내용 오른쪽에 썸네일 (누르면 크게 보기: 활동 일지와 같은 창)
 *   categoryNames = 카테고리 코드 → 이름. 쓴 사람의 관심사 글자에 씀
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun ReviewCard(
    item: PlaceReviewItem,
    today: LocalDate,
    categoryNames: Map<String, String>,
    similar: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (similar) QuestRewardBg else colors.surface,
        border = when {
            item.isMine -> BorderStroke(1.5.dp, QuestRod)
            similar -> BorderStroke(1.dp, colors.outlineVariant)
            else -> null
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(item.profileColor, item.profileImageUrl, AVATAR_SIZE)
                Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // 닉네임이 길면 ...으로 줄이고 뱃지는 늘 보이게 (fill = false: 짧은 닉네임 바로 옆에 뱃지가 붙음)
                        Text(
                            item.nickname,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isMine) MineBadge()
                    }
                    ReviewInfoLine(item, categoryNames, today)
                }
                if (item.isMine) {
                    Row(Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        CardTextAction("수정", colors.primary, onEdit)
                        CardTextAction("삭제", colors.onSurfaceVariant, onDelete)
                    }
                } else {
                    ReportMenu(onReport)
                }
            }

            if (item.isMine && item.hidden) HiddenNotice()

            val content = item.content
            val photoUrl = item.photoUrl
            var viewingPhoto by remember { mutableStateOf(false) } // 썸네일을 눌러 사진을 크게 보는 중
            if (photoUrl != null && viewingPhoto) PhotoViewerDialog(photoUrl, onDismiss = { viewingPhoto = false })
            if (content != null || photoUrl != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 100자 한 줄은 서너 줄로 접힘. 사진이 있으면 그 옆에서 접힘
                    Text(content.orEmpty(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (photoUrl != null) {
                        RemotePhoto(
                            url = photoUrl,
                            contentScale = ContentScale.Crop, // 정사각형 칸을 꽉 채움
                            maxSide = REVIEW_PHOTO_DECODE_PX,
                            contentDescription = "한줄평 사진",
                            modifier = Modifier
                                .size(REVIEW_PHOTO_SIZE)
                                .clip(MaterialTheme.shapes.small)
                                .background(colors.surfaceVariant) // 받는 중/실패일 때 보이는 칸
                                .clickable(onClickLabel = "크게 보기") { viewingPhoto = true },
                        )
                    }
                }
            }

            if (item.tags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.tags.forEach { ReviewTagChip(it.name) }
                }
            }
        }
    }
}

/**
 * 닉네임 아래 작은 글: "20대 · 남성 · 카페 · 12월 9일 방문" (ReviewLogic.kt의 reviewInfoLine).
 * 앞쪽의 쓴 사람 정보는 쓴 사람이 자기 정보를 공개한 한줄평에만 붙고, 아니면 방문 날짜만.
 * 관심사가 나와 겹치는 것이면 그 글자만 보라색(primary). 길면 다음 줄로 넘어감
 */
@Composable
private fun ReviewInfoLine(item: PlaceReviewItem, categoryNames: Map<String, String>, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val accent = SpanStyle(color = colors.primary)
    val pieces = reviewInfoLine(item, categoryNames, today)
    Text(
        buildAnnotatedString {
            pieces.forEachIndexed { i, piece ->
                if (i > 0) append(REVIEW_INFO_SEPARATOR)
                if (piece.accent) withStyle(accent) { append(piece.text) } else append(piece.text)
            }
        },
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
}

/** "내 한줄평" 알약 뱃지 (연보라 primaryContainer) */
@Composable
private fun MineBadge() {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Text("내 한줄평", style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** 신고가 쌓여 숨겨진 내 한줄평의 안내 칸 (연분홍 tertiaryContainer) */
@Composable
private fun HiddenNotice() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "신고가 쌓여 다른 사람에게는 보이지 않아요",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * 보여 주기만 하는 키워드 칩. 누르는 칩(ui/theme/PillChip.kt의 안 고른 칩)과 같은 모양(흰 알약 + 연한 테두리)이지만
 * 눌리지 않아서 화면 낭독이 버튼으로 읽지 않음.
 *   compact = 퀘스트 의뢰서의 한줄평 띠(ui/map/QuestReviewStrip.kt)에 넣는 작은 칩: 글자와 여백을 줄이고, 자리가 모자라면 글자를 말줄임
 */
@Composable
internal fun ReviewTagChip(name: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colors.surface,
        contentColor = colors.onSurfaceVariant,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier,
    ) {
        if (compact) {
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        } else {
            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/**
 * 카드 오른쪽 위의 작은 글자 버튼 ([수정], [삭제]). 글자 자리는 그대로 두고 누르는 영역만 넓힘
 * (MyPageCommon.kt의 expandTouchArea. 순서: expandTouchArea → clip → clickable → padding)
 */
@Composable
private fun CardTextAction(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .expandTouchArea(ACTION_TOUCH_H, ACTION_TOUCH_V)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = ACTION_TOUCH_H, vertical = ACTION_TOUCH_V),
    )
}

/** ⋮ 버튼(48dp) 안에서 그림(24dp) 둘레의 빈칸. 이만큼 오른쪽으로 밀어 그림의 오른쪽 끝을 카드 안쪽 여백 선에 맞춤 */
private val MENU_ICON_INSET = 12.dp

/** 남의 한줄평의 ⋮ 버튼과 그 메뉴 ([신고하기]) */
@Composable
private fun ReportMenu(onReport: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.offset(x = MENU_ICON_INSET)) {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "더 보기", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("신고하기") },
                onClick = {
                    open = false
                    onReport()
                },
            )
        }
    }
}
