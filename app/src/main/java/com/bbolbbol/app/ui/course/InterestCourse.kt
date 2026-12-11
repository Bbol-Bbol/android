package com.bbolbbol.app.ui.course

import com.bbolbbol.app.data.MakeAttempt
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.data.SavedCourse
import com.bbolbbol.app.data.SavedCourses
import com.bbolbbol.app.data.SavedStop
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters

// =====================================================================================
// 관심사 코스: 온보딩에서 고른 관심 카테고리마다 내 주변 추천 장소로 만드는 연작 퀘스트 코스 ("카페 탐방", "공원 산책" 등).
// 순수 함수와 값만 둠 (화면과 서버 요청 없이 단위 테스트로 확인함: InterestCourseTest). 서버 변경 없음: 있는 API만 씀
//
//   코스 목록 (courseEntries)
//     관심 카테고리를 고른 순서대로 한 자리씩. 유적지(HERITAGE)는 궁궐 순례(PALACE_TOUR) 그대로, 그 밖에는 관심사 코스.
//     관심사에 유적지가 없어도 궁궐 순례는 맨 끝에 둠. 관심사가 없으면(온보딩을 못 받았을 때도) 궁궐 순례 하나
//   코스 만들기 (draftInterestCourse)
//     GET /places/recommendations?size=5의 그 카테고리 관심 구역(type = INTEREST)의 장소로 만듦. 3곳보다 적으면 만들지 않음.
//     구역 안의 순서(오늘 인증 안 한 곳 → 안 가 본 곳 → 가까운 곳)가 코스 순서.
//     추천은 새로 잰 내 위치에서만 받음 (CourseSpot): 기기가 기억하던 옛 위치로 받으면 지금 있는 곳이 아닌 동네의 코스가 고정됨.
//     못 만든 카테고리(장소가 적음, 요청 실패)는 그 자리에서 500m 넘게 움직여야 다시 받음 (coursesToMake. 앱이 켜져 있는 동안만 기억)
//   코스 고정 (data/InterestCourseStore.kt)
//     추천은 인증할 때마다 순서가 바뀌어서, 처음 만든 장소 목록(장소 id, 이름, 좌표, 순서)을 휴대폰에 저장해 그대로 씀. 카테고리마다 하나
//   진행률
//     궁궐 순례와 같은 구조(CourseProgress.kt): 저장한 장소 id로 먼저 찾고 못 찾으면 이름과 좌표로 찾음. 완주는 다 가 봤을 때
//   새 코스 받기
//     관심사 코스를 완주했거나, 지금 있는 곳이 코스에서 멀면(courseFar: 코스 가운데에서 3km 넘게. 집에서 만든 코스를 다른 동네에서 열었을 때)
//     [새 코스 받기]: 추천을 다시 받아 안 가 본 곳으로만 새 코스를 만들어 저장을 바꿈 (freshOnly).
//     안 가 본 곳이 3곳보다 적으면 바꾸지 않고 안내만 함 (바꾸면 받자마자 다시 완주가 됨)
//   칭호는 주지 않음: 완주 칭호(궁궐 지킴이)는 궁궐 순례만 (ui/title/MyTitles.kt)
//
// 쓰는 곳: 마이페이지의 연작 퀘스트 카드(ui/mypage/MyPageScreen.kt, MyPageCourseCard.kt), 의뢰서의 연작 퀘스트 띠(ui/map/MapScreen.kt)
// =====================================================================================

/** 추천 응답(GET /places/recommendations)에서 관심 카테고리 구역의 종류 값 */
const val INTEREST_SECTION_TYPE = "INTEREST"

/** 관심사 코스의 장소 수. 추천 API에 구역마다 받을 장소 수(size)로 보냄 (서버 범위 1~10) */
const val INTEREST_COURSE_SIZE = 5

/** 코스를 만드는 가장 적은 장소 수. 이보다 적으면 만들지 않고 "주변에 ○○이 적어요" */
const val INTEREST_COURSE_MIN = 3

/**
 * 관심 카테고리 하나의 코스 틀.
 *   category  = 관심 카테고리 코드 (GET /users/me/onboarding의 interests 값)
 *   title     = 코스 이름. 첫 글자가 배지 글자라서 코스끼리(궁궐 순례의 "궁"과도) 겹치지 않게 지음
 *   placeWord = 안내 문구에 쓰는 장소 이름 ("주변에 카페가 적어요")
 */
data class InterestCourseKind(val category: String, val title: String, val placeWord: String) {
    /** 코스 코드 ("INTEREST_CAFE") */
    val code: String get() = "INTEREST_$category"
}

