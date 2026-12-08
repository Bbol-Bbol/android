package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewCodes
import com.bbolbbol.app.data.ReviewReportReason
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.mypage.firstPageError
import com.bbolbbol.app.ui.mypage.isEmptyLoaded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 한줄평 화면이 목록 받기와 동작(쓰기, 고치기, 지우기, 신고)에 따라 상태를 바꾸는 규칙 (PlaceReviewState.kt).
 * 이 앱에는 코루틴 테스트 도구가 없어서 상태 바꾸는 규칙을 화면 상태만 받는 함수로 빼 두었고, 여기서 그 함수들을 확인함
 */
class PlaceReviewStateTest {
    private val latestVisit = WritableVisit(41, "2026-12-07T14:10:00")
    private val olderVisit = WritableVisit(33, "2026-11-30T10:30:00")

    private val others = reviewItem(57, isMine = false, visitedAt = "2026-12-06T17:20:00")
    private val mine = reviewItem(52, isMine = true, content = "아침에 가면 한적해요", tags = listOf("QUIET" to "조용해요"), visitedAt = "2026-12-01T09:05:00")
    private val mineHidden = reviewItem(40, isMine = true, visitedAt = "2026-11-02T11:00:00", hidden = true)
    private val counts = listOf(ReviewTagCount("QUIET", "조용해요", "MOOD", 2))

    private val firstPage = reviewPage(
        items = listOf(others, mine, mineHidden),
        writableVisits = listOf(latestVisit, olderVisit),
        tagCounts = counts,
        totalCount = 12,
        nextCursor = 40,
        hasNext = true,
    )

    /** 첫 쪽과 키워드 목록을 받은 화면 */
    private val loaded = PlaceReviewUiState(placeName = "경복궁", tagList = reviewTagList()).withFirstPage(firstPage)

    // ---------------- 목록 ----------------

    @Test
    fun theScreenStartsLoadingAndTheFirstPageFillsEverything() {
        val start = PlaceReviewUiState(placeName = "경복궁")
        assertTrue(start.list.loading)
        assertFalse(start.list.loaded)
        assertFalse(start.showTagCard)
        assertFalse(start.showWriteBanner)

        assertEquals(listOf(57L, 52L, 40L), loaded.list.items.map { it.reviewId })
        assertTrue(loaded.list.loaded)
        assertFalse(loaded.list.loading)
        assertEquals(40L, loaded.list.nextCursor)
        assertTrue(loaded.list.hasNext)
        assertTrue(loaded.canWrite)
        assertEquals(listOf(latestVisit, olderVisit), loaded.writableVisits)
        assertEquals(12L, loaded.totalCount)
        assertEquals(counts, loaded.tagCounts)
        assertTrue(loaded.showTagCard)
        assertTrue(loaded.showWriteBanner)
        // 방문 고르기의 "이미 쓴 방문" 안내는 첫 쪽 안의 내 한줄평으로만 만듦 (숨겨진 내 한줄평도 쓴 방문)
        assertEquals(listOf("2026-12-01T09:05:00", "2026-11-02T11:00:00"), loaded.writtenVisits)
    }

