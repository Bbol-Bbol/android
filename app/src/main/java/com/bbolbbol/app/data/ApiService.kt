package com.bbolbbol.app.data

import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.PATCH
import retrofit2.http.DELETE

/** 서버의 모든 응답이 이 모양으로 옴: { success, code, message, data } */
@Serializable
data class ApiResponse<T>(
    val success: Boolean,
    val code: String,
    val message: String,
    val data: T? = null,
)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class LoginResponse(
    val userId: Long,
    val accessToken: String,
    val refreshToken: String,
    val isNewUser: Boolean,
)

@Serializable
data class ReissueRequest(val refreshToken: String)

@Serializable
data class TokenResponse(val accessToken: String, val refreshToken: String)

@Serializable
data class PlaceListResponse(val places: List<Place>)

/**
 * 주변 장소 하나(지도 마커, 퀘스트 뽑기 후보). 서버는 필드를 더 주지만 지금 쓰는 것만 적음. 필요하면 스웨거 보고 추가.
 * category 뒤의 필드는 퀘스트 뽑기(ui/draw/)가 씀. 지도처럼 위치 인자로 만드는 곳이 그대로 돌게 기본값을 두고 맨 뒤에 둠
 */
@Serializable
data class Place(
    val placeId: Long,
    val name: String,
    val lat: Double,
    val lng: Double,
    val isHot: Boolean, // 뽈뽈 추천 장소
    val isCompleted: Boolean, // 오늘 이미 인증함
    val category: String = "", // 카테고리 코드(GET place-categories의 code). 지도의 카테고리 버튼과 마커 색에 씀
    val distance: Long? = null, // 요청한 위치(lat, lng)에서의 거리(m). 앱이 직접 만든 Place는 null
    val radius: Int = 0, // 인증 반경(m). 뽑기 결과를 수락할 때 진행 중인 퀘스트에 저장함
    val expectedPoint: Int = 0, // 지금 인증하면 받을 점수 (재방문이면 절반)
    val visitedBefore: Boolean = false, // 내가 한 번이라도 인증한 적이 있는지. 뽑기에서 안 가 본 곳을 더 자주 뽑을 때 씀
    // 기간 한정 행사 장소의 기간("2026-12-25" 형식). 일반 장소와 옛 서버는 null (키가 없어도 null)
    val availableFrom: String? = null, // 이 날부터 열림
    val availableUntil: String? = null, // 이 날까지 열림 (이 날 포함)
)

/**
 * 추천 장소 응답. 서버가 정한 순서의 구역(연령대+성별 인기 → 관심 카테고리마다 → 연령대 인기 → 성별 인기 → 뽈뽈 추천)으로 나뉘어 옴.
 * 장소가 없는 구역은 빠지고, 한 장소가 여러 구역에 나올 수 있음
 */
@Serializable
data class RecommendedPlaceListResponse(val sections: List<RecommendationSection> = emptyList())

/** 추천 구역 하나. title은 화면에 그대로 쓰는 머리글(예: "20대 남성 인기"), category는 관심 카테고리 구역에만 있음 */
@Serializable
data class RecommendationSection(
    val type: String = "", // AGE_GENDER, INTEREST, AGE, GENDER, CURATED. 서버가 종류를 늘려도 깨지지 않게 문자열로 받음
    val title: String,
    val category: String? = null,
    val places: List<RecommendedPlace> = emptyList(),
)

/**
 * 추천 근거 배지. label은 화면에 그대로 쓰는 글자(예: "20대 남성 인기", "카페", "뽈뽈 추천").
 * type: AGE_GENDER_POPULAR, AGE_POPULAR, GENDER_POPULAR, INTEREST, CURATED. 꼬리표 색을 고를 때 씀
 */
@Serializable
data class Badge(val type: String = "", val label: String)

