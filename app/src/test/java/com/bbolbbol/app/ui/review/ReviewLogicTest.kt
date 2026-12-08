package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewCodes
import com.bbolbbol.app.data.ReviewReportReason
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.WritableVisit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 한줄평 화면의 문구와 규칙 (ReviewLogic.kt): 날짜 문구, 키워드 막대, 쓰기 전 검사, 요청 만들기, 방문 고르기, 에러 문구.
 * 날짜 문구는 기기 시각이 아니라 고정한 "오늘"(2026-12-07 월요일)을 넣어 확인함
 */
class ReviewLogicTest {
    private val today = LocalDate.of(2026, 12, 7) // 월요일

    // ---------------- 날짜 문구 ----------------

    @Test
    fun theScreenTitleIsThePlaceNameAndTheWord() {
        assertEquals("경복궁 한줄평", reviewScreenTitle("경복궁"))
        assertEquals("경복궁 한줄평", reviewScreenTitle(" 경복궁 "))
        assertEquals("한줄평", reviewScreenTitle("")) // 장소 이름을 모름
        assertEquals("한줄평", reviewScreenTitle("  "))
    }

    @Test
    fun theVisitDayOmitsTheYearOnlyForThisYear() {
        assertEquals("12월 6일 방문", visitDayLine("2026-12-06T17:20:00", today))
        assertEquals("1월 3일 방문", visitDayLine("2026-01-03T09:00:00", today))
        assertEquals("2025년 12월 31일 방문", visitDayLine("2025-12-31T23:59:59", today))
        // 소수 초가 붙은 시각도 같은 날짜
        assertEquals("12월 6일 방문", visitDayLine("2026-12-06T17:25:31.482193", today))
        // 읽을 수 없는 값이면 줄을 비움 (앱이 죽지 않음)
        assertEquals("", visitDayLine("", today))
        assertEquals("", visitDayLine("어제", today))
    }

    @Test
    fun theVisitDateTimeShowsTheWeekdayAndTheTwelveHourClock() {
        assertEquals("12월 7일 (월) 오후 2:10", visitDateTimeLine("2026-12-07T14:10:00", today))
        assertEquals("11월 30일 (월) 오전 10:30", visitDateTimeLine("2026-11-30T10:30:00", today))
        // 자정은 오전 12시, 정오는 오후 12시. 분은 두 자리
        assertEquals("12월 5일 (토) 오전 12:05", visitDateTimeLine("2026-12-05T00:05:00", today))
        assertEquals("12월 6일 (일) 오후 12:00", visitDateTimeLine("2026-12-06T12:00:00", today))
        assertEquals("12월 6일 (일) 오후 11:59", visitDateTimeLine("2026-12-06T23:59:00", today))
        assertEquals("2025년 12월 31일 (수) 오전 9:00", visitDateTimeLine("2025-12-31T09:00:00", today))
        assertEquals("", visitDateTimeLine("2026-12-07", today))
    }

    @Test
    fun theAgoLineCountsCalendarDaysFromTheFixedToday() {
        // 초안 그림의 두 줄: 오늘 방문(가장 최근)과 1주 전 방문
        assertEquals("오늘 · 가장 최근 방문", visitAgoLine("2026-12-07T14:10:00", today, latest = true))
        assertEquals("1주 전", visitAgoLine("2026-11-30T10:30:00", today, latest = false))

        assertEquals("오늘", visitAgoLine("2026-12-07T00:00:00", today, latest = false))
        // 날짜만 보고 셈: 어젯밤 11시 59분 방문도 "어제"
        assertEquals("어제", visitAgoLine("2026-12-06T23:59:00", today, latest = false))
        assertEquals("2일 전", visitAgoLine("2026-12-05T10:00:00", today, latest = false))
        assertEquals("6일 전", visitAgoLine("2026-12-01T10:00:00", today, latest = false))
        assertEquals("2주 전", visitAgoLine("2026-11-23T10:00:00", today, latest = false))
        assertEquals("4주 전", visitAgoLine("2026-11-08T10:00:00", today, latest = false)) // 29일 전, 아직 한 달이 안 됨
        assertEquals("1달 전", visitAgoLine("2026-11-07T10:00:00", today, latest = false))
        assertEquals("11달 전", visitAgoLine("2025-12-08T10:00:00", today, latest = false))
        assertEquals("1년 전", visitAgoLine("2025-12-07T10:00:00", today, latest = false))
        assertEquals("2년 전", visitAgoLine("2024-06-01T10:00:00", today, latest = false))
    }

