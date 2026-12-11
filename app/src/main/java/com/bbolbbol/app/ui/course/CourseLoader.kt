package com.bbolbbol.app.ui.course

import com.bbolbbol.app.data.ApiService
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.apiCall

/**
 * 코스 진행률을 서버에서 받음: 코스 장소를 모두 덮는 원(courseSearch)으로 GET /places를 한 번만 부르고,
 * 응답에서 코스 장소를 찾아(matchStop) 가 본 곳을 셈.
 *
 * 캐시하지 않음: 화면(의뢰서, 마이페이지)을 열 때마다 새로 받음. 로그아웃 뒤 다른 계정에 앞 사람의 진행률이 남지 않고,
 * 다른 기기에서 인증한 것도 다음에 열면 보임.
 * 요청이 실패하면 failure (의뢰서는 띠를 숨기고, 마이페이지 카드는 "불러오지 못했어요"). 장소를 못 찾은 것("준비 중")과는 다름
 *   api = 테스트에서 가짜 서버를 끼울 때만 넘김
 */
suspend fun loadCourseProgress(course: QuestCourse, api: ApiService = Network.api): Result<CourseProgress> {
    val search = courseSearch(course)
    return apiCall { api.places(search.lat, search.lng, search.radius, size = COURSE_SEARCH_SIZE, category = course.category) }
        .map { courseProgress(course, it.places) }
}

/**
 * 내 관심 카테고리를 받음 (GET /users/me/onboarding의 interests: 온보딩에서 고른 순서, 0~3개). 코스 목록의 순서를 정함 (courseEntries).
 * 요청이 실패하면 failure → 마이페이지는 궁궐 순례만 보임
 *   api = 테스트에서 가짜 서버를 끼울 때만 넘김
 */
suspend fun loadInterests(api: ApiService = Network.api): Result<List<String>> = apiCall { api.onboarding() }.map { it.interests }

/**
 * 관심사 코스를 만들 추천 장소를 받음: (lat, lng)에서 GET /places/recommendations를 구역마다 INTEREST_COURSE_SIZE곳씩 한 번.
 * 관심 카테고리의 구역이 한 응답에 다 들어 있어서, 만들 코스가 여럿이어도 한 번만 부름 (구역 고르기는 draftInterestCourse).
 * 요청이 실패하면 failure ("코스를 만들지 못했어요"). 주변에 장소가 적어 구역이 빠진 것("주변에 ○○이 적어요")과는 다름
 *   api = 테스트에서 가짜 서버를 끼울 때만 넘김
 */
suspend fun loadInterestSections(lat: Double, lng: Double, api: ApiService = Network.api): Result<List<RecommendationSection>> =
    apiCall { api.recommendedPlaces(lat, lng, size = INTEREST_COURSE_SIZE) }.map { it.sections }

/**
 * 코스의 다음 목적지를 진행 중인 퀘스트로 수락함 (의뢰서 띠의 "다음: ○○ ›", 마이페이지 카드의 [다음 목적지 길잡이]).
 * 이미 수락한 곳이면 수락할 때 저장한 값을 그대로 둠.
 * 길잡이를 열기 전에 먼저 불러야 함: 길잡이는 진행 중인 퀘스트에만 열리고, 진행 중이 아니면 상세 시트로 열리거나 바로 닫힘 (ui/guide/QuestGuide.kt)
 */
fun acceptCourseNext(next: Place) {
    if (QuestStore.accepted.value.none { it.placeId == next.placeId }) QuestStore.accept(acceptedQuestOf(next))
}