/** 추천 장소 하나. 서버는 주변 장소와 같은 필드를 더 주지만 지금 쓰는 것만 적음 */
@Serializable
data class RecommendedPlace(
    val placeId: Long,
    val name: String,
    val lat: Double,
    val lng: Double,
    val expectedPoint: Int, // 지금 인증하면 받을 점수 (재방문이면 절반)
    val isCompleted: Boolean, // 오늘 이미 인증함
    val isHot: Boolean, // 뽈뽈 추천 장소. 목록에 "뽈뽈 추천" 꼬리표를 붙임
    val category: String = "", // 카테고리 코드. 목록에 카테고리 이름 꼬리표를 붙임
    val badges: List<Badge> = emptyList(), // 이 장소가 해당하는 추천 근거 전부. 옛 서버는 안 줘서 빈 목록
    // 아래는 퀘스트 뽑기(ui/draw/)가 씀. 기존 호출이 그대로 돌게 기본값을 두고 맨 뒤에 둠
    val distance: Long? = null, // 요청한 위치(lat, lng)에서의 거리(m). 2km 안에서 못 채운 구역은 3km 안의 장소도 옴
    val radius: Int = 0, // 인증 반경(m)
    val visitedBefore: Boolean = false, // 내가 한 번이라도 인증한 적이 있는지
    // 기간 한정 행사 장소의 기간("2026-12-25" 형식). 일반 장소와 옛 서버는 null (키가 없어도 null)
    val availableFrom: String? = null, // 이 날부터 열림
    val availableUntil: String? = null, // 이 날까지 열림 (이 날 포함)
)

/** 장소 상세(마커를 눌렀을 때 뜨는 바텀시트). 서버는 필드를 더 주지만 지금 쓰는 것만 적음 */
@Serializable
data class PlaceDetail(
    val placeId: Long,
    val name: String,
    val category: String = "", // 카테고리 코드
    val categoryName: String,
    val address: String, // 지번 주소
    val roadAddress: String? = null, // 도로명 주소
    val lat: Double,
    val lng: Double,
    val phone: String? = null,
    val radius: Int, // 인증 반경(m). 이 안에 있어야 도착 인증을 할 수 있음
    val kakaoPlaceUrl: String,
    val rewardPoint: Int, // 장소 점수 (첫 방문에 받는 전액)
    val expectedPoint: Int, // 지금 인증하면 받을 점수 (재방문이면 절반)
    val photoBonusAvailable: Boolean, // 인증 후 사진을 올리면 보너스를 받을 수 있는지
    val isHot: Boolean,
    val completedCount: Long, // 모든 사용자가 이 장소를 인증한 횟수
    val visitedBefore: Boolean, // 내가 한 번이라도 인증한 적이 있는지
    val isCompleted: Boolean, // 오늘 이미 인증함
    val badges: List<Badge> = emptyList(), // 추천 근거 배지. 근거가 없거나 옛 서버면 빈 목록
    // 아래 셋은 기간 한정 행사 장소에만 옴. 일반 장소와 옛 서버는 null (키가 없어도 null). 퀘스트 의뢰서(ui/map/QuestEvent.kt)가 씀
    val availableFrom: String? = null, // 행사 시작일 "2026-12-12"
    val availableUntil: String? = null, // 행사 종료일 "2026-12-25" (이 날 포함)
    val imageUrl: String? = null, // 행사 이미지 주소(외부 사이트 culture.seoul.go.kr). 우리 서버 파일이 아니라서 토큰 없이 받음
)

/** 도착 인증 요청. [도착 완료]를 누른 시점의 내 위치를 보냄 */
@Serializable
data class CompletionRequest(
    val lat: Double,
    val lng: Double,
    val accuracy: Double, // GPS 정확도(m). 100m를 넘으면 서버가 거절함
    val isMockLocation: Boolean, // 가짜 GPS면 서버가 거절함
)

