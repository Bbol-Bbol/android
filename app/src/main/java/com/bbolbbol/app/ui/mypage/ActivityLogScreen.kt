package com.bbolbbol.app.ui.mypage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.BuildConfig
import com.bbolbbol.app.data.Category
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.share.SHARE_PHOTO_PX
import com.bbolbbol.app.ui.share.ShareCardData
import com.bbolbbol.app.ui.share.ShareCardDialog
import com.bbolbbol.app.ui.share.shareCardDate
import com.bbolbbol.app.ui.theme.CategoryChips
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

// =====================================================================================
// 활동 일지 (마이페이지 하루 바텀시트의 [전체 보기 >] → 이 화면)
//
//   ActivityLogUiState  : 화면 상태 (목록 + 날짜별로 묶은 dayGroups + 크게 보는 사진)
//   ActivityLogViewModel: 아래 API 호출
//   ActivityLogScreen   : 화면 (AppNavHost의 composable<Route.ActivityLog>에서 부름)
//
// 화면 모양:
//   화면 전체 = 큰 흰 카드 하나 (포인트 내역 PointHistoryScreen.kt와 같은 모양). 그 안을 날짜 제목으로 나눔
//     ┌──────────────────────────────────┐
//     │ 오늘 ...........................  │ ← 날짜 제목(포인트 내역과 같은 dayLabel) + 그날 받은 합계
//     │ [발바닥] 광장시장                    │ ← 한 줄 = MyPageDayActivitySheet.kt의 DayActivityRow (하루 바텀시트와 같음)
//     │        14:20 · 시장 · 재방문 (+350점)│ (사진이 있는 기록은 발바닥 칸에 사진. 누르면 크게 보기)
//     │ 어제 ...........................  │
//     │ [사진]   서울숲               +15   │
//     └──────────────────────────────────┘ ← 목록이 길면 카드 안에서 스크롤
//
// 쓰는 API (ApiService.kt, api-docs 기준):
//   GET /users/me/completions   활동 일지. 최신순, 방문 하나 = 한 줄. cursor로 20개씩 이어 받음
//                               earnedPoint = 기본 점수 + 사진 보너스, photoUrl은 사진 없으면 null
//   photoUrl (위 응답 안의 필드) 사진 주소. API 호출이 아니라 주소로 이미지를 바로 받음 (아래 PhotoLoader)
//   GET /place-categories       카테고리 코드 → 이름 (한 줄 둘째 줄의 "카페" 글자, 위쪽 카테고리 버튼 줄)
//
// 카테고리 버튼 줄 (PillChip.kt의 CategoryChips를 가져다 씀. 지도와 같은 모양):
//   버튼을 고르면 GET /users/me/completions?category=코드 로 처음부터 다시 받음. [전체]면 category 없이
//
// 재방문 표시:
//   활동 일지 응답에는 재방문인지 알려 주는 값이 없음 (api-docs 기준. isFirstVisit은 도착 인증 응답에만 있음).
//   그래서 포인트 내역과 같은 방법으로, 받아 온 기록 안에 같은 장소(placeId)의 더 예전 기록이 있으면 재방문으로 봄
//   (ActivityLogUiState.revisitIds)
//
// 사진 보기:
//   한 줄 왼쪽 64dp 칸의 사진(사진 있는 기록만) → 누르면 전체 화면으로 크게 보기, X나 뒤로가기로 닫기
//   이미지 라이브러리(Coil 등)를 build.gradle에 추가하지 않고, 이미 있는 OkHttp + BitmapFactory로 직접 받아서 그림
// =====================================================================================

/**
 * 활동 일지의 날짜 하나 = 흰 카드 하나.
 * date: "2026-12-01" (completedAt의 날짜 부분. 서버가 한국 시간으로 줌)
 * items: 그날 다녀온 곳들 (최신순)
 */
data class ActivityDay(
    val date: String,
    val items: List<CompletionLogItem>,
)

