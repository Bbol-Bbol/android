package com.bbolbbol.app.ui.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.util.concurrent.TimeUnit

// ======================================================================
// 기간 한정 행사 퀘스트. 퀘스트 의뢰서(QuestScroll.kt)에 끼워 넣는 조각들
//
//   행사 장소 = 카테고리 코드가 EVENT인 장소 (서울시 문화행사 정보에서 가져온 축제·전시)
//   GET /places/{placeId}의 PlaceDetail에 아래 값이 더 옴 (일반 장소와 옛 서버는 모두 null):
//     availableFrom / availableUntil = 행사 기간 "2026-12-12" ~ "2026-12-25"
//     imageUrl                        = 행사 이미지 주소 (외부 사이트 culture.seoul.go.kr)
//   의뢰서에 더하는 것:
//     - 주소 아래 "기간 12/12 ~ 12/25" 한 줄 (QuestPeriodLine)
//     - 그 아래 행사 이미지 (EventPoster). 못 받으면 자리째 숨김
//     - 맨 아래 버튼 [카카오맵] → [행사 정보] (placeLinkLabel). 여는 주소는 그대로 kakaoPlaceUrl
//     - 그 아래 출처 한 줄 "행사 정보: 서울 열린데이터광장" (eventSourceText)
//   새 값이 모두 null이고 행사 장소가 아니면 아무것도 그리지 않아서 의뢰서가 전과 똑같음
//   기간 배지("12/25까지")는 서버가 badges에 넣어 주고 의뢰서가 글자 그대로 칩으로 그림 (MapScreen.kt의 detailBadgeTags)
// ======================================================================

/** 행사(기간 한정) 장소의 카테고리 코드 (GET place-categories의 code) */
internal const val EVENT_CATEGORY = "EVENT"

/** 행사 이미지 칸 높이(dp). 받는 중에도 이 높이를 먼저 잡아 둬서, 이미지가 도착해도 의뢰서 길이가 바뀌지 않음 */
private const val EVENT_IMAGE_HEIGHT_DP = 140

/** 행사 이미지를 읽을 때 긴 변을 이 px 이하로 줄임. 칸 높이 140dp는 촘촘한 화면(4배)에서도 560px라 이 정도면 충분 */
private const val EVENT_IMAGE_MAX_SIDE = 1024

/** 이보다 큰 파일(8MB)은 받지 않음. 원본 포스터가 아주 커도 메모리를 다 쓰지 않게 */
private const val EVENT_IMAGE_MAX_BYTES = 8L * 1024 * 1024

/** 이 시간(초) 안에 다 못 받으면 그만두고 이미지 자리를 숨김 (연결부터 다 받을 때까지 전체 시간) */
private const val EVENT_IMAGE_TIMEOUT_SEC = 8L

/** 받아 둔 행사 이미지를 메모리에 이만큼(12MB)까지 보관. 같은 의뢰서를 다시 열 때 새로 받지 않음 */
private const val EVENT_IMAGE_CACHE_BYTES = 12 * 1024 * 1024

/** 행사 장소인지. 카테고리 코드로만 판단함 */
internal fun isEventPlace(category: String): Boolean = category == EVENT_CATEGORY

/**
 * 의뢰서 맨 아래 버튼 줄에서 바깥 페이지를 여는 버튼의 글자. 여는 주소는 어느 쪽이든 PlaceDetail.kakaoPlaceUrl.
 * 행사 장소는 그 주소에 카카오맵이 아니라 행사 상세 페이지(culture.seoul.go.kr)가 들어 있어서 글자를 바꿈.
 * 12-10까지는 밑줄 링크 "카카오맵에서 보기" / "행사 정보 보기"였고, 버튼 줄의 한 칸이 되면서 짧게 줄임
 */
internal fun placeLinkLabel(category: String): String = if (isEventPlace(category)) "행사 정보" else "카카오맵"

/** 행사 장소에만 붙이는 출처 한 줄 (공공누리 1유형: 출처 표시). 행사 장소가 아니면 null = 그리지 않음 */
internal fun eventSourceText(category: String): String? = if (isEventPlace(category)) "행사 정보: 서울 열린데이터광장" else null

/**
 * 행사 기간 한 줄. 서버 날짜("2026-12-25")를 "월/일"로 줄여 씀.
 *   둘 다 있음  → "기간 12/12 ~ 12/25" (시작과 끝이 같은 날이면 "기간 12/31 하루")
 *   끝만 있음   → "기간 12/25까지"
 *   시작만 있음 → "기간 12/12부터"
 *   둘 다 없음(일반 장소, 옛 서버) → null = 줄을 그리지 않음
 * 날짜 모양이 아닌 글자가 하나라도 오거나 끝이 시작보다 앞이면, 틀린 기간을 보여주지 않게 null (앱이 죽지 않음)
 */
