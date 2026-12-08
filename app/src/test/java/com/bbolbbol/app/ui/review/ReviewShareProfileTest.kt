package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewWriter
import com.bbolbbol.app.data.WritableVisit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 한줄평 쓴 사람 정보 공개와 "나와 취향이 비슷한 사람" 칸의 규칙 (ReviewLogic.kt, PlaceReviewState.kt).
 *   목록 한 줄의 "20대 · 남성 · 카페", 쓰기 시트의 "내 정보도 함께 보이기" 줄(보일지, 미리보기 글, 닫기 확인, 요청),
 *   비슷한 사람 칸(보일지, 3개까지, 다음 쪽을 받아도 그대로)과 목록 줄의 key
 */
class ReviewShareProfileTest {
    private val limits = reviewTagList()
    private val names = reviewCategoryNames
    private val visit = WritableVisit(41, "2026-12-07T14:10:00")

    private fun encode(request: PlaceReviewRequest) = Network.json.encodeToString(PlaceReviewRequest.serializer(), request)

    // ---------------- 목록 한 줄의 쓴 사람 정보 ----------------

    /** 화면이 그리는 대로 가운뎃점으로 이은 글 */
    private fun List<InfoPiece>.joined() = joinToString(REVIEW_INFO_SEPARATOR) { it.text }

    /** 보라색으로 그리는 조각 (나와 겹치는 관심사) */
    private fun List<InfoPiece>.accented() = filter { it.accent }.map { it.text }

    @Test
    fun theWriterLineShowsAgeGenderAndTheWritersFirstInterest() {
        val line = writerLine(ReviewWriter("TWENTIES", "MALE", listOf("CAFE", "HISTORIC")), matched = emptyList(), categoryNames = names)
        assertEquals("20대 · 남성 · 카페", line.joined())
        assertEquals(listOf(InfoPiece("20대"), InfoPiece("남성"), InfoPiece("카페")), line)
        // 나와 겹치는 관심사가 아니면 보라색으로 그리지 않음
        assertEquals(emptyList<String>(), line.accented())
    }

    @Test
    fun aSharedInterestIsShownInsteadOfTheWritersFirstInterest() {
        val writer = ReviewWriter("THIRTIES", "FEMALE", listOf("PARK", "CAFE", "SHOPPING"))
        // 겹치는 것이 둘이면 그중 첫째 (쓴 사람이 고른 순서로 옴). 그 글자만 보라색
        val line = writerLine(writer, matched = listOf("CAFE", "SHOPPING"), categoryNames = names)
        assertEquals("30대 · 여성 · 카페", line.joined())
        assertEquals(listOf("카페"), line.accented())
        // 관심사는 하나만 보임
        assertEquals("30대 · 여성 · 쇼핑센터", writerLine(writer, matched = listOf("SHOPPING"), categoryNames = names).joined())
    }

    @Test
    fun undisclosedAgeOrGenderIsLeftOutOfTheWriterLine() {
        // 성별을 비공개로 고른 사람: 서버가 gender만 null로 줌
        assertEquals("30대 · 카페", writerLine(ReviewWriter("THIRTIES", null, listOf("PARK", "CAFE")), listOf("CAFE"), names).joined())
        assertEquals("여성 · 공원", writerLine(ReviewWriter(null, "FEMALE", listOf("PARK")), emptyList(), names).joined())
        // 비공개 값(UNDISCLOSED)이 그대로 와도 글자로 보이지 않음
        assertEquals("카페", writerLine(ReviewWriter("UNDISCLOSED", "UNDISCLOSED", listOf("CAFE")), emptyList(), names).joined())
        // 관심사를 안 고른 사람은 연령대·성별만
        assertEquals("50대 이상 · 남성", writerLine(ReviewWriter("FIFTIES_PLUS", "MALE"), emptyList(), names).joined())
    }