/**
 * 관심사 코스를 만드는 카테고리. 유적지(HERITAGE)는 여기 없음: 궁궐 순례를 그대로 씀.
 * 서버가 관심 카테고리를 늘려도 여기 없는 코드는 코스를 만들지 않음 (목록에서 빠짐)
 */
val INTEREST_COURSE_KINDS: List<InterestCourseKind> = listOf(
    InterestCourseKind("CAFE", "카페 탐방", "카페"),
    InterestCourseKind("PARK", "공원 산책", "공원"),
    InterestCourseKind("SHOPPING", "쇼핑 나들이", "쇼핑센터"),
    InterestCourseKind("MOVIE", "영화관 투어", "영화관"),
    InterestCourseKind("LIBRARY", "도서관 순례", "도서관"),
    InterestCourseKind("STUDY_CAFE", "스터디카페 탐방", "스터디카페"),
    InterestCourseKind("MUSEUM", "박물관 순례", "박물관"),
)

/** 카테고리 코드의 코스 틀. 관심사 코스를 만들지 않는 카테고리면 null */
fun interestCourseKind(category: String): InterestCourseKind? = INTEREST_COURSE_KINDS.firstOrNull { it.category == category }

/**
 * 저장해 둔 장소 목록으로 만든 관심사 코스. 장소마다 저장한 id를 넣어서 진행률을 셀 때 id로 먼저 찾음 (matchStop).
 * 저장값의 장소가 INTEREST_COURSE_MIN보다 적으면(깨진 값) null → 아직 못 만든 코스로 보고 새로 만듦
 */
fun interestCourse(kind: InterestCourseKind, saved: SavedCourse): QuestCourse? {
    if (saved.stops.size < INTEREST_COURSE_MIN) return null
    return QuestCourse(
        code = kind.code,
        title = kind.title,
        category = kind.category,
        stops = saved.stops.map { CourseStop(it.name, it.lat, it.lng, placeId = it.placeId) },
    )
}

/**
 * 코스 목록의 한 자리 (마이페이지 카드의 칩 하나).
 *   code, title, category = 코스 코드, 이름, 카테고리. 코스를 아직 못 만든 자리에도 있음
 *   fromInterest = 온보딩의 관심 카테고리에서 온 자리 → 칩에 "관심사" 표시 (유적지를 골라 들어온 궁궐 순례도)
 *   generated    = 추천 장소로 만드는 관심사 코스의 자리. 완주하면 [새 코스 받기]가 뜸. 궁궐 순례는 false
 *   course       = 지금 도는 코스. 관심사 코스를 아직 못 만들었으면 null (위치를 모름, 주변에 장소가 적음 등)
 */
data class CourseEntry(
    val code: String,
    val title: String,
    val category: String,
    val fromInterest: Boolean,
    val generated: Boolean,
    val course: QuestCourse?,
) {
    /** 카드 제목 줄의 동그란 배지에 쓰는 한 글자 (QuestCourse.badge와 같은 규칙: 이름의 첫 글자) */
    val badge: String get() = title.take(1)
}

/** 궁궐 순례의 자리. fromInterest = 관심사에서 유적지를 골라 들어온 자리인지 */
private fun palaceEntry(fromInterest: Boolean) =
    CourseEntry(PALACE_TOUR.code, PALACE_TOUR.title, PALACE_TOUR.category, fromInterest, generated = false, course = PALACE_TOUR)

/**
 * 코스 목록: 관심 카테고리를 고른 순서대로 한 자리씩.
 *   유적지(HERITAGE) → 궁궐 순례 (고정 다섯 궁)
 *   그 밖           → 그 카테고리의 관심사 코스. saved에 만들어 둔 코스가 있으면 그 코스, 없으면 course = null
 *   앱이 모르는 카테고리 코드는 건너뜀
 * 관심사에 유적지가 없으면 궁궐 순례를 맨 끝에 붙임. 그래서 관심사가 없으면(온보딩을 못 받았을 때도 빈 목록을 넘김) 궁궐 순례 하나.
 *   interests = 내 관심 카테고리 (고른 순서)
 *   saved     = 저장해 둔 관심사 코스. 관심사에 없는 카테고리의 코스는 목록에 넣지 않음
 */