/**
 * 도착 인증 결과. 서버는 필드를 더 주지만 지금 쓰는 것만 적음.
 * mission으로 시작하는 두 필드는 장소 임무(ui/mission/)가 씀. 임무를 모르는 옛 서버는 안 줘서 null이고, 그러면 의뢰서의 임무 점수와 도장을 숨김
 */
@Serializable
data class CompletionResponse(
    val completionId: Long, // 사진 업로드에 사용
    val placeId: Long,
    val isFirstVisit: Boolean,
    val earnedPoint: Int, // 이번에 받은 점수 (재방문이면 절반)
    val totalPoint: Long, // 받은 뒤 내 누적 점수
    val photoBonusPoint: Int, // 1시간 안에 사진을 올리면 더 받을 점수. 재방문이면 0
    val missionBonusPoint: Int? = null, // 임무를 통과한 사진을 missionDeadline까지 올리면 더 받을 점수. 첫 방문·재방문 모두 같음
    val missionDeadline: String? = null, // 임무 보너스 마감 = 인증 + 1시간. ISO-8601, 한국 시간 (예: 2026-12-09T15:05:00)
    // 서버가 적은 인증 시각. ISO-8601, 한국 시간 (활동 일지의 completedAt과 같은 값). 새 칭호(새벽 산책자) 확인에 씀 (ui/title/).
    // 안 주는 서버면 null. 위치 인자로 만드는 곳이 그대로 돌게 맨 뒤에 둠
    val completedAt: String? = null,
)

/** 인증 사진 업로드 결과 */
@Serializable
data class PhotoUploadResponse(
    val completionId: Long,
    val bonusPoint: Int, // 이번에 받은 사진 보너스. 재방문이면 0
    val totalPoint: Long, // 받은 뒤 내 누적 점수 (사진 보너스와 임무 보너스를 더한 뒤)
    val missionBonusPoint: Int? = null, // 이번에 받은 임무 보너스. 임무를 모르는 옛 서버는 안 줘서 null
)

/**
 * 활동 일지(내 도착 인증 기록) 한 페이지. GET users/me/completions 의 data.
 *   - 지도 화면(MapScreen.kt): myCompletions(from, to)로 오늘 기록만 받아서 사진 업로드 가능 여부를 봄
 *   - 마이페이지(ActivityLogScreen.kt, MyPageScreen.kt): completionLog(cursor, size)로 최신순 20개씩 이어 받음
 *   - 내 칭호(ui/title/TitleLoader.kt): completionLog(cursor, size = 50)로 전체를 끝까지 이어 받아 칭호를 셈 (마이페이지 카드, 도착 인증 축하 창)
 * nextCursor / hasNext 는 커서 페이징용. 지도 화면처럼 기간으로만 받을 때는 안 써서 기본값을 둠
 */
@Serializable
data class CompletionLogPage(
    val completions: List<CompletionLogItem>,
    val nextCursor: Long? = null, // 다음 페이지를 받을 때 cursor로 그대로 보냄. 마지막 페이지면 null
    val hasNext: Boolean = false, // 다음 페이지가 더 있는지. false면 끝까지 받은 것
)

/**
 * 활동 일지 한 줄 = 도착 인증 한 번(방문 하나).
 * 지도 화면은 completionId, placeId, photoUrl만 쓰고 나머지는 마이페이지 화면에서 씀.
 * 기존 지도 화면 호출이 깨지지 않게 새로 추가한 필드에는 기본값을 둠
 */
