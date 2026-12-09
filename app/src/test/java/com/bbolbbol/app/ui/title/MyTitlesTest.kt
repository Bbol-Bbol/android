package com.bbolbbol.app.ui.title

import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.TitleDoneStore
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.courseProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 내 칭호의 규칙과 문구 (MyTitles.kt): 칭호마다 받는 경계, 모르는 칭호를 다루는 법, 다음 칭호 고르기, 방금 한 인증으로 새로 받은 칭호.
 * 활동 일지를 이어 받는 것은 TitleLoaderTest
 */
class MyTitlesTest {
    // ---------------- 활동 일지와 코스 진행률 만들기 ----------------

    private var nextId = 1L

    /** 활동 일지 한 줄. 한낮에 한 인증이고 임무 없이 사진만 올린 것을 기본으로 함 */
    private fun visit(
        placeId: Long,
        category: String = "PARK",
        at: String = "2026-12-01T14:00:00",
        passed: Boolean? = null,
        bonus: Int? = null,
    ) = CompletionLogItem(
        completionId = nextId++, placeId = placeId, category = category, completedAt = at,
        missionCode = passed?.let { "CAFE_DRINK" }, missionPassed = passed, missionBonusPoint = bonus,
    )

    /** 서로 다른 카페 n곳을 한 번씩 인증한 일지 */
    private fun cafes(n: Int): List<CompletionLogItem> = (1..n).map { visit(placeId = 100L + it, category = "CAFE") }

    /** 사진 임무를 n번 통과한 일지 (공원 한 곳을 여러 번) */
    private fun missions(n: Int): List<CompletionLogItem> = (1..n).map { visit(placeId = 7, passed = true, bonus = 30) }

    /** 다섯 궁이 순서대로 id 1~5인 코스 진행률. visited = 가 본 곳의 id, missing = 서버에 없는 곳의 id */
    private fun course(visited: Set<Long> = emptySet(), missing: Set<Long> = emptySet()): CourseProgress = courseProgress(
        PALACE_TOUR,
        PALACE_TOUR.stops.mapIndexedNotNull { index, stop ->
            val id = index + 1L
            if (id in missing) null
            else Place(placeId = id, name = stop.name, lat = stop.lat, lng = stop.lng, isHot = false, isCompleted = false, category = "HERITAGE", visitedBefore = id in visited)
        },
    )

    private val allPalaces = setOf(1L, 2L, 3L, 4L, 5L)

    private fun List<TitleState>.of(code: TitleCode): TitleState = single { it.code == code }

    private fun titles(log: List<CompletionLogItem>? = emptyList(), progress: CourseProgress? = course()) = earnedTitles(log, progress)

    // ---------------- 목록 ----------------

    // 칭호는 늘 네 개이고 배지 줄의 순서(카페, 궁궐, 새벽, 임무)로 옴. 아무것도 안 했으면 하나도 못 받음
    @Test
    fun fourTitlesInBadgeOrder() {
        val none = titles()
        assertEquals(listOf(TitleCode.CAFE_EXPLORER, TitleCode.PALACE_KEEPER, TitleCode.DAWN_WALKER, TitleCode.MISSION_SOLVER), none.map { it.code })
        assertEquals(listOf("카페 탐험가", "궁궐 지킴이", "새벽 산책자", "임무 해결사"), none.map { it.name })
        assertEquals(listOf("카", "궁", "새", "임"), none.map { it.badge })
        assertTrue(none.none { it.earned })
        assertEquals(listOf(0, 0, 0, 0), none.map { it.count })
        assertEquals(listOf(3, 5, 1, 10), none.map { it.goal })
    }

    // 궁궐 칭호의 이름과 배지 글자는 코스 정의에서 옴 (코스를 늘리거나 이름을 바꿀 때 한곳만 고침)
    @Test
    fun palaceTitleTakesItsNameFromTheCourse() {
        val palace = titles().of(TitleCode.PALACE_KEEPER)
        assertEquals(PALACE_TOUR.completionTitle, palace.name)
        assertEquals(PALACE_TOUR.badge, palace.badge)
    }

    // ---------------- 카페 탐험가 ----------------

    // 2곳이면 못 받고 3곳부터 Lv.1
    @Test
    fun cafeExplorerStartsAtThreeCafes() {
        val two = titles(cafes(2)).of(TitleCode.CAFE_EXPLORER)
        assertFalse(two.earned)
        assertEquals(2, two.count)
        assertEquals(3, two.goal)
        assertEquals(1, two.remaining)
        assertEquals("카페 탐험가", two.label)

        val three = titles(cafes(3)).of(TitleCode.CAFE_EXPLORER)
        assertTrue(three.earned)
        assertEquals(1, three.level)
        assertEquals("카페 탐험가 Lv.1", three.label)
        // 받은 뒤에는 다음 단계(10곳)가 목표
        assertEquals(10, three.goal)
        assertEquals(7, three.remaining)
    }