data class ActivityLogUiState(
    val completions: Paged<CompletionLogItem> = Paged(), // 활동 일지 (방문 하나 = 한 줄). 받은 순서 = 최신순
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories). 순서 = 서버 순서
    val category: String? = null, // 위쪽 카테고리 버튼 줄에서 고른 코드. null = [전체]
    val viewingPhotoUrl: String? = null, // 지금 전체 화면으로 보고 있는 사진 주소. null이면 사진 창 닫힘
) {
    /** 카테고리 코드를 화면용 이름으로. 이름 목록을 아직 못 받았으면 코드 그대로 */
    fun categoryName(code: String) = categoryNames[code] ?: code

    /** 카테고리 버튼 줄(PillChip.kt의 CategoryChips)에 넘길 목록. categoryNames가 LinkedHashMap이라 서버 순서 그대로 */
    val categoryList: List<Category>
        get() = categoryNames.map { (code, name) -> Category(code, name) }

    /**
     * 재방문인 기록들의 completionId.
     * 받아 온 기록을 오래된 순으로 훑으면서, 앞에서 이미 나온 장소(placeId)면 재방문으로 봄.
     * - 그 장소의 첫 방문이 아직 안 받은 예전 페이지에 있으면, 그 페이지를 받기 전까지는 표시가 안 붙음
     *   (스크롤해서 더 받으면 다시 계산돼서 붙음). 반대로 첫 방문을 재방문으로 잘못 붙이는 일은 없음
     * - 포인트 내역(PointHistoryScreen.kt의 dayGroups)과 같은 방법
     */
    val revisitIds: Set<Long>
        get() {
            val seenPlaces = mutableSetOf<Long>() // 지금까지 나온 장소들
            val revisits = mutableSetOf<Long>()
            // items는 최신순이라 거꾸로(asReversed) 보면 오래된 순
            completions.items.asReversed().forEach { c ->
                if (!seenPlaces.add(c.placeId)) revisits.add(c.completionId) // add가 false = 이미 본 장소 = 재방문
            }
            return revisits
        }

    /**
     * 받아 온 기록을 날짜별로 묶은 것. 화면은 이것만 보고 카드를 그림.
     * - 서버가 이미 최신순으로 줌 → groupBy는 처음 나온 순서대로 묶어서, 날짜도 날짜 안의 기록도 최신순 그대로
     * - 페이지를 더 받으면 completions.items가 늘어나서 다시 계산됨.
     *   한 날짜가 두 페이지에 걸쳐 있어도 같은 카드로 합쳐짐 (그 카드가 아래로 길어짐)
     */
    val dayGroups: List<ActivityDay>
        get() = completions.items
            .groupBy { it.completedAt.substringBefore('T') } // "2026-12-01T14:20:00" → "2026-12-01"
            .map { (date, items) -> ActivityDay(date, items) }
}

class ActivityLogViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ActivityLogUiState())
    val ui = _ui.asStateFlow()

    // 카테고리를 빠르게 바꿨을 때 이전 카테고리의 응답이 늦게 와서 새 목록에 섞이지 않도록 취소하려고 들고 있음
    // (포인트 내역 PointHistoryViewModel의 historyJob과 같은 방법)
    private var listJob: Job? = null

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

    /** 썸네일을 눌렀을 때: 이 사진을 전체 화면으로 띄움 */
    fun openPhoto(url: String) = _ui.update { it.copy(viewingPhotoUrl = url) }

    /** 사진 창의 X / 뒤로가기 / 바깥 누르기: 사진 창 닫기 */
    fun closePhoto() = _ui.update { it.copy(viewingPhotoUrl = null) }

    /**
     * 카테고리 버튼을 눌렀을 때. code = 카테고리 코드, null = [전체]
     * 이미 고른 버튼을 다시 누르면 아무것도 안 함. 아니면 받던 것을 취소하고 목록을 비운 뒤 처음부터 다시 받음
     */
    fun selectCategory(code: String?) {
        if (code == _ui.value.category) return
        listJob?.cancel()
        _ui.update { it.copy(category = code, completions = Paged()) }
        loadMoreCompletions()
    }

    /**
     * 활동 일지 다음 페이지. 기간 제한 없이 최신순으로 전부. 이미 받는 중이거나 끝까지 받았으면 아무것도 안 함
     * 카테고리 버튼으로 고른 게 있으면 그 카테고리만 (category=코드)
     */
    fun loadMoreCompletions() {
        val cur = _ui.value.completions
        if (cur.loading || (cur.loaded && !cur.hasNext)) return
        val category = _ui.value.category
        _ui.update { it.copy(completions = it.completions.copy(loading = true, error = null)) }
        listJob = viewModelScope.launch {
            apiCall { Network.api.completionLog(cursor = cur.nextCursor, category = category) }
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
                    _ui.update {
                        it.copy(
                            completions = it.completions.copy(
                                loading = false,
                                error = e.message
                            )
                        )
                    }
                }
        }
    }
}

