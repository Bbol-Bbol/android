package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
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
    private val justAfter = LocalDateTime.of(2026, 12, 12, 14, 5, 20) // 응답을 못 받고 20초 뒤에 다시 누름

    @Test
    fun onlyAlreadyCheckedInRejectionStartsTheRecovery() {
        assertTrue(alreadyCheckedIn(ApiException("COMPLETION409", "오늘 이미 인증한 장소입니다.")))
        // 사진이 이미 있다는 거절(4091)과 그 밖의 실패는 되살리기와 상관없음
        listOf(
            ApiException("COMPLETION4091", "이미 사진을 올렸습니다."),
            ApiException("COMPLETION4001", "인증 반경 밖입니다."),
            ApiException("NETWORK", "인터넷 연결을 확인해 주세요."),
            ApiException("DECODE", "잠시 후 다시 시도해 주세요."),
            ApiException("HTTP409", "잠시 후 다시 시도해 주세요."),
            Exception("COMPLETION409"),
            null,
        ).forEach { e -> assertFalse(e.toString(), alreadyCheckedIn(e)) }
    }

    @Test
    fun onlyPlaceNotFoundRejectionIsHandledLikeAMissingDetail() {
        assertTrue(placeNotFound(ApiException("PLACE404", "장소를 찾을 수 없습니다.")))
        listOf(
            ApiException("COMPLETION409", "오늘 이미 인증한 장소입니다."),
            ApiException("COMMON404", "요청한 주소를 찾을 수 없습니다."),
            ApiException("HTTP404", "잠시 후 다시 시도해 주세요."),
            ApiException("NETWORK", "인터넷 연결을 확인해 주세요."),
            Exception("PLACE404"),
            null,
        ).forEach { e -> assertFalse(e.toString(), placeNotFound(e)) }
    }

    @Test
    fun aLostFirstVisitIsRebuiltFromTodaysLogAsIfItHadJustSucceeded() {
        val done = recoveredCheckIn(firstVisit, listOf(logged), justAfter)
        assertEquals(
            CompletionResponse(
                completionId = 41, placeId = 7, isFirstVisit = true, earnedPoint = 300, totalPoint = 0,
                photoBonusPoint = 50, missionBonusPoint = 30, missionDeadline = "2026-12-12T15:05", completedAt = "2026-12-12T14:05:00",
            ),
            done,
        )
        // 되살린 마감은 화면이 읽는 모양 그대로: 인증 + 1시간
        assertEquals(LocalDateTime.of(2026, 12, 12, 15, 5), parseServerTime(done!!.missionDeadline))
        // 축하 창이 서버 응답을 받았을 때와 같은 글이 됨
        assertEquals(
            listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요.", "임무까지 해내면 30점을 더 받아요."),
            celebrationLines(done, missionPoint = 30),
        )
    }

    @Test
    fun aLostRevisitKeepsItsHalfPointsAndHasNoPhotoBonus() {
        val done = recoveredCheckIn(revisit, listOf(logged.copy(earnedPoint = 150)), justAfter)!!
        assertFalse(done.isFirstVisit)
        assertEquals(150, done.earnedPoint)
        assertEquals(0, done.photoBonusPoint)
        // 임무 보너스는 재방문도 받음
        assertEquals(30, done.missionBonusPoint)
        assertEquals(listOf("재방문 150점을 받았어요!", "임무 사진을 올리면 30점을 더 받아요."), celebrationLines(done, missionPoint = 30))
    }

    @Test
    fun theRebuiltCheckInOpensTheMissionBonusUntilItsDeadline() {
        val done = recoveredCheckIn(firstVisit, listOf(logged), justAfter)!!
        // 의뢰서가 하는 것처럼 되살린 마감을 임무 상태에 넣음 (MapViewModel.checkIn)
        val mission = MissionUi(current = PlaceMission("CAFE_DRINK", "음료 한 잔 찍기", "음료", setOf("cup")), deadline = parseServerTime(done.missionDeadline))
        assertEquals(30, missionReward(mission, done, photo = null, completedToday = true, now = justAfter).openPoint())
        assertEquals(0, missionReward(mission, done, photo = null, completedToday = true, now = LocalDateTime.of(2026, 12, 12, 15, 5, 1)).openPoint())
    }

    @Test
    fun theVisitOfThisPlaceIsPickedAmongTodaysVisits() {
        val others = listOf(
            CompletionLogItem(completionId = 39, placeId = 3, earnedPoint = 300, completedAt = "2026-12-12T10:00:00"),
            CompletionLogItem(completionId = 40, placeId = 5, earnedPoint = 300, photoUrl = "/files/40.jpg", completedAt = "2026-12-12T11:00:00"),
        )
        assertEquals(41L, recoveredCheckIn(firstVisit, others + logged, justAfter)?.completionId)
        // 이 장소의 오늘 인증이 일지에 없으면 되살리지 않음
        assertNull(recoveredCheckIn(firstVisit, others, justAfter))
        assertNull(recoveredCheckIn(firstVisit, emptyList(), justAfter))
    }

    @Test
    fun aVisitThatCannotBeTheOneJustSentIsNotRebuilt() {
        // 사진이 이미 올라가 있음: 다른 기기에서 끝낸 인증 (점수에 보너스가 섞여 있음)
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(photoUrl = "/files/41.jpg", earnedPoint = 350)), justAfter))
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(photoUrl = "/files/41.jpg")), justAfter))
        // 받은 점수가 인증 전 상세의 "지금 인증하면 받을 점수"와 다름: 받아 둔 상세가 그 인증 전의 값이 아님
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(earnedPoint = 150)), justAfter))
        assertNull(recoveredCheckIn(revisit, listOf(logged), justAfter))
        // 받아 둔 상세가 이미 "오늘 인증함"
        assertNull(recoveredCheckIn(firstVisit.copy(isCompleted = true, visitedBefore = true), listOf(logged), justAfter))
        // 인증 시각을 못 읽음 (비었거나 모양이 다름)
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = "")), justAfter))
        assertNull(recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = "12/12 14:05")), justAfter))
    }

    @Test
    fun aVisitOlderThanAnHourIsNotCelebratedAgain() {
        // 마감(인증 + 1시간) 정각까지는 되살림 (서버가 보너스를 받아 주는 때와 같게)
        assertEquals(41L, recoveredCheckIn(firstVisit, listOf(logged), LocalDateTime.of(2026, 12, 12, 15, 5, 0))?.completionId)
        // 그 뒤는 한참 전에 한 인증: 축하하지 않고 상세를 다시 받아 조용히 보임
        assertNull(recoveredCheckIn(firstVisit, listOf(logged), LocalDateTime.of(2026, 12, 12, 15, 5, 1)))
        assertNull(recoveredCheckIn(firstVisit, listOf(logged), LocalDateTime.of(2026, 12, 12, 20, 0, 0)))
    }

    @Test
    fun aServerTimeWithFractionalSecondsIsRead() {
        val done = recoveredCheckIn(firstVisit, listOf(logged.copy(completedAt = "2026-12-12T14:05:00.123456")), justAfter)!!
        assertEquals(LocalDateTime.of(2026, 12, 12, 15, 5, 0, 123_456_000), parseServerTime(done.missionDeadline))
    }
}
