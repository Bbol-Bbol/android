package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.review.ALREADY_WRITTEN_MESSAGE
import com.bbolbbol.app.ui.review.EMPTY_REVIEW_MESSAGE
import com.bbolbbol.app.ui.review.EditorTarget
import com.bbolbbol.app.ui.review.ReviewDraft
import com.bbolbbol.app.ui.review.apiFailure
import com.bbolbbol.app.ui.review.needsDiscardConfirm
import com.bbolbbol.app.ui.review.reviewItem
import com.bbolbbol.app.ui.review.reviewPage
import com.bbolbbol.app.ui.review.reviewTagList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 퀘스트 의뢰서에 붙는 장소 한줄평(QuestReview.kt)의 규칙을 화면 없이 확인함:
 * 한줄평 띠의 문구, 인증 뒤 [한줄평 남기기]를 보일지, 지도 화면에서 띄우는 쓰기 시트의 흐름
 */
class QuestReviewTest {
    private val place = 7L

    /** 이 시트에서 방금 성공한 도착 인증 (completionId 31) */
    private val checkIn = CompletionResponse(completionId = 31, placeId = place, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
    private val visit = WritableVisit(completionId = 31, visitedAt = "2026-12-09T14:20:00")
    private val olderVisit = WritableVisit(completionId = 12, visitedAt = "2026-11-30T10:00:00")

    private val quiet = ReviewTagCount("QUIET", "조용해요", "MOOD", 5)
    private val photoSpot = ReviewTagCount("PHOTO_SPOT", "사진 명소", "ACTIVITY", 3)
    private val cozy = ReviewTagCount("COZY", "아늑해요", "MOOD", 2)

    /** 그 장소의 띠를 받아 둔 상태 */
    private fun loaded(page: PlaceReviewPage = reviewPage()) = QuestReviewUi().loadingFor(place).withPage(place, page)

    // ---------------- 띠 문구 ----------------

    @Test
    fun stripSaysLoadingUntilTheFirstResponse() {
        val strip = reviewStripOf(QuestReviewUi().loadingFor(place))
        assertEquals(ReviewStripContent(title = null, line = "한줄평을 불러오는 중…"), strip)
    }

    @Test
    fun stripStaysWithAMessageWhenLoadingFailed() {
        // 띠를 숨기지 않고 같은 칸에 안내를 보임
        val strip = reviewStripOf(QuestReviewUi().loadingFor(place).withLoadFailure(place))
        assertEquals(ReviewStripContent(title = null, line = "한줄평을 불러오지 못했어요"), strip)
    }

    @Test
    fun stripSaysThereAreNoReviewsYetWhenThePlaceHasNone() {
        // 한 줄짜리 띠라서 안내는 한 마디만 (전의 둘째 줄 "다녀오면 첫 한줄평을 남길 수 있어요"는 뺌)
        val strip = reviewStripOf(loaded(reviewPage()))
        assertEquals(ReviewStripContent(title = "아직 한줄평이 없어요", count = null, chips = emptyList(), line = null), strip)
    }

    @Test
    fun stripShowsCountAndTopTwoKeywordsWithoutTheLatestLine() {
        val page = reviewPage(
            items = listOf(
                reviewItem(3, content = "야경이 정말 예뻐요", tags = listOf("QUIET" to "조용해요")),
                reviewItem(2, content = "산책하기 좋아요"),
                reviewItem(1, content = "또 올게요"),
            ),
            tagCounts = listOf(quiet, photoSpot, cozy), // 서버가 많은 순으로 줌
            totalCount = 12,
        )
        // 칩이 있으면 최신 한 줄은 띠에 올리지 않음 (한 줄에 같이 넣을 폭이 없음. 띠를 누르면 가는 한줄평 화면에 있음)
        assertEquals(
            ReviewStripContent(title = "한줄평", count = "12", chips = listOf("조용해요 5", "사진 명소 3"), line = null),
            reviewStripOf(loaded(page)),
        )
    }

    @Test
    fun stripLineSkipsHiddenAndKeywordOnlyReviews() {
        val items = listOf(
            reviewItem(4, isMine = true, content = "숨겨진 내 글", hidden = true), // 숨김은 건너뜀
            reviewItem(3, content = null, tags = listOf("QUIET" to "조용해요"), nickname = "키워드만"), // 한 줄 없음은 건너뜀
            reviewItem(2, content = "돌담길이 예뻐요", nickname = "궁궐수집가"),
            reviewItem(1, content = "또 올게요", nickname = "종로탐험가"),
        )
        assertEquals("“돌담길이 예뻐요”", reviewStripLine(items))
        // 보여 줄 한 줄이 없으면 null (안내 문장으로 채우지 않음)
        assertNull(reviewStripLine(listOf(reviewItem(1, content = null, tags = listOf("QUIET" to "조용해요"))))) // 키워드만
        assertNull(reviewStripLine(listOf(reviewItem(1, content = "숨김", hidden = true))))
        assertNull(reviewStripLine(emptyList()))
    }

    @Test
    fun stripWithoutKeywordChipsShowsTheLatestLineInTheirPlace() {
        val strip = reviewStripOf(loaded(reviewPage(items = listOf(reviewItem(1, content = "조용하고 좋았어요")))))
        assertEquals(ReviewStripContent(title = "한줄평", count = "1", chips = emptyList(), line = "“조용하고 좋았어요”"), strip)
        // 집계에 고른 수가 0인 키워드만 있어도 칩이 없는 것이라 최신 한 줄을 보임
        val zero = reviewPage(items = listOf(reviewItem(1, content = "조용하고 좋았어요")), tagCounts = listOf(quiet.copy(count = 0)))
        assertEquals(strip, reviewStripOf(loaded(zero)))
    }

    @Test
    fun stripWithKeywordOnlyReviewsShowsOnlyTheChips() {
        // 한 줄을 적은 한줄평이 없음: 키워드 칩만 보임
        val page = reviewPage(
            items = listOf(reviewItem(1, content = null, tags = listOf("QUIET" to "조용해요"))),
            tagCounts = listOf(quiet.copy(count = 1)),
        )
        assertEquals(
            ReviewStripContent(title = "한줄평", count = "1", chips = listOf("조용해요 1"), line = null),
            reviewStripOf(loaded(page)),
        )
    }

    @Test
    fun chipsTakeTheFirstTwoCountedKeywordsInServerOrder() {
        assertEquals(emptyList<String>(), reviewStripChips(emptyList()))
        assertEquals(listOf("조용해요 5"), reviewStripChips(listOf(quiet)))
        assertEquals(listOf("조용해요 5", "사진 명소 3"), reviewStripChips(listOf(quiet, photoSpot, cozy)))
        // 고른 한줄평이 없는(0) 키워드는 칩으로 만들지 않음
        assertEquals(listOf("사진 명소 3", "아늑해요 2"), reviewStripChips(listOf(quiet.copy(count = 0), photoSpot, cozy)))
        // 수는 천 단위로 끊어 적음
        assertEquals(listOf("조용해요 1,204"), reviewStripChips(listOf(quiet.copy(count = 1204))))
    }

    @Test
    fun countIsGroupedByThousands() {
        val strip = reviewStripOf(loaded(reviewPage(items = listOf(reviewItem(1)), totalCount = 1234)))
        assertEquals("1,234", strip.count)
    }

    // ---------------- 최신 한 줄 고르기 ----------------

    @Test
    fun latestLineSkipsMyHiddenReview() {
        // 가장 최신이 신고로 숨겨진 내 한줄평: 남들에게 안 보이는 글이라 띠에 올리지 않고 그다음 것을 보임
        val items = listOf(
            reviewItem(3, isMine = true, content = "숨겨진 글", hidden = true),
            reviewItem(2, content = "산책하기 좋아요"),
            reviewItem(1, content = "또 올게요"),
        )
        assertEquals("“산책하기 좋아요”", reviewStripLine(items))
    }

    @Test
    fun stripShowsOnlyTheCountWhenEveryFetchedReviewIsHidden() {
        // 받아 온 최신 3개가 모두 숨겨진 내 한줄평: 남의 글을 지어내지 않고 한줄평 수만 보임 (한줄평 수는 서버가 숨긴 것을 빼고 셈)
        val items = (3 downTo 1).map { reviewItem(it.toLong(), isMine = true, content = "숨겨진 글 $it", hidden = true) }
        assertNull(reviewStripLine(items))
        val strip = reviewStripOf(loaded(reviewPage(items = items, totalCount = 4)))
        assertEquals(ReviewStripContent(title = "한줄평", count = "4", line = null), strip)
    }

    @Test
    fun latestLineSkipsKeywordOnlyReviewsToTheNewestWrittenLine() {
        val items = listOf(
            reviewItem(3, content = null, tags = listOf("QUIET" to "조용해요")),
            reviewItem(2, content = "   "), // 빈칸뿐인 한 줄은 없는 것으로 봄
            reviewItem(1, content = "  돌담길이\n예뻐요 "),
        )
        // 줄바꿈은 빈칸으로, 앞뒤 공백은 지움 (띠는 한 줄)
        assertEquals("“돌담길이 예뻐요”", reviewStripLine(items))
    }

    @Test
    fun latestLineShowsMyOwnVisibleReview() {
        assertEquals("“내가 쓴 글”", reviewStripLine(listOf(reviewItem(2, isMine = true, content = "내가 쓴 글"), reviewItem(1, content = "남의 글"))))
    }

    // ---------------- 띠 받기 ----------------

    @Test
    fun aLateResponseForAnotherPlaceIsDropped() {
        val other = QuestReviewUi().loadingFor(8)
        assertSame(other, other.withPage(place, reviewPage(items = listOf(reviewItem(1)))))
        assertSame(other, other.withLoadFailure(place))
        assertSame(other, other.reloadingFor(place))
        // 시트를 닫은 뒤(placeId 없음)에 온 응답도 버림
        val closed = loaded().cleared()
        assertSame(closed, closed.withPage(place, reviewPage()))
    }

    @Test
    fun reloadingKeepsTheStripAndAFailedReloadKeepsItToo() {
        val page = reviewPage(items = listOf(reviewItem(1, content = "좋아요")))
        val before = reviewStripOf(loaded(page))
        val reloading = loaded(page).reloadingFor(place)
        assertEquals(before, reviewStripOf(reloading))
        assertFalse(reloading.writableKnown)
        // 다시 받다가 실패: 보이던 띠를 그대로 둠 ("불러오지 못했어요"로 바꾸지 않음)
        val failed = reloading.withLoadFailure(place)
        assertEquals(before, reviewStripOf(failed))
        assertFalse(failed.writableKnown)
        // 다시 받는 데 성공하면 새 내용
        val newer = reviewPage(items = listOf(reviewItem(2, content = "새 글"), reviewItem(1, content = "좋아요")))
        val done = reloading.withPage(place, newer)
        assertEquals("“새 글”", reviewStripOf(done).line)
        assertTrue(done.writableKnown)
        assertFalse(done.failed)
    }

    @Test
    fun aRetryAfterFailureClearsTheFailure() {
        val failed = QuestReviewUi().loadingFor(place).withLoadFailure(place)
        assertEquals("한줄평을 불러오는 중…", reviewStripOf(failed.reloadingFor(place)).line)
    }

    @Test
    fun closingTheSheetClearsEverythingButTheKeywordList() {
        val tags = reviewTagList()
        val open = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = tags).startWrite(checkIn).editContent("적던 글")
        val cleared = open.cleared()
        assertEquals(QuestReviewUi(tagList = tags), cleared)
        // 다른 장소를 열면 앞 장소의 띠가 남지 않음
        assertEquals(QuestReviewUi(placeId = 8, tagList = tags), open.loadingFor(8))
        assertEquals("한줄평을 불러오는 중…", reviewStripOf(open.loadingFor(8)).line)
    }