/**
 * 활동 일지 화면.
 * onBack: 왼쪽 위 화살표. AppNavHost가 마이페이지로 돌려보냄
 * onOpenReview: 기록 한 줄의 [한줄평]을 누르면 그 장소의 한줄평 화면을 엶 (장소 id, 장소 이름, 도착 인증 id).
 *               null이면 [한줄평]을 안 그림. 예전 방문에 한줄평을 남기는 가장 짧은 길
 *               (지도 의뢰서의 [한줄평 남기기]는 방금 인증한 방문에만 뜸)
 */
@Composable
fun ActivityLogScreen(
    onBack: () -> Unit,
    onOpenReview: ((placeId: Long, placeName: String, completionId: Long) -> Unit)? = null,
    vm: ActivityLogViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var sharing by remember { mutableStateOf<CompletionLogItem?>(null) } // 카드로 공유하려고 고른 기록. null이면 공유 창 닫힘

    val list = ui.completions
    SubPageLayout(
        title = "활동 일지",
        onBack = onBack,
        // 문구는 다른 하위 화면과 같이 상단 바 아래 영역 정가운데에 (MyPageCommon.kt의 SubPageLayout)
        centerMessage = when {
            // 첫 페이지부터 실패 (인터넷 끊김 등). 뒤로 갔다가 다시 열면 처음부터 다시 받음
            list.firstPageError != null -> CenterMessage.Error(list.firstPageError.orEmpty())
            // 기록이 하나도 없음. 카테고리를 골랐으면 그 카테고리 문구
            list.isEmptyLoaded -> CenterMessage.Empty(
                ui.category?.let { "${ui.categoryName(it)} 방문 기록이 없어요." }
                    ?: "아직 도착 인증한 장소가 없어요.\n지도에서 가까운 장소를 찾아보세요!",
            )
            else -> null
        },
    ) {
        // ★ 화면 전체를 흰 카드 하나로 (포인트 내역 PointHistoryScreen.kt와 같은 모양)
        // 카드(Surface) 안에 LazyColumn을 넣어서, 목록이 길어지면 카드 안에서 스크롤됨.
        // 카드 모양·색은 MyPageCard와 같음 (테마 shapes.medium, surfaceContainerLowest 흰색)
        // 빈 목록/첫 페이지 실패 문구(centerMessage)는 이 카드 위에 겹쳐서 그려짐
        Column(Modifier.fillMaxSize()) {
            // 카테고리 버튼 줄 (지도 화면과 같은 모양, 그림자 없음). 카테고리 이름을 받은 뒤에만 보임
            if (ui.categoryNames.isNotEmpty()) {
                CategoryChips(
                    categories = ui.categoryList,
                    selected = ui.category,
                    onSelect = vm::selectCategory,
                    elevated = false,
                    contentPadding = 20.dp, // 아래 흰 카드와 같은 화면 좌우 여백
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f) // 버튼 줄을 뺀 나머지 높이 전부
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), // 다른 하위 화면과 같은 바깥 여백
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = CARD_H_PADDING,
                        vertical = 24.dp
                    ), // 카드 안쪽 여백 (포인트 내역과 같음)
                ) {
                    completionLogItems(ui, vm, onShare = { sharing = it }, onOpenReview = onOpenReview)
                }
            }
        }
    }

    // 사진 크게 보기 창. viewingPhotoUrl이 있을 때만 띄움 (닫으면 vm.closePhoto()로 null이 됨)
    ui.viewingPhotoUrl?.let { url ->
        PhotoViewerDialog(url = url, onDismiss = vm::closePhoto)
    }

    // 카드로 공유 창 (ui/share/ShareCard.kt). 사진이 있으면 카드용 크기로 받은 뒤에 카드를 보여줌 (그동안은 동그라미).
    // 사진을 못 받으면 사진 없는 카드가 됨
    sharing?.let { c ->
        val card by produceState<ShareCardData?>(null, c) {
            value = ShareCardData(
                c.placeName, c.category, ui.categoryName(c.category), shareCardDate(c.completedAt), c.earnedPoint,
                photo = c.photoUrl?.let { PhotoLoader.load(it, SHARE_PHOTO_PX) },
            )
        }
        ShareCardDialog(card, onDismiss = { sharing = null })
    }
}