@Serializable
data class CompletionLogItem(
    val completionId: Long, // 도착 인증 ID (사진 업로드, LazyColumn key에 씀)
    val placeId: Long,
    val placeName: String = "", // 장소 이름 (활동 일지 카드 제목, 마이페이지 최근 퀘스트)
    val category: String = "", // 장소 카테고리 코드. 화면에서는 GET place-categories로 받은 이름으로 바꿔 보여줌
    val address: String = "", // 장소 주소. 비어 있으면 화면에서 줄을 안 그림
    val earnedPoint: Int = 0, // 이 방문으로 받은 점수 합계 = 기본 점수 + 사진 보너스 + 임무 보너스
    val photoUrl: String? = null, // 사진을 아직 안 올렸으면 null
    val completedAt: String = "", // 인증 시각. ISO-8601 (예: 2026-11-29T18:05:00). formatDateTime()으로 화면용 변환
    // 19단계 장소 임무 (서버 19부터). 임무를 모르는 옛 서버는 칸이 없어서 null
    val missionCode: String? = null, // 사진과 함께 보낸 임무 코드. 임무 없이 올렸거나 사진이 없으면 null
    val missionPassed: Boolean? = null, // 휴대폰 판정 결과. missionCode가 null이면 null
    val missionBonusPoint: Int? = null, // 이 방문에서 받은 임무 보너스(0 또는 30). earnedPoint에 이미 들어 있음
)

/**
 * 유저 포인트 랭킹. me = 내 순위(상위권 밖이어도 옴). 기간 동안 받은 포인트가 없으면 null.
 * startDate, endDate = 집계 기간 (예: 2026-11-30). 일간이면 둘이 같음
 */
@Serializable
data class UserRankingResponse(
    val rankings: List<UserRank>,
    val me: UserRank? = null,
    val startDate: String = "",
    val endDate: String = "",
)

@Serializable
data class UserRank(
    val rank: Int, // 점수가 같으면 같은 순위이고 다음 순위는 건너뜀 (1, 2, 2, 4)
    val nickname: String,
    val point: Long, // 기간 동안 받은 포인트
    val completionCount: Long, // 기간 동안의 도착 인증 횟수
    val isMe: Boolean = false, // 목록에서 내 줄이면 true. me에는 이 필드가 오지 않음
)

/** 연속 참여 랭킹. me = 내 순위. 지금 이어지고 있는 연속 참여가 없으면 null */
@Serializable
data class StreakRankingResponse(val rankings: List<StreakRank>, val me: StreakRank? = null)

@Serializable
data class StreakRank(
    val rank: Int, // 일수가 같으면 같은 순위
    val nickname: String,
    val streakDays: Int, // 지금 이어지고 있는 연속 참여 일수. 하루에 한 번이라도 인증하면 참여한 날
    val isMe: Boolean = false, // 목록에서 내 줄이면 true. me에는 이 필드가 오지 않음
    val longestStreakDays: Int = 0, // 내 최장 기록. me에만 옴
)

@Serializable
data class PlaceRankingResponse(val rankings: List<PlaceRank>)

/** 인기 장소 랭킹의 한 줄 */
@Serializable
data class PlaceRank(
    val rank: Int,
    val placeId: Long,
    val placeName: String,
    val address: String,
    val completionCount: Long, // 기간 동안 이 장소가 인증된 횟수
)

/** 이메일 인증 코드 발송 요청. 가입과 비밀번호 재설정에서 같이 씀 */
@Serializable
data class EmailSendRequest(
    val email: String, 
    val purpose: String, //SIGNUP 또는 PASSWORD_RESET
)

/** 인증 코드 발송 결과. PASSWORD_RESET은 가입 안 된 이메일에도 같은 응답이 옴 */
@Serializable
data class EmailSendResponse(
    val expiresIn: Long, //코드 유효시간, 기본 600초
    val resendAvailableIn: Long, //코드를 다시 보낼 수 있을 때까지 남은 시간, 기본 60초
)

/** 받은 인증 코드 확인 요청. email과 purpose는 코드를 받을 때와 같아야 함 */
@Serializable
data class EmailConfirmRequest(
    val email: String, 
    val purpose: String, //SIGNUP 또는 PASSWORD_RESET
    val code: String, //숫자 여섯자리
)