    @Test
    fun theAgoLineMarksOnlyTheLatestVisitAndSurvivesOddInput() {
        assertEquals("어제 · 가장 최근 방문", visitAgoLine("2026-12-06T09:00:00", today, latest = true))
        assertEquals("1주 전 · 가장 최근 방문", visitAgoLine("2026-11-30T10:30:00", today, latest = true))
        // 기기 날짜가 방문보다 앞이면(기기 시계가 틀림) "오늘"로 봄
        assertEquals("오늘", visitAgoLine("2026-12-09T10:00:00", today, latest = false))
        assertEquals("", visitAgoLine("???", today, latest = true))
    }

    // ---------------- 안 쓴 방문 배너, 이미 쓴 방문 안내 ----------------

    @Test
    fun theBannerShowsTheCountAndTheLatestTwoVisitDays() {
        val visits = listOf(
            WritableVisit(41, "2026-12-07T14:10:00"),
            WritableVisit(33, "2026-11-30T10:30:00"),
            WritableVisit(20, "2026-10-03T16:00:00"),
        )
        assertEquals("한줄평을 안 쓴 방문이 3번 있어요", writableBannerTitle(visits.size))
        assertEquals("12월 7일 · 11월 30일 방문", writableBannerDates(visits, today)) // 셋째부터는 날짜를 생략
        assertEquals("12월 7일 방문", writableBannerDates(visits.take(1), today))
        assertEquals("", writableBannerDates(emptyList(), today))
    }

    @Test
    fun theWrittenVisitsNoticeListsMyReviewedVisitDays() {
        assertEquals(
            "12월 1일, 11월 2일 방문에는 이미 한줄평을 남겼어요. 고치려면 목록에서 내 한줄평의 수정을 눌러 주세요.",
            writtenVisitsNotice(listOf("2026-12-01T09:05:00", "2026-11-02T11:00:00"), today),
        )
        assertEquals(
            "12월 1일 방문에는 이미 한줄평을 남겼어요. 고치려면 목록에서 내 한줄평의 수정을 눌러 주세요.",
            writtenVisitsNotice(listOf("2026-12-01T09:05:00"), today),
        )
        // 많으면 세 날짜만 적고 줄임
        val many = listOf("2026-12-01T09:05:00", "2026-11-02T11:00:00", "2026-10-03T11:00:00", "2026-09-04T11:00:00")
        assertEquals(
            "12월 1일, 11월 2일, 10월 3일 등의 방문에는 이미 한줄평을 남겼어요. 고치려면 목록에서 내 한줄평의 수정을 눌러 주세요.",
            writtenVisitsNotice(many, today),
        )
        // 첫 쪽에 내 한줄평이 없으면 안내를 안 그림
        assertNull(writtenVisitsNotice(emptyList(), today))
        assertNull(writtenVisitsNotice(listOf("모름"), today))
    }

    // ---------------- 키워드 집계 카드 ----------------

    @Test
    fun theTagBarsAreTheTopThreeScaledToTheFirst() {
        val counts = listOf(
            ReviewTagCount("TRADITIONAL", "고즈넉해요", "MOOD", 8),
            ReviewTagCount("PHOTO_SPOT", "사진 명소", "ACTIVITY", 5),
            ReviewTagCount("FAMILY", "가족", "COMPANION", 3),
            ReviewTagCount("QUIET", "조용해요", "MOOD", 1),
        )
        val bars = tagBars(counts)
        assertEquals(listOf("고즈넉해요", "사진 명소", "가족"), bars.map { it.name }) // 넷째부터는 안 보임
        assertEquals(listOf(8L, 5L, 3L), bars.map { it.count })
        assertEquals(listOf(true, false, false), bars.map { it.top }) // 1위만 진한 막대
        assertEquals(1f, bars[0].fraction, 0f)
        assertEquals(0.625f, bars[1].fraction, 0.0001f)
        assertEquals(0.375f, bars[2].fraction, 0.0001f)
    }