    // 10곳에서 Lv.2, 30곳에서 Lv.3. 마지막 단계를 받으면 더 남은 것이 없음
    @Test
    fun cafeExplorerLevelsUpAtTenAndThirty() {
        assertEquals(1, titles(cafes(9)).of(TitleCode.CAFE_EXPLORER).level)
        val ten = titles(cafes(10)).of(TitleCode.CAFE_EXPLORER)
        assertEquals(2, ten.level)
        assertEquals("카페 탐험가 Lv.2", ten.label)
        assertEquals(30, ten.goal)
        assertFalse(ten.complete)

        assertEquals(2, titles(cafes(29)).of(TitleCode.CAFE_EXPLORER).level)
        val thirty = titles(cafes(30)).of(TitleCode.CAFE_EXPLORER)
        assertEquals(3, thirty.level)
        assertTrue(thirty.complete)
        assertNull(thirty.remaining)
        assertEquals(3, titles(cafes(45)).of(TitleCode.CAFE_EXPLORER).level)
    }

    // 같은 카페를 여러 번 가도 1곳. 인증 3번이어도 장소가 2곳이면 못 받음
    @Test
    fun revisitingTheSameCafeCountsOnce() {
        val log = listOf(visit(101, "CAFE"), visit(101, "CAFE"), visit(101, "CAFE"), visit(102, "CAFE"))
        val cafe = titles(log).of(TitleCode.CAFE_EXPLORER)
        assertEquals(2, cafe.count)
        assertFalse(cafe.earned)
    }

    // 카페(CAFE)만 셈: 스터디카페나 다른 카테고리, 카테고리가 빈 줄은 세지 않음
    @Test
    fun onlyCafeCategoryCounts() {
        val log = cafes(2) + listOf(visit(201, "STUDY_CAFE"), visit(202, "PARK"), visit(203, ""), visit(204, "cafe"))
        assertEquals(2, titles(log).of(TitleCode.CAFE_EXPLORER).count)
    }

    // ---------------- 새벽 산책자 ----------------

    // 06:59까지는 새벽, 07:00부터는 아님 (서버가 주는 한국 시간을 그대로 읽음)
    @Test
    fun dawnWalkerNeedsACheckInBeforeSeven() {
        assertTrue(titles(listOf(visit(1, at = "2026-12-01T06:59:00"))).of(TitleCode.DAWN_WALKER).earned)
        assertFalse(titles(listOf(visit(1, at = "2026-12-01T07:00:00"))).of(TitleCode.DAWN_WALKER).earned)
        // 초와 소수 초가 붙어도 같음
        assertTrue(titles(listOf(visit(1, at = "2026-12-01T06:59:59.999999"))).of(TitleCode.DAWN_WALKER).earned)
        assertFalse(titles(listOf(visit(1, at = "2026-12-01T07:00:00.000001"))).of(TitleCode.DAWN_WALKER).earned)
        // 자정을 막 넘긴 인증도 7시 전
        assertTrue(titles(listOf(visit(1, at = "2026-12-01T00:00:00"))).of(TitleCode.DAWN_WALKER).earned)
        assertFalse(titles(listOf(visit(1, at = "2026-12-01T23:59:59"))).of(TitleCode.DAWN_WALKER).earned)
    }

    // 한 번이면 받고, 여러 번 했으면 그 수를 셈. 낮 인증만 있으면 0번
    @Test
    fun dawnWalkerCountsDawnVisits() {
        val log = listOf(visit(1, at = "2026-12-01T06:10:00"), visit(2, at = "2026-12-02T05:30:00"), visit(3, at = "2026-12-02T12:00:00"))
        val dawn = titles(log).of(TitleCode.DAWN_WALKER)
        assertEquals(2, dawn.count)
        assertTrue(dawn.complete)
        assertEquals("새벽 산책자", dawn.label) // 단계가 없는 칭호는 Lv.를 붙이지 않음
        assertEquals(0, titles(listOf(visit(3))).of(TitleCode.DAWN_WALKER).count)
    }

