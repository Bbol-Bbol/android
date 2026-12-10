package com.bbolbbol.app.ui.mypage

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.MakeAttempt
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.SavedCourse
import com.bbolbbol.app.data.SavedCourses
import com.bbolbbol.app.data.SavedStop
import com.bbolbbol.app.ui.course.CourseDraft
import com.bbolbbol.app.ui.course.CourseNotice
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.CourseSpot
import com.bbolbbol.app.ui.course.CourseState
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.QuestCourse
import com.bbolbbol.app.ui.course.courseEntries
import com.bbolbbol.app.ui.course.courseProgress
import com.bbolbbol.app.ui.course.coursesToMake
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
 * 보이는 코스, 코스마다의 상태 바꾸기, 다시 받기, 늦게 온 응답, 코스 만들기·새 코스 받기의 결과, 버튼 자리와 진행 한 줄,
 * 지금 있는 곳에서 먼 코스, 못 만든 코스를 다시 받는 조건.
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

    // 처음 상태는 궁궐 순례 하나 (전과 같은 카드). 관심사를 받으면 코스가 있는 첫 자리가 보이고, 칩을 고르면 그 코스
    @Test
    fun shownCourseIsFirstMadeUntilPicked() {
        val initial = MyPageUiState()
        assertEquals(listOf("PALACE_TOUR"), initial.courseEntries.map { it.code })
        assertEquals("PALACE_TOUR", initial.courseShown.code)
        assertEquals(CourseState(), initial.palaceCourse)

        val loaded = initial.withCourseEntries(entries)
        assertEquals("INTEREST_CAFE", loaded.courseShown.code)
        assertEquals("PALACE_TOUR", loaded.copy(coursePicked = "PALACE_TOUR").courseShown.code)
        // 고른 코스가 목록에서 빠지면(관심사를 바꿈, 온보딩을 못 받음) 코스가 있는 첫 자리로 돌아감
        val picked = loaded.copy(coursePicked = "INTEREST_PARK")
        assertEquals("INTEREST_PARK", picked.courseShown.code) // 아직 못 만든 코스의 칩도 고르면 보임
        assertEquals("PALACE_TOUR", picked.withCourseEntries(courseEntries(emptyList())).courseShown.code)
    }

    // 관심사 코스를 아직 못 만들었으면(내 위치를 기다림) 빈 칸 대신 궁궐 순례가 먼저 보이고, 코스가 만들어지면 그 코스로 바뀜
    @Test
    fun shownCourseMovesToTheCourseOnceItIsMade() {
        val waiting = MyPageUiState().withCourseEntries(courseEntries(listOf("CAFE", "PARK")))
        assertEquals("PALACE_TOUR", waiting.courseShown.code)
        val draft = draftInterestCourse("PARK", section("PARK", recommended(1, "PARK"), recommended(2, "PARK"), recommended(3, "PARK")))
        draft as CourseDraft.Made
        val made = waiting.courseMade(waiting.courseEntries[1], draft, renew = false, entries = courseEntries(listOf("CAFE", "PARK"), listOf(draft.saved)))
        assertEquals("INTEREST_PARK", made.courseShown.code) // 카페는 아직 없어서 둘째 관심사의 코스
        // 사용자가 궁궐 순례 칩을 골라 둔 뒤라면 그대로 궁궐 순례
        val pickedPalace = waiting.copy(coursePicked = "PALACE_TOUR")
            .courseMade(waiting.courseEntries[1], draft, renew = false, entries = courseEntries(listOf("CAFE", "PARK"), listOf(draft.saved)))
        assertEquals("PALACE_TOUR", pickedPalace.courseShown.code)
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
        // 진행률 요청이 실패하면 버튼 없음
        assertEquals(CourseAction.NONE, courseAction(cafe, CourseState(failed = true)))
    }

    // 아직 못 만든 관심사 코스: 만드는 중이거나 내 위치를 기다리는 동안에도 꺼진 버튼으로 자리를 잡음 (코스가 만들어질 때 카드 높이가 그대로)
    @Test
    fun missingCourseKeepsTheButtonSlot() {
        assertEquals(CourseAction.WAIT, courseAction(park, CourseState())) // 내 위치를 기다리는 중이거나 곧 만듦
        assertEquals(CourseAction.WAIT, courseAction(park, CourseState(making = true)))
        // 주변에 장소가 적어 못 만들었으면 버튼 없음 (다른 동네로 가야 만들어짐)
        assertEquals(CourseAction.NONE, courseAction(park, CourseState(notice = CourseNotice.TOO_FEW)))
        // 추천 요청이 실패했으면 [다시 시도]. 눌렀는데 내 위치를 모를 때도 버튼은 그대로
        assertEquals(CourseAction.RETRY, courseAction(park, CourseState(notice = CourseNotice.FAILED)))
        assertEquals(CourseAction.RETRY, courseAction(park, CourseState(notice = CourseNotice.NO_LOCATION)))
        // 먼 코스 표시는 아직 없는 코스에는 뜻이 없음
        assertEquals(CourseAction.WAIT, courseAction(park, CourseState(), far = true))
    }

    // 남은 곳이 모두 서버에서 사라져("준비 중") 더 갈 수 없는 관심사 코스도 새 코스를 받을 수 있음. 궁궐 순례는 버튼 없음
    @Test
    fun stuckInterestCourseCanBeRenewed() {
        val stuck = courseProgress(cafeCourse.stops, cafeCourse.stops.map { null })
        assertFalse(stuck.complete)
        assertEquals(CourseAction.RENEW, courseAction(cafe, CourseState(progress = stuck)))
        assertEquals(CourseAction.NONE, courseAction(palace, CourseState(progress = courseProgress(PALACE_TOUR, emptyList()))))
        // 진행률 요청의 원(5000m) 밖에 한 곳이 남고 나머지는 다 가 봄: 다음 목적지가 없고 완주도 아님 → 새 코스 받기
        val oneOutside = courseProgress(
            cafeCourse.stops,
            cafeCourse.stops.mapIndexed { index, stop ->
                if (index == 4) null
                else Place(placeId = stop.placeId!!, name = stop.name, lat = stop.lat, lng = stop.lng, isHot = false, isCompleted = false, visitedBefore = true)
            },
        )
        assertEquals(4, oneOutside.done)
        assertFalse(oneOutside.complete)
        assertNull(oneOutside.nextPlace)
        val state = CourseState(progress = oneOutside)
        assertEquals(CourseAction.RENEW, courseAction(cafe, state))
        assertEquals("4/5 · 나머지는 준비 중", courseLine(cafe, state, oneOutside, locationKnown = true))
        assertEquals("새 코스 받기", courseRenewLabel(cafe, state, far = false))
    }

    // ---------------- 지금 있는 곳에서 먼 코스 ----------------

    // 새로 잰 내 위치가 코스 가운데에서 3km 넘게 떨어져 있으면 먼 코스. 위치를 모르거나 궁궐 순례, 아직 없는 코스는 아님
    @Test
    fun farFromCourseNeedsAFreshLocationAndAnInterestCourse() {
        val s = state()
        assertNull(s.courseAt)
        assertFalse(s.farFromCourse(cafe)) // 내 위치를 모름
        val near = s.copy(courseAt = CourseSpot(37.502, 127.0)) // 카페 코스의 가운데
        assertFalse(near.farFromCourse(cafe))
        val away = s.copy(courseAt = CourseSpot(37.402, 127.0)) // 남쪽으로 약 11km (다른 동네)
        assertTrue(away.farFromCourse(cafe))
        assertFalse(away.farFromCourse(park)) // 아직 못 만든 코스
        assertFalse(away.farFromCourse(palace)) // 궁궐 순례는 고정 코스라 멀어도 그대로
    }

    // 먼 관심사 코스는 완주 전에도 새 코스를 받을 수 있음: 한 줄과 버튼 글자가 바뀜. 궁궐 순례는 멀어도 길잡이 그대로
    @Test
    fun farInterestCourseOffersANearbyCourse() {
        val two = progress(cafeCourse, 0, 1)
        val state = CourseState(progress = two)
        assertEquals(CourseAction.GUIDE, courseAction(cafe, state, far = false))
        assertEquals(CourseAction.RENEW, courseAction(cafe, state, far = true))
        assertEquals("2/5 · 지금 있는 곳에서 멀어요", courseLine(cafe, state, two, locationKnown = true, far = true))
        assertEquals("이 근처로 새 코스 받기", courseRenewLabel(cafe, state, far = true))
        assertEquals("새 코스를 받는 중…", courseRenewLabel(cafe, state.copy(making = true), far = true))
        // 진행률을 아직 못 받았으면 자리만, 요청이 실패했으면 버튼 없음 (멀어도)
        assertEquals(CourseAction.WAIT, courseAction(cafe, CourseState(loading = true), far = true))
        assertEquals(CourseAction.NONE, courseAction(cafe, CourseState(failed = true), far = true))

        // 완주한 코스는 멀어도 완주 문구와 [새 코스 받기] 그대로
        val done = progress(cafeCourse, 0, 1, 2, 3, 4)
        assertEquals(CourseAction.RENEW, courseAction(cafe, CourseState(progress = done), far = true))
        assertEquals("5/5 · 완주했어요!", courseLine(cafe, CourseState(progress = done), done, locationKnown = true, far = true))
        assertEquals("새 코스 받기", courseRenewLabel(cafe, CourseState(progress = done), far = true))

        // 궁궐 순례는 멀어도 길잡이와 다음 목적지 그대로 (새 코스가 없음)
        val palaceOne = progress(PALACE_TOUR, 0)
        assertEquals(CourseAction.GUIDE, courseAction(palace, CourseState(progress = palaceOne), far = true))
        assertEquals("1/5 · 다음: 창덕궁", courseLine(palace, CourseState(progress = palaceOne), palaceOne, locationKnown = true, far = true))
    }

    // ---------------- 못 만든 코스를 다시 받는 조건 ----------------

    // 마이 탭에 다시 들어왔을 때: 못 만들었던 코스는 추천을 다시 받는 대신 지난번 까닭을 바로 다시 보임
    @Test
    fun rememberedAttemptsShowTheirNoticeAgain() {
        val list = courseEntries(listOf("CAFE", "PARK", "MUSEUM"), listOf(savedCafes())) // 카페만 만들어 둠
        val attempts = mapOf("PARK" to MakeAttempt(37.5, 127.0, failed = false), "MUSEUM" to MakeAttempt(37.5, 127.0, failed = true))
        val reloaded = MyPageUiState().coursesReloading(list).withMakeAttempts(attempts)
        assertEquals(CourseState(notice = CourseNotice.TOO_FEW), reloaded.courseState("INTEREST_PARK"))
        assertEquals(CourseState(notice = CourseNotice.FAILED), reloaded.courseState("INTEREST_MUSEUM"))
        assertEquals(CourseAction.NONE, courseAction(list[1], reloaded.courseState("INTEREST_PARK")))
        assertEquals(CourseAction.RETRY, courseAction(list[2], reloaded.courseState("INTEREST_MUSEUM")))
        // 만들어 둔 코스와 궁궐 순례에는 까닭을 붙이지 않음 (기억이 남아 있어도)
        val withCafe = reloaded.withMakeAttempts(attempts + ("CAFE" to MakeAttempt(37.5, 127.0, failed = true)) + ("HERITAGE" to MakeAttempt(37.5, 127.0, failed = true)))
        assertNull(withCafe.courseState("INTEREST_CAFE").notice)
        assertNull(withCafe.palaceCourse.notice)
        // 기억이 없으면 그대로
        assertSame(reloaded, reloaded.withMakeAttempts(emptyMap()))
    }

    // 만드는 중인 자리와 이미 까닭이 보이는 자리는 기억으로 덮지 않음
    @Test
    fun rememberedAttemptsDoNotOverrideWhatIsShown() {
        val attempts = mapOf("PARK" to MakeAttempt(37.5, 127.0, failed = true))
        val making = state(park.code to CourseState(making = true))
        assertEquals(CourseState(making = true), making.withMakeAttempts(attempts).courseState(park.code))
        val noLocation = state(park.code to CourseState(notice = CourseNotice.NO_LOCATION))
        assertEquals(CourseNotice.NO_LOCATION, noLocation.withMakeAttempts(attempts).courseState(park.code).notice)
    }

    // 500m 넘게 움직여 다시 만들기 시작하면 지난번 까닭이 지워지고, 만들어지면 코스가 보임
    @Test
    fun movedFarEnoughMakesTheCourseAgain() {
        val attempts = mapOf("PARK" to MakeAttempt(37.5, 127.0, failed = false))
        val shown = state().withMakeAttempts(attempts)
        assertEquals(CourseNotice.TOO_FEW, shown.courseState(park.code).notice)
        // 같은 자리: 다시 받을 코스가 없음. 다른 동네(약 1.1km): 공원 코스를 다시 받음
        assertEquals(emptyList<String>(), coursesToMake(shown.courseEntries, attempts, CourseSpot(37.5, 127.0)).map { it.code })
        assertEquals(listOf(park.code), coursesToMake(shown.courseEntries, attempts, CourseSpot(37.51, 127.0)).map { it.code })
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
