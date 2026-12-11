package com.bbolbbol.app.ui.map

import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 의뢰서가 뜰 때 그 장소의 핀을 의뢰서 위쪽 틈으로 올리는 계산을 확인함 (ScrollPinLift.kt의 liftPin, pinLift, shifted, MapScreen.kt의 leftSearchedSpot).
 * 틈 = 지도 위쪽 줄(카테고리 버튼)의 아래 끝 ~ 다 펼쳐진 의뢰서 윗막대의 위 끝. 핀은 뾰족한 아래 끝이 좌표에 오고 그림은 그 위로 솟음.
 * 지도를 실제로 옮기는 일(MapScreen.kt)은 화면이 있어야 해서 여기서 보지 않음
 */
class ScrollPinLiftTest {
    private val density = 2f // 화면 배율 2 (720 x 1600 화면 = 360 x 800dp)
    private val margin = PIN_SLOT_MARGIN_DP * density // 4px
    private val plain = PLAIN_PIN_HEIGHT_DP * density // 보통 핀 76px
    private val tall = IN_PROGRESS_PIN_HEIGHT_DP * density // 진행 중인 핀("!" 말풍선까지) 약 147px
    private val slotTop = 120f // 위쪽 줄의 아래 끝 (60dp)
    private val centerY = 664f // 지도 화면(1328px)의 한가운데: 목록에서 연 장소의 핀이 있는 자리
    private val eps = 0.01f

    private val notAccepted = liftPin(inProgress = false, completedToday = false)
    private val inProgress = liftPin(inProgress = true, completedToday = false)
    private val completed = liftPin(inProgress = false, completedToday = true)

    /** pinLift를 dp로 받은 핀 높이(LiftPin)로 부름. 돌려주는 값 = 핀을 세로로 옮길 거리(px), 안 옮기면 null */
    private fun lift(slotBottom: Float, pin: LiftPin, pinY: Float = centerY, top: Float = slotTop): Float? =
        pinLift(top, slotBottom, pin.now * density, pin.room * density, pinY, margin)

    // ---------------- 핀이 차지하는 높이 ----------------

    @Test
    fun aPinNotCompletedTodayReservesRoomForTheAlertBubble() {
        // 수락 전: 지금은 보통 핀이지만, 의뢰서에서 [퀘스트 수락]을 누르면 커지고 말풍선이 붙으므로 그 높이를 잡아 둠
        assertEquals(LiftPin(now = PLAIN_PIN_HEIGHT_DP, room = IN_PROGRESS_PIN_HEIGHT_DP), notAccepted)
        // 진행 중: 이미 말풍선까지 그려져 있음
        assertEquals(LiftPin(now = IN_PROGRESS_PIN_HEIGHT_DP, room = IN_PROGRESS_PIN_HEIGHT_DP), inProgress)
        // 오늘 인증한 곳(회색 핀): 더 커질 일이 없음
        assertEquals(LiftPin(now = PLAIN_PIN_HEIGHT_DP, room = PLAIN_PIN_HEIGHT_DP), completed)
        assertEquals(38f, PLAIN_PIN_HEIGHT_DP, eps)
        assertTrue(IN_PROGRESS_PIN_HEIGHT_DP > PLAIN_PIN_HEIGHT_DP)
    }

    // ---------------- 틈이 넉넉할 때: 어디에 두나 ----------------

    @Test
    fun aHiddenPinGoesUpIntoTheMiddleOfTheGap() {
        // 틈 120 ~ 320px (100dp). 의뢰서 뒤(화면 한가운데)에 있던 진행 중인 핀: 말풍선까지 그림 전체가 틈의 가운데에 옴
        val dy = lift(slotBottom = 320f, pin = inProgress)!!
        assertTrue(dy < 0f) // 위로 올라감
        val tip = centerY + dy
        val pinTop = tip - tall
        assertEquals(pinTop - slotTop, 320f - tip, eps) // 그림 위의 빈 곳 = 아래의 빈 곳
        assertTrue(pinTop >= slotTop + margin && tip <= 320f - margin) // 위쪽 줄에도 막대에도 걸리지 않음
    }

    @Test
    fun aPlainPinSitsWhereTheAlertBubbleWouldStillFit() {
        // 수락 전인 보통 핀: 진행 중인 핀과 같은 자리에 끝이 옴 → 가운데보다 조금 아래. 수락해서 말풍선이 붙어도 위쪽 줄에 걸리지 않음
        val dy = lift(slotBottom = 320f, pin = notAccepted)!!
        assertEquals(lift(slotBottom = 320f, pin = inProgress)!!, dy, eps)
        val tip = centerY + dy
        assertTrue(tip <= 320f - margin) // 핀 끝이 막대 위에
        assertTrue(tip - plain >= slotTop + margin) // 지금 핀이 온전히 보이고
        assertTrue(tip - tall >= slotTop + margin) // 수락한 뒤의 큰 핀과 말풍선도 온전히 보임
    }