    // 시각이 비었거나 모양이 다르면 새벽으로 세지 않음 (앱이 죽지 않음)
    @Test
    fun unreadableTimeIsNotDawn() {
        val log = listOf(visit(1, at = ""), visit(2, at = "어제"), visit(3, at = "2026-12-01"))
        assertEquals(0, titles(log).of(TitleCode.DAWN_WALKER).count)
        assertFalse(isDawnVisit(visit(1, at = "")))
    }

    // ---------------- 임무 해결사 ----------------

    // 9번이면 못 받고 10번부터
    @Test
    fun missionSolverNeedsTenPassedMissions() {
        val nine = titles(missions(9)).of(TitleCode.MISSION_SOLVER)
        assertFalse(nine.earned)
        assertEquals(9, nine.count)
        assertEquals(1, nine.remaining)
        val ten = titles(missions(10)).of(TitleCode.MISSION_SOLVER)
        assertTrue(ten.earned)
        assertTrue(ten.complete)
        assertEquals(12, titles(missions(12)).of(TitleCode.MISSION_SOLVER).count)
    }

    // 지도 핀의 보라 점·"임무 완료" 도장과 같은 판단 (passedMission): 통과했으면 시간이 지나 보너스가 0점이어도 세고,
    // 불통과로 올렸거나 임무 없이 올렸거나 사진이 없으면 세지 않음. 임무를 모르는 옛 서버(칸이 없음)는 0번
    @Test
    fun missionSolverFollowsTheMissionDoneRule() {
        val log = listOf(
            visit(1, passed = true, bonus = 30), // 통과 + 보너스
            visit(2, passed = true, bonus = 0), // 통과했지만 보너스 없음
            visit(3, passed = false, bonus = 0), // 불통과로 올림
            visit(4), // 임무 없이
            visit(1, passed = true, bonus = 30), // 같은 장소에서 또 통과: 방문마다 셈
        )
        assertEquals(3, titles(log).of(TitleCode.MISSION_SOLVER).count)
        assertEquals(0, titles(cafes(12)).of(TitleCode.MISSION_SOLVER).count)
    }

    // ---------------- 궁궐 지킴이 ----------------

    // 다섯 궁을 모두 가 봐야 받음. 네 곳이면 못 받고 진행은 4/5
    @Test
    fun palaceKeeperNeedsTheWholeCourse() {
        val four = titles(progress = course(visited = setOf(1, 2, 3, 4))).of(TitleCode.PALACE_KEEPER)
        assertFalse(four.earned)
        assertEquals(4, four.count)
        assertEquals(5, four.goal)
        assertEquals(1, four.remaining)

        val all = titles(progress = course(visited = allPalaces)).of(TitleCode.PALACE_KEEPER)
        assertTrue(all.earned)
        assertTrue(all.complete)
        assertEquals("궁궐 지킴이", all.label)
    }

    // 진행률을 모르면(null) 칭호를 빼지 않고 "모름"으로 둠: 못 받은 것으로 그리되 다음 칭호로 고르지 않음
    @Test
    fun unknownCourseKeepsTheTitleAsUnknown() {
        val unknown = titles(progress = null)
        assertEquals(4, unknown.size)
        val palace = unknown.of(TitleCode.PALACE_KEEPER)
        assertNull(palace.count)
        assertFalse(palace.earned)
        assertNull(palace.remaining)
        assertEquals(5, palace.goal) // 받는 수는 코스 장소 수로 앎
        assertEquals("확인 중", titleCaption(palace))
        // 다른 칭호는 그대로 셈
        assertEquals(0, unknown.of(TitleCode.CAFE_EXPLORER).count)
    }

    // 남은 궁이 모두 "준비 중"(서버에 없는 장소)이면 완주가 아니고, 더 채울 수 없으니 다음 칭호로 권하지 않음
    @Test
    fun palaceWithOnlyMissingStopsLeftIsNotOffered() {
        val stuck = titles(progress = course(visited = setOf(1, 2, 3, 4), missing = setOf(5))).of(TitleCode.PALACE_KEEPER)
        assertFalse(stuck.earned)
        assertFalse(stuck.open)
        assertNull(stuck.remaining)
        assertEquals(4, stuck.count)
        assertEquals("궁궐 4/5 · 남은 곳은 준비 중이에요", titleInfo(stuck).status)
        // 못 찾은 곳이 있어도 갈 수 있는 곳이 남았으면 권함
        assertEquals(3, titles(progress = course(visited = setOf(1, 2), missing = setOf(5))).of(TitleCode.PALACE_KEEPER).remaining)
    }

