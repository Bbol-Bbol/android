package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.ui.mission.MissionUi
import com.bbolbbol.app.ui.mission.PlaceMission
import com.bbolbbol.app.ui.mission.missionReward
import com.bbolbbol.app.ui.mission.openPoint
import com.bbolbbol.app.ui.mission.parseServerTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** [도착 완료]의 응답을 못 받고 다시 눌렀을 때(COMPLETION409) 그 인증을 되살리는 규칙 (CheckInRecovery.kt) */
class CheckInRecoveryTest {
    // 인증하기 전에 받아 둔 장소 상세: 처음 가는 곳 (300점 + 사진 보너스)
    private val firstVisit = PlaceDetail(
        placeId = 7, name = "카페 뽈뽈", category = "CAFE", categoryName = "카페", address = "서울 종로구 세종로 1-1",
        lat = 37.5796, lng = 126.977, radius = 100, kakaoPlaceUrl = "https://place.map.kakao.com/7",
        rewardPoint = 300, expectedPoint = 300, photoBonusAvailable = true,
        isHot = false, completedCount = 12, visitedBefore = false, isCompleted = false,
    )

    // 전에 와 본 곳 (절반, 사진 보너스 없음)
    private val revisit = firstVisit.copy(expectedPoint = 150, photoBonusAvailable = false, visitedBefore = true)

    // 오늘 활동 일지의 그 인증: 14:05에 인증, 사진은 아직
    private val logged = CompletionLogItem(completionId = 41, placeId = 7, earnedPoint = 300, photoUrl = null, completedAt = "2026-12-12T14:05:00")

    private val alreadyDone = ApiException("COMPLETION409", "오늘 이미 인증한 장소입니다.")
    private val network = ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")
    private val decode = ApiException("DECODE", "잠시 후 다시 시도해 주세요.")
    private val outOfRadius = ApiException("COMPLETION4001", "인증 반경 밖입니다.")
    private val noLocation = Exception("지금 위치를 찾지 못했어요. 잠시 후 다시 시도해 주세요.") // 요청을 보내지도 못함
    private val success = Result.success(CompletionResponse(completionId = 41, placeId = 7, isFirstVisit = true, earnedPoint = 300, totalPoint = 300, photoBonusPoint = 50))

    // ---------------- 거절의 종류 ----------------

    @Test
    fun onlyAlreadyCheckedInRejectionIsTreatedAsAlreadyDone() {
        assertTrue(alreadyCheckedIn(alreadyDone))
        // 사진이 이미 있다는 거절(4091)과 그 밖의 실패는 상관없음
        listOf(
            ApiException("COMPLETION4091", "이미 사진을 올렸습니다."),
            outOfRadius, network, decode,
            ApiException("HTTP409", "잠시 후 다시 시도해 주세요."),
            Exception("COMPLETION409"),
            null,
        ).forEach { e -> assertFalse(e.toString(), alreadyCheckedIn(e)) }
    }

    @Test
    fun onlyPlaceNotFoundRejectionIsHandledLikeAMissingDetail() {
        assertTrue(placeNotFound(ApiException("PLACE404", "존재하지 않는 장소")))
        listOf(
            alreadyDone,
            ApiException("COMMON404", "요청한 주소를 찾을 수 없습니다."),
            ApiException("HTTP404", "잠시 후 다시 시도해 주세요."),
            network,
            Exception("PLACE404"),
            null,
        ).forEach { e -> assertFalse(e.toString(), placeNotFound(e)) }
    }

