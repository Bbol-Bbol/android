package com.bbolbbol.app.ui.course

import com.bbolbbol.app.data.FakeCalls
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.createApiService
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

/** 연작 퀘스트(ui/course/)의 규칙: 코스 장소 찾기, 진행률, 다음 목적지, 띠·카드 문구, 수락 값, 서버 요청의 모양 */
class CourseProgressTest {
    private val stops = PALACE_TOUR.stops
    private val gyeongbok = stops[0]
    private val changdeok = stops[1]
    private val changgyeong = stops[2]
    private val deoksu = stops[3]
    private val gyeonghui = stops[4]

    /** 위도 1도의 길이(m). distanceMeters와 같은 지구 반지름(6,371km) 기준 */
    private val metersPerDegree = 2 * Math.PI * 6_371_000 / 360

    /**
     * 코스 장소 stop 자리의 서버 장소.
     *   north = stop에서 북쪽으로 떨어진 거리(m), name = 서버가 준 이름, visited = 가 본 곳인지
     */
    private fun place(id: Long, stop: CourseStop, visited: Boolean = false, north: Double = 0.0, name: String = stop.name) = Place(
        placeId = id, name = name, lat = stop.lat + north / metersPerDegree, lng = stop.lng, isHot = false, isCompleted = false,
        category = "HERITAGE", radius = 300, expectedPoint = if (visited) 150 else 300, visitedBefore = visited,
    )

    /** 다섯 궁이 순서대로 id 1~5인 서버 장소 목록. visited = 가 본 곳의 id, missing = 서버에 없는 곳의 id */
    private fun palaces(visited: Set<Long> = emptySet(), missing: Set<Long> = emptySet()): List<Place> =
        stops.mapIndexedNotNull { index, stop ->
            val id = index + 1L
            if (id in missing) null else place(id, stop, visited = id in visited)
        }

    private fun progress(visited: Set<Long> = emptySet(), missing: Set<Long> = emptySet()) = courseProgress(PALACE_TOUR, palaces(visited, missing))

    // ---------------- 코스 정의 ----------------

    @Test
    fun palaceTourHasFivePalacesInOrder() {
        assertEquals(listOf("경복궁", "창덕궁", "창경궁", "덕수궁", "경희궁"), stops.map { it.name })
        assertEquals("HERITAGE", PALACE_TOUR.category)
        assertEquals("궁", PALACE_TOUR.badge)
        assertEquals("궁궐 지킴이", PALACE_TOUR.completionTitle) // 완주 칭호
        assertEquals(listOf(PALACE_TOUR), QUEST_COURSES)
    }

    // ---------------- 장소 찾기 ----------------

    // 이름이 같고 50m 떨어진 곳은 같은 곳으로 봄
    @Test
    fun matchesSameNameWithin200m() {
        val near = place(7, gyeongbok, north = 50.0)
        assertEquals(near, matchStop(listOf(near), gyeongbok))
    }

    // 이름이 같아도 250m 떨어졌으면 다른 곳
    @Test
    fun doesNotMatchSameNameBeyond200m() {
        assertNull(matchStop(listOf(place(7, gyeongbok, north = 250.0)), gyeongbok))
    }

    // 같은 자리여도 이름이 다르면(경복궁 vs "경복궁 광화문") 고르지 않음
    @Test
    fun doesNotMatchDifferentName() {
        assertNull(matchStop(listOf(place(7, gyeongbok, name = "경복궁 광화문")), gyeongbok))
        assertNull(matchStop(listOf(place(8, changdeok, north = 100.0, name = "개천절행사발상지")), changdeok))
        assertNull(matchStop(emptyList(), gyeongbok))
    }

    // 같은 이름이 둘이면 가까운 쪽
    @Test
    fun picksNearestWhenSameNameTwice() {
        val far = place(7, gyeongbok, north = 150.0)
        val near = place(8, gyeongbok, north = 30.0)
        assertEquals(near, matchStop(listOf(far, near), gyeongbok))
        assertEquals(near, matchStop(listOf(near, far), gyeongbok))
    }

    // 이름 앞뒤 공백은 빼고 비교함
    @Test
    fun ignoresSurroundingSpacesInName() {
        val spaced = place(7, gyeongbok, name = " 경복궁 ")
        assertEquals(spaced, matchStop(listOf(spaced), gyeongbok))
    }

