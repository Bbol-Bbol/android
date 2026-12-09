package com.bbolbbol.app.ui.map

import androidx.compose.ui.graphics.toArgb
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.mission.MissionReport
import com.bbolbbol.app.ui.mission.MissionUi
import com.bbolbbol.app.ui.mission.PhotoUpload
import com.bbolbbol.app.ui.theme.QuestDoneGray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 지도 핀의 모양 규칙 (MapPin.kt): 장소 상태 → 핀 모양과 스타일 이름, 말풍선이 붙은 핀의 크기,
 * 오늘 사진 임무까지 해낸 장소 모으기 (활동 일지, 방금 올린 사진)와 그것을 화면 상태에 남기는 것 (MapScreen.kt의 withMissionDone)
 */
class MapPinTest {
    private val cafeColor = 0xFFB07A56.toInt()
    private val day = LocalDate.of(2026, 12, 10)

    private fun place(id: Long = 1, hot: Boolean = false, completed: Boolean = false) =
        Place(placeId = id, name = "뽈뽈 카페", lat = 37.57, lng = 126.97, isHot = hot, isCompleted = completed, category = "CAFE")

    private fun look(place: Place, accepted: Boolean = false, missionDone: Boolean = false) =
        pinLook(place, accepted = accepted, missionDone = missionDone, categoryColor = cafeColor)

    // ---------------- 장소 상태 → 핀 모양 ----------------

    @Test
    fun aPlainPinIsTheCategoryColorWithNothingAdded() {
        assertEquals(PinLook(color = cafeColor), look(place()))
        assertEquals(1f, look(place()).scale)
        // 뽈뽈 추천: 노란 점
        assertEquals(PinLook(color = cafeColor, hot = true), look(place(hot = true)))
        // 수락하지 않은 곳은 임무 기록이 있어도(어제 한 곳 등) 오늘 완료 전이면 점을 붙이지 않음
        assertEquals(PinLook(color = cafeColor), look(place(), missionDone = true))
    }

    @Test
    fun anInProgressPinIsBiggerAndCarriesTheAlertBubble() {
        val pin = look(place(hot = true), accepted = true)
        assertEquals(PinLook(color = cafeColor, inProgress = true, hot = true), pin)
        assertEquals(1.3f, pin.scale)
        // 말풍선은 진행 중인 핀에만: 그림 크기가 말풍선만큼 커짐 (pinBitmap이 look.inProgress로 pinSize를 부름)
        assertTrue(pinSize(pin.scale, alert = pin.inProgress).headTop > 0f)
    }

    @Test
    fun aPinCompletedTodayIsGrayAndNeverInProgressOrHot() {
        // 수락한 채 오늘 인증한 곳(다른 기기에서 완료 등), 추천 장소여도: 회색 체크 핀. 말풍선과 노란 점이 없음
        val pin = look(place(hot = true, completed = true), accepted = true)
        assertEquals(PinLook(color = QuestDoneGray.toArgb(), completed = true), pin)
        assertEquals(0xFFB4B1C8.toInt(), pin.color) // 의뢰서의 "오늘 완료" 칩과 같은 회색
        assertEquals(1f, pin.scale)
        // 사진 임무까지 해낸 곳: 보라 점
        assertTrue(look(place(completed = true), missionDone = true).missionDone)
        assertFalse(pin.missionDone)
    }

    @Test
    fun everyStateThatChangesThePictureHasItsOwnStyleId() {
        // 같은 이름이면 카카오맵이 만들어 둔 그림을 다시 씀 → 그림이 다른 핀은 이름도 달라야 함
        val looks = listOf(
            look(place()),
            look(place(hot = true)),
            look(place(), accepted = true),
            look(place(hot = true), accepted = true),
            look(place(completed = true)),
            look(place(completed = true), missionDone = true),
            pinLook(place(), accepted = false, missionDone = false, categoryColor = 0xFF4CB782.toInt()), // 다른 카테고리
        )
        assertEquals(looks.size, looks.map { it.styleId }.toSet().size)
        // 같은 모양이면 같은 이름 (장소가 달라도 그림을 한 번만 만듦)
        assertEquals(look(place(id = 1)).styleId, look(place(id = 2)).styleId)
        assertEquals(
            look(place(id = 1, completed = true), missionDone = true).styleId,
            look(place(id = 2, completed = true), missionDone = true).styleId,
        )
    }

    @Test
    fun overlappingNamesKeepInProgressThenHotThenPlainThenCompleted() {
        val inProgress = look(place(), accepted = true).nameRank
        val hot = look(place(hot = true)).nameRank
        val plain = look(place()).nameRank
        val completed = look(place(hot = true, completed = true), missionDone = true).nameRank
        assertTrue(inProgress > hot && hot > plain && plain > completed)
    }

    // ---------------- 핀 그림의 크기 ----------------

