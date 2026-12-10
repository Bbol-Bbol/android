package com.bbolbbol.app.ui.course

import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import kotlin.math.ceil

// =====================================================================================
// 연작 퀘스트의 규칙 (순수 함수. 화면과 서버 요청 없이 단위 테스트로 확인함: CourseProgressTest)
//   - 찾기: 코스 장소마다 서버 장소 목록에서 이름이 같고 좌표가 200m 안인 장소 중 가장 가까운 것 (matchStop). 없으면 "준비 중".
//           관심사 코스는 만들 때 저장한 장소 id로 먼저 찾고, 그 id가 없을 때만 이름과 좌표로 찾음
//   - 진행률: 찾은 장소의 visitedBefore(한 번이라도 인증)로 셈. 못 찾은 곳도 분모에 넣음 (courseProgress)
//   - 다음 목적지: 순서상 처음으로 안 가 본, 찾은 장소. 완주는 다 가 봤을 때만 (못 찾은 곳만 남으면 "나머지는 준비 중")
//   - 문구: 의뢰서 띠(courseStrip), 마이페이지 카드(courseCardText)
// =====================================================================================

/** 코스 장소와 서버 장소가 같은 곳이라고 보는 거리(m). 이름이 같아도 이보다 멀면 다른 곳 (같은 이름의 다른 지점 등) */
const val COURSE_MATCH_M = 200.0

/** 코스 장소를 찾을 때 가장 먼 장소까지의 거리에 더하는 여유(m). COURSE_MATCH_M보다 커서, 맞는 장소는 반경 안에 들어옴 (상한으로 자른 때는 빼고: courseSearch) */
const val COURSE_SEARCH_MARGIN_M = 300

/** 코스 장소를 찾을 때 받는 장소 수 (서버 최대). 서버는 가까운 순으로 잘라 줌 */
const val COURSE_SEARCH_SIZE = 200

/** 서버가 GET /places에서 받는 가장 큰 반경(m, 1~5000). 이보다 크게 보내면 요청이 실패함 */
const val COURSE_SEARCH_MAX_M = 5000

/** 코스 장소를 한 번에 찾으려고 서버에 보내는 위치와 반경(m) (GET /places) */
data class CourseSearch(val lat: Double, val lng: Double, val radius: Int)

/** 코스 장소의 가운데 (위경도 평균). 진행률을 받는 원의 가운데이고, 지금 위치가 코스에서 먼지 볼 때의 기준 (InterestCourse.kt의 courseFar) */
internal fun courseCenter(course: QuestCourse): GeoPoint =
    GeoPoint(course.stops.map { it.lat }.average(), course.stops.map { it.lng }.average())

/**
 * 코스 장소를 한 번에 받을 위치와 반경: 모든 장소의 가운데(위경도 평균)에서, 가장 먼 장소까지의 거리 + 여유(COURSE_SEARCH_MARGIN_M).
 * 서버 반경 상한(COURSE_SEARCH_MAX_M)을 넘으면 상한으로 자름: 넘겨 보내면 요청이 실패해서 코스 전체가 "불러오지 못했어요"가 됨.
 *   궁궐 순례   약 (37.5746, 126.9813)에서 1.6km
 *   관심사 코스 장소가 만든 자리에서 3km 안(추천 API의 보충 반경)이라 서로는 6km까지 떨어질 수 있음.
 *              다섯 곳이 한쪽에 4곳, 반대쪽에 1곳이면 가운데에서 가장 먼 곳이 4.8km → 여유를 더하면 5.1km라 상한으로 잘림 (다섯 곳은 모두 원 안)
 * 자른 원 밖에 남는 장소는 응답에 없어서 "준비 중"으로 보임. 그런 곳만 남은 관심사 코스는 [새 코스 받기]로 바꿈 (ui/mypage/의 courseAction)
 */
fun courseSearch(course: QuestCourse): CourseSearch {
    val center = courseCenter(course)
    val farthest = course.stops.maxOf { distanceMeters(center, GeoPoint(it.lat, it.lng)) }
    return CourseSearch(center.lat, center.lng, minOf(ceil(farthest).toInt() + COURSE_SEARCH_MARGIN_M, COURSE_SEARCH_MAX_M))
}

/** (name, lat, lng)가 코스 장소 stop과 같은 곳이면 그 거리(m), 아니면 null. 이름은 앞뒤 공백을 빼고 정확히 같아야 함 */
private fun stopDistance(stop: CourseStop, name: String, lat: Double, lng: Double): Double? {
    if (name.trim() != stop.name.trim()) return null
    return distanceMeters(GeoPoint(stop.lat, stop.lng), GeoPoint(lat, lng)).takeIf { it <= COURSE_MATCH_M }
}