    // 의뢰서가 진행률을 받아 볼지: 이름과 자리가 코스 장소와 같을 때만
    @Test
    fun candidateOnlyForCoursePlaces() {
        assertEquals(PALACE_TOUR, courseCandidate("경복궁", gyeongbok.lat, gyeongbok.lng))
        assertEquals(PALACE_TOUR, courseCandidate(" 경희궁 ", gyeonghui.lat, gyeonghui.lng))
        // 이름만 같은 먼 곳, 자리만 같은 다른 이름
        assertNull(courseCandidate("경복궁", deoksu.lat, deoksu.lng))
        assertNull(courseCandidate("경복궁 광화문", gyeongbok.lat, gyeongbok.lng))
        assertNull(courseCandidate("경복궁", gyeongbok.lat, gyeongbok.lng, courses = emptyList()))
    }

    // ---------------- 한 번에 찾는 위치와 반경 ----------------

    // 다섯 궁의 가운데에서, 가장 먼 궁까지 거리 + 300m. 서버 반경 상한(5000m) 안이고 모든 궁이 여유 있게 들어옴
    @Test
    fun searchCoversEveryStopWithMargin() {
        val search = courseSearch(PALACE_TOUR)
        assertEquals(37.5746, search.lat, 0.0005)
        assertEquals(126.9813, search.lng, 0.0005)
        val center = GeoPoint(search.lat, search.lng)
        val farthest = stops.maxOf { distanceMeters(center, GeoPoint(it.lat, it.lng)) }
        assertEquals(ceil(farthest).toInt() + 300, search.radius)
        assertTrue(search.radius in 1500..1800) // 약 1,640m
        assertTrue(search.radius <= 5000)
        // 코스 장소에서 200m 떨어진(찾는 한도) 서버 장소도 반경 안에 들어옴
        assertTrue(stops.all { distanceMeters(center, GeoPoint(it.lat, it.lng)) + COURSE_MATCH_M <= search.radius })
    }

    // ---------------- 진행률 ----------------

    // 아무 데도 안 가 봄: 0/5, 다음은 경복궁
    @Test
    fun startsAtZeroWithFirstStopNext() {
        val p = progress()
        assertEquals(0, p.done)
        assertEquals(5, p.total)
        assertEquals(gyeongbok, p.next)
        assertEquals(1L, p.nextPlace?.placeId)
        assertFalse(p.complete)
        assertEquals(stops, p.items.map { it.stop })
    }

    // 순서를 건너뛰어 가 봄(경복궁, 창경궁): 2/5, 다음은 순서상 처음으로 안 가 본 창덕궁
    @Test
    fun nextIsFirstUnvisitedInOrder() {
        val p = progress(visited = setOf(1, 3))
        assertEquals(2, p.done)
        assertEquals(changdeok, p.next)
        assertEquals(2L, p.nextPlace?.placeId)
        assertEquals(listOf(true, false, true, false, false), p.items.map { it.visited })
    }

    // 못 찾은 곳은 다음 목적지가 될 수 없음 (건너뜀). 분모에는 그대로 들어감
    @Test
    fun missingStopIsNeverNext() {
        val p = progress(visited = setOf(1), missing = setOf(2))
        assertEquals(1, p.done)
        assertEquals(5, p.total)
        assertEquals(changgyeong, p.next)
        assertNull(p.items[1].place)
        assertFalse(p.items[1].visited)
    }

    // 다 가 봤을 때만 완주
    @Test
    fun completeOnlyWhenEveryStopVisited() {
        val p = progress(visited = setOf(1, 2, 3, 4, 5))
        assertEquals(5, p.done)
        assertTrue(p.complete)
        assertNull(p.next)
        assertNull(p.nextPlace)
    }

    // 못 찾은 곳만 남음: 다음 목적지는 없지만 완주는 아님
    @Test
    fun notCompleteWhenOnlyMissingStopsRemain() {
        val p = progress(visited = setOf(1, 2, 3, 4), missing = setOf(5))
        assertEquals(4, p.done)
        assertEquals(5, p.total)
        assertNull(p.next)
        assertFalse(p.complete)
    }

    // 하나도 못 찾음 (실서버에 궁이 없음): 0/5, 다음 없음, 완주 아님
    @Test
    fun allMissing() {
        val p = courseProgress(PALACE_TOUR, emptyList())
        assertEquals(0, p.done)
        assertEquals(5, p.total)
        assertNull(p.next)
        assertFalse(p.complete)
        assertTrue(p.items.all { it.place == null })
    }

    // 오늘 인증한 곳은 서버가 visitedBefore = true로 줌. isCompleted만으로는 세지 않음
    @Test
    fun countsVisitedBeforeOnly() {
        val today = place(1, gyeongbok, visited = true).copy(isCompleted = true)
        assertEquals(1, courseProgress(PALACE_TOUR, listOf(today)).done)
        assertEquals(0, courseProgress(PALACE_TOUR, listOf(place(1, gyeongbok).copy(isCompleted = true))).done)
    }

