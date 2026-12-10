package com.bbolbbol.app.ui.mypage

import android.Manifest
import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.InterestCourseStore
import com.bbolbbol.app.data.MakeAttempt
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.ProfileColorRequest
import com.bbolbbol.app.data.StatsResponse
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.course.CourseDraft
import com.bbolbbol.app.ui.course.CourseEntry
import com.bbolbbol.app.ui.course.CourseNotice
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.CourseSpot
import com.bbolbbol.app.ui.course.CourseState
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.QuestCourse
import com.bbolbbol.app.ui.course.acceptCourseNext
import com.bbolbbol.app.ui.course.attemptNotice
import com.bbolbbol.app.ui.course.courseEntries
import com.bbolbbol.app.ui.course.courseFar
import com.bbolbbol.app.ui.course.coursesToMake
import com.bbolbbol.app.ui.course.draftInterestCourse
import com.bbolbbol.app.ui.course.loadCourseProgress
import com.bbolbbol.app.ui.course.loadInterestSections
import com.bbolbbol.app.ui.course.loadInterests
import com.bbolbbol.app.ui.course.makeAttemptOf
import com.bbolbbol.app.ui.course.selectedEntry
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.needsRecommendRefresh
import com.bbolbbol.app.ui.map.granted
import com.bbolbbol.app.ui.map.rememberMyLocation
import com.bbolbbol.app.ui.theme.FloatingErrorBanner
import com.bbolbbol.app.ui.theme.PillTabs
import com.bbolbbol.app.ui.title.earnedTitles
import com.bbolbbol.app.ui.title.loadAllCompletions
import com.bbolbbol.app.ui.title.rememberDoneTitles
import com.bbolbbol.app.ui.userquest.UserQuestMyPageEntry
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

// =====================================================================================
// 마이페이지 (아래 탭 "마이")
//
// 와이어프레임 순서 (위 → 아래):
//   1) 프로필: 사진(카메라 표시, 누르면 "프로필 꾸미기" 바텀시트) | 닉네임 + 톱니바퀴(→ 개인정보 관리, 프로필 수정)
//                | 1,300점 >   (닉네임 바로 아래 줄. 누르면 → 포인트 내역)
//   2) 기간 탭: [주간 | 월간 | 연간] 알약 탭 (랭킹·포인트 내역 화면과 같은 PillTabs, 고른 칸 연보라)
//   3) 기간 카드 (탭에 따라 바뀜):
//        < 기간 >  /  2,450점 [▼600 지난달보다]  /  인증 N회 · 장소 N곳 · N일 다녀왔어요
//        주간 = 월~일 한 줄 발바닥 도장, 월간 = 발바닥 달력, 연간 = 12달 히트맵(4x3, 진할수록 점수 많음. 누르면 그 달 월간으로)
//        도장(300점 이상 진한 보라 / 미만 연보라)을 누르면 바텀시트(MapScreen.kt와 같은 ModalBottomSheet)에 그날 활동(사진, 장소, 시간)
//        바텀시트 제목 줄 오른쪽 끝 "전체 보기 >" → 활동 일지
//   4) 카테고리 카드: 같은 기간의 카테고리 도넛 + 오른쪽에 세로 범례 ("이번 주 카테고리" / "12월 카테고리" / "2026년 카테고리")
// 20단계에 더한 카드 (와이어프레임에 없음):
//   1-0) 내 칭호 카드 (프로필 바로 아래, 내 파티 퀘스트 줄 위): 배지 네 칸 + "다음 칭호까지: 카페 2곳 더" (MyPageTitleCard.kt)
//   1-2) 연작 퀘스트 카드 (내 파티 퀘스트 줄 아래, 기간 탭 위): 코스 칩 줄(내 관심사 코스 + 궁궐 순례) + 고른 코스의 도장 칸
//        + [다음 목적지 길잡이], 관심사 코스를 완주하면 [새 코스 받기] (MyPageCourseCard.kt)
//   5) 주변 도감 카드 (맨 아래): 내 위치에서 2km 안의 장소 중 가 본 곳을 카테고리별로 "카페 3/12" (MyPageCollection.kt)
//
// 쓰는 API (ApiService.kt에 정의, api-docs 기준):
//   GET /users/me               닉네임, 프로필 바탕색(profileColor), 프로필 사진 주소(profileImageUrl)
//   GET /users/me/points        totalPoint → 닉네임 아래 포인트 줄
//   GET /users/me/stats?period=WEEK|MONTH|YEAR&date=보고 있는 날  기간 통계 하나로 3), 4) 카드를 다 그림
//        timeline(주·월 = 하루하루, 연 = 한 달씩) → 도장/히트맵, totalPoint + previous.totalPoint → 점수와 "지난달보다" 배지,
//        completionCount / placeCount → 인증 N회 · 장소 N곳, categories → 도넛
//   GET /place-categories       카테고리 코드 → 이름 (도넛 범례 글자. MyPageCommon.kt의 fetchCategoryNames)
//   GET /users/me/completions?from=2026-11-05&to=2026-11-05  도장을 누른 그날의 방문 기록 → 바텀시트 (사진, 장소, 시간)
//   GET /users/me/completions?size=50&cursor=  활동 일지 전체를 이어 받음 → 내 칭호 카드 (ui/title/TitleLoader.kt)
//   GET /users/me/onboarding    관심 카테고리(고른 순서) → 연작 퀘스트 카드의 코스 목록 (ui/course/InterestCourse.kt)
//   GET /places?category=HERITAGE&...  코스 장소를 덮는 원으로 코스마다 한 번 → 연작 퀘스트 카드의 진행률 (ui/course/CourseLoader.kt)
//   GET /places/recommendations?size=5  내 위치 주변의 관심 카테고리 추천 → 아직 없는 관심사 코스를 만들 때와 [새 코스 받기]에서만
//   GET /places?lat=&lng=&radius=2000&size=200  내 위치 주변 장소 → 주변 도감 카드 (장소마다 오는 visitedBefore로 셈)
//
// 프로필 동그라미: 사진이 있으면 사진, 없으면 고른 바탕색 동그라미 안의 발바닥(PawAvatar, 발바닥 모양은 그대로).
// 누르면 "프로필 꾸미기" 바텀시트(바탕색 8개, 앨범에서 사진 고르기, 사진 지우기). 고르면 미리보기만 바뀌고 [확인]을 눌러야 저장
//   PATCH /users/me/profile, POST·DELETE /users/me/profile-image (자세한 것은 ProfileEditSheet.kt)
//
// 파일 나눔 (화면 하나 = UiState + ViewModel + Screen 은 이 파일에 그대로, 그림 부품만 따로):
//   MyPageCalendar.kt          기간 카드 (발바닥 달력, 주간 한 줄, 연간 히트맵)  → PeriodActivityCard
//   MyPageCategoryDonut.kt     카테고리 도넛 카드                          → CategoryCard
//   MyPageTitleCard.kt         내 칭호 카드 (배지 네 칸, 다음 칭호 한 줄)        → TitleCard
//   MyPageCourseCard.kt        연작 퀘스트 카드 (코스 칩 줄, 도장 칸)            → CourseCard
//   MyPageCollection.kt        주변 도감 카드 (카테고리별 가 본 곳 / 전체)        → CollectionCard
//   MyPageDayActivitySheet.kt  도장을 누르면 올라오는 하루 바텀시트 내용        → DayActivitySheet
//   ProfileEditSheet.kt        프로필 동그라미와 "프로필 꾸미기" 바텀시트 내용   → EditableProfileAvatar, ProfileEditSheet
// =====================================================================================

/** 바텀시트에서 하루 방문 기록을 한 번에 받는 개수 (api-docs: size 최대 50). 하루에 50곳 넘게 다니는 일은 없다고 봄 */
private const val DAY_ACTIVITY_SIZE = 50


/**
 * 통계 기간. 서버에는 이름(WEEK, MONTH, YEAR)을 그대로 보냄.
 * WEEK는 월~일, MONTH는 1일~말일, YEAR는 1월~12월 (모두 한국 시간)
 * 원래 통계 화면(StatsScreen.kt)에 있던 것. 통계 화면을 지우면서 이 화면만 쓰게 돼서 여기로 옮김.
 * 쓰는 곳: 이 파일(탭 글자, MyPageUiState.period, 기간 계산 함수), MyPageCalendar.kt("지난달보다" 배지)
 */
enum class StatsPeriod(
    val label: String, // 버튼 이름
    val word: String, // "이번 주에는 아직 활동이 없어요"처럼 문장에 들어갈 말
    val previousWord: String, // 앞 기간 이름 ("지난주보다 +3회")
    val previousWith: String, // 앞 기간 + 와/과 (받침에 따라 달라서 따로 적음)
) {
    WEEK("주간", "이번 주", "지난주", "지난주와"),
    MONTH("월간", "이번 달", "지난달", "지난달과"),
    YEAR("연간", "올해", "작년", "작년과"),
}