    @Test
    fun anInterestWithoutAKnownNameIsSkippedInsteadOfShowingItsCode() {
        val writer = ReviewWriter("TWENTIES", "MALE", listOf("NEW_CODE", "CAFE"))
        // 첫 관심사의 이름을 모르면 이름을 아는 다음 관심사
        assertEquals("20대 · 남성 · 카페", writerLine(writer, emptyList(), names).joined())
        // 겹친 관심사의 이름을 모르면 쓴 사람의 (이름을 아는) 첫 관심사를 보라색 없이
        val unknownMatch = writerLine(writer, listOf("NEW_CODE"), names)
        assertEquals("20대 · 남성 · 카페", unknownMatch.joined())
        assertEquals(emptyList<String>(), unknownMatch.accented())
        // 카테고리 이름을 못 받았으면 관심사 없이 연령대·성별만 ("CAFE"를 그대로 보이지 않음)
        val noNames = writerLine(writer, listOf("CAFE"), emptyMap())
        assertEquals("20대 · 남성", noNames.joined())
        assertEquals(emptyList<String>(), noNames.accented())
    }

    @Test
    fun aReviewWithoutSharedInfoHasNoWriterLine() {
        // 공개하지 않은 한줄평 (writer 없음): 겹치는 관심사가 따라와도 아무것도 안 그림
        assertEquals(emptyList<InfoPiece>(), writerLine(null, emptyList(), names))
        assertEquals(emptyList<InfoPiece>(), writerLine(null, listOf("CAFE"), names))
        // writer는 있는데 보여 줄 것이 하나도 없음
        assertEquals(emptyList<InfoPiece>(), writerLine(ReviewWriter(), emptyList(), names))
        assertEquals(emptyList<InfoPiece>(), writerLine(ReviewWriter(null, null, listOf("CAFE")), emptyList(), emptyMap()))
    }

    @Test
    fun theInfoLineUnderTheNicknameEndsWithTheVisitDay() {
        val today = LocalDate.of(2026, 12, 9)
        // 정보를 공개한 한줄평: 쓴 사람 정보 뒤에 방문 날짜. 나와 겹치는 관심사만 보라색
        val shared = reviewItem(
            61,
            visitedAt = "2026-12-09T10:00:00",
            writer = ReviewWriter("THIRTIES", null, listOf("PARK", "CAFE", "SHOPPING")),
            matched = listOf("CAFE"),
        )
        val line = reviewInfoLine(shared, names, today)
        assertEquals("30대 · 카페 · 12월 9일 방문", line.joined())
        assertEquals(listOf("카페"), line.accented())
        // 공개하지 않은 한줄평: 지금처럼 방문 날짜만
        assertEquals("12월 6일 방문", reviewInfoLine(reviewItem(57, visitedAt = "2026-12-06T17:20:00"), names, today).joined())
        // 공개한 내 한줄평: 남에게 보이는 대로. 겹친 관심사가 없으니 보라색 없음
        val mine = reviewItem(55, isMine = true, visitedAt = "2025-12-31T09:00:00", writer = ReviewWriter("TWENTIES", "MALE", listOf("CAFE", "HISTORIC")))
        assertEquals("20대 · 남성 · 카페 · 2025년 12월 31일 방문", reviewInfoLine(mine, names, today).joined())
        assertEquals(emptyList<String>(), reviewInfoLine(mine, names, today).accented())
        // 방문 시각을 읽을 수 없으면 날짜 조각만 빠지고 가운뎃점이 남지 않음
        assertEquals("30대 · 카페", reviewInfoLine(shared.copy(visitedAt = ""), names, today).joined())
        assertEquals(emptyList<InfoPiece>(), reviewInfoLine(reviewItem(57, visitedAt = "어제"), names, today))
    }

    // ---------------- 쓰기 시트의 미리보기 글 ----------------

    @Test
    fun thePreviewListsEveryInterestThatWillBeShared() {
        // 남의 화면에는 관심사가 하나만 보이지만, 동의를 받는 글에는 공개되는 관심사를 모두 적음
        assertEquals("20대 · 남성 · 카페·유적지", sharePreviewText(myOnboarding(), names))
        assertEquals(
            "30대 · 여성 · 공원·카페·쇼핑센터",
            sharePreviewText(myOnboarding("THIRTIES", "FEMALE", listOf("PARK", "CAFE", "SHOPPING")), names),
        )
        assertEquals("20대 · 남성", sharePreviewText(myOnboarding(interests = emptyList()), names))
    }

