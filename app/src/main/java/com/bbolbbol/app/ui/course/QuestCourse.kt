package com.bbolbbol.app.ui.course

// =====================================================================================
// 연작 퀘스트 (20단계): 정해 둔 장소 여러 곳을 순서대로 돌면 완주하는 코스. 지금은 "궁궐 순례" 하나.
//
//   QuestCourse.kt     코스 정의 (이 파일)
//   CourseProgress.kt  코스 장소를 서버 장소 목록에서 찾고(matchStop) 진행률을 세는 순수 함수, 의뢰서 띠·마이페이지 카드의 문구
//   CourseLoader.kt    GET /places 한 번으로 코스 진행률을 받음 (캐시 없음)
//
// 서버에는 코스가 없음 (명세에 없는 앱 화면 기능). 서버 API는 지금 것만 씀: GET /places의 visitedBefore로 가 본 곳을 셈.
// 쓰는 곳: 의뢰서의 연작 퀘스트 띠(ui/map/QuestCourseStrip.kt), 마이페이지의 연작 퀘스트 카드(ui/mypage/MyPageCourseCard.kt)
// 타입이 public인 까닭: MapUiState, MyPageUiState(public)의 필드로 들어감
// =====================================================================================

/** 코스의 장소 하나. 이름과 좌표로 서버의 장소를 찾음 (matchStop). 순서는 코스의 stops 순서 */
data class CourseStop(val name: String, val lat: Double, val lng: Double)

/**
 * 연작 퀘스트 코스 하나.
 *   code     = 코스 코드 (앱 안에서만 씀)
 *   title    = 화면에 쓰는 이름 ("궁궐 순례")
 *   category = 코스 장소의 카테고리 코드. 장소를 찾을 때 이 카테고리만 받음 (GET /places?category=)
 *   stops    = 순서대로 돌 장소
 *   completionTitle = 완주하면 받는 칭호 이름 ("궁궐 지킴이"). 칭호 화면이 씀 (코스 정의에 같이 둬서 코스를 늘릴 때 한곳만 고침)
 */
data class QuestCourse(
    val code: String,
    val title: String,
    val category: String,
    val stops: List<CourseStop>,
    val completionTitle: String,
) {
    /** 띠·카드 앞의 동그란 배지에 쓰는 한 글자 ("궁") */
    val badge: String get() = title.take(1)
}

/**
 * 궁궐 순례: 서울의 다섯 궁. 이름과 좌표는 서버 시드(V900__seed_places.sql, V903__seed_places_seoul.sql)에서 옮김.
 * 장소 id는 적지 않음: DB가 자동으로 매기고 실서버와 로컬의 행이 달라 같다는 보장이 없어서, 앱이 실행 중에 이름과 좌표로 찾음.
 * 카카오 장소 id(참고용): 경복궁 18619553, 창덕궁 10771162, 창경궁 11156260, 덕수궁 10305191, 경희궁 10166255
 */
val PALACE_TOUR = QuestCourse(
    code = "PALACE_TOUR",
    title = "궁궐 순례",
    category = "HERITAGE",
    stops = listOf(
        CourseStop("경복궁", 37.577613288258206, 126.97689786832184),
        CourseStop("창덕궁", 37.57964694739535, 126.99099980677127),
        CourseStop("창경궁", 37.5794165384496, 126.995199911733),
        CourseStop("덕수궁", 37.5655638710672, 126.974894754989),
        CourseStop("경희궁", 37.5707881525953, 126.968649079046),
    ),
    completionTitle = "궁궐 지킴이",
)

/** 앱이 아는 코스 전부. 지금은 하나지만 여러 개를 받게 목록으로 둠 */
val QUEST_COURSES: List<QuestCourse> = listOf(PALACE_TOUR)
