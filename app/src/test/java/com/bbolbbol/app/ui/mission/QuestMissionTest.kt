package com.bbolbbol.app.ui.mission

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PhotoUploadResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** 의뢰서에 붙는 임무의 규칙 (QuestMission.kt): 응답 읽기, 보상 칸의 임무 칸, 판정 결과 창, 올린 뒤 도장 */
class QuestMissionTest {
    private val drink = missionsByCategory.getValue("CAFE").first { it.code == "CAFE_DRINK" }
    private val book = missionsByCategory.getValue("LIBRARY").single() // 뽈뽈 전용 모델로만 판정하는 임무
    private val poster = missionsByCategory.getValue("MOVIE").single() // 판정 없는 임무
    private val pick = missionsByCategory.getValue("SHOPPING").single() // 판정 없는 임무

    private val checkedInAt: LocalDateTime = LocalDateTime.of(2026, 12, 9, 14, 5)
    private val deadline: LocalDateTime = checkedInAt.plusHours(1)
    private val inTime: LocalDateTime = checkedInAt.plusMinutes(20)
    private val tooLate: LocalDateTime = deadline.plusSeconds(1)

    private fun checkIn(missionBonusPoint: Int? = 30, firstVisit: Boolean = true) = CompletionResponse(
        completionId = 41, placeId = 7, isFirstVisit = firstVisit, earnedPoint = if (firstVisit) 300 else 150, totalPoint = 1300,
        photoBonusPoint = if (firstVisit) 50 else 0, missionBonusPoint = missionBonusPoint, missionDeadline = missionBonusPoint?.let { "2026-12-09T15:05:00" },
    )

    private fun photo(missionBonusPoint: Int?, bonusPoint: Int = 50) =
        PhotoUploadResponse(completionId = 41, bonusPoint = bonusPoint, totalPoint = 1380, missionBonusPoint = missionBonusPoint)

    private fun ui(mission: PlaceMission? = drink, deadline: LocalDateTime? = null, reported: MissionReport? = null) =
        MissionUi(current = mission, deadline = deadline, reported = reported)

    // ---------------- 서버 응답 ----------------

    @Test
    fun missionFieldsAreReadFromTheNewServer() {
        // 19단계 서버의 도착 인증·사진 업로드 응답 (서버 계약 골든과 같은 필드)
        val completion = Network.json.decodeFromString<ApiResponse<CompletionResponse>>(
            """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"placeId":7,"placeName":"뽈뽈 카페","isFirstVisit":true,"earnedPoint":300,"totalPoint":1300,"photoBonusPoint":50,"photoDeadline":"2026-12-09T15:05:00.123456","missionBonusPoint":30,"missionDeadline":"2026-12-09T15:05:00.123456","completedAt":"2026-12-09T14:05:00.123456"}}""",
        ).data!!
        assertEquals(30, completion.missionBonusPoint)
        assertEquals(LocalDateTime.of(2026, 12, 9, 15, 5, 0, 123_456_000), parseServerTime(completion.missionDeadline))

        val upload = Network.json.decodeFromString<ApiResponse<PhotoUploadResponse>>(
            """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"photoUrl":"/files/completions/41.jpg","bonusPoint":50,"missionBonusPoint":30,"totalPoint":1380}}""",
        ).data!!
        assertEquals(30, upload.missionBonusPoint)
        assertEquals(50, upload.bonusPoint)
    }

    @Test
    fun missionFieldsAreNullFromAnOldServer() {
        // 임무를 모르는 옛 서버: 키가 아예 없음 → null (앱이 죽지 않고 임무 칸과 도장만 숨김)
        val completion = Network.json.decodeFromString<ApiResponse<CompletionResponse>>(
            """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"placeId":7,"isFirstVisit":true,"earnedPoint":300,"totalPoint":1300,"photoBonusPoint":50}}""",
        ).data!!
        assertNull(completion.missionBonusPoint)
        assertNull(completion.missionDeadline)

        val upload = Network.json.decodeFromString<ApiResponse<PhotoUploadResponse>>(
            """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"bonusPoint":50,"totalPoint":1350}}""",
        ).data!!
        assertNull(upload.missionBonusPoint)
    }

