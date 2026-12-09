package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.ReviewWriter
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.map.QuestReviewUi
import com.bbolbbol.app.ui.map.closeEditor
import com.bbolbbol.app.ui.map.editShareProfile
import com.bbolbbol.app.ui.map.loadingFor
import com.bbolbbol.app.ui.map.startWrite
import com.bbolbbol.app.ui.map.withPage
import com.bbolbbol.app.ui.map.withShareInfo
import com.bbolbbol.app.ui.map.beginSubmit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 18-3단계 쓴 사람 정보 공개의 경계 (ReviewShareProfileTest가 다루지 않는 것):
 * 겹친 관심사 중 이름을 모르는 것이 앞에 있을 때, 새 쓰기 시트가 지난 체크를 기억하지 않는 것,
 * 다음 쪽을 받은 뒤의 목록 key, 서버가 similarItems를 null로 적어 보낸 본문
 */
class ReviewShareProfileEdgeTest {
    private val names = reviewCategoryNames
    private val visit = WritableVisit(41, "2026-12-07T14:10:00")

    @Test
    fun aSharedInterestWithAnUnknownNameGivesWayToTheNextSharedOne() {
        // 겹친 관심사 [모르는 코드, 카페]: 쓴 사람의 첫 관심사(공원)가 아니라 이름을 아는 겹친 관심사(카페)를 보라색으로
        val writer = ReviewWriter("TWENTIES", "MALE", listOf("NEW_CODE", "PARK", "CAFE"))
        val line = writerLine(writer, matched = listOf("NEW_CODE", "CAFE"), categoryNames = names)
        assertEquals(listOf(InfoPiece("20대"), InfoPiece("남성"), InfoPiece("카페", accent = true)), line)
    }

    @Test
    fun aNewSheetOnTheReviewScreenStartsUncheckedAgainAfterClosingAChecked() {
        val loaded = PlaceReviewUiState(tagList = reviewTagList())
            .withFirstPage(reviewPage(writableVisits = listOf(visit), similarItems = emptyList()))
        val checked = loaded.startWrite().editShareProfile(true)
        assertTrue(checked.editor!!.draft.shareProfile)
        // 체크한 채 닫고 다시 열면 꺼진 채로 (마지막 선택을 기억하지 않음)
        val reopened = checked.closeEditor().startWrite()
        assertFalse(reopened.editor!!.draft.shareProfile)
        assertFalse(reopened.editor!!.needsDiscardConfirm)
    }