/** 코드 확인 결과. verificationToken은 가입(auth/signup)이나 비밀번호 재설정(auth/password-reset)에 씀 */
@Serializable
data class EmailConfirmResponse(
    val verificationToken: String, //요청한 purpose에만 한번만 쓸 수 있음
    val expiresIn: Long, //토큰 유효 시간, 기본 1800초
)

/** 비밀번호 재설정 요청. 성공하면 모든 기기에서 로그아웃됨 */
@Serializable
data class PasswordResetRequest(
    val verificationToken: String,
    val newPassword: String,
)

@Serializable
data class SignupRequest(val verificationToken: String, val password: String, val nickname: String)

//닉네임, 이메일의 사용가능 여부 확인
@Serializable
data class AvailabilityResult(val available: Boolean, val reason: String? = null)

/** 내 정보. nickname이 null이면 온보딩 전인 카카오 가입자 */
@Serializable
data class MeResponse(
    val userId: Long,
    val email: String? = null,
    val nickname: String? = null,
    val loginType: String, // EMAIL 또는 KAKAO
    val onboardingCompleted: Boolean,
    val profileColor: String? = null, // 프로필 동그라미 바탕색 "#DCEAFF"(대문자). 아직 안 골랐으면 null → 기본색 (Color.kt의 profileColorOf)
    val profileImageUrl: String? = null, // 프로필 사진 주소 "/files/profiles/..."(상대 경로, 받을 때 로그인 필요). 없으면 null → 색 발바닥
)

/** 프로필 바탕색 바꾸기 요청. 서버는 #RRGGBB 형식만 보고(아니면 COMMON400) 대문자로 저장함 */
@Serializable data class ProfileColorRequest(val profileColor: String)

/** 프로필 바탕색 바꾸기 결과. 저장된 값(대문자) */
@Serializable data class ProfileColorResponse(val profileColor: String)

/** 프로필 사진 올리기 결과. 올릴 때마다 새 주소가 됨 */
@Serializable data class ProfileImageResponse(val profileImageUrl: String)

@Serializable data class CategoryListResponse(val categories: List<Category>)

/** 장소 카테고리. code를 온보딩 interests와 다른 API의 category 값으로 씀 */
@Serializable data class Category(val code: String, val name: String)

/** 보낸 필드만 바뀜. nickname은 카카오 가입자의 첫 온보딩에서만 보냄 (null이면 JSON에서 빠짐) */
@Serializable
data class OnboardingRequest(
    val nickname: String? = null,
    val ageGroup: String, // TEENS, TWENTIES, THIRTIES, FORTIES, FIFTIES_PLUS, UNDISCLOSED
    val gender: String, // MALE, FEMALE, UNDISCLOSED
    val interests: List<String>, // 최대 3개, 통째로 바뀜
)

@Serializable
data class OnboardingResult(val onboardingCompleted: Boolean)

/** 카카오 로그인 요청. 카카오 SDK가 준 access token을 그대로 보냄 */
@Serializable
data class KakaoLoginRequest(val kakaoAccessToken: String)

@Serializable
data class OnboardingInfo(
    val ageGroup: String? = null, // TEENS, TWENTIES, ...
    val gender: String? = null,
    val interests: List<String> = emptyList(),
    val onboardingCompleted: Boolean,
)

@Serializable data class NicknameChangeRequest(val nickname: String)

@Serializable data class NicknameChangeResponse(val nickname: String? = null, val nextChangeableAt: String? = null)

@Serializable
data class PointSummary(val totalPoint: Long, val todayPoint: Long, val completionCount: Long)

@Serializable
data class PointHistoryPage(
    val histories: List<PointHistoryItem>,
    val nextCursor: Long? = null,
    val hasNext: Boolean = false,
)