    @Test
    fun theDeadlineIsOneHourAfterTheCheckIn() {
        assertEquals(deadline, missionDeadlineAfter("2026-12-09T14:05:00"))
        assertEquals(LocalDateTime.of(2026, 12, 9, 15, 5, 0, 500_000_000), missionDeadlineAfter("2026-12-09T14:05:00.5"))
        // 자정을 넘는 마감
        assertEquals(LocalDateTime.of(2026, 12, 10, 0, 30), missionDeadlineAfter("2026-12-09T23:30:00"))
        // 비었거나 모양이 다르면 모르는 것으로 둠
        assertNull(missionDeadlineAfter(""))
        assertNull(missionDeadlineAfter(null))
        assertNull(missionDeadlineAfter("어제"))
    }

    // ---------------- 보상 칸의 임무 칸 ----------------

    @Test
    fun beforeTheCheckInTheCellShowsTheFixedBonus() {
        val reward = missionReward(ui(), done = null, photo = null, completedToday = false, now = inTime)
        assertEquals(MissionReward.Open(MISSION_BONUS_POINT), reward)
        assertEquals("+30점", reward!!.text())
        assertEquals(30, reward.openPoint())
    }

    @Test
    fun missionsWithoutJudgingHaveNoCell() {
        listOf(poster, pick, DEFAULT_MISSION, null).forEach { mission ->
            assertNull(missionReward(ui(mission), done = null, photo = null, completedToday = false, now = inTime))
            assertNull(missionReward(ui(mission, deadline), done = checkIn(), photo = null, completedToday = true, now = inTime))
            assertNull(missionReward(ui(mission), done = checkIn(), photo = photo(0), completedToday = true, now = inTime))
        }
        assertEquals(0, (null as MissionReward?).openPoint())
    }

    @Test
    fun theLibraryBookMissionHasTheCellAndTheDialogOfAJudgedMission() {
        // 도서관의 책: 뽈뽈 전용 모델로 판정하는 임무라서 임무 칸과 판정 결과 창이 있음
        assertEquals(MissionReward.Open(MISSION_BONUS_POINT), missionReward(ui(book), done = null, photo = null, completedToday = false, now = inTime))
        assertEquals(MissionReward.Open(30), missionReward(ui(book, deadline), checkIn(), null, completedToday = true, now = inTime))
        assertEquals(MissionReward.Earned(30), missionReward(ui(book), checkIn(), photo(30), completedToday = true, now = inTime))
        // 받침이 있는 말은 "을"
        assertEquals("뽈뽈이 책을 찾았어요!", missionDialogText(MissionResult(book, MissionVerdict.PASSED), MissionReward.Open(30)).title)
        val failed = missionDialogText(MissionResult(book, MissionVerdict.FAILED), MissionReward.Open(30))
        assertEquals("뽈뽈이 책을 못 찾았어요", failed.title)
        assertEquals("책을 크게 담아서 다시 한번 찍어 주실래요? 그냥 올리면 임무 보너스는 받지 못해요.", failed.body)
        assertEquals(MissionReport("LIBRARY_BOOK", passed = true), MissionResult(book, MissionVerdict.PASSED).report())
    }

    @Test
    fun afterTheCheckInTheCellFollowsTheServerAndTheDeadline() {
        // 방금 인증: 서버가 준 점수. 마감 정각까지는 받을 수 있음
        assertEquals(MissionReward.Open(30), missionReward(ui(deadline = deadline), checkIn(), null, completedToday = true, now = inTime))
        assertEquals(MissionReward.Open(30), missionReward(ui(deadline = deadline), checkIn(), null, completedToday = true, now = deadline))
        // 재방문도 같은 점수
        assertEquals(MissionReward.Open(30), missionReward(ui(deadline = deadline), checkIn(firstVisit = false), null, completedToday = true, now = inTime))
        // 시트를 열어 둔 채 1시간이 지남
        val late = missionReward(ui(deadline = deadline), checkIn(), null, completedToday = true, now = tooLate)
        assertEquals(MissionReward.Expired, late)
        assertEquals("시간 지남", late!!.text())
        assertEquals(0, late.openPoint())
    }