    @Test
    fun aNewSheetOnTheMapStartsUncheckedAgainAfterClosingAChecked() {
        val place = 7L
        val checkIn = CompletionResponse(completionId = 31, placeId = place, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        val page = reviewPage(writableVisits = listOf(WritableVisit(31, "2026-12-09T14:20:00")), similarItems = emptyList())
        val loaded = QuestReviewUi().loadingFor(place).withPage(place, page).copy(tagList = reviewTagList())
        val checked = loaded.startWrite(checkIn).editShareProfile(true)
        assertTrue(checked.editor!!.draft.shareProfile)
        val reopened = checked.closeEditor().startWrite(checkIn)
        assertFalse(reopened.editor!!.draft.shareProfile)
        assertFalse(reopened.editor!!.needsDiscardConfirm)
    }

    @Test
    fun keysStayUniqueAfterTheNextPageBringsAReviewFromTheSimilarSection() {
        val cafeFan = reviewItem(57, writer = ReviewWriter("THIRTIES", null, listOf("CAFE")), matched = listOf("CAFE"))
        val parkFan = reviewItem(40, writer = ReviewWriter("TWENTIES", "FEMALE", listOf("PARK")), matched = listOf("PARK"))
        // 첫 쪽에는 위 칸의 한줄평이 아래 목록에 없고, 다음 쪽에서 둘 다 아래 목록에 들어옴 (같은 한줄평이 또 오기도 함)
        val first = PlaceReviewUiState().withFirstPage(
            reviewPage(items = listOf(reviewItem(70), reviewItem(65)), nextCursor = 65, hasNext = true, similarItems = listOf(cafeFan, parkFan)),
        )
        val more = first.withMorePage(reviewPage(items = listOf(reviewItem(65), cafeFan, parkFan), similarItems = emptyList()))
        assertEquals(listOf(57L, 40L), more.similarItems.map { it.reviewId })
        assertEquals(listOf(70L, 65L, 57L, 40L), more.list.items.map { it.reviewId })
        val keys = listOf<Any>(SIMILAR_TITLE_KEY) +
            more.similarItems.map { similarRowKey(it.reviewId) } +
            more.list.items.map { reviewRowKey(it.reviewId) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun anExplicitNullSimilarListIsReadAsAnOlderServer() {
        val json = """{"canWrite":false,"writableVisits":[],"totalCount":0,"tagCounts":[],"items":[],"hasNext":false,"similarItems":null}"""
        val page = Network.json.decodeFromString(PlaceReviewPage.serializer(), json)
        assertNull(page.similarItems)
        val ui = PlaceReviewUiState().withShareInfo(myOnboarding(), names).withFirstPage(page)
        assertFalse(ui.shareSupported)
        assertEquals(ShareProfileRow.Hidden, ui.shareRow)
        assertFalse(ui.showSimilar)
    }

    // ---- 리뷰 반영: 새로 쓰기에서 체크 줄이 숨겨지면 체크를 끔 (받는 중에 켰다가 공개할 정보가 없다고 밝혀진 경우)

    private val nothingToShare = myOnboarding(ageGroup = "UNDISCLOSED", gender = "UNDISCLOSED", interests = emptyList())

    @Test
    fun aCheckMadeWhileLoadingIsDroppedWhenThereTurnsOutToBeNothingToShare() {
        val loaded = PlaceReviewUiState(tagList = reviewTagList())
            .withFirstPage(reviewPage(writableVisits = listOf(visit), similarItems = emptyList()))
        val checked = loaded.startWrite().editShareProfile(true).editContent("좋아요")
        assertEquals(ShareProfileRow.Shown(preview = null), checked.shareRow) // 아직 내 정보를 모름: 체크만 보임
        val arrived = checked.withShareInfo(nothingToShare, names)
        assertEquals(ShareProfileRow.Hidden, arrived.shareRow)
        assertFalse(arrived.editor!!.draft.shareProfile)
        assertFalse(arrived.beginSubmit().send!!.request.shareProfile)
        // 글이 없었다면 닫을 때 묻지도 않음
        assertFalse(checked.editContent("").withShareInfo(nothingToShare, names).editor!!.needsDiscardConfirm)
    }

    @Test
    fun anEditKeepsItsSharedChoiceEvenWhenTheRowIsHidden() {
        // 고치기는 통째로 바꾸는 API라 지금 값을 그대로 보냄 (줄이 숨겨져도 공개를 끄지 않음)
        val mine = reviewItem(55, isMine = true, writer = ReviewWriter(null, null, emptyList())).copy(shareProfile = true, content = "또 올게요")
        val editing = PlaceReviewUiState(tagList = reviewTagList())
            .withFirstPage(reviewPage(items = listOf(mine), similarItems = emptyList()))
            .startEdit(mine)
            .withShareInfo(nothingToShare, names)
        assertEquals(ShareProfileRow.Hidden, editing.shareRow)
        assertTrue(editing.editor!!.draft.shareProfile)
        assertTrue(editing.beginSubmit().send!!.request.shareProfile)
    }

    @Test
    fun theMapSheetDropsACheckMadeWhileLoadingWhenThereIsNothingToShare() {
        val place = 7L
        val checkIn = CompletionResponse(completionId = 31, placeId = place, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        val page = reviewPage(writableVisits = listOf(WritableVisit(31, "2026-12-09T14:20:00")), similarItems = emptyList())
        val checked = QuestReviewUi().loadingFor(place).withPage(place, page).copy(tagList = reviewTagList())
            .startWrite(checkIn).editShareProfile(true)
        val arrived = checked.withShareInfo(nothingToShare, names)
        assertFalse(arrived.editor!!.draft.shareProfile)
        assertFalse(arrived.editor!!.needsDiscardConfirm)
    }
}
