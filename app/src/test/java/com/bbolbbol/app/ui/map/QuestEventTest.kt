package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Timeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** 기간 한정 행사 퀘스트(QuestEvent.kt): 새 응답 필드 읽기, 의뢰서의 기간 줄·링크 글자·출처, 행사 이미지 주소·받기·크기 */
class QuestEventTest {
    // PlaceDetailTest와 같은 옛 서버의 GET /places/1 응답. availableFrom, availableUntil, imageUrl 키가 아예 없음
    private val oldBody = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"placeId":1,"name":"경복궁","category":"HERITAGE","categoryName":"유적지","address":"서울 종로구 세종로 1-1","roadAddress":"서울 종로구 사직로 161","phone":null,"lat":37.5796,"lng":126.977,"radius":300,"notifyRadius":400,"kakaoPlaceUrl":"https://example.com/sample-place/1","rewardPoint":300,"expectedPoint":300,"photoBonusAvailable":true,"isHot":true,"hotType":"CURATED","completedCount":2,"visitedBefore":false,"isCompleted":false,"myLastCompletedAt":null}}"""

    // 새 서버의 행사 장소 상세 (17단계 계획 B-2의 응답 모양): 카테고리 EVENT, 기간, 이미지, 기간 배지
    private val eventBody = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"placeId":4001,"name":"서울라이트 광화문","category":"EVENT","categoryName":"행사","address":"서울 종로구 세종로 1-68","roadAddress":"서울 종로구 세종대로 172","phone":null,"lat":37.5759,"lng":126.9768,"radius":300,"notifyRadius":500,"kakaoPlaceUrl":"https://culture.seoul.go.kr/culture/culture/cultureEvent/view.do?cultcode=150001","rewardPoint":500,"expectedPoint":500,"photoBonusAvailable":true,"isHot":true,"hotType":"CURATED","completedCount":0,"visitedBefore":false,"isCompleted":false,"myLastCompletedAt":null,"badges":[{"type":"CURATED","label":"뽈뽈 추천"},{"type":"EVENT","label":"12/25까지"}],"availableFrom":"2026-12-12","availableUntil":"2026-12-25","imageUrl":"https://culture.seoul.go.kr/cmmn/file/getImage.do?atchFileId=abc123&thumb=Y"}}"""

    private fun detail(body: String) = Network.json.decodeFromString<ApiResponse<PlaceDetail>>(body).data!!

    @Test
    fun oldServerDetailHasNoEventFieldsAndAddsNothingToTheScroll() {
        val old = detail(oldBody)
        assertNull(old.availableFrom)
        assertNull(old.availableUntil)
        assertNull(old.imageUrl)
        // 의뢰서에 더 그릴 것이 하나도 없음: 기간 줄 없음, 이미지 없음, 링크 글자 그대로, 출처 없음
        assertNull(questPeriodText(old.availableFrom, old.availableUntil))
        assertNull(eventImageUrl(old.imageUrl))
        assertEquals("카카오맵에서 보기", placeLinkLabel(old.category))
        assertNull(eventSourceText(old.category))
    }

    @Test
    fun eventDetailIsReadAndShownAsEvent() {
        val event = detail(eventBody)
        assertEquals("2026-12-12", event.availableFrom)
        assertEquals("2026-12-25", event.availableUntil)
        assertEquals("https://culture.seoul.go.kr/cmmn/file/getImage.do?atchFileId=abc123&thumb=Y", event.imageUrl)

        assertEquals("기간 12/12 ~ 12/25", questPeriodText(event.availableFrom, event.availableUntil))
        assertEquals(event.imageUrl, eventImageUrl(event.imageUrl).toString())
        // 맨 아래 링크는 글자만 바뀌고 주소는 그대로 kakaoPlaceUrl (행사 상세 페이지)
        assertEquals("행사 정보 보기", placeLinkLabel(event.category))
        assertEquals("행사 정보: 서울 열린데이터광장", eventSourceText(event.category))
        assertTrue(event.kakaoPlaceUrl.startsWith("https://culture.seoul.go.kr/"))

        // 앱이 모르는 배지 종류 EVENT도 깨지지 않고 글자 그대로 칩이 됨 (뽈뽈 추천 배지는 이미 있는 칩과 겹쳐서 빠짐)
        assertEquals(listOf(RowTag("12/25까지", TagKind.POPULAR)), detailBadgeTags(event))
    }

    @Test
    fun onlyTheEventCategoryChangesTheLinkAndShowsTheSource() {
        assertTrue(isEventPlace("EVENT"))
        // 다른 카테고리, 빈 코드(옛 서버), 대소문자가 다른 글자는 행사가 아님
        listOf("HERITAGE", "MUSEUM", "", "event", "EVENTS").forEach { code ->
            assertFalse(code, isEventPlace(code))
            assertEquals(code, "카카오맵에서 보기", placeLinkLabel(code))
            assertNull(code, eventSourceText(code))
        }
    }

    @Test
    fun periodTextShowsWhicheverSidesExist() {
        assertEquals("기간 12/12 ~ 12/25", questPeriodText("2026-12-12", "2026-12-25"))
        // 앞에 0을 붙이지 않음. 해를 넘기는 기간도 그대로
        assertEquals("기간 12/20 ~ 1/5", questPeriodText("2026-12-20", "2027-01-05"))
        // 하루짜리 행사 (예: 제야의 종)
        assertEquals("기간 12/31 하루", questPeriodText("2026-12-31", "2026-12-31"))
        // 한쪽만 있으면 있는 쪽만
        assertEquals("기간 12/25까지", questPeriodText(null, "2026-12-25"))
        assertEquals("기간 12/12부터", questPeriodText("2026-12-12", null))
        // 일반 장소
        assertNull(questPeriodText(null, null))
    }

    @Test
    fun periodTextIsHiddenWhenADateCannotBeRead() {
        // 날짜 모양이 아닌 글자가 오면 죽지 않고 줄을 숨김. 한쪽만 틀려도 숨김 (반쪽 기간을 맞는 것처럼 보여주지 않게)
        assertNull(questPeriodText("12/12", "2026-12-25"))
        assertNull(questPeriodText("2026-12-12", "20261225"))
        assertNull(questPeriodText("", "2026-12-25"))
        assertNull(questPeriodText(null, "2026-12-25T23:59:59"))
        assertNull(questPeriodText("2026-13-01", null)) // 없는 달
        assertNull(questPeriodText("2026-02-30", null)) // 없는 날
        assertNull(questPeriodText("내일", "모레"))
        // 끝이 시작보다 앞인 기간도 숨김
        assertNull(questPeriodText("2026-12-25", "2026-12-12"))
    }

    @Test
    fun eventImageIsLoadedOnlyFromAbsoluteHttpAddresses() {
        assertEquals("https", eventImageUrl("https://culture.seoul.go.kr/cmmn/file/getImage.do?atchFileId=abc123&thumb=Y")?.scheme)
        assertEquals("culture.seoul.go.kr", eventImageUrl("http://culture.seoul.go.kr/a.jpg")?.host)
        // 주소가 없거나, 우리 서버 파일 같은 상대 경로거나, http(s)가 아니면 받지 않음 = 이미지 자리를 그리지 않음
        assertNull(eventImageUrl(null))
        assertNull(eventImageUrl(""))
        assertNull(eventImageUrl("   "))
        assertNull(eventImageUrl("/files/completions/1.jpg"))
        assertNull(eventImageUrl("culture.seoul.go.kr/a.jpg"))
        assertNull(eventImageUrl("ftp://culture.seoul.go.kr/a.jpg"))
        assertNull(eventImageUrl("file:///sdcard/a.jpg"))
    }

    @Test
    fun eventImageClientHasNoWayToAttachTheLoginToken() {
        // 우리 서버용 Network.client는 모든 요청에 Authorization을 붙임. 행사 이미지는 외부 사이트라 그 클라이언트를 쓰면 안 됨
        assertTrue(Network.client.interceptors.isNotEmpty())
        assertNotSame(Network.client, eventImageClient)
        // 전용 클라이언트에는 헤더를 붙일 수단(인터셉터, 401 뒤에 토큰을 다시 붙이는 인증기, 쿠키)이 하나도 없음
        assertTrue(eventImageClient.interceptors.isEmpty())
        assertTrue(eventImageClient.networkInterceptors.isEmpty())
        assertSame(Authenticator.NONE, eventImageClient.authenticator)
        assertSame(CookieJar.NO_COOKIES, eventImageClient.cookieJar)
        // 연결부터 다 받을 때까지 8초를 넘으면 실패 → 이미지 자리를 숨김
        assertEquals(8_000, eventImageClient.callTimeoutMillis)
    }

    @Test
    fun eventImageIsFetchedWithAPlainGetWithoutHeaders() {
        val url = eventImageUrl("https://culture.seoul.go.kr/cmmn/file/getImage.do?atchFileId=abc123&thumb=Y")!!
        val calls = FakeImageCalls { imageResponse(it, 200, byteArrayOf(1, 2, 3).toResponseBody()) }
        assertArrayEquals(byteArrayOf(1, 2, 3), fetchEventImage(url, calls))
        val sent = calls.requests.single()
        assertEquals("GET", sent.method)
        assertEquals(url, sent.url)
        assertEquals(0, sent.headers.size) // Authorization을 비롯해 아무 헤더도 직접 붙이지 않음
    }

    @Test
    fun eventImageFetchFailuresBecomeNullInsteadOfCrashing() {
        val url = eventImageUrl("https://culture.seoul.go.kr/a.jpg")!!
        val five = ByteArray(5) { it.toByte() }
        // 없는 파일(404), 서버 오류(500)
        assertNull(fetchEventImage(url, FakeImageCalls { imageResponse(it, 404, "없음".toResponseBody()) }))
        assertNull(fetchEventImage(url, FakeImageCalls { imageResponse(it, 500, five.toResponseBody()) }))
        // 제한(4바이트)보다 큰 파일: 크기를 알려 주는 서버도, 안 알려 주는 서버(-1)도 받지 않음
        assertNull(fetchEventImage(url, FakeImageCalls { imageResponse(it, 200, five.toResponseBody()) }, maxBytes = 4))
        assertNull(fetchEventImage(url, FakeImageCalls { imageResponse(it, 200, Buffer().write(five).asResponseBody(null, -1L)) }, maxBytes = 4))
        // 딱 제한만큼이면 받음
        assertArrayEquals(five, fetchEventImage(url, FakeImageCalls { imageResponse(it, 200, Buffer().write(five).asResponseBody(null, -1L)) }, maxBytes = 5))
        // 연결 실패, 시간 초과
        assertNull(fetchEventImage(url, FakeImageCalls { throw IOException("timeout") }))
    }

    @Test
    fun largeEventImageIsHalvedUntilLongSideFitsIn1024() {
        assertEquals(1, eventImageSampleSize(1)) // 아주 작은 그림도 그대로
        assertEquals(1, eventImageSampleSize(1024))
        assertEquals(2, eventImageSampleSize(1025))
        assertEquals(2, eventImageSampleSize(2048))
        assertEquals(4, eventImageSampleSize(3000)) // 3이 아니라 4: 2의 거듭제곱만 씀
        assertEquals(4, eventImageSampleSize(4000)) // 4000x2828 포스터 → 1000x707
        assertEquals(16, eventImageSampleSize(12000))
    }
}

/** 서버 대신 정해 둔 응답을 돌려주는 가짜 호출. 보낸 요청은 requests에 모음 (UserQuestApiTest의 FakeCalls와 같은 방식) */
private class FakeImageCalls(private val respond: (Request) -> Response) : Call.Factory {
    val requests = mutableListOf<Request>()

    override fun newCall(request: Request): Call {
        requests += request
        return object : Call {
            override fun request(): Request = request
            override fun execute(): Response = respond(request)
            override fun enqueue(responseCallback: Callback) = error("행사 이미지는 execute로만 받음")
            override fun cancel() = Unit
            override fun isExecuted(): Boolean = false
            override fun isCanceled(): Boolean = false
            override fun timeout(): Timeout = Timeout.NONE
            override fun clone(): Call = this
        }
    }
}

private fun imageResponse(request: Request, status: Int, body: ResponseBody): Response = Response.Builder()
    .request(request)
    .protocol(Protocol.HTTP_1_1)
    .code(status)
    .message("test")
    .body(body)
    .build()