    @Test
    fun thePreviewLeavesOutWhatIChoseNotToDisclose() {
        // 비공개로 고른 값은 체크해도 공개되지 않으므로 미리보기에도 없음
        assertEquals("30대 · 공원·카페", sharePreviewText(myOnboarding("THIRTIES", "UNDISCLOSED", listOf("PARK", "CAFE")), names))
        assertEquals("남성 · 카페", sharePreviewText(myOnboarding("UNDISCLOSED", "MALE", listOf("CAFE")), names))
        assertEquals("카페", sharePreviewText(myOnboarding(null, null, listOf("CAFE")), names))
    }

    @Test
    fun thePreviewCountsInterestsWhoseNamesAreUnknownInsteadOfDroppingThem() {
        // 카테고리 이름을 못 받음: 빼 버리면 실제 공개 범위보다 적게 적히므로 개수로 적음
        assertEquals("20대 · 남성 · 관심사 2개", sharePreviewText(myOnboarding(), emptyMap()))
        assertEquals("20대 · 남성 · 카페 외 1개", sharePreviewText(myOnboarding(interests = listOf("CAFE", "NEW_CODE")), names))
    }

    @Test
    fun nothingToShareGivesNoPreview() {
        assertNull(sharePreviewText(myOnboarding(null, null, emptyList()), names)) // 온보딩 전
        assertNull(sharePreviewText(myOnboarding("UNDISCLOSED", "UNDISCLOSED", emptyList()), names)) // 모두 비공개
    }

    // ---------------- 체크 줄을 보일지 ----------------

    @Test
    fun theCheckRowIsHiddenOnAServerThatDoesNotKnowProfileSharing() {
        // 옛 서버에서는 체크해도 아무 일이 없으므로, 내 정보가 있어도 줄을 숨김
        assertEquals(ShareProfileRow.Hidden, shareProfileRow(serverSupports = false, mine = myOnboarding(), categoryNames = names))
        assertEquals(ShareProfileRow.Hidden, shareProfileRow(serverSupports = false, mine = null, categoryNames = names))
    }

    @Test
    fun theCheckRowIsHiddenWhenIHaveNothingToShare() {
        assertEquals(ShareProfileRow.Hidden, shareProfileRow(true, myOnboarding(null, null, emptyList()), names))
        assertEquals(ShareProfileRow.Hidden, shareProfileRow(true, myOnboarding("UNDISCLOSED", "UNDISCLOSED", emptyList()), names))
    }

    @Test
    fun theCheckRowShowsThePreviewOrOnlyTheCheckWhileMyProfileIsUnknown() {
        assertEquals(ShareProfileRow.Shown("20대 · 남성 · 카페·유적지"), shareProfileRow(true, myOnboarding(), names))
        // 내 온보딩을 아직 못 받았거나 받지 못함: 미리보기 없이 체크만
        assertEquals(ShareProfileRow.Shown(preview = null), shareProfileRow(true, null, names))
        assertEquals(ShareProfileRow.Shown(preview = null), shareProfileRow(true, null, emptyMap()))
        assertEquals("내 정보도 함께 보이기", SHARE_PROFILE_LABEL)
    }

    // ---------------- 초안, 닫기 확인, 요청 ----------------

    @Test
    fun aNewReviewStartsUncheckedAndTheCheckAloneAsksBeforeClosing() {
        val opened = editorForWrite(visit)
        assertFalse(opened.draft.shareProfile)
        assertFalse(opened.needsDiscardConfirm)
        // 글과 키워드 없이 체크만 켜도 고른 것이 있으니 닫을 때 물음
        val checked = opened.withShareProfile(true)
        assertTrue(checked.draft.shareProfile)
        assertTrue(checked.needsDiscardConfirm)
        // 도로 끄면 처음과 같으니 그냥 닫음
        assertFalse(checked.withShareProfile(false).needsDiscardConfirm)
        // 체크만으로는 보낼 수 없음: 키워드나 한 줄이 있어야 함
        val submit = checked.beginSubmit(limits)
        assertNull(submit.send)
        assertEquals(EMPTY_REVIEW_MESSAGE, submit.editor.error)
    }