    @Test
    fun theTagBarsHandleFewOrNoTags() {
        assertEquals(emptyList<TagBar>(), tagBars(emptyList()))
        val one = tagBars(listOf(ReviewTagCount("QUIET", "조용해요", "MOOD", 1)))
        assertEquals(listOf(TagBar("조용해요", 1, 1f, top = true)), one)
        // 같은 수면 둘 다 꽉 찬 막대, 1위 표시는 서버 순서의 첫째만
        val tie = tagBars(listOf(ReviewTagCount("A", "가", "MOOD", 2), ReviewTagCount("B", "나", "MOOD", 2)))
        assertEquals(listOf(1f, 1f), tie.map { it.fraction })
        assertEquals(listOf(true, false), tie.map { it.top })
    }

    // ---------------- 쓰기 전 검사 ----------------

    private val limits = reviewTagList() // maxTags 3, maxContentLength 100

    @Test
    fun anEmptyDraftIsRejectedBeforeSending() {
        assertEquals("키워드나 한 줄 중 하나는 남겨 주세요", reviewDraftProblem(ReviewDraft(), limits))
        // 빈칸만 있는 한 줄은 서버가 없는 것으로 봄
        assertEquals("키워드나 한 줄 중 하나는 남겨 주세요", reviewDraftProblem(ReviewDraft(content = "   "), limits))
        // 둘 중 하나만 있어도 됨
        assertNull(reviewDraftProblem(ReviewDraft(content = "좋아요"), limits))
        assertNull(reviewDraftProblem(ReviewDraft(tags = listOf("COZY")), limits))
        assertNull(reviewDraftProblem(ReviewDraft(content = "좋아요", tags = listOf("COZY", "QUIET", "MORNING")), limits))
    }

    @Test
    fun aLineOverTheLimitIsRejectedAndTheLimitComesFromTheServer() {
        val hundred = "가".repeat(100)
        assertNull(reviewDraftProblem(ReviewDraft(content = hundred), limits))
        assertEquals("한 줄은 100자까지 쓸 수 있어요", reviewDraftProblem(ReviewDraft(content = hundred + "나"), limits))
        // 서버처럼 앞뒤 공백을 지우고 셈: 공백을 빼면 100자라서 통과
        assertNull(reviewDraftProblem(ReviewDraft(content = "  $hundred  "), limits))
        // 이모지는 2칸 (서버의 UTF-16 길이와 같음)
        assertEquals("한 줄은 100자까지 쓸 수 있어요", reviewDraftProblem(ReviewDraft(content = "가".repeat(99) + "😀"), limits))
        // 한도는 앱에 적어 두지 않고 GET review-tags의 값
        val shorter = limits.copy(maxContentLength = 10)
        assertEquals("한 줄은 10자까지 쓸 수 있어요", reviewDraftProblem(ReviewDraft(content = "열한 글자짜리 한 줄"), shorter))
    }

    @Test
    fun theCounterShowsTheTrimmedLengthOverTheLimit() {
        assertEquals("0/100", contentCounter("", 100))
        assertEquals("3/100", contentCounter(" 좋아요 ", 100))
        assertEquals("101/100", contentCounter("가".repeat(101), 100))
        assertEquals(2, reviewContentLength("😀"))
    }

