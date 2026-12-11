package com.bbolbbol.app.ui.map

import androidx.compose.ui.graphics.toArgb
import com.bbolbbol.app.data.MissionDonePlaces
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.theme.QuestDoneGray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 지도 핀의 모양 규칙 (MapPin.kt): 장소 상태 → 핀 모양과 스타일 이름, 말풍선이 붙은 핀의 크기.
 * 오늘 사진 임무까지 해낸 장소를 모으는 규칙은 data/MissionDoneStoreTest와 ui/mission/QuestMissionTest가 봄
 */
class MapPinTest {
    private val cafeColor = 0xFFB07A56.toInt()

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
    fun aCompletedPinGetsTheMissionDotFromTodaysMissionDonePlaces() {
        val day = LocalDate.of(2026, 12, 10)
        val done = MissionDonePlaces().withServer(day, listOf(7L))
        fun pin(id: Long, on: LocalDate) =
            pinLook(place(id = id, completed = true), accepted = false, missionDone = id in done.on(on), categoryColor = cafeColor)
        assertEquals(PinLook(color = QuestDoneGray.toArgb(), completed = true, missionDone = true), pin(7, day))
        assertFalse(pin(8, day).missionDone) // 인증만 하고 임무는 안 한 곳
        assertFalse(pin(7, day.plusDays(1)).missionDone) // 자정이 지나면 어제 임무로는 점을 붙이지 않음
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

    @Test
    fun theInProgressPinHeightIsTheDrawnBitmapHeightInDp() {
        // 진행 중인 핀 = 1.3배 + 말풍선. 화면 밀도 1(= dp)로 잰 그림 높이: 핀 49.4dp + 말풍선 24.2dp
        val drawn = look(place(), accepted = true)
        assertEquals(pinSize(drawn.scale, alert = drawn.inProgress).height, IN_PROGRESS_PIN_HEIGHT_DP, 0.001f)
        assertEquals(73.58f, IN_PROGRESS_PIN_HEIGHT_DP, 0.01f)
        // 화면 밀도가 달라도 dp로는 같은 높이 (그림은 밀도를 곱해 그림)
        assertEquals(IN_PROGRESS_PIN_HEIGHT_DP * 3f, pinSize(drawn.scale * 3f, alert = true).height, 0.01f)
    }

    @Test
    fun thePlainPinHeightIsTheDrawnBitmapHeightForEveryPinWithoutTheBubble() {
        // 진행 전, 추천, 오늘 완료, 사진 임무 완료: 모두 말풍선 없는 1배 핀이라 그림 높이가 같음 (점은 그림 안에 그림)
        val plainLooks = listOf(look(place()), look(place(hot = true)), look(place(completed = true)), look(place(completed = true), missionDone = true))
        for (drawn in plainLooks) {
            assertEquals(pinSize(drawn.scale, alert = drawn.inProgress).height, PLAIN_PIN_HEIGHT_DP, 0.001f)
        }
        assertEquals(38f, PLAIN_PIN_HEIGHT_DP, 0.001f)
        assertEquals(PLAIN_PIN_HEIGHT_DP * 3f, pinSize(3f, alert = false).height, 0.001f)
    }
}