    // 도착 인증 뒤: 새로 가 본 곳이면 +1이고 다음 목적지가 넘어감. 서버를 다시 부르지 않음
    @Test
    fun visitAddsOneAndMovesNext() {
        val after = progress(visited = setOf(2)).afterVisit(1)
        assertEquals(2, after.done)
        assertEquals(changgyeong, after.next)
        assertTrue(after.items[0].visited)
        // 마지막 한 곳을 인증하면 완주
        assertTrue(progress(visited = setOf(1, 2, 3, 4)).afterVisit(5).complete)
    }

    // 재방문이거나 코스 장소가 아니면 그대로
    @Test
    fun revisitOrOtherPlaceChangesNothing() {
        val p = progress(visited = setOf(1))
        assertSame(p, p.afterVisit(1))
        assertSame(p, p.afterVisit(99))
        // 못 찾은 곳의 자리에 다른 id로 인증해도 그대로
        val missing = progress(missing = setOf(2))
        assertSame(missing, missing.afterVisit(2))
    }

    // ---------------- 의뢰서 띠 ----------------

    @Test
    fun stripShowsNextStop() {
        // 경복궁, 창덕궁을 가 봤고 덕수궁 의뢰서를 엶 → 다음은 창경궁, 누르면 길잡이
        val strip = courseStrip(PALACE_TOUR, progress(visited = setOf(1, 2)), placeId = 4)!!
        assertEquals("궁궐 순례 2/5 · 다음: 창경궁 ›", strip.text)
        assertEquals("궁", strip.badge)
        assertTrue(strip.clickable)
        // 이미 가 본 경복궁의 의뢰서에서도 같음
        assertEquals("궁궐 순례 2/5 · 다음: 창경궁 ›", courseStrip(PALACE_TOUR, progress(visited = setOf(1, 2)), placeId = 1)!!.text)
    }

    // 지금 연 장소가 바로 다음 목적지면 눌리지 않는 안내
    @Test
    fun stripSaysHereIsNext() {
        val strip = courseStrip(PALACE_TOUR, progress(visited = setOf(1, 2)), placeId = 3)!!
        assertEquals("궁궐 순례 2/5 · 여기가 다음 목적지", strip.text)
        assertFalse(strip.clickable)
    }

    @Test
    fun stripSaysComplete() {
        val strip = courseStrip(PALACE_TOUR, progress(visited = setOf(1, 2, 3, 4, 5)), placeId = 5)!!
        assertEquals("궁궐 순례 완주! 5/5", strip.text)
        assertFalse(strip.clickable)
    }

    // 못 찾은 곳만 남았으면 완주라고 하지 않음
    @Test
    fun stripSaysRestIsComing() {
        val strip = courseStrip(PALACE_TOUR, progress(visited = setOf(1, 2, 3, 4), missing = setOf(5)), placeId = 4)!!
        assertEquals("궁궐 순례 4/5 · 나머지는 준비 중", strip.text)
        assertFalse(strip.clickable)
    }

    // 코스에서 찾은 장소가 아니면 띠가 없음
    @Test
    fun noStripForOtherPlaces() {
        assertNull(courseStrip(PALACE_TOUR, progress(), placeId = 99))
        assertNull(courseStrip(PALACE_TOUR, progress(missing = setOf(2)), placeId = 2))
    }

    // 띠 상태: 받는 중에는 같은 자리에 "확인하는 중", 코스 장소가 아니면 없음
    @Test
    fun stripStateWhileLoadingAndAfter() {
        assertNull(CourseUi().strip(1))
        val loading = CourseUi(PALACE_TOUR).strip(1)!!
        assertEquals("궁궐 순례 · 진행 상황을 확인하는 중…", loading.text)
        assertFalse(loading.clickable)
        assertEquals("궁궐 순례 0/5 · 여기가 다음 목적지", CourseUi(PALACE_TOUR, progress()).strip(1)!!.text)
    }

    // 받은 진행률을 띠 상태로: 연 장소가 찾은 장소가 아니면 띠 없음, 받는 사이에 인증했으면 인증한 것으로 맞춤
    @Test
    fun loadedStripState() {
        assertEquals(CourseUi(), courseUiOf(PALACE_TOUR, progress(), placeId = 99, visited = false))
        assertEquals(0, courseUiOf(PALACE_TOUR, progress(), placeId = 1, visited = false).progress!!.done)
        val caughtUp = courseUiOf(PALACE_TOUR, progress(), placeId = 1, visited = true)
        assertEquals(1, caughtUp.progress!!.done)
        assertEquals("궁궐 순례 1/5 · 다음: 창덕궁 ›", caughtUp.strip(1)!!.text)
    }