/**
 * 서버 장소 목록에서 코스 장소 stop을 찾음.
 *   ① 장소 id를 아는 코스 장소(관심사 코스: 만들 때 저장한 id)는 그 id의 장소
 *   ② id를 모르거나(궁궐 순례) 그 id가 목록에 없으면(DB를 새로 채워 id가 바뀜), 이름이 같고(앞뒤 공백 제거, 정확히 일치)
 *      좌표가 COURSE_MATCH_M 안인 장소 중 가장 가까운 것
 * 없으면 null이고 그 장소는 "준비 중"으로 보임. 가까이 있어도 이름이 다른 곳(창덕궁 옆 다른 유적지 등)은 고르지 않음
 */
fun matchStop(places: List<Place>, stop: CourseStop): Place? =
    stop.placeId?.let { id -> places.firstOrNull { it.placeId == id } }
        ?: places
            .mapNotNull { place -> stopDistance(stop, place.name, place.lat, place.lng)?.let { place to it } }
            .minByOrNull { it.second }
            ?.first

/**
 * 이 장소(이름, 좌표, 장소 id)가 장소 후보인 코스. 어느 코스의 장소도 아니면 null.
 * 의뢰서가 장소 상세를 받은 뒤, 코스 진행률을 받아 볼지 정할 때 씀 (코스 장소가 아닌 대부분의 장소에서는 요청을 보내지 않음).
 *   courses = 볼 코스, 앞선 것부터. 한 장소가 두 코스에 들면 앞선 코스 하나만 고름 (관심사 순서: InterestCourse.kt의 activeCourses)
 *   placeId = 연 장소의 서버 id. 저장해 둔 id가 같은 코스 장소(관심사 코스)를 찾음. 모르면 null이고 이름과 좌표로만 봄
 */
fun courseCandidate(
    name: String,
    lat: Double,
    lng: Double,
    courses: List<QuestCourse> = QUEST_COURSES,
    placeId: Long? = null,
): QuestCourse? = courses.firstOrNull { course ->
    course.stops.any { stop -> (placeId != null && stop.placeId == placeId) || stopDistance(stop, name, lat, lng) != null }
}

/**
 * 코스 장소 한 칸.
 *   place = 서버에서 찾은 장소. 못 찾았으면 null ("준비 중")
 */
data class CourseItem(val stop: CourseStop, val place: Place?) {
    /** 한 번이라도 인증한 곳인지. 오늘 인증한 곳도 서버가 visitedBefore = true로 줌 */
    val visited: Boolean get() = place?.visitedBefore == true
}

/**
 * 코스 진행률.
 *   done / total = 가 본 곳 / 코스 장소 수. 못 찾은 곳도 total에 들어감
 *   next, nextPlace = 다음 목적지(순서상 처음으로 안 가 본, 찾은 장소)와 그 서버 장소. 없으면 둘 다 null
 *   items = 코스 순서대로 한 칸씩
 */
data class CourseProgress(
    val done: Int,
    val total: Int,
    val next: CourseStop?,
    val nextPlace: Place?,
    val items: List<CourseItem>,
) {
    /** 완주: 모든 장소를 가 봤을 때만. 못 찾은 곳이 남아 있으면 다음 목적지가 없어도 완주가 아님 */
    val complete: Boolean get() = total > 0 && done == total

    /**
     * 장소 placeId를 방금 인증했을 때의 진행률 (서버를 다시 부르지 않고 그 장소만 가 본 곳으로 바꿔 다시 셈).
     * 코스 장소가 아니거나 이미 가 본 곳이면 그대로
     */
    fun afterVisit(placeId: Long): CourseProgress {
        if (items.none { it.place?.placeId == placeId && !it.visited }) return this
        return courseProgress(
            items.map { it.stop },
            items.map { item -> item.place?.let { if (it.placeId == placeId) it.copy(visitedBefore = true, isCompleted = true) else it } },
        )
    }
}

/**
 * 코스 진행률을 셈.
 *   stops   = 코스 장소 (순서대로)
 *   matched = stops와 같은 순서로, 장소마다 서버에서 찾은 장소 (matchStop). 못 찾았으면 null
 */
fun courseProgress(stops: List<CourseStop>, matched: List<Place?>): CourseProgress {
    val items = stops.mapIndexed { index, stop -> CourseItem(stop, matched.getOrNull(index)) }
    val next = items.firstOrNull { it.place != null && !it.visited }
    return CourseProgress(done = items.count { it.visited }, total = items.size, next = next?.stop, nextPlace = next?.place, items = items)
}

/** 서버 장소 목록으로 코스 진행률을 셈 (장소마다 matchStop) */
fun courseProgress(course: QuestCourse, places: List<Place>): CourseProgress =
    courseProgress(course.stops, course.stops.map { matchStop(places, it) })

/**
 * 의뢰서의 연작 퀘스트 띠 한 줄.
 *   badge = 앞의 동그란 배지 글자 ("궁"), text = 띠의 글
 *   clickable = 누르면 다음 목적지의 길잡이를 여는 띠인지 ("다음: ○○ ›"일 때만)
 */
data class CourseStrip(val badge: String, val text: String, val clickable: Boolean)