/**
 * 큰 카드 안의 목록: 날짜 제목 줄 + 그날 기록 줄들, 맨 끝에 다음 페이지 받기.
 * 날짜는 ActivityLogUiState.dayGroups. 기록 한 줄은 MyPageDayActivitySheet.kt의 DayActivityRow (하루 바텀시트와 같은 모양).
 * 포인트 내역처럼 날짜 제목과 기록을 LazyColumn 항목으로 하나씩 따로 그림
 * → 하루 기록이 많아도 화면에 보이는 줄만 그려서 스크롤이 가벼움
 */
private fun LazyListScope.completionLogItems(
    ui: ActivityLogUiState,
    vm: ActivityLogViewModel,
    onShare: (CompletionLogItem) -> Unit,
    onOpenReview: ((placeId: Long, placeName: String, completionId: Long) -> Unit)?, // 줄의 [한줄평]. null이면 안 그림
) {
    val revisitIds = ui.revisitIds // 한 번만 계산해서 모든 줄이 같이 씀
    ui.dayGroups.forEachIndexed { index, day ->
        // 날짜 제목 줄: "오늘 ............ ". key = 날짜 (다음 페이지가 와도 같은 줄로 알아봄)
        item(key = "d${day.date}") { ActivityDayHeader(day, isFirst = index == 0) }
        // 그날의 기록들. key = 도착 인증 ID
        items(day.items, key = { "c${it.completionId}" }) { c ->
            // 한 줄 모양은 MyPageDayActivitySheet.kt의 DayActivityRow (하루 바텀시트와 같은 모양, 포인트 내역과는 다름)
            // 사진을 누르면 ViewModel에 알려서 사진 크게 보기 창을 띄움
            Column(Modifier.padding(vertical = 6.dp)) { // 줄 사이 12dp = 바텀시트 목록 간격
                DayActivityRow(
                    c,
                    subText = activityDetail(c, ui.categoryName(c.category), isRevisit = c.completionId in revisitIds),
                    onPhotoClick = vm::openPhoto,
                    onShare = { onShare(c) },
                )
                // [한줄평]: 이 방문(도착 인증)의 장소 한줄평 화면을 엶. 아직 한줄평을 안 쓴 방문이면 쓰기 시트가 바로 열리고,
                // 이미 쓴 방문이면 목록과 "이 방문에는 이미 한줄평을 남겼어요" 안내가 보임.
                // 줄 오른쪽 아래에 따로 둠 (줄 안에 넣으면 이름·점수 칸이 좁아짐). 위 6dp는 공유 버튼과 누르는 영역이 겹치지 않게
                if (onOpenReview != null) {
                    TextLink(
                        "한줄평",
                        onClick = { onOpenReview(c.placeId, c.placeName, c.completionId) },
                        modifier = Modifier.align(Alignment.End).padding(top = 6.dp),
                    )
                }
            }
        }
    }
    // 목록 끝: 다음 페이지 자동 받기 / 로딩 / 중간 페이지 실패 문구.
    // 빈 목록 문구와 첫 페이지 실패 문구는 ActivityLogScreen의 centerMessage가 화면 가운데에 띄움
    pagingFooter(ui.completions, onLoadMore = vm::loadMoreCompletions)
}