internal fun questPeriodText(from: String?, until: String?): String? {
    val start = from?.let { parseDay(it) ?: return null }
    val end = until?.let { parseDay(it) ?: return null }
    return when {
        start != null && end != null -> when {
            end < start -> null
            end == start -> "기간 ${monthDay(start)} 하루"
            else -> "기간 ${monthDay(start)} ~ ${monthDay(end)}"
        }
        end != null -> "기간 ${monthDay(end)}까지"
        start != null -> "기간 ${monthDay(start)}부터"
        else -> null
    }
}

/** "2026-12-25" → 날짜. 그 모양이 아니면 null */
private fun parseDay(text: String): LocalDate? = runCatching { LocalDate.parse(text) }.getOrNull()

/** 날짜 → "12/25" (앞에 0을 붙이지 않음: 1월 5일 = "1/5") */
private fun monthDay(day: LocalDate): String = "${day.monthValue}/${day.dayOfMonth}"

/**
 * 받을 수 있는 행사 이미지 주소인지 확인함. http:// 나 https:// 로 시작하는 전체 주소만 받고,
 * 그 밖의 글자(null, 빈 글자, "/files/a.jpg" 같은 상대 경로, 다른 종류의 주소)는 null = 이미지를 그리지 않음
 */
internal fun eventImageUrl(raw: String?): HttpUrl? = raw?.toHttpUrlOrNull()

/**
 * 이미지를 몇 분의 1로 줄여 읽을지 (BitmapFactory의 inSampleSize). 긴 변이 EVENT_IMAGE_MAX_SIDE(1024px) 이하가 될 때까지 2배씩 키움 → 1, 2, 4, 8, ...
 * inSampleSize는 2의 거듭제곱만 그대로 쓰여서(다른 값은 아래로 내려 맞춰짐), 3이나 5도 나오는 sampleSizeFor(MapScreen.kt) 대신 따로 둠
 */
internal fun eventImageSampleSize(longSide: Int): Int {
    var sample = 1
    while (longSide / sample > EVENT_IMAGE_MAX_SIDE) sample *= 2
    return sample
}

/**
 * 행사 이미지를 받는 전용 클라이언트. 로그인 토큰을 붙이는 Network.client(Network.kt)와 달리 인터셉터·인증기·쿠키가 하나도 없어서,
 * 외부 사이트(culture.seoul.go.kr)로 가는 요청에 Authorization 헤더가 실릴 길이 없음.
 * 전체 시간 제한(EVENT_IMAGE_TIMEOUT_SEC)만 둠: 연결부터 본문을 다 받을 때까지 이 시간을 넘으면 실패.
 * by lazy: 처음 쓰는 곳이 IO 스레드(EventImageLoader.load)라서, 클라이언트를 만드는 일도 화면을 그리는 스레드 밖에서 함
 */
internal val eventImageClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .callTimeout(EVENT_IMAGE_TIMEOUT_SEC, TimeUnit.SECONDS)
        .build()
}

/**
 * 행사 이미지 파일을 받아 바이트 그대로 돌려줌. 스레드를 붙잡는 호출이라 IO 스레드에서 부름 (EventImageLoader.load).
 * 실패는 모두 null: 연결 안 됨·시간 초과(IOException), 200대가 아닌 응답(404 등), maxBytes보다 큰 파일
 *   calls    = 요청을 보낼 곳. 앱에서는 늘 기본값(토큰을 붙이지 않는 eventImageClient). 테스트가 가짜 호출을 끼우려고 따로 받음
 *   maxBytes = 이보다 큰 파일은 받지 않음
 */
internal fun fetchEventImage(url: HttpUrl, calls: Call.Factory = eventImageClient, maxBytes: Long = EVENT_IMAGE_MAX_BYTES): ByteArray? =
    runCatching {
        calls.newCall(Request.Builder().url(url).build()).execute().use { res ->
            val body = res.body
            if (!res.isSuccessful || body == null || body.contentLength() > maxBytes) return@use null
            // 크기를 안 알려 주는 서버도 있어서 직접 셈: 제한보다 1바이트 더 읽히면 너무 큰 파일
            val source = body.source()
            if (source.request(maxBytes + 1)) null else source.readByteArray()
        }
    }.getOrNull()

/**
 * 행사 기간 한 줄. 의뢰서의 주소 묶음 안, 주소·전화 아래에 넣음.
 *   from, until = PlaceDetail.availableFrom, availableUntil. 기간이 없거나 날짜를 못 읽으면 아무것도 그리지 않음
 */
@Composable
internal fun QuestPeriodLine(from: String?, until: String?) {
    val text = questPeriodText(from, until) ?: return
    // 글씨 크기와 가운데 정렬은 의뢰서 기본 글씨(bodyMedium)를 그대로 받고, 색만 보라로 해서 주소보다 눈에 띄게
    Text(text, color = MaterialTheme.colorScheme.primary)
}