/** 기간의 첫날. 주간 = 그 주 월요일, 월간 = 1일, 연간 = 1월 1일 (서버 기간과 같음: WEEK는 월~일). internal: 달력 파일(MyPageCalendar.kt)에서도 씀 */
internal fun periodStart(period: StatsPeriod, d: LocalDate): LocalDate = when (period) {
    StatsPeriod.WEEK -> d.with(DayOfWeek.MONDAY)
    StatsPeriod.MONTH -> d.withDayOfMonth(1)
    StatsPeriod.YEAR -> d.withDayOfYear(1)
}

/** 날짜 d를 기간 단위로 n칸 옮김 (n = -1 이면 지난주/지난달/작년, +1 이면 다음) */
private fun shiftPeriod(period: StatsPeriod, d: LocalDate, n: Long): LocalDate = when (period) {
    StatsPeriod.WEEK -> d.plusWeeks(n)
    StatsPeriod.MONTH -> d.plusMonths(n)
    StatsPeriod.YEAR -> d.plusYears(n)
}

/** > 를 누를 수 있는지. 다음 기간의 첫날이 오늘보다 뒤면 못 감 (미래 날짜는 서버가 COMMON400, api-docs). internal: 달력 파일(MyPageCalendar.kt)에서도 씀 */
internal fun canGoNext(period: StatsPeriod, d: LocalDate): Boolean =
    !periodStart(period, shiftPeriod(period, d, 1)).isAfter(LocalDate.now())

/** 기간 카드 맨 위 제목. 주간 "11/30 ~ 12/6", 월간 "2026년 11월", 연간 "2026년". internal: 달력 파일(MyPageCalendar.kt)에서도 씀 */
internal fun periodTitle(period: StatsPeriod, d: LocalDate): String = when (period) {
    StatsPeriod.WEEK -> {
        val start = periodStart(period, d)
        val end = start.plusDays(6)
        "${start.monthValue}/${start.dayOfMonth} ~ ${end.monthValue}/${end.dayOfMonth}"
    }
    StatsPeriod.MONTH -> "%d년 %d월".format(d.year, d.monthValue)
    StatsPeriod.YEAR -> "%d년".format(d.year)
}

/** 카테고리 카드 제목. 이번 주면 "이번 주 카테고리", 지난 주들은 "11/23 ~ 11/29 카테고리". internal: 도넛 파일(MyPageCategoryDonut.kt)에서 씀 */
internal fun categoryTitle(period: StatsPeriod, d: LocalDate): String = when (period) {
    StatsPeriod.WEEK ->
        if (periodStart(period, d) == periodStart(period, LocalDate.now())) "이번 주 카테고리"
        else "${periodTitle(period, d)} 카테고리"
    StatsPeriod.MONTH -> "${d.monthValue}월 카테고리"
    StatsPeriod.YEAR -> "${d.year}년 카테고리"
}

data class MyPageUiState(
    val loading: Boolean = false,
    val error: String? = null, // 불러오기 실패 문구. 화면 위쪽에 떠 있는 알림(FloatingErrorBanner)으로 보여줌

    // 1) 프로필 (GET /users/me)
    val nickname: String = "", // 닉네임이 없는 계정(온보딩 전 카카오 가입자)이면 빈 문자열
    val profileColor: String? = null, // 프로필 바탕색 "#DCEAFF". null이면 기본색 (Color.kt의 profileColorOf)
    val profileImageUrl: String? = null, // 프로필 사진 주소 "/files/profiles/..". null이면 사진 없음 → 색 발바닥

    // 1-1) 프로필 꾸미기 바텀시트 (ProfileEditSheet.kt)
    // 고르고 있는 값(초안). null이면 시트가 닫힌 상태. [확인]을 누르기 전에는 위의 저장된 값(profileColor, profileImageUrl)은 그대로
    val profileDraft: ProfileDraft? = null,
    val profilePhotoReading: Boolean = false, // 고른 사진을 줄여 읽는 중. 이때는 고르기·확인을 막음
    val profileSaving: Boolean = false, // [확인]으로 저장 중. 이때는 시트의 버튼을 모두 막고 시트를 닫을 수 없음
    val profileError: String? = null, // 실패 문구 (시트 안에 빨간 글자)

    // 1) 프로필의 닉네임 아래 포인트 줄 (GET /users/me/points). 아직 못 받았으면 null이고 화면에는 "-"
    val totalPoint: Long? = null,

    // 2) 기간 탭 + 3) 기간 카드 + 4) 카테고리 카드
    // StatsPeriod(WEEK, MONTH, YEAR)는 이 파일의 StatsPeriod를 씀 → 탭 글자("주간"...), "지난달" 같은 말도 같음
    val period: StatsPeriod = StatsPeriod.MONTH, // 고른 탭. 처음엔 월간(발바닥 달력)
    val anchor: LocalDate = LocalDate.now(), // 보고 있는 기간 안의 아무 날. < > 로 한 주/한 달/한 해씩 움직임. 오늘보다 뒤로는 안 감
    // 기간 통계 하나로 기간 카드와 카테고리 카드를 같이 그림 (GET /users/me/stats?period=..&date=anchor).
    // 다른 기간으로 넘어가면 null로 비워서, 이전 기간의 도장·도넛이 잠깐 남아 보이지 않게 함
    val periodStats: StatsResponse? = null,
    val periodLoading: Boolean = false,

    // 3-1) 도장을 누르면 뜨는 바텀시트 (GET /users/me/completions?from=그날&to=그날)
    val selectedDay: LocalDate? = null, // 누른 날짜. null이면 바텀시트를 닫은 상태
    val dayActivities: List<CompletionLogItem> = emptyList(), // 그날 방문 기록 (시간 순서)
    val dayLoading: Boolean = false,
    val dayError: String? = null, // 그날 기록 받기 실패 문구 (바텀시트 안에 빨간 글자로)

    // 4) 카테고리 카드 범례 글자
    val categoryNames: Map<String, String> = emptyMap(), // 카테고리 코드 → 이름 (GET /place-categories). 못 받았으면 비어 있고 코드 그대로 보여줌

    // 1-0) 내 칭호 카드 (ui/title/, MyPageTitleCard.kt). 마이 탭에 들어올 때마다 활동 일지 전체를 받아 칭호를 셈
    // 받은 활동 일지. null = 모름(아직 못 받았거나 요청이 실패함: 실패면 titleFailed = true).
    // 다시 받는 동안에는 전에 받은 값을 그대로 두고(깜빡임 방지), 그 요청이 실패하면 null로 비움 (연작 퀘스트 진행률과 같은 규칙).
    // 궁궐 지킴이 칭호는 아래 courseStates의 궁궐 순례 진행률로 셈 (같은 값을 연작 퀘스트 카드와 같이 씀. palaceCourse)
    val titleLog: List<CompletionLogItem>? = null,
    val titleFailed: Boolean = false, // 요청이 실패함 → 카드에 "불러오지 못했어요"

    // 1-2) 연작 퀘스트 카드 (ui/course/, MyPageCourseCard.kt). 마이 탭에 들어올 때마다 관심사와 코스마다의 진행률을 받음
    // 코스 목록(칩 줄): 내 관심 카테고리 순서대로 관심사 코스, 궁궐 순례는 관심사에 유적지가 없으면 맨 끝 (ui/course/의 courseEntries).
    // 관심사가 없거나 온보딩을 못 받았으면 궁궐 순례 하나 (칩 줄 없이 전과 같은 카드)
    val courseEntries: List<CourseEntry> = courseEntries(emptyList()),
    // 칩으로 고른 코스의 코드. null = 고른 적 없음 → 코스가 실제로 있는 첫 자리를 보임 (courseShown)
    val coursePicked: String? = null,
    // 코스 코드 → 그 코스의 상태 (진행률, 받는 중, 실패, 만드는 중, 못 만든 까닭. ui/course/의 CourseState). 없는 코드는 기본값(아직 모름)
    val courseStates: Map<String, CourseState> = emptyMap(),
    // 관심사 코스를 만들 내 위치: 이 화면이 보이는 동안 새로 잰 위치만 (기기가 기억하던 옛 위치는 넣지 않음). 모르면 null.
    // 이 자리에서 추천을 받아 코스를 만들거나 새로 받고, 이 자리가 코스에서 멀면 [이 근처로 새 코스 받기]를 엶 (farFromCourse)
    val courseAt: CourseSpot? = null,

    // 5) 주변 도감 카드 (MyPageCollection.kt). 내 위치를 알게 되면 GET /places(2km, 200곳)를 받아 카테고리별로 가 본 곳을 셈
    val collection: CollectionStats? = null, // 받은 도감. 아직 못 받았으면(위치를 모름, 받는 중, 실패) null
    val collectionLoading: Boolean = false,
    val collectionFailed: Boolean = false,
) {
    /** 코스 code의 상태. 아직 아무것도 모르면 기본값 */
    fun courseState(code: String): CourseState = courseStates[code] ?: CourseState()

    /** 연작 퀘스트 카드에 보이는 코스 자리: 칩으로 고른 코스, 고른 적이 없거나 그 코스가 목록에서 빠졌으면 코스가 실제로 있는 첫 자리 */
    val courseShown: CourseEntry get() = selectedEntry(courseEntries, coursePicked)

    /**
     * 지금 있는 곳(courseAt)이 코스 자리 entry의 관심사 코스에서 먼지 (ui/course/의 courseFar: 코스 가운데에서 3km 넘게).
     * 내 위치를 모르거나, 코스를 아직 못 만들었거나, 궁궐 순례(고정 코스)면 false
     */
    fun farFromCourse(entry: CourseEntry): Boolean {
        val course = entry.course?.takeIf { entry.generated } ?: return false
        return courseAt?.let { courseFar(course, it) } == true
    }

    /** 궁궐 순례의 상태. 내 칭호의 궁궐 지킴이가 이 진행률을 씀 (관심사 코스의 진행률은 칭호에 쓰지 않음) */
    val palaceCourse: CourseState get() = courseState(PALACE_TOUR.code)

    /** 어느 코스든 추천을 받아 만드는 중인지 (처음 만들기, 새 코스 받기). 그동안 [새 코스 받기]와 [다시 시도]를 막음 */
    val courseMaking: Boolean get() = courseStates.values.any { it.making }
}

