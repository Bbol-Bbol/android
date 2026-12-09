package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.review.EditorTarget
import com.bbolbbol.app.ui.review.apiFailure
import com.bbolbbol.app.ui.review.reviewItem
import com.bbolbbol.app.ui.review.reviewPage
import com.bbolbbol.app.ui.review.reviewTagList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 의뢰서 한줄평(QuestReview.kt)의 경계 경우: QuestReviewTest가 다루지 않는 것만 모음.
 * 다른 방문의 응답, 숨겨진 내 한줄평만 있는 장소, 빈 "안 쓴 방문", 장소 시트를 닫을 때(MapUiState.withoutSheet)
 */
class QuestReviewEdgeTest {
    private val place = 7L

    private val checkIn = CompletionResponse(completionId = 31, placeId = place, isFirstVisit = false, earnedPoint = 100, totalPoint = 1100, photoBonusPoint = 50)
    private val visit = WritableVisit(completionId = 31, visitedAt = "2026-12-09T14:20:00")
    private val olderVisit = WritableVisit(completionId = 12, visitedAt = "2026-11-30T10:00:00")

    private fun loaded(page: PlaceReviewPage = reviewPage()) = QuestReviewUi().loadingFor(place).withPage(place, page)

    /** 방금 인증한 방문(31)의 쓰기 시트에서 [남기기]를 눌러 보내는 중 */
    private fun sending() = loaded(reviewPage(writableVisits = listOf(visit, olderVisit)))
        .copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋았어요").beginSubmit().state

    // ---------------- 쓰기 응답 ----------------

    @Test
    fun aResponseForAnotherVisitLeavesTheOpenSheetAlone() {
        // 떠 있는 시트는 31번 방문에 쓰는 중인데 다른 방문(12)의 응답이 옴: 시트를 닫거나 그 방문에 남겼다고 적지 않음
        val state = sending()
        assertSame(state, state.afterWriteSuccess(12))
        assertSame(state, state.afterWriteFailure(12, apiFailure("REVIEW409")))
        assertSame(state, state.afterWriteFailure(12, apiFailure("NETWORK", "인터넷 연결을 확인해 주세요.")))
    }

    @Test
    fun afterAnAlreadyWrittenRefusalTheButtonCannotReopenTheSheet() {
        // REVIEW409로 거절된 뒤 시트를 닫으면 "한줄평을 남겼어요" 줄이라, 다시 눌러도(늦은 클릭) 시트를 열지 않음
        val closed = sending().afterWriteFailure(31, apiFailure("REVIEW409")).closeEditor()
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, closed))
        assertSame(closed, closed.startWrite(checkIn))
    }

    @Test
    fun closingWithoutAnOpenSheetChangesNothing() {
        val review = loaded(reviewPage(writableVisits = listOf(visit)))
        assertEquals(review, review.closeEditor())
    }

    // ---------------- [한줄평 남기기] 보임 조건 ----------------

    @Test
    fun anEmptyWritableListFromTheServerMeansWritten() {
        // 받은 "한줄평을 안 쓴 방문"이 비어 있음 = 방금 한 인증에도 이미 남김
        val review = loaded(reviewPage(items = listOf(reviewItem(1, isMine = true)), writableVisits = emptyList()))
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, review))
        assertSame(review, review.startWrite(checkIn))
    }

    @Test
    fun aReviewWrittenHereForAnotherVisitDoesNotHideTheButton() {
        // 모르는 동안 버튼을 숨기는 것은 이 시트에서 바로 그 방문(completionId)에 남겼을 때뿐
        val unknown = QuestReviewUi().loadingFor(place).copy(writtenFor = 12)
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, unknown))
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, unknown.copy(writtenFor = 31)))
    }

    // ---------------- 띠 문구 경계 ----------------

    @Test
    fun aPlaceWithOnlyMyHiddenReviewShowsTheEmptyStrip() {
        // 숨겨진 한줄평은 한줄평 수에서 빠짐(서버): 내 숨겨진 한줄평 하나뿐이면 수가 0이라 "아직 한줄평이 없어요"
        val page = reviewPage(items = listOf(reviewItem(1, isMine = true, content = "숨겨진 글", hidden = true)), totalCount = 0)
        assertEquals(
            ReviewStripContent(title = "아직 한줄평이 없어요", line = "다녀오면 첫 한줄평을 남길 수 있어요"),
            reviewStripOf(loaded(page)),
        )
    }

    @Test
    fun aCountWithNoFetchedItemsFallsBackToTheSeeAllLine() {
        // 한줄평 수는 있는데 받은 줄이 없음(그 사이 지워짐 등): 남의 글을 지어내지 않고 안내
        assertEquals("다녀온 사람들의 한줄평을 볼 수 있어요", reviewStripLine(emptyList()))
        val strip = reviewStripOf(loaded(reviewPage(items = emptyList(), totalCount = 2)))
        assertEquals(ReviewStripContent(title = "한줄평", count = "2", line = "다녀온 사람들의 한줄평을 볼 수 있어요"), strip)
    }

    @Test
    fun aHiddenReviewIsSkippedEvenWhenItIsTheOnlyOneWithALine() {
        // 숨겨진 내 한줄평만 한 줄을 적었고 나머지는 키워드만: 숨긴 글을 올리지 않고 키워드 안내
        val items = listOf(
            reviewItem(3, isMine = true, content = "숨겨진 글", hidden = true),
            reviewItem(2, content = null, tags = listOf("QUIET" to "조용해요")),
        )
        assertEquals("다녀온 사람들이 키워드를 남겼어요", reviewStripLine(items))
    }

    // ---------------- 장소 시트를 닫음 ----------------

    @Test
    fun closingThePlaceSheetClearsTheStripAndEditorButKeepsKeywordsAndGuide() {
        val tags = reviewTagList()
        val open = MapUiState(guiding = 5, review = sending().copy(tagList = tags))
        val closed = open.withoutSheet()
        // 띠·쓰기 시트·"남김" 표시를 비워서 다음 장소에 남지 않음. 키워드 목록은 장소와 상관없어서 그대로
        assertEquals(QuestReviewUi(tagList = tags), closed.review)
        assertNull(closed.review.placeId)
        assertEquals(5L, closed.guiding)
        // 닫은 뒤 늦게 온 띠 응답은 버림
        assertSame(closed.review, closed.review.withPage(place, reviewPage(items = listOf(reviewItem(1)))))
        assertEquals("한줄평을 불러오는 중…", reviewStripOf(closed.review).line)
    }

    @Test
    fun startWriteUsesTheVisitTimeOfTheCheckedInVisitNotTheNewest() {
        // "안 쓴 방문"의 순서와 상관없이 방금 인증한 방문(31)의 시각을 씀
        val review = loaded(reviewPage(writableVisits = listOf(olderVisit, visit))).startWrite(checkIn)
        assertEquals(EditorTarget.Write(31, "2026-12-09T14:20:00"), review.editor?.target)
    }
}
