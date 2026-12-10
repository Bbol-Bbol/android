package com.bbolbbol.app.ui.course

import com.bbolbbol.app.data.FakeCalls
import com.bbolbbol.app.data.MakeAttempt
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.SavedCourse
import com.bbolbbol.app.data.SavedCourses
import com.bbolbbol.app.data.SavedStop
import com.bbolbbol.app.data.createApiService
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 관심사 코스(ui/course/InterestCourse.kt)의 규칙: 코스 목록 고르기, 추천 응답으로 코스 만들기, 저장한 장소 id로 진행률 맞추기,
 * 의뢰서 띠의 코스 고르기, 먼 코스와 다시 만들어 볼 자리, 안내 문구, 서버 요청의 모양(반경 상한). 궁궐 순례와 같이 쓰는 진행률 규칙은 CourseProgressTest
 */
class InterestCourseTest {
    private val cafeKind = interestCourseKind("CAFE")!!
    private val parkKind = interestCourseKind("PARK")!!

    /** 위도 1도의 길이(m). distanceMeters와 같은 지구 반지름(6,371km) 기준 */
    private val metersPerDegree = 2 * Math.PI * 6_371_000 / 360

    /** 저장해 둔 코스: id가 first부터 차례로인 장소 count곳. 장소끼리는 위도 0.001도(약 111m)씩 떨어져 있음 */
    private fun saved(category: String, first: Long, count: Int = 5) = SavedCourse(
        category,
        (0 until count).map { i -> SavedStop(first + i, "$category${first + i}", 37.5 + i * 0.001, 127.0) },
    )

    private val cafes = saved("CAFE", first = 101)
    private val cafeCourse = interestCourse(cafeKind, cafes)!!

    /** 저장해 둔 장소 자리의 서버 장소 */
    private fun place(stop: SavedStop, visited: Boolean = false, id: Long = stop.placeId, name: String = stop.name, north: Double = 0.0) = Place(
        placeId = id, name = name, lat = stop.lat + north / metersPerDegree, lng = stop.lng, isHot = false, isCompleted = false,
        category = "CAFE", radius = 100, expectedPoint = if (visited) 50 else 100, visitedBefore = visited,
    )

    /** 추천 장소 하나 */
    private fun recommended(id: Long, category: String = "CAFE", visited: Boolean = false, today: Boolean = false) = RecommendedPlace(
        placeId = id, name = "$category$id", lat = 37.5 + id * 0.0001, lng = 127.0, expectedPoint = if (visited) 50 else 100,
        isCompleted = today, isHot = false, category = category, distance = id * 10, radius = 120, visitedBefore = visited || today,
    )

    private fun interestSection(category: String, vararg places: RecommendedPlace) =
        RecommendationSection(type = "INTEREST", title = "$category 추천", category = category, places = places.toList())

    // ---------------- 코스 틀 ----------------

    // 일곱 카테고리의 코스 이름. 유적지는 궁궐 순례를 쓰므로 틀이 없음
    @Test
    fun kindsCoverEveryInterestCategoryButHeritage() {
        assertEquals(
            mapOf(
                "CAFE" to "카페 탐방", "PARK" to "공원 산책", "SHOPPING" to "쇼핑 나들이", "MOVIE" to "영화관 투어",
                "LIBRARY" to "도서관 순례", "STUDY_CAFE" to "스터디카페 탐방", "MUSEUM" to "박물관 순례",
            ),
            INTEREST_COURSE_KINDS.associate { it.category to it.title },
        )
        assertNull(interestCourseKind("HERITAGE"))
        assertNull(interestCourseKind("EVENT"))
        assertEquals("INTEREST_CAFE", cafeKind.code)
        assertEquals("카페", cafeKind.placeWord)
    }

    // 배지 한 글자(이름의 첫 글자)가 코스끼리, 궁궐 순례의 "궁"과도 겹치지 않음
    @Test
    fun badgesDoNotCollide() {
        val badges = INTEREST_COURSE_KINDS.map { it.title.take(1) } + PALACE_TOUR.badge
        assertEquals(listOf("카", "공", "쇼", "영", "도", "스", "박", "궁"), badges)
        assertEquals(badges.size, badges.toSet().size)
        // 코스 코드도 서로 다르고 궁궐 순례와 다름
        assertEquals(INTEREST_COURSE_KINDS.size + 1, (INTEREST_COURSE_KINDS.map { it.code } + PALACE_TOUR.code).toSet().size)
    }

    // 저장해 둔 장소 목록으로 만든 코스: 순서 그대로, 장소마다 저장한 id를 들고 있음. 칭호는 없음
    @Test
    fun courseFromSavedStopsKeepsOrderAndIds() {
        assertEquals("INTEREST_CAFE", cafeCourse.code)
        assertEquals("카페 탐방", cafeCourse.title)
        assertEquals("카", cafeCourse.badge)
        assertEquals("CAFE", cafeCourse.category)
        assertEquals(listOf(101L, 102L, 103L, 104L, 105L), cafeCourse.stops.map { it.placeId })
        assertEquals(cafes.stops.map { it.name }, cafeCourse.stops.map { it.name })
        assertEquals(cafes.stops[2].lat, cafeCourse.stops[2].lat, 0.0)
        assertNull(cafeCourse.completionTitle)
        // 궁궐 순례는 그대로: 장소 id 없이 이름과 좌표만, 완주 칭호는 궁궐 지킴이
        assertTrue(PALACE_TOUR.stops.all { it.placeId == null })
        assertEquals("궁궐 지킴이", PALACE_TOUR.completionTitle)
        // 장소가 3곳보다 적은 저장값(깨진 값)은 코스가 아님
        assertNull(interestCourse(cafeKind, saved("CAFE", first = 1, count = 2)))
        assertNotNull(interestCourse(cafeKind, saved("CAFE", first = 1, count = 3)))
    }

