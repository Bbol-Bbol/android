package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewWriter
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.review.ShareProfileRow
import com.bbolbbol.app.ui.review.myOnboarding
import com.bbolbbol.app.ui.review.needsDiscardConfirm
import com.bbolbbol.app.ui.review.reviewCategoryNames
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
 * 지도 위 쓰기 시트의 "내 정보도 함께 보이기" (QuestReview.kt):
 * 체크 줄을 보일지를 띠 응답으로 정하는 것, 미리보기 재료를 장소 시트를 닫아도 남기는 것, 체크가 요청에 실리는 것
 */
class QuestReviewShareTest {
    private val place = 7L
    private val names = reviewCategoryNames

    /** 이 시트에서 방금 성공한 도착 인증 (completionId 31) */
    private val checkIn = CompletionResponse(completionId = 31, placeId = place, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
    private val visit = WritableVisit(completionId = 31, visitedAt = "2026-12-09T14:20:00")

    /** 쓴 사람 정보 공개를 아는 서버의 띠 응답 (similarItems 칸이 있음) */
    private val newServerPage = reviewPage(writableVisits = listOf(visit), similarItems = emptyList())

    /** 그 칸이 없는 옛 서버의 띠 응답 */
    private val oldServerPage = reviewPage(writableVisits = listOf(visit))

    private fun loaded(page: PlaceReviewPage) = QuestReviewUi().loadingFor(place).withPage(place, page)

    // ---------------- 체크 줄을 보일지 ----------------

    @Test
    fun theStripResponseTellsWhetherTheServerKnowsProfileSharing() {
        // 띠를 받기 전에는 모름 → 숨김
        assertFalse(QuestReviewUi().loadingFor(place).shareSupported)
        assertFalse(loaded(oldServerPage).shareSupported)
        // 비슷한 사람이 없어 빈 목록이어도 칸이 있으면 아는 서버
        assertTrue(loaded(newServerPage).shareSupported)
        val similar = reviewItem(57, writer = ReviewWriter("THIRTIES", null, listOf("CAFE")), matched = listOf("CAFE"))
        assertTrue(loaded(reviewPage(items = listOf(similar), similarItems = listOf(similar))).shareSupported)
        // 다른 장소의 늦은 응답은 버림
        val other = QuestReviewUi().loadingFor(place)
        assertSame(other, other.withPage(99, newServerPage))
    }

    @Test
    fun theMapSheetShowsTheCheckRowOnlyOnANewServerWithSomethingToShare() {
        // 옛 서버: 내 정보가 있어도 숨김
        assertEquals(ShareProfileRow.Hidden, loaded(oldServerPage).withShareInfo(myOnboarding(), names).shareRow)
        // 새 서버: 내 온보딩을 받기 전에는 체크만, 받으면 미리보기까지
        assertEquals(ShareProfileRow.Shown(preview = null), loaded(newServerPage).shareRow)
        assertEquals(ShareProfileRow.Shown("20대 · 남성 · 카페·유적지"), loaded(newServerPage).withShareInfo(myOnboarding(), names).shareRow)
        // 공개할 내 정보가 없으면 숨김
        assertEquals(ShareProfileRow.Hidden, loaded(newServerPage).withShareInfo(myOnboarding(null, null, emptyList()), names).shareRow)
    }

    @Test
    fun aFailedRefetchKeepsThePreviewAndANewProfileReplacesIt() {
        val known = loaded(newServerPage).withShareInfo(myOnboarding(), names)
        // 시트를 열 때 다시 받다가 실패(둘 다 null): 보이던 미리보기를 그대로 둠
        assertEquals(known, known.withShareInfo(null, null))
        // 그 사이 개인정보 관리에서 관심사를 고쳤으면 새 값으로. 카테고리 이름은 다시 받지 않음(null)
        val changed = known.withShareInfo(myOnboarding(interests = listOf("PARK")), null)
        assertEquals(ShareProfileRow.Shown("20대 · 남성 · 공원"), changed.shareRow)
    }

    // ---------------- 장소 시트를 닫음 ----------------

    @Test
    fun closingThePlaceSheetKeepsThePreviewMaterialLikeTheKeywordList() {
        val tags = reviewTagList()
        val open = loaded(newServerPage).copy(tagList = tags).withShareInfo(myOnboarding(), names).startWrite(checkIn).editShareProfile(true)
        assertTrue(open.editor!!.draft.shareProfile)

        // 띠·쓰기 시트(켜 둔 체크 포함)는 비우고, 장소와 상관없는 것만 남김
        val cleared = open.cleared()
        assertEquals(QuestReviewUi(tagList = tags, shareSupported = true, categoryNames = names, myProfile = myOnboarding()), cleared)
        assertNull(cleared.editor)
        assertEquals(cleared, MapUiState(review = open).withoutSheet().review)

        // 다른 장소를 열면 그 장소의 띠가 오기 전에도 체크 줄을 그릴 수 있음. 새로 여는 시트의 체크는 꺼져 있음
        val next = open.loadingFor(8)
        assertEquals(ShareProfileRow.Shown("20대 · 남성 · 카페·유적지"), next.shareRow)
        val nextCheckIn = checkIn.copy(completionId = 44, placeId = 8)
        assertFalse(next.startWrite(nextCheckIn).editor!!.draft.shareProfile)
        // 그 장소의 띠가 옛 서버 모양으로 오면 다시 숨김 (가장 최근 응답을 따름)
        assertEquals(ShareProfileRow.Hidden, next.withPage(8, oldServerPage).shareRow)
    }

    // ---------------- 체크와 요청 ----------------

    @Test
    fun checkingTheBoxOnTheMapSheetAsksBeforeClosingAndIsSent() {
        val writing = loaded(newServerPage).copy(tagList = reviewTagList()).startWrite(checkIn)
        // 새로 쓰는 시트는 늘 꺼진 채로 열림
        assertFalse(writing.editor!!.draft.shareProfile)
        assertFalse(writing.editor!!.needsDiscardConfirm)

        // 체크만 켜도 닫을 때 물음
        val checked = writing.editShareProfile(true)
        assertTrue(checked.editor!!.draft.shareProfile)
        assertTrue(checked.editor!!.needsDiscardConfirm)
        assertFalse(checked.editShareProfile(false).editor!!.needsDiscardConfirm)

        // 체크한 채 보내면 요청에 실림, 체크하지 않으면 이 칸이 생기기 전과 같은 요청
        assertEquals(
            WriteSend(31, PlaceReviewRequest("좋아요", emptyList(), shareProfile = true)),
            checked.editContent("좋아요").beginSubmit().send,
        )
        assertEquals(WriteSend(31, PlaceReviewRequest("좋아요", emptyList())), writing.editContent("좋아요").beginSubmit().send)
    }

    @Test
    fun theCheckDoesNothingWithoutAnOpenSheetOrWhileSending() {
        val idle = loaded(newServerPage)
        assertEquals(idle, idle.editShareProfile(true))
        // 보내는 중에는 바뀌지 않음
        val sending = idle.copy(tagList = reviewTagList()).startWrite(checkIn).editContent("좋아요").beginSubmit().state
        assertTrue(sending.editor!!.sending)
        assertEquals(sending, sending.editShareProfile(true))
    }
}
