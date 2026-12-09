package com.bbolbbol.app.ui.course

import com.bbolbbol.app.data.ApiService
import com.bbolbbol.app.data.Network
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