    // ---------------- 코스 목록 고르기 ----------------

    // 관심사가 없으면(온보딩을 못 받았을 때도 빈 목록) 궁궐 순례 하나: 전과 같음
    @Test
    fun noInterestsMeansPalaceTourOnly() {
        val only = courseEntries(emptyList()).single()
        assertEquals("PALACE_TOUR", only.code)
        assertEquals("궁궐 순례", only.title)
        assertEquals("궁", only.badge)
        assertSame(PALACE_TOUR, only.course)
        assertFalse(only.fromInterest)
        assertFalse(only.generated)
        // 저장해 둔 코스가 있어도 관심사에 없으면 목록에 넣지 않음
        assertEquals(listOf("PALACE_TOUR"), courseEntries(emptyList(), listOf(cafes)).map { it.code })
    }

    // 관심 카테고리를 고른 순서대로. 유적지가 없으면 궁궐 순례를 맨 끝에 붙임
    @Test
    fun entriesFollowInterestOrderWithPalaceTourLast() {
        val entries = courseEntries(listOf("PARK", "CAFE"))
        assertEquals(listOf("INTEREST_PARK", "INTEREST_CAFE", "PALACE_TOUR"), entries.map { it.code })
        assertEquals(listOf("공원 산책", "카페 탐방", "궁궐 순례"), entries.map { it.title })
        assertEquals(listOf("공", "카", "궁"), entries.map { it.badge })
        assertEquals(listOf(true, true, false), entries.map { it.fromInterest })
        assertEquals(listOf(true, true, false), entries.map { it.generated })
        // 아직 만들지 않은 관심사 코스는 자리만 있고 코스가 없음
        assertEquals(listOf(null, null, PALACE_TOUR), entries.map { it.course })
    }

    // 유적지를 골랐으면 그 자리에 궁궐 순례 (고정 다섯 궁 그대로, 새로 만들지 않음). 맨 끝에 또 붙이지 않음
    @Test
    fun heritageInterestBecomesPalaceTourInPlace() {
        val entries = courseEntries(listOf("CAFE", "HERITAGE", "MUSEUM"))
        assertEquals(listOf("INTEREST_CAFE", "PALACE_TOUR", "INTEREST_MUSEUM"), entries.map { it.code })
        val palace = entries[1]
        assertSame(PALACE_TOUR, palace.course)
        assertTrue(palace.fromInterest) // 관심사에서 왔다는 표시는 붙음
        assertFalse(palace.generated) // 새 코스 받기는 없음
        assertEquals(listOf("PALACE_TOUR"), courseEntries(listOf("HERITAGE")).map { it.code })
    }

    // 앱이 모르는 카테고리 코드는 건너뛰고, 같은 코드가 두 번 와도 한 자리
    @Test
    fun unknownAndRepeatedInterestsAreSkipped() {
        assertEquals(listOf("INTEREST_CAFE", "PALACE_TOUR"), courseEntries(listOf("RESTAURANT", "CAFE", "CAFE", "")).map { it.code })
        assertEquals(listOf("PALACE_TOUR"), courseEntries(listOf("HERITAGE", "HERITAGE")).map { it.code })
    }

    // 저장해 둔 코스는 그 카테고리의 자리에 붙음. 관심사에서 뺀 카테고리의 코스는 목록에 없음
    @Test
    fun savedCoursesFillTheirEntries() {
        val parks = saved("PARK", first = 201, count = 3)
        val entries = courseEntries(listOf("CAFE", "LIBRARY"), listOf(parks, cafes))
        assertEquals(listOf("INTEREST_CAFE", "INTEREST_LIBRARY", "PALACE_TOUR"), entries.map { it.code })
        assertEquals(cafeCourse, entries[0].course)
        assertNull(entries[1].course)
        // 휴대폰에 저장한 값(관심사 + 코스)으로 만든 목록도 같음
        assertEquals(entries, courseEntries(SavedCourses(listOf("CAFE", "LIBRARY"), listOf(parks, cafes))))
        // 깨진 저장값(2곳)은 아직 못 만든 자리로 봄 → 다시 만듦
        assertNull(courseEntries(listOf("CAFE"), listOf(saved("CAFE", first = 1, count = 2))).first().course)
    }

    // 지금 돌 수 있는 코스: 목록 순서 그대로, 아직 못 만든 자리는 빠짐
    @Test
    fun activeCoursesKeepEntryOrder() {
        val parks = saved("PARK", first = 201)
        val parkCourse = interestCourse(parkKind, parks)!!
        assertEquals(listOf(PALACE_TOUR), activeCourses(SavedCourses()))
        assertEquals(listOf(parkCourse, PALACE_TOUR, cafeCourse), activeCourses(SavedCourses(listOf("PARK", "HERITAGE", "LIBRARY", "CAFE"), listOf(cafes, parks))))
        // 관심사에서 뺀 카테고리의 코스는 돌지 않음
        assertEquals(listOf(PALACE_TOUR), activeCourses(SavedCourses(emptyList(), listOf(cafes, parks))))
    }

    // 칩을 고르지 않았으면 코스가 실제로 있는 첫 자리. 관심사 코스를 하나도 못 만들었으면 궁궐 순례
    @Test
    fun firstMadeCourseIsShownUntilAChipIsPicked() {
        val parks = saved("PARK", first = 201)
        // 코스를 아직 하나도 못 만듦 (내 위치를 기다리는 중 등) → 빈 칸 대신 궁궐 순례
        val none = courseEntries(listOf("CAFE", "PARK"))
        assertEquals("PALACE_TOUR", selectedEntry(none, null).code)
        // 첫 관심사(카페)는 못 만들었고 둘째(공원)는 만듦 → 공원 산책
        assertEquals("INTEREST_PARK", selectedEntry(courseEntries(listOf("CAFE", "PARK"), listOf(parks)), null).code)
        // 첫 관심사의 코스가 있으면 그 코스. 유적지를 맨 앞에 골랐으면 궁궐 순례가 첫 자리
        assertEquals("INTEREST_CAFE", selectedEntry(courseEntries(listOf("CAFE", "PARK"), listOf(cafes, parks)), null).code)
        assertEquals("PALACE_TOUR", selectedEntry(courseEntries(listOf("HERITAGE", "CAFE"), listOf(cafes)), null).code)
        // 관심사가 없으면 궁궐 순례 하나
        assertEquals("PALACE_TOUR", selectedEntry(courseEntries(emptyList()), null).code)
    }

