package com.bbolbbol.app.data

import com.bbolbbol.app.BuildConfig
import kotlinx.serialization.SerializationException
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

// =====================================================================================
// 같이 퀘스트 API. 요청/응답 모델은 UserQuestModels.kt.
//
// 팀 ApiService(Network.api)와 따로 둠: Notion 명세에 없는 기능이라 같이 퀘스트 화면을 합치거나 빼기 쉽게 하려고.
// 서버 주소, 토큰 붙이기·재발급(Network.client), JSON 설정(Network.json)은 팀 것을 그대로 씀.
//
// 화면에서는 팀 방식 그대로 감싸서 부르되 apiCall 대신 아래 두 함수를 씀:
//   userQuestCall { UserQuestNetwork.api.detail(id) }          data가 있는 응답
//   userQuestCallNoData { UserQuestNetwork.api.cancel(id) }    data가 null인 응답 (삭제, 참여 취소, 내보내기, 신고)
// 이유: 만들 때의 팀 apiCall은 응답을 읽다가 실패(SerializationException)하면 잡지 못해서 앱이 죽었음 (2026-12-11부터는 apiCall도 DECODE 오류로 바꿈).
// 서버와 모델이 어긋나도 앱이 죽지 않고 화면에 오류 문구가 뜨게 이 두 함수가 DECODE 오류로 바꿔 줌 (성공인데 data가 빈 응답은 지금도 이 함수만 막음)
// =====================================================================================

/**
 * 같이 퀘스트 API. 경로 앞에 /를 붙이지 않음 (서버 주소 뒤에 그대로 이어 붙음).
 * 에러 코드는 UserQuestCodes(UserQuestModels.kt) 참고. data가 null인 응답 4개는 ApiResponse<Unit>
 */
interface UserQuestApi {
    /**
     * 퀘스트를 만들 장소를 카카오에서 검색. 서울 안의 장소만, 최대 15곳.
     * lat과 lng는 함께 보내거나 함께 뺌 (보내면 가까운 순이고 distance가 채워짐). 카카오 검색 실패는 KAKAO502
     */
    @GET("user-quests/place-candidates")
    suspend fun placeCandidates(
        @Query("query") query: String,
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
    ): ApiResponse<PlaceCandidateResponse>

    /** 퀘스트 만들기. 성공하면 HTTP 201과 상세(만든 사람은 자동으로 첫 참여자) */
    @POST("user-quests")
    suspend fun create(@Body body: UserQuestCreateRequest): ApiResponse<UserQuestDetail>

    /**
     * 공개 퀘스트 목록, 최신순. 모집 중인 퀘스트(오늘 <= 모집 마감일, 아직 성공하지 않음)만 나옴. lat과 lng를 보내면 radius(m, 기본 3000, 1~20000) 안의 퀘스트만 나오고 distance가 채워짐.
     * cursor는 이전 응답의 nextCursor, size는 1~50(기본 20). hasNext가 true이면 items가 비어 있어도 nextCursor로 이어서 받음
     */
    @GET("user-quests")
    suspend fun list(
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
        @Query("radius") radius: Int? = null,
        @Query("cursor") cursor: Long? = null,
        @Query("size") size: Int? = null,
    ): ApiResponse<UserQuestListResponse>

    /** 퀘스트 상세. 삭제됐거나, 참여자가 아닌데 숨겨졌거나 끝났거나 성공했거나 모집에 실패한 퀘스트는 USERQUEST404 */
    @GET("user-quests/{userQuestId}")
    suspend fun detail(@Path("userQuestId") userQuestId: Long): ApiResponse<UserQuestDetail>

    /** 초대 코드(6자리, 대소문자 무시)로 찾기. 응답은 상세와 같음. 찾을 수 없으면 USERQUEST404 */
    @GET("user-quests/codes/{shareCode}")
    suspend fun detailByCode(@Path("shareCode") shareCode: String): ApiResponse<UserQuestDetail>

    /**
     * 퀘스트 수정(만든 사람만, 성공 전이고 수행일이 지나기 전). 보낸 필드만 바뀌고 바뀐 상세를 돌려줌.
     * 장소와 수행일은 못 바꾸고, 모집 마감일은 모집 중일 때만 바꿈(마감이 지났으면 USERQUEST4007)
     */
    @PATCH("user-quests/{userQuestId}")
    suspend fun update(
        @Path("userQuestId") userQuestId: Long,
        @Body body: UserQuestUpdateRequest,
    ): ApiResponse<UserQuestDetail>

    /** 퀘스트 삭제(만든 사람만). 성공하면 data는 null */
    @DELETE("user-quests/{userQuestId}")
    suspend fun delete(@Path("userQuestId") userQuestId: Long): ApiResponse<Unit>

    /**
     * 내가 만들었거나 참여한 퀘스트, 최신순. 끝났거나 성공한 것도 나옴. role은 UserQuestRole의 값(안 보내면 둘 다).
     * active = true면 아직 진행 중인 것만: 수행일이 오늘 이후이고 모집에 실패하지 않은 것 (수행일 당일 성공한 것도 나옴. 홈의 진행 중 목록이 씀)
     */
    @GET("users/me/user-quests")
    suspend fun mine(
        @Query("role") role: String? = null,
        @Query("active") active: Boolean? = null,
        @Query("cursor") cursor: Long? = null,
        @Query("size") size: Int? = null,
    ): ApiResponse<UserQuestListResponse>