/** 행사 이미지를 받는 상태: 받는 중 / 받음(그림) / 실패 */
private sealed interface PosterState {
    data object Loading : PosterState
    data class Loaded(val bitmap: Bitmap) : PosterState
    data object Failed : PosterState
}

/**
 * 행사 이미지. 의뢰서의 주소 묶음과 목표 칸 사이에 넣음.
 *   imageUrl = PlaceDetail.imageUrl. null이거나 받을 수 없는 주소면 아무것도 그리지 않음 (의뢰서의 줄 간격도 생기지 않음)
 * 받는 중에는 같은 높이(EVENT_IMAGE_HEIGHT_DP)의 칸에 작은 동그라미를 돌리고, 받으면 그 칸 안에 원본 비율 그대로 보여줌.
 * 못 받으면(연결 안 됨, 시간 초과, 그림이 아님) 칸째 사라짐. 빈 칸이나 오류 글은 남기지 않음
 */
@Composable
internal fun EventPoster(imageUrl: String?) {
    val url = remember(imageUrl) { eventImageUrl(imageUrl) } ?: return
    // 전에 받아 둔 이미지면 처음부터 그림으로 시작해서 동그라미가 번쩍이지 않음. 주소가 바뀌면(다른 장소) 상태도 새로 만듦
    var state by remember(url) {
        mutableStateOf<PosterState>(EventImageLoader.cached(url)?.let { PosterState.Loaded(it) } ?: PosterState.Loading)
    }
    // 의뢰서를 닫으면(화면에서 빠지면) 기다리기를 그만둠. 받던 파일은 시간 제한 안에서 마저 받아 보관만 해 둠 (EventImageLoader)
    LaunchedEffect(url) {
        if (state == PosterState.Loading) {
            state = EventImageLoader.load(url)?.let { PosterState.Loaded(it) } ?: PosterState.Failed
        }
    }
    val current = state
    if (current == PosterState.Failed) return
    Box(Modifier.fillMaxWidth().height(EVENT_IMAGE_HEIGHT_DP.dp), contentAlignment = Alignment.Center) {
        if (current is PosterState.Loaded) {
            // 가로÷세로 비율. 아주 길쭉한 그림은 칸에 맞게 조금 잘라서(Crop) 실처럼 가늘어지지 않게 함
            val ratio = (current.bitmap.width.toFloat() / current.bitmap.height).coerceIn(0.4f, 4f)
            Image(
                bitmap = current.bitmap.asImageBitmap(),
                contentDescription = "행사 이미지",
                // 칸(종이 폭 × 140dp) 안에서 비율을 지킨 채 가장 크게: 세로 포스터는 높이를, 가로로 긴 사진은 폭을 꽉 채움
                modifier = Modifier
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop,
            )
        } else {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        }
    }
}

/**
 * 행사 이미지 다운로드 + 메모리 보관.
 * 활동 일지의 PhotoLoader(ui/mypage/ActivityLogScreen.kt)와 같은 방식(OkHttp + BitmapFactory, 이미지 라이브러리 없음)이지만 따로 둠:
 * 외부 사이트 주소라서 로그인 토큰을 붙이면 안 되는데, PhotoLoader는 주소 모양에 따라 토큰을 붙이는 Network.client도 쓰기 때문.
 * 여기서는 fetchEventImage(전용 클라이언트 eventImageClient)로만 받음.
 * 실패(연결 안 됨, 시간 초과, 404, 너무 큼, 그림이 아님, 메모리 부족)는 모두 null. 화면(EventPoster)은 null이면 이미지 자리를 숨김
 */
private object EventImageLoader {
    /** 키 = 이미지 주소. 넘치면 오래 안 쓴 것부터 버림 */
    private val cache = object : LruCache<String, Bitmap>(EVENT_IMAGE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** 전에 받아 둔 이미지. 없으면 null */
    fun cached(url: HttpUrl): Bitmap? = cache.get(url.toString())

    suspend fun load(url: HttpUrl): Bitmap? {
        cached(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            // runCatching: 큰 그림을 읽다 메모리가 모자란 경우(OutOfMemoryError)도 실패로 봄
            runCatching {
                // 받는 사이에 의뢰서를 닫았어도 받은 그림은 보관해 둠 → 다시 열면 바로 보임
                fetchEventImage(url)?.let(::decodeScaled)?.also { cache.put(url.toString(), it) }
            }.getOrNull()
        }
    }

    /** 먼저 크기만 읽고(inJustDecodeBounds), 긴 변이 1024px 이하가 되게 줄여서 읽음. 그림 파일이 아니면 null */
    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = eventImageSampleSize(maxOf(bounds.outWidth, bounds.outHeight))
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}