    @Test
    fun theAlertBubbleOnlyAddsHeightAboveThePinSoTheTipStaysAtTheBottomCenter() {
        val plain = pinSize(density = 3f, alert = false)
        assertEquals(PinSize(r = 45f, headTop = 0f, height = 114f), plain) // 머리 반지름 15dp, 높이 38dp
        val alert = pinSize(density = 3f, alert = true)
        // 폭은 그대로(가운데가 그대로), 높이는 말풍선(동그라미 지름 + 꼬리)만큼만 늘어남 → 끝이 그림 맨 아래 가운데 = anchor(0.5, 1) 그대로
        assertEquals(plain.width, alert.width)
        assertEquals(45f * (2 * ALERT_RADIUS + ALERT_TAIL), alert.headTop, 0.001f)
        assertEquals(plain.height + alert.headTop, alert.height, 0.001f)
        // 말풍선 동그라미는 머리 위에 통째로 올라가 있고(머리를 가리지 않음) 핀 폭 안에 들어감
        assertTrue(2 * ALERT_RADIUS * alert.r <= alert.headTop)
        assertTrue(ALERT_RADIUS < 1f)
    }

    // ---------------- 오늘 사진 임무까지 해낸 장소 ----------------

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
        )
        assertEquals(setOf(10L, 11L), missionPassedPlaces(log))
        // 임무를 모르는 옛 서버: 칸이 없어서(null) 아무 장소도 없음
        assertEquals(emptySet<Long>(), missionPassedPlaces(listOf(logItem(1, placeId = 10), logItem(2, placeId = 11))))
        assertEquals(emptySet<Long>(), missionPassedPlaces(emptyList()))
    }

    @Test
    fun anUploadCountsOnlyWhenItWouldAlsoGetTheMissionStamp() {
        fun upload(missionBonusPoint: Int?, reported: MissionReport?) =
            PhotoUpload(PhotoUploadResponse(completionId = 41, bonusPoint = 50, totalPoint = 1380, missionBonusPoint = missionBonusPoint), reported)
        val passed = MissionReport("CAFE_DRINK", passed = true)
        assertTrue(upload(30, passed).missionDone())
        assertTrue(upload(0, passed).missionDone()) // 통과했지만 시간이 지나 0점: 임무는 해냄
        assertFalse(upload(0, MissionReport("CAFE_DRINK", passed = false)).missionDone()) // 불통과로 그냥 올림
        assertFalse(upload(0, null).missionDone()) // 임무 없이 올림 (판정 못 함, 판정 없는 임무)
        assertFalse(upload(null, passed).missionDone()) // 임무를 모르는 옛 서버: 도장도 점도 없음
    }

    @Test
    fun missionDonePlacesAreKeptPerDayAndOnlyGrow() {
        val empty = MissionDonePlaces()
        assertEquals(emptySet<Long>(), empty.on(day))
        assertSame(empty, empty.adding(day, emptyList())) // 오늘 해낸 임무가 없으면 그대로
        val one = empty.adding(day, listOf(10L))
        assertEquals(setOf(10L), one.on(day))
        // 더하기만 함: 늦게 도착한 옛 활동 일지(방금 올린 것이 아직 없음)가 와도 지워지지 않음
        val two = one.adding(day, listOf(11L))
        assertEquals(setOf(10L, 11L), two.on(day))
        assertEquals(setOf(10L, 11L), two.adding(day, emptyList()).on(day))
        // 바뀐 것이 없으면 같은 값을 그대로 돌려줌 (지도 핀을 다시 그리지 않게)
        assertSame(two, two.adding(day, listOf(10L)))
        assertSame(two, two.adding(day, emptyList()))
        // 자정이 지나면 어제 것은 쓰지 않고, 새로 더하면 그날 것만 남음
        val tomorrow = day.plusDays(1)
        assertEquals(emptySet<Long>(), two.on(tomorrow))
        assertEquals(setOf(12L), two.adding(tomorrow, listOf(12L)).on(tomorrow))
        assertEquals(emptySet<Long>(), two.adding(tomorrow, listOf(12L)).on(day))
    }

    @Test
    fun missionDonePlacesStayOnTheMapWhenTheSheetCloses() {
        val place = place(id = 7, completed = true)
        val open = MapUiState(places = listOf(place), selected = place, photoFor = 41, mission = MissionUi())
        val marked = open.withMissionDone(day, listOf(7L))
        assertEquals(setOf(7L), marked.missionDone.on(day))
        assertEquals(place, marked.selected) // 시트는 건드리지 않음
        // 시트를 닫거나 다른 장소를 열어도 핀의 점은 남음
        assertEquals(setOf(7L), marked.withoutSheet().missionDone.on(day))
        // 이미 들어 있는 장소면 상태가 그대로 (같은 객체) → 화면을 다시 그리지 않음
        assertSame(marked, marked.withMissionDone(day, listOf(7L)))
        assertNotEquals(marked, marked.withMissionDone(day, listOf(8L)))
        // 그 장소의 핀: 회색 체크 + 보라 점
        val pin = pinLook(place, accepted = false, missionDone = 7L in marked.missionDone.on(day), categoryColor = cafeColor)
        assertEquals(PinLook(color = QuestDoneGray.toArgb(), completed = true, missionDone = true), pin)
    }
}