    @Test
    fun theFourthTagIsNotAddedAndANoticeAppears() {
        val editor = editorForWrite(WritableVisit(41, "2026-12-07T14:10:00"))
        val three = editor.toggledTag("COZY", 3).toggledTag("QUIET", 3).toggledTag("MORNING", 3)
        assertEquals(listOf("COZY", "QUIET", "MORNING"), three.draft.tags)
        assertNull(three.tagNotice)

        // 넷째를 누르면 더하지 않고 안내만
        val fourth = three.toggledTag("PHOTO_SPOT", 3)
        assertEquals(listOf("COZY", "QUIET", "MORNING"), fourth.draft.tags)
        assertEquals("키워드는 3개까지 고를 수 있어요", fourth.tagNotice)

        // 고른 칩을 다시 누르면 빠지고 안내도 사라짐. 그 뒤에는 다른 칩을 고를 수 있음
        val removed = fourth.toggledTag("QUIET", 3)
        assertEquals(listOf("COZY", "MORNING"), removed.draft.tags)
        assertNull(removed.tagNotice)
        assertEquals(listOf("COZY", "MORNING", "PHOTO_SPOT"), removed.toggledTag("PHOTO_SPOT", 3).draft.tags)

        // 초안이 한도를 넘어 있으면(서버 한도가 줄어든 뒤 고치기) 보내기 전 검사가 막음
        assertEquals("키워드는 3개까지 고를 수 있어요", reviewDraftProblem(ReviewDraft(tags = listOf("A", "B", "C", "D")), limits))
    }

    @Test
    fun editingTheDraftClearsTheLastErrorAndNewlinesBecomeSpaces() {
        val failed = editorForWrite(WritableVisit(41, "2026-12-07T14:10:00")).copy(error = "쓸 수 없는 단어가 들어 있어요")
        assertNull(failed.withContent("고친 내용").error)
        assertNull(failed.toggledTag("COZY", 3).error)
        // 한 줄 후기라서 줄바꿈은 빈칸으로
        assertEquals("첫 줄 둘째 줄", failed.withContent("첫 줄\n둘째 줄").draft.content)
        // 보내는 중에는 값이 바뀌지 않음
        val sending = failed.copy(sending = true, draft = ReviewDraft("보내는 값", listOf("COZY")))
        assertEquals(sending, sending.withContent("바꾼 값"))
        assertEquals(sending, sending.toggledTag("QUIET", 3))
    }

    // ---------------- 요청 만들기 ----------------

    @Test
    fun theRequestTrimsTheLineAndAlwaysCarriesTheTags() {
        assertEquals(
            PlaceReviewRequest(content = "아침에 가면 한적해요", tags = listOf("QUIET", "MORNING")),
            reviewRequestOf(ReviewDraft("  아침에 가면 한적해요 ", listOf("QUIET", "MORNING"))),
        )
        // 한 줄이 비었으면 content를 뺌, 키워드가 없으면 빈 배열
        assertEquals(PlaceReviewRequest(content = null, tags = listOf("QUIET")), reviewRequestOf(ReviewDraft("   ", listOf("QUIET"))))
        assertEquals(PlaceReviewRequest(content = "좋아요", tags = emptyList()), reviewRequestOf(ReviewDraft("좋아요")))
    }

    @Test
    fun anEditRequestCarriesEveryCurrentValueBecauseTheApiReplacesTheWholeReview() {
        // 내용과 키워드 둘 다 있는 한줄평을 열어 내용만 고침
        val item = reviewItem(reviewId = 52, isMine = true, content = "아침에 가면 한적해요", tags = listOf("QUIET" to "조용해요", "MORNING" to "아침 추천"))
        val opened = editorForEdit(item)
        assertEquals(EditorTarget.Edit(52, item.visitedAt), opened.target)
        assertEquals(ReviewDraft("아침에 가면 한적해요", listOf("QUIET", "MORNING")), opened.draft) // 지금 값을 채워서 엶

        val contentEdited = opened.withContent("아침에 가면 정말 한적해요").beginSubmit(limits)
        // 손대지 않은 키워드도 그대로 담김 (빼고 보내면 서버가 키워드를 모두 지움)
        assertEquals(PlaceReviewRequest("아침에 가면 정말 한적해요", listOf("QUIET", "MORNING")), contentEdited.send!!.request)
        assertEquals(
            """{"content":"아침에 가면 정말 한적해요","tags":["QUIET","MORNING"]}""",
            Network.json.encodeToString(PlaceReviewRequest.serializer(), contentEdited.send!!.request),
        )

        // 키워드만 하나 뺌: 손대지 않은 내용도 그대로 담김
        val tagEdited = opened.toggledTag("MORNING", 3).beginSubmit(limits)
        assertEquals(PlaceReviewRequest("아침에 가면 한적해요", listOf("QUIET")), tagEdited.send!!.request)

        // 아무것도 안 고치고 보내도 전체 값
        assertEquals(PlaceReviewRequest("아침에 가면 한적해요", listOf("QUIET", "MORNING")), opened.beginSubmit(limits).send!!.request)

        // 키워드를 모두 빼면 빈 배열을 보내 서버에서도 비움 (칸을 빼는 것과 같은 뜻이지만 뜻이 드러나게 보냄)
        val noTags = opened.toggledTag("QUIET", 3).toggledTag("MORNING", 3).beginSubmit(limits)
        assertEquals("""{"content":"아침에 가면 한적해요","tags":[]}""", Network.json.encodeToString(PlaceReviewRequest.serializer(), noTags.send!!.request))
    }

