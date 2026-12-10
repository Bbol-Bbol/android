package com.bbolbbol.app.ui.mypage

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.SavedCourse
import com.bbolbbol.app.data.SavedCourses
import com.bbolbbol.app.data.SavedStop
import com.bbolbbol.app.ui.course.CourseDraft
import com.bbolbbol.app.ui.course.CourseNotice
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.CourseState
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.QuestCourse
import com.bbolbbol.app.ui.course.courseEntries
import com.bbolbbol.app.ui.course.courseProgress
import com.bbolbbol.app.ui.course.draftInterestCourse
import com.bbolbbol.app.ui.title.TitleCode
import com.bbolbbol.app.ui.title.earnedTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 마이페이지 연작 퀘스트 카드에서 코스가 여럿일 때 (MyPageScreen.kt의 코스 상태, MyPageCourseCard.kt의 버튼과 문구):
 * 보이는 코스, 코스마다의 상태 바꾸기, 다시 받기, 늦게 온 응답, 코스 만들기·새 코스 받기의 결과, 버튼 자리와 진행 한 줄.
 * 코스 목록과 코스 만들기의 규칙은 ui/course/InterestCourseTest, 도장 칸 모양은 MyPageCourseCardTest
 */
class MyPageInterestCourseTest {
    private fun savedCafes(first: Long = 101, count: Int = 5) = SavedCourse(
        "CAFE",
        (0 until count).map { i -> SavedStop(first + i, "카페${first + i}", 37.5 + i * 0.001, 127.0) },
    )

    /** 관심사가 [카페, 공원]이고 카페 코스만 만들어 둔 목록: 카페 탐방(코스 있음), 공원 산책(아직 없음), 궁궐 순례 */
    private val entries = courseEntries(listOf("CAFE", "PARK"), listOf(savedCafes()))
    private val cafe = entries[0]
    private val park = entries[1]
    private val palace = entries[2]
    private val cafeCourse: QuestCourse = cafe.course!!

    /** 코스 course의 진행률. visited = 가 본 장소의 순서(0부터) */
    private fun progress(course: QuestCourse, vararg visited: Int): CourseProgress = courseProgress(
        course.stops,
        course.stops.mapIndexed { index, stop ->
            Place(placeId = stop.placeId ?: (index + 1L), name = stop.name, lat = stop.lat, lng = stop.lng, isHot = false, isCompleted = false, visitedBefore = index in visited)
        },
    )

    private fun state(vararg states: Pair<String, CourseState>) = MyPageUiState(courseEntries = entries, courseStates = states.toMap())

    // ---------------- 보이는 코스 ----------------

    // 처음 상태는 궁궐 순례 하나 (전과 같은 카드). 관심사를 받으면 목록의 첫 코스가 보이고, 칩을 고르면 그 코스
    @Test
    fun shownCourseIsFirstUntilPicked() {
        val initial = MyPageUiState()
        assertEquals(listOf("PALACE_TOUR"), initial.courseEntries.map { it.code })
        assertEquals("PALACE_TOUR", initial.courseShown.code)
        assertEquals(CourseState(), initial.palaceCourse)

        val loaded = initial.withCourseEntries(entries)
        assertEquals("INTEREST_CAFE", loaded.courseShown.code)
        assertEquals("PALACE_TOUR", loaded.copy(coursePicked = "PALACE_TOUR").courseShown.code)
        // 고른 코스가 목록에서 빠지면(관심사를 바꿈, 온보딩을 못 받음) 첫 코스로 돌아감
        val picked = loaded.copy(coursePicked = "INTEREST_PARK")
        assertEquals("INTEREST_PARK", picked.courseShown.code)
        assertEquals("PALACE_TOUR", picked.withCourseEntries(courseEntries(emptyList())).courseShown.code)
    }

    // ---------------- 코스마다의 상태 ----------------