/** 코스 목록을 바꿈. 목록에서 빠진 코스의 상태는 버림 */
internal fun MyPageUiState.withCourseEntries(entries: List<CourseEntry>): MyPageUiState =
    copy(courseEntries = entries, courseStates = courseStates.filterKeys { code -> entries.any { it.code == code } })

/** 코스 code의 상태를 바꿈. 목록에 없는 코스면(관심사에서 빠짐) 아무것도 안 함: 늦게 온 응답이 빠진 코스의 상태를 되살리지 않게 */
internal fun MyPageUiState.withCourseState(code: String, change: (CourseState) -> CourseState): MyPageUiState =
    if (courseEntries.none { it.code == code }) this else copy(courseStates = courseStates + (code to change(courseState(code))))

/**
 * 마이 탭에 들어와 코스를 다시 받기 시작할 때: 목록을 entries로 바꾸고 코스마다 받는 중으로 표시함.
 *   - 만들어 둔 코스: 받는 동안 전에 받은 진행률을 그대로 둠 (깜빡임 방지). 지난번의 실패·안내·만드는 중 표시는 지움
 *   - 아직 못 만든 관심사 코스: 진행률 없이 기본값 (곧 만들거나 내 위치를 기다림)
 */
internal fun MyPageUiState.coursesReloading(entries: List<CourseEntry>): MyPageUiState = copy(
    courseEntries = entries,
    courseStates = entries.associate { entry ->
        entry.code to if (entry.course == null) CourseState() else CourseState(progress = courseState(entry.code).progress, loading = true)
    },
)

/**
 * 아직 못 만든 관심사 코스의 자리에, 앱이 켜져 있는 동안 기억해 둔 못 만든 까닭(주변에 장소가 적음, 요청 실패)을 다시 보임.
 * 마이 탭에 다시 들어왔을 때 같은 자리에서는 추천을 다시 받지 않으므로(ui/course/의 coursesToMake), 지난번 안내를 그대로 보여 줌.
 * 만드는 중이거나 이미 까닭이 보이는 자리는 그대로 둠
 *   attempts = 카테고리 코드 → 못 만든 마지막 시도 (InterestCourseStore.attempts)
 */
internal fun MyPageUiState.withMakeAttempts(attempts: Map<String, MakeAttempt>): MyPageUiState =
    courseEntries.fold(this) { s, entry ->
        val attempt = attempts[entry.category]
        val state = s.courseState(entry.code)
        if (!entry.generated || entry.course != null || attempt == null || state.making || state.notice != null) s
        else s.withCourseState(entry.code) { it.copy(notice = attemptNotice(attempt)) }
    }

/**
 * 코스 course의 진행률 요청이 끝났을 때. 실패하면 진행률을 비우고 failed (카드에 "불러오지 못했어요").
 * 받는 사이에 그 자리의 코스가 바뀌었거나([새 코스 받기]) 목록에서 빠졌으면 버림: 옛 코스의 진행률로 새 코스를 덮지 않게
 */
internal fun MyPageUiState.courseProgressLoaded(course: QuestCourse, result: Result<CourseProgress>): MyPageUiState =
    if (courseEntries.none { it.course == course }) this
    else withCourseState(course.code) { it.copy(loading = false, failed = result.isFailure, progress = result.getOrNull()) }

/**
 * 추천을 받아 코스 자리 target의 코스를 만들어 본 결과를 넣음.
 *   draft = 만들어 본 결과. 추천 요청이 실패했으면 null
 *   renew = [새 코스 받기]였는지 (못 만든 까닭의 문구가 다름)
 *   entries = 만든 코스를 저장한 뒤의 코스 목록 (만들었을 때만 씀)
 * 만들었으면 목록을 바꾸고 그 코스의 진행률을 바로 넣음(추천 응답으로 셈). 못 만들었으면 까닭만 남기고 하던 코스와 진행률은 그대로
 */
internal fun MyPageUiState.courseMade(target: CourseEntry, draft: CourseDraft?, renew: Boolean, entries: List<CourseEntry>): MyPageUiState = when (draft) {
    is CourseDraft.Made ->
        if (courseEntries.none { it.code == target.code }) this
        else withCourseEntries(entries).withCourseState(target.code) { CourseState(progress = draft.progress) }
    CourseDraft.Short -> withCourseState(target.code) { it.copy(making = false, notice = if (renew) CourseNotice.NOTHING_NEW else CourseNotice.TOO_FEW) }
    null -> withCourseState(target.code) { it.copy(making = false, notice = CourseNotice.FAILED) }
}

class MyPageViewModel : ViewModel() {
    private val _ui = MutableStateFlow(MyPageUiState())
    val ui = _ui.asStateFlow()

    /**
     * 마이 탭에 들어올 때마다 부름 (하위 화면에서 돌아올 때도 → 바뀐 닉네임이 바로 보임).
     * 서로 상관없는 요청이라 모두 동시에 보냄.
     * 지금 진행 중인 불러오기. 탭을 빠르게 오가서 refresh()가 겹치면 이전 것을 취소함
     * → 늦게 온 이전 응답이 새 값을 덮어쓰지 않음 (PointHistoryScreen.kt의 historyJob과 같은 방식)
     */
    private var refreshJob: Job? = null

    /**
     * 프로필(색·사진)을 저장하기 시작한 횟수. 저장을 시작할 때마다 1 늘림.
     * refresh()는 시작할 때 이 값을 기억해 두고, 응답이 왔을 때 값이 달라졌으면(그 사이에 저장을 시작했으면)
     * 받은 색·사진을 쓰지 않음 → 저장이 끝난 뒤 늦게 도착한 옛 GET /users/me 응답이 방금 고른 값을 되돌리지 않음
     */
    private var profileEdits = 0