    // 활동 일지를 모르면(null) 카페·새벽·임무 칭호가 "모름". 궁궐 칭호는 코스 진행률로 따로 셈
    @Test
    fun unknownLogKeepsLogTitlesUnknown() {
        val unknown = titles(log = null, progress = course(visited = allPalaces))
        assertEquals(listOf(null, 5, null, null), unknown.map { it.count })
        assertEquals(listOf(false, true, false, false), unknown.map { it.earned })
        assertNull(nextTitle(unknown))
        assertEquals("다음 칭호를 확인하는 중…", nextTitleText(unknown))
    }

    // ---------------- 다음 칭호 ----------------

    // 아무것도 안 했으면 남은 수가 가장 적은 것(새벽 산책자, 한 번)
    @Test
    fun nextIsTheSmallestRemainingWhenNothingStarted() {
        val none = titles()
        assertEquals(TitleCode.DAWN_WALKER, nextTitle(none)?.code)
        assertEquals("다음 칭호까지: 오전 7시 전 인증 1번 더", nextTitleText(none))
    }

    // 하나라도 해 둔 것이 먼저: 카페 1/3이면 한 번이면 받는 새벽 산책자보다 "카페 2곳 더"를 권함
    @Test
    fun nextPrefersTitlesAlreadyStarted() {
        val log = cafes(1)
        assertEquals("다음 칭호까지: 카페 2곳 더", nextTitleText(titles(log)))
    }

    // 해 둔 것 중에서는 남은 수가 가장 적은 것
    @Test
    fun nextIsTheClosestAmongStarted() {
        // 카페 7/10(3곳), 궁궐 3/5(2곳), 임무 9/10(1번) → 임무
        val log = cafes(7) + missions(9)
        val state = titles(log, course(visited = setOf(1, 2, 3)))
        assertEquals(TitleCode.MISSION_SOLVER, nextTitle(state)?.code)
        assertEquals("다음 칭호까지: 사진 임무 1번 더", nextTitleText(state))
        // 임무가 멀면 궁궐 2곳
        assertEquals("다음 칭호까지: 궁궐 2곳 더", nextTitleText(titles(cafes(7) + missions(2), course(visited = setOf(1, 2, 3)))))
    }

    // 남은 수가 같으면 배지 줄의 앞쪽
    @Test
    fun nextBreaksTiesByBadgeOrder() {
        // 카페 2/3(1곳), 궁궐 4/5(1곳), 임무 9/10(1번) → 카페
        val state = titles(cafes(2) + missions(9), course(visited = setOf(1, 2, 3, 4)))
        assertEquals(TitleCode.CAFE_EXPLORER, nextTitle(state)?.code)
        assertEquals("다음 칭호까지: 카페 1곳 더", nextTitleText(state))
    }

    // 단계가 있는 칭호는 받은 뒤에도 다음 단계가 후보 (카페 Lv.1 → Lv.2까지)
    @Test
    fun nextIncludesTheNextLevelOfAnEarnedTitle() {
        val state = titles(cafes(8))
        assertEquals("다음 칭호까지: 카페 2곳 더", nextTitleText(state))
    }

    // 모르는 칭호와 더 채울 수 없는 칭호는 고르지 않음
    @Test
    fun nextSkipsUnknownAndBlockedTitles() {
        // 궁궐을 모름: 궁궐이 가장 가까웠더라도 고르지 않음
        assertEquals(TitleCode.CAFE_EXPLORER, nextTitle(titles(cafes(1), progress = null))?.code)
        // 궁궐의 남은 곳이 준비 중: 4/5여도 고르지 않음
        val stuck = course(visited = setOf(1, 2, 3, 4), missing = setOf(5))
        assertEquals(TitleCode.CAFE_EXPLORER, nextTitle(titles(cafes(1), stuck))?.code)
    }

    // 다 받았으면 받았다고, 남은 것이 모르는 칭호뿐이면 확인하는 중, 더 채울 수 없는 칭호뿐이면 준비 중
    @Test
    fun nextTextWhenNothingIsLeftToOffer() {
        val dawn = visit(9, at = "2026-12-01T05:00:00")
        val everything = cafes(30) + missions(10) + dawn
        val all = titles(everything, course(visited = allPalaces))
        assertTrue(all.all { it.complete })
        assertNull(nextTitle(all))
        assertEquals("칭호를 모두 받았어요!", nextTitleText(all))

        assertEquals("다음 칭호를 확인하는 중…", nextTitleText(titles(everything, progress = null)))
        assertEquals("남은 칭호는 준비 중이에요", nextTitleText(titles(everything, course(visited = setOf(1, 2, 3, 4), missing = setOf(5)))))
    }

    // ---------------- 배지 아래 글과 설명 창 ----------------