/** 한 줄 아래 글자: "14:20 · 카페" 또는 "14:20 · 카페 · 재방문" */
private fun activityDetail(c: CompletionLogItem, categoryName: String, isRevisit: Boolean): String {
    val time = visitTime(c.completedAt) // "14:20"
    return listOfNotNull(
        time.ifEmpty { null },
        categoryName.ifEmpty { null },
        if (isRevisit) "재방문" else null,
    ).joinToString(" · ")
}

/** 인증 시각 "2026-12-01T14:20:00" → "14:20". 시각이 없으면 빈 글자 */
private fun visitTime(isoDateTime: String): String = isoDateTime.substringAfter('T', "").take(5)

/**
 *   오늘 ................................
 * 날짜 제목 줄. 왼쪽 = 날짜(오늘 / 어제 / "11월 28일 금"), 흐린 글자.
 * 포인트 내역(PointHistoryScreen.kt)의 DayHeader와 같은 글자 모양·같은 여백·같은 dayLabel 함수
 * isFirst: 목록 맨 위 날짜인지. 맨 위면 위 여백을 없앰
 */
@Composable
private fun ActivityDayHeader(day: ActivityDay, isFirst: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 위쪽을 넓게(20dp) 띄워서 날짜끼리 구분됨 (포인트 내역과 같은 값).
            // 맨 위 날짜(isFirst)는 카드 안쪽 여백(24dp)만으로 충분해서 0. 포인트 내역처럼 위에 요약이 없으니까
            .padding(top = if (isFirst) 0.dp else 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            dayLabel(day.date), // PointHistoryScreen.kt
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// =====================================================================================
// 사진 보기 (이 파일에서만 씀)
// =====================================================================================

// 목록 썸네일 크기(64dp)와 줄여 읽는 크기(384px)는 MyPageDayActivitySheet.kt의 DAY_PHOTO_SIZE / DAY_PHOTO_DECODE_PX

/** 크게 보기용으로 줄여서 읽을 크기(px). 원본(최대 10MB)을 그대로 읽으면 메모리가 모자랄 수 있어서 이 정도로 줄임 */
private const val FULL_DECODE_PX = 2048

/**
 * 사진 전체 화면 창.
 * - 검은 바탕에 사진을 화면 안에 다 보이게(ContentScale.Fit)
 * - 오른쪽 위 X, 휴대폰 뒤로가기, 사진 바깥 누르기 → onDismiss (ViewModel.closePhoto)
 */
@Composable
internal fun PhotoViewerDialog(url: String, onDismiss: () -> Unit) { // 한줄평 화면(ui/review/)의 사진도 이 창으로 크게 봄
    Dialog(
        onDismissRequest = onDismiss, // 뒤로가기 / 바깥 누르기
        properties = DialogProperties(usePlatformDefaultWidth = false), // 기본 다이얼로그 폭 제한을 풀어서 화면 전체를 씀
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss), // 사진 아무 데나 눌러도 닫힘
            contentAlignment = Alignment.Center,
        ) {
            RemotePhoto(
                url = url,
                contentScale = ContentScale.Fit, // 자르지 않고 사진 전체가 보이게
                maxSide = FULL_DECODE_PX,
                modifier = Modifier.fillMaxSize(),
                failColor = Color.White, // 검은 바탕이라 실패 문구를 흰색으로
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "닫기", tint = Color.White)
            }
        }
    }
}

/** 사진 한 장을 받는 상태: 받는 중 / 성공(그림) / 실패 */
private sealed interface PhotoState {
    data object Loading : PhotoState
    data class Loaded(val bitmap: Bitmap) : PhotoState
    data object Failed : PhotoState
}

/**
 * 주소(url)로 사진을 받아서 그림. 받는 중이면 동그라미, 실패하면 "사진을 못 불러왔어요".
 * 같은 사진은 PhotoLoader가 메모리에 보관해서 스크롤로 다시 보여도 새로 받지 않음.
 * maxSide: 사진의 긴 변을 이 px 정도까지 줄여서 읽음 (썸네일은 작게, 크게 보기는 크게)
 * contentDescription: 화면 낭독이 읽는 사진 이름. 따로 주지 않으면 "인증 사진" (한줄평 목록은 "한줄평 사진"을 넘김)
 * internal: 하루 바텀시트·활동 일지 한 줄(MyPageDayActivitySheet.kt의 DayActivityRow)이 같은 썸네일을 써서 private 대신 internal
 */