    // 의뢰서에서 도착 인증에 성공하면 띠가 바로 넘어감
    @Test
    fun stripMovesOnAfterCheckIn() {
        val before = CourseUi(PALACE_TOUR, progress(visited = setOf(2)))
        assertEquals("궁궐 순례 1/5 · 여기가 다음 목적지", before.strip(1)!!.text)
        assertEquals("궁궐 순례 2/5 · 다음: 창경궁 ›", before.afterVisit(1).strip(1)!!.text)
        // 받는 중이거나 띠가 없으면 그대로
        assertEquals(CourseUi(PALACE_TOUR), CourseUi(PALACE_TOUR).afterVisit(1))
        assertEquals(CourseUi(), CourseUi().afterVisit(1))
    }

    // ---------------- 마이페이지 카드 문구 ----------------

    @Test
    fun cardText() {
        assertEquals("2/5 · 다음: 창경궁", courseCardText(progress(visited = setOf(1, 2))))
        assertEquals("5/5 · 완주했어요!", courseCardText(progress(visited = setOf(1, 2, 3, 4, 5))))
        assertEquals("4/5 · 나머지는 준비 중", courseCardText(progress(visited = setOf(1, 2, 3, 4), missing = setOf(5))))
        assertEquals("0/5 · 코스를 준비 중이에요", courseCardText(courseProgress(PALACE_TOUR, emptyList())))
    }

    // ---------------- 수락 값 ----------------

    // 다음 목적지를 수락할 때 인증 반경, 예상 점수, 카테고리(와 행사 종료일)를 그대로 옮김
    @Test
    fun acceptedQuestCarriesPlaceValues() {
        val quest = acceptedQuestOf(place(3, changgyeong, visited = true).copy(radius = 250, availableUntil = "2026-12-25"))
        assertEquals(3L, quest.placeId)
        assertEquals("창경궁", quest.name)
        assertEquals(changgyeong.lat, quest.lat, 0.0)
        assertEquals(changgyeong.lng, quest.lng, 0.0)
        assertEquals(250, quest.radius)
        assertEquals(150, quest.expectedPoint)
        assertEquals("HERITAGE", quest.category)
        assertEquals("2026-12-25", quest.availableUntil)
        assertNull(acceptedQuestOf(place(1, gyeongbok)).availableUntil)
    }

    // ---------------- 서버 요청 ----------------

    private fun placeJson(id: Long, stop: CourseStop, visited: Boolean) =
        """{"placeId":$id,"name":"${stop.name}","category":"HERITAGE","lat":${stop.lat},"lng":${stop.lng},"distance":900,"radius":300,"notifyRadius":400,"rewardPoint":300,"expectedPoint":${if (visited) 150 else 300},"isHot":false,"hotType":null,"visitedBefore":$visited,"isCompleted":false}"""

    // GET /places를 한 번만, 다섯 궁을 덮는 원과 유적지 카테고리로 부르고 응답에서 진행률을 셈
    @Test
    fun loadsProgressWithOneRequest() {
        val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"places":[${placeJson(11, changdeok, true)},${placeJson(12, gyeongbok, false)}]}}"""
        val calls = FakeCalls(200, body)
        val result = runBlocking { loadCourseProgress(PALACE_TOUR, createApiService(calls)) }.getOrThrow()

        val search = courseSearch(PALACE_TOUR)
        val url = calls.requests.single().url
        assertEquals("GET", calls.requests.single().method)
        assertTrue(url.encodedPath.endsWith("/places"))
        assertEquals(search.lat.toString(), url.queryParameter("lat"))
        assertEquals(search.lng.toString(), url.queryParameter("lng"))
        assertEquals(search.radius.toString(), url.queryParameter("radius"))
        assertEquals("200", url.queryParameter("size"))
        assertEquals("HERITAGE", url.queryParameter("category"))

        // 창덕궁만 가 봄, 나머지 세 곳은 서버에 없음: 1/5, 다음은 경복궁
        assertEquals(1, result.done)
        assertEquals(5, result.total)
        assertEquals(12L, result.nextPlace?.placeId)
        assertEquals(listOf(12L, 11L, null, null, null), result.items.map { it.place?.placeId })
    }

    // 요청이 실패하면 "준비 중"(못 찾음)이 아니라 실패로 돌려줌
    @Test
    fun requestFailureIsNotTreatedAsMissing() {
        val calls = FakeCalls(500, """{"success":false,"code":"COMMON500","message":"서버 오류","data":null}""")
        val result = runBlocking { loadCourseProgress(PALACE_TOUR, createApiService(calls)) }
        assertTrue(result.isFailure)
    }
}