    fun refresh() {
        val editsAtStart = profileEdits
        // 주변 도감의 기준 위치를 비움 → 이 뒤에 처음 오는 내 위치로 도감을 새로 받음 (locationUpdated)
        collectionAt = null
        refreshJob?.cancel() // 이전 요청 취소. 안의 async 3개도 같이 취소됨
        // 기간 통계는 따로 불러옴 (보고 있던 탭과 기간 그대로. 하위 화면에서 돌아와도 유지됨)
        loadPeriod(_ui.value.period, _ui.value.anchor)
        loadCourses() // 연작 퀘스트 카드의 코스 목록과 진행률도 따로 (실패해도 위쪽 에러 알림을 띄우지 않고 카드 안에서 알림)
        loadTitles() // 내 칭호 카드가 쓸 활동 일지 전체도 따로 (실패하면 카드 안에서 알림)
        // collectionFailed도 지움: 지난번 도감 실패가 새로 들어온 화면에 남아, 위치를 찾는 중인데 "불러오지 못했어요"로 보이지 않게
        _ui.update { it.copy(loading = true, error = null, collectionFailed = false) }
        refreshJob = viewModelScope.launch {
            val meCall = async { apiCall { Network.api.me() } }
            val pointCall = async { apiCall { Network.api.pointSummary() } }
            // 도넛 범례에 쓸 카테고리 이름 (MyPageCommon.kt). 실패해도 코드 그대로 보여주면 돼서 에러로 치지 않음
            val namesCall = async { fetchCategoryNames() }

            val me = meCall.await()
            val point = pointCall.await()
            val names = namesCall.await()

            // 화면 핵심(프로필, 포인트) 중 하나라도 실패하면 위쪽에 에러를 보여줌.
            // (기간 통계 실패는 loadPeriod가 따로 알림)
            val failure = me.exceptionOrNull()
                ?: point.exceptionOrNull()

            _ui.update { s ->
                val m = me.getOrNull()
                s.copy(
                    loading = false,
                    error = failure?.message,
                    // 받기에 성공한 값만 바꾸고, 실패한 칸은 전에 보던 값을 그대로 둠
                    nickname = m?.nickname ?: s.nickname,
                    // 색·사진은 null도 뜻이 있는 값(안 고름, 사진 없음)이라 ?:를 쓰지 않음.
                    // 이 요청을 보낸 뒤에 저장을 시작했으면(저장 중이든 이미 끝났든) 서버 값이 옛 값일 수 있어서 덮지 않음
                    profileColor = if (m != null && profileEdits == editsAtStart) m.profileColor else s.profileColor,
                    profileImageUrl = if (m != null && profileEdits == editsAtStart) m.profileImageUrl else s.profileImageUrl,
                    totalPoint = point.getOrNull()?.totalPoint ?: s.totalPoint,
                    categoryNames = names.getOrNull() ?: s.categoryNames,
                    // 도감을 먼저 받고 카테고리 이름을 나중에 받았으면, 줄 이름(과 이름 순 정렬)을 새 이름으로 다시 만듦
                    collection = collectionPlaces?.let { collectionStats(it, names.getOrNull() ?: s.categoryNames) } ?: s.collection,
                )
            }
        }
    }

    // ---------------- 1-1) 프로필 꾸미기 바텀시트 ----------------

    /**
     * 시트를 연 횟수. 사진을 읽는 동안 시트를 닫거나 다시 열었으면, 늦게 다 읽은 사진을 새 초안에 넣지 않으려고 비교함
     */
    private var draftSession = 0

    /** 프로필 동그라미를 누름 → 지금 저장된 값으로 초안을 만들고 바텀시트를 엶 */
    fun openProfileSheet() {
        draftSession++
        _ui.update { it.openProfileDraft() }
    }

    /** [취소], 끌어내림, 바깥 누름 → 초안을 버리고 닫음. 저장 중에는 닫지 않음 (discardProfileDraft) */
    fun closeProfileSheet() {
        if (_ui.value.profileSaving) return
        draftSession++
        _ui.update { it.discardProfileDraft() }
    }

    /** 색 동그라미를 누름 → 초안의 색만 바꿈 (저장은 [확인]에서) */
    fun pickProfileColor(code: String) = _ui.update { it.draftColor(code) }

    /** [사진 지우기] → 초안에서 사진을 뺌 (지우기는 [확인]에서) */
    fun removeProfilePhoto() = _ui.update { it.draftRemovePhoto() }

    /**
     * 사진 선택기에서 고른 사진을 바로 줄여 JPEG로 만들어 초안에 넣음 (올리기는 [확인]에서).
     * 미리 읽어 두는 이유: 미리보기에 바로 보여 주고, 읽을 수 없는 파일이면 고르자마자 알려 주려고
     */
    fun pickProfilePhoto(resolver: ContentResolver, uri: Uri) {
        val s = _ui.value
        if (s.profileDraft == null) return // 시트가 닫힌 뒤에 결과가 옴
        if (s.profileSaving) {
            // 저장이 끝나기 전에 사진을 고름 (드묾). 말없이 버리지 않고 알려줌
            _ui.update { it.copy(profileError = "저장하고 있어요. 잠시 뒤 다시 골라 주세요.") }
            return
        }
        val session = draftSession
        _ui.update { it.copy(profilePhotoReading = true, profileError = null) }
        viewModelScope.launch {
            val picked = runCatching {
                withContext(Dispatchers.IO) {
                    val jpeg = resolver.toProfileJpeg(uri)
                    // 미리보기 그림. 방금 만든 JPEG를 다시 읽는 것이라 실패하면 읽을 수 없는 사진으로 봄
                    val preview = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: error("미리보기를 못 만듦")
                    PickedPhoto(jpeg, preview)
                }
            }
            if (session != draftSession) return@launch // 그 사이 시트를 닫았거나 새로 엶
            _ui.update { st ->
                picked.fold(
                    onSuccess = { st.draftPhoto(it) },
                    onFailure = { st.copy(profilePhotoReading = false, profileError = PROFILE_PHOTO_READ_FAIL) },
                )
            }
        }
    }

