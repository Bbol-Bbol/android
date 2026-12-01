package com.bbolbbol.app.ui.mypage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.BuildConfig
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.Dispatchers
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
//   ActivityLogUiState  : 화면 상태 (목록 + 카테고리 이름)
//   ActivityLogViewModel: 아래 API 호출
//   ActivityLogScreen   : 화면 (AppNavHost의 composable<Route.ActivityLog>에서 부름)
//
// 쓰는 API (ApiService.kt, api-docs 기준):
//   GET /users/me/completions   활동 일지. 최신순, 방문 하나 = 한 줄. cursor로 20개씩 이어 받음
//                               earnedPoint = 기본 점수 + 사진 보너스, photoUrl은 사진 없으면 null
//   GET /place-categories       카테고리 코드 → 이름
//   photoUrl (위 응답 안의 필드) 사진 주소. API 호출이 아니라 주소로 이미지를 바로 받음 (아래 PhotoLoader)
//
// 사진 보기:
//   카드 오른쪽에 사진 썸네일(사진 있는 기록만) → 누르면 전체 화면으로 크게 보기, X나 뒤로가기로 닫기
//   이미지 라이브러리(Coil 등)를 build.gradle에 추가하지 않고, 이미 있는 OkHttp + BitmapFactory로 직접 받아서 그림
// =====================================================================================

data class ActivityLogUiState(
    val completions: Paged<CompletionLogItem> = Paged(), // 활동 일지 (방문 하나 = 한 줄)
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories)
    val viewingPhotoUrl: String? = null, // 지금 전체 화면으로 보고 있는 사진 주소. null이면 사진 창 닫힘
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

    /** 썸네일을 눌렀을 때: 이 사진을 전체 화면으로 띄움 */
    fun openPhoto(url: String) = _ui.update { it.copy(viewingPhotoUrl = url) }

    /** 사진 창의 X / 뒤로가기 / 바깥 누르기: 사진 창 닫기 */
    fun closePhoto() = _ui.update { it.copy(viewingPhotoUrl = null) }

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

    // 사진 크게 보기 창. viewingPhotoUrl이 있을 때만 띄움 (닫으면 vm.closePhoto()로 null이 됨)
    ui.viewingPhotoUrl?.let { url ->
        PhotoViewerDialog(url = url, onDismiss = vm::closePhoto)
    }
}

/** 한 카드 = 도착 인증 한 번(방문 하나). 점수는 기본 점수 + 사진 보너스 합계 */
private fun LazyListScope.completionLogItems(ui: ActivityLogUiState, vm: ActivityLogViewModel) {
    val list = ui.completions
    items(list.items, key = { "c${it.completionId}" }) { c ->
        // MyPageCommon.kt의 MyPageCard: 마이페이지 다른 카드와 같은 모양 (흰 바탕, shapes.medium, 테두리 없음)
        MyPageCard {
            // [글자 칸 (남는 폭 전부)][사진 썸네일 (사진 있을 때만)]
            Row(
                Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING), // 제목 줄 없는 카드 여백 (MyPageCommon.kt)
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    Text(
                        "${ui.categoryName(c.category)} · ${formatDateTime(c.completedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (c.address.isNotEmpty()) {
                        Text(c.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // 사진이 있는 기록만 썸네일. 누르면 ViewModel에 알려서 전체 화면 창을 띄움
                c.photoUrl?.let { url ->
                    RemotePhoto(
                        url = url,
                        contentScale = ContentScale.Crop, // 정사각형 칸을 꽉 채우고 넘치는 부분은 자름
                        maxSide = THUMBNAIL_DECODE_PX,
                        modifier = Modifier
                            .size(THUMBNAIL_SIZE)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant) // 받는 중/실패일 때 보이는 회색 칸
                            .clickable { vm.openPhoto(url) },
                    )
                }
            }
        }
    }
    // 목록 끝: 다음 페이지 자동 받기 / 로딩 / 중간 페이지 실패 문구.
    // 빈 목록 문구와 첫 페이지 실패 문구는 ActivityLogScreen의 centerMessage가 화면 가운데에 띄움
    pagingFooter(list, onLoadMore = vm::loadMoreCompletions)
}

// =====================================================================================
// 사진 보기 (이 파일에서만 씀)
// =====================================================================================

/** 카드 오른쪽 썸네일 크기 */
private val THUMBNAIL_SIZE = 64.dp

/**
 * 썸네일용으로 줄여서 읽을 크기(px). 64dp × 최대 3배 밀도 ≒ 192px 필요.
 * decodeScaled는 긴 변을 maxSide/2 초과 ~ maxSide 이하로 줄이므로, 가장 작게 줄어도 192px이 넘게 384로 둠
 */
private const val THUMBNAIL_DECODE_PX = 384

/** 크게 보기용으로 줄여서 읽을 크기(px). 원본(최대 10MB)을 그대로 읽으면 메모리가 모자랄 수 있어서 이 정도로 줄임 */
private const val FULL_DECODE_PX = 2048

/**
 * 사진 전체 화면 창.
 * - 검은 바탕에 사진을 화면 안에 다 보이게(ContentScale.Fit)
 * - 오른쪽 위 X, 휴대폰 뒤로가기, 사진 바깥 누르기 → onDismiss (ViewModel.closePhoto)
 */
@Composable
private fun PhotoViewerDialog(url: String, onDismiss: () -> Unit) {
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
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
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
 * internal: 마이페이지 하루 바텀시트(MyPageDayActivitySheet.kt)도 같은 썸네일을 써서 private 대신 internal
 */
@Composable
internal fun RemotePhoto(
    url: String,
    contentScale: ContentScale,
    maxSide: Int,
    modifier: Modifier = Modifier,
    failColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    // url이나 maxSide가 바뀌면 다시 받음. 카드가 화면 밖으로 나가면 받던 것도 자동 취소됨
    val state by produceState<PhotoState>(PhotoState.Loading, url, maxSide) {
        value = PhotoLoader.load(url, maxSide)?.let { PhotoState.Loaded(it) } ?: PhotoState.Failed
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val s = state) {
            PhotoState.Loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            is PhotoState.Loaded -> Image(
                bitmap = s.bitmap.asImageBitmap(),
                contentDescription = "인증 사진",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
            PhotoState.Failed -> Text("사진을 못\n불러왔어요", style = MaterialTheme.typography.labelSmall, color = failColor)
        }
    }
}

/**
 * 사진 다운로드 + 메모리 보관.
 * - Network.kt의 클라이언트(토큰 붙는 것)를 쓰지 않고 따로 만든 OkHttpClient를 씀.
 *   사진 주소가 S3 같은 외부 저장소일 때 Authorization 헤더가 붙으면 오히려 거절될 수 있어서.
 * - photoUrl이 "http"로 시작하지 않으면(예: "/uploads/a.jpg") 서버 주소(BuildConfig.SERVER_URL)를 앞에 붙임
 * - 실패(인터넷 끊김, 404, 그림이 아닌 파일)하면 null
 */
private object PhotoLoader {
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
                    externalClient.newCall(Request.Builder().url(url).build()).execute().use { res ->
                        if (!res.isSuccessful) return@runCatching null
                        res.body?.bytes()
                    } ?: return@runCatching null
                } else {
                    // 우리 서버(/files/...): 로그인이 필요해서 토큰을 붙이는 Network.client로 받음 (만료되면 재발급도 해 줌)
                    val fullUrl = BuildConfig.SERVER_URL.trimEnd('/') + "/" + url.trimStart('/')
                    Network.client.newCall(Request.Builder().url(fullUrl).build()).execute().use { res ->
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
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}