    @Test
    fun anOldServerHidesTheCellAfterTheCheckIn() {
        // 방금 한 인증의 응답에 missionBonusPoint가 없음 → 임무를 모르는 서버
        assertNull(missionReward(ui(), checkIn(missionBonusPoint = null), null, completedToday = true, now = inTime))
        // 올린 사진의 응답에도 없음
        val reported = MissionReport("CAFE_DRINK", passed = true)
        assertNull(missionReward(ui(reported = reported), checkIn(missionBonusPoint = null), photo(null), completedToday = true, now = inTime))
        assertFalse(missionStamped(photo(null), reported))
    }

    @Test
    fun aPlaceCheckedInEarlierTodayUsesTheActivityLogTime() {
        // 오늘 인증해 둔 장소를 다시 엶: 활동 일지의 인증 시각 + 1시간이 마감
        assertEquals(MissionReward.Open(30), missionReward(ui(deadline = deadline), null, null, completedToday = true, now = inTime))
        assertEquals(MissionReward.Expired, missionReward(ui(deadline = deadline), null, null, completedToday = true, now = tooLate))
        // 사진을 올릴 인증이 없음(이미 올렸거나 일지를 아직 못 받음): 임무를 해냈는지 알 수 없어서 칸을 숨김
        assertNull(missionReward(ui(deadline = null), null, null, completedToday = true, now = inTime))
    }

    @Test
    fun afterTheUploadTheCellShowsWhatWasEarned() {
        val passed = MissionReport("CAFE_DRINK", passed = true)
        val failed = MissionReport("CAFE_DRINK", passed = false)
        // 임무 통과 + 서버가 30점을 줌
        val earned = missionReward(ui(reported = passed), checkIn(), photo(30), completedToday = true, now = inTime)
        assertEquals(MissionReward.Earned(30), earned)
        assertEquals("+30점", earned!!.text())
        assertEquals(0, earned.openPoint()) // 이미 받았으니 더 받을 것은 없음
        // 통과했는데 0점 = 1시간이 지나서 올림
        assertEquals(MissionReward.Expired, missionReward(ui(reported = passed), null, photo(0, bonusPoint = 0), completedToday = true, now = tooLate))
        // 불통과인데 그냥 올림, 임무 확인 없이 올림
        val missed = missionReward(ui(reported = failed), checkIn(), photo(0), completedToday = true, now = inTime)
        assertEquals(MissionReward.Missed, missed)
        assertEquals("보너스 없음", missed!!.text())
        assertEquals(MissionReward.Missed, missionReward(ui(reported = null), checkIn(), photo(0), completedToday = true, now = inTime))
    }

    // ---------------- 판정 결과 창 ----------------

    @Test
    fun aPassedPhotoIsUploadedWithOneButton() {
        val text = missionDialogText(MissionResult(drink, MissionVerdict.PASSED), MissionReward.Open(30))
        assertEquals("뽈뽈이 음료를 찾았어요!", text.title)
        assertEquals("사진을 올리면 임무 보너스 30점을 받아요.", text.body)
        assertEquals(MissionDialogButton("올리기", MissionDialogAction.UPLOAD), text.primary)
        assertNull(text.secondary)
        // 받침이 있는 말은 "을"
        val heritage = missionsByCategory.getValue("HERITAGE").single()
        assertEquals("뽈뽈이 지붕과 하늘을 찾았어요!", missionDialogText(MissionResult(heritage, MissionVerdict.PASSED), MissionReward.Open(30)).title)
    }