    @Test
    fun captionUnderTheBadge() {
        val state = titles(cafes(10) + missions(4) + visit(9, at = "2026-12-01T05:00:00"), course(visited = setOf(1, 2)))
        assertEquals("Lv.2", titleCaption(state.of(TitleCode.CAFE_EXPLORER)))
        assertEquals("2/5", titleCaption(state.of(TitleCode.PALACE_KEEPER)))
        assertEquals("획득", titleCaption(state.of(TitleCode.DAWN_WALKER)))
        assertEquals("4/10", titleCaption(state.of(TitleCode.MISSION_SOLVER)))
        // 못 받은 카페 칭호는 첫 단계까지의 진행
        assertEquals("2/3", titleCaption(titles(cafes(2)).of(TitleCode.CAFE_EXPLORER)))
    }

    @Test
    fun infoDialogTellsTheConditionAndProgress() {
        val state = titles(cafes(7) + missions(9), course(visited = setOf(1, 2)))

        val cafe = titleInfo(state.of(TitleCode.CAFE_EXPLORER))
        assertEquals("카페 탐험가 Lv.1", cafe.title)
        assertEquals("서로 다른 카페를 3곳 · 10곳 · 30곳 인증하면 Lv.1 · Lv.2 · Lv.3을 받아요. 같은 카페는 여러 번 가도 한 곳으로 세요.", cafe.condition)
        assertEquals("카페 7/10 · Lv.2까지 3곳 남았어요", cafe.status)

        val palace = titleInfo(state.of(TitleCode.PALACE_KEEPER))
        assertEquals("궁궐 지킴이", palace.title)
        assertEquals("연작 퀘스트 \"궁궐 순례\"의 5곳을 모두 인증해 완주하면 받아요.", palace.condition)
        assertEquals("궁궐 2/5 · 3곳 남았어요", palace.status)

        val dawn = titleInfo(state.of(TitleCode.DAWN_WALKER))
        assertEquals("오전 7시 전에 도착 인증을 한 번 하면 받아요.", dawn.condition)
        assertEquals("오전 7시 전 인증 0/1 · 1번 남았어요", dawn.status)

        val mission = titleInfo(state.of(TitleCode.MISSION_SOLVER))
        assertEquals("사진 임무를 10번 통과하면 받아요.", mission.condition)
        assertEquals("사진 임무 9/10 · 1번 남았어요", mission.status)
    }

    @Test
    fun infoDialogForEarnedAndUnknownTitles() {
        val done = titles(cafes(32) + missions(12), course(visited = allPalaces))
        assertEquals("카페 탐험가 Lv.3", titleInfo(done.of(TitleCode.CAFE_EXPLORER)).title)
        assertEquals("받았어요! 지금까지 카페 32곳", titleInfo(done.of(TitleCode.CAFE_EXPLORER)).status)
        assertEquals("받았어요! 지금까지 궁궐 5곳", titleInfo(done.of(TitleCode.PALACE_KEEPER)).status)
        assertEquals("받았어요! 지금까지 사진 임무 12번", titleInfo(done.of(TitleCode.MISSION_SOLVER)).status)

        // 아직 받는 중이면 확인하는 중, 요청이 실패했으면 확인하지 못했다고 알림
        val loading = titleInfo(titles(log = null, progress = null).of(TitleCode.CAFE_EXPLORER))
        assertEquals("카페 탐험가", loading.title)
        assertEquals("진행 상황을 확인하는 중이에요.", loading.status)
        val failed = titleInfo(earnedTitles(null, null, logFailed = true).of(TitleCode.CAFE_EXPLORER))
        assertEquals("진행 상황을 확인하지 못했어요. 마이 탭에 다시 들어와 주세요.", failed.status)
    }

    // 모르는 칭호는 받는 중이면 "확인 중", 요청이 실패했으면 "모름" (카드 아래의 "불러오지 못했어요"와 같은 때).
    // 활동 일지와 코스 진행률은 따로 받아서 실패도 따로 봄
    @Test
    fun unknownTitlesTellLoadingFromFailure() {
        val loading = earnedTitles(null, null)
        assertEquals(List(4) { "확인 중" }, loading.map(::titleCaption))

        val logFailed = earnedTitles(null, null, logFailed = true)
        assertEquals(listOf("모름", "확인 중", "모름", "모름"), logFailed.map(::titleCaption))
        val courseFailed = earnedTitles(null, null, courseFailed = true)
        assertEquals(listOf("확인 중", "모름", "확인 중", "확인 중"), courseFailed.map(::titleCaption))
        assertEquals("진행 상황을 확인하지 못했어요. 마이 탭에 다시 들어와 주세요.", titleInfo(courseFailed.of(TitleCode.PALACE_KEEPER)).status)
        assertEquals("진행 상황을 확인하는 중이에요.", titleInfo(loading.of(TitleCode.PALACE_KEEPER)).status)

        // 받은 값이 있으면 실패 표시는 뜻이 없음 (다시 받기 시작하면 표시를 지우지만, 남아 있어도 받은 값을 보임)
        val known = earnedTitles(cafes(3), course(visited = setOf(1)), logFailed = true, courseFailed = true)
        assertEquals(listOf("Lv.1", "1/5", "0/1", "0/10"), known.map(::titleCaption))
        assertTrue(known.none { it.failed })
    }