    @Test
    fun aCompletedPinIsCentredOnItsOwnHeight() {
        // 오늘 인증한 곳의 회색 핀은 커질 일이 없어서 지금 그림을 틈의 한가운데에 둠
        val tip = centerY + lift(slotBottom = 320f, pin = completed)!!
        assertEquals((tip - plain) - slotTop, 320f - tip, eps)
        assertEquals(258f, tip, eps) // (124 + 316 + 76) / 2
    }

    @Test
    fun whenOnlyThePlainPinFitsItIsCentredWithoutTheReservedRoom() {
        // 틈 120 ~ 220px (50dp): 보통 핀(38dp)은 들어가지만 말풍선까지(약 74dp)는 안 됨 → 지금 핀만 틈의 가운데에
        val tip = centerY + lift(slotBottom = 220f, pin = notAccepted)!!
        assertEquals(208f, tip, eps) // (124 + 216 + 76) / 2
        assertEquals((tip - plain) - slotTop, 220f - tip, eps)
        // 같은 틈에 진행 중인 핀은 온전히 안 들어감 → 옮기지 않음
        assertNull(lift(slotBottom = 220f, pin = inProgress))
    }

    // ---------------- 틈이 모자라면 옮기지 않음 ----------------

    @Test
    fun theMapStaysWhenThePinDoesNotFitWhole() {
        // 틈 120 ~ 190px (35dp): 보통 핀(38dp)도 안 들어감 → 반쯤 가려진 자리로 옮기지 않고 그대로 둠
        assertNull(lift(slotBottom = 190f, pin = notAccepted))
        assertNull(lift(slotBottom = 190f, pin = completed))
        // 딱 들어가는 틈(핀 76px + 위아래 여유 4px씩)이면 옮기고, 1px이라도 모자라면 안 옮김
        val exact = slotTop + margin + plain + margin
        assertEquals(exact - margin, centerY + lift(slotBottom = exact, pin = completed)!!, eps) // 핀 끝이 막대 바로 위(여유만 남김)
        assertNull(lift(slotBottom = exact - 1f, pin = completed))
        // 의뢰서가 화면보다 길면 윗막대가 위쪽 줄보다 위에 있어 틈이 없음 (윗막대의 위 끝 = 칸의 여백 32px뿐)
        assertNull(lift(slotBottom = 32f, pin = notAccepted))
        assertNull(lift(slotBottom = slotTop, pin = completed))
    }

    // ---------------- 이미 틈 안에 보이면 옮기지 않음 ----------------

    @Test
    fun aPinAlreadyWholeInsideTheGapIsLeftAlone() {
        // 지도에서 누른 핀이 벌써 위쪽 줄과 윗막대 사이에 온전히 보임 (가운데가 아니어도 됨)
        assertNull(lift(slotBottom = 320f, pin = notAccepted, pinY = 250f))
        assertNull(lift(slotBottom = 320f, pin = inProgress, pinY = 300f))
        // 경계: 핀 끝이 아래 여유선(316)에, 그림 위 끝이 위 여유선(124)에 딱 닿아도 안에 있는 것
        assertNull(lift(slotBottom = 320f, pin = completed, pinY = 316f))
        assertNull(lift(slotBottom = 320f, pin = completed, pinY = 124f + plain))
        // 1px이라도 걸리면 틈 안으로 옮김: 막대 쪽에 걸리면 위로, 위쪽 줄에 걸리면 아래로
        assertTrue(lift(slotBottom = 320f, pin = completed, pinY = 317f)!! < 0f)
        assertTrue(lift(slotBottom = 320f, pin = completed, pinY = 123f + plain)!! > 0f)
    }

    @Test
    fun aPinUnderTheTopRowComesDownIntoTheGap() {
        // 위쪽 줄(카테고리 버튼)에 가려 있던 핀: 아래로 내려옴
        val dy = lift(slotBottom = 320f, pin = completed, pinY = 90f)!!
        assertTrue(dy > 0f)
        assertEquals(258f, 90f + dy, eps) // 한가운데에서 올라온 핀과 같은 자리
    }

    @Test
    fun afterTheLiftThePinIsInsideSoReopeningDoesNotMoveAgain() {
        // 옮긴 자리에서 같은 의뢰서를 다시 열면(닫을 때 지도를 되돌리지 않음) 핀이 이미 틈 안에 있어서 또 옮기지 않음
        for (pin in listOf(notAccepted, inProgress, completed)) {
            for (bottom in listOf(220f, 280f, 320f, 500f)) {
                val dy = lift(slotBottom = bottom, pin = pin) ?: continue
                assertNull(lift(slotBottom = bottom, pin = pin, pinY = centerY + dy))
            }
        }
    }

    // ---------------- 의뢰서 크기와 화면 크기 (scrollRodTop과 이어서) ----------------