    @Test
    fun anEditOpensWithTheReviewsChoiceAndAsksOnlyWhenItChanged() {
        val shared = reviewItem(52, isMine = true, content = "아침에 가면 한적해요", writer = ReviewWriter("TWENTIES", "MALE", listOf("CAFE")))
        val opened = editorForEdit(shared)
        // 공개한 한줄평은 체크가 켜진 채로 열림. 열어만 보고 닫으면 묻지 않음
        assertTrue(opened.draft.shareProfile)
        assertEquals(opened.draft, opened.initial)
        assertFalse(opened.needsDiscardConfirm)
        // 끄면 물음, 도로 켜면 묻지 않음
        assertTrue(opened.withShareProfile(false).needsDiscardConfirm)
        assertFalse(opened.withShareProfile(false).withShareProfile(true).needsDiscardConfirm)

        // 공개하지 않은 한줄평은 꺼진 채로 열리고, 켜면 물음
        val unshared = editorForEdit(reviewItem(53, isMine = true))
        assertFalse(unshared.draft.shareProfile)
        assertFalse(unshared.needsDiscardConfirm)
        assertTrue(unshared.withShareProfile(true).needsDiscardConfirm)

        // 공개에 체크했지만 보일 정보가 없는 한줄평(writer 없음)도 체크는 켜진 채로 열림
        assertTrue(editorForEdit(reviewItem(54, isMine = true, shareProfile = true)).draft.shareProfile)
    }

    @Test
    fun theCheckDoesNotChangeWhileSendingAndLeavesTheLastErrorAlone() {
        val sending = editorForWrite(visit).withContent("좋아요").beginSubmit(limits).editor
        assertTrue(sending.sending)
        assertSame(sending, sending.withShareProfile(true))
        // 금칙어로 거절된 뒤 체크를 바꿔도 그 오류는 그대로 (체크로 풀리는 오류가 아님)
        val rejected = sending.copy(sending = false, error = "쓸 수 없는 단어가 들어 있어요")
        val toggled = rejected.withShareProfile(true)
        assertTrue(toggled.draft.shareProfile)
        assertEquals("쓸 수 없는 단어가 들어 있어요", toggled.error)
    }

    @Test
    fun theRequestCarriesShareProfileOnlyWhenChecked() {
        val checked = reviewRequestOf(ReviewDraft("좋아요", listOf("QUIET"), shareProfile = true))
        assertEquals(PlaceReviewRequest("좋아요", listOf("QUIET"), shareProfile = true), checked)
        assertEquals("""{"content":"좋아요","tags":["QUIET"],"shareProfile":true}""", encode(checked))
        // 체크하지 않은 요청은 이 칸이 생기기 전과 본문이 똑같음 (옛 서버에도 그대로 나감)
        val unchecked = reviewRequestOf(ReviewDraft("좋아요", listOf("QUIET")))
        assertEquals(PlaceReviewRequest("좋아요", listOf("QUIET")), unchecked)
        assertEquals("""{"content":"좋아요","tags":["QUIET"]}""", encode(unchecked))
        // 키워드만 고르고 체크한 요청
        assertEquals("""{"tags":["QUIET"],"shareProfile":true}""", encode(reviewRequestOf(ReviewDraft("", listOf("QUIET"), shareProfile = true))))
    }