    // 남은 칭호를 모를 때: 받는 중이면 확인하는 중, 모두 요청 실패면 확인하지 못했다고 알림
    @Test
    fun nextTextTellsLoadingFromFailure() {
        val everything = cafes(30) + missions(10) + visit(9, at = "2026-12-01T05:00:00")
        assertEquals("다음 칭호를 확인하는 중…", nextTitleText(earnedTitles(everything, null)))
        assertEquals("다음 칭호를 확인하지 못했어요", nextTitleText(earnedTitles(everything, null, courseFailed = true)))
        // 아는 칭호 중에 권할 것이 있으면 그것을 권함
        assertEquals("다음 칭호까지: 카페 2곳 더", nextTitleText(earnedTitles(cafes(1), null, courseFailed = true)))
    }

    // ---------------- 방금 한 인증으로 새로 받은 칭호 ----------------

    // 세 번째 카페를 인증한 순간 "카페 탐험가 Lv.1". 열 번째에는 "카페 탐험가 Lv.2"
    @Test
    fun thirdCafeGainsLevelOne() {
        val log = cafes(3)
        assertEquals(listOf("카페 탐험가 Lv.1"), titlesGainedBy(log, log.last().completionId, null, null))
        val ten = cafes(10)
        assertEquals(listOf("카페 탐험가 Lv.2"), titlesGainedBy(ten, ten.last().completionId, null, null))
        // 네 번째 카페는 새 칭호가 아님
        val four = cafes(4)
        assertEquals(emptyList<String>(), titlesGainedBy(four, four.last().completionId, null, null))
    }

    // 이미 가 본 카페를 다시 인증한 것은 카페 수가 늘지 않아서 새 칭호가 아님
    @Test
    fun revisitGainsNothing() {
        val again = visit(101, "CAFE") // cafes(3)의 첫 카페와 같은 장소
        val log = cafes(3) + again
        assertEquals(emptyList<String>(), titlesGainedBy(log, again.completionId, null, null))
        // 두 곳 + 그중 한 곳을 다시: 여전히 2곳
        val two = cafes(2)
        val revisit = visit(two.first().placeId, "CAFE")
        assertEquals(emptyList<String>(), titlesGainedBy(two + revisit, revisit.completionId, null, null))
    }

    // 처음으로 7시 전에 인증하면 "새벽 산책자". 두 번째 새벽 인증은 새 칭호가 아님
    @Test
    fun firstDawnVisitGainsDawnWalker() {
        val early = visit(1, at = "2026-12-10T06:30:00")
        assertEquals(listOf("새벽 산책자"), titlesGainedBy(listOf(early, visit(2)), early.completionId, null, null))
        val second = visit(3, at = "2026-12-11T06:30:00")
        assertEquals(emptyList<String>(), titlesGainedBy(listOf(second, early), second.completionId, null, null))
    }

    // 마지막 궁을 인증해 코스를 완주하면 "궁궐 지킴이". 완주 전이거나 진행률을 모르면 나오지 않음
    @Test
    fun finishingTheCourseGainsPalaceKeeper() {
        val last = visit(5, "HERITAGE")
        val log = listOf(last)
        val before = course(visited = setOf(1, 2, 3, 4))
        assertEquals(listOf("궁궐 지킴이"), titlesGainedBy(log, last.completionId, before, before.afterVisit(5)))
        val early = course(visited = setOf(1, 2))
        assertEquals(emptyList<String>(), titlesGainedBy(log, last.completionId, early, early.afterVisit(5)))
        // 이미 완주한 코스의 궁을 다시 인증함
        val done = course(visited = allPalaces)
        assertEquals(emptyList<String>(), titlesGainedBy(log, last.completionId, done, done.afterVisit(5)))
        // 인증 전 진행률을 모름: 이번에 받은 것인지 알 수 없어서 알리지 않음
        assertEquals(emptyList<String>(), titlesGainedBy(log, last.completionId, null, done))
        assertEquals(emptyList<String>(), titlesGainedBy(log, last.completionId, null, null))
    }

