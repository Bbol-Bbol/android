package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.course.CourseUi
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.courseProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 의뢰서의 연작 퀘스트 띠가 지도 화면 상태(MapUiState)에서 어떻게 바뀌는지. 띠의 규칙과 문구는 ui/course/CourseProgressTest */
class QuestCourseStripTest {
    /** 다섯 궁이 순서대로 id 1~5인 서버 장소. visited = 가 본 곳의 id */
    private fun palaces(visited: Set<Long> = emptySet()): List<Place> = PALACE_TOUR.stops.mapIndexed { index, stop ->
        val id = index + 1L
        Place(placeId = id, name = stop.name, lat = stop.lat, lng = stop.lng, isHot = false, isCompleted = false, category = "HERITAGE", visitedBefore = id in visited)
    }

    private fun strip(visited: Set<Long> = emptySet()) = CourseUi(PALACE_TOUR, courseProgress(PALACE_TOUR, palaces(visited)))

    // 처음에는 띠가 없고, 시트를 닫거나 다른 장소를 열면 비움
    @Test
    fun sheetCloseClearsTheStrip() {
        assertEquals(CourseUi(), MapUiState().course)
        assertEquals(CourseUi(), MapUiState(course = strip()).withoutSheet().course)
        assertEquals(CourseUi(), MapUiState(course = CourseUi(PALACE_TOUR)).withoutSheet().course) // 받는 중이던 것도
    }

    // 경복궁 의뢰서에서 도착 인증에 성공하면 띠가 바로 "1/5 · 다음: 창덕궁"으로 넘어가고 핀도 회색이 됨
    @Test
    fun checkInMovesTheStripOn() {
        val gyeongbok = palaces().first()
        val before = MapUiState(places = palaces(), selected = gyeongbok, course = strip())
        assertEquals("궁궐 순례 0/5 · 지금 여기가 다음 목적지", before.course.strip(1)!!.text)
        val after = before.afterCheckIn(1)
        assertEquals("궁궐 순례 1/5 · 다음: 창덕궁 ›", after.course.strip(1)!!.text)
        assertTrue(after.selected!!.isCompleted)
        assertTrue(after.places.first().isCompleted)
    }

    // 이미 가 본 궁을 다시 인증하거나 코스 밖의 장소를 인증하면 띠는 그대로
    @Test
    fun revisitOrOtherPlaceKeepsTheStrip() {
        val state = MapUiState(course = strip(visited = setOf(1)))
        assertEquals(state.course, state.afterCheckIn(1).course)
        assertEquals(state.course, state.afterCheckIn(99).course)
        // 띠가 없는 의뢰서(코스 장소가 아님)는 인증해도 띠가 생기지 않음
        assertNull(MapUiState().afterCheckIn(1).course.strip(1))
    }
}