    /** 퀘스트 참여. 본문 없이 성공하면 HTTP 201. 모집 마감일까지만 되고(USERQUEST4007), 성공한 퀘스트에는 못 함(USERQUEST4094) */
    @POST("user-quests/{userQuestId}/members")
    suspend fun join(@Path("userQuestId") userQuestId: Long): ApiResponse<UserQuestJoinResponse>

    /** 내 참여 취소. 모집 마감일까지, 인증하기 전에만 되고 만든 사람은 못 함. 성공하면 data는 null */
    @DELETE("user-quests/{userQuestId}/members/me")
    suspend fun cancel(@Path("userQuestId") userQuestId: Long): ApiResponse<Unit>

    /** 참여자 내보내기(만든 사람만, 모집 마감일까지, 인증하지 않은 참여자만). userId는 상세 members[].userId. 성공하면 data는 null */
    @DELETE("user-quests/{userQuestId}/members/{userId}")
    suspend fun kick(
        @Path("userQuestId") userQuestId: Long,
        @Path("userId") userId: Long,
    ): ApiResponse<Unit>

    /**
     * 퀘스트 인증. 본문은 도착 인증과 같음(CompletionRequest). 성공하면 HTTP 201. 수행일 당일에만 됨(아니면 USERQUEST4001).
     * 인증한 사람이 2명이 되는 순간 퀘스트가 성공해서 그때까지 인증한 사람 모두 100점, 성공 뒤 같은 날 인증한 사람도 바로 100점(하루 1번까지)
     */
    @POST("user-quests/{userQuestId}/verifications")
    suspend fun verify(
        @Path("userQuestId") userQuestId: Long,
        @Body body: CompletionRequest,
    ): ApiResponse<UserQuestVerifyResponse>

    /** 퀘스트 신고. 성공하면 HTTP 201이고 data는 null */
    @POST("user-quests/{userQuestId}/reports")
    suspend fun report(
        @Path("userQuestId") userQuestId: Long,
        @Body body: UserQuestReportRequest,
    ): ApiResponse<Unit>
}

/** 같이 퀘스트 API의 Retrofit. 처음 쓸 때 한 번 만듦 */
object UserQuestNetwork {
    val api: UserQuestApi by lazy { createUserQuestApi(Network.client) }
}

/**
 * Network.api와 같은 방식으로 만든 같이 퀘스트 API.
 * callFactory를 따로 받는 이유: 테스트가 서버 대신 가짜 호출(Call.Factory)을 끼워서 요청 모양을 확인하려고 (OkHttpClient도 Call.Factory)
 */
internal fun createUserQuestApi(callFactory: Call.Factory): UserQuestApi = Retrofit.Builder()
    .baseUrl(BuildConfig.SERVER_URL)
    .callFactory(callFactory)
    .addConverterFactory(Network.json.asConverterFactory("application/json".toMediaType()))
    .build()
    .create(UserQuestApi::class.java)

// ---------------- 호출 감싸기 ----------------

/** 응답을 읽지 못했을 때 화면에 보여줄 오류. 서버 문구가 아니라서 코드를 DECODE로 둠 */
private fun decodeFailure() = ApiException("DECODE", "잠시 후 다시 시도해 주세요.")

/**
 * 같이 퀘스트의 모든 호출은 apiCall 대신 이걸로 감싸기 (data가 있는 응답용).
 *
 *   userQuestCall { UserQuestNetwork.api.detail(id) }
 *       .onSuccess { detail -> ... }
 *       .onFailure { e -> 화면에 e.message 표시 }
 *
 * apiCall과 같고, 두 가지가 더해짐:
 *   1) 응답을 읽다가 실패(SerializationException)하면 앱이 죽지 않고 ApiException("DECODE")로 바꿈
 *   2) 성공인데 data가 비어 있으면 화면이 null을 만나지 않게 같은 DECODE 오류로 바꿈
 * data가 null이 정상인 응답(삭제, 참여 취소, 내보내기, 신고)은 userQuestCallNoData를 씀
 */
internal suspend fun <T : Any> userQuestCall(call: suspend () -> ApiResponse<T>): Result<T> {
    val result = try {
        apiCall(call)
    } catch (e: SerializationException) {
        return Result.failure(decodeFailure())
    }
    return if (result.isSuccess && result.getOrNull() == null) Result.failure(decodeFailure()) else result
}

/** data가 null인 응답(삭제, 참여 취소, 내보내기, 신고)용. userQuestCall과 같고 data는 보지 않음 */
internal suspend fun userQuestCallNoData(call: suspend () -> ApiResponse<Unit>): Result<Unit> {
    val result = try {
        apiCall(call)
    } catch (e: SerializationException) {
        return Result.failure(decodeFailure())
    }
    // 값(null이 Unit인 척 들어 있음)은 건드리지 않고 실패만 옮겨 담음
    val failure = result.exceptionOrNull()
    return if (failure != null) Result.failure(failure) else Result.success(Unit)
}

/**
 * COMMON400(입력값 오류)의 칸별 이유. ApiException.data의 {"errors":[{"field","reason"}]}를 (field → reason)으로 바꿈.
 * 이유는 서버가 준 한국어 문장 그대로. 같은 field가 여러 번이면 첫 이유. 오류가 아니거나 읽을 수 없으면 빈 맵
 */
internal fun fieldErrorsOf(e: Throwable?): Map<String, String> {
    val data = (e as? ApiException)?.data ?: return emptyMap()
    val list = runCatching { Network.json.decodeFromJsonElement(FieldErrorList.serializer(), data) }.getOrNull() ?: return emptyMap()
    val result = LinkedHashMap<String, String>()
    for (item in list.errors) result.getOrPut(item.field) { item.reason }
    return result
}