    @Test
    fun anUntouchedEditKeepsTheReviewSharedAndTurningItOffDropsTheField() {
        val shared = reviewItem(
            52,
            isMine = true,
            content = "아침에 가면 한적해요",
            tags = listOf("QUIET" to "조용해요"),
            writer = ReviewWriter("TWENTIES", "MALE", listOf("CAFE")),
        )
        val opened = editorForEdit(shared)
        // 고치기는 통째로 바꾸는 API: 체크에 손대지 않고 글만 고쳐도 공개가 그대로 담겨야 서버가 끄지 않음
        assertEquals(
            """{"content":"아침에 가면 정말 한적해요","tags":["QUIET"],"shareProfile":true}""",
            encode(opened.withContent("아침에 가면 정말 한적해요").beginSubmit(limits).send!!.request),
        )
        // 체크를 끄고 보내면 칸이 빠짐 → 서버가 공개를 끔
        assertEquals(
            """{"content":"아침에 가면 한적해요","tags":["QUIET"]}""",
            encode(opened.withShareProfile(false).beginSubmit(limits).send!!.request),
        )
    }

    // ---------------- 화면 상태: 체크 줄 ----------------

    @Test
    fun theScreenDecidesTheCheckRowFromTheFirstPageAndMyProfile() {
        val start = PlaceReviewUiState()
        // 첫 쪽을 받기 전에는 서버가 이 기능을 아는지 모르므로 숨김
        assertEquals(ShareProfileRow.Hidden, start.withShareInfo(myOnboarding(), names).shareRow)
        // 옛 서버(similarItems 칸이 없음): 내 정보가 있어도 숨김
        val old = start.withShareInfo(myOnboarding(), names).withFirstPage(reviewPage())
        assertFalse(old.shareSupported)
        assertEquals(ShareProfileRow.Hidden, old.shareRow)
        // 새 서버: 비슷한 사람이 없어 빈 목록이어도 칸이 있으면 보임. 내 온보딩을 받기 전에는 체크만
        val fresh = start.withFirstPage(reviewPage(similarItems = emptyList()))
        assertTrue(fresh.shareSupported)
        assertEquals(ShareProfileRow.Shown(preview = null), fresh.shareRow)
        assertEquals(ShareProfileRow.Shown("20대 · 남성 · 카페·유적지"), fresh.withShareInfo(myOnboarding(), names).shareRow)
        // 공개할 내 정보가 없으면 숨김
        assertEquals(ShareProfileRow.Hidden, fresh.withShareInfo(myOnboarding(null, null, emptyList()), names).shareRow)
    }

    @Test
    fun aFailedRefetchKeepsMyProfileAndANewOneReplacesIt() {
        val known = PlaceReviewUiState().withFirstPage(reviewPage(similarItems = emptyList())).withShareInfo(myOnboarding(), names)
        // 시트를 열 때 다시 받다가 실패(둘 다 null): 보이던 미리보기를 그대로 둠
        assertEquals(known, known.withShareInfo(null, null))
        // 카테고리 이름은 받아 둔 것을 다시 받지 않음(null): 온보딩만 새 값으로
        val changed = known.withShareInfo(myOnboarding(interests = listOf("PARK")), null)
        assertEquals(ShareProfileRow.Shown("20대 · 남성 · 공원"), changed.shareRow)
        assertEquals(names, changed.categoryNames)
    }

    @Test
    fun editingMyReviewOpensWithItsChoiceAndTheCheckIsSentAsSet() {
        val mine = reviewItem(52, isMine = true, content = "아침에 가면 한적해요", tags = listOf("QUIET" to "조용해요"), shareProfile = true)
        val loaded = PlaceReviewUiState(tagList = limits).withFirstPage(reviewPage(items = listOf(mine), similarItems = emptyList()))
        // [수정]: 공개 여부를 채워서 엶
        val editing = loaded.startEdit(mine)
        assertTrue(editing.editor!!.draft.shareProfile)
        assertFalse(editing.editor!!.needsDiscardConfirm)
        assertEquals(PlaceReviewRequest("아침에 가면 한적해요", listOf("QUIET"), shareProfile = true), editing.beginSubmit().send!!.request)
        // 체크를 끄면 닫을 때 묻고, 보내면 공개가 꺼짐
        val off = editing.editShareProfile(false)
        assertFalse(off.editor!!.draft.shareProfile)
        assertTrue(off.editor!!.needsDiscardConfirm)
        assertEquals(PlaceReviewRequest("아침에 가면 한적해요", listOf("QUIET")), off.beginSubmit().send!!.request)
        // 시트가 없으면 아무것도 안 함
        assertEquals(loaded, loaded.editShareProfile(true))
    }