    @Test
    fun aPassedPhotoDoesNotPromiseABonusThatCannotBeEarned() {
        val result = MissionResult(drink, MissionVerdict.PASSED)
        // 1시간이 지남
        assertEquals("인증한 지 1시간이 지나서 임무 보너스는 받지 못해요. 사진은 올릴 수 있어요.", missionDialogText(result, MissionReward.Expired).body)
        // 임무를 모르는 옛 서버(임무 칸이 숨겨져 있음): 점수를 말하지 않음
        assertEquals("이 사진을 올릴게요.", missionDialogText(result, null).body)
    }

    @Test
    fun aFailedPhotoCanBeRetakenOrUploadedAnyway() {
        val text = missionDialogText(MissionResult(drink, MissionVerdict.FAILED), MissionReward.Open(30))
        assertEquals("뽈뽈이 음료를 못 찾았어요", text.title)
        assertEquals("음료를 크게 담아서 다시 한번 찍어 주실래요? 그냥 올리면 임무 보너스는 받지 못해요.", text.body)
        assertEquals(MissionDialogButton("다시 찍기", MissionDialogAction.RETAKE), text.primary)
        assertEquals(MissionDialogButton("그냥 올리기", MissionDialogAction.UPLOAD), text.secondary)
        // 받을 보너스가 없으면 잃는다는 말을 하지 않음
        assertEquals("음료를 크게 담아서 다시 한번 찍어 주실래요?", missionDialogText(MissionResult(drink, MissionVerdict.FAILED), MissionReward.Expired).body)
        // 첫 방문: 그냥 올려도 사진 보너스는 받는다고 알림
        assertEquals(
            "음료를 크게 담아서 다시 한번 찍어 주실래요? 그냥 올려도 사진 보너스 50점은 받지만, 임무 보너스 30점은 받지 못해요.",
            missionDialogText(MissionResult(drink, MissionVerdict.FAILED), MissionReward.Open(30), photoBonus = 50).body,
        )
        // 1시간이 지나면 사진 보너스도 끝나서 말하지 않음
        assertEquals("음료를 크게 담아서 다시 한번 찍어 주실래요?", missionDialogText(MissionResult(drink, MissionVerdict.FAILED), MissionReward.Expired, photoBonus = 50).body)
    }

    @Test
    fun anUnjudgedPhotoIsNeverUploadedByItself() {
        val text = missionDialogText(MissionResult(drink, MissionVerdict.UNKNOWN), MissionReward.Open(30))
        assertEquals("사진을 확인하지 못했어요", text.title)
        assertTrue(text.body.contains("그냥 올리면 임무 보너스는 받지 못해요"))
        assertTrue(missionDialogText(MissionResult(drink, MissionVerdict.UNKNOWN), MissionReward.Open(30), photoBonus = 50).body.endsWith("사진은 한 번만 올릴 수 있어요. 그냥 올려도 사진 보너스 50점은 받지만, 임무 보너스 30점은 받지 못해요."))
        // 주 버튼은 올리지 않고 닫기만 함. 올리려면 [그냥 올리기]를 직접 눌러야 함
        assertEquals(MissionDialogButton("잠시 뒤 다시", MissionDialogAction.LATER), text.primary)
        assertEquals(MissionDialogButton("그냥 올리기", MissionDialogAction.UPLOAD), text.secondary)
    }

    @Test
    fun theUploadCarriesTheVerdictExceptWhenTheJudgeCouldNotTell() {
        assertEquals(MissionReport("CAFE_DRINK", passed = true), MissionResult(drink, MissionVerdict.PASSED).report())
        assertEquals(MissionReport("CAFE_DRINK", passed = false), MissionResult(drink, MissionVerdict.FAILED).report())
        // 판정 못 함: 임무 필드 없이 올림 (불통과로 기록하지 않음)
        assertNull(MissionResult(drink, MissionVerdict.UNKNOWN).report())
    }

