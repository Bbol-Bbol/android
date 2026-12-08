package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewCodes
import com.bbolbbol.app.data.ReviewReportReason
import com.bbolbbol.app.data.WritableVisit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * 한줄평 규칙의 경계와 예외 상황 (테스트 점검에서 더함).
 * 시간대(기기 시간대가 한국이 아님), 해 넘김, 첫 쪽 안의 중복, 다른 창이 떠 있을 때의 쓰기로 바로 열기,
 * 빈칸·줄바꿈만 있는 한 줄, 다 지운 고치기, 그 밖 에러 코드의 문구와 새로고침 여부
 */
class ReviewEdgeCaseTest {
    private val seoul: ZoneId = ZoneId.of("Asia/Seoul")
    private val latestVisit = WritableVisit(41, "2026-12-07T14:10:00")
    private val olderVisit = WritableVisit(33, "2026-11-30T10:30:00")
    private val others = reviewItem(57, isMine = false, visitedAt = "2026-12-06T17:20:00")
    private val mine = reviewItem(52, isMine = true, content = "아침에 가면 한적해요", tags = listOf("QUIET" to "조용해요"))

    private val loaded = PlaceReviewUiState(placeName = "경복궁", tagList = reviewTagList()).withFirstPage(
        reviewPage(items = listOf(others, mine), writableVisits = listOf(latestVisit, olderVisit), nextCursor = 52, hasNext = true),
    )