    @Test
    fun aLongScrollOnASmallScreenLeavesNoRoomButATallScreenDoes() {
        // 예시 값(추정): 수락 전 장소의 의뢰서 약 526dp, 위쪽 줄(카테고리 버튼만)의 아래 끝 60dp
        // 작은 화면: 지도 화면 664dp(360 x 800dp 휴대폰, 화면 배율 2) → 윗막대의 위 끝 85dp, 틈 25dp → 보통 핀(38dp)도 안 들어가서 옮기지 않음
        val smallRod = scrollRodTop(rootHeight = 1328, panelHeight = 1052, edge = 32f)
        assertEquals(170f, smallRod, eps)
        assertNull(pinLift(120f, smallRod, plain, tall, pinY = 664f, margin = margin))
        // 긴 화면: 지도 화면 787dp(412 x 915dp, 화면 배율 2.625) → 윗막대의 위 끝 약 146dp, 틈 약 86dp → 말풍선까지 들어가서 옮김
        val d = 2.625f
        val tallRod = scrollRodTop(rootHeight = 2066, panelHeight = 1381, edge = 16 * d)
        val dy = pinLift(60 * d, tallRod, PLAIN_PIN_HEIGHT_DP * d, IN_PROGRESS_PIN_HEIGHT_DP * d, pinY = 1033f, margin = PIN_SLOT_MARGIN_DP * d)
        assertNotNull(dy)
        val tip = 1033f + dy!!
        assertTrue(tip - IN_PROGRESS_PIN_HEIGHT_DP * d >= 60 * d && tip <= tallRod)
    }

    // ---------------- [이 지역 재검색]: 의뢰서 때문에 옮긴 것은 사용자가 옮긴 것으로 치지 않음 ----------------

    @Test
    fun shiftingTheSearchedSpotWithTheMapKeepsTheResearchButtonAsItWas() {
        val searched = GeoPoint(37.5796, 126.9770) // 마지막으로 검색한 자리
        val south = 0.003 // 의뢰서 때문에 지도 한가운데를 남쪽으로 약 330m 옮김 (축소해 둔 지도)
        fun lifted(center: GeoPoint) = center.shifted(-south, 0.0)
        // 검색한 자리를 그대로 두면 이 이동만으로 [이 지역 재검색]이 뜸
        assertTrue(needsResearch(searched, lifted(searched)))
        // 같이 옮기면: 검색한 자리 그대로 보고 있었으면 안 뜨고
        val shifted = searched.shifted(-south, 0.0)
        assertEquals(GeoPoint(37.5766, 126.9770).lat, shifted.lat, 1e-9)
        assertEquals(126.9770, shifted.lng, 1e-9)
        assertFalse(needsResearch(shifted, lifted(searched)))
        // 사용자가 조금(약 156m) 옮겨 둔 상태였으면 그 거리 그대로라 여전히 안 뜨고
        val nudged = GeoPoint(37.5810, 126.9770)
        assertFalse(needsResearch(searched, nudged))
        assertFalse(needsResearch(shifted, lifted(nudged)))
        assertEquals(distanceMeters(searched, nudged), distanceMeters(shifted, lifted(nudged)), 0.5)
        // 이미 떠 있을 만큼(약 267m) 옮겨 둔 상태였으면 그대로 떠 있음
        val moved = GeoPoint(37.5820, 126.9770)
        assertTrue(needsResearch(searched, moved))
        assertTrue(needsResearch(shifted, lifted(moved)))
    }

    @Test
    fun aMoveThatEndsWhileTheScrollIsOpenIsNotCountedAsLeavingTheSearchedSpot() {
        // 목록에서 열 때: 장소를 한가운데로 옮기고(검색한 자리 = 장소) 곧바로 핀을 올림 (검색한 자리도 같이 남쪽으로 약 330m)
        val place = GeoPoint(37.5796, 126.9770)
        val shifted = place.shifted(-0.003, 0.0)
        // 첫 이동(한가운데로)의 "끝남" 알림이 둘째 이동을 시작한 뒤에 늦게 오면, 옮겨 둔 검색한 자리에서 약 330m 떨어진 것으로 보임
        assertTrue(needsResearch(shifted, place))
        // 의뢰서가 떠 있는 동안이라 벗어난 것으로 치지 않음 → [이 지역 재검색]이 뜨지 않음
        assertFalse(leftSearchedSpot(shifted, place, sheetOpen = true))
        // 둘째 이동(핀 올리기)이 끝났을 때도 마찬가지
        assertFalse(leftSearchedSpot(shifted, shifted, sheetOpen = true))
        // 의뢰서를 닫은 뒤에는 예전처럼 따짐: 올려 둔 자리에서 조금(약 156m) 움직이면 안 뜨고, 많이(약 267m) 움직이면 뜸
        assertFalse(leftSearchedSpot(shifted, shifted.shifted(0.0014, 0.0), sheetOpen = false))
        assertTrue(leftSearchedSpot(shifted, shifted.shifted(0.0024, 0.0), sheetOpen = false))
    }
}
