package com.bbolbbol.app.ui.title

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.FakeCalls
import com.bbolbbol.app.data.createApiService
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 칭호 계산에 쓸 활동 일지 전체를 이어 받기 (TitleLoader.kt): 요청이 서버가 받는 모양으로 나가는지, 커서로 다음 쪽을 잇는지,
 * 끝없이 돌지 않는지, 중간에 실패하면 일부만 받은 것으로 세지 않는지. 서버 대신 가짜 호출 공장(FakeCalls)으로 Retrofit이 만든 요청을 봄
 */
class TitleLoaderTest {
    /** 활동 일지 한 줄 (서버가 주는 모양. 임무 칸은 서버 19부터 있음) */
    private fun item(id: Long, placeId: Long = id, category: String = "CAFE", at: String = "2026-12-01T14:00:00") =
        """{"completionId":$id,"placeId":$placeId,"placeName":"장소 $placeId","category":"$category","address":"서울 종로구","earnedPoint":150,"photoUrl":null,"completedAt":"$at","missionCode":null,"missionPassed":null,"missionBonusPoint":0}"""

    /** 활동 일지 한 쪽의 응답 본문 */
    private fun page(ids: List<Long>, nextCursor: Long?, hasNext: Boolean) =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"completions":[${ids.joinToString(",") { item(it) }}],"nextCursor":$nextCursor,"hasNext":$hasNext}}"""

    private val serverError = """{"success":false,"code":"COMMON500","message":"서버 오류","data":null}"""

    private fun Request.queries(): Map<String, String?> = url.queryParameterNames.associateWith { url.queryParameter(it) }

    // 한 쪽으로 끝나면 요청은 한 번: 기간 없이(from, to 없음) 50줄을 청함
    @Test
    fun singlePageIsOneRequestWithoutDates() {
        val calls = FakeCalls(200, page(listOf(3, 2, 1), nextCursor = null, hasNext = false))
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()

        assertEquals(listOf(3L, 2L, 1L), log.map { it.completionId })
        assertEquals("CAFE", log.first().category)
        assertEquals("2026-12-01T14:00:00", log.first().completedAt)
        val request = calls.requests.single()
        assertEquals("GET", request.method)
        assertTrue(request.url.encodedPath.endsWith("/users/me/completions"))
        assertEquals(mapOf("size" to "50"), request.queries())
    }

    // 다음 쪽이 있으면 응답의 nextCursor를 그대로 보내 이어 받고, 받은 순서(최신순)대로 붙임
    @Test
    fun followsTheCursorUntilTheLastPage() {
        val calls = FakeCalls(
            listOf(
                200 to page(listOf(9, 8, 7), nextCursor = 7, hasNext = true),
                200 to page(listOf(6, 5, 4), nextCursor = 4, hasNext = true),
                200 to page(listOf(3), nextCursor = null, hasNext = false),
            ),
        )
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()

        assertEquals(listOf(9L, 8L, 7L, 6L, 5L, 4L, 3L), log.map { it.completionId })
        assertEquals(
            listOf(mapOf("size" to "50"), mapOf("cursor" to "7", "size" to "50"), mapOf("cursor" to "4", "size" to "50")),
            calls.requests.map { it.queries() },
        )
    }

    // 이어 받은 일지로 칭호를 셈: 두 쪽에 걸친 카페 세 곳이면 카페 탐험가 Lv.1
    @Test
    fun titlesCountAcrossPages() {
        val calls = FakeCalls(
            listOf(
                200 to page(listOf(3, 2), nextCursor = 2, hasNext = true),
                200 to page(listOf(1), nextCursor = null, hasNext = false),
            ),
        )
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()
        val cafe = earnedTitles(log, courseProgress = null).single { it.code == TitleCode.CAFE_EXPLORER }
        assertEquals(3, cafe.count)
        assertEquals("카페 탐험가 Lv.1", cafe.label)
    }

    // 서버가 다음 쪽이 있다고만 계속 답해도 정해 둔 쪽 수에서 멈추고, 그때까지 받은 것을 돌려줌
    @Test
    fun stopsAtThePageLimit() {
        val calls = FakeCalls((1..10L).map { n -> 200 to page(listOf(100 - n), nextCursor = 100 - n, hasNext = true) })
        val log = runBlocking { loadAllCompletions(createApiService(calls), maxPages = 3) }.getOrThrow()

        assertEquals(3, calls.requests.size)
        assertEquals(listOf(99L, 98L, 97L), log.map { it.completionId })
    }

    // 기본 상한은 20쪽 (50줄 × 20쪽 = 최근 1,000번)
    @Test
    fun defaultLimitIsTwentyPages() {
        val calls = FakeCalls((1..30L).map { n -> 200 to page(listOf(1000 - n), nextCursor = 1000 - n, hasNext = true) })
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()

        assertEquals(TITLE_LOG_MAX_PAGES, calls.requests.size)
        assertEquals(20, log.size)
        assertEquals(50, TITLE_LOG_PAGE_SIZE)
    }

    // 서버가 같은 커서를 다시 주면(같은 쪽을 되풀이) 거기서 멈춤
    @Test
    fun stopsWhenTheCursorDoesNotMove() {
        // FakeCalls는 마지막 응답을 되풀이함 → 둘째 응답부터 nextCursor가 늘 5
        val calls = FakeCalls(200, page(listOf(5), nextCursor = 5, hasNext = true))
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()

        assertEquals(2, calls.requests.size)
        assertEquals(listOf(5L, 5L), log.map { it.completionId })
    }

    // 다음 쪽이 있다는데 커서가 없으면 이어 받을 수 없어서 멈춤
    @Test
    fun stopsWhenThereIsNoCursorToFollow() {
        val calls = FakeCalls(200, page(listOf(2, 1), nextCursor = null, hasNext = true))
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()

        assertEquals(1, calls.requests.size)
        assertEquals(2, log.size)
    }

    // 인증이 하나도 없는 계정: 빈 일지 (실패가 아님)
    @Test
    fun emptyLogIsSuccess() {
        val calls = FakeCalls(200, page(emptyList(), nextCursor = null, hasNext = false))
        val log = runBlocking { loadAllCompletions(createApiService(calls)) }.getOrThrow()
        assertTrue(log.isEmpty())
        assertTrue(earnedTitles(log, courseProgress = null).none { it.earned })
    }

    // 중간 쪽이 실패하면 전체가 실패: 일부만 받은 일지로 칭호를 세지 않음
    @Test
    fun aFailedPageFailsTheWholeLoad() {
        val calls = FakeCalls(
            listOf(
                200 to page(listOf(9, 8, 7), nextCursor = 7, hasNext = true),
                500 to serverError,
            ),
        )
        val result = runBlocking { loadAllCompletions(createApiService(calls)) }

        assertTrue(result.isFailure)
        assertEquals("COMMON500", (result.exceptionOrNull() as ApiException).code)
        assertEquals(2, calls.requests.size)
    }

    // 첫 쪽부터 실패해도 failure로 돌려줌 (화면은 "불러오지 못했어요")
    @Test
    fun aFailedFirstPageIsFailure() {
        val calls = FakeCalls(401, """{"success":false,"code":"AUTH4011","message":"로그인이 필요합니다.","data":null}""")
        val result = runBlocking { loadAllCompletions(createApiService(calls)) }
        assertTrue(result.isFailure)
        assertEquals(1, calls.requests.size)
    }
}