    @Test
    fun aPlaceWithNoReviewsHidesTheTagCardAndAVisitorWithNothingToWriteSeesNoBanner() {
        val empty = PlaceReviewUiState().withFirstPage(reviewPage())
        assertTrue(empty.list.isEmptyLoaded)
        assertFalse(empty.showTagCard)
        assertFalse(empty.showWriteBanner)
        // 내용만 쓴 한줄평뿐이면 키워드 집계가 비어 있어 카드를 숨김
        val noTags = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(others), totalCount = 1))
        assertFalse(noTags.showTagCard)
        // 숨겨진 내 한줄평만 있으면 한줄평 수는 0 (숨긴 것은 세지 않음)
        val hiddenOnly = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(mineHidden), totalCount = 0))
        assertFalse(hiddenOnly.showTagCard)
        assertEquals(listOf(40L), hiddenOnly.list.items.map { it.reviewId })
    }

    @Test
    fun theNextPageIsAppendedAndTheHeaderValuesStayFromTheFirstPage() {
        val loading = loaded.startLoadingMore()!!
        assertTrue(loading.list.loading)
        assertNull(loading.startLoadingMore()) // 받는 중에 또 받지 않음

        val older = reviewItem(31)
        // 둘째 쪽: 그 사이 숫자가 달라졌어도 집계와 쓸 수 있는 방문은 첫 쪽의 값을 둠. 같은 한줄평이 또 오면 한 번만
        val more = loading.withMorePage(reviewPage(items = listOf(mineHidden, older), totalCount = 99, nextCursor = null, hasNext = false))
        assertEquals(listOf(57L, 52L, 40L, 31L), more.list.items.map { it.reviewId })
        assertFalse(more.list.loading)
        assertFalse(more.list.hasNext)
        assertNull(more.list.nextCursor)
        assertEquals(12L, more.totalCount)
        assertEquals(listOf(latestVisit, olderVisit), more.writableVisits)
        assertNull(more.startLoadingMore()) // 끝까지 받음
    }

    @Test
    fun theNextPageIsNotRequestedBeforeTheFirstPageArrives() {
        assertNull(PlaceReviewUiState().startLoadingMore()) // 첫 쪽을 받는 중
        assertNull(PlaceReviewUiState().withFirstPageError(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")).startLoadingMore())
        assertNull(PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(others))).startLoadingMore()) // 다음 쪽이 없음
        // 다음 쪽이 있다는데 cursor가 없음: cursor 없이 부르면 첫 쪽이 다시 오므로 받지 않음
        assertNull(PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(others), nextCursor = null, hasNext = true)).startLoadingMore())
    }

    @Test
    fun aFailedNextPageKeepsTheListAndCanBeRetried() {
        val failed = loaded.startLoadingMore()!!.withMorePageError(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertEquals(3, failed.list.items.size)
        assertEquals("인터넷 연결을 확인해 주세요.", failed.list.error)
        assertNull(failed.list.firstPageError) // 화면 가운데 오류가 아니라 목록 끝의 오류
        assertFalse(failed.list.loading)
        // 다시 시도하면 오류를 지우고 같은 cursor로 받음
        val retry = failed.startLoadingMore()!!
        assertNull(retry.list.error)
        assertEquals(40L, retry.list.nextCursor)
    }

    @Test
    fun aFailedFirstPageShowsTheReasonWithRetry() {
        val failed = PlaceReviewUiState(placeName = "경복궁").withFirstPageError(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertEquals("인터넷 연결을 확인해 주세요.", failed.list.firstPageError)
        assertFalse(failed.gone) // [다시 시도]를 보임
        assertFalse(failed.list.loading)
        // [다시 시도]: 오류를 지우고 처음부터 받음
        val retry = failed.loadingFirstPage()
        assertTrue(retry.list.loading)
        assertNull(retry.list.error)
        assertEquals("경복궁", retry.placeName)
    }

    @Test
    fun aClosedPlaceShowsOnlyTheNoticeWithoutRetry() {
        // 17단계가 닫은(숨긴) 장소: 다시 시도해도 같아서 안내만
        val gone = PlaceReviewUiState().withFirstPageError(ApiException(ReviewCodes.PLACE_NOT_FOUND, "존재하지 않는 장소입니다."))
        assertTrue(gone.gone)
        assertEquals("지금은 볼 수 없는 장소예요", gone.list.error)
        // 목록을 보다가 다시 받았는데 장소가 닫혔어도 같음: 보이던 목록과 배너를 치움
        val closedLater = loaded.refreshingFirstPage().withFirstPageError(ApiException(ReviewCodes.PLACE_NOT_FOUND, "존재하지 않는 장소입니다."))
        assertTrue(closedLater.gone)
        assertTrue(closedLater.list.items.isEmpty())
        assertFalse(closedLater.showWriteBanner)
        assertFalse(closedLater.showTagCard)
        assertFalse(closedLater.canWrite)
        assertTrue(closedLater.writableVisits.isEmpty())
    }

    @Test
    fun refreshingKeepsTheListVisibleAndTheNewFirstPageReplacesIt() {
        val refreshing = loaded.refreshingFirstPage()
        assertEquals(3, refreshing.list.items.size) // 받는 동안 보이던 목록 그대로
        assertTrue(refreshing.list.loaded)
        assertTrue(refreshing.list.loading)
        assertNull(refreshing.startLoadingMore()) // 그동안 다음 쪽은 받지 않음 (옛 쪽이 새 목록에 붙지 않게)

        // 방금 쓴 한줄평이 맨 위에 온 새 첫 쪽: 이어 붙이지 않고 통째로 바꿈
        val written = reviewItem(60, isMine = true, visitedAt = latestVisit.visitedAt)
        val fresh = refreshing.withFirstPage(
            reviewPage(items = listOf(written, others), writableVisits = listOf(olderVisit), totalCount = 13, tagCounts = counts),
        )
        assertEquals(listOf(60L, 57L), fresh.list.items.map { it.reviewId })
        assertFalse(fresh.list.loading)
        assertFalse(fresh.list.hasNext)
        assertEquals(listOf(olderVisit), fresh.writableVisits) // 쓴 방문은 빠짐
        assertEquals(13L, fresh.totalCount)
        assertEquals(listOf(latestVisit.visitedAt), fresh.writtenVisits)
    }

    @Test
    fun writingCannotStartFromTheStaleBannerWhileTheListIsRefreshing() {
        // 가장 최근 방문에 쓰고 난 직후: 첫 쪽을 다시 받는 동안 "안 쓴 방문"은 옛 값이라 방금 쓴 방문이 남아 있음
        val sending = loaded.startWrite().writeForPickedVisit().editContent("좋아요").beginSubmit().state
        val refreshing = sending.afterSubmitSuccess().state.refreshingFirstPage()
        assertTrue(refreshing.refreshing)
        assertEquals(listOf(latestVisit, olderVisit), refreshing.writableVisits)
        assertTrue(refreshing.showWriteBanner) // 배너는 그대로 보이고(깜빡이지 않게) 화면이 버튼만 끔
        // 그동안 [한줄평 쓰기]를 눌러도 방문 고르기·쓰기 시트가 열리지 않음 (열리면 방금 쓴 방문으로 또 쓰게 됨)
        val pressed = refreshing.startWrite()
        assertNull(pressed.picker)
        assertNull(pressed.editor)

        // 새 첫 쪽이 오면 받아 온 방문으로 쓸 수 있음 (남은 방문이 1개라 바로 쓰기 시트)
        val fresh = refreshing.withFirstPage(
            reviewPage(items = listOf(reviewItem(60, isMine = true, visitedAt = latestVisit.visitedAt), others), writableVisits = listOf(olderVisit)),
        )
        assertFalse(fresh.refreshing)
        assertEquals(EditorTarget.Write(33, olderVisit.visitedAt), fresh.startWrite().editor!!.target)
    }

    @Test
    fun onlyAReloadOfTheFirstPageCountsAsRefreshing() {
        assertFalse(PlaceReviewUiState().refreshing) // 처음 받는 중
        assertFalse(loaded.refreshing)
        // 다음 쪽을 받는 중: 배너의 방문은 그대로 맞아서 쓸 수 있음
        val loadingMore = loaded.startLoadingMore()!!
        assertFalse(loadingMore.refreshing)
        assertNotNull(loadingMore.startWrite().picker)
        // 다시 받다가 실패했거나, [다시 시도]로 처음부터 받으면 끝남
        assertFalse(loaded.refreshingFirstPage().withFirstPageError(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")).refreshing)
        assertFalse(loaded.refreshingFirstPage().loadingFirstPage().refreshing)
    }

    @Test
    fun aFailedRefreshDropsTheStaleListAndOffersRetry() {
        val failed = loaded.refreshingFirstPage().withFirstPageError(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertEquals("인터넷 연결을 확인해 주세요.", failed.list.firstPageError)
        assertFalse(failed.gone)
        assertFalse(failed.showWriteBanner)
        assertFalse(failed.showTagCard)
        assertNotNull(failed.tagList) // 키워드 목록은 그대로
    }

    // ---------------- 쓰기로 바로 열기 (writeCompletionId) ----------------

    @Test
    fun theRequestedVisitOpensTheEditorOnceWhenTheFirstPageArrives() {
        val start = PlaceReviewUiState(placeName = "경복궁", pendingWriteCompletionId = 33)
        assertNull(start.editor) // 첫 쪽을 받기 전에는 열지 않음

        val opened = start.withFirstPage(firstPage)
        assertEquals(EditorTarget.Write(33, olderVisit.visitedAt), opened.editor!!.target)
        assertEquals(ReviewDraft(), opened.editor!!.draft)
        assertNull(opened.picker) // 방문이 2개여도 고르기 시트 없이 그 방문으로 바로
        assertNull(opened.pendingWriteCompletionId) // 한 번 쓰고 비움
        assertNull(opened.notice) // 쓸 수 있는 방문이라 안내는 없음

        // 시트를 닫은 뒤 목록을 다시 받아도(쓰기·지우기 뒤, 다시 시도) 또 열리지 않음
        val closed = opened.closeEditor()
        assertNull(closed.refreshingFirstPage().withFirstPage(firstPage).editor)
        assertNull(closed.loadingFirstPage().withFirstPage(firstPage).editor)
    }

    @Test
    fun aRequestedVisitThatIsAlreadyWrittenOpensNoSheetAndSaysWhyOnce() {
        // 이미 한줄평을 쓴 방문(활동 일지의 [한줄평]은 쓴 방문에서도 눌림): 받아 온 writableVisits에 없으면 시트를 열지 않고 이유를 알림
        val written = PlaceReviewUiState(pendingWriteCompletionId = 999).withFirstPage(firstPage)
        assertNull(written.editor)
        assertNull(written.picker)
        assertNull(written.pendingWriteCompletionId) // 한 번 본 것이라 비움
        assertEquals("이 방문에는 이미 한줄평을 남겼어요", written.notice)
        assertEquals(3, written.list.items.size) // 목록은 그대로 보임
        // 안내가 사라진 뒤 목록을 다시 받아도(쓰기·지우기 뒤, 다시 시도) 또 뜨지 않음
        val later = written.copy(notice = null)
        assertNull(later.refreshingFirstPage().withFirstPage(firstPage).notice)
        assertNull(later.loadingFirstPage().withFirstPage(firstPage).notice)
        // 쓸 수 있는 방문이 하나도 없는 장소도 같음
        val none = PlaceReviewUiState(pendingWriteCompletionId = 41).withFirstPage(reviewPage(items = listOf(others)))
        assertNull(none.editor)
        assertNull(none.pendingWriteCompletionId)
        assertEquals("이 방문에는 이미 한줄평을 남겼어요", none.notice)
    }

    @Test
    fun theRequestedVisitWaitsForARetryWhenTheFirstPageFails() {
        val failed = PlaceReviewUiState(pendingWriteCompletionId = 41).withFirstPageError(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertNull(failed.editor)
        assertEquals(41L, failed.pendingWriteCompletionId) // 아직 쓰지 않음
        assertNull(failed.notice) // 목록을 못 받았으니 썼는지도 아직 모름
        val retried = failed.loadingFirstPage().withFirstPage(firstPage)
        assertEquals(EditorTarget.Write(41, latestVisit.visitedAt), retried.editor!!.target)
        assertNull(retried.pendingWriteCompletionId)
    }

    @Test
    fun withoutARequestedVisitTheFirstPageOpensNothing() {
        assertNull(loaded.editor)
        assertNull(loaded.picker)
        assertNull(loaded.pendingWriteCompletionId)
        assertNull(loaded.notice) // 쓰기로 바로 열어 달라는 방문이 없으면 안내도 없음
        // 쓸 수 있는 방문이 없는 장소를 그냥 열었을 때도 같음
        assertNull(PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(others))).notice)
    }

    // ---------------- 쓰기: 방문 고르기 ----------------

    @Test
    fun writingWithOneVisitSkipsThePicker() {
        val one = PlaceReviewUiState(tagList = reviewTagList()).withFirstPage(reviewPage(items = listOf(others), writableVisits = listOf(latestVisit)))
        val started = one.startWrite()
        assertNull(started.picker)
        assertEquals(EditorTarget.Write(41, latestVisit.visitedAt), started.editor!!.target)
    }

    @Test
    fun writingWithTwoOrMoreVisitsOpensThePickerOnTheLatestVisit() {
        val started = loaded.startWrite()
        assertNull(started.editor)
        assertEquals(VisitPickerState(listOf(latestVisit, olderVisit), selectedId = 41), started.picker)

        // 다른 방문을 고르고 [이 방문으로 쓰기]
        val picked = started.pickVisit(33)
        assertEquals(33L, picked.picker!!.selectedId)
        assertSame(picked, picked.pickVisit(999)) // 목록에 없는 방문은 무시
        val writing = picked.writeForPickedVisit()
        assertNull(writing.picker)
        assertEquals(EditorTarget.Write(33, olderVisit.visitedAt), writing.editor!!.target)

        // 고르지 않고 닫으면 아무 시트도 없음
        val dismissed = started.closePicker()
        assertNull(dismissed.picker)
        assertNull(dismissed.editor)
        assertSame(dismissed, dismissed.writeForPickedVisit()) // 닫힌 뒤 늦게 온 누름은 무시
    }

    @Test
    fun writingDoesNothingWithoutAWritableVisitOrWhileAnotherSheetIsOpen() {
        val none = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(others)))
        assertSame(none, none.startWrite())
        // 시트나 창이 떠 있는 동안에는 겹쳐 열지 않음 (두 번 눌림)
        val picking = loaded.startWrite()
        assertSame(picking, picking.startWrite())
        assertSame(picking, picking.startEdit(mine))
        val editing = loaded.startEdit(mine)
        assertSame(editing, editing.startWrite())
        assertSame(editing, editing.startDelete(mine))
        assertSame(editing, editing.startReport(others))
    }

    // ---------------- 쓰기, 고치기 ----------------

    @Test
    fun onlyMyReviewOpensTheEditorFilledWithItsValues() {
        val editing = loaded.startEdit(mine)
        assertEquals(EditorTarget.Edit(52, mine.visitedAt), editing.editor!!.target)
        assertEquals(ReviewDraft("아침에 가면 한적해요", listOf("QUIET")), editing.editor!!.draft)
        assertSame(loaded, loaded.startEdit(others)) // 남의 한줄평은 못 고침
    }

    @Test
    fun theEditorKeepsWhatIsTypedAndPickedUpToTheServerLimit() {
        val typed = loaded.startWrite().writeForPickedVisit().editContent("좋아요").toggleTag("COZY").toggleTag("QUIET").toggleTag("MORNING")
        assertEquals(ReviewDraft("좋아요", listOf("COZY", "QUIET", "MORNING")), typed.editor!!.draft)
        val fourth = typed.toggleTag("PHOTO_SPOT")
        assertEquals(3, fourth.editor!!.draft.tags.size)
        assertEquals("키워드는 3개까지 고를 수 있어요", fourth.editor!!.tagNotice)
        // 한도는 GET review-tags의 값: 2개로 준 서버에서는 셋째부터 막힘
        val strict = loaded.copy(tagList = reviewTagList(maxTags = 2)).startWrite().writeForPickedVisit().toggleTag("COZY").toggleTag("QUIET").toggleTag("MORNING")
        assertEquals(listOf("COZY", "QUIET"), strict.editor!!.draft.tags)
        assertEquals("키워드는 2개까지 고를 수 있어요", strict.editor!!.tagNotice)
        // 키워드 목록을 못 받았으면 칩이 없으니 고를 수도 없음. 시트가 닫혀 있을 때의 입력도 무시
        val noList = loaded.copy(tagList = null).startEdit(mine)
        assertSame(noList, noList.toggleTag("COZY"))
        assertNull(loaded.editContent("늦게 온 입력").editor)
        assertNull(loaded.toggleTag("COZY").editor)
    }

    @Test
    fun submitIsBlockedByTheDraftCheckAndSentOnlyOnce() {
        val open = loaded.startWrite().writeForPickedVisit()
        // 둘 다 비었으면 보내지 않고 시트에 이유를 적음
        val blocked = open.beginSubmit()
        assertNull(blocked.send)
        assertEquals("키워드나 한 줄 중 하나는 남겨 주세요", blocked.state.editor!!.error)
        assertFalse(blocked.state.editor!!.sending)

        val sent = blocked.state.editContent("  좋아요 ").toggleTag("COZY").beginSubmit()
        assertEquals(ReviewSubmission(EditorTarget.Write(41, latestVisit.visitedAt), PlaceReviewRequest("좋아요", listOf("COZY"))), sent.send)
        assertTrue(sent.state.editor!!.sending)
        assertNull(sent.state.editor!!.error)
        // 보내는 동안: 또 눌러도 다시 보내지 않고, 시트도 닫히지 않음
        assertNull(sent.state.beginSubmit().send)
        assertSame(sent.state, sent.state.closeEditor())
        // 시트가 없으면 보낼 것도 없음
        assertNull(loaded.beginSubmit().send)
        assertSame(loaded, loaded.beginSubmit().state)
    }

    @Test
    fun editingSendsTheWholeCurrentValueToTheReview() {
        val sent = loaded.startEdit(mine).editContent("아침에 가면 정말 한적해요").beginSubmit()
        // 손대지 않은 키워드까지 담아서 그 한줄평으로 보냄 (통째로 바꾸는 API)
        assertEquals(
            ReviewSubmission(EditorTarget.Edit(52, mine.visitedAt), PlaceReviewRequest("아침에 가면 정말 한적해요", listOf("QUIET"))),
            sent.send,
        )
    }

    @Test
    fun aSuccessfulWriteClosesTheSheetAndReloadsInsteadOfInsertingTheResponse() {
        val sending = loaded.startWrite().writeForPickedVisit().editContent("좋아요").beginSubmit().state
        val done = sending.afterSubmitSuccess()
        assertTrue(done.reload) // 응답에는 닉네임·isMine이 없어서 첫 쪽부터 다시 받음
        assertNull(done.state.editor)
        assertEquals("한줄평을 남겼어요", done.state.notice)
        assertEquals(listOf(57L, 52L, 40L), done.state.list.items.map { it.reviewId }) // 목록에는 끼우지 않음

        val edited = loaded.startEdit(mine).editContent("고친 한 줄").beginSubmit().state.afterSubmitSuccess()
        assertTrue(edited.reload)
        assertNull(edited.state.editor)
        assertEquals("한줄평을 고쳤어요", edited.state.notice)
    }

    @Test
    fun aRejectedLineKeepsTheSheetOpenWithTheReason() {
        val sending = loaded.startWrite().writeForPickedVisit().editContent("나쁜 말").beginSubmit().state
        val forbidden = sending.afterSubmitFailure(apiFailure(ReviewCodes.FORBIDDEN_WORD, "한줄평에 사용할 수 없는 단어가 들어 있습니다."))
        assertFalse(forbidden.reload)
        assertEquals("쓸 수 없는 단어가 들어 있어요", forbidden.state.editor!!.error)
        assertFalse(forbidden.state.editor!!.sending) // 고쳐서 다시 보낼 수 있음
        assertEquals("나쁜 말", forbidden.state.editor!!.draft.content) // 쓰던 값은 그대로
        assertNull(forbidden.state.notice)

        val invalid = sending.afterSubmitFailure(
            apiFailure(ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.", """{"errors":[{"field":"tags","reason":"알 수 없는 키워드가 있습니다."}]}"""),
        )
        assertFalse(invalid.reload)
        assertEquals("알 수 없는 키워드가 있습니다.", invalid.state.editor!!.error)

        val offline = sending.afterSubmitFailure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertFalse(offline.reload)
        assertEquals("인터넷 연결을 확인해 주세요.", offline.state.editor!!.error)
        assertFalse(offline.state.editor!!.sending)
        // 고친 뒤 다시 보냄
        assertNotNull(offline.state.editContent("좋은 말").beginSubmit().send)
    }

    @Test
    fun anAlreadyWrittenVisitClosesTheSheetAndReloadsTheList() {
        val sending = loaded.startWrite().writeForPickedVisit().editContent("좋아요").beginSubmit().state
        val stale = sending.afterSubmitFailure(apiFailure(ReviewCodes.ALREADY_WRITTEN, "이 방문에는 이미 한줄평을 남겼습니다."))
        assertTrue(stale.reload)
        assertNull(stale.state.editor)
        assertEquals("이 방문에는 이미 한줄평을 남겼어요", stale.state.notice)
        // 없는 방문, 남의 방문도 목록이 어긋난 것
        assertTrue(sending.afterSubmitFailure(apiFailure(ReviewCodes.COMPLETION_NOT_FOUND)).reload)
        assertTrue(sending.afterSubmitFailure(apiFailure(ReviewCodes.NOT_MY_COMPLETION)).reload)
    }

    @Test
    fun editingADeletedReviewClosesTheSheetAndReloadsTheList() {
        val sending = loaded.startEdit(mine).editContent("고친 한 줄").beginSubmit().state
        val gone = sending.afterSubmitFailure(apiFailure(ReviewCodes.NOT_FOUND, "존재하지 않는 한줄평입니다."))
        assertTrue(gone.reload)
        assertNull(gone.state.editor)
        assertEquals("이미 지워졌거나 볼 수 없는 한줄평이에요", gone.state.notice) // 서버 문구(합니다체)가 아니라 앱 문구
        val notMine = sending.afterSubmitFailure(apiFailure(ReviewCodes.NOT_MINE, "내 한줄평만 고치거나 지울 수 있습니다."))
        assertTrue(notMine.reload)
        assertNull(notMine.state.editor)
        assertEquals("내 한줄평만 고치거나 지울 수 있어요", notMine.state.notice)
    }

    // ---------------- 지우기 ----------------

    @Test
    fun deletingAsksFirstAndIsSentOnlyOnce() {
        assertSame(loaded, loaded.startDelete(others)) // 남의 한줄평은 못 지움
        val asking = loaded.startDelete(mine)
        assertEquals(ReviewDeleteState(52), asking.delete)
        // [취소]
        assertNull(asking.closeDelete().delete)

        val sent = asking.beginDelete()
        assertEquals(52L, sent.send)
        assertTrue(sent.state.delete!!.sending)
        // 보내는 동안: 또 눌러도 다시 보내지 않고 창도 닫히지 않음
        assertNull(sent.state.beginDelete().send)
        assertSame(sent.state, sent.state.closeDelete())
        assertNull(loaded.beginDelete().send) // 창이 없음
    }

    @Test
    fun aDeletedReviewReloadsTheListSoTheVisitBecomesWritableAgain() {
        val done = loaded.startDelete(mine).beginDelete().state.afterDeleteSuccess()
        assertTrue(done.reload)
        assertNull(done.state.delete)
        assertEquals("한줄평을 지웠어요. 지운 방문에는 다시 쓸 수 있어요", done.state.notice)
    }

    @Test
    fun deleteFailuresEitherReloadOrKeepTheDialog() {
        val sending = loaded.startDelete(mine).beginDelete().state
        // 이미 지워졌거나 내 것이 아님: 창을 닫고 알린 뒤 목록을 다시 받음
        val gone = sending.afterDeleteFailure(apiFailure(ReviewCodes.NOT_FOUND, "존재하지 않는 한줄평입니다."))
        assertTrue(gone.reload)
        assertNull(gone.state.delete)
        assertEquals("이미 지워졌거나 볼 수 없는 한줄평이에요", gone.state.notice)
        assertTrue(sending.afterDeleteFailure(apiFailure(ReviewCodes.NOT_MINE)).reload)
        // 인터넷 끊김: 창을 둔 채 이유를 적고 다시 누를 수 있음
        val offline = sending.afterDeleteFailure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertFalse(offline.reload)
        assertEquals(ReviewDeleteState(52, sending = false, error = "인터넷 연결을 확인해 주세요."), offline.state.delete)
        assertEquals(52L, offline.state.beginDelete().send)
    }

    // ---------------- 신고 ----------------

    @Test
    fun reportingNeedsAReasonAndIsSentOnlyOnce() {
        assertSame(loaded, loaded.startReport(mine)) // 내 한줄평은 신고하지 않음
        val asking = loaded.startReport(others)
        assertEquals(ReviewReportState(57), asking.report)
        assertNull(asking.beginReport().send) // 사유를 아직 안 고름
        assertNull(asking.closeReport().report)

        val sent = asking.pickReportReason(ReviewReportReason.SPAM).pickReportReason(ReviewReportReason.MISLEADING).beginReport()
        assertEquals(ReportSubmission(57, ReviewReportReason.MISLEADING), sent.send)
        assertTrue(sent.state.report!!.sending)
        // 보내는 동안: 또 눌러도 다시 보내지 않고, 사유도 창도 그대로
        assertNull(sent.state.beginReport().send)
        assertSame(sent.state, sent.state.pickReportReason(ReviewReportReason.OTHER))
        assertSame(sent.state, sent.state.closeReport())
        assertSame(loaded, loaded.pickReportReason(ReviewReportReason.SPAM)) // 창이 없음
    }

    @Test
    fun aSentReportShowsTheNoticeAndKeepsTheList() {
        val done = loaded.startReport(others).pickReportReason(ReviewReportReason.ABUSE).beginReport().state.afterReportSuccess()
        assertNull(done.report)
        assertEquals("신고했어요", done.notice)
        assertEquals(loaded.list, done.list) // 보던 목록 그대로
    }

    @Test
    fun reportFailuresCloseOrKeepTheDialogByTheirCode() {
        val sending = loaded.startReport(others).pickReportReason(ReviewReportReason.SPAM).beginReport().state
        // 이미 신고함: 다시 해도 같으니 닫고 알리기만
        val twice = sending.afterReportFailure(apiFailure(ReviewCodes.ALREADY_REPORTED, "이미 신고한 한줄평입니다."))
        assertFalse(twice.reload)
        assertNull(twice.state.report)
        assertEquals("이미 신고한 한줄평이에요", twice.state.notice)
        // 지워졌거나 이미 숨겨짐: 닫고 알린 뒤 목록을 다시 받음
        val hidden = sending.afterReportFailure(apiFailure(ReviewCodes.REPORT_TARGET_GONE, "존재하지 않거나 숨겨진 한줄평입니다."))
        assertTrue(hidden.reload)
        assertNull(hidden.state.report)
        assertEquals("이미 지워졌거나 볼 수 없는 한줄평이에요", hidden.state.notice)
        // 내 한줄평: 닫고 알리기만
        val self = sending.afterReportFailure(apiFailure(ReviewCodes.SELF_REPORT, "내 한줄평은 신고할 수 없습니다."))
        assertFalse(self.reload)
        assertNull(self.state.report)
        // 인터넷 끊김: 창을 둔 채 이유를 적고 다시 누를 수 있음
        val offline = sending.afterReportFailure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertFalse(offline.reload)
        assertEquals(ReviewReportState(57, ReviewReportReason.SPAM, sending = false, error = "인터넷 연결을 확인해 주세요."), offline.state.report)
        assertNotNull(offline.state.beginReport().send)
    }
}
