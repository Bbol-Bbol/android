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

    /** 다른 문제는 없고 방향을 아는 상태에서 거리와 위치 오차만 바꿔 봄 */
    private fun hintAt(distanceM: Double, gpsAccuracyM: Float?) =
        compassHint(distanceM, gpsAccuracyM, sensorStuckLow = false, fieldDisturbed = false, hasArrow = true)

    // GPS 오차보다 가까우면 방향이 무의미함: 거리 ≤ max(오차 × 1.5, 30m)이면 화살표 대신 "거의 다 왔어요"
    @Test
    fun nearWhenCloserThanGpsError() {
        // 오차가 작으면 30m가 기준 (오차 10m × 1.5 = 15m < 30m). 같으면 가까움
        assertEquals(CompassHint.NEAR, hintAt(30.0, 10f))
        assertEquals(CompassHint.FOLLOW, hintAt(30.1, 10f))
        assertEquals(CompassHint.NEAR, hintAt(0.0, 10f))
        // 오차 20m × 1.5 = 30m: 두 기준이 같음
        assertEquals(CompassHint.NEAR, hintAt(30.0, 20f))
        assertEquals(CompassHint.FOLLOW, hintAt(30.1, 20f))
        // 오차가 크면 오차 × 1.5가 기준 (40m × 1.5 = 60m). 같으면 가까움
        assertEquals(CompassHint.NEAR, hintAt(60.0, 40f))
        assertEquals(CompassHint.FOLLOW, hintAt(60.1, 40f))
        assertEquals(CompassHint.NEAR, hintAt(45.0, 40f)) // 30m보다 멀어도 오차 안
        // 오차를 모르면 30m만 봄
        assertEquals(CompassHint.NEAR, hintAt(30.0, null))
        assertEquals(CompassHint.FOLLOW, hintAt(30.1, null))
        assertTrue(nearTarget(30.0, null))
        assertFalse(nearTarget(30.1, null))
        assertTrue(nearTarget(60.0, 40f))
        assertFalse(nearTarget(60.1, 40f))
    }

    // 위치 오차가 50m보다 크면 "위치가 정확하지 않아요" (화살표는 흐리게). 50m는 정상
    @Test
    fun poorLocationWhenGpsErrorIsOver50m() {
        assertEquals(CompassHint.FOLLOW, hintAt(500.0, 50f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(500.0, 50.1f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(500.0, 200f))
        assertEquals(CompassHint.FOLLOW, hintAt(500.0, 0f))
        assertEquals(CompassHint.FOLLOW, hintAt(500.0, null)) // 오차를 모르면 부정확하다고 보지 않음
        assertFalse(poorLocation(50f))
        assertTrue(poorLocation(50.1f))
        assertFalse(poorLocation(null))
        // 오차가 커도 그 오차 안에 들어와 있으면 "거의 다 왔어요"가 먼저 (60m × 1.5 = 90m)
        assertEquals(CompassHint.NEAR, hintAt(90.0, 60f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(90.1, 60f))
    }

    // 정확도가 낮거나 자기장이 이상한 상태가 3초를 넘게 이어져야 안내를 띄움 (3초까지는 아님)
    @Test
    fun noticeOnlyAfterThreeSeconds() {
        assertEquals(3000L, COMPASS_NOTICE_MS)
        assertFalse(lastsTooLong(0))
        assertFalse(lastsTooLong(3000))
        assertTrue(lastsTooLong(3001))
        assertFalse(lastsTooLong(-1)) // 시각이 거꾸로면 띄우지 않음
        // 화살표를 숨기는 때와 같음: 마지막 방향을 그대로 두는 동안에는 보정 안내가 없고, 숨기는 순간부터 있음
        for (ms in listOf(0L, 2999L, 3000L, 3001L, 10_000L)) assertEquals("ms $ms", !keepLastHeading(ms), lastsTooLong(ms))
    }

    // 안 좋은 상태가 이어진 시간: 마지막으로 괜찮았던 값부터 셈. 괜찮은 값이 오면 0으로 돌아감
    @Test
    fun badStreakCountsFromTheLastGoodValue() {
        val ms = 1_000_000L // SensorEvent.timestamp는 ns
        val streak = BadStreak()
        assertEquals(0L, streak.update(bad = false, timestampNs = 100 * ms))
        assertEquals(60L, streak.update(bad = true, timestampNs = 160 * ms))
        assertEquals(3000L, streak.update(bad = true, timestampNs = 3100 * ms))
        assertFalse(lastsTooLong(3000L))
        assertEquals(3001L, streak.update(bad = true, timestampNs = 3101 * ms))
        assertTrue(lastsTooLong(3001L))
        // 괜찮은 값이 한 번 오면 처음부터 다시 셈
        assertEquals(0L, streak.update(bad = false, timestampNs = 3200 * ms))
        assertEquals(100L, streak.update(bad = true, timestampNs = 3300 * ms))

        // 괜찮았던 적이 없으면 처음 받은 값부터 셈
        val neverGood = BadStreak()
        assertEquals(0L, neverGood.update(bad = true, timestampNs = 500 * ms))
        assertEquals(3000L, neverGood.update(bad = true, timestampNs = 3500 * ms))
        assertEquals(3001L, neverGood.update(bad = true, timestampNs = 3501 * ms))
    }

    // 자기장 세기가 지구 자기장 범위(25~70µT) 밖이면 주변 자석·금속. 25와 70은 범위 안
    @Test
    fun fieldOutsideEarthRangeMeansMagnetNearby() {
        assertTrue(fieldOutOfRange(24.9f))
        assertFalse(fieldOutOfRange(25f))
        assertFalse(fieldOutOfRange(50f)) // 서울
        assertFalse(fieldOutOfRange(70f))
        assertTrue(fieldOutOfRange(70.1f))
        assertTrue(fieldOutOfRange(1260f)) // 휴대폰에서 잰 값 (자석 케이스)
        assertTrue(fieldOutOfRange(0f))
        // 세기 = x·y·z의 크기
        assertEquals(50f, fieldStrength(floatArrayOf(30f, -40f, 0f)), 1e-4f)
        assertEquals(70f, fieldStrength(floatArrayOf(20f, 30f, 60f)), 1e-4f)
        assertEquals(0f, fieldStrength(floatArrayOf(0f, 0f, 0f)), 0f)
    }

    // 여러 안내가 겹치면 하나만: 가까움 > 위치 부정확 > 자석 > 보정 > 방향 잡는 중 > 화살표 안내
    @Test
    fun hintPriority() {
        val far = 500.0
        val near = 20.0
        val good = 10f
        val poor = 80f
        // 모두 겹침 → 가까움 (20m ≤ max(80 × 1.5, 30))
        assertEquals(CompassHint.NEAR, compassHint(near, poor, sensorStuckLow = true, fieldDisturbed = true, hasArrow = false))
        assertEquals(CompassHint.NEAR, compassHint(near, good, sensorStuckLow = true, fieldDisturbed = true, hasArrow = true))
        // 멀리 있음: 위치 부정확이 자석·보정보다 먼저
        assertEquals(CompassHint.POOR_LOCATION, compassHint(far, poor, sensorStuckLow = true, fieldDisturbed = true, hasArrow = false))
        assertEquals(CompassHint.POOR_LOCATION, compassHint(far, poor, sensorStuckLow = false, fieldDisturbed = false, hasArrow = false))
        // 자석과 보정이 겹치면 자석 문구 하나만
        assertEquals(CompassHint.MAGNET, compassHint(far, good, sensorStuckLow = true, fieldDisturbed = true, hasArrow = false))
        assertEquals(CompassHint.MAGNET, compassHint(far, good, sensorStuckLow = false, fieldDisturbed = true, hasArrow = true))
        assertEquals(CompassHint.MAGNET, compassHint(far, null, sensorStuckLow = false, fieldDisturbed = true, hasArrow = true))
        // 보정이 "방향을 잡는 중"보다 먼저
        assertEquals(CompassHint.CALIBRATE, compassHint(far, good, sensorStuckLow = true, fieldDisturbed = false, hasArrow = false))
        assertEquals(CompassHint.CALIBRATE, compassHint(far, good, sensorStuckLow = true, fieldDisturbed = false, hasArrow = true))
        // 아무 문제 없음: 방향을 모르면 "방향을 잡는 중", 알면 화살표 안내
        assertEquals(CompassHint.FINDING, compassHint(far, good, sensorStuckLow = false, fieldDisturbed = false, hasArrow = false))
        assertEquals(CompassHint.FOLLOW, compassHint(far, good, sensorStuckLow = false, fieldDisturbed = false, hasArrow = true))
    }

    // 안내마다 화살표를 어떻게 보일지와 문구
    @Test
    fun hintDecidesArrowLookAndText() {
        assertEquals(ArrowLook.HIDDEN, CompassHint.NEAR.arrow)
        assertEquals(ArrowLook.DIMMED, CompassHint.POOR_LOCATION.arrow)
        assertEquals(ArrowLook.DIMMED, CompassHint.MAGNET.arrow)
        assertEquals(ArrowLook.HIDDEN, CompassHint.CALIBRATE.arrow)
        assertEquals(ArrowLook.HIDDEN, CompassHint.FINDING.arrow)
        assertEquals(ArrowLook.SHOWN, CompassHint.FOLLOW.arrow)
        assertEquals("거의 다 왔어요, 주변을 둘러보세요", CompassHint.NEAR.text)
        assertEquals("위치가 정확하지 않아요", CompassHint.POOR_LOCATION.text)
        assertEquals("주변에 자석이나 금속이 있으면 떨어져서 8자로 돌려 주세요", CompassHint.MAGNET.text)
        assertEquals("휴대폰을 8자로 돌려 나침반을 맞춰 주세요", CompassHint.CALIBRATE.text)
        assertEquals("방향을 잡는 중이에요", CompassHint.FINDING.text)
        assertEquals("화살표 쪽으로 가면 돼요", CompassHint.FOLLOW.text)
    }

    // 디버그 빌드의 한 줄: 방위(진북), 편각, 센서 정확도, GPS 오차, 장소 방위각, 자기장 세기. 모르는 값은 "-"
    @Test
    fun debugTextShowsSensorValues() {
        assertEquals(
            "방위 123° · 편각 -8.6° · 센서 3 · GPS ±12m · 장소 45° · 자기장 48µT",
            compassDebugText(CompassDebug(heading = 123, declination = -8.61f, sensorAccuracy = 3, fieldUt = 48), gpsAccuracyM = 12.4f, bearing = 45.2),
        )
        assertEquals(
            "방위 - · 편각 0.0° · 센서 - · GPS - · 장소 - · 자기장 -",
            compassDebugText(CompassDebug(heading = null, declination = 0f, sensorAccuracy = null, fieldUt = null), gpsAccuracyM = null, bearing = null),
        )
        // 각도는 0~359의 정수. 359.6도는 360이 아니라 0
        assertEquals(0, wholeDegrees(359.6))
        assertEquals(359, wholeDegrees(359.4))
        assertEquals(0, wholeDegrees(-0.2))
        assertEquals(350, wholeDegrees(-10.0))
        assertEquals(0, wholeDegrees(Double.NaN)) // 깨진 값에도 예외 없이
    }
}