    // 칩으로 고르면 그 자리 (아직 못 만든 코스의 자리여도). 고른 코스가 목록에서 빠지면 다시 코스가 있는 첫 자리
    @Test
    fun pickedChipIsShown() {
        val entries = courseEntries(listOf("CAFE", "PARK"), listOf(cafes))
        assertEquals("INTEREST_PARK", selectedEntry(entries, "INTEREST_PARK").code)
        assertNull(selectedEntry(entries, "INTEREST_PARK").course)
        assertEquals("PALACE_TOUR", selectedEntry(entries, "PALACE_TOUR").code)
        assertEquals("INTEREST_CAFE", selectedEntry(entries, "INTEREST_MUSEUM").code)
        assertEquals("PALACE_TOUR", selectedEntry(courseEntries(listOf("CAFE", "PARK")), "INTEREST_MUSEUM").code)
        assertEquals("PALACE_TOUR", selectedEntry(courseEntries(emptyList()), "INTEREST_CAFE").code)
    }

    // ---------------- 코스를 만들 내 위치: 먼 코스, 다시 만들어 볼 자리 ----------------

    /** (lat, lng)에서 북쪽으로 meters만큼 간 자리 */
    private fun northOf(lat: Double, lng: Double, meters: Double) = CourseSpot(lat + meters / metersPerDegree, lng)

    // 지금 있는 곳이 코스 가운데에서 3km 넘게 떨어져 있으면 먼 코스 (완주 전에도 새 코스를 받을 수 있음)
    @Test
    fun courseIsFarBeyondThreeKilometers() {
        val center = courseCenter(cafeCourse)
        assertEquals(37.502, center.lat, 1e-9) // 다섯 곳의 가운데
        assertEquals(127.0, center.lng, 1e-9)
        assertFalse(courseFar(cafeCourse, CourseSpot(center.lat, center.lng)))
        assertFalse(courseFar(cafeCourse, northOf(center.lat, center.lng, 2_900.0)))
        assertTrue(courseFar(cafeCourse, northOf(center.lat, center.lng, 3_100.0)))
        assertTrue(courseFar(cafeCourse, northOf(center.lat, center.lng, -12_000.0))) // 집에서 만든 코스를 다른 동네에서 엶
        // 코스의 첫 장소 옆에 있어도 기준은 가운데 (첫 장소는 가운데에서 약 220m)
        assertFalse(courseFar(cafeCourse, CourseSpot(cafes.stops.first().lat, cafes.stops.first().lng)))
    }

    // 아직 코스가 없는 자리만 만들어 봄. 못 만들었던 카테고리는 그 자리에서 500m 넘게 움직여야 다시 받음
    @Test
    fun missingCoursesAreRetriedOnlyAfterMoving() {
        val entries = courseEntries(listOf("CAFE", "PARK", "MUSEUM"), listOf(cafes)) // 카페만 만들어 둠
        val here = CourseSpot(37.5, 127.0)
        // 만들어 본 적이 없으면 못 만든 자리 모두 (만든 코스와 궁궐 순례는 빼고)
        assertEquals(listOf("INTEREST_PARK", "INTEREST_MUSEUM"), coursesToMake(entries, emptyMap(), here).map { it.code })

        // 공원은 여기서 장소가 적었고, 박물관은 여기서 요청이 실패했음 → 같은 자리에서는 둘 다 다시 받지 않음
        val attempts = mapOf("PARK" to MakeAttempt(37.5, 127.0, failed = false), "MUSEUM" to MakeAttempt(37.5, 127.0, failed = true))
        assertEquals(emptyList<String>(), coursesToMake(entries, attempts, here).map { it.code })
        assertEquals(emptyList<String>(), coursesToMake(entries, attempts, northOf(37.5, 127.0, 400.0)).map { it.code })
        // 500m 넘게 움직이면 다시 받음
        assertEquals(listOf("INTEREST_PARK", "INTEREST_MUSEUM"), coursesToMake(entries, attempts, northOf(37.5, 127.0, 600.0)).map { it.code })
        // 카테고리마다 따로: 공원만 여기서 못 만들었으면 박물관은 받음
        assertEquals(listOf("INTEREST_MUSEUM"), coursesToMake(entries, attempts - "MUSEUM", here).map { it.code })
        // 만들어 둔 코스의 카테고리는 기억이 남아 있어도 다시 만들지 않음
        assertEquals(emptyList<String>(), coursesToMake(entries, attempts + ("CAFE" to MakeAttempt(30.0, 120.0, failed = true)), here).map { it.code })
    }

    // 못 만든 시도를 기억해 두는 값과, 다시 들어왔을 때 보일 까닭
    @Test
    fun makeAttemptRemembersWhyAndWhere() {
        val at = CourseSpot(37.5, 127.0)
        val made = draftInterestCourse("CAFE", listOf(interestSection("CAFE", recommended(1), recommended(2), recommended(3))))
        assertNull(makeAttemptOf(made, at)) // 만들었으면 기억을 지움
        assertEquals(MakeAttempt(37.5, 127.0, failed = false), makeAttemptOf(CourseDraft.Short, at))
        assertEquals(MakeAttempt(37.5, 127.0, failed = true), makeAttemptOf(null, at))
        assertEquals(CourseNotice.TOO_FEW, attemptNotice(MakeAttempt(37.5, 127.0, failed = false)))
        assertEquals(CourseNotice.FAILED, attemptNotice(MakeAttempt(37.5, 127.0, failed = true)))
    }