    // 한 번의 인증으로 둘을 같이 받을 수도 있음 (새벽에 세 번째 카페): 배지 줄 순서로 나옴
    @Test
    fun oneCheckInCanGainTwoTitles() {
        val third = visit(103, "CAFE", at = "2026-12-10T06:10:00")
        val log = listOf(third, visit(102, "CAFE"), visit(101, "CAFE"))
        assertEquals(listOf("카페 탐험가 Lv.1", "새벽 산책자"), titlesGainedBy(log, third.completionId, null, null))
    }

    // 받은 일지에 방금 한 인증이 없으면(받는 사이 어긋남) 알 수 없어서 아무것도 알리지 않음
    @Test
    fun checkInMissingFromTheLogGainsNothing() {
        assertEquals(emptyList<String>(), titlesGainedBy(cafes(3), completionId = 9_999, courseBefore = null, courseAfter = null))
        assertEquals(emptyList<String>(), titlesGainedBy(emptyList(), completionId = 1, courseBefore = null, courseAfter = null))
    }

    // 앞 상태를 모르던 칭호는 새 칭호로 치지 않음 ("모름 → 받음")
    @Test
    fun unknownBeforeIsNotANewTitle() {
        val after = titles(cafes(3), course(visited = allPalaces))
        assertEquals(emptyList<String>(), newTitles(titles(log = null, progress = null), after))
        // 알던 것에서 올랐을 때만
        assertEquals(listOf("카페 탐험가 Lv.1", "궁궐 지킴이"), newTitles(titles(cafes(2), course(visited = setOf(1, 2, 3, 4))), after))
        assertEquals(emptyList<String>(), newTitles(after, after))
    }

    // 칭호를 받을 수도 있는 인증일 때만 활동 일지를 받음: 카페, 오전 7시대까지, 이번에 코스를 완주함
    @Test
    fun logIsFetchedOnlyWhenATitleMayBeGained() {
        val noon = LocalDateTime.parse("2026-12-10T12:00:00")
        // 한낮에 공원을 인증함: 받을 칭호가 없음
        assertFalse(mayGainTitle("PARK", noon, noon, null, null))
        assertFalse(mayGainTitle(null, noon, noon, null, null))
        // 카페
        assertTrue(mayGainTitle("CAFE", noon, noon, null, null))
        assertFalse(mayGainTitle("STUDY_CAFE", noon, noon, null, null))
        // 코스: 이번 인증으로 완주했을 때만
        val four = course(visited = setOf(1, 2, 3, 4))
        assertTrue(mayGainTitle("HERITAGE", noon, noon, four, four.afterVisit(5)))
        val two = course(visited = setOf(1, 2))
        assertFalse(mayGainTitle("HERITAGE", noon, noon, two, two.afterVisit(3)))
        val done = course(visited = allPalaces)
        assertFalse(mayGainTitle("HERITAGE", noon, noon, done, done.afterVisit(5)))
    }

    // 새벽인지는 서버가 적은 인증 시각으로 정확히 봄 (활동 일지에 적히는 시각과 같음): 06:59까지만. 휴대폰 시각은 보지 않음
    @Test
    fun dawnIsJudgedByTheServerTimeWhenGiven() {
        val phoneNoon = LocalDateTime.parse("2026-12-10T12:00:00")
        val phoneDawn = LocalDateTime.parse("2026-12-10T06:59:59")
        assertTrue(mayGainTitle("PARK", LocalDateTime.parse("2026-12-10T06:59:59.999"), phoneNoon, null, null))
        assertTrue(mayGainTitle("PARK", LocalDateTime.parse("2026-12-10T00:00:00"), phoneNoon, null, null))
        // 휴대폰은 6시 59분인데 서버가 7시 정각으로 적음: 새벽이 아니므로 일지를 받지 않음
        assertFalse(mayGainTitle("PARK", LocalDateTime.parse("2026-12-10T07:00:00"), phoneDawn, null, null))
        assertFalse(mayGainTitle("PARK", LocalDateTime.parse("2026-12-10T07:30:00"), phoneDawn, null, null))
    }