    /** 기기 시간대를 잠깐 바꿔서 block을 돌림 (끝나면 되돌림) */
    private fun <T> inTimeZone(id: String, block: () -> T): T {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(id))
        try {
            return block()
        } finally {
            TimeZone.setDefault(saved)
        }
    }

    // ---------------- 시간대, 해 넘김 ----------------

    @Test
    fun todayIsTheSeoulDateWhateverTheDeviceTimeZone() {
        // 서울보다 5시간 앞(+14)과 20시간 뒤(-11): 어느 시각에 돌려도 둘 중 하나는 서울과 날짜가 다름.
        // 기기 시간대로 "오늘"을 세면 여기서 걸림
        for (zone in listOf("Pacific/Kiritimati", "Pacific/Pago_Pago")) {
            inTimeZone(zone) {
                val before = LocalDate.now(seoul)
                val today = reviewToday()
                val after = LocalDate.now(seoul)
                assertTrue("$zone: $today", today == before || today == after) // 자정을 걸쳐 돌아도 맞게
            }
        }
    }

    @Test
    fun serverTimesAreReadAsSeoulTimeWithoutZoneConversion() {
        // 서버 시각은 시간대 없는 서울 시각 글자: 기기 시간대가 달라도 날짜·시각 문구가 바뀌지 않음
        val today = LocalDate.of(2026, 12, 7)
        inTimeZone("America/Los_Angeles") {
            assertEquals("12월 7일 방문", visitDayLine("2026-12-07T00:30:00", today))
            assertEquals("12월 7일 (월) 오전 12:30", visitDateTimeLine("2026-12-07T00:30:00", today))
            assertEquals("오늘", visitAgoLine("2026-12-07T00:30:00", today, latest = false))
        }
    }

    @Test
    fun aVisitLastYearIsCountedAcrossNewYear() {
        val newYear = LocalDate.of(2027, 1, 2)
        assertEquals("2일 전 · 가장 최근 방문", visitAgoLine("2026-12-31T23:30:00", newYear, latest = true))
        assertEquals("2026년 12월 31일 방문", visitDayLine("2026-12-31T23:30:00", newYear)) // 올해가 아니라 연도를 붙임
        assertEquals("2026년 12월 31일 (목) 오후 11:30", visitDateTimeLine("2026-12-31T23:30:00", newYear))
        assertEquals("1월 1일 · 2026년 12월 31일 방문", writableBannerDates(listOf(WritableVisit(2, "2027-01-01T08:00:00"), WritableVisit(1, "2026-12-31T23:30:00")), newYear))
        // 한 달이 안 된 31일 달의 끝: 30일 전은 "4주 전"
        assertEquals("4주 전", visitAgoLine("2026-12-01T10:00:00", LocalDate.of(2026, 12, 31), latest = false))
    }

    // ---------------- 쓰기 전 검사, 요청 ----------------

    @Test
    fun aLineOfOnlyNewlinesAndSpacesCountsAsEmpty() {
        val limits = reviewTagList()
        val typed = editorForWrite(latestVisit).withContent("\n \r\n\t")
        assertEquals(0, reviewContentLength(typed.draft.content))
        assertEquals("0/100", contentCounter(typed.draft.content, limits.maxContentLength))
        val blocked = typed.beginSubmit(limits)
        assertNull(blocked.send)
        assertEquals(EMPTY_REVIEW_MESSAGE, blocked.editor.error)
        // 키워드가 있으면 빈 한 줄은 빠지고 키워드만 감
        assertEquals(PlaceReviewRequest(content = null, tags = listOf("COZY")), typed.toggledTag("COZY", 3).beginSubmit(limits).send!!.request)
    }

    @Test
    fun exactlyTheLimitsPassAndOneMoreIsStopped() {
        val limits = reviewTagList(maxTags = 3, maxContentLength = 100)
        val full = editorForWrite(latestVisit).withContent("가".repeat(100))
            .toggledTag("COZY", 3).toggledTag("QUIET", 3).toggledTag("MORNING", 3)
        assertEquals(PlaceReviewRequest("가".repeat(100), listOf("COZY", "QUIET", "MORNING")), full.beginSubmit(limits).send!!.request)
        // 한 줄이 넘으면 키워드가 맞아도 막힘
        val over = full.withContent("가".repeat(101)).beginSubmit(limits)
        assertNull(over.send)
        assertEquals("한 줄은 100자까지 쓸 수 있어요", over.editor.error)
        assertFalse(over.editor.sending)
    }

    @Test
    fun clearingEverythingInAnEditIsStoppedAndClearingOnlyTheLineKeepsTheTags() {
        val limits = reviewTagList()
        val opened = editorForEdit(mine)
        // 다 지우고 보내면 서버가 COMMON400을 주므로 보내기 전에 막음
        val emptied = opened.withContent("").toggledTag("QUIET", 3).beginSubmit(limits)
        assertNull(emptied.send)
        assertEquals(EMPTY_REVIEW_MESSAGE, emptied.editor.error)
        // 한 줄만 지움: content는 빠지고(서버가 비움) 손대지 않은 키워드는 그대로 감
        val lineCleared = opened.withContent("   ").beginSubmit(limits)
        assertEquals(EditorTarget.Edit(52, mine.visitedAt), lineCleared.send!!.target)
        assertEquals(PlaceReviewRequest(content = null, tags = listOf("QUIET")), lineCleared.send!!.request)
    }

    // ---------------- 목록: 중복과 페이징 끝 ----------------

    @Test
    fun theFirstPageShowsAReviewOnlyOnceEvenIfTheServerRepeatsIt() {
        val again = others.copy(content = "같은 한줄평이 또 옴")
        val state = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(others, mine, again)))
        assertEquals(listOf(57L, 52L), state.list.items.map { it.reviewId })
        assertEquals("좋아요", state.list.items.first().content) // 먼저 온 것을 둠
    }

    @Test
    fun aNextPageOfOnlyRepeatsAddsNothingAndAMissingCursorStopsPaging() {
        val more = loaded.startLoadingMore()!!.withMorePage(reviewPage(items = listOf(mine, others), nextCursor = 30, hasNext = true))
        assertEquals(listOf(57L, 52L), more.list.items.map { it.reviewId })
        assertEquals(30L, more.list.nextCursor) // cursor는 넘어가서 같은 쪽을 되풀이하지 않음
        // 다음 쪽이 있다는데 cursor가 없는 쪽이 오면 더 받지 않음 (cursor 없이 부르면 첫 쪽이 다시 옴)
        val noCursor = more.startLoadingMore()!!.withMorePage(reviewPage(items = listOf(reviewItem(20)), nextCursor = null, hasNext = true))
        assertEquals(listOf(57L, 52L, 20L), noCursor.list.items.map { it.reviewId })
        assertNull(noCursor.startLoadingMore())
    }

    @Test
    fun aRefreshStartedWhileTheNextPageWasLoadingReplacesTheList() {
        // 다음 쪽을 받는 중에 쓰기가 끝나 첫 쪽부터 다시 받음: 새 첫 쪽이 통째로 바꾸고 받는 중 표시도 끝남
        val refreshed = loaded.startLoadingMore()!!.refreshingFirstPage()
        assertNull(refreshed.startLoadingMore())
        val fresh = refreshed.withFirstPage(reviewPage(items = listOf(reviewItem(60, isMine = true), others), writableVisits = listOf(olderVisit)))
        assertEquals(listOf(60L, 57L), fresh.list.items.map { it.reviewId })
        assertFalse(fresh.list.loading)
        assertNull(fresh.list.nextCursor)
        assertEquals(listOf(olderVisit), fresh.writableVisits)
    }

    // ---------------- 쓰기로 바로 열기 (writeCompletionId) ----------------

    @Test
    fun theRequestedVisitDoesNotCoverAnOpenDialogAndIsStillUsedUp() {
        val page = reviewPage(items = listOf(others, mine), writableVisits = listOf(latestVisit, olderVisit))
        // 다시 시도로 첫 쪽을 받는 사이 신고 창이 떠 있음: 창을 덮지 않고, 쓰기 요청은 한 번 본 것으로 비움
        val reporting = PlaceReviewUiState(pendingWriteCompletionId = 33, report = ReviewReportState(57)).withFirstPage(page)
        assertNull(reporting.editor)
        assertEquals(ReviewReportState(57), reporting.report)
        assertNull(reporting.pendingWriteCompletionId)
        // 삭제 창, 방문 고르기도 같음
        val deleting = PlaceReviewUiState(pendingWriteCompletionId = 33, delete = ReviewDeleteState(52)).withFirstPage(page)
        assertNull(deleting.editor)
        assertEquals(ReviewDeleteState(52), deleting.delete)
        val picking = PlaceReviewUiState(pendingWriteCompletionId = 33, picker = VisitPickerState(listOf(latestVisit), 41)).withFirstPage(page)
        assertNull(picking.editor)
        assertEquals(41L, picking.picker!!.selectedId)
    }

    // ---------------- 에러 문구와 새로고침 ----------------

    @Test
    fun theReloadCodesAreExactlyTheOnesThatMeanTheListIsStale() {
        assertEquals(
            setOf("REVIEW409", "REVIEW403", "REVIEW404", "REVIEW4041", "COMPLETION404", "COMPLETION403"),
            ReviewCodes.STALE_LIST,
        )
    }

    @Test
    fun aForbiddenWordUsesAppWordingEvenWithFieldErrors() {
        val e = apiFailure(
            ReviewCodes.FORBIDDEN_WORD, "한줄평에 사용할 수 없는 단어가 들어 있습니다.",
            """{"errors":[{"field":"content","reason":"한줄평에 사용할 수 없는 단어가 들어 있습니다."}]}""",
        )
        assertEquals("쓸 수 없는 단어가 들어 있어요", reviewErrorMessage(e))
    }

    @Test
    fun otherCodesShowTheServerMessage() {
        assertEquals("존재하지 않는 방문 기록입니다.", reviewErrorMessage(ApiException(ReviewCodes.COMPLETION_NOT_FOUND, "존재하지 않는 방문 기록입니다.")))
        assertEquals("내 방문 기록이 아닙니다.", reviewErrorMessage(ApiException(ReviewCodes.NOT_MY_COMPLETION, "내 방문 기록이 아닙니다.")))
        assertEquals("내 한줄평은 신고할 수 없습니다.", reviewErrorMessage(ApiException(ReviewCodes.SELF_REPORT, "내 한줄평은 신고할 수 없습니다.")))
        // COMMON400인데 data가 칸별 이유 모양이 아님: 서버 문구
        assertEquals("입력값을 다시 확인해 주세요.", reviewErrorMessage(apiFailure(ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.", """{"unexpected":true}""")))
    }

    @Test
    fun anInvalidReportReasonKeepsTheDialogWithTheFieldReason() {
        val sending = loaded.startReport(others).pickReportReason(ReviewReportReason.OTHER).beginReport().state
        val invalid = sending.afterReportFailure(
            apiFailure(ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.", """{"errors":[{"field":"reason","reason":"신고 사유를 다시 골라 주세요."}]}"""),
        )
        assertFalse(invalid.reload)
        assertEquals("신고 사유를 다시 골라 주세요.", invalid.state.report!!.error)
        assertFalse(invalid.state.report!!.sending)
        assertNull(invalid.state.notice)
    }

    @Test
    fun anInvalidListRequestShowsTheFieldReasonWithRetry() {
        // 목록의 COMMON400(size, cursor): 닫힌 장소가 아니라서 [다시 시도]를 보임
        val failed = PlaceReviewUiState().withFirstPageError(
            apiFailure(ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.", """{"errors":[{"field":"size","reason":"size는 1 이상 50 이하여야 합니다."}]}"""),
        )
        assertFalse(failed.gone)
        assertEquals("size는 1 이상 50 이하여야 합니다.", failed.list.error)
    }

    @Test
    fun aClosedPlaceOnTheNextPageKeepsTheListAndShowsTheNotice() {
        // 다음 쪽을 받다가 장소가 닫힘: 받은 목록은 두고 목록 끝에 안내
        val failed = loaded.startLoadingMore()!!.withMorePageError(ApiException(ReviewCodes.PLACE_NOT_FOUND, "존재하지 않는 장소입니다."))
        assertEquals(2, failed.list.items.size)
        assertEquals(PLACE_GONE_MESSAGE, failed.list.error)
    }
}