    // ---------------- 추천 응답 → 코스 ----------------

    // 그 카테고리의 관심 구역에서 받은 순서대로. 저장할 값(id, 이름, 좌표)과 지금 진행률이 같이 나옴
    @Test
    fun draftUsesTheInterestSectionOfThatCategory() {
        val sections = listOf(
            RecommendationSection(type = "AGE_GENDER", title = "20대 남성에게 인기", places = listOf(recommended(900), recommended(901), recommended(902))),
            interestSection("PARK", recommended(301, "PARK"), recommended(302, "PARK"), recommended(303, "PARK")),
            interestSection("CAFE", recommended(5), recommended(3), recommended(9), recommended(1)),
            RecommendationSection(type = "CURATED", title = "뽈뽈 추천", places = listOf(recommended(7))),
        )
        val draft = draftInterestCourse("CAFE", sections) as CourseDraft.Made
        assertEquals("CAFE", draft.saved.category)
        assertEquals(listOf(5L, 3L, 9L, 1L), draft.saved.stops.map { it.placeId })
        assertEquals(SavedStop(5, "CAFE5", 37.5 + 5L * 0.0001, 127.0), draft.saved.stops.first())
        // 진행률: 네 곳 모두 안 가 봄 → 0/4, 다음은 첫 장소. 다음 목적지를 수락할 때 쓸 값(인증 반경, 예상 점수)도 들어 있음
        assertEquals(0, draft.progress.done)
        assertEquals(4, draft.progress.total)
        assertEquals(5L, draft.progress.nextPlace?.placeId)
        assertEquals(120, draft.progress.nextPlace?.radius)
        assertEquals(100, draft.progress.nextPlace?.expectedPoint)
        assertEquals("CAFE", draft.progress.nextPlace?.category)
        assertEquals(draft.saved.stops.map { it.placeId }, draft.progress.items.map { it.stop.placeId })
        // 공원 코스는 공원 구역으로
        assertEquals(listOf(301L, 302L, 303L), (draftInterestCourse("PARK", sections) as CourseDraft.Made).saved.stops.map { it.placeId })
    }

    // 장소가 3곳보다 적거나 구역이 아예 없으면(3km 안에 없음) 만들지 않음
    @Test
    fun draftNeedsAtLeastThreePlaces() {
        assertEquals(CourseDraft.Short, draftInterestCourse("CAFE", listOf(interestSection("CAFE", recommended(1), recommended(2)))))
        assertEquals(CourseDraft.Short, draftInterestCourse("CAFE", listOf(interestSection("PARK", recommended(1, "PARK"), recommended(2, "PARK"), recommended(3, "PARK")))))
        assertEquals(CourseDraft.Short, draftInterestCourse("CAFE", emptyList()))
        assertTrue(draftInterestCourse("CAFE", listOf(interestSection("CAFE", recommended(1), recommended(2), recommended(3)))) is CourseDraft.Made)
        // 관심 구역이 아닌 구역(같은 카테고리 값이 붙어 있어도)과, 관심사 코스가 없는 카테고리는 쓰지 않음
        val notInterest = RecommendationSection(type = "CURATED", title = "뽈뽈 추천", category = "CAFE", places = listOf(recommended(1), recommended(2), recommended(3)))
        assertEquals(CourseDraft.Short, draftInterestCourse("CAFE", listOf(notInterest)))
        val heritage = interestSection("HERITAGE", recommended(1, "HERITAGE"), recommended(2, "HERITAGE"), recommended(3, "HERITAGE"))
        assertEquals(CourseDraft.Short, draftInterestCourse("HERITAGE", listOf(heritage)))
    }