    /**
     * [확인] → 초안에서 바뀐 것만 저장하고, 다 되면 시트를 닫음.
     *   ① 사진: 새로 골랐으면 POST /users/me/profile-image(파트 이름 photo), 지우기로 했으면 DELETE
     *   ② 색: 바뀌었으면 PATCH /users/me/profile
     * 한 단계가 실패하면 거기서 멈추고 시트를 열어 둔 채 실패 문구. 앞에서 성공한 것은 저장된 값에 들어가 있어서
     * (예: 사진은 바뀌고 색은 실패) 다시 [확인]을 누르면 남은 것(색)만 저장함
     */
    fun confirmProfile() {
        if (!_ui.value.canConfirmProfile()) return
        profileEdits++ // 저장을 시작함 → 이 전에 보낸 refresh()의 늦은 응답이 고른 값을 덮지 않게
        _ui.update { it.profileSaveStarted() }
        viewModelScope.launch {
            // ① 사진
            val photoResult: Result<Unit> = when (val change = _ui.value.pendingPhotoChange()) {
                is PhotoChange.Upload -> {
                    val jpeg = change.photo.jpeg
                    val part = MultipartBody.Part.createFormData("photo", "profile.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
                    apiCall { Network.api.uploadProfileImage(part) }.map { r -> _ui.update { it.photoSaved(r.profileImageUrl) } }
                }
                PhotoChange.Delete -> apiCall { Network.api.deleteProfileImage() }.map { _ui.update { it.photoSaved(null) } }
                null -> Result.success(Unit)
            }
            photoResult.exceptionOrNull()?.let { e ->
                _ui.update { it.profileSaveFailed(e) }
                return@launch
            }
            // ② 색
            val color = _ui.value.pendingColor()
            if (color != null) {
                val colorResult = apiCall { Network.api.changeProfileColor(ProfileColorRequest(color)) }
                colorResult.exceptionOrNull()?.let { e ->
                    _ui.update { it.profileSaveFailed(e) }
                    return@launch
                }
                colorResult.getOrNull()?.let { r -> _ui.update { it.colorSaved(r.profileColor) } }
            }
            draftSession++
            _ui.update { it.profileSaveDone() }
        }
    }

    // ---------------- 1-0) 내 칭호 카드 ----------------

    /** 지금 진행 중인 활동 일지 전체 불러오기. refresh()가 겹치면 이전 것을 취소함 */
    private var titleJob: Job? = null

    /**
     * 칭호를 셀 활동 일지 전체를 받음 (ui/title/TitleLoader.kt: 50줄씩 커서로 이어 받음, 캐시 없음).
     * 마이 탭에 들어올 때마다 새로 받아서, 방금 지도에서 한 인증이나 올린 임무 사진이 바로 반영됨.
     * 받는 동안에는 전에 받은 일지를 그대로 보여 주고(깜빡임 방지), 실패하면 비우고 카드에 "불러오지 못했어요"
     */
    private fun loadTitles() {
        titleJob?.cancel()
        _ui.update { it.copy(titleFailed = false) }
        titleJob = viewModelScope.launch {
            val result = loadAllCompletions()
            // 다 받은 칭호를 기억해 둠 → 지도가 도착 인증 뒤에 일지를 또 받을지 정할 때 씀 (ui/title/의 mayGainTitle)
            result.getOrNull()?.let(::rememberDoneTitles)
            _ui.update { it.copy(titleFailed = result.isFailure, titleLog = result.getOrNull()) }
        }
    }

    // ---------------- 1-2) 연작 퀘스트 카드 ----------------

    /** 지금 진행 중인 코스 목록(관심사)과 진행률 불러오기. refresh()가 겹치면 이전 것을 취소함 */
    private var courseJob: Job? = null

    /** 지금 진행 중인 코스 만들기 (아직 없는 관심사 코스를 처음 만들기, 새 코스 받기, 다시 시도). 한 번에 하나만 돌고, refresh()가 취소함 */
    private var makeJob: Job? = null

    /** 이번에 마이 탭에 들어온 뒤 관심사를 받았는지. 받기 전에는 코스를 만들지 않음 (지난번 관심사로 만들면 그 사이 뺀 카테고리의 코스를 만들 수 있음) */
    private var interestsLoaded = false

    /**
     * 연작 퀘스트 카드의 코스 목록과 코스마다의 진행률을 받음. 마이 탭에 들어올 때마다 새로 받아서(캐시 없음),
     * 방금 지도에서 인증한 곳이나 개인정보 관리에서 바꾼 관심사가 바로 반영됨.
     *   ① 휴대폰에 저장해 둔 지난번 관심사와 코스로 목록을 먼저 그리고(로그아웃하면 비어서 궁궐 순례만), 만들어 둔 코스의 진행률을 받기 시작함.
     *      궁궐 순례의 진행률은 내 칭호(궁궐 지킴이)도 써서 관심사와 상관없이 늘 받음
     *   ② GET /users/me/onboarding으로 관심사를 받아 목록을 맞춤. 못 받았으면 궁궐 순례만 (관심사가 없을 때와 같음)
     *   ③ 아직 없는 관심사 코스는 새로 잰 내 위치를 알면 만듦 (makeMissingCourses). 모르면 위치가 올 때까지 기다림 (locationUpdated)
     * 진행률을 받는 동안에는 전에 받은 값을 그대로 보여 주고(깜빡임 방지), 실패하면 비우고 카드에 "불러오지 못했어요"
     */
    private fun loadCourses() {
        courseJob?.cancel()
        makeJob?.cancel()
        interestsLoaded = false
        val known = courseEntries(InterestCourseStore.saved.value)
        // 코스를 만들 내 위치도 비움: 이번에 들어온 뒤 새로 잰 위치만 씀 (지난번에 들어왔을 때의 위치로 코스를 만들지 않음).
        // 못 만들었던 코스는 지난번 안내를 다시 보임 (같은 자리에서는 추천을 다시 받지 않음: makeMissingCourses)
        _ui.update { it.copy(courseAt = null).coursesReloading(known).withMakeAttempts(InterestCourseStore.attempts) }
        courseJob = viewModelScope.launch {
            known.forEach { entry -> entry.course?.let { launch { loadProgress(it) } } }
            val interests = loadInterests().getOrNull()
            if (interests == null) {
                _ui.update { it.withCourseEntries(courseEntries(emptyList())) }
                return@launch
            }
            InterestCourseStore.setInterests(interests) // 지도의 의뢰서 띠가 같은 순서로 코스를 고르게 기억해 둠
            interestsLoaded = true
            val entries = courseEntries(InterestCourseStore.saved.value)
            _ui.update { it.withCourseEntries(entries).withMakeAttempts(InterestCourseStore.attempts) }
            // 지난번 목록에 없던 코스(그 사이 관심사를 바꿔 다시 들어온 카테고리)의 진행률
            entries.mapNotNull { it.course }.filter { course -> known.none { it.course == course } }.forEach { launch { loadProgress(it) } }
            makeMissingCourses()
        }
    }

    /** 코스 하나의 진행률을 받음 (ui/course/CourseLoader.kt: 코스 장소를 덮는 원으로 GET /places 한 번) */
    private suspend fun loadProgress(course: QuestCourse) {
        _ui.update { s -> s.withCourseState(course.code) { it.copy(loading = true, failed = false) } }
        val result = loadCourseProgress(course)
        _ui.update { it.courseProgressLoaded(course, result) }
    }

    /**
     * 아직 없는 관심사 코스를 만듦: 내 위치에서 추천을 한 번 받아(GET /places/recommendations?size=5) 카테고리마다 코스를 만들고 휴대폰에 저장함.
     * 관심사를 받고 새로 잰 내 위치(courseAt)도 알 때만 함. 위치를 모르면 아무것도 안 하고 기다림
     * (새 위치가 오면 locationUpdated가 다시 부름. 권한을 새로 묻지 않음).
     * 못 만들었던 카테고리(주변에 장소가 적음, 요청 실패)는 그 자리에서 500m 넘게 움직였을 때만 다시 받음 (ui/course/의 coursesToMake):
     * 마이 탭에 들어올 때마다, 위치가 올 때마다(30초) 같은 추천을 다시 받지 않게. 요청이 실패한 코스는 카드의 [다시 시도]로 다시 받음 (retryCourse)
     */
    private fun makeMissingCourses() {
        if (!interestsLoaded || makeJob?.isActive == true) return
        val at = _ui.value.courseAt ?: return
        val missing = coursesToMake(_ui.value.courseEntries, InterestCourseStore.attempts, at)
        if (missing.isEmpty()) return
        makeCourses(missing, at, renew = false)
    }

    /**
     * (at)에서 추천을 한 번 받아 targets의 코스를 만듦. 만든 코스는 휴대폰에 저장해 고정함 (InterestCourseStore: 지도의 의뢰서 띠도 이 값을 봄).
     *   renew = 새 코스 받기: 안 가 본 곳으로만 만들고, 모자라면 하던 코스를 그대로 둠
     * 처음 만들기에서 못 만든 카테고리는 그 자리를 앱이 켜져 있는 동안 기억해 둠 (같은 자리에서 다시 받지 않게), 만들었으면 기억을 지움
     */
    private fun makeCourses(targets: List<CourseEntry>, at: CourseSpot, renew: Boolean) {
        _ui.update { s -> targets.fold(s) { st, target -> st.withCourseState(target.code) { it.copy(making = true, notice = null) } } }
        makeJob = viewModelScope.launch {
            val sections = loadInterestSections(at.lat, at.lng).getOrNull()
            targets.forEach { target ->
                val draft = sections?.let { draftInterestCourse(target.category, it, freshOnly = renew) }
                if (draft is CourseDraft.Made) InterestCourseStore.put(draft.saved)
                if (!renew || draft is CourseDraft.Made) InterestCourseStore.noteAttempt(target.category, makeAttemptOf(draft, at))
                _ui.update { it.courseMade(target, draft, renew, courseEntries(InterestCourseStore.saved.value)) }
            }
        }
    }

    /** 코스 칩을 누름 → 그 코스를 보임 */
    fun selectCourse(code: String) = _ui.update { it.copy(coursePicked = code) }

    /**
     * [새 코스 받기]: 완주했거나 지금 있는 곳에서 먼 관심사 코스를 새 코스로 바꿈 (주변 추천을 다시 받아 안 가 본 곳으로 만들고 저장을 바꿈).
     * 내 위치를 모르면 받지 않고 안내만 함. 다른 코스를 만드는 중이면 아무것도 안 함 (버튼도 꺼져 있음)
     */
    fun renewCourse(code: String) {
        val entry = _ui.value.courseEntries.firstOrNull { it.code == code && it.generated && it.course != null } ?: return
        makeNow(entry, renew = true)
    }

    /**
     * [다시 시도]: 추천 요청이 실패해 못 만든 관심사 코스를 지금 자리에서 다시 만들어 봄.
     * 실패한 자리에서는 자동으로 다시 받지 않아서(makeMissingCourses) 버튼으로 받음. 내 위치를 모르면 받지 않고 안내만 함
     */
    fun retryCourse(code: String) {
        val entry = _ui.value.courseEntries.firstOrNull { it.code == code && it.generated && it.course == null } ?: return
        makeNow(entry, renew = false)
    }

    /** 버튼을 눌러 코스 자리 entry의 코스를 지금 만듦 (새 코스 받기, 다시 시도). 새로 잰 내 위치(courseAt)에서만 받음 */
    private fun makeNow(entry: CourseEntry, renew: Boolean) {
        if (makeJob?.isActive == true) return
        val at = _ui.value.courseAt
        if (at == null) {
            _ui.update { s -> s.withCourseState(entry.code) { it.copy(notice = CourseNotice.NO_LOCATION) } }
            return
        }
        makeCourses(listOf(entry), at, renew)
    }

    // ---------------- 5) 주변 도감 카드 ----------------

    /** 도감을 마지막으로 받은 기준 위치. 여기서 500m 넘게 멀어지면 다시 받음. 마이 탭에 들어올 때 비움 (refresh) */
    private var collectionAt: GeoPoint? = null

    /** 마지막으로 받은 주변 장소. 카테고리 이름을 늦게 받았을 때 도감을 다시 만드는 데 씀 (refresh). 못 받았으면 null */
    private var collectionPlaces: List<Place>? = null

    /** 지금 진행 중인 도감 불러오기. 새로 받기 시작하면 이전 것을 취소함 */
    private var collectionJob: Job? = null

    /**
     * 마이페이지가 받는 내 위치가 바뀔 때마다 부름 (처음에는 기기가 기억하는 마지막 위치, 그 뒤로는 화면이 보이는 동안 30초마다).
     *   fresh = 화면이 보이는 동안 새로 잰 위치인지. 기기가 기억하던 마지막 위치면 false (몇 시간 전 다른 동네일 수 있음)
     * 도감은 처음 알게 됐을 때와 도감을 받은 곳에서 500m 넘게 떨어졌을 때만 받음 (홈 추천과 같은 규칙: ui/home/의 needsRecommendRefresh).
     * 주기적으로 오는 위치로 매번 서버를 부르지 않으려는 것. 기억하던 위치(fresh = false)로도 받음: 바로 보여 주고, 멀리 왔으면 새 위치로 다시 받음.
     * 받는 동안에는 전에 받은 도감을 그대로 보여 주고, 실패하면 비우고 카드에 "불러오지 못했어요" (다음에 마이 탭에 들어오면 다시 받음)
     */
    fun locationUpdated(lat: Double, lng: Double, fresh: Boolean) {
        val now = GeoPoint(lat, lng)
        // 연작 퀘스트 카드의 관심사 코스는 새로 잰 위치만 씀: 한 번 만든 코스는 고정돼서, 옛 위치로 만들면 지금 있는 곳이 아닌 동네의 코스가 남음.
        // 위치를 기다리던 관심사 코스가 있으면 지금 만들고, 이 자리가 하던 코스에서 멀면 카드가 [이 근처로 새 코스 받기]를 엶
        if (fresh) {
            _ui.update { it.copy(courseAt = CourseSpot(lat, lng)) }
            makeMissingCourses()
        }
        if (!needsRecommendRefresh(collectionAt, now)) return
        collectionAt = now
        collectionJob?.cancel()
        _ui.update { it.copy(collectionLoading = true, collectionFailed = false) }
        collectionJob = viewModelScope.launch {
            val result = apiCall { Network.api.places(lat, lng, COLLECTION_RADIUS_M, size = COLLECTION_SIZE) }
            collectionPlaces = result.getOrNull()?.places
            _ui.update { s ->
                s.copy(
                    collectionLoading = false,
                    collectionFailed = result.isFailure,
                    collection = result.getOrNull()?.let { collectionStats(it.places, s.categoryNames) },
                )
            }
        }
    }

    /**
     * 화면이 가려져 위치를 더 받지 않게 됐을 때 부름. 코스를 만들 내 위치를 비워서, 돌아온 뒤 새로 잰 위치가 올 때까지 코스를 만들거나 새로 받지 않음.
     * 도감의 기준 위치는 그대로 둠 (돌아와서 500m 넘게 떨어진 위치가 오면 다시 받음)
     */
    fun locationPaused() = _ui.update { it.copy(courseAt = null) }

    // ---------------- 2), 3), 4) 기간 탭과 기간 통계 ----------------

    /** 지금 진행 중인 기간 통계 불러오기. 탭이나 < > 를 빠르게 누르면 이전 요청을 취소해서 늦게 온 응답이 새 기간을 덮어쓰지 않게 함 */
    private var periodJob: Job? = null

    /**
     * period 기간(anchor가 들어 있는 주/달/해)의 통계를 받음.
     * GET /users/me/stats?period=WEEK|MONTH|YEAR&date=anchor
     * api-docs: 기준은 "포인트 적립 시각". 사진 보너스도 받은 날의 점수에 들어감. previous = 바로 앞 기간의 횟수와 점수
     */
    fun loadPeriod(period: StatsPeriod, anchor: LocalDate) {
        val date = minOf(anchor, LocalDate.now()) // 미래 날짜는 서버가 COMMON400 → 오늘로 맞춤
        periodJob?.cancel()
        _ui.update { s ->
            // 같은 탭, 같은 기간을 새로고침할 때는 내용을 그대로 둠(깜빡임 방지). 다른 기간이면 비움
            val same = s.period == period && periodStart(period, s.anchor) == periodStart(period, date)
            if (same) s.copy(anchor = date, periodLoading = true)
            else s.copy(period = period, anchor = date, periodStats = null, periodLoading = true)
        }
        periodJob = viewModelScope.launch {
            apiCall { Network.api.stats(period.name, date.toString()) } // date = "2026-12-01"
                .onSuccess { st -> _ui.update { it.copy(periodLoading = false, periodStats = st) } }
                .onFailure { e ->
                    // 화면 위쪽 떠 있는 알림으로 보여줌 (프로필 실패와 같은 자리)
                    _ui.update { it.copy(periodLoading = false, error = e.message) }
                }
        }
    }

    /** 탭을 고름. 보고 있던 날짜는 유지 (예: 11월을 보다가 주간을 누르면 그 날짜가 들어 있는 주) */
    fun selectPeriod(period: StatsPeriod) {
        if (period != _ui.value.period) loadPeriod(period, _ui.value.anchor)
    }

    /** < : 지난주 / 지난달 / 작년 */
    fun prevPeriod() {
        val s = _ui.value
        loadPeriod(s.period, shiftPeriod(s.period, s.anchor, -1))
    }

    /** > : 다음 주 / 다음 달 / 다음 해. 이번 기간이면 안 감 */
    fun nextPeriod() {
        val s = _ui.value
        if (canGoNext(s.period, s.anchor)) loadPeriod(s.period, shiftPeriod(s.period, s.anchor, 1))
    }

    /** 연간 히트맵에서 달을 누름 → 월간 탭으로 바꾸고 그 달을 보여줌 */
    fun openMonth(month: YearMonth) = loadPeriod(StatsPeriod.MONTH, month.atDay(1))

    /** "오늘" 버튼: 지금 탭 그대로 오늘이 들어 있는 주/달로 돌아감 */
    fun goToday() = loadPeriod(_ui.value.period, LocalDate.now())

    // ---------------- 3-1) 하루 바텀시트 ----------------

    /** 지금 진행 중인 하루 기록 불러오기. 다른 날을 빨리 누르면 이전 요청 취소 */
    private var dayJob: Job? = null

    /**
     * 도장을 누른 날의 방문 기록을 받음.
     * GET /users/me/completions?from=그날&to=그날 (api-docs: 한국 시간 기준, to는 그날 끝까지 포함)
     * 줄마다 placeName(장소), photoUrl(사진, 없으면 null), completedAt(시간), earnedPoint(사진 보너스 포함 합계)가 옴.
     * earnedPoint에 보너스가 이미 합쳐져 와서 포인트 내역 화면처럼 completionId로 묶을 필요가 없음
     */
    fun openDay(day: LocalDate) {
        dayJob?.cancel()
        _ui.update { it.copy(selectedDay = day, dayActivities = emptyList(), dayLoading = true, dayError = null) }
        dayJob = viewModelScope.launch {
            val d = day.toString() // "2026-11-05"
            apiCall { Network.api.myCompletions(from = d, to = d, size = DAY_ACTIVITY_SIZE) }
                .onSuccess { page ->
                    // 서버는 최신순으로 줌 → 바텀시트에서는 하루 흐름대로 이른 시간부터 보여줌
                    _ui.update { it.copy(dayLoading = false, dayActivities = page.completions.sortedBy { c -> c.completedAt }) }
                }
                .onFailure { e ->
                    _ui.update { it.copy(dayLoading = false, dayError = e.message ?: "기록을 불러오지 못했어요") }
                }
        }
    }

    /** 바텀시트 닫기 (아래로 끌어내리거나 바깥을 누름) */
    fun closeDay() {
        dayJob?.cancel()
        _ui.update { it.copy(selectedDay = null) }
    }
}

/**
 * 누르면 다른 화면으로 가는 곳들. 실제 이동은 AppNavHost가 함
 *   onOpenPersonalInfo: 닉네임 옆 톱니바퀴 → 개인정보 관리 (닉네임·성별·나이대·관심 카테고리 수정, 로그아웃, 탈퇴)
 *   onOpenPointHistory: 닉네임 아래 포인트 줄("1,300점 >") → 포인트 내역 (PointHistoryScreen)
 *   onOpenActivityLog : 하루 바텀시트 제목 줄의 "전체 보기 >" → 활동 일지
 *   onOpenUserQuests  : 프로필 머리 아래 "내 같이 퀘스트" 줄 → 내 같이 퀘스트 (ui/userquest/)
 *   onPlaceClick      : 연작 퀘스트 카드의 도장 칸 → 지도 탭에서 그 장소의 의뢰서
 *   onPlaceGuide      : 연작 퀘스트 카드의 [다음 목적지 길잡이] → 지도 탭에서 그 장소의 길잡이 (먼저 진행 중인 퀘스트로 수락해 둠)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyPageScreen(
    onOpenPersonalInfo: () -> Unit,
    onOpenPointHistory: () -> Unit,
    onOpenActivityLog: () -> Unit,
    onOpenUserQuests: () -> Unit = {},
    onPlaceClick: (placeId: Long) -> Unit = {},
    onPlaceGuide: (placeId: Long) -> Unit = {},
    vm: MyPageViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    // 이 화면이 그려질 때마다(탭 이동, 하위 화면에서 돌아옴) 새로 불러옴
    LaunchedEffect(Unit) { vm.refresh() }

    val context = LocalContext.current
    // 주변 도감 카드가 쓰는 내 위치 (홈과 같은 rememberMyLocation: 이미 허용된 위치만 쓰고, 여기서는 권한을 요청하지 않음).
    // 도감은 2km 범위만 알면 되고 도착 판정을 하지 않으므로, 홈·지도(고정밀, 5초)보다 배터리를 덜 쓰게 균형 정확도로 30초마다 받음.
    // 위치가 올 때마다 알려 주지만, 도감은 처음 알게 됐을 때와 500m 넘게 움직였을 때만 다시 받음 (vm.locationUpdated).
    // 연작 퀘스트 카드의 관심사 코스는 새로 잰 위치(fresh)만 써서, 기기가 기억하던 위치인지도 같이 알려 줌
    val myLocation = rememberMyLocation(priority = Priority.PRIORITY_BALANCED_POWER_ACCURACY, intervalMs = COLLECTION_LOCATION_INTERVAL_MS)
    LaunchedEffect(myLocation.location, myLocation.fresh) {
        myLocation.location?.let { vm.locationUpdated(it.latitude, it.longitude, fresh = myLocation.fresh) }
    }
    // 화면이 가려지면(다른 앱으로 감, 화면이 꺼짐, 다른 화면으로 넘어감) 위치를 더 받지 않으므로 코스를 만들 내 위치를 비움:
    // 한참 뒤 다른 곳에서 돌아왔을 때 가려지기 전의 위치로 코스를 만들지 않고, 돌아와서 새로 잰 위치를 기다림
    LifecycleResumeEffect(Unit) { onPauseOrDispose { vm.locationPaused() } }
    // 위치를 몰라 도감을 못 받을 때의 안내 (권한 없음 / GPS 꺼짐 / 시간 초과 / 찾는 중).
    // 권한은 여기서도 바로 확인함: myLocation.coarse는 화면이 다 넘어온 뒤(resume)에야 채워져서, 그 전 잠깐 "위치를 허용하면"이 잘못 보임
    val collectionNotice = collectionLocationNotice(
        locationKnown = myLocation.location != null,
        coarse = myLocation.coarse || context.granted(Manifest.permission.ACCESS_COARSE_LOCATION),
        gpsOn = myLocation.gpsOn,
        timedOut = myLocation.timedOut,
    )

    // 내 칭호: 활동 일지 전체와 궁궐 순례 진행률로 셈 (ui/title/의 earnedTitles). 둘 중 하나가 새로 올 때만 다시 셈.
    // 관심사 코스의 진행률은 넘기지 않음: 완주 칭호(궁궐 지킴이)는 궁궐 순례만 줌
    // 아직 못 받은 쪽의 칭호는 "모름"으로 들어 있어서 배지 네 칸은 처음부터 그려짐
    // 실패 표시도 같이 넘겨서, 모르는 칭호가 "확인 중"(받는 중)인지 "모름"(요청 실패)인지 가름
    val palace = ui.palaceCourse
    val titles = remember(ui.titleLog, palace.progress, ui.titleFailed, palace.failed) {
        earnedTitles(ui.titleLog, palace.progress, logFailed = ui.titleFailed, courseFailed = palace.failed)
    }

    // 프로필 사진 고르기: 안드로이드 사진 선택기 (이미지만). 사진 선택기는 권한을 묻지 않음.
    // 고르지 않고 돌아오면 uri가 null이라 아무것도 안 함
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickProfilePhoto(context.contentResolver, uri)
    }

    // Box로 겹쳐 그림: 아래층 = 카드들(스크롤), 위층 = 에러 알림(화면 위쪽 가운데에 떠 있음).
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()) // 작은 폰에서도 카테고리 카드까지 내려갈 수 있게
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 프로필 머리: 사진 | 닉네임 + 톱니바퀴, 그 아래 줄에 포인트
            ProfileHeader(
                ui,
                onOpenPersonalInfo = onOpenPersonalInfo,
                onOpenPointHistory = onOpenPointHistory, // 포인트 줄을 누르면 포인트 내역으로
                onEditProfile = vm::openProfileSheet, // 프로필 동그라미 → 프로필 꾸미기 바텀시트
            )
            // 내 칭호 카드: 배지 네 칸과 "다음 칭호까지" 한 줄 (MyPageTitleCard.kt). 배지를 누르면 받는 조건
            TitleCard(titles, loaded = ui.titleLog != null, failed = ui.titleFailed)
            // 내 같이 퀘스트 줄 (ui/userquest/UserQuestMyPageEntry.kt). 누르면 내가 만들었거나 참여한 같이 퀘스트로
            UserQuestMyPageEntry(onClick = onOpenUserQuests)
            // 연작 퀘스트 카드: 코스 칩 줄(내 관심사 코스 + 궁궐 순례)과 고른 코스의 도장 칸 (MyPageCourseCard.kt).
            // 칸을 누르면 그 장소의 의뢰서, 버튼은 다음 목적지 길잡이 (관심사 코스를 완주했거나 지금 있는 곳에서 멀면 새 코스 받기)
            val shownCourse = ui.courseShown
            CourseCard(
                entries = ui.courseEntries,
                shown = shownCourse,
                state = ui.courseState(shownCourse.code),
                busy = ui.courseMaking,
                locationKnown = ui.courseAt != null,
                far = ui.farFromCourse(shownCourse),
                onSelect = vm::selectCourse,
                onPlaceClick = onPlaceClick,
                // 수락이 먼저: 지도 탭은 진행 중인 퀘스트일 때만 길잡이로 엶 (아니면 상세 시트로 엶. ui/guide/의 resolvePlaceOpen)
                onGuideNext = { next ->
                    acceptCourseNext(next)
                    onPlaceGuide(next.placeId)
                },
                onRenew = vm::renewCourse,
                onRetry = vm::retryCourse,
            )
            // 기간 탭: 주간 | 월간 | 연간. 랭킹·포인트 내역 화면과 같은 알약 탭 (ui/theme/PillTabs.kt).
            // strong = false → 글자 길이만큼만 차지하고 고른 칸은 연보라
            PillTabs(
                labels = StatsPeriod.entries.map { it.label }, // "주간", "월간", "연간"
                selected = ui.period.ordinal,
                strong = false,
            ) { index -> vm.selectPeriod(StatsPeriod.entries[index]) }
            // 기간 카드: < 기간 > / 점수 + 비교 배지 / 한 줄 요약 / 도장(주간·월간) 또는 히트맵(연간)
            PeriodActivityCard(
                ui,
                onPrev = vm::prevPeriod,
                onNext = vm::nextPeriod,
                onToday = vm::goToday, // "오늘" 버튼
                onDayClick = vm::openDay, // 도장 → 그날 바텀시트
                onMonthClick = vm::openMonth, // 연간 히트맵의 달 → 그 달 월간
            )
            // 같은 기간의 카테고리 도넛
            CategoryCard(ui)
            // 주변 도감: 내 위치에서 2km 안의 장소 중 가 본 곳을 카테고리별로 (MyPageCollection.kt)
            CollectionCard(ui.collection, ui.collectionFailed, collectionNotice)
        }

        // 불러오기 실패 알림 (ui.theme의 FloatingErrorBanner, 알약 모양. 글자 크기는 지도 화면 알림과 같음).
        // 다시 시도 버튼은 없음: 마이 탭에 다시 들어오면 위의 LaunchedEffect가 새로 불러옴.
        // 스크롤 Column 밖에 있어서 카드를 내려도 알림은 항상 화면 위쪽에 보임
        ui.error?.let {
            FloatingErrorBanner(
                it,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 12.dp, end = 12.dp, top = 100.dp, bottom = 12.dp),
            )
        }
    }

    // 도장을 누른 날이 있으면 아래에서 바텀시트가 올라옴.
    // 지도 화면(MapScreen.kt)의 장소 시트와 같은 ModalBottomSheet 기본 모양(위쪽 손잡이, 흰 바탕, 둥근 윗모서리)
    // 시트를 코드로 내리려고(hide) 상태를 직접 들고 있음
    val sheetState = rememberModalBottomSheetState()
    // hide()는 내려가는 애니메이션이 끝날 때까지 기다리는 suspend 함수라 코루틴에서 부름
    val scope = rememberCoroutineScope()
    ui.selectedDay?.let { day ->
        ModalBottomSheet(onDismissRequest = vm::closeDay, sheetState = sheetState) {
            DayActivitySheet(
                day,
                ui,
                // "전체 보기 >": ① 시트를 아래로 내리는 애니메이션이 끝날 때까지 기다린 뒤
                //               ② 시트 상태를 지우고(closeDay, 돌아왔을 때 시트가 다시 떠 있지 않게) ③ 활동 일지로 넘어감
                // (예전에는 closeDay와 화면 이동을 한꺼번에 불러서, 화면이 먼저 넘어간 뒤에 시트가 내려갔음)
                onSeeAll = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        vm.closeDay()
                        onOpenActivityLog()
                    }
                },
            )
        }
    }

    // 프로필 동그라미를 누르면 "프로필 꾸미기" 바텀시트 (하루 바텀시트와 같은 ModalBottomSheet 기본 모양).
    // 초안(profileDraft)이 있는 동안만 뜸. 시트 상태는 열 때마다 새로 만듦(이 if 안에서 remember)
    if (ui.profileDraft != null) {
        // 저장 중에는 끌어내리기·바깥 누름·뒤로 가기로 닫히지 않게 함. 람다는 처음 한 번만 기억되므로 최신 값을 State로 읽음
        val saving by rememberUpdatedState(ui.profileSaving)
        val profileSheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true, // 반만 열린 상태 없이 [확인]까지 한 번에 보이게
            confirmValueChange = { it != SheetValue.Hidden || !saving },
        )
        ModalBottomSheet(onDismissRequest = vm::closeProfileSheet, sheetState = profileSheetState) {
            ProfileEditSheet(
                ui,
                onPickColor = vm::pickProfileColor,
                onPickPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemovePhoto = vm::removeProfilePhoto,
                // [취소]: 내려가는 애니메이션이 끝난 뒤 초안을 버림 (하루 바텀시트의 "전체 보기"와 같은 방식)
                onCancel = { scope.launch { profileSheetState.hide() }.invokeOnCompletion { vm.closeProfileSheet() } },
                onConfirm = vm::confirmProfile,
            )
        }
    }
}

// ---------------- 1) 프로필 ----------------

/** 프로필 사진 동그라미 크기 */
private val PROFILE_PHOTO_SIZE = 88.dp

/** 톱니바퀴 버튼 크기. 고정이라 닉네임 길이와 상관없이 항상 같은 자리(오른쪽 끝)에 있음 */
private val SETTINGS_BUTTON_SIZE = 40.dp

/**
 *   (사진)  [닉네임][⚙]
 *           [1,300점 >]      ← 닉네임 바로 아래 줄. 누르면 포인트 내역(PointHistoryScreen)
 *
 * - 사진 | 오른쪽 덩어리(Column) 를 한 Row에 넣고 CenterVertically
 *   → 오른쪽 덩어리(닉네임 줄 + 포인트 줄) 전체의 세로 가운데가 사진의 가운데 선에 맞음
 * - ★ 오른쪽 덩어리는 offset 없이 사진과 세로 가운데를 맞춤
 * - 닉네임 줄: 톱니바퀴는 닉네임 바로 옆에 붙음 (닉네임 칸은 weight(1f, fill = false))
 *   닉네임이 아주 길면 닉네임만 ...으로 줄고 톱니바퀴는 항상 보임
 * - 포인트 줄: 현재 포인트를 보여주고 누르면 포인트 내역으로 감 (PointLine)
 */
@Composable
private fun ProfileHeader(
    ui: MyPageUiState,
    onOpenPersonalInfo: () -> Unit,
    onOpenPointHistory: () -> Unit, // 닉네임 아래 포인트 줄을 누르면 부름 → 포인트 내역
    onEditProfile: () -> Unit, // 프로필 동그라미를 누르면 부름 → 프로필 꾸미기 바텀시트
) {
    // 닉네임 글자: titleLarge(22sp)보다 조금 크게 headlineSmall(24sp), SemiBold.
    // centeredText(MyPageCommon.kt): 글자 위아래 여백을 잘라서 글자 모양이 톱니바퀴의 가운데 선에 오게 함
    val nicknameStyle = centeredText(style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically, // 사진과 오른쪽 덩어리(닉네임 줄 + 포인트 줄)의 가운데 선을 맞춤
    ) {
        // 프로필 동그라미 (ProfileEditSheet.kt의 EditableProfileAvatar):
        // 사진이 있으면 동그란 사진, 없으면 고른 바탕색(안 골랐으면 연하늘) 동그라미 안의 발바닥(ui/theme/Paw.kt의 PawAvatar).
        // 오른쪽 아래 작은 보라 카메라 표시. 누르면 "프로필 꾸미기" 바텀시트
        EditableProfileAvatar(ui.profileColor, ui.profileImageUrl, PROFILE_PHOTO_SIZE, onClick = onEditProfile)
        Spacer(Modifier.width(16.dp))

        // ★ 오른쪽 덩어리: 위 = 닉네임 + 톱니바퀴, 아래 = 현재 포인트
        // - weight(1f): 사진 옆에 남는 폭을 이 덩어리가 전부 받음
        //   → 안쪽의 weight(1f, fill = false) 규칙(긴 닉네임은 ...으로 줄고 톱니바퀴는 항상 보임)이 그대로 작동
        // - 세로 위치: 바깥 Row의 CenterVertically 덕분에 두 줄 덩어리의 가운데 = 사진 동그라미의 가운데.
        //   조금 위/아래로 옮기고 싶으면 .offset(y = 4.dp) 같은 걸 weight 뒤에 붙이면 됨 (양수 = 아래, 음수 = 위)
        //   (offset import도 다시 추가해야 함: androidx.compose.foundation.layout.offset)
        Column(
            modifier = Modifier.weight(1f),
        ) {
            // ---- 윗줄: 닉네임 + 톱니바퀴  ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically, // 닉네임과 톱니바퀴끼리 같은 가운데 선
            ) {
                val noNickname = ui.nickname.isEmpty()
                OneLineText(
                    when {
                        !noNickname -> ui.nickname
                        ui.loading -> "" // 불러오는 중에는 비워 둠 ("닉네임 없음"이 잠깐 깜빡이지 않게)
                        else -> "닉네임 없음"
                    },
                    style = nicknameStyle,
                    color = if (noNickname) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    // fill = false: 닉네임 글자 길이만큼만 차지해서 톱니바퀴가 닉네임 바로 옆에 붙음.
                    // 그래도 weight가 있어서 닉네임이 아주 길면 남는 폭 안에서 ...으로 줄고, 톱니바퀴는 화면 밖으로 안 밀려남
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(4.dp)) // 닉네임과 톱니바퀴 사이 간격 (IconButton 자체 여백이 있어서 조금만)

                IconButton(onClick = onOpenPersonalInfo, modifier = Modifier.size(SETTINGS_BUTTON_SIZE)) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = "개인정보 관리",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // ---- 아랫줄: 현재 포인트 ----
            PointLine(ui.totalPoint, onClick = onOpenPointHistory)
        }
    }
}

/**
 *   [1,300점][>]
 *
 * 닉네임 바로 아래에 붙는 "현재 포인트" 줄 (GET /users/me/points 의 totalPoint).
 * - 아직 못 받았으면(null) "-" 로 보여줌
 * - 누르면 포인트 내역 화면(PointHistoryScreen)으로 감. ">" 화살표(Chevron, MyPageCommon.kt)로 눌리는 곳인 걸 알려줌
 * - 줄 전체 폭이 아니라 "1,300점 >" 글자 부분만 눌림 → 옆 빈 곳을 눌러서 잘못 넘어가는 일이 없음
 * - clip(둥근 모서리) → clickable 순서: 누를 때 생기는 물결(ripple)이 둥근 모양 안에서만 보임
 * - padding을 clickable 뒤에 줘서, 글자 주변 여백까지 눌리는 영역에 들어가게 함 (손가락으로 누르기 쉽게)
 */
@Composable
private fun PointLine(totalPoint: Long?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, // 포인트 글자와 화살표의 가운데 선을 맞춤
    ) {
        OneLineText(
            totalPoint?.let { formatPoint(it) } ?: "-", // 1300 → "1,300점" (MyPageCommon.kt)
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), // SemiBold. 보라색으로 강조
            color = MaterialTheme.colorScheme.primary, // 앱 대표색으로 눈에 띄게
        )
        Spacer(Modifier.width(2.dp)) // 글자와 화살표 사이 간격
        Chevron(tint = MaterialTheme.colorScheme.onSurfaceVariant) // 흐린 ">" (카드 제목 줄의 화살표와 같은 색)
    }
}