    @Test
    fun stripReloadsOnResumeWhileThePlaceSheetIsOpen() {
        // 한줄평 화면이나 활동 일지 [한줄평]에 다녀옴: 어디에 다녀왔든 시트가 떠 있으면 다시 받음
        assertTrue(shouldReloadStripOnResume(sheetPlaceId = place, fetching = false))
        assertFalse(shouldReloadStripOnResume(sheetPlaceId = null, fetching = false)) // 시트를 닫음
        assertFalse(shouldReloadStripOnResume(sheetPlaceId = place, fetching = true)) // 장소를 막 열어 받는 중
    }

    @Test
    fun latestLineTurnsCarriageReturnsIntoSpaces() {
        val item = reviewItem(1, content = "첫 줄\r\n둘째\r줄")
        assertEquals("“첫 줄 둘째 줄”", reviewStripLine(listOf(item)))
    }

    // ---------------- 인증 뒤 [한줄평 남기기] ----------------

    @Test
    fun writeButtonIsHiddenWithoutACheckInOnThisSheet() {
        // 이 시트에서 인증하지 않았으면 쓸 수 있는 예전 방문이 있어도 버튼을 보이지 않음 (한줄평 화면이나 활동 일지에서 씀)
        assertEquals(WriteReviewRow.HIDDEN, writeReviewRow(null, loaded(reviewPage(writableVisits = listOf(olderVisit)))))
        assertEquals(WriteReviewRow.HIDDEN, writeReviewRow(null, QuestReviewUi().loadingFor(place)))
    }