    @Test
    fun aPlaceThatIsGoneIsExplainedInAppWordingNotTheServerText() {
        // 진행 중이 아니라서 뺄 것이 없을 때의 안내. 서버 문구("존재하지 않는 장소")를 그대로 보이지 않음
        assertEquals("기간이 끝났거나 없어진 장소예요.", rejectMessage(ApiException("PLACE404", "존재하지 않는 장소")))
        assertEquals(PLACE_GONE_MESSAGE, rejectMessage(ApiException("PLACE404", "존재하지 않는 장소")))
        // 진행 중에서 뺐을 때의 안내와 같은 말로 시작함
        assertTrue(QUEST_GONE_MESSAGE.startsWith("기간이 끝났거나 없어진 장소"))
        assertTrue(PLACE_GONE_MESSAGE.startsWith("기간이 끝났거나 없어진 장소"))
    }

    // ---------------- "보냈는데 응답을 못 받은 장소" 표시 ----------------

    @Test
    fun aCheckInIsUnansweredOnlyWhenTheAppCannotTellWhetherTheServerSavedIt() {
        assertTrue(checkInUnanswered(network)) // 끊김, 시간 초과: 서버에는 닿았을 수 있음
        assertTrue(checkInUnanswered(decode)) // 성공 응답인데 본문을 못 읽음: 서버는 저장함
        // 서버가 이유를 대며 거절함, 요청을 보내지 못함, 성공은 아님
        listOf(
            alreadyDone, outOfRadius,
            ApiException("COMPLETION4002", "정확도가 낮습니다."),
            ApiException("PLACE404", "존재하지 않는 장소"),
            ApiException("COMMON500", "잠시 후 다시 시도해 주세요."),
            ApiException("HTTP502", "잠시 후 다시 시도해 주세요."),
            noLocation,
            Exception("NETWORK"),
            null,
        ).forEach { e -> assertFalse(e.toString(), checkInUnanswered(e)) }
    }

    @Test
    fun theUnansweredMarkIsSetByALostResponseAndClearedBySuccess() {
        // 응답을 못 받으면 그 장소를 표시함 (다른 장소가 표시돼 있었어도 방금 보낸 장소로)
        assertEquals(7L, unansweredAfter(null, 7, Result.failure<Unit>(network)))
        assertEquals(7L, unansweredAfter(null, 7, Result.failure<Unit>(decode)))
        assertEquals(7L, unansweredAfter(3, 7, Result.failure<Unit>(network)))
        assertEquals(7L, unansweredAfter(7, 7, Result.failure<Unit>(network))) // 되살리려다 일지를 못 받음: 표시가 남아 다시 해 봄
        // 성공하면(되살린 것 포함) 그 장소의 표시를 지움. 다른 장소의 표시는 그대로
        assertNull(unansweredAfter(7, 7, success))
        assertNull(unansweredAfter(null, 7, success))
        assertEquals(3L, unansweredAfter(3, 7, success))
        // 그 밖의 실패는 표시를 바꾸지 않음: 앞서 보낸 요청이 저장됐는지는 여전히 모름
        for (e in listOf(outOfRadius, noLocation, alreadyDone)) {
            assertEquals(e.toString(), 7L, unansweredAfter(7, 7, Result.failure<Unit>(e)))
            assertNull(e.toString(), unansweredAfter(null, 7, Result.failure<Unit>(e)))
        }
    }

    @Test
    fun anAlreadyDoneRejectionIsRecoveredOnlyForThePlaceWhoseResponseWasLost() {
        // 이 휴대폰이 그 장소로 보낸 [도착 완료]의 응답을 못 받았음 → 그 인증을 되살림
        assertTrue(mayRecoverCheckIn(marked = 7, placeId = 7, e = alreadyDone))
        // 표시가 없음: 같은 계정의 다른 기기가 한 인증일 수 있음 → 축하하지 않고 상세만 다시 받음
        assertFalse(mayRecoverCheckIn(marked = null, placeId = 7, e = alreadyDone))
        // 다른 장소의 표시는 소용없음
        assertFalse(mayRecoverCheckIn(marked = 3, placeId = 7, e = alreadyDone))
        // "이미 인증함"이 아닌 결과는 되살릴 것이 없음
        for (e in listOf(network, outOfRadius, noLocation, null)) assertFalse(e.toString(), mayRecoverCheckIn(marked = 7, placeId = 7, e = e))
    }

