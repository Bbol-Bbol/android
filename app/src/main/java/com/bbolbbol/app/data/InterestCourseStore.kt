package com.bbolbbol.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

/** 저장해 둔 관심사 코스의 장소 하나. 순서는 SavedCourse.stops의 순서 */
@Serializable
data class SavedStop(val placeId: Long, val name: String, val lat: Double, val lng: Double)

/**
 * 저장해 둔 관심사 코스 하나 (카테고리마다 하나).
 *   category = 관심 카테고리 코드 ("CAFE"). 코스 이름과 배지는 저장하지 않고 카테고리로 정함 (ui/course/InterestCourse.kt)
 *   stops    = 코스를 만들 때 추천 응답에서 받은 장소, 받은 순서대로
 */
@Serializable
data class SavedCourse(val category: String, val stops: List<SavedStop>)

/**
 * 휴대폰에 저장하는 관심사 코스 전체.
 *   interests = 마지막으로 받은 내 관심 카테고리 (GET /users/me/onboarding, 고른 순서). 코스 목록의 순서를 정함:
 *               지도 화면은 온보딩을 따로 받지 않고 이 값으로 의뢰서 띠의 코스를 고름
 *   courses   = 만들어 둔 코스. 관심사에서 뺀 카테고리의 코스도 지우지 않음 (다시 고르면 하던 코스가 그대로 돌아옴)
 */
@Serializable
data class SavedCourses(val interests: List<String> = emptyList(), val courses: List<SavedCourse> = emptyList()) {
    /** 관심 카테고리를 바꿔 끼움. 코스는 그대로 */
    fun withInterests(interests: List<String>): SavedCourses = copy(interests = interests)

    /** 코스를 넣음. 같은 카테고리의 코스가 있으면 그 자리에서 바꿔 끼움 ([새 코스 받기]) */
    fun withCourse(course: SavedCourse): SavedCourses =
        if (courses.any { it.category == course.category }) copy(courses = courses.map { if (it.category == course.category) course else it })
        else copy(courses = courses + course)
}

/**
 * 관심사 코스를 처음 만들어 봤는데 못 만든 마지막 시도 (카테고리마다 하나). 앱이 켜져 있는 동안만 기억하고 휴대폰에 저장하지 않음.
 * 마이 탭에 들어올 때마다 같은 자리에서 추천을 다시 받지 않으려는 것 (ui/course/InterestCourse.kt의 coursesToMake)
 *   lat, lng = 추천을 받은 내 위치
 *   failed   = 추천 요청이 실패함(true) / 요청은 됐는데 주변에 장소가 적음(false)
 */
data class MakeAttempt(val lat: Double, val lng: Double, val failed: Boolean)

/**
 * 저장해 둔 글자(JSON)를 관심사 코스로 읽음. 저장한 적이 없으면(null) 빈 값, 못 읽으면(모양이 바뀜 등)도 빈 값
 * → 빈 값이면 다음에 마이 탭에 들어올 때 코스를 새로 만듦
 */
internal fun readSavedCourses(saved: String?): SavedCourses = runCatching {
    if (saved == null) SavedCourses() else Network.json.decodeFromString<SavedCourses>(saved)
}.getOrDefault(SavedCourses())

/** 관심사 코스를 저장할 글자(JSON)로 바꿈 (readSavedCourses의 반대) */
internal fun writeSavedCourses(courses: SavedCourses): String = Network.json.encodeToString(courses)

/**
 * 관심사 코스 저장소 (ui/course/InterestCourse.kt). 처음 만든 장소 목록(장소 id, 이름, 좌표, 순서)을 휴대폰에 저장해 고정함.
 * 고정하는 까닭: 추천 API는 인증할 때마다 순서가 바뀌어서(오늘 인증 안 한 곳 → 안 가 본 곳 → 가까운 곳),
 * 매번 새로 받으면 한 곳을 다녀올 때마다 코스가 달라짐.
 * 마이페이지(코스 카드)가 만들어 넣고, 지도(의뢰서 띠)가 읽음. 앱을 껐다 켜도 남아 있음.
 * 서버에는 코스가 없어서 이 기기에만 저장함 (다른 기기에서는 그 기기에서 새로 만든 코스가 보임)
 */
object InterestCourseStore {
    private const val KEY = "courses"
    private lateinit var prefs: SharedPreferences

    private val _saved = MutableStateFlow(SavedCourses())
    val saved = _saved.asStateFlow()

    /** 카테고리 코드 → 그 코스를 못 만든 마지막 시도. 앱이 켜져 있는 동안만 (저장하지 않음). 로그아웃하면 비움 */
    @Volatile
    var attempts: Map<String, MakeAttempt> = emptyMap()
        private set

    /** BbolApp.onCreate에서 한 번 호출 */
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("interest_courses", Context.MODE_PRIVATE)
        _saved.value = readSavedCourses(prefs.getString(KEY, null))
    }

    /** 방금 받은 내 관심 카테고리를 기억해 둠 (마이 탭에 들어올 때마다) */
    fun setInterests(interests: List<String>) = save(_saved.value.withInterests(interests))

    /** 만든 코스를 저장함. 같은 카테고리의 코스가 있으면 바꿈 */
    fun put(course: SavedCourse) = save(_saved.value.withCourse(course))

    /** category의 코스를 만들어 본 결과를 기억함. attempt = 못 만든 시도, 만들었으면 null (기억을 지움) */
    fun noteAttempt(category: String, attempt: MakeAttempt?) {
        attempts = if (attempt == null) attempts - category else attempts + (category to attempt)
    }

    /** 로그아웃·탈퇴 시 (TokenStore.clear). 다음에 로그인한 계정에 앞 사람의 코스가 보이지 않게 */
    fun clear() {
        attempts = emptyMap()
        save(SavedCourses())
    }

    private fun save(courses: SavedCourses) {
        if (courses == _saved.value) return
        _saved.value = courses
        prefs.edit().putString(KEY, writeSavedCourses(courses)).apply()
    }
}
