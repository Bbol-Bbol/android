package com.bbolbbol.app.ui.draw

import com.bbolbbol.app.ui.home.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestCompassTest {
    @Test
    fun bearingBetweenKnownPoints() {
        // 서울시청 → 경복궁: 거의 정북에서 조금 서쪽 (약 356.9도. 음수가 아니라 360 바로 아래로)
        assertEquals(356.93, bearingDegrees(GeoPoint(37.5663, 126.9779), GeoPoint(37.5796, 126.9770)), 0.05)
        // 서울역 → N서울타워: 동쪽에서 조금 남쪽 (약 104.2도)
        assertEquals(104.15, bearingDegrees(GeoPoint(37.5547, 126.9707), GeoPoint(37.5512, 126.9882)), 0.05)
        // 동서남북
        val here = GeoPoint(37.5, 127.0)
        assertEquals(0.0, bearingDegrees(here, GeoPoint(37.51, 127.0)), 1e-6)
        assertEquals(90.0, bearingDegrees(here, GeoPoint(37.5, 127.01)), 0.01)
        assertEquals(180.0, bearingDegrees(here, GeoPoint(37.49, 127.0)), 1e-6)
        assertEquals(270.0, bearingDegrees(here, GeoPoint(37.5, 126.99)), 0.01)
        // 같은 점이면 0
        assertEquals(0.0, bearingDegrees(here, here), 0.0)
    }

    @Test
    fun anglesStayBetween0And360() {
        assertEquals(359.0, normalizeDegrees(-1.0), 1e-9)
        assertEquals(0.0, normalizeDegrees(360.0), 1e-9)
        assertEquals(5.0, normalizeDegrees(725.0), 1e-9)
        assertEquals(180.0, normalizeDegrees(-180.0), 1e-9)
    }

    @Test
    fun arrowIsBearingMinusHeading() {
        // 장소가 10도, 폰이 350도를 보고 있으면 화살표는 오른쪽으로 20도 (0/360 경계를 넘음)
        assertEquals(20.0, arrowDegrees(bearing = 10.0, heading = 350.0), 1e-9)
        assertEquals(340.0, arrowDegrees(bearing = 350.0, heading = 10.0), 1e-9)
        assertEquals(0.0, arrowDegrees(bearing = 90.0, heading = 90.0), 1e-9)
        // 내 위치나 폰 방위를 모르면 화살표 없음
        val target = GeoPoint(37.5796, 126.9770)
        assertNull(arrowTo(null, target, heading = 0.0))
        assertNull(arrowTo(GeoPoint(37.5663, 126.9779), target, heading = null))
        assertEquals(356.93 - 90.0, arrowTo(GeoPoint(37.5663, 126.9779), target, heading = 90.0)!!, 0.05)
    }

    @Test
    fun smoothingTakesTheShortWayAcross0And360() {
        // 처음 값은 그대로 (0~360으로 맞춤)
        assertEquals(10.0, smoothHeading(null, 370.0), 1e-9)
        // 350 → 10은 20도 차이라 경계를 넘어 0 쪽으로 감 (반대로 340도 돌지 않음)
        assertEquals(0.0, smoothHeading(350.0, 10.0, alpha = 0.5), 1e-9)
        assertEquals(0.0, smoothHeading(10.0, 350.0, alpha = 0.5), 1e-9)
        assertEquals(353.0, smoothHeading(350.0, 10.0, alpha = 0.15), 1e-9)
        // 계속 넣으면 목표에 가까워지고, 그동안 180도 근처를 지나지 않음
        var heading = 350.0
        repeat(60) {
            heading = smoothHeading(heading, 10.0)
            assertTrue("heading $heading", heading >= 349.9 || heading <= 10.0)
        }
        assertEquals(10.0, heading, 0.01)
    }

    @Test
    fun headingStaysStableFlatTiltedAndUpright() {
        // 회전 행렬은 행 우선, 열 = 기기 X·Y·Z축이 세계(동·북·위)에서 가리키는 방향
        // 눕혀 들고 위쪽이 북: 0도
        assertEquals(0.0, headingFromRotationMatrix(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)), 1e-6)
        // 눕혀 들고 위쪽이 동: 기기 X=남, Y=동, Z=위 → 90도
        assertEquals(90.0, headingFromRotationMatrix(floatArrayOf(0f, 1f, 0f, -1f, 0f, 0f, 0f, 0f, 1f)), 1e-6)
        // 북쪽을 보며 45도 기울여 듦: 기기 Y=(0, c, s), Z=(0, −s, c) → 0도
        val c = Math.cos(Math.PI / 4).toFloat()
        val s = Math.sin(Math.PI / 4).toFloat()
        assertEquals(0.0, headingFromRotationMatrix(floatArrayOf(1f, 0f, 0f, 0f, c, -s, 0f, s, c)), 1e-6)
        // 세워 들고 뒷면이 동: 기기 X=남, Y=위, Z=서(화면이 나를 봄) → 90도. getOrientation이면 위쪽 축이 땅에 안 걸려 값이 없음
        assertEquals(90.0, headingFromRotationMatrix(floatArrayOf(0f, 0f, -1f, -1f, 0f, 0f, 0f, 1f, 0f)), 1e-6)
        // 세워 들고 뒷면이 남서(225도): 기기 X=북서, Y=위, Z=북동
        val h = (Math.sqrt(2.0) / 2).toFloat()
        assertEquals(225.0, headingFromRotationMatrix(floatArrayOf(-h, 0f, h, h, 0f, h, 0f, 1f, 0f)), 1e-4)
    }

    @Test
    fun lowAccuracyHidesTheArrow() {
        // SensorManager.SENSOR_STATUS_*: 0 = UNRELIABLE, 1 = LOW, 2 = MEDIUM, 3 = HIGH
        assertFalse(compassReliable(0))
        assertFalse(compassReliable(1))
        assertTrue(compassReliable(2))
        assertTrue(compassReliable(3))
    }

    // 정확도가 잠깐 낮아지면 마지막 방향을 그대로 둠 (화살표가 깜빡이지 않게). 오래 낮으면 숨김
    @Test
    fun keepsLastHeadingBriefly() {
        assertTrue(keepLastHeading(0))
        assertTrue(keepLastHeading(HEADING_STALE_MS))
        assertFalse(keepLastHeading(HEADING_STALE_MS + 1))
        assertFalse(keepLastHeading(-1)) // 시각이 거꾸로면 믿지 않음
    }

    // 화살표는 짧은 쪽으로 돎. 359도 → 1도는 +2도, 쌓인 각도(725도 = 5도)에서도 같음
    @Test
    fun arrowTurnsTheShortWay() {
        assertEquals(2f, shortestTurn(359f, 1f), 1e-3f)
        assertEquals(-2f, shortestTurn(1f, 359f), 1e-3f)
        assertEquals(10f, shortestTurn(725f, 15f), 1e-3f)
        assertEquals(-90f, shortestTurn(-720f, 270f), 1e-3f)
        assertEquals(0f, shortestTurn(90f, 90f), 1e-3f)
    }
}