    @Test
    fun theWholeLostResponseStoryRecoversOnceAndAnotherDevicesVisitNever() {
        // 1) [도착 완료] → 응답을 못 받음 → 표시  2) 다시 누름 → "이미 인증함" → 되살림  3) 되살린 성공으로 표시를 지움
        var marked = unansweredAfter(null, 7, Result.failure<Unit>(network))
        assertTrue(mayRecoverCheckIn(marked, 7, alreadyDone))
        marked = unansweredAfter(marked, 7, success)
        assertNull(marked)
        // 그 뒤에 또 "이미 인증함"이 와도(있을 수 없지만) 되살리지 않음
        assertFalse(mayRecoverCheckIn(marked, 7, alreadyDone))
        // 다른 기기가 먼저 인증해 둔 장소: 이 휴대폰은 응답을 잃은 적이 없으므로 처음 눌러 받은 "이미 인증함"은 되살리지 않음
        assertFalse(mayRecoverCheckIn(marked = null, placeId = 7, e = alreadyDone))
    }

    // ---------------- 뒤늦게 온 결과 버리기 ----------------

    @Test
    fun aSheetThatAlreadyHoldsThisPlacesCheckInDropsLaterResults() {
        val place = Place(placeId = 7, name = "카페 뽈뽈", lat = 37.5796, lng = 126.977, isHot = false, isCompleted = true, category = "CAFE")
        val done = success.getOrThrow()
        // 이 의뢰서에서 방금 성공했거나 되살린 인증이 들어가 있음 → 같은 장소의 뒤늦은 결과(같은 인증의 성공, "이미 인증함" 거절)는 버림
        assertTrue(MapUiState(selected = place, checkIn = done, celebrate = true).holdsCheckIn(7))
        // 인증 결과가 아직 없거나(처음 온 결과), 의뢰서를 닫았거나, 다른 장소의 결과면 버리지 않음
        assertFalse(MapUiState(selected = place).holdsCheckIn(7))
        assertFalse(MapUiState().holdsCheckIn(7))
        assertFalse(MapUiState(selected = place, checkIn = done).holdsCheckIn(8))
        assertFalse(MapUiState(selected = place, checkIn = done).withoutSheet().holdsCheckIn(7))
    }

    // ---------------- 활동 일지로 되살리기 ----------------

    @Test
    fun aLostFirstVisitIsRebuiltFromTodaysLogAsIfItHadJustSucceeded() {
        val done = recoveredCheckIn(firstVisit, listOf(logged))
        assertEquals(
            CompletionResponse(
                completionId = 41, placeId = 7, isFirstVisit = true, earnedPoint = 300, totalPoint = 0,
                photoBonusPoint = 50, missionBonusPoint = 30, missionDeadline = "2026-12-12T15:05", completedAt = "2026-12-12T14:05:00",
            ),
            done,
        )
        // 되살린 마감은 화면이 읽는 모양 그대로: 서버가 적은 인증 시각 + 1시간
        assertEquals(LocalDateTime.of(2026, 12, 12, 15, 5), parseServerTime(done!!.missionDeadline))
        // 축하 창이 서버 응답을 받았을 때와 같은 글이 됨
        assertEquals(
            listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요.", "임무까지 해내면 30점을 더 받아요."),
            celebrationLines(done, missionPoint = 30),
        )
    }

    @Test
    fun aLostRevisitKeepsItsHalfPointsAndHasNoPhotoBonus() {
        val done = recoveredCheckIn(revisit, listOf(logged.copy(earnedPoint = 150)))!!
        assertFalse(done.isFirstVisit)
        assertEquals(150, done.earnedPoint)
        assertEquals(0, done.photoBonusPoint)
        // 임무 보너스는 재방문도 받음
        assertEquals(30, done.missionBonusPoint)
        assertEquals(listOf("재방문 150점을 받았어요!", "임무 사진을 올리면 30점을 더 받아요."), celebrationLines(done, missionPoint = 30))
    }