    @Test
    fun aKeywordOnlyReviewOpensWithAnEmptyLine() {
        val item = reviewItem(reviewId = 52, isMine = true, content = null, tags = listOf("QUIET" to "조용해요"))
        val opened = editorForEdit(item)
        assertEquals(ReviewDraft("", listOf("QUIET")), opened.draft)
        // 그대로 보내면 content는 빠지고(여전히 내용 없음) 키워드는 그대로
        assertEquals("""{"tags":["QUIET"]}""", Network.json.encodeToString(PlaceReviewRequest.serializer(), opened.beginSubmit(limits).send!!.request))
    }

    @Test
    fun submitChecksTheDraftAndSendsOnlyOnce() {
        val visit = WritableVisit(41, "2026-12-07T14:10:00")
        // 둘 다 비면 보내지 않고 이유를 적음
        val empty = editorForWrite(visit).beginSubmit(limits)
        assertNull(empty.send)
        assertEquals("키워드나 한 줄 중 하나는 남겨 주세요", empty.editor.error)
        assertFalse(empty.editor.sending)

        val ready = editorForWrite(visit).withContent("좋아요").toggledTag("COZY", 3)
        val sent = ready.beginSubmit(limits)
        assertEquals(ReviewSubmission(EditorTarget.Write(41, visit.visitedAt), PlaceReviewRequest("좋아요", listOf("COZY"))), sent.send)
        assertTrue(sent.editor.sending)
        // 보내는 중에 또 누르면(연타) 다시 보내지 않음
        assertNull(sent.editor.beginSubmit(limits).send)
        // 키워드 목록(한도)을 못 받았으면 보내지 않음
        assertNull(ready.beginSubmit(null).send)
        assertFalse(ready.beginSubmit(null).editor.sending)
    }

    // ---------------- 닫을 때 적던 것을 버릴지 묻기 ----------------

    @Test
    fun closingANewReviewAsksOnlyWhenSomethingWasWritten() {
        val opened = editorForWrite(WritableVisit(41, "2026-12-07T14:10:00"))
        // 열어만 봤거나 빈칸만 쳤으면 그냥 닫음
        assertFalse(opened.needsDiscardConfirm)
        assertFalse(opened.withContent("   ").needsDiscardConfirm)
        assertFalse(opened.withContent("\n").needsDiscardConfirm)
        // 한 줄이나 키워드 중 하나라도 있으면 물음
        assertTrue(opened.withContent("좋").needsDiscardConfirm)
        assertTrue(opened.toggledTag("COZY", 3).needsDiscardConfirm)
        // 적었다가 다 지우면 다시 그냥 닫음
        assertFalse(opened.withContent("좋아요").withContent("").needsDiscardConfirm)
        assertFalse(opened.toggledTag("COZY", 3).toggledTag("COZY", 3).needsDiscardConfirm)
        // 한도를 넘겨 누른 넷째 키워드는 더해지지 않았으니 그것만으로는 달라진 게 아님 (앞의 셋 때문에 물음)
        val three = opened.toggledTag("COZY", 3).toggledTag("QUIET", 3).toggledTag("MORNING", 3)
        assertEquals(three.draft, three.toggledTag("PHOTO_SPOT", 3).draft)
        assertTrue(three.toggledTag("PHOTO_SPOT", 3).needsDiscardConfirm)
    }