/**
 * 장소 placeId의 의뢰서에 붙일 띠. 그 장소가 코스에서 찾은 장소가 아니면 null.
 *   완주            "궁궐 순례 완주! 5/5"
 *   여기가 다음 목적지 "궁궐 순례 2/5 · 여기가 다음 목적지"
 *   그 밖           "궁궐 순례 2/5 · 다음: 창경궁 ›" (누르면 창경궁 길잡이)
 *   못 찾은 곳만 남음  "궁궐 순례 4/5 · 나머지는 준비 중"
 */
fun courseStrip(course: QuestCourse, progress: CourseProgress, placeId: Long): CourseStrip? {
    if (progress.items.none { it.place?.placeId == placeId }) return null
    val count = "${course.title} ${progress.done}/${progress.total}"
    val next = progress.next
    return when {
        progress.complete -> CourseStrip(course.badge, "${course.title} 완주! ${progress.done}/${progress.total}", clickable = false)
        next == null -> CourseStrip(course.badge, "$count · 나머지는 준비 중", clickable = false)
        progress.nextPlace?.placeId == placeId -> CourseStrip(course.badge, "$count · 여기가 다음 목적지", clickable = false)
        else -> CourseStrip(course.badge, "$count · 다음: ${next.name} ›", clickable = true)
    }
}

/** 마이페이지 연작 퀘스트 카드의 진행 한 줄. "2/5 · 다음: 창경궁", 완주면 "5/5 · 완주했어요!" */
fun courseCardText(progress: CourseProgress): String {
    val count = "${progress.done}/${progress.total}"
    val next = progress.next
    return when {
        progress.complete -> "$count · 완주했어요!"
        next != null -> "$count · 다음: ${next.name}"
        progress.items.none { it.place != null } -> "$count · 코스를 준비 중이에요"
        else -> "$count · 나머지는 준비 중"
    }
}

/**
 * 의뢰서의 연작 퀘스트 띠 상태 (MapUiState.course). 시트를 닫거나 다른 장소를 열면 비움.
 *   course   = 연 장소가 장소 후보인 코스. null이면 띠가 없음 (코스 장소가 아니거나, 진행률을 못 받음)
 *   progress = 받은 진행률. 받는 중이면 null이고, 그동안에도 띠 자리를 잡아 둠 (의뢰서 종이 높이가 펼쳐지는 중에 바뀌지 않게)
 */
data class CourseUi(val course: QuestCourse? = null, val progress: CourseProgress? = null) {
    /** 장소 placeId의 의뢰서에 그릴 띠. 받는 중이면 같은 높이의 "확인하는 중" 띠, 띠가 없으면 null */
    fun strip(placeId: Long): CourseStrip? {
        val course = course ?: return null
        val progress = progress ?: return CourseStrip(course.badge, "${course.title} · 진행 상황을 확인하는 중…", clickable = false)
        return courseStrip(course, progress, placeId)
    }

    /** 장소 placeId의 도착 인증에 성공했을 때 (CourseProgress.afterVisit) */
    fun afterVisit(placeId: Long): CourseUi = copy(progress = progress?.afterVisit(placeId))

    /**
     * 떠 있는 띠가 코스 of의 띠일 때만 그 진행률. 다른 코스의 띠거나 띠가 없으면 null.
     * 완주 칭호(궁궐 지킴이)를 볼 때 씀: 관심사 코스의 띠가 떠 있을 때 그 진행률을 궁궐 순례의 것으로 잘못 읽지 않게 (ui/map/MapScreen.kt의 titleCheckFor)
     */
    fun progressOf(of: QuestCourse): CourseProgress? = progress.takeIf { course?.code == of.code }
}

/**
 * 받은 진행률로 만든 띠 상태.
 *   placeId = 의뢰서를 연 장소. 코스에서 찾은 장소가 아니면(이름만 같은 다른 곳) 띠 없음
 *   visited = 그 장소를 이미 가 봤는지 (장소 상세 기준). 진행률을 받는 사이에 도착 인증을 했으면 받은 값이 인증 전일 수 있어서 맞춰 줌
 */
fun courseUiOf(course: QuestCourse, progress: CourseProgress, placeId: Long, visited: Boolean): CourseUi {
    if (progress.items.none { it.place?.placeId == placeId }) return CourseUi()
    return CourseUi(course, if (visited) progress.afterVisit(placeId) else progress)
}

/**
 * 코스의 다음 목적지를 진행 중인 퀘스트로 수락할 때 저장할 값. 지도 의뢰서의 [퀘스트 수락], 퀘스트 뽑기의 수락과 같은 값을 옮김
 * (인증 반경, 예상 점수, 카테고리, 행사 장소면 종료일)
 */
fun acceptedQuestOf(place: Place): AcceptedQuest = AcceptedQuest(
    place.placeId, place.name, place.lat, place.lng, place.radius, place.expectedPoint, place.category,
    availableUntil = place.availableUntil,
)