    // 서버가 더 많이 줘도 다섯 곳까지, 같은 장소가 두 번 와도 한 번만
    @Test
    fun draftTakesAtMostFiveDistinctPlaces() {
        val many = interestSection("CAFE", recommended(1), recommended(2), recommended(2), recommended(3), recommended(4), recommended(5), recommended(6))
        val draft = draftInterestCourse("CAFE", listOf(many)) as CourseDraft.Made
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), draft.saved.stops.map { it.placeId })
        assertEquals(5, INTEREST_COURSE_SIZE)
        assertEquals(3, INTEREST_COURSE_MIN)
    }

    // 처음 만들 때는 가 본 곳도 넣음: 그곳은 처음부터 도장이 찍혀 있고 다음 목적지는 안 가 본 첫 장소
    @Test
    fun firstDraftKeepsVisitedPlacesAsDone() {
        val section = interestSection("CAFE", recommended(1), recommended(2), recommended(3, visited = true), recommended(4, today = true))
        val draft = draftInterestCourse("CAFE", listOf(section)) as CourseDraft.Made
        assertEquals(listOf(1L, 2L, 3L, 4L), draft.saved.stops.map { it.placeId })
        assertEquals(2, draft.progress.done)
        assertEquals(1L, draft.progress.nextPlace?.placeId)
        assertFalse(draft.progress.complete)
    }

    // 완주 뒤 새 코스: 안 가 본 곳으로만 만듦. 안 가 본 곳이 3곳보다 적으면 만들지 않음 (받자마자 다시 완주가 되지 않게)
    @Test
    fun renewedDraftUsesOnlyUnvisitedPlaces() {
        val mixed = interestSection("CAFE", recommended(11), recommended(12), recommended(13), recommended(1, visited = true), recommended(2, today = true))
        val draft = draftInterestCourse("CAFE", listOf(mixed), freshOnly = true) as CourseDraft.Made
        assertEquals(listOf(11L, 12L, 13L), draft.saved.stops.map { it.placeId })
        assertEquals(0, draft.progress.done)
        assertEquals(3, draft.progress.total)
        // 안 가 본 곳이 둘뿐 → 새 코스 없음. 같은 응답으로 처음 만들 때는 만들어짐
        val fewNew = interestSection("CAFE", recommended(11), recommended(12), recommended(1, visited = true), recommended(2, visited = true))
        assertEquals(CourseDraft.Short, draftInterestCourse("CAFE", listOf(fewNew), freshOnly = true))
        assertTrue(draftInterestCourse("CAFE", listOf(fewNew)) is CourseDraft.Made)
        // 주변을 다 가 봤으면 새 코스 없음
        val allDone = interestSection("CAFE", recommended(1, visited = true), recommended(2, visited = true), recommended(3, visited = true))
        assertEquals(CourseDraft.Short, draftInterestCourse("CAFE", listOf(allDone), freshOnly = true))
    }

    // ---------------- 진행률: 저장한 장소 id로 먼저 맞춤 ----------------

    // 저장한 id의 장소가 있으면 그 장소. 이름이 바뀌었거나 좌표가 조금 달라져도 같은 곳
    @Test
    fun matchesBySavedPlaceIdFirst() {
        val stop = cafeCourse.stops[0]
        val renamed = place(cafes.stops[0], name = "이름이 바뀐 카페", north = 500.0)
        assertEquals(renamed, matchStop(listOf(renamed), stop))
        // 같은 이름의 더 가까운 다른 장소(id가 다름)가 있어도 저장한 id가 먼저
        val twin = place(cafes.stops[0], id = 999)
        val mine = place(cafes.stops[0], north = 150.0)
        assertEquals(mine, matchStop(listOf(twin, mine), stop))
    }

    // 저장한 id가 목록에 없으면(DB를 새로 채워 id가 바뀜) 이름과 좌표로 찾음. 그것도 없으면 "준비 중"
    @Test
    fun fallsBackToNameAndPositionWhenIdIsGone() {
        val stop = cafeCourse.stops[0]
        val reseeded = place(cafes.stops[0], id = 5001, north = 30.0)
        assertEquals(reseeded, matchStop(listOf(reseeded), stop))
        assertNull(matchStop(listOf(place(cafes.stops[0], id = 5001, name = "다른 카페")), stop))
        assertNull(matchStop(listOf(place(cafes.stops[0], id = 5001, north = 250.0)), stop))
        assertNull(matchStop(emptyList(), stop))
    }

    // 관심사 코스의 진행률: 궁궐 순례와 같은 규칙. 완주는 다 가 봤을 때(done == total)
    @Test
    fun progressCountsVisitedStops() {
        fun places(visited: Set<Long>, missing: Set<Long> = emptySet()) =
            cafes.stops.filter { it.placeId !in missing }.map { place(it, visited = it.placeId in visited) }

        val two = courseProgress(cafeCourse, places(visited = setOf(101, 103)))
        assertEquals(2, two.done)
        assertEquals(5, two.total)
        assertEquals(102L, two.nextPlace?.placeId)
        assertFalse(two.complete)
        assertEquals("2/5 · 다음: CAFE102", courseCardText(two))

        val all = courseProgress(cafeCourse, places(visited = setOf(101, 102, 103, 104, 105)))
        assertTrue(all.complete)
        assertEquals("5/5 · 완주했어요!", courseCardText(all))
        // 마지막 한 곳을 인증하면 완주 (서버를 다시 부르지 않고 셈)
        assertTrue(courseProgress(cafeCourse, places(visited = setOf(101, 102, 103, 104))).afterVisit(105).complete)
        // 서버에서 사라진 곳이 남아 있으면 완주가 아님
        val gone = courseProgress(cafeCourse, places(visited = setOf(101, 102, 103, 104), missing = setOf(105)))
        assertEquals(4, gone.done)
        assertFalse(gone.complete)
        assertNull(gone.next)
        // 세 곳짜리 코스
        val small = interestCourse(cafeKind, saved("CAFE", first = 1, count = 3))!!
        assertEquals(3, courseProgress(small, emptyList()).total)
    }

    // ---------------- 의뢰서 띠의 코스 고르기 ----------------

    // 연 장소가 저장해 둔 관심사 코스의 장소면 그 코스. 장소 id로 찾고, id가 달라도 이름과 자리가 같으면 찾음
    @Test
    fun candidateFindsInterestCourseByPlaceId() {
        val courses = listOf(cafeCourse, PALACE_TOUR)
        val stop = cafes.stops[1]
        assertEquals(cafeCourse, courseCandidate("이름이 바뀐 카페", 37.0, 127.5, courses, placeId = stop.placeId))
        assertEquals(cafeCourse, courseCandidate(stop.name, stop.lat, stop.lng, courses, placeId = 7777))
        assertEquals(cafeCourse, courseCandidate(stop.name, stop.lat, stop.lng, courses))
        // 코스 장소가 아닌 곳은 띠 없음
        assertNull(courseCandidate("동네 카페", 37.4, 127.1, courses, placeId = 7777))
        // 궁은 전과 같이 이름과 자리로 (장소 id를 넘겨도)
        val gyeongbok = PALACE_TOUR.stops[0]
        assertEquals(PALACE_TOUR, courseCandidate("경복궁", gyeongbok.lat, gyeongbok.lng, courses, placeId = 42))
        // 만들어 둔 관심사 코스가 없으면 궁궐 순례만 봄
        assertNull(courseCandidate(stop.name, stop.lat, stop.lng, activeCourses(SavedCourses(listOf("CAFE"))), placeId = stop.placeId))
    }

    // 한 장소가 두 코스에 들면 관심사 순서가 앞선 코스 하나만
    @Test
    fun candidatePicksTheEarlierCourseWhenAPlaceIsInTwo() {
        // 카페 코스의 첫 장소(id 101)를 공원 코스에도 넣어 둠
        val parks = SavedCourse("PARK", listOf(cafes.stops[0]) + saved("PARK", first = 201, count = 2).stops)
        val parkCourse = interestCourse(parkKind, parks)!!
        val shared = cafes.stops[0]
        val cafeFirst = activeCourses(SavedCourses(listOf("CAFE", "PARK"), listOf(cafes, parks)))
        val parkFirst = activeCourses(SavedCourses(listOf("PARK", "CAFE"), listOf(cafes, parks)))
        assertEquals(cafeCourse, courseCandidate(shared.name, shared.lat, shared.lng, cafeFirst, placeId = shared.placeId))
        assertEquals(parkCourse, courseCandidate(shared.name, shared.lat, shared.lng, parkFirst, placeId = shared.placeId))
        // 한 코스에만 있는 장소는 순서와 상관없이 그 코스
        assertEquals(parkCourse, courseCandidate("PARK201", 37.5 + 0.0, 127.0, cafeFirst, placeId = 201))
    }

    // 관심사 코스의 띠: "(카) 카페 탐방 2/5 · 다음: ○○ ›". 문구 규칙은 궁궐 순례와 같음
    @Test
    fun stripForInterestCourse() {
        val progress = courseProgress(cafeCourse, cafes.stops.map { place(it, visited = it.placeId in setOf(101L, 102L)) })
        val strip = courseStrip(cafeCourse, progress, placeId = 105)!!
        assertEquals("카페 탐방 2/5 · 다음: CAFE103 ›", strip.text)
        assertEquals("카", strip.badge)
        assertTrue(strip.clickable)
        assertEquals("카페 탐방 2/5 · 여기가 다음 목적지", courseStrip(cafeCourse, progress, placeId = 103)!!.text)
        assertNull(courseStrip(cafeCourse, progress, placeId = 999))
        val done = courseProgress(cafeCourse, cafes.stops.map { place(it, visited = true) })
        assertEquals("카페 탐방 완주! 5/5", courseStrip(cafeCourse, done, placeId = 101)!!.text)
        assertEquals("카페 탐방 · 진행 상황을 확인하는 중…", CourseUi(cafeCourse).strip(101)!!.text)
    }

    // 완주 칭호는 궁궐 순례의 띠가 떠 있을 때만 그 진행률을 봄: 관심사 코스의 띠 진행률은 칭호 쪽에 넘어가지 않음
    @Test
    fun onlyThePalaceTourStripFeedsTheTitle() {
        val cafeProgress = courseProgress(cafeCourse, cafes.stops.map { place(it, visited = true) })
        assertNull(CourseUi(cafeCourse, cafeProgress).progressOf(PALACE_TOUR))
        assertSame(cafeProgress, CourseUi(cafeCourse, cafeProgress).progressOf(cafeCourse))
        val palaceProgress = courseProgress(PALACE_TOUR, emptyList())
        assertSame(palaceProgress, CourseUi(PALACE_TOUR, palaceProgress).progressOf(PALACE_TOUR))
        assertNull(CourseUi(PALACE_TOUR).progressOf(PALACE_TOUR)) // 받는 중
        assertNull(CourseUi().progressOf(PALACE_TOUR)) // 띠 없음
    }

    // ---------------- 안내 문구 ----------------

    // 받침이 있으면 "이", 없으면 "가"
    @Test
    fun subjectParticleFollowsTheLastSyllable() {
        assertEquals(
            listOf("카페가", "공원이", "쇼핑센터가", "영화관이", "도서관이", "스터디카페가", "박물관이"),
            INTEREST_COURSE_KINDS.map { withSubject(it.placeWord) },
        )
        assertEquals("cafe가", withSubject("cafe"))
        assertEquals("", withSubject(""))
    }

    @Test
    fun noticeTexts() {
        assertEquals("주변에 카페가 적어요. 다른 동네에서 마이 탭을 열면 코스를 만들어요", courseNoticeText(CourseNotice.TOO_FEW, "카페", renewing = false))
        assertEquals("주변에 안 가 본 공원이 적어요. 다른 동네에서 다시 받아 보세요", courseNoticeText(CourseNotice.NOTHING_NEW, "공원", renewing = true))
        assertEquals("코스를 만들지 못했어요. 다시 시도해 주세요", courseNoticeText(CourseNotice.FAILED, "카페", renewing = false))
        assertEquals("새 코스를 받지 못했어요. 다시 눌러 주세요", courseNoticeText(CourseNotice.FAILED, "카페", renewing = true))
        assertEquals("내 위치를 확인한 뒤 다시 눌러 주세요", courseNoticeText(CourseNotice.NO_LOCATION, "카페", renewing = true))
    }

    // 아직 못 만든 코스의 한 줄: 위치를 모르면 기다린다는 안내, 알면 만드는 중, 못 만들었으면 그 까닭
    @Test
    fun emptyCourseText() {
        assertEquals("내 위치를 확인하면 주변 카페 코스를 만들어요", courseEmptyText("카페", CourseState(), locationKnown = false))
        assertEquals("주변 카페 코스를 만드는 중…", courseEmptyText("카페", CourseState(), locationKnown = true))
        assertEquals("주변 카페 코스를 만드는 중…", courseEmptyText("카페", CourseState(making = true), locationKnown = false))
        assertEquals(
            "주변에 도서관이 적어요. 다른 동네에서 마이 탭을 열면 코스를 만들어요",
            courseEmptyText("도서관", CourseState(notice = CourseNotice.TOO_FEW), locationKnown = true),
        )
        assertEquals(
            "코스를 만들지 못했어요. 다시 시도해 주세요",
            courseEmptyText("카페", CourseState(notice = CourseNotice.FAILED), locationKnown = true),
        )
        // [다시 시도]를 눌렀는데 새로 잰 내 위치를 아직 모름
        assertEquals("내 위치를 확인한 뒤 다시 눌러 주세요", courseEmptyText("카페", CourseState(notice = CourseNotice.NO_LOCATION), locationKnown = false))
    }

    // 지금 있는 곳에서 먼 코스의 한 줄
    @Test
    fun farCourseText() {
        val progress = courseProgress(cafeCourse, cafes.stops.mapIndexed { i, stop -> place(stop, visited = i < 2) })
        assertEquals("2/5 · 지금 있는 곳에서 멀어요", courseFarText(progress))
    }

    // ---------------- 서버 요청 ----------------

    private fun ok(data: String) = """{"success":true,"code":"COMMON200","message":"요청 성공","data":$data}"""

    private fun recommendedJson(id: Long, visited: Boolean) =
        """{"placeId":$id,"name":"카페$id","category":"CAFE","lat":37.5,"lng":127.0,"distance":${id * 100},"radius":100,"notifyRadius":150,"rewardPoint":100,"expectedPoint":${if (visited) 50 else 100},"isHot":false,"hotType":null,"visitedBefore":$visited,"isCompleted":false,"isAccepted":false,"reason":"관심 있는 카페 장소예요","badges":[{"type":"INTEREST","label":"카페"}]}"""

    // GET /users/me/onboarding의 interests를 고른 순서 그대로 받음
    @Test
    fun loadsInterestsInPickedOrder() {
        val calls = FakeCalls(200, ok("""{"ageGroup":"TWENTIES","gender":"MALE","interests":["PARK","HERITAGE","CAFE"],"onboardingCompleted":true}"""))
        val interests = runBlocking { loadInterests(createApiService(calls)) }.getOrThrow()
        assertEquals(listOf("PARK", "HERITAGE", "CAFE"), interests)
        assertEquals("GET", calls.requests.single().method)
        assertTrue(calls.requests.single().url.encodedPath.endsWith("/users/me/onboarding"))
        // 관심사를 안 고른 계정
        val none = FakeCalls(200, ok("""{"ageGroup":null,"gender":null,"interests":[],"onboardingCompleted":false}"""))
        assertEquals(emptyList<String>(), runBlocking { loadInterests(createApiService(none)) }.getOrThrow())
        // 요청이 실패하면 failure (마이페이지는 궁궐 순례만 보임)
        val failed = FakeCalls(500, """{"success":false,"code":"COMMON500","message":"서버 오류","data":null}""")
        assertTrue(runBlocking { loadInterests(createApiService(failed)) }.isFailure)
    }

    // GET /places/recommendations를 내 위치와 size=5로 한 번 부르고, 응답의 관심 구역으로 코스를 만듦
    @Test
    fun loadsRecommendationsOnceWithSizeFive() {
        val body = ok(
            """{"sections":[{"type":"AGE","title":"20대에게 인기","category":null,"places":[${recommendedJson(90, false)}]},""" +
                """{"type":"INTEREST","title":"카페 추천","category":"CAFE","places":[${recommendedJson(4, false)},${recommendedJson(2, false)},${recommendedJson(8, true)}]}]}""",
        )
        val calls = FakeCalls(200, body)
        val sections = runBlocking { loadInterestSections(37.5512, 126.9882, createApiService(calls)) }.getOrThrow()

        val url = calls.requests.single().url
        assertEquals("GET", calls.requests.single().method)
        assertTrue(url.encodedPath.endsWith("/places/recommendations"))
        assertEquals("37.5512", url.queryParameter("lat"))
        assertEquals("126.9882", url.queryParameter("lng"))
        assertEquals("5", url.queryParameter("size"))

        val draft = draftInterestCourse("CAFE", sections) as CourseDraft.Made
        assertEquals(listOf(4L, 2L, 8L), draft.saved.stops.map { it.placeId })
        assertEquals(listOf("카페4", "카페2", "카페8"), draft.saved.stops.map { it.name })
        assertEquals(1, draft.progress.done)
        assertEquals(4L, draft.progress.nextPlace?.placeId)
        // 공원을 골랐는데 주변에 공원이 없어 구역이 빠져서 옴 → 만들지 않음
        assertEquals(CourseDraft.Short, draftInterestCourse("PARK", sections))
    }

    // 추천 요청이 실패하면 "주변에 적어요"(구역 없음)가 아니라 실패로 돌려줌
    @Test
    fun recommendationFailureIsNotTreatedAsTooFew() {
        val calls = FakeCalls(500, """{"success":false,"code":"COMMON500","message":"서버 오류","data":null}""")
        assertTrue(runBlocking { loadInterestSections(37.5, 127.0, createApiService(calls)) }.isFailure)
    }

    // 관심사 코스의 진행률: 코스 장소를 덮는 원과 그 코스의 카테고리로 GET /places를 한 번, 응답에서 저장한 id로 맞춤
    @Test
    fun loadsInterestCourseProgressWithItsCategory() {
        fun placeJson(id: Long, name: String, visited: Boolean) =
            """{"placeId":$id,"name":"$name","category":"CAFE","lat":37.9,"lng":127.9,"distance":10,"radius":100,"notifyRadius":150,"rewardPoint":100,"expectedPoint":100,"isHot":false,"hotType":null,"visitedBefore":$visited,"isCompleted":false}"""
        // 이름과 좌표가 저장값과 달라도 id가 같으면 같은 곳: 101, 103은 가 봤고 105는 응답에 없음
        val calls = FakeCalls(200, ok("""{"places":[${placeJson(103, "새 이름", true)},${placeJson(101, "CAFE101", true)},${placeJson(102, "CAFE102", false)},${placeJson(104, "CAFE104", false)}]}"""))
        val result = runBlocking { loadCourseProgress(cafeCourse, createApiService(calls)) }.getOrThrow()

        val search = courseSearch(cafeCourse)
        val url = calls.requests.single().url
        assertTrue(url.encodedPath.endsWith("/places"))
        assertEquals("CAFE", url.queryParameter("category"))
        assertEquals(search.radius.toString(), url.queryParameter("radius"))
        assertEquals("200", url.queryParameter("size"))
        assertTrue(search.radius <= 5000)

        assertEquals(2, result.done)
        assertEquals(5, result.total)
        assertEquals(102L, result.nextPlace?.placeId)
        assertEquals(listOf(101L, 102L, 103L, 104L, null), result.items.map { it.place?.placeId })
    }

    // ---------------- 진행률 요청의 반경 상한 ----------------

    /** (37.5, 127.0)에서 동쪽으로 meters만큼(음수면 서쪽) 간 자리의 경도 */
    private fun eastOf(meters: Double) = 127.0 + meters / (metersPerDegree * Math.cos(Math.toRadians(37.5)))

    /** 흩어진 코스의 저장값: 만든 자리(37.5, 127.0)에서 서쪽 west(m)에 4곳(서로 2m쯤 떨어짐), 동쪽 east(m)에 1곳 */
    private fun scattered(west: Double, east: Double) = SavedCourse(
        "CAFE",
        (0 until 4).map { i -> SavedStop(401L + i, "서쪽${i + 1}", 37.5 + i * 0.00002, eastOf(-west)) } + SavedStop(405, "동쪽", 37.5, eastOf(east)),
    )

    private fun placeJson(stop: SavedStop, visited: Boolean) =
        """{"placeId":${stop.placeId},"name":"${stop.name}","category":"CAFE","lat":${stop.lat},"lng":${stop.lng},"distance":10,"radius":100,"notifyRadius":150,"rewardPoint":100,"expectedPoint":100,"isHot":false,"hotType":null,"visitedBefore":$visited,"isCompleted":false}"""

    // 추천은 만든 자리에서 3km 안의 장소를 주므로, 서쪽 3km에 4곳·동쪽 3km에 1곳이면 가운데에서 가장 먼 곳이 4.8km.
    // 여유 300m를 더하면 5.1km라 서버 상한(5000m)으로 자름 (넘겨 보내면 요청이 실패해 "불러오지 못했어요"가 됨). 다섯 곳은 모두 원 안
    @Test
    fun progressSearchRadiusIsCappedForScatteredStops() {
        val saved = scattered(west = 3_000.0, east = 3_000.0)
        val course = interestCourse(cafeKind, saved)!!
        val search = courseSearch(course)
        val center = GeoPoint(search.lat, search.lng)
        val farthest = course.stops.maxOf { distanceMeters(center, GeoPoint(it.lat, it.lng)) }
        assertEquals(4_800.0, farthest, 5.0)
        assertTrue(farthest + COURSE_SEARCH_MARGIN_M > COURSE_SEARCH_MAX_M) // 자르지 않으면 상한을 넘음
        assertEquals(5_000, search.radius)
        assertTrue(course.stops.all { distanceMeters(center, GeoPoint(it.lat, it.lng)) <= search.radius })

        // 요청은 반경 5000으로 나가고, 응답의 다섯 곳을 모두 찾음 ("준비 중" 없음)
        val calls = FakeCalls(200, ok("""{"places":[${saved.stops.joinToString(",") { placeJson(it, visited = it.name == "동쪽") }}]}"""))
        val result = runBlocking { loadCourseProgress(course, createApiService(calls)) }.getOrThrow()
        assertEquals("5000", calls.requests.single().url.queryParameter("radius"))
        assertEquals(5, result.items.count { it.place != null })
        assertEquals(1, result.done)
        assertEquals("서쪽1", result.next?.name)
    }

    // 가까이 모인 코스는 자르지 않음: 가장 먼 장소까지의 거리 + 여유 그대로
    @Test
    fun progressSearchRadiusIsNotCappedForNearbyStops() {
        val search = courseSearch(cafeCourse) // 약 111m 간격의 다섯 곳: 가운데에서 가장 먼 곳이 약 222m
        assertEquals(222.0 + COURSE_SEARCH_MARGIN_M, search.radius.toDouble(), 5.0)
        assertTrue(search.radius < COURSE_SEARCH_MAX_M)
    }

    // 상한보다 넓게 퍼진 코스(서버의 장소 좌표가 바뀌는 등): 원을 5000m로 자르고, 원 밖의 장소는 응답에 없어서 "준비 중".
    // 원 안의 곳을 다 가 보면 다음 목적지가 없지만 완주는 아님 → 카드는 "나머지는 준비 중"과 [새 코스 받기] (MyPageInterestCourseTest)
    @Test
    fun stopsOutsideTheCappedCircleAreNotReady() {
        val saved = scattered(west = 100.0, east = 12_000.0)
        val course = interestCourse(cafeKind, saved)!!
        val search = courseSearch(course)
        assertEquals(5_000, search.radius)
        val center = GeoPoint(search.lat, search.lng)
        val (inside, outside) = saved.stops.partition { distanceMeters(center, GeoPoint(it.lat, it.lng)) <= search.radius }
        assertEquals(listOf("서쪽1", "서쪽2", "서쪽3", "서쪽4"), inside.map { it.name })
        assertEquals(listOf("동쪽"), outside.map { it.name })

        // 서버는 원 안의 장소만 줌 (모두 가 본 곳)
        val calls = FakeCalls(200, ok("""{"places":[${inside.joinToString(",") { placeJson(it, visited = true) }}]}"""))
        val result = runBlocking { loadCourseProgress(course, createApiService(calls)) }.getOrThrow()
        assertEquals("5000", calls.requests.single().url.queryParameter("radius"))
        assertEquals(4, result.done)
        assertEquals(5, result.total)
        assertNull(result.items.last().place) // 동쪽 = 준비 중
        assertNull(result.nextPlace)
        assertFalse(result.complete)
        assertEquals("4/5 · 나머지는 준비 중", courseCardText(result))
    }
}