    @Test
    fun closingAnEditAsksOnlyWhenTheReviewChanged() {
        val item = reviewItem(reviewId = 52, isMine = true, content = "아침에 가면 한적해요", tags = listOf("QUIET" to "조용해요", "MORNING" to "아침 추천"))
        val opened = editorForEdit(item)
        // 처음 값은 고치기 전 한줄평. 내용이 차 있어도 열어만 보고 닫으면 묻지 않음
        assertEquals(opened.draft, opened.initial)
        assertFalse(opened.needsDiscardConfirm)
        // 한 줄이나 키워드를 고치면 물음
        assertTrue(opened.withContent("아침에 가면 정말 한적해요").needsDiscardConfirm)
        assertTrue(opened.toggledTag("MORNING", 3).needsDiscardConfirm)
        assertTrue(opened.withContent("").needsDiscardConfirm) // 한 줄을 다 지운 것도 고친 것
        // 고쳤다가 되돌리면 묻지 않음: 앞뒤 빈칸은 서버가 지우므로 같은 글, 키워드는 뺐다가 다시 골라 순서만 바뀐 것
        assertFalse(opened.withContent("바꿈").withContent(" 아침에 가면 한적해요 ").needsDiscardConfirm)
        val reordered = opened.toggledTag("QUIET", 3).toggledTag("QUIET", 3)
        assertEquals(listOf("MORNING", "QUIET"), reordered.draft.tags)
        assertFalse(reordered.needsDiscardConfirm)
        // 처음 값은 고치는 동안 그대로
        assertEquals(opened.initial, opened.withContent("바꿈").toggledTag("MORNING", 3).initial)

        // 키워드만 있던 한줄평(한 줄 없음)에 한 줄을 더하면 물음
        val keywordOnly = editorForEdit(reviewItem(reviewId = 53, isMine = true, content = null, tags = listOf("QUIET" to "조용해요")))
        assertFalse(keywordOnly.needsDiscardConfirm)
        assertTrue(keywordOnly.withContent("좋아요").needsDiscardConfirm)
    }

    @Test
    fun closingIsNotAskedWhileSendingAndIsAskedAgainAfterAFailure() {
        val written = editorForWrite(WritableVisit(41, "2026-12-07T14:10:00")).withContent("좋아요")
        // 보내는 중에는 시트가 닫히지 않으므로 묻지 않음
        val sending = written.beginSubmit(limits).editor
        assertTrue(sending.sending)
        assertFalse(sending.needsDiscardConfirm)
        // 서버가 거절해 시트에 이유가 적힌 뒤에는 적던 것이 그대로 있으니 다시 물음
        assertTrue(sending.copy(sending = false, error = "쓸 수 없는 단어가 들어 있어요").needsDiscardConfirm)
        // 보내기 전 검사에 걸린 빈 초안은 적은 것이 없으니 그냥 닫음
        assertFalse(editorForWrite(WritableVisit(41, "2026-12-07T14:10:00")).beginSubmit(limits).editor.needsDiscardConfirm)
        assertEquals("작성 중인 한줄평을 버릴까요?", DISCARD_DRAFT_TITLE)
    }

    // ---------------- 방문 고르기 ----------------

    @Test
    fun oneWritableVisitGoesStraightToTheEditorAndTwoOrMoreOpenThePicker() {
        val latest = WritableVisit(41, "2026-12-07T14:10:00")
        val older = WritableVisit(33, "2026-11-30T10:30:00")
        assertEquals(WriteStart.Unavailable, writeStartOf(emptyList()))
        assertEquals(WriteStart.Direct(latest), writeStartOf(listOf(latest)))
        assertEquals(WriteStart.Pick(listOf(latest, older)), writeStartOf(listOf(latest, older)))
        assertEquals(WriteStart.Pick(listOf(latest, older, older.copy(completionId = 9))), writeStartOf(listOf(latest, older, older.copy(completionId = 9))))
    }

    // ---------------- 신고 사유, 에러 문구 ----------------

