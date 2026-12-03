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
    fun lowAccuracyHidesTheArrow() {
        // SensorManager.SENSOR_STATUS_*: 0 = UNRELIABLE, 1 = LOW, 2 = MEDIUM, 3 = HIGH
        assertFalse(compassReliable(0))
        assertFalse(compassReliable(1))
        assertTrue(compassReliable(2))
        assertTrue(compassReliable(3))
    }
}
