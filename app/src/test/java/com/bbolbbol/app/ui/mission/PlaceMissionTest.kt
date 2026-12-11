package com.bbolbbol.app.ui.mission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 장소 임무 목록과 오늘의 임무 고르기 (PlaceMission.kt) */
class PlaceMissionTest {
    private val day = LocalDate.of(2026, 12, 9)

    /** 서버의 장소 카테고리 코드 (GET place-categories). 행사(EVENT)까지 */
    private val serverCategories = listOf("HERITAGE", "MUSEUM", "PARK", "CAFE", "LIBRARY", "MOVIE", "SHOPPING", "STUDY_CAFE", "EVENT")

    private val allMissions = missionsByCategory.values.flatten() + DEFAULT_MISSION

    @Test
    fun theSamePlaceHasTheSameMissionAllDay() {
        serverCategories.forEach { category ->
            assertEquals(missionFor(category, 17, day), missionFor(category, 17, day))
        }
    }

    @Test
    fun theMissionChangesWithTheDateWhereACategoryHasSeveral() {
        // 카페는 임무가 둘(음료, 디저트): 같은 장소도 다음 날에는 다른 임무
        val today = missionFor("CAFE", 17, day)
        val tomorrow = missionFor("CAFE", 17, day.plusDays(1))
        assertNotEquals(today, tomorrow)
        assertEquals(setOf("CAFE_DRINK", "CAFE_DESSERT"), setOf(today.code, tomorrow.code))
        // 한 주를 돌리면 두 임무가 모두 나옴
        assertEquals(setOf("CAFE_DRINK", "CAFE_DESSERT"), (0L..6L).map { missionFor("CAFE", 17, day.plusDays(it)).code }.toSet())
        // 같은 날에는 옆 장소와 임무가 엇갈림
        assertNotEquals(missionFor("CAFE", 17, day), missionFor("CAFE", 18, day))
        // 임무가 하나뿐인 카테고리는 날이 바뀌어도 그 임무
        assertEquals(missionFor("PARK", 17, day), missionFor("PARK", 17, day.plusDays(1)))
    }

    @Test
    fun everyServerCategoryHasItsOwnMission() {
        serverCategories.forEach { category ->
            val mission = missionFor(category, 1, day)
            assertNotEquals("$category 임무가 없음", DEFAULT_MISSION, mission)
            assertTrue("$category 임무 문장이 비어 있음", mission.goal.isNotBlank())
        }
        assertEquals("음료 한 잔 찍기", missionsByCategory.getValue("CAFE").first { it.code == "CAFE_DRINK" }.goal)
        assertEquals("지붕과 하늘 함께 담기", missionFor("HERITAGE", 1, day).goal)
    }

    @Test
    fun anUnknownCategoryGetsThePlainPhotoGoalWithoutJudging() {
        val mission = missionFor("NEW_CATEGORY", 1, day)
        assertEquals(DEFAULT_MISSION, mission)
        assertEquals("사진 남기기", mission.goal) // 전과 같은 목표 문장
        assertFalse(mission.judged)
        assertEquals(DEFAULT_MISSION, missionFor("", 1, day)) // 카테고리를 안 주는 옛 응답
    }

    @Test
    fun anyPlaceIdAndDatePicksAMission() {
        // 음수가 되는 날짜(1970년 이전)나 아주 큰 id여도 목록 밖을 가리키지 않음
        missionFor("CAFE", Long.MAX_VALUE, day)
        missionFor("CAFE", 0, LocalDate.of(1969, 12, 30))
        missionFor("CAFE", -3, LocalDate.of(1969, 12, 30))
    }

    @Test
    fun codesFitTheServerFormatAndDoNotRepeat() {
        // 서버가 받는 형식: 영문 대문자·숫자·밑줄 1~40자
        val format = Regex("^[A-Z0-9_]{1,40}$")
        allMissions.forEach { assertTrue("${it.code} 형식", format.matches(it.code)) }
        assertEquals(allMissions.size, allMissions.map { it.code }.toSet().size)
    }

    @Test
    fun missionsWithLabelsOrACustomClassAreJudged() {
        val judged = allMissions.filter { it.judged }.map { it.code }.toSet()
        assertEquals(
            setOf("CAFE_DRINK", "CAFE_DESSERT", "PARK_SKY_TREE", "LIBRARY_BOOK", "STUDY_CAFE_SEAT", "HERITAGE_ROOF_SKY", "MUSEUM_EXHIBIT"),
            judged,
        )
        // 도서관의 책은 기본 모델에 책 이름표가 없지만, 뽈뽈 전용 모델의 book 분류가 이어져 있어서 판정함
        val book = missionFor("LIBRARY", 1, day)
        assertEquals("LIBRARY_BOOK", book.code)
        assertTrue(book.labels.isEmpty())
        assertTrue(book.judged)
        // 영화관·쇼핑센터·행사는 사진 주제만 줌
        listOf("MOVIE", "SHOPPING", "EVENT").forEach { assertFalse(it, missionFor(it, 1, day).judged) }
        // 판정하는 임무는 결과 창 문구에 쓸 "찾는 것"이 있음
        allMissions.filter { it.judged }.forEach { assertTrue(it.code, it.target.isNotBlank()) }
    }

    @Test
    fun labelsExistInTheDefaultModelAndLeaveOutTheBroadOnes() {
        // ML Kit 기본 모델(번들 17.0.9)의 이름표 447개. 모델 파일의 메타데이터에서 뽑은 목록
        val modelLabels = javaClass.getResource("/mlkit-default-labels.txt")!!.readText().lines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        assertEquals(447, modelLabels.size)
        allMissions.flatMap { mission -> mission.labels.map { mission.code to it } }.forEach { (code, label) ->
            assertEquals("$code 이름표는 소문자로 적음", label.lowercase(), label)
            assertTrue("$code 이름표 '$label'이 기본 모델 목록에 없음", label in modelLabels)
        }
        // 화면 사진을 거르는 이름표도 목록에 있어야 걸러짐
        assertTrue("screenshot" in modelLabels && "web page" in modelLabels)
        // 12-09 시험에서 아무 사진에나 붙던 넓은 이름표는 어느 임무에도 넣지 않음
        val broad = setOf("food", "tableware", "poster", "building")
        assertTrue(allMissions.none { mission -> mission.labels.any { it in broad } })
    }

    @Test
    fun objectParticleFollowsTheLastSyllable() {
        assertEquals("를", objectParticle("음료"))
        assertEquals("를", objectParticle("하늘과 나무"))
        assertEquals("을", objectParticle("책"))
        assertEquals("을", objectParticle("지붕과 하늘"))
        assertEquals("을", objectParticle("전시물"))
        assertEquals("를", objectParticle("cup")) // 한글이 아니면 "를"
        assertEquals("를", objectParticle(""))
    }
}