    @Test
    fun theRebuiltCheckInOpensTheMissionBonusUntilItsDeadline() {
        val done = recoveredCheckIn(firstVisit, listOf(logged))!!
        // 의뢰서가 하는 것처럼 되살린 마감을 임무 상태에 넣음 (MapViewModel.checkIn)
        val mission = MissionUi(current = PlaceMission("CAFE_DRINK", "음료 한 잔 찍기", "음료", setOf("cup")), deadline = parseServerTime(done.missionDeadline))
        assertEquals(30, missionReward(mission, done, photo = null, completedToday = true, now = LocalDateTime.of(2026, 12, 12, 14, 5, 20)).openPoint())
        assertEquals(0, missionReward(mission, done, photo = null, completedToday = true, now = LocalDateTime.of(2026, 12, 12, 15, 5, 1)).openPoint())
    }

    @Test
    fun theVisitOfThisPlaceIsPickedAmongTodaysVisits() {
        val others = listOf(
            CompletionLogItem(completionId = 39, placeId = 3, earnedPoint = 300, completedAt = "2026-12-12T10:00:00"),
            CompletionLogItem(completionId = 40, placeId = 5, earnedPoint = 300, photoUrl = "/files/40.jpg", completedAt = "2026-12-12T11:00:00"),
        )
        assertEquals(41L, recoveredCheckIn(firstVisit, others + logged)?.completionId)
        // 이 장소의 오늘 인증이 일지에 없으면 되살리지 않음
        assertNull(recoveredCheckIn(firstVisit, others))
        assertNull(recoveredCheckIn(firstVisit, emptyList()))
    }

    @Test
    fun aVisitThatDoesNotMatchTheOneJustSentIsNotRebuilt() {
        // 사진이 이미 올라가 있음: 다른 기기에서 끝낸 인증 (점수에 보너스가 섞여 있음)
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(photoUrl = "/files/41.jpg", earnedPoint = 350))))
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(photoUrl = "/files/41.jpg"))))
        // 받은 점수가 인증 전 상세의 "지금 인증하면 받을 점수"와 다름: 받아 둔 상세가 그 인증 전의 값이 아님
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(earnedPoint = 150))))
        assertNull(recoveredCheckIn(revisit, listOf(logged)))
        // 받아 둔 상세가 이미 "오늘 인증함"
        assertNull(recoveredCheckIn(firstVisit.copy(isCompleted = true, visitedBefore = true), listOf(logged)))
        // 인증 시각을 못 읽음 (비었거나 모양이 다름): 임무 보너스 마감을 채울 수 없음
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = ""))))
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = "12/12 14:05"))))
    }

    @Test
    fun rebuildingDoesNotDependOnThePhonesClock() {
        // 방금 한 인증인지는 "응답을 못 받은 [도착 완료]" 표시로 가리고(mayRecoverCheckIn), 휴대폰 시계와 서버가 적은 인증 시각은 견주지 않음.
        // 서버 시각이 휴대폰보다 한참 앞서거나 뒤서 보여도 되살린 값은 서버가 적은 시각만 따름
        for (at in listOf("2020-01-01T00:00:00", "2099-12-31T23:59:59")) {
            val done = recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = at)))!!
            assertEquals(at, done.completedAt)
            assertEquals(parseServerTime(at)!!.plusHours(1), parseServerTime(done.missionDeadline))
        }
    }

    @Test
    fun aServerTimeWithFractionalSecondsIsRead() {
        val done = recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = "2026-12-12T14:05:00.123456")))!!
        assertEquals(LocalDateTime.of(2026, 12, 12, 15, 5, 0, 123_456_000), parseServerTime(done.missionDeadline))
    }
}