/** 포인트 적립 한 줄 */
@Serializable
data class PointHistoryItem(
    val historyId: Long,
    val type: String, // QUEST_COMPLETE, PHOTO_BONUS, MISSION_BONUS(장소 임무 보너스), USER_QUEST_BONUS(같이 퀘스트 성공 보너스)
    val point: Int,
    val completionId: Long? = null, // 같이 퀘스트 성공 보너스(USER_QUEST_BONUS) 줄은 null
    val placeId: Long? = null, // 같이 퀘스트 성공 보너스 줄은 null
    val placeName: String,
    val category: String,
    val createdAt: String,
    val userQuestId: Long? = null, // 같이 퀘스트 성공 보너스 줄에만 있음
)

/** 기간별 활동 통계. 날짜는 모두 한국 시간 */
@Serializable
data class StatsResponse(
    val period: String, // WEEK, MONTH, YEAR
    val startDate: String,
    val endDate: String,
    val completionCount: Int,
    val totalPoint: Long,
    val placeCount: Int,
    val previous: StatsPrevious,
    val categories: List<StatsCategory>,
    val timeline: List<StatsBar>, // 활동 없는 날도 0으로 채워 옴
)
@Serializable data class StatsPrevious(val completionCount: Int, val totalPoint: Long)
@Serializable data class StatsCategory(val category: String, val count: Int, val point: Long)

/** label: WEEK, MONTH는 2026-11-25, YEAR는 2026-11 */
@Serializable data class StatsBar(val label: String, val count: Int, val point: Long)

/**
 * 카카오 로그인 결과. LoginResponse에 suggestedNickname이 더해진 모양.
 * isNewUser가 true면 온보딩 전 (카카오 가입자는 온보딩에서 닉네임을 정함)
 */
@Serializable
data class KakaoLoginResponse(
    val userId: Long,
    val accessToken: String,
    val refreshToken: String,
    val isNewUser: Boolean,
    val suggestedNickname: String? = null, // 카카오 닉네임을 규칙에 맞게 다듬은 추천값. 못 쓰면 null
)

/**
 * 노션 API 명세서의 API를 여기에 하나씩 추가하면 됨.
 * 경로 앞에 /를 붙이지 않기 (서버 주소 뒤에 그대로 이어 붙음).
 * 화면에서는 apiCall { Network.api.xxx() } 로 감싸서 호출.
 */