    @Test
    fun thePhotoNoticeIsTheAgreedSentence() {
        assertEquals("올린 사진은 임무 인식을 더 똑똑하게 만드는 데 쓰일 수 있어요.", MISSION_PHOTO_NOTICE)
    }

    // ---------------- 올린 뒤 ----------------

    @Test
    fun theStampNeedsAPassedMissionAndAServerThatKnowsMissions() {
        val passed = MissionReport("CAFE_DRINK", passed = true)
        assertTrue(missionStamped(photo(30), passed))
        assertTrue(missionStamped(photo(0), passed)) // 시간이 지나 보너스는 없어도 임무는 해냄
        assertFalse(missionStamped(photo(0), MissionReport("CAFE_DRINK", passed = false)))
        assertFalse(missionStamped(photo(0), null)) // 임무 없이 올림 (안전장치로 다시 올린 것 포함)
        assertFalse(missionStamped(photo(null), passed)) // 옛 서버
        assertFalse(missionStamped(null, passed)) // 아직 안 올림
    }

    @Test
    fun theTextAfterTheUploadNamesWhatWasEarned() {
        val passed = MissionReport("CAFE_DRINK", passed = true)
        val failed = MissionReport("CAFE_DRINK", passed = false)
        // 첫 방문에서 임무까지 해냄
        assertEquals("사진 보너스 50점과 임무 보너스 30점을 받아서 모두 1380점이 됐어요.", photoDoneText(photo(30), passed))
        // 재방문에서 임무를 해냄 (사진 보너스는 없음)
        assertEquals("임무 보너스 30점을 받아서 모두 1380점이 됐어요.", photoDoneText(photo(30, bonusPoint = 0), passed))
        // 임무 불통과로 그냥 올림, 임무 없이 올림, 옛 서버: 전과 같은 글
        assertEquals("사진 보너스 50점을 받아서 모두 1380점이 됐어요.", photoDoneText(photo(0), failed))
        assertEquals("사진 보너스 50점을 받아서 모두 1380점이 됐어요.", photoDoneText(photo(0), null))
        assertEquals("사진 보너스 50점을 받아서 모두 1380점이 됐어요.", photoDoneText(photo(null), passed))
        assertEquals("사진을 올렸어요.", photoDoneText(photo(0, bonusPoint = 0), failed))
        assertEquals("사진을 올렸어요.", photoDoneText(photo(null, bonusPoint = 0), null))
    }

    @Test
    fun aPassedMissionAfterTheDeadlineIsStillCalledDone() {
        // 통과했는데 서버가 0점을 줌 = 인증한 지 1시간이 지나서 올림 (재방문은 사진 업로드에 마감이 없어서 생길 수 있음)
        val passed = MissionReport("CAFE_DRINK", passed = true)
        assertEquals("사진을 올렸어요. 임무 완료! (시간이 지나 보너스 없음)", photoDoneText(photo(0, bonusPoint = 0), passed))
        assertTrue(missionStamped(photo(0, bonusPoint = 0), passed))
        assertEquals(MissionReward.Expired, missionReward(ui(reported = passed), null, photo(0, bonusPoint = 0), completedToday = true, now = tooLate))
    }

    // ---------------- 임무를 해낸 방문 고르기 (지도 핀의 보라 점, data/MissionDoneStore.kt) ----------------

    private fun logItem(id: Long, placeId: Long, passed: Boolean? = null, bonus: Int? = null, photo: Boolean = true) = CompletionLogItem(
        completionId = id, placeId = placeId, photoUrl = if (photo) "/files/$id.jpg" else null,
        missionCode = passed?.let { "CAFE_DRINK" }, missionPassed = passed, missionBonusPoint = bonus,
    )