    // 서버가 인증 시각을 안 주면(옛 서버) 휴대폰 시각으로 넉넉히: 7시대까지는 받아 보고 8시부터는 받지 않음
    @Test
    fun dawnFallsBackToThePhoneClock() {
        assertTrue(mayGainTitle("PARK", null, LocalDateTime.parse("2026-12-10T06:30:00"), null, null))
        assertTrue(mayGainTitle("PARK", null, LocalDateTime.parse("2026-12-10T07:59:59"), null, null))
        assertFalse(mayGainTitle("PARK", null, LocalDateTime.parse("2026-12-10T08:00:00"), null, null))
    }

    // 이미 다 받은 것을 아는 칭호는 다시 확인하지 않음: 카페 탐험가 Lv.3이면 카페 인증으로, 새벽 산책자를 받았으면 새벽 인증으로 일지를 받지 않음
    @Test
    fun knownDoneTitlesAreNotCheckedAgain() {
        val noon = LocalDateTime.parse("2026-12-10T12:00:00")
        val dawn = LocalDateTime.parse("2026-12-10T06:00:00")
        assertFalse(mayGainTitle("CAFE", noon, noon, null, null, done = setOf(TitleCode.CAFE_EXPLORER)))
        assertFalse(mayGainTitle("PARK", dawn, dawn, null, null, done = setOf(TitleCode.DAWN_WALKER)))
        assertFalse(mayGainTitle("PARK", null, dawn, null, null, done = setOf(TitleCode.DAWN_WALKER)))
        // 다른 칭호는 그대로 확인함: 새벽에 간 카페(카페만 다 받음), 한낮의 카페(새벽만 받음)
        assertTrue(mayGainTitle("CAFE", dawn, dawn, null, null, done = setOf(TitleCode.CAFE_EXPLORER)))
        assertTrue(mayGainTitle("CAFE", noon, noon, null, null, done = setOf(TitleCode.DAWN_WALKER)))
        assertFalse(mayGainTitle("CAFE", dawn, dawn, null, null, done = setOf(TitleCode.CAFE_EXPLORER, TitleCode.DAWN_WALKER)))
        // 코스 완주는 진행률로 따로 봄
        val four = course(visited = setOf(1, 2, 3, 4))
        assertTrue(mayGainTitle("HERITAGE", noon, noon, four, four.afterVisit(5), done = TitleCode.entries.toSet()))
    }

    // 받은 활동 일지로 다 받은 칭호를 기억해 둠 (data/TitleDoneStore.kt). 단계가 남은 칭호(카페 Lv.2)는 넣지 않음. 로그아웃하면 비움
    @Test
    fun doneTitlesAreRememberedFromTheLog() {
        TitleDoneStore.clear()
        try {
            assertEquals(emptySet<TitleCode>(), doneTitles()) // 받은 적이 없으면 모름
            rememberDoneTitles(cafes(10) + visit(9, at = "2026-12-01T05:00:00"))
            assertEquals(setOf(TitleCode.DAWN_WALKER), doneTitles())
            rememberDoneTitles(cafes(30) + missions(10))
            assertEquals(setOf(TitleCode.CAFE_EXPLORER, TitleCode.MISSION_SOLVER), doneTitles()) // 받을 때마다 통째로 바꿈
            rememberDoneTitles(emptyList())
            assertEquals(emptySet<TitleCode>(), doneTitles())
            rememberDoneTitles(cafes(30))
            TitleDoneStore.clear() // TokenStore.clear()가 부름: 다음 계정은 앞 사람의 칭호를 모름
            assertEquals(emptySet<TitleCode>(), doneTitles())
        } finally {
            TitleDoneStore.clear()
        }
    }

    // 축하 창의 새 칭호 줄은 늘 0줄이거나 1줄: 받을 수 없는 인증이면 없고, 받을 수도 있는 인증이면 처음부터 한 줄 자리를 잡아 둠
    @Test
    fun celebrationLines() {
        assertEquals(emptyList<String>(), newTitleLines(null))
        // 확인하는 중이거나 새 칭호가 없음: 보이지 않는 한 글자로 한 줄 높이만 차지함
        assertEquals(listOf(TITLE_LINE_PLACEHOLDER), newTitleLines(emptyList()))
        assertTrue(TITLE_LINE_PLACEHOLDER.isNotEmpty() && TITLE_LINE_PLACEHOLDER.isBlank())
        assertEquals(listOf("새 칭호: 카페 탐험가 Lv.1"), newTitleLines(listOf("카페 탐험가 Lv.1")))
        // 둘을 같이 받아도 한 줄 (잡아 둔 자리가 한 줄)
        assertEquals(listOf("새 칭호: 카페 탐험가 Lv.1 · 새벽 산책자"), newTitleLines(listOf("카페 탐험가 Lv.1", "새벽 산책자")))
    }
}