interface ApiService {
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): ApiResponse<LoginResponse>

    /** TokenAuthenticator 전용. 다른 곳에서 부르지 않기 */
    @POST("auth/reissue")
    fun reissue(@Body body: ReissueRequest): Call<ApiResponse<TokenResponse>>

    @POST("auth/logout")
    suspend fun logout()

    /**
     * (lat, lng)에서 radius(m, 최대 5000) 안의 장소. 가까운 순.
     * size: 받을 장소 수(1~200). null이면 서버 기본 100곳 (지도는 안 보냄)
     * category: 카테고리 코드(쉼표로 여러 개). null이면 전체 (주소에서 빠짐)
     */
    @GET("places")
    suspend fun places(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius") radius: Int,
        @Query("size") size: Int? = null,
        @Query("category") category: String? = null,
    ): ApiResponse<PlaceListResponse>

    /**
     * 추천 장소를 구역별로. 구역 안은 오늘 인증 안 한 곳 → 아직 안 가본 곳 → (lat, lng)에서 가까운 순.
     * size: 구역마다 받을 장소 수(1~10). null이면 서버 기본 3곳 (홈·지도의 추천 목록은 안 보냄)
     */
    @GET("places/recommendations")
    suspend fun recommendedPlaces(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("size") size: Int? = null,
    ): ApiResponse<RecommendedPlaceListResponse>

    /** 없는 장소면 PLACE404 */
    @GET("places/{placeId}")
    suspend fun place(@Path("placeId") placeId: Long): ApiResponse<PlaceDetail>

    /** 도착 인증. 반경 밖이면 COMPLETION4001, 오늘 이미 인증했으면 COMPLETION409 등 (노션 "도착 인증" 참고) */
    @POST("places/{placeId}/completions")
    suspend fun complete(@Path("placeId") placeId: Long, @Body body: CompletionRequest): ApiResponse<CompletionResponse>

    /**
     * 도착 인증에 사진을 붙임. 파트 이름은 photo, JPEG나 PNG만, 10MB 이하.
     * 인증 하나에 한 번만 올릴 수 있고(COMPLETION4091), 첫 방문은 인증 후 1시간 안에 올려야 함(COMPLETION4004).
     * missionCode, missionPassed = 장소 임무 결과를 같이 보낼 때의 폼 필드. 둘 다 보내거나 둘 다 뺌 (하나만 있거나 형식이 틀리면 COMMON400).
     *   MultipartBody.Part.createFormData(이름, 값)으로 만든 글자 파트로 보냄. @Part String으로 선언하면
     *   JSON 변환기가 값에 따옴표를 붙여서("CAFE_DRINK") 서버가 거절함. 부르는 곳은 ui/mission/MissionUpload.kt 하나
     */
    @Multipart
    @POST("completions/{completionId}/photo")
    suspend fun uploadPhoto(
        @Path("completionId") completionId: Long,
        @Part photo: MultipartBody.Part,
        @Part missionCode: MultipartBody.Part? = null,
        @Part missionPassed: MultipartBody.Part? = null,
    ): ApiResponse<PhotoUploadResponse>

    /** 내 도착 인증 기록, 최신순. from과 to는 날짜(2026-11-25). 한국 시간 기준이고 to는 그날 끝까지 포함 */
    @GET("users/me/completions")
    suspend fun myCompletions(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("size") size: Int = 50,
    ): ApiResponse<CompletionLogPage>

    /** 포인트 상위 50명과 내 순위. period = DAY(오늘), WEEK(이번 주), MONTH(이번 달) */
    @GET("rankings/users")
    suspend fun userRanking(@Query("period") period: String): ApiResponse<UserRankingResponse>

    /** 지금 이어지고 있는 연속 참여 일수 상위 10명과 내 순위. 날짜는 한국 시간 기준 */
    @GET("rankings/streaks")
    suspend fun streakRanking(): ApiResponse<StreakRankingResponse>

    /** 도착 인증이 많은 장소 상위 10곳. period는 위와 같음 */
    @GET("rankings/places")
    suspend fun placeRanking(@Query("period") period: String): ApiResponse<PlaceRankingResponse>

    /** 인증 코드 발송. 1분에 1번, 하루 5번 넘으면 EMAIL429 */
    @POST("auth/email-verifications")
    suspend fun sendEmailCode(@Body body: EmailSendRequest): ApiResponse<EmailSendResponse>

    /** 코드 확인. 틀리면 EMAIL4001, 만료·5번 틀림이면 EMAIL4002 */
    @POST("auth/email-verifications/confirm")
    suspend fun confirmEmailCode(@Body body: EmailConfirmRequest): ApiResponse<EmailConfirmResponse>

    /** 토큰 만료·재사용이면 EMAIL4003 */
    @POST("auth/password-reset")
    suspend fun resetPassword(@Body body: PasswordResetRequest): ApiResponse<Unit>

    /** 성공하면 HTTP 201. 응답 모양이 로그인과 같아서 LoginResponse 재사용 */
    @POST("auth/signup")
    suspend fun signup(@Body body: SignupRequest): ApiResponse<LoginResponse>

    /** 이메일 중복 확인 **/
    @GET("auth/email-availability")
    suspend fun emailAvailability(@Query("email") email: String): ApiResponse<AvailabilityResult>

    /** 닉네임 사용 가능 여부 확인 **/
    @GET("auth/nickname-availability")
    suspend fun nicknameAvailability(@Query("nickname") nickname: String): ApiResponse<AvailabilityResult>

    /** 내 정보 조회 **/
    @GET("users/me")
    suspend fun me(): ApiResponse<MeResponse>

    @GET("place-categories")
    suspend fun placeCategories(): ApiResponse<CategoryListResponse>

    /** 닉네임 중복이면 USER4092, 금칙어면 USER4001 */
    @PATCH("users/me/onboarding")
    suspend fun saveOnboarding(@Body body: OnboardingRequest): ApiResponse<OnboardingResult>

    /** 카카오 로그인(처음이면 자동 가입). 토큰 무효 KAKAO401, 카카오 장애 KAKAO502, 이미 이메일 가입된 이메일 USER4093 */
    @POST("auth/kakao")
    suspend fun kakaoLogin(@Body body: KakaoLoginRequest): ApiResponse<KakaoLoginResponse>


    /** 온보딩에서 고른 연령대·성별·관심 카테고리 */
    @GET("users/me/onboarding")
    suspend fun onboarding(): ApiResponse<OnboardingInfo>

    /** 닉네임 변경. 금칙어 USER4001, 30일 안 지남 USER4002(data.nextChangeableAt), 중복 USER4092 */
    @PATCH("users/me")
    suspend fun changeNickname(@Body body: NicknameChangeRequest): ApiResponse<NicknameChangeResponse>

    /** 프로필 바탕색 바꾸기. 형식이 #RRGGBB가 아니면 COMMON400 */
    @PATCH("users/me/profile")
    suspend fun changeProfileColor(@Body body: ProfileColorRequest): ApiResponse<ProfileColorResponse>

    /**
     * 프로필 사진 올리기(이미 있으면 바꿈). 성공하면 HTTP 201. 파트 이름은 photo, 10MB 이하.
     * 10MB 초과 FILE413, 그림이 아니거나 너무 큼(1600만 화소 또는 한 변 16384px 초과) FILE4001,
     * 사진 처리 요청이 몰림 FILE503(잠시 뒤 다시), 탈퇴 처리 중 USER404
     */
    @Multipart
    @POST("users/me/profile-image")
    suspend fun uploadProfileImage(@Part photo: MultipartBody.Part): ApiResponse<ProfileImageResponse>

    /** 프로필 사진 지우기. 사진이 없어도 성공. 바탕색은 그대로 */
    @DELETE("users/me/profile-image")
    suspend fun deleteProfileImage(): ApiResponse<Unit>

    /** 회원 탈퇴. 되돌릴 수 없음. 성공하면 모든 기기에서 로그아웃됨 */
    @DELETE("users/me")
    suspend fun withdraw(): ApiResponse<Unit>

    /** 전체·오늘 포인트, 인증 횟수 */
    @GET("users/me/points")
    suspend fun pointSummary(): ApiResponse<PointSummary>

    /** 포인트 적립 내역, 최신순. cursor는 이전 응답의 nextCursor. type은 QUEST_COMPLETE, PHOTO_BONUS, MISSION_BONUS 중 하나 (null이면 전체) */
    @GET("users/me/point-histories")
    suspend fun pointHistories(
        @Query("cursor") cursor: Long? = null,
        @Query("size") size: Int = 20,
        @Query("type") type: String? = null,
    ): ApiResponse<PointHistoryPage>

    /** 기간별 통계. period = WEEK, MONTH, YEAR. date가 들어 있는 기간을 봄(null이면 오늘) */
    @GET("users/me/stats")
    suspend fun stats(
        @Query("period") period: String,
        @Query("date") date: String? = null,
    ): ApiResponse<StatsResponse>

    /**
     * 활동 일지 전체를 페이지로 (기간 제한 없음). cursor는 이전 응답의 nextCursor
     * category: 카테고리 코드 하나로 거름 (api-docs의 category 쿼리). null이면 전체 (JSON/주소에서 빠짐)
     * size: 기본 20, 최대 50 (api-docs)
     */
    @GET("users/me/completions")
    suspend fun completionLog(
        @Query("cursor") cursor: Long? = null,
        @Query("size") size: Int = 20,
        @Query("category") category: String? = null,
    ): ApiResponse<CompletionLogPage>
}