fun courseEntries(interests: List<String>, saved: List<SavedCourse> = emptyList()): List<CourseEntry> {
    val picked = interests.distinct().mapNotNull { category ->
        if (category == PALACE_TOUR.category) return@mapNotNull palaceEntry(fromInterest = true)
        val kind = interestCourseKind(category) ?: return@mapNotNull null
        val course = saved.firstOrNull { it.category == category }?.let { interestCourse(kind, it) }
        CourseEntry(kind.code, kind.title, kind.category, fromInterest = true, generated = true, course = course)
    }
    return if (picked.any { it.code == PALACE_TOUR.code }) picked else picked + palaceEntry(fromInterest = false)
}

/** 휴대폰에 저장해 둔 값(마지막으로 받은 관심사와 만들어 둔 코스)으로 만든 코스 목록 */
fun courseEntries(saved: SavedCourses): List<CourseEntry> = courseEntries(saved.interests, saved.courses)

/**
 * 지금 돌 수 있는 코스 (목록 순서 그대로, 아직 못 만든 자리는 뺌). 의뢰서의 연작 퀘스트 띠가 연 장소의 코스를 고를 때 씀:
 * 한 장소가 두 코스에 들면 관심사 순서가 앞선 코스의 띠만 뜸 (CourseProgress.kt의 courseCandidate)
 */
fun activeCourses(saved: SavedCourses): List<QuestCourse> = courseEntries(saved).mapNotNull { it.course }

/**
 * 카드에 보일 코스의 자리. 칩으로 고른 자리가 있으면 그 자리 (아직 못 만든 코스의 자리여도).
 * 고른 적이 없거나(null) 고른 코스가 목록에서 빠졌으면(관심사를 바꿈), 코스가 실제로 있는 첫 자리:
 * 첫 관심사의 코스를 아직 못 만들었으면(내 위치를 기다림, 주변에 장소가 적음) 빈 칸 대신 그다음 코스를 보임.
 * 궁궐 순례는 늘 코스가 있어서, 관심사 코스가 하나도 없으면 궁궐 순례
 */
fun selectedEntry(entries: List<CourseEntry>, pickedCode: String?): CourseEntry =
    entries.firstOrNull { it.code == pickedCode } ?: entries.firstOrNull { it.course != null } ?: entries.first()

// ---------------- 코스를 만들 내 위치 ----------------

/**
 * 관심사 코스를 만들 추천을 받는 내 위치. 화면이 보이는 동안 새로 잰 위치만 씀 (ui/map/의 rememberMyLocation이 주는 fresh).
 * 기기가 기억하던 마지막 위치(몇 시간 전 다른 동네일 수 있음)로는 코스를 만들지도, 새로 받지도 않음: 한 번 만든 코스는 고정되기 때문
 */
data class CourseSpot(val lat: Double, val lng: Double)

/** 지금 위치가 코스 가운데에서 이만큼(m) 넘게 떨어져 있으면 "먼 코스" (courseFar). 추천 API가 장소를 찾는 가장 큰 반경(3km)과 같음 */
const val COURSE_FAR_M = 3000.0

/**
 * 지금 위치 at이 코스 장소의 가운데(courseCenter)에서 COURSE_FAR_M 넘게 떨어져 있는지.
 * 멀면 완주하지 않은 관심사 코스에도 [새 코스 받기]를 엶: 집에서 만든 코스를 다른 동네(발표장)에서 열었을 때 그 근처 코스로 바꿀 수 있게
 */
fun courseFar(course: QuestCourse, at: CourseSpot): Boolean =
    distanceMeters(courseCenter(course), GeoPoint(at.lat, at.lng)) > COURSE_FAR_M

/** 못 만든 코스를 다시 만들어 보는 거리(m): 마지막으로 만들어 본 자리에서 이만큼 넘게 움직여야 추천을 다시 받음 (홈 추천을 다시 받는 거리와 같음) */
const val COURSE_RETRY_M = 500.0

/**
 * 지금 위치 at에서 추천을 받아 만들어 볼 관심사 코스의 자리: 아직 코스가 없는 자리 가운데,
 * 만들어 본 적이 없거나 마지막으로 못 만든 자리(attempts)에서 COURSE_RETRY_M 넘게 떨어진 것.
 * 주변에 장소가 적거나 요청이 실패했던 카테고리를 마이 탭에 들어올 때마다(위치가 올 때마다) 같은 자리에서 다시 받지 않으려는 것.
 *   attempts = 카테고리 코드 → 못 만든 마지막 시도 (InterestCourseStore.attempts: 앱이 켜져 있는 동안만 기억)
 */
