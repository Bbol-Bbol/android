package com.bbolbbol.app.ui.mypage

import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.courseProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 마이페이지 연작 퀘스트 카드(MyPageCourseCard.kt)의 도장 칸 모양. 진행률 규칙과 문구는 ui/course/CourseProgressTest */
class MyPageCourseCardTest {
    /** 다섯 궁이 순서대로 id 1~5인 서버 장소. visited = 가 본 곳의 id, missing = 서버에 없는 곳의 id */
    private fun palaces(visited: Set<Long>, missing: Set<Long> = emptySet()): List<Place> = PALACE_TOUR.stops.mapIndexedNotNull { index, stop ->
        val id = index + 1L
        if (id in missing) null
        else Place(placeId = id, name = stop.name, lat = stop.lat, lng = stop.lng, isHot = false, isCompleted = false, category = "HERITAGE", visitedBefore = id in visited)
    }

    /** 카드가 칸마다 고르는 모양 (CourseCard와 같은 방식) */
    private fun states(visited: Set<Long>, missing: Set<Long> = emptySet()): List<StampState> {
        val progress = courseProgress(PALACE_TOUR, palaces(visited, missing))
        return progress.items.map { stampState(it, isNext = it.stop == progress.next) }
    }

    // 가 본 곳은 채운 원, 다음 목적지는 보라 테두리, 나머지는 빈 원
    @Test
    fun stampsFollowProgress() {
        assertEquals(
            listOf(StampState.VISITED, StampState.NEXT, StampState.VISITED, StampState.OPEN, StampState.OPEN),
            states(visited = setOf(1, 3)),
        )
        assertEquals(List(5) { StampState.VISITED }, states(visited = setOf(1, 2, 3, 4, 5)))
    }

    // 서버에서 못 찾은 곳은 "준비 중" 칸이고 다음 목적지가 되지 않음
    @Test
    fun missingStopIsShownAsComingSoon() {
        assertEquals(
            listOf(StampState.VISITED, StampState.MISSING, StampState.NEXT, StampState.OPEN, StampState.OPEN),
            states(visited = setOf(1), missing = setOf(2)),
        )
        // 못 찾은 곳만 남으면 다음 목적지 칸이 없음
        val onlyMissingLeft = states(visited = setOf(1, 2, 3, 4), missing = setOf(5))
        assertEquals(StampState.MISSING, onlyMissingLeft.last())
        assertNull(onlyMissingLeft.firstOrNull { it == StampState.NEXT })
    }

    // 진행률을 아직 못 받았으면(받는 중, 실패) 모든 칸이 옅은 빈 원
    @Test
    fun unknownUntilLoaded() {
        assertEquals(StampState.UNKNOWN, stampState(null, isNext = false))
    }
}