    // 상태는 코스 코드별로 따로. 목록에 없는 코스의 상태는 바꾸지 않고, 목록에서 빠진 코스의 상태는 버림
    @Test
    fun statesAreKeptPerCourse() {
        val cafeProgress = progress(cafeCourse, 0)
        val s = state().withCourseState(cafe.code) { it.copy(progress = cafeProgress) }.withCourseState(palace.code) { it.copy(failed = true) }
        assertSame(cafeProgress, s.courseState(cafe.code).progress)
        assertTrue(s.palaceCourse.failed)
        assertEquals(CourseState(), s.courseState(park.code))
        // 목록에 없는 코스(관심사에서 빠진 뒤 늦게 온 응답)는 상태를 만들지 않음
        assertSame(s, s.withCourseState("INTEREST_MUSEUM") { it.copy(loading = true) })
        // 목록이 궁궐 순례만으로 줄면 관심사 코스의 상태를 버리고 궁궐 순례의 것은 남김
        val palaceOnly = s.withCourseEntries(courseEntries(emptyList()))
        assertEquals(setOf("PALACE_TOUR"), palaceOnly.courseStates.keys)
        assertTrue(palaceOnly.palaceCourse.failed)
    }

    // 어느 코스든 만드는 중이면 [새 코스 받기]를 막음
    @Test
    fun makingAnyCourseIsBusy() {
        assertFalse(state().courseMaking)
        assertFalse(state(cafe.code to CourseState(loading = true)).courseMaking)
        assertTrue(state(park.code to CourseState(making = true)).courseMaking)
    }

    // 마이 탭에 다시 들어옴: 만들어 둔 코스는 전에 받은 진행률을 둔 채 받는 중으로, 지난번의 실패·안내·만드는 중 표시는 지움
    @Test
    fun reloadingKeepsProgressAndClearsOldNotices() {
        val cafeProgress = progress(cafeCourse, 0, 1)
        val before = state(
            cafe.code to CourseState(progress = cafeProgress, making = true, notice = CourseNotice.NOTHING_NEW),
            park.code to CourseState(notice = CourseNotice.TOO_FEW),
            palace.code to CourseState(failed = true),
        )
        val after = before.coursesReloading(entries)
        assertEquals(CourseState(progress = cafeProgress, loading = true), after.courseState(cafe.code))
        assertEquals(CourseState(), after.courseState(park.code)) // 아직 못 만든 코스: 다시 만들어 봄
        assertEquals(CourseState(loading = true), after.palaceCourse)
        // 로그아웃해 저장값이 비었으면 궁궐 순례만 남고 앞 계정의 관심사 코스 상태는 없어짐
        val loggedOut = before.coursesReloading(courseEntries(SavedCourses()))
        assertEquals(listOf("PALACE_TOUR"), loggedOut.courseEntries.map { it.code })
        assertEquals(setOf("PALACE_TOUR"), loggedOut.courseStates.keys)
    }