fun coursesToMake(entries: List<CourseEntry>, attempts: Map<String, MakeAttempt>, at: CourseSpot): List<CourseEntry> =
    entries.filter { entry ->
        val last = attempts[entry.category]
        entry.generated && entry.course == null &&
            (last == null || distanceMeters(GeoPoint(last.lat, last.lng), GeoPoint(at.lat, at.lng)) > COURSE_RETRY_M)
    }

// ---------------- 추천 응답으로 코스 만들기 ----------------

/** 추천 응답으로 코스를 만들어 본 결과 (draftInterestCourse) */
sealed interface CourseDraft {
    /**
     * 만들었음.
     *   saved    = 휴대폰에 저장할 장소 목록 (InterestCourseStore.put)
     *   progress = 그 코스의 지금 진행률. 추천 응답에 가 본 곳인지(visitedBefore)가 같이 와서 GET /places를 또 부르지 않고 바로 셈
     */
    data class Made(val saved: SavedCourse, val progress: CourseProgress) : CourseDraft

    /** 못 만듦: 쓸 장소가 INTEREST_COURSE_MIN보다 적음 (구역이 아예 없을 때도) */
    data object Short : CourseDraft
}

/** 추천 장소를 진행률에 쓰는 장소 모양으로. 다음 목적지를 수락할 때 쓰는 값(인증 반경, 예상 점수, 행사 종료일)을 그대로 옮김 */
private fun RecommendedPlace.toPlace() = Place(
    placeId = placeId, name = name, lat = lat, lng = lng, isHot = isHot, isCompleted = isCompleted, category = category,
    distance = distance, radius = radius, expectedPoint = expectedPoint, visitedBefore = visitedBefore,
    availableFrom = availableFrom, availableUntil = availableUntil,
)

/**
 * 추천 응답으로 category의 관심사 코스를 만들어 봄.
 *   sections  = GET /places/recommendations?size=5의 구역들. type이 INTEREST이고 category가 같은 구역의 장소를 받은 순서대로 씀
 *               (2km 안, 모자라면 그 구역만 3km. 3km 안에도 없으면 구역이 빠져서 옴)
 *   freshOnly = 안 가 본 곳(visitedBefore = false)만 씀. [새 코스 받기]에서 켬 (완주했거나 지금 있는 곳에서 먼 코스를 바꿀 때): 가 본 곳이 섞이면 새 코스가 반쯤 찬 채로 시작하고,
 *               주변을 다 가 봤으면 받자마자 다시 완주가 됨. 처음 만들 때는 끔 (가 본 곳도 넣고, 그곳은 처음부터 도장이 찍혀 있음)
 * 쓸 장소가 INTEREST_COURSE_MIN보다 적거나 관심사 코스가 없는 카테고리면 Short
 */
fun draftInterestCourse(category: String, sections: List<RecommendationSection>, freshOnly: Boolean = false): CourseDraft {
    val kind = interestCourseKind(category) ?: return CourseDraft.Short
    val places = sections.firstOrNull { it.type == INTEREST_SECTION_TYPE && it.category == category }?.places.orEmpty()
        .filter { !freshOnly || !it.visitedBefore }
        .distinctBy { it.placeId }
        .take(INTEREST_COURSE_SIZE)
    val saved = SavedCourse(category, places.map { SavedStop(it.placeId, it.name, it.lat, it.lng) })
    val course = interestCourse(kind, saved) ?: return CourseDraft.Short
    return CourseDraft.Made(saved, courseProgress(course.stops, places.map { it.toPlace() }))
}

// ---------------- 마이페이지 카드의 코스별 상태와 안내 문구 ----------------

/** 관심사 코스를 못 만들었거나 새로 못 받은 까닭 (courseNoticeText) */
enum class CourseNotice {
    TOO_FEW, // 처음 만들기: 주변에 그 카테고리 장소가 3곳보다 적음
    NOTHING_NEW, // 새 코스 받기: 주변에 안 가 본 곳이 3곳보다 적음. 하던 코스를 그대로 둠
    FAILED, // 추천 요청이 실패함. 처음 만들기였으면 카드에 [다시 시도]
    NO_LOCATION, // 새 코스 받기나 다시 시도를 눌렀는데 내 위치(새로 잰 위치)를 모름
}

/** 못 만든 마지막 시도를 카드에 다시 보일 까닭으로 (마이 탭에 다시 들어왔을 때 추천을 다시 받지 않고 지난번 안내를 그대로 보임) */
fun attemptNotice(attempt: MakeAttempt): CourseNotice = if (attempt.failed) CourseNotice.FAILED else CourseNotice.TOO_FEW

