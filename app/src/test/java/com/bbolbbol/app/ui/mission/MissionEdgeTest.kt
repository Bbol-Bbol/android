package com.bbolbbol.app.ui.mission

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.FakeCalls
import com.bbolbbol.app.data.PointHistoryItem
import com.bbolbbol.app.data.createApiService
import com.bbolbbol.app.ui.mypage.Paged
import com.bbolbbol.app.ui.mypage.PointHistoryUiState
import com.bbolbbol.app.ui.mypage.visitDetail
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

/**
 * 장소 임무의 경계와 예외 상황 (테스트 점검에서 더함).
 * 휴대폰 시간대가 한국이 아닐 때의 날짜, 마감 정각, 모든 판정 임무의 확신도 경계, 업로드 실패의 다시 올리기 조건,
 * 판정 결과 창의 빈 문구, 사진을 읽지 못했을 때, 포인트 내역에서 도착 인증보다 먼저 받아 온 임무 보너스 줄
 */
class MissionEdgeTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val drink = missionsByCategory.getValue("CAFE").first { it.code == "CAFE_DRINK" }

    // ---------------- 한국 날짜와 시각 ----------------

    /** 휴대폰 시간대를 잠시 바꿔서 block을 돌림. 끝나면 되돌림 */
    private fun <T> inDeviceZone(zone: String, block: () -> T): T {
        val saved = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        try {
            return block()
        } finally {
            TimeZone.setDefault(saved)
        }
    }

    @Test
    fun todayAndNowAreKoreanEvenWhenThePhoneIsInAnotherZone() {
        // 한국과 21시간 차이(UTC-12)와 5시간 차이(UTC+14): 어느 시각에 돌려도 둘 중 하나는 한국과 날짜가 다름
        listOf("Etc/GMT+12", "Pacific/Kiritimati").forEach { zone ->
            inDeviceZone(zone) {
                val before = ZonedDateTime.now(seoul).toLocalDate()
                val today = seoulToday()
                val after = ZonedDateTime.now(seoul).toLocalDate()
                assertTrue("$zone: $today", today == before || today == after) // 자정을 지나는 순간도 견딤
                val gap = Duration.between(ZonedDateTime.now(seoul).toLocalDateTime(), seoulNow()).abs()
                assertTrue("$zone: 한국 시각과 $gap 차이", gap < Duration.ofMinutes(1))
            }
        }
    }

    // ---------------- 마감 정각 ----------------

    @Test
    fun theDeadlineFromTheActivityLogIncludesItsLastSecond() {
        // 오늘 인증해 둔 장소를 다시 엶: 활동 일지의 인증 시각 + 1시간. 정각까지는 받고 1초 넘으면 시간 지남
        val deadline = missionDeadlineAfter("2026-12-09T23:30:00")!!
        val ui = MissionUi(current = drink, deadline = deadline)
        assertEquals(MissionReward.Open(30), missionReward(ui, null, null, completedToday = true, now = deadline))
        assertEquals(MissionReward.Expired, missionReward(ui, null, null, completedToday = true, now = deadline.plusSeconds(1)))
        // 소수 초까지: 마감보다 1나노초 늦어도 지남
        assertEquals(MissionReward.Expired, missionReward(ui, null, null, completedToday = true, now = deadline.plusNanos(1)))
        // 서버가 준 마감(소수 초 포함)도 같은 규칙
        val done = CompletionResponse(
            completionId = 41, placeId = 7, isFirstVisit = false, earnedPoint = 150, totalPoint = 1300, photoBonusPoint = 0,
            missionBonusPoint = 30, missionDeadline = "2026-12-10T00:30:00.123456",
        )
        val fromServer = MissionUi(current = drink, deadline = parseServerTime(done.missionDeadline))
        val exact = LocalDateTime.of(2026, 12, 10, 0, 30, 0, 123_456_000)
        assertEquals(MissionReward.Open(30), missionReward(fromServer, done, null, completedToday = true, now = exact))
        assertEquals(MissionReward.Expired, missionReward(fromServer, done, null, completedToday = true, now = exact.plusSeconds(1)))
    }

    // ---------------- 판정 경계 ----------------

    @Test
    fun everyJudgedMissionLabelPassesAtPointSixAndNotBelow() {
        val judged = missionsByCategory.values.flatten().filter { it.labels.isNotEmpty() }
        judged.forEach { mission ->
            mission.labels.forEach { label ->
                // 모델은 첫 글자를 대문자로 줌 ("Cup", "Web page")
                val shown = label.replaceFirstChar { it.uppercase() }
                assertEquals("${mission.code} $shown 0.6", MissionVerdict.PASSED, judge(listOf(MissionLabel(shown, 0.6f)), mission))
                assertEquals("${mission.code} $shown 0.5999", MissionVerdict.FAILED, judge(listOf(MissionLabel(shown, 0.5999f)), mission))
            }
        }
    }

    @Test
    fun aScreenLabelBelowTheLineIsJustAnotherLabel() {
        // 화면 이름표가 0.6 미만이고 찾는 것도 없으면 불통과 (판정 못 함이 아님: 모델은 무언가를 봤음)
        assertEquals(MissionVerdict.FAILED, judge(listOf(MissionLabel("Screenshot", 0.59f)), drink))
        // 화면 사진은 기본 이름표가 없는 임무에서도 불통과 (판정 못 함보다 먼저 거름)
        val book = missionsByCategory.getValue("LIBRARY").single()
        assertEquals(MissionVerdict.FAILED, judge(listOf(MissionLabel("Web page", 0.6f)), book))
    }

    @Test
    fun aPhotoThatCouldNotBeReadIsNotJudgedAndNoModelRuns() = runBlocking {
        var called = false
        val labeler = MissionLabeler(defaultModel = LabelModel { called = true; listOf(MissionLabel("Cup", 0.9f)) })
        assertEquals(MissionVerdict.UNKNOWN, labeler.judge(null, 0, drink))
        assertFalse(called)
    }

    // ---------------- 판정 결과 창 ----------------

    @Test
    fun theDialogNamesSomethingEvenWithoutATargetAndOnlyWarnsWhenABonusIsAtStake() {
        // "찾는 것"이 비어 있는 임무(전용 모델로만 판정하게 될 임무 등)
        val noTarget = PlaceMission("SOME_MISSION", "무언가 찍기", labels = setOf("cup"))
        assertEquals("뽈뽈이 임무 사진을 찾았어요!", missionDialogText(MissionResult(noTarget, MissionVerdict.PASSED), MissionReward.Open(30)).title)
        assertEquals("뽈뽈이 임무 사진을 못 찾았어요", missionDialogText(MissionResult(noTarget, MissionVerdict.FAILED), MissionReward.Open(30)).title)
        // 판정 못 함: 받을 보너스가 없으면(시간 지남, 옛 서버) 잃는다는 말을 하지 않음
        val unknown = MissionResult(drink, MissionVerdict.UNKNOWN)
        assertEquals("잠시 뒤에 다시 찍어 보거나, 임무 확인 없이 올릴 수 있어요.", missionDialogText(unknown, MissionReward.Expired).body)
        assertEquals("잠시 뒤에 다시 찍어 보거나, 임무 확인 없이 올릴 수 있어요.", missionDialogText(unknown, null).body)
        // 이미 받은 보너스(Earned)는 "받을 보너스"가 아님
        assertEquals("이 사진을 올릴게요.", missionDialogText(MissionResult(drink, MissionVerdict.PASSED), MissionReward.Earned(30)).body)
    }

    // ---------------- 업로드 실패와 다시 올리기 ----------------

    private val invalidInput =
        """{"success":false,"code":"COMMON400","message":"입력값을 다시 확인해 주세요.","data":{"errors":[{"field":"missionCode","reason":"형식이 올바르지 않습니다."}]}}"""

    /** 요청마다 정해 둔 대로 응답하거나 연결이 끊김(null). 요청이 더 오면 마지막 것을 되풀이함 */
    private class FlakyCalls(private val script: List<Pair<Int, String>?>) : Call.Factory {
        val fake = FakeCalls(script.map { it ?: (0 to "") })
        var count = 0

        override fun newCall(request: Request): Call {
            val step = script[minOf(count, script.lastIndex)]
            count++
            val real = fake.newCall(request)
            return if (step != null) real else Offline(request)
        }
    }

    /** 연결이 끊긴 호출 */
    private class Offline(private val request: Request) : Call {
        override fun request(): Request = request
        override fun execute(): Response = throw IOException("offline")
        override fun enqueue(responseCallback: Callback) = responseCallback.onFailure(this, IOException("offline"))
        override fun cancel() = Unit
        override fun isExecuted(): Boolean = false
        override fun isCanceled(): Boolean = false
        override fun timeout(): Timeout = Timeout.NONE
        override fun clone(): Call = Offline(request)
    }

    private val uploaded =
        """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"bonusPoint":50,"missionBonusPoint":0,"totalPoint":1350}}"""

    @Test
    fun aDroppedConnectionIsNotRetriedWithoutTheMission() {
        // 인터넷이 끊겨서 실패한 것은 임무 필드 탓이 아님 → 임무를 빼고 다시 보내지 않음 (다시 찍어 임무를 해낼 기회를 남김)
        val calls = FlakyCalls(listOf(null))
        val error = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, "JPEG".toByteArray(), MissionReport("CAFE_DRINK", true)) }.exceptionOrNull()
        assertEquals(1, calls.count)
        assertEquals("NETWORK", (error as ApiException).code)
    }

    @Test
    fun theRetryWithoutTheMissionCanStillFailOnTheNetwork() {
        val calls = FlakyCalls(listOf(400 to invalidInput, null))
        val error = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, "JPEG".toByteArray(), MissionReport("CAFE_DRINK", true)) }.exceptionOrNull()
        assertEquals(2, calls.count)
        assertEquals("NETWORK", (error as ApiException).code)
    }

    @Test
    fun onlyTheInputErrorCodeTriggersTheRetry() {
        // 같은 HTTP 400이라도 COMMON400이 아니면(다른 코드, 본문을 읽을 수 없는 400) 다시 보내지 않음
        listOf(
            """{"success":false,"code":"COMPLETION4004","message":"사진 업로드 마감 시각이 지났습니다.","data":null}""",
            "<html>Bad Request</html>",
        ).forEach { body ->
            val calls = FakeCalls(listOf(400 to body, 201 to uploaded))
            val result = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, "JPEG".toByteArray(), MissionReport("CAFE_DRINK", true)) }
            assertTrue(body, result.isFailure)
            assertEquals(body, 1, calls.requests.size)
        }
    }

    // ---------------- 포인트 내역 ----------------

    private fun record(id: Long, type: String, point: Int, completion: Long, at: String) = PointHistoryItem(
        historyId = id, type = type, point = point, completionId = completion, placeId = 3, placeName = "뽈뽈 카페", category = "CAFE", createdAt = at,
    )

    @Test
    fun aMissionBonusLoadedBeforeItsCheckInDoesNotMarkVisitsAsRevisits() {
        // 첫 쪽: 재방문(인증 9)의 임무 보너스만 받아 옴. 그 도착 인증은 경계에 걸려 다음 쪽에 있음
        val firstPage = listOf(
            record(15, "MISSION_BONUS", 30, completion = 9, at = "2026-12-10T09:12:00"),
            record(11, "QUEST_COMPLETE", 300, completion = 8, at = "2026-12-09T14:05:00"),
        )
        val before = PointHistoryUiState(histories = Paged(items = firstPage, loaded = true)).dayGroups.flatMap { it.visits }
        assertEquals(listOf("v9", "v8"), before.map { it.key })
        assertEquals(listOf(false, false), before.map { it.isRevisit }) // 임무 보너스 줄은 방문 기록이 아니라 재방문을 만들지 않음
        assertEquals("09:12 · 임무 보너스", visitDetail(before[0]))
        assertEquals("14:05", visitDetail(before[1]))
        // 다음 쪽에서 그 도착 인증을 받으면 한 줄로 합쳐지고 재방문이 됨
        val after = PointHistoryUiState(
            histories = Paged(items = firstPage + record(14, "QUEST_COMPLETE", 150, completion = 9, at = "2026-12-10T09:10:00"), loaded = true),
        ).dayGroups.flatMap { it.visits }
        assertEquals(180, after.first { it.key == "v9" }.point)
        assertEquals("09:10 · 재방문 · 임무 보너스 포함", visitDetail(after.first { it.key == "v9" }))
        assertFalse(after.first { it.key == "v8" }.isRevisit)
        assertNull(after.firstOrNull { it.key == "v8" && it.hasMissionBonus })
    }
}