@Composable
internal fun RemotePhoto(
    url: String,
    contentScale: ContentScale,
    maxSide: Int,
    modifier: Modifier = Modifier,
    failColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentDescription: String = "인증 사진",
) {
    // url이나 maxSide가 바뀌면 다시 받음. 카드가 화면 밖으로 나가면 받던 것도 자동 취소됨
    val state by produceState<PhotoState>(PhotoState.Loading, url, maxSide) {
        value = PhotoLoader.load(url, maxSide)?.let { PhotoState.Loaded(it) } ?: PhotoState.Failed
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val s = state) {
            PhotoState.Loading -> CircularProgressIndicator(
                Modifier.size(20.dp),
                strokeWidth = 2.dp
            )

            is PhotoState.Loaded -> Image(
                bitmap = s.bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )

            PhotoState.Failed -> Text(
                "사진을 못\n불러왔어요",
                style = MaterialTheme.typography.labelSmall,
                color = failColor
            )
        }
    }
}

/**
 * 사진 다운로드 + 메모리 보관.
 * - Network.kt의 클라이언트(토큰 붙는 것)를 쓰지 않고 따로 만든 OkHttpClient를 씀.
 *   사진 주소가 S3 같은 외부 저장소일 때 Authorization 헤더가 붙으면 오히려 거절될 수 있어서.
 * - photoUrl이 "http"로 시작하지 않으면(예: "/uploads/a.jpg") 서버 주소(BuildConfig.SERVER_URL)를 앞에 붙임
 * - 실패(인터넷 끊김, 404, 그림이 아닌 파일)하면 null
 * internal: 마이페이지 프로필 사진(ProfileEditSheet.kt의 ProfileAvatar)도 같은 방식(토큰 붙여 받기, 메모리 보관)으로 받아서 private 대신 internal
 */
internal object PhotoLoader {
    private val externalClient = OkHttpClient()

    /** 키 = "주소|크기". 최대 약 20MB까지 보관하고 넘치면 오래된 것부터 버림 */
    private val cache = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun load(url: String, maxSide: Int): Bitmap? {
        val key = "$url|$maxSide"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = if (url.startsWith("http")) {
                    // 외부 주소: 토큰 없이
                    externalClient.newCall(Request.Builder().url(url).build()).execute()
                        .use { res ->
                            if (!res.isSuccessful) return@runCatching null
                            res.body?.bytes()
                        } ?: return@runCatching null
                } else {
                    // 우리 서버(/files/...): 로그인이 필요해서 토큰을 붙이는 Network.client로 받음 (만료되면 재발급도 해 줌)
                    val fullUrl = BuildConfig.SERVER_URL.trimEnd('/') + "/" + url.trimStart('/')
                    Network.client.newCall(Request.Builder().url(fullUrl).build()).execute()
                        .use { res ->
                            if (!res.isSuccessful) return@runCatching null // 401, 404 등
                            res.body?.bytes()
                        } ?: return@runCatching null
                }
                decodeScaled(bytes, maxSide)
            }.getOrNull()
        }?.also { cache.put(key, it) }
    }

    /** 먼저 크기만 읽고(inJustDecodeBounds), 긴 변이 maxSide 근처가 되도록 2의 배수로 줄여서 읽음
     *  inSampleSize는 2의 배수만 되므로 결과 긴 변은 maxSide/2 초과 ~ maxSide 이하. 원본이 이미 maxSide 이하면 그대로(1배)
     */
    private fun decodeScaled(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null // 그림 파일이 아님
        var sample = 1
        // 긴 변이 maxSide 이하가 될 때까지 절반씩 줄임 → 결과 긴 변은 maxSide/2 초과 ~ maxSide 이하
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample })
    }
}