    @Test
    fun theActivityLogGivesThePlacesWhoseMissionPassed() {
        val log = listOf(
            logItem(1, placeId = 10, passed = true, bonus = 30), // 통과 + 보너스
            logItem(2, placeId = 11, passed = true, bonus = 0), // 통과했지만 1시간이 지나 보너스 없음: 임무는 해낸 것
            logItem(3, placeId = 12, passed = false, bonus = 0), // 불통과로 올림
            logItem(4, placeId = 13), // 임무 없이 사진만 올림
            logItem(5, placeId = 14, photo = false), // 사진 전
            logItem(6, placeId = 10, passed = false, bonus = 0), // 같은 장소의 다른 방문: 한 번이라도 해냈으면 그 장소
        )
        assertEquals(setOf(10L, 11L), missionPassedPlaces(log))
        // 임무를 모르는 옛 서버: 칸이 없어서(null) 아무 장소도 없음
        assertEquals(emptySet<Long>(), missionPassedPlaces(listOf(logItem(1, placeId = 10), logItem(2, placeId = 11))))
        assertEquals(emptySet<Long>(), missionPassedPlaces(emptyList()))
    }

    @Test
    fun theMapDotAndTheStampOnAReopenedPlaceFollowTheSameRule() {
        // 활동 일지 한 줄의 (missionPassed, missionBonusPoint) → 임무를 해낸 방문인지.
        // 지도 핀의 점(missionPassedPlaces)과 다시 연 의뢰서의 "임무 완료" 도장(earlierBonus의 passed)이 줄마다 같아야 함
        val table = listOf(
            Triple(true, 30, true), // 통과 + 보너스
            Triple(true, 0, true), // 통과했지만 시간이 지나 보너스 없음
            Triple(true, null, true), // 통과만 적힌 줄
            Triple(false, 0, false), // 불통과로 올림
            Triple(false, null, false),
            Triple(false, 30, true), // 서버가 보너스를 줬으면 해낸 것으로 봄 (생기지 않는 조합이지만 두 규칙이 갈리지 않게)
            Triple(null, 30, true), // 통과 칸 없이 보너스만 있는 줄
            Triple(null, 0, false), // 임무 없이 사진만 올림
            Triple(null, null, false), // 임무를 모르는 옛 서버, 사진 전
        )
        table.forEachIndexed { index, (passed, bonus, expected) ->
            val item = logItem(index + 1L, placeId = 100L + index, passed = passed, bonus = bonus)
            val row = "missionPassed=$passed, missionBonusPoint=$bonus"
            assertEquals(row, expected, passedMission(item))
            assertEquals(row, expected, earlierBonus(item, histories = null).passed)
            assertEquals(row, if (expected) setOf(item.placeId) else emptySet(), missionPassedPlaces(listOf(item)))
            // 다시 연 의뢰서의 도장: 방금 올린 사진이 없어도 그 방문의 결과로 찍음
            assertEquals(row, expected, missionStamped(null, null, earlierBonus(item, histories = null)))
        }
    }

    @Test
    fun anUploadCountsForTheMapDotOnlyWhenItAlsoGetsTheMissionStamp() {
        fun upload(missionBonusPoint: Int?, reported: MissionReport?) = PhotoUpload(photo(missionBonusPoint), reported)
        val passed = MissionReport("CAFE_DRINK", passed = true)
        assertTrue(upload(30, passed).missionDone())
        assertTrue(upload(0, passed).missionDone()) // 통과했지만 시간이 지나 0점: 임무는 해냄
        assertFalse(upload(0, MissionReport("CAFE_DRINK", passed = false)).missionDone()) // 불통과로 그냥 올림
        assertFalse(upload(0, null).missionDone()) // 임무 없이 올림 (판정 못 함, 판정 없는 임무)
        assertFalse(upload(null, passed).missionDone()) // 임무를 모르는 옛 서버: 도장도 점도 없음
        // 도장 규칙과 늘 같음
        listOf(upload(30, passed), upload(0, null), upload(null, passed)).forEach {
            assertEquals(missionStamped(it.response, it.reported), it.missionDone())
        }
    }
}
