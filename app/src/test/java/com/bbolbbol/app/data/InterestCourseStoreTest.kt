package com.bbolbbol.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** 관심사 코스 저장소(InterestCourseStore.kt)의 저장 형식: 글자(JSON)로 바꿨다가 다시 읽기, 못 읽는 값, 코스 바꿔 끼우기 */
class InterestCourseStoreTest {
    private fun course(category: String, first: Long, count: Int = 3) = SavedCourse(
        category,
        (0 until count).map { i -> SavedStop(first + i, "$category${first + i}", 37.5 + i * 0.001, 127.0 + i * 0.002) },
    )

    // 저장한 값을 다시 읽으면 그대로: 관심사 순서, 코스 순서, 장소의 순서와 id·이름·좌표
    @Test
    fun savedCoursesSurviveARoundTrip() {
        val saved = SavedCourses(
            interests = listOf("PARK", "HERITAGE", "CAFE"),
            courses = listOf(course("CAFE", first = 11, count = 5), course("PARK", first = 21)),
        )
        val read = readSavedCourses(writeSavedCourses(saved))
        assertEquals(saved, read)
        assertEquals(listOf(11L, 12L, 13L, 14L, 15L), read.courses.first().stops.map { it.placeId })
        assertEquals(saved.courses.first().stops[1], read.courses.first().stops[1])
        assertEquals("CAFE12", read.courses.first().stops[1].name)
        // 빈 값도 그대로
        assertEquals(SavedCourses(), readSavedCourses(writeSavedCourses(SavedCourses())))
    }

    // 저장하는 글자의 모양 (앱을 올려도 읽을 수 있게 고정해 둠)
    @Test
    fun savedFormat() {
        val saved = SavedCourses(listOf("CAFE"), listOf(SavedCourse("CAFE", listOf(SavedStop(7, "카페 일곱", 37.5, 127.25)))))
        assertEquals(
            """{"interests":["CAFE"],"courses":[{"category":"CAFE","stops":[{"placeId":7,"name":"카페 일곱","lat":37.5,"lng":127.25}]}]}""",
            writeSavedCourses(saved),
        )
        // 나중에 칸이 늘어난 값(모르는 키)이나 칸이 빠진 값도 읽음
        val newer = """{"interests":["CAFE"],"courses":[{"category":"CAFE","madeAt":"2026-12-10","stops":[{"placeId":7,"name":"카페 일곱","lat":37.5,"lng":127.25,"visited":true}]}],"version":2}"""
        assertEquals(saved, readSavedCourses(newer))
        assertEquals(SavedCourses(interests = listOf("CAFE")), readSavedCourses("""{"interests":["CAFE"]}"""))
    }

    // 저장한 적이 없거나(null) 못 읽는 값이면 빈 값 → 다음에 마이 탭에 들어올 때 코스를 새로 만듦
    @Test
    fun unreadableValueStartsEmpty() {
        assertEquals(SavedCourses(), readSavedCourses(null))
        assertEquals(SavedCourses(), readSavedCourses(""))
        assertEquals(SavedCourses(), readSavedCourses("깨진 값"))
        assertEquals(SavedCourses(), readSavedCourses("[]"))
        assertEquals(SavedCourses(), readSavedCourses("""{"courses":[{"category":"CAFE"}]}""")) // 장소 목록이 없는 코스
    }

    // 코스는 카테고리마다 하나: 같은 카테고리를 다시 넣으면 그 자리에서 바뀌고(새 코스 받기), 다른 카테고리는 그대로
    @Test
    fun oneCoursePerCategory() {
        val cafes = course("CAFE", first = 11)
        val parks = course("PARK", first = 21)
        val newCafes = course("CAFE", first = 31, count = 4)
        val two = SavedCourses(listOf("CAFE", "PARK")).withCourse(cafes).withCourse(parks)
        assertEquals(listOf(cafes, parks), two.courses)
        val renewed = two.withCourse(newCafes)
        assertEquals(listOf(newCafes, parks), renewed.courses)
        assertEquals(listOf("CAFE", "PARK"), renewed.interests)
    }

    // 관심사를 바꿔도 만들어 둔 코스는 지우지 않음 (다시 고르면 하던 코스가 돌아옴)
    @Test
    fun changingInterestsKeepsCourses() {
        val cafes = course("CAFE", first = 11)
        val saved = SavedCourses(listOf("CAFE"), listOf(cafes))
        val changed = saved.withInterests(listOf("PARK"))
        assertEquals(listOf("PARK"), changed.interests)
        assertEquals(listOf(cafes), changed.courses)
        assertEquals(saved, changed.withInterests(listOf("CAFE")))
    }
}