    @Test
    fun theReportDialogOffersTheFiveServerReasons() {
        assertEquals(
            listOf(
                ReviewReportReason.SPAM, ReviewReportReason.ABUSE, ReviewReportReason.INAPPROPRIATE,
                ReviewReportReason.MISLEADING, ReviewReportReason.OTHER,
            ),
            REVIEW_REPORT_REASONS.map { it.first },
        )
        assertTrue(REVIEW_REPORT_REASONS.all { it.second.isNotBlank() })
    }

    @Test
    fun knownErrorCodesGetAppWording() {
        assertEquals("쓸 수 없는 단어가 들어 있어요", reviewErrorMessage(ApiException(ReviewCodes.FORBIDDEN_WORD, "한줄평에 사용할 수 없는 단어가 들어 있습니다.")))
        assertEquals("이 방문에는 이미 한줄평을 남겼어요", reviewErrorMessage(ApiException(ReviewCodes.ALREADY_WRITTEN, "이 방문에는 이미 한줄평을 남겼습니다.")))
        assertEquals("이미 신고한 한줄평이에요", reviewErrorMessage(ApiException(ReviewCodes.ALREADY_REPORTED, "이미 신고한 한줄평입니다.")))
        assertEquals("지금은 볼 수 없는 장소예요", reviewErrorMessage(ApiException(ReviewCodes.PLACE_NOT_FOUND, "존재하지 않는 장소입니다.")))
        // 그 사이 지워졌거나(고치기·지우기 REVIEW404) 숨겨진(신고 REVIEW4041) 한줄평, 내 것이 아닌 한줄평(REVIEW403)
        assertEquals("이미 지워졌거나 볼 수 없는 한줄평이에요", reviewErrorMessage(ApiException(ReviewCodes.NOT_FOUND, "존재하지 않는 한줄평입니다.")))
        assertEquals("이미 지워졌거나 볼 수 없는 한줄평이에요", reviewErrorMessage(ApiException(ReviewCodes.REPORT_TARGET_GONE, "존재하지 않거나 숨겨진 한줄평입니다.")))
        assertEquals("내 한줄평만 고치거나 지울 수 있어요", reviewErrorMessage(ApiException(ReviewCodes.NOT_MINE, "내 한줄평만 고치거나 지울 수 있습니다.")))
    }

    @Test
    fun otherErrorsShowTheServerMessage() {
        // 앱이 모르는 코드(서버에 새로 생긴 오류 등)는 서버 문구 그대로
        assertEquals("새로 생긴 오류입니다.", reviewErrorMessage(ApiException("REVIEW4999", "새로 생긴 오류입니다.")))
        // apiCall이 만든 문구(인터넷 끊김, 서버 오류, 응답 읽기 실패)도 그대로
        assertEquals("인터넷 연결을 확인해 주세요.", reviewErrorMessage(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals("잠시 후 다시 시도해 주세요.", reviewErrorMessage(ApiException("DECODE", "잠시 후 다시 시도해 주세요.")))
        // 서버 문구가 없거나 예상하지 못한 예외
        assertEquals("잠시 후 다시 시도해 주세요.", reviewErrorMessage(ApiException("HTTP500", "")))
        assertEquals("잠시 후 다시 시도해 주세요.", reviewErrorMessage(IllegalStateException("boom")))
    }

    @Test
    fun anInvalidInputShowsTheFieldReasonInsteadOfTheGenericMessage() {
        val withReason = apiFailure(
            ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.",
            """{"errors":[{"field":"tags","reason":"알 수 없는 키워드가 있습니다."},{"field":"content","reason":"한줄평은 100자까지 쓸 수 있습니다."}]}""",
        )
        assertEquals("알 수 없는 키워드가 있습니다.", reviewErrorMessage(withReason)) // 첫 이유
        // 이유가 없으면 서버 문구
        assertEquals("입력값을 다시 확인해 주세요.", reviewErrorMessage(ApiException(ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.")))
        assertEquals("입력값을 다시 확인해 주세요.", reviewErrorMessage(apiFailure(ReviewCodes.INVALID_INPUT, "입력값을 다시 확인해 주세요.", """{"errors":[]}""")))
    }
}