    // 진행률 응답: 성공하면 넣고, 실패하면 전에 받은 값을 비우고 실패로 ("0/5로 받음"과 "모름"이 섞이지 않게)
    @Test
    fun progressResultIsStoredPerCourse() {
        val old = progress(cafeCourse, 0)
        val fresh = progress(cafeCourse, 0, 1)
        val loading = state(cafe.code to CourseState(progress = old, loading = true))
        assertEquals(CourseState(progress = fresh), loading.courseProgressLoaded(cafeCourse, Result.success(fresh)).courseState(cafe.code))
        val failed = loading.courseProgressLoaded(cafeCourse, Result.failure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals(CourseState(failed = true), failed.courseState(cafe.code))
        // 궁궐 순례의 진행률은 관심사 코스와 따로
        val palaceProgress = progress(PALACE_TOUR, 0)
        val both = loading.courseProgressLoaded(PALACE_TOUR, Result.success(palaceProgress))
        assertSame(palaceProgress, both.palaceCourse.progress)
        assertSame(old, both.courseState(cafe.code).progress)
    }

    // 받는 사이에 그 자리의 코스가 새 코스로 바뀌었으면 옛 코스의 늦은 진행률은 버림
    @Test
    fun lateProgressOfAReplacedCourseIsDropped() {
        val renewed = courseEntries(listOf("CAFE", "PARK"), listOf(savedCafes(first = 301)))
        val newProgress = progress(renewed[0].course!!)
        val s = MyPageUiState(courseEntries = renewed, courseStates = mapOf(cafe.code to CourseState(progress = newProgress)))
        assertSame(s, s.courseProgressLoaded(cafeCourse, Result.success(progress(cafeCourse, 0, 1, 2, 3, 4))))
        // 목록에서 빠진 코스의 늦은 응답도 버림
        val palaceOnly = MyPageUiState()
        assertSame(palaceOnly, palaceOnly.courseProgressLoaded(cafeCourse, Result.success(progress(cafeCourse))))
    }

    // ---------------- 코스 만들기와 새 코스 받기의 결과 ----------------

    private fun recommended(id: Long, category: String, visited: Boolean = false) = RecommendedPlace(
        placeId = id, name = "$category$id", lat = 37.6, lng = 127.1, expectedPoint = 100, isCompleted = false, isHot = false,
        category = category, radius = 100, visitedBefore = visited,
    )

    private fun section(category: String, vararg places: RecommendedPlace) =
        listOf(RecommendationSection(type = "INTEREST", title = "$category 추천", category = category, places = places.toList()))

    // 처음 만들기: 만들었으면 목록에 코스가 붙고 진행률이 바로 보임. 장소가 적으면 까닭만 남김
    @Test
    fun firstMakeResult() {
        val making = state(park.code to CourseState(making = true))
        val draft = draftInterestCourse("PARK", section("PARK", recommended(1, "PARK"), recommended(2, "PARK", visited = true), recommended(3, "PARK")))
        draft as CourseDraft.Made
        val made = making.courseMade(park, draft, renew = false, entries = courseEntries(listOf("CAFE", "PARK"), listOf(savedCafes(), draft.saved)))
        assertEquals(listOf(1L, 2L, 3L), made.courseEntries[1].course!!.stops.map { it.placeId })
        assertEquals(CourseState(progress = draft.progress), made.courseState(park.code))
        assertEquals(1, made.courseState(park.code).progress!!.done)

        val short = making.courseMade(park, CourseDraft.Short, renew = false, entries = entries)
        assertEquals(CourseState(notice = CourseNotice.TOO_FEW), short.courseState(park.code))
        assertNull(short.courseEntries[1].course)
        // 추천 요청이 실패함
        val failed = making.courseMade(park, draft = null, renew = false, entries = entries)
        assertEquals(CourseState(notice = CourseNotice.FAILED), failed.courseState(park.code))
    }

    // 새 코스 받기: 받았으면 코스와 진행률이 바뀜. 안 가 본 곳이 적거나 요청이 실패하면 하던(완주한) 코스와 진행률은 그대로 두고 까닭만 남김
    @Test
    fun renewResult() {
        val done = progress(cafeCourse, 0, 1, 2, 3, 4)
        val renewing = state(cafe.code to CourseState(progress = done, making = true))
        val draft = draftInterestCourse("CAFE", section("CAFE", recommended(301, "CAFE"), recommended(302, "CAFE"), recommended(303, "CAFE")), freshOnly = true)
        draft as CourseDraft.Made
        val renewed = renewing.courseMade(cafe, draft, renew = true, entries = courseEntries(listOf("CAFE", "PARK"), listOf(draft.saved)))
        assertEquals(listOf(301L, 302L, 303L), renewed.courseEntries[0].course!!.stops.map { it.placeId })
        assertEquals(CourseState(progress = draft.progress), renewed.courseState(cafe.code))
        assertFalse(renewed.courseState(cafe.code).progress!!.complete)

        val nothingNew = renewing.courseMade(cafe, CourseDraft.Short, renew = true, entries = entries)
        assertEquals(CourseState(progress = done, notice = CourseNotice.NOTHING_NEW), nothingNew.courseState(cafe.code))
        assertSame(cafeCourse, nothingNew.courseEntries[0].course)
        val failed = renewing.courseMade(cafe, draft = null, renew = true, entries = entries)
        assertEquals(CourseState(progress = done, notice = CourseNotice.FAILED), failed.courseState(cafe.code))
        // 받는 사이에 그 코스가 목록에서 빠졌으면(온보딩을 못 받아 궁궐 순례만 보임) 화면은 그대로
        val palaceOnly = MyPageUiState()
        assertSame(palaceOnly, palaceOnly.courseMade(cafe, draft, renew = true, entries = entries))
    }

    // ---------------- 버튼 자리 ----------------

    @Test
    fun buttonFollowsCourseState() {
        // 다음 목적지가 있으면 길잡이
        assertEquals(CourseAction.GUIDE, courseAction(cafe, CourseState(progress = progress(cafeCourse, 0))))
        assertEquals(CourseAction.GUIDE, courseAction(palace, CourseState(progress = progress(PALACE_TOUR))))
        // 관심사 코스를 완주하면 새 코스 받기. 궁궐 순례는 완주해도 버튼 없음
        assertEquals(CourseAction.RENEW, courseAction(cafe, CourseState(progress = progress(cafeCourse, 0, 1, 2, 3, 4))))
        assertEquals(CourseAction.NONE, courseAction(palace, CourseState(progress = progress(PALACE_TOUR, 0, 1, 2, 3, 4))))
        // 진행률을 처음 받는 중이면 꺼진 버튼으로 자리만
        assertEquals(CourseAction.WAIT, courseAction(cafe, CourseState(loading = true)))
        assertEquals(CourseAction.WAIT, courseAction(palace, CourseState()))
        // 요청 실패, 아직 못 만든 코스는 버튼 없음
        assertEquals(CourseAction.NONE, courseAction(cafe, CourseState(failed = true)))
        assertEquals(CourseAction.NONE, courseAction(park, CourseState()))
        assertEquals(CourseAction.NONE, courseAction(park, CourseState(making = true)))
    }

    // 남은 곳이 모두 서버에서 사라져("준비 중") 더 갈 수 없는 관심사 코스도 새 코스를 받을 수 있음. 궁궐 순례는 버튼 없음
    @Test
    fun stuckInterestCourseCanBeRenewed() {
        val stuck = courseProgress(cafeCourse.stops, cafeCourse.stops.map { null })
        assertFalse(stuck.complete)
        assertEquals(CourseAction.RENEW, courseAction(cafe, CourseState(progress = stuck)))
        assertEquals(CourseAction.NONE, courseAction(palace, CourseState(progress = courseProgress(PALACE_TOUR, emptyList()))))
    }

    // ---------------- 진행 한 줄 ----------------

    @Test
    fun lineFollowsCourseState() {
        val two = progress(cafeCourse, 0, 1)
        assertEquals("2/5 · 다음: 카페103", courseLine(cafe, CourseState(progress = two), two, locationKnown = true))
        val done = progress(cafeCourse, 0, 1, 2, 3, 4)
        assertEquals("5/5 · 완주했어요!", courseLine(cafe, CourseState(progress = done), done, locationKnown = true))
        assertEquals("진행 상황을 불러오는 중…", courseLine(cafe, CourseState(loading = true), null, locationKnown = true))
        assertEquals("불러오지 못했어요. 마이 탭에 다시 들어와 주세요", courseLine(palace, CourseState(failed = true), null, locationKnown = false))
        // 아직 못 만든 관심사 코스
        assertEquals("내 위치를 확인하면 주변 공원 코스를 만들어요", courseLine(park, CourseState(), null, locationKnown = false))
        assertEquals("주변 공원 코스를 만드는 중…", courseLine(park, CourseState(making = true), null, locationKnown = true))
        assertEquals(
            "주변에 공원이 적어요. 다른 동네에서 마이 탭을 열면 코스를 만들어요",
            courseLine(park, CourseState(notice = CourseNotice.TOO_FEW), null, locationKnown = true),
        )
    }

    // ---------------- 칭호는 그대로 ----------------

    // 궁궐 지킴이는 궁궐 순례의 진행률만 봄: 관심사 코스를 완주해도 받지 않고, 궁궐 순례를 완주하면 받음
    @Test
    fun onlyThePalaceTourGivesTheTitle() {
        val cafeDone = state(cafe.code to CourseState(progress = progress(cafeCourse, 0, 1, 2, 3, 4)), palace.code to CourseState(progress = progress(PALACE_TOUR, 0)))
        val titles = earnedTitles(emptyList(), cafeDone.palaceCourse.progress)
        val keeper = titles.first { it.code == TitleCode.PALACE_KEEPER }
        assertFalse(keeper.earned)
        assertEquals(1, keeper.count)
        assertEquals("궁궐 지킴이", keeper.name)
        assertEquals("궁", keeper.badge)
        assertEquals(4, titles.size) // 칭호는 네 개 그대로
        val palaceDone = state(palace.code to CourseState(progress = progress(PALACE_TOUR, 0, 1, 2, 3, 4)))
        assertTrue(earnedTitles(emptyList(), palaceDone.palaceCourse.progress).first { it.code == TitleCode.PALACE_KEEPER }.earned)
        // 관심사 코스에는 완주 칭호가 없음
        assertNull(cafeCourse.completionTitle)
    }
}