    @Test
    fun aNewReviewFromTheScreenIsSentWithTheCheck() {
        val loaded = PlaceReviewUiState(tagList = limits).withFirstPage(reviewPage(writableVisits = listOf(visit), similarItems = emptyList()))
        val writing = loaded.startWrite()
        assertFalse(writing.editor!!.draft.shareProfile) // 새로 쓸 때는 늘 꺼진 채로
        val sent = writing.editContent("좋아요").editShareProfile(true).beginSubmit()
        assertEquals(ReviewSubmission(EditorTarget.Write(41, visit.visitedAt), PlaceReviewRequest("좋아요", emptyList(), shareProfile = true)), sent.send)
    }

    // ---------------- 화면 상태: 나와 취향이 비슷한 사람 ----------------

    private val cafeFan = reviewItem(57, writer = ReviewWriter("THIRTIES", null, listOf("PARK", "CAFE")), matched = listOf("CAFE"))
    private val parkFan = reviewItem(52, writer = ReviewWriter("TWENTIES", "FEMALE", listOf("PARK")), matched = listOf("PARK"))
    private val historyFan = reviewItem(40, writer = ReviewWriter(null, "MALE", listOf("HISTORIC")), matched = listOf("HISTORIC"))
    private val shopper = reviewItem(31, writer = ReviewWriter("FORTIES", "MALE", listOf("SHOPPING")), matched = listOf("SHOPPING"))
    private val stranger = reviewItem(60)

    @Test
    fun theSimilarSectionShowsUpToThreeReviewsInTheServerOrder() {
        val ui = PlaceReviewUiState().withFirstPage(
            reviewPage(items = listOf(stranger, cafeFan, parkFan, historyFan, shopper), similarItems = listOf(historyFan, cafeFan, shopper, parkFan)),
        )
        assertTrue(ui.showSimilar)
        // 서버가 준 순서(비슷한 순) 그대로, 더 와도 3개까지
        assertEquals(listOf(40L, 57L, 31L), ui.similarItems.map { it.reviewId })
        assertEquals(3, SIMILAR_REVIEW_LIMIT)
        // 아래 최신순 목록은 그대로: 위 칸에 나온 한줄평도 빼지 않음
        assertEquals(listOf(60L, 57L, 52L, 40L, 31L), ui.list.items.map { it.reviewId })
    }