/**
 * at에서 코스를 처음 만들어 본 결과로 기억해 둘 시도 (InterestCourseStore.noteAttempt).
 *   draft = 만들어 본 결과. 추천 요청이 실패했으면 null
 * 만들었으면 null (기억을 지움), 못 만들었으면 그 자리와 까닭
 */
fun makeAttemptOf(draft: CourseDraft?, at: CourseSpot): MakeAttempt? = when (draft) {
    is CourseDraft.Made -> null
    CourseDraft.Short -> MakeAttempt(at.lat, at.lng, failed = false)
    null -> MakeAttempt(at.lat, at.lng, failed = true)
}

/**
 * 마이페이지 연작 퀘스트 카드에서 코스 하나의 상태 (MyPageUiState.courseStates의 값).
 *   progress = 받은 진행률. null = 모름 (아직 못 받았거나 요청이 실패함: 실패면 failed = true, 코스를 아직 못 만들었을 때도 null).
 *              다시 받는 동안(loading)에는 전에 받은 값을 그대로 두고, 그 요청이 실패하면 null로 비움 → "0/5로 받음"과 "모름"이 섞이지 않음
 *   loading / failed = 진행률을 받는 중 / 그 요청이 실패함 ("불러오지 못했어요". 서버에서 못 찾은 장소의 "준비 중"과 다름)
 *   making  = 추천을 받아 코스를 만드는 중 (처음 만들기, 새 코스 받기)
 *   notice  = 코스를 못 만들었거나 새로 못 받은 까닭. 없으면 null
 */
data class CourseState(
    val progress: CourseProgress? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val making: Boolean = false,
    val notice: CourseNotice? = null,
)

/** 주격 조사를 붙임: 마지막 글자에 받침이 있으면 "이", 없으면 "가" ("공원이", "카페가"). 한글로 끝나지 않으면 "가" */
internal fun withSubject(word: String): String {
    val last = word.lastOrNull() ?: return word
    val hasBatchim = last in '가'..'힣' && (last - '가') % 28 != 0
    return word + if (hasBatchim) "이" else "가"
}

/**
 * 코스를 못 만들었거나 새로 못 받았을 때의 안내.
 *   placeWord = 그 카테고리의 장소 이름 ("카페")
 *   renewing  = 하던 코스가 있는 채로 새 코스를 받으려던 것인지 (실패 문구가 다름: [새 코스 받기]를 다시 누름 / [다시 시도]를 누름)
 */
fun courseNoticeText(notice: CourseNotice, placeWord: String, renewing: Boolean): String = when (notice) {
    CourseNotice.TOO_FEW -> "주변에 ${withSubject(placeWord)} 적어요. 다른 동네에서 마이 탭을 열면 코스를 만들어요"
    CourseNotice.NOTHING_NEW -> "주변에 안 가 본 ${withSubject(placeWord)} 적어요. 다른 동네에서 다시 받아 보세요"
    CourseNotice.FAILED -> if (renewing) "새 코스를 받지 못했어요. 다시 눌러 주세요" else "코스를 만들지 못했어요. 다시 시도해 주세요"
    CourseNotice.NO_LOCATION -> "내 위치를 확인한 뒤 다시 눌러 주세요"
}

/**
 * 관심사 코스를 아직 못 만든 자리의 카드 한 줄.
 *   못 만든 까닭이 있으면 그 안내 (courseNoticeText)
 *   만드는 중이거나, 내 위치를 알아서 곧 만들 것이면 "주변 카페 코스를 만드는 중…"
 *   내 위치를 모르면 알 때까지 기다림 (권한을 새로 묻지 않음): "내 위치를 확인하면 주변 카페 코스를 만들어요"
 *   locationKnown = 코스를 만들 내 위치(새로 잰 위치: CourseSpot)를 아는지
 */
fun courseEmptyText(placeWord: String, state: CourseState, locationKnown: Boolean): String {
    val notice = state.notice
    return when {
        notice != null -> courseNoticeText(notice, placeWord, renewing = false)
        state.making || locationKnown -> "주변 $placeWord 코스를 만드는 중…"
        else -> "내 위치를 확인하면 주변 $placeWord 코스를 만들어요"
    }
}

/**
 * 지금 있는 곳이 코스에서 멀 때(courseFar) 카드의 진행 한 줄: "2/5 · 지금 있는 곳에서 멀어요".
 * 아래 버튼이 [이 근처로 새 코스 받기]로 바뀜 (ui/mypage/MyPageCourseCard.kt)
 */
fun courseFarText(progress: CourseProgress): String = "${progress.done}/${progress.total} · 지금 있는 곳에서 멀어요"