    @Test
    fun writeButtonShowsWhenTheCheckInIsAmongWritableVisits() {
        val review = loaded(reviewPage(writableVisits = listOf(visit, olderVisit)))
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, review))
    }

    @Test
    fun writeButtonGivesWayWhenTheServerSaysTheVisitIsAlreadyReviewed() {
        // 받은 "한줄평을 안 쓴 방문"에 방금 한 인증이 없음 = 이미 남김 (다른 방문은 남아 있어도)
        val review = loaded(reviewPage(writableVisits = listOf(olderVisit)))
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, review))
    }

    @Test
    fun writeButtonShowsWhileWritableVisitsAreUnknown() {
        // 띠를 아직 못 받음
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, QuestReviewUi().loadingFor(place)))
        // 못 받음
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, QuestReviewUi().loadingFor(place).withLoadFailure(place)))
        // 인증 직후 다시 받는 중: 보이던 띠의 "안 쓴 방문"은 인증 전 값이라 방금 한 인증이 없지만, 그걸 믿고 숨기지 않음
        val stale = loaded(reviewPage(writableVisits = listOf(olderVisit))).reloadingFor(place)
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, stale))
        // 그 다시 받기에 실패해도 그대로 버튼
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, stale.withLoadFailure(place)))
    }

    @Test
    fun writeButtonTurnsIntoTheWrittenLineAfterWritingAndStaysSo() {
        val tags = reviewTagList()
        val writing = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = tags).startWrite(checkIn).editContent("좋았어요").beginSubmit().state
        val written = writing.afterWriteSuccess(31)
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, written)) // 옛 응답에는 아직 쓸 수 있다고 돼 있지만
        // 띠를 다시 받는 중에도, 그 다시 받기에 실패해도 버튼이 도로 나오지 않음
        val reloading = written.reloadingFor(place)
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, reloading))
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, reloading.withLoadFailure(place)))
        // 다시 받은 응답: 그 방문이 "안 쓴 방문"에서 빠짐
        val fresh = reloading.withPage(place, reviewPage(items = listOf(reviewItem(9, isMine = true, content = "좋았어요"))))
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, fresh))
        assertEquals("“좋았어요”", reviewStripOf(fresh).line)
    }

    // ---------------- 쓰기 시트 ----------------

    @Test
    fun startWriteOpensTheEditorForTheCheckedInVisitWithoutPicking() {
        val review = loaded(reviewPage(writableVisits = listOf(visit, olderVisit))).startWrite(checkIn)
        // 방문 고르기 없이 방금 한 인증으로 바로 엶. 방문 시각은 띠 응답에서 찾음
        assertEquals(EditorTarget.Write(31, "2026-12-09T14:20:00"), review.editor?.target)
        assertEquals(ReviewDraft(), review.editor?.draft)
    }

    @Test
    fun startWriteWorksBeforeTheStripArrivesWithAnEmptyVisitTime() {
        // 인증 직후 띠를 다시 받는 중: 방문 시각을 아직 모름 → 빈 값 (시트가 그 줄을 안 그림)
        val review = QuestReviewUi().loadingFor(place).startWrite(checkIn)
        assertEquals(EditorTarget.Write(31, ""), review.editor?.target)
    }

    @Test
    fun startWriteDoesNothingWhenTheButtonIsNotShown() {
        val noCheckIn = loaded(reviewPage(writableVisits = listOf(olderVisit)))
        assertSame(noCheckIn, noCheckIn.startWrite(null))
        val alreadyWritten = loaded(reviewPage(writableVisits = listOf(olderVisit)))
        assertSame(alreadyWritten, alreadyWritten.startWrite(checkIn))
    }

    @Test
    fun startWriteTwiceKeepsTheDraft() {
        // 버튼 연타: 떠 있는 시트를 새로 열지 않음 (적던 글이 지워지지 않음)
        val typing = loaded(reviewPage(writableVisits = listOf(visit))).startWrite(checkIn).editContent("적던 글")
        assertSame(typing, typing.startWrite(checkIn))
    }

    @Test
    fun editingFillsTheDraftAndKeywordsNeedTheLoadedList() {
        val open = loaded(reviewPage(writableVisits = listOf(visit))).startWrite(checkIn)
        // 키워드 목록(한도)을 아직 못 받았으면 칩을 눌러도 아무것도 안 함
        assertSame(open, open.toggleTag("QUIET"))
        val withTags = open.copy(tagList = reviewTagList(maxTags = 1))
        val picked = withTags.toggleTag("QUIET").editContent("한 줄")
        assertEquals(ReviewDraft(content = "한 줄", tags = listOf("QUIET")), picked.editor?.draft)
        // 한도를 넘게 고르면 더하지 않고 안내
        val over = picked.toggleTag("COZY")
        assertEquals(listOf("QUIET"), over.editor?.draft?.tags)
        assertEquals("키워드는 1개까지 고를 수 있어요", over.editor?.tagNotice)
        // 적던 것이 있으니 닫을 때 버릴지 물음 (시트가 보는 값)
        assertTrue(picked.editor!!.needsDiscardConfirm)
        assertFalse(open.editor!!.needsDiscardConfirm)
    }

    @Test
    fun submitSendsOnceAndTheSheetCannotCloseWhileSending() {
        val open = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = reviewTagList()).startWrite(checkIn)
        // 빈 초안은 보내지 않고 이유를 적음
        val empty = open.beginSubmit()
        assertNull(empty.send)
        assertEquals(EMPTY_REVIEW_MESSAGE, empty.state.editor?.error)

        val started = open.toggleTag("QUIET").editContent(" 조용해요 ").beginSubmit()
        // 방금 인증한 방문(completionId)으로, 앞뒤 공백을 지운 한 줄과 고른 키워드를 보냄
        assertEquals(WriteSend(31, PlaceReviewRequest(content = "조용해요", tags = listOf("QUIET"))), started.send)
        assertTrue(started.state.editor!!.sending)
        // 연타: 두 번째는 보내지 않음
        assertNull(started.state.beginSubmit().send)
        // 보내는 중에는 닫히지 않고 고쳐지지도 않음
        assertSame(started.state, started.state.closeEditor())
        assertEquals(" 조용해요 ", started.state.editContent("바꿈").editor?.draft?.content)
    }

    @Test
    fun submitWithoutAnEditorOrKeywordLimitsSendsNothing() {
        val closed = loaded(reviewPage(writableVisits = listOf(visit)))
        assertNull(closed.beginSubmit().send)
        assertSame(closed, closed.beginSubmit().state)
        // 키워드 목록(한도)을 못 받았으면 보내지 않음
        val noLimits = closed.startWrite(checkIn).editContent("글")
        assertNull(noLimits.beginSubmit().send)
        assertFalse(noLimits.beginSubmit().state.editor!!.sending)
    }

    @Test
    fun aSuccessfulWriteClosesTheSheet() {
        val sending = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋았어요").beginSubmit().state
        val done = sending.afterWriteSuccess(31)
        assertNull(done.editor)
        assertEquals(31L, done.writtenFor)
        // 받아 둔 "안 쓴 방문"에는 그 방문이 아직 들어 있지만, 띠를 다시 받기 전에도 버튼을 도로 내놓지 않음
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, done))
    }

    @Test
    fun aFailedWriteKeepsTheSheetOpenWithTheReason() {
        val sending = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋았어요").beginSubmit().state
        val failed = sending.afterWriteFailure(31, apiFailure("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertEquals("인터넷 연결을 확인해 주세요.", failed.editor?.error)
        assertFalse(failed.editor!!.sending)
        assertEquals("좋았어요", failed.editor?.draft?.content) // 적던 글은 그대로라 다시 보낼 수 있음
        assertNull(failed.writtenFor)
        assertEquals(WriteReviewRow.BUTTON, writeReviewRow(checkIn, failed.closeEditor()))
        // 금칙어는 앱 문구로
        assertEquals("쓸 수 없는 단어가 들어 있어요", sending.afterWriteFailure(31, apiFailure("REVIEW4001")).editor?.error)
    }

    @Test
    fun anAlreadyReviewedVisitTellsWhyAndRetiresTheButton() {
        // 띠 응답을 받기 전에 눌렀는데 이미 한줄평을 남긴 방문이었음 (REVIEW409)
        val sending = QuestReviewUi().loadingFor(place).copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋았어요").beginSubmit().state
        val refused = sending.afterWriteFailure(31, apiFailure("REVIEW409"))
        assertEquals(ALREADY_WRITTEN_MESSAGE, refused.editor?.error)
        assertEquals(31L, refused.writtenFor)
        // 시트를 닫으면 버튼 대신 "한줄평을 남겼어요"
        val closed = refused.closeEditor()
        assertNull(closed.editor)
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, closed))
        // 받아 둔 띠에는 쓸 수 있는 방문이라고 돼 있었어도(그 사이 다른 기기에서 남김) 서버의 거절을 따름
        val stale = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋았어요").beginSubmit().state
        assertEquals(WriteReviewRow.WRITTEN, writeReviewRow(checkIn, stale.afterWriteFailure(31, apiFailure("REVIEW409")).closeEditor()))
    }

    @Test
    fun aResponseAfterTheSheetWasClearedChangesNothing() {
        // 보내는 중에 다른 장소를 열어 시트가 비워진 뒤 응답이 옴
        val sending = loaded(reviewPage(writableVisits = listOf(visit))).copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋았어요").beginSubmit().state
        val elsewhere = sending.loadingFor(8)
        assertSame(elsewhere, elsewhere.afterWriteSuccess(31))
        assertSame(elsewhere, elsewhere.afterWriteFailure(31, apiFailure("REVIEW409")))
    }
}