    @Test
    fun theSimilarSectionIsHiddenWhenThereIsNothingToShow() {
        // 첫 쪽을 받기 전
        assertFalse(PlaceReviewUiState().showSimilar)
        // 옛 서버: 칸이 없음(null)
        val old = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(stranger)))
        assertFalse(old.showSimilar)
        assertTrue(old.similarItems.isEmpty())
        // 새 서버인데 나와 관심사가 겹치는 사람이 없음: 빈 목록
        val none = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(stranger), similarItems = emptyList()))
        assertFalse(none.showSimilar)
        // 하나만 있어도 보임
        val one = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(cafeFan), similarItems = listOf(cafeFan)))
        assertTrue(one.showSimilar)
        assertEquals(listOf(57L), one.similarItems.map { it.reviewId })
    }

    @Test
    fun aReviewRepeatedInTheSimilarListIsShownOnce() {
        // 같은 한줄평이 두 번 오면 같은 key가 둘이 되어 목록이 죽으므로 한 번만 둠
        val ui = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(cafeFan, parkFan), similarItems = listOf(cafeFan, cafeFan, parkFan)))
        assertEquals(listOf(57L, 52L), ui.similarItems.map { it.reviewId })
    }

    @Test
    fun theNextPageLeavesTheSimilarSectionAsTheFirstPageGaveIt() {
        val first = PlaceReviewUiState().withFirstPage(
            reviewPage(items = listOf(cafeFan, parkFan), similarItems = listOf(parkFan, cafeFan), nextCursor = 52, hasNext = true),
        )
        // 다음 쪽의 similarItems는 늘 빈 목록: 위 칸을 비우지 않음
        val more = first.startLoadingMore()!!.withMorePage(reviewPage(items = listOf(historyFan), similarItems = emptyList()))
        assertEquals(listOf(52L, 57L), more.similarItems.map { it.reviewId })
        assertTrue(more.showSimilar)
        assertTrue(more.shareSupported)
        assertEquals(listOf(57L, 52L, 40L), more.list.items.map { it.reviewId })
        // 다음 쪽에 무언가 실려 와도, 칸이 아예 없어도 첫 쪽의 값을 그대로 둠
        val odd = first.startLoadingMore()!!.withMorePage(reviewPage(items = listOf(historyFan), similarItems = listOf(historyFan)))
        assertEquals(listOf(52L, 57L), odd.similarItems.map { it.reviewId })
        val missing = first.startLoadingMore()!!.withMorePage(reviewPage(items = listOf(historyFan)))
        assertEquals(listOf(52L, 57L), missing.similarItems.map { it.reviewId })
        assertTrue(missing.shareSupported)
        // 다음 쪽 받기에 실패해도 그대로
        assertEquals(listOf(52L, 57L), first.startLoadingMore()!!.withMorePageError(apiFailure("COMMON500")).similarItems.map { it.reviewId })
    }

    @Test
    fun aRefreshKeepsTheSimilarSectionUntilTheNewFirstPageReplacesIt() {
        val first = PlaceReviewUiState().withFirstPage(reviewPage(items = listOf(cafeFan, parkFan), similarItems = listOf(cafeFan)))
        // 쓰기·고치기·지우기 뒤 다시 받는 동안에는 보이던 칸을 둠
        val refreshing = first.refreshingFirstPage()
        assertEquals(listOf(57L), refreshing.similarItems.map { it.reviewId })
        assertTrue(refreshing.showSimilar)
        // 새 첫 쪽이 통째로 바꿈 (그 사이 그 사람이 공개를 껐으면 칸이 사라짐)
        val replaced = refreshing.withFirstPage(reviewPage(items = listOf(cafeFan, parkFan), similarItems = listOf(parkFan)))
        assertEquals(listOf(52L), replaced.similarItems.map { it.reviewId })
        assertFalse(refreshing.withFirstPage(reviewPage(items = listOf(cafeFan), similarItems = emptyList())).showSimilar)
        // 다시 받기에 실패하면 목록과 함께 비움. 서버가 이 기능을 아는지는 쪽마다 달라지지 않으므로 그대로 둠
        val failed = refreshing.withFirstPageError(apiFailure("COMMON500"))
        assertTrue(failed.similarItems.isEmpty())
        assertFalse(failed.showSimilar)
        assertTrue(failed.shareSupported)
        // [다시 시도]로 처음부터 받는 동안에도 칸은 비어 있음
        assertFalse(first.loadingFirstPage().showSimilar)
    }

    // ---------------- 목록 줄의 key ----------------

    @Test
    fun theSameReviewAboveAndBelowGetsTwoDifferentKeys() {
        assertEquals("similar-57", similarRowKey(57))
        assertEquals(57L, reviewRowKey(57))
        assertNotEquals(similarRowKey(57), reviewRowKey(57))

        // 위 칸의 한줄평이 모두 아래 목록에도 있는 화면: 한 목록에 같은 key가 둘 있으면 LazyColumn이 예외를 던짐
        val ui = PlaceReviewUiState().withFirstPage(
            reviewPage(items = listOf(stranger, cafeFan, parkFan, historyFan), similarItems = listOf(historyFan, cafeFan, parkFan)),
        )
        val keys = listOf<Any>("count", "tags", SIMILAR_TITLE_KEY) +
            ui.similarItems.map { similarRowKey(it.reviewId) } +
            listOf<Any>("banner") +
            ui.list.items.map { reviewRowKey(it.reviewId) } +
            listOf<Any>("footer-error", "footer-loading", "footer-more")
        assertEquals(keys.size, keys.toSet().size)
    }
}
