package com.bbolbbol.app.ui.draw

import com.bbolbbol.app.ui.home.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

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

    // 방위 필터는 값의 개수가 아니라 흐른 시간만큼 따라감. 8ms마다 오든 66ms마다 오든 0.4초 뒤에는 같은 만큼(약 63%)
    @Test
    fun headingSmoothingDependsOnTimeNotEventRate() {
        fun after(stepMs: Double, totalMs: Double): Double {
            var heading = 0.0
            repeat((totalMs / stepMs).toInt()) { heading = smoothHeading(heading, 90.0, headingAlpha(stepMs)) }
            return heading
        }
        val fast = after(8.0, 400.0)
        val slow = after(80.0, 400.0)
        assertEquals(fast, slow, 0.5)
        assertEquals(90.0 * 0.632, fast, 1.0)
        // 시간이 안 흐르거나 거꾸로면 그대로
        assertEquals(0.0, headingAlpha(0.0), 1e-9)
        assertEquals(0.0, headingAlpha(-5.0), 1e-9)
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

    // 위쪽은 북을 향한 채 옆으로 기울여도(roll) 방위가 거의 그대로. 예전 식은 옆으로 50도면 40도 넘게 돌았음
    @Test
    fun headingIgnoresSidewaysTilt() {
        for (rollDeg in listOf(-60.0, -50.0, -30.0, 30.0, 50.0)) {
            for (pitchDeg in listOf(0.0, 20.0)) {
                assertEquals("roll $rollDeg pitch $pitchDeg", 0.0, signed(headingFromRotationMatrix(tiltedNorth(pitchDeg, rollDeg))), 5.0)
            }
        }
    }

    /** 위쪽이 북을 향한 폰을 앞뒤로 pitch, 옆으로 roll만큼 기울인 회전 행렬 (기기 → 세계, 행 우선) */
    private fun tiltedNorth(pitchDeg: Double, rollDeg: Double): FloatArray {
        val p = Math.toRadians(pitchDeg)
        val r = Math.toRadians(rollDeg)
        // 먼저 기기 Y축을 축으로 roll, 그다음 세계 X(동)축을 축으로 pitch
        val x = doubleArrayOf(Math.cos(r), 0.0, -Math.sin(r))
        val y = doubleArrayOf(0.0, 1.0, 0.0)
        val z = doubleArrayOf(Math.sin(r), 0.0, Math.cos(r))
        fun pitch(v: DoubleArray) = doubleArrayOf(v[0], v[1] * Math.cos(p) - v[2] * Math.sin(p), v[1] * Math.sin(p) + v[2] * Math.cos(p))
        val (dx, dy, dz) = listOf(pitch(x), pitch(y), pitch(z))
        return floatArrayOf(
            dx[0].toFloat(), dy[0].toFloat(), dz[0].toFloat(),
            dx[1].toFloat(), dy[1].toFloat(), dz[1].toFloat(),
            dx[2].toFloat(), dy[2].toFloat(), dz[2].toFloat(),
        )
    }

    /** 0~360도를 −180~180도로 (북쪽 근처 값을 견주기 쉽게) */
    private fun signed(degrees: Double) = if (degrees > 180) degrees - 360 else degrees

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

    // 화살표는 프레임마다 목표 쪽으로 따라감. 목표가 프레임마다 바뀌어도 멈추지 않고, 넘어가지 않고, 짧은 쪽으로 돎
    @Test
    fun arrowFollowsEveryFrame() {
        // 한 프레임(16ms)에도 움직임. 예전에는 값이 매 프레임 바뀌면 애니메이션이 다시 시작되어 제자리였음
        assertTrue(followArrow(0f, 90f, 16f) > 5f)
        // 0.5초면 거의 다 따라감 (목표를 넘지 않음)
        var angle = 0f
        repeat(30) { angle = followArrow(angle, 90f, 16f) }
        assertTrue(angle in 85f..90f)
        // 359도 → 1도는 +쪽으로 (거꾸로 한 바퀴 돌지 않음)
        assertTrue(followArrow(359f, 1f, 16f) > 359f)
        // 시간이 안 흐르거나 거꾸로면 그대로
        assertEquals(30f, followArrow(30f, 90f, 0f), 1e-3f)
        assertEquals(30f, followArrow(30f, 90f, -5f), 1e-3f)
    }

    /** 다른 문제는 없고 방향을 아는 상태에서 거리와 위치 오차만 바꿔 봄 */
    private fun hintAt(distanceM: Double, gpsAccuracyM: Float?) =
        compassHint(distanceM, gpsAccuracyM, hasSensor = true, sensorStuckLow = false, fieldDisturbed = false, hasArrow = true)

    /** 나침반 센서가 있는 폰에서 안내 고르기 */
    private fun hintWith(distanceM: Double, gpsAccuracyM: Float?, sensorStuckLow: Boolean, fieldDisturbed: Boolean, hasArrow: Boolean) =
        compassHint(distanceM, gpsAccuracyM, hasSensor = true, sensorStuckLow, fieldDisturbed, hasArrow)

    // GPS 오차보다 가까우면 방향이 무의미함: 거리 ≤ max(min(오차, 50m) × 1.5, 30m)이면 화살표 대신 "거의 다 왔어요"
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

    // 오차는 50m까지만 쳐서 기준이 75m를 넘지 않음. 오차가 400m라고 600m 밖에서 "거의 다 왔어요"라고 하지 않음
    @Test
    fun nearRadiusIsCappedAt75m() {
        // 오차 50m: 기준 75m (50m는 아직 부정확하지 않음)
        assertEquals(CompassHint.NEAR, hintAt(75.0, 50f))
        assertEquals(CompassHint.FOLLOW, hintAt(75.1, 50f))
        // 50m를 넘어도 기준은 75m 그대로 (50에서 끊기지 않음). 그 밖은 "위치가 정확하지 않아요"
        assertEquals(CompassHint.NEAR, hintAt(75.0, 50.1f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(75.1, 50.1f))
        assertEquals(CompassHint.NEAR, hintAt(75.0, 60f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(75.1, 60f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(90.0, 60f)) // 60m × 1.5 = 90m지만 75m까지만
        // 오차 400m
        assertEquals(CompassHint.POOR_LOCATION, hintAt(600.0, 400f))
        assertEquals(CompassHint.NEAR, hintAt(75.0, 400f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(76.0, 400f))
        assertTrue(nearTarget(75.0, 400f))
        assertFalse(nearTarget(75.1, 400f))
        assertFalse(nearTarget(600.0, 400f))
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
        // 오차가 커도 가까이(75m 안) 와 있으면 "거의 다 왔어요"가 먼저
        assertEquals(CompassHint.NEAR, hintAt(40.0, 60f))
        assertEquals(CompassHint.POOR_LOCATION, hintAt(90.0, 60f))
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

    // 안 좋은 상태가 이어진 시간: 마지막으로 괜찮았던 값부터 셈. 괜찮은 값이 오면 0으로 돌아감. 3초를 넘으면 안내를 켬
    @Test
    fun badStreakCountsFromTheLastGoodValue() {
        val ms = 1_000_000L // SensorEvent.timestamp는 ns
        val streak = BadStreak()
        assertFalse(streak.notice)
        assertEquals(0L, streak.update(bad = false, timestampNs = 100 * ms))
        assertEquals(60L, streak.update(bad = true, timestampNs = 160 * ms))
        assertEquals(3000L, streak.update(bad = true, timestampNs = 3100 * ms))
        assertFalse(streak.notice) // 3초까지는 아님
        assertEquals(3001L, streak.update(bad = true, timestampNs = 3101 * ms))
        assertTrue(streak.notice)
        // 괜찮은 값이 한 번 오면 처음부터 다시 셈
        assertEquals(0L, streak.update(bad = false, timestampNs = 3200 * ms))
        assertEquals(100L, streak.update(bad = true, timestampNs = 3300 * ms))

        // 괜찮았던 적이 없으면 처음 받은 값부터 셈
        val neverGood = BadStreak()
        assertEquals(0L, neverGood.update(bad = true, timestampNs = 500 * ms))
        assertEquals(3000L, neverGood.update(bad = true, timestampNs = 3500 * ms))
        assertFalse(neverGood.notice)
        assertEquals(3001L, neverGood.update(bad = true, timestampNs = 3501 * ms))
        assertTrue(neverGood.notice)

        // 안내가 꺼져 있을 때 3초가 안 되는 안 좋은 상태가 되풀이되는 것으로는 켜지 않음 (괜찮은 값마다 다시 셈)
        val blips = BadStreak()
        var at = 0L
        repeat(5) {
            blips.update(bad = false, timestampNs = at * ms)
            assertEquals(2900L, blips.update(bad = true, timestampNs = (at + 2900) * ms))
            at += 3000
        }
        assertFalse(blips.notice)
    }

    // 켠 안내는 괜찮은 상태가 1.5초를 넘게 이어져야 끔 (경계 근처에서 오르내릴 때 안내가 깜빡이지 않게)
    @Test
    fun noticeTurnsOffOnlyAfterStayingGood() {
        assertEquals(1500L, COMPASS_NOTICE_OFF_MS)
        assertFalse(settledLongEnough(1500))
        assertTrue(settledLongEnough(1501))
        assertFalse(settledLongEnough(-1))

        val ms = 1_000_000L
        val streak = BadStreak()
        streak.update(bad = false, timestampNs = 0)
        streak.update(bad = true, timestampNs = 3001 * ms) // 마지막으로 안 좋았던 값: 3001
        assertTrue(streak.notice)
        // 괜찮아진 뒤 1.5초까지는 그대로 켜 둠
        assertEquals(0L, streak.update(bad = false, timestampNs = 3100 * ms))
        assertTrue(streak.notice)
        streak.update(bad = false, timestampNs = 4501 * ms) // 1500ms 지남
        assertTrue(streak.notice)
        // 그 사이에 안 좋은 값이 한 번이라도 오면 1.5초를 처음부터 다시 기다림 (마지막으로 안 좋았던 값: 4600)
        assertEquals(99L, streak.update(bad = true, timestampNs = 4600 * ms))
        assertTrue(streak.notice)
        streak.update(bad = false, timestampNs = 4700 * ms)
        assertTrue(streak.notice)
        streak.update(bad = false, timestampNs = 6100 * ms) // 1500ms 지남
        assertTrue(streak.notice)
        streak.update(bad = false, timestampNs = 6101 * ms) // 1501ms 지남
        assertFalse(streak.notice)
        // 꺼진 뒤에는 다시 3초를 넘게 안 좋아야 켜짐 (마지막으로 괜찮았던 값: 6101)
        streak.update(bad = true, timestampNs = 9101 * ms)
        assertFalse(streak.notice)
        streak.update(bad = true, timestampNs = 9102 * ms)
        assertTrue(streak.notice)
        // 계속 안 좋으면 켜진 채로
        streak.update(bad = true, timestampNs = 20_000 * ms)
        assertTrue(streak.notice)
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
        // 모두 겹침 → 가까움 (20m ≤ 30m)
        assertEquals(CompassHint.NEAR, hintWith(near, poor, sensorStuckLow = true, fieldDisturbed = true, hasArrow = false))
        assertEquals(CompassHint.NEAR, hintWith(near, good, sensorStuckLow = true, fieldDisturbed = true, hasArrow = true))
        // 멀리 있음: 위치 부정확이 자석·보정보다 먼저
        assertEquals(CompassHint.POOR_LOCATION, hintWith(far, poor, sensorStuckLow = true, fieldDisturbed = true, hasArrow = false))
        assertEquals(CompassHint.POOR_LOCATION, hintWith(far, poor, sensorStuckLow = false, fieldDisturbed = false, hasArrow = false))
        // 자석과 보정이 겹치면 자석 문구 하나만
        assertEquals(CompassHint.MAGNET, hintWith(far, good, sensorStuckLow = true, fieldDisturbed = true, hasArrow = false))
        assertEquals(CompassHint.MAGNET, hintWith(far, good, sensorStuckLow = false, fieldDisturbed = true, hasArrow = true))
        assertEquals(CompassHint.MAGNET, hintWith(far, null, sensorStuckLow = false, fieldDisturbed = true, hasArrow = true))
        // 보정이 "방향을 잡는 중"보다 먼저
        assertEquals(CompassHint.CALIBRATE, hintWith(far, good, sensorStuckLow = true, fieldDisturbed = false, hasArrow = false))
        assertEquals(CompassHint.CALIBRATE, hintWith(far, good, sensorStuckLow = true, fieldDisturbed = false, hasArrow = true))
        // 아무 문제 없음: 방향을 모르면 "방향을 잡는 중", 알면 화살표 안내
        assertEquals(CompassHint.FINDING, hintWith(far, good, sensorStuckLow = false, fieldDisturbed = false, hasArrow = false))
        assertEquals(CompassHint.FOLLOW, hintWith(far, good, sensorStuckLow = false, fieldDisturbed = false, hasArrow = true))
    }

    // 나침반 센서가 없는 폰: 위치로 아는 안내(가까움, 위치 부정확)는 나오고, 센서가 있어야 하는 안내는 없음 (거리만 보여줌)
    @Test
    fun withoutSensorOnlyLocationHints() {
        fun noSensor(distanceM: Double, gpsAccuracyM: Float?) =
            compassHint(distanceM, gpsAccuracyM, hasSensor = false, sensorStuckLow = false, fieldDisturbed = false, hasArrow = false)
        assertEquals(CompassHint.NEAR, noSensor(20.0, 10f))
        assertEquals(CompassHint.NEAR, noSensor(30.0, null))
        assertEquals(CompassHint.NEAR, noSensor(75.0, 400f))
        assertEquals(CompassHint.POOR_LOCATION, noSensor(500.0, 50.1f))
        assertNull(noSensor(500.0, 50f))
        assertNull(noSensor(500.0, 10f))
        assertNull(noSensor(500.0, null))
        // 센서가 없으면 센서 쪽 값이 무엇이든 자석·보정·방향 잡는 중·화살표 안내는 고르지 않음
        for (stuck in listOf(false, true)) for (field in listOf(false, true)) for (arrow in listOf(false, true)) {
            assertNull(compassHint(500.0, 10f, hasSensor = false, sensorStuckLow = stuck, fieldDisturbed = field, hasArrow = arrow))
        }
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
        assertEquals("자석·금속에서 떨어져 8자로 돌려 주세요", CompassHint.MAGNET.text)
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
        // 기기 언어가 소수점을 쉼표로 쓰는 곳이어도 편각은 점으로 (Locale.ROOT)
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals(
                "방위 0° · 편각 -8.6° · 센서 1 · GPS ±80m · 장소 359° · 자기장 1260µT",
                compassDebugText(CompassDebug(heading = 0, declination = -8.61f, sensorAccuracy = 1, fieldUt = 1260), gpsAccuracyM = 80f, bearing = 359.4),
            )
        } finally {
            Locale.setDefault(saved)
        }
        // 각도는 0~359의 정수. 359.6도는 360이 아니라 0
        assertEquals(0, wholeDegrees(359.6))
        assertEquals(359, wholeDegrees(359.4))
        assertEquals(0, wholeDegrees(-0.2))
        assertEquals(350, wholeDegrees(-10.0))
        assertEquals(0, wholeDegrees(Double.NaN)) // 깨진 값에도 예외 없이
    }
}
