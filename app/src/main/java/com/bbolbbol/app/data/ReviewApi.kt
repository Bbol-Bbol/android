package com.bbolbbol.app.data

import com.bbolbbol.app.BuildConfig
import kotlinx.serialization.SerializationException
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

// =====================================================================================
// 장소 한줄평 API. 요청/응답 모델은 ReviewModels.kt.
//
// 팀 ApiService(Network.api)와 따로 둠: Notion 명세에 없는 기능이라 한줄평 화면을 합치거나 빼기 쉽게 하려고 (같이 퀘스트 UserQuestApi.kt와 같은 방식).
// 서버 주소, 토큰 붙이기·재발급(Network.client), JSON 설정(Network.json)은 팀 것을 그대로 씀.
//
// 화면에서는 apiCall 대신 아래 함수로 감싸서 부름 (같이 퀘스트의 userQuestCall과 같은 것):
//   reviewCall { ReviewNetwork.api.list(placeId) }                         data를 쓰는 응답 (목록, 키워드 목록)
//   reviewCallNoData { ReviewNetwork.api.delete(reviewId) }                data가 null인 응답 (지우기, 사진 지우기, 신고)
//   reviewCallIgnoringData { ReviewNetwork.api.write(completionId, body) } data가 있지만 화면이 안 쓰는 응답 (쓰기, 고치기)
// =====================================================================================

/**
 * 장소 한줄평 API (서버 PlaceReviewController). 경로 앞에 /를 붙이지 않음 (서버 주소 뒤에 그대로 이어 붙음).
 * 에러 코드는 ReviewCodes(ReviewModels.kt) 참고
 */
interface ReviewApi {
    /** 고를 수 있는 키워드 목록(큰 분류별)과 한도(maxTags, maxContentLength) */
    @GET("review-tags")
    suspend fun tags(): ApiResponse<ReviewTagListResponse>

    /**
     * 장소의 한줄평, 최신순. cursor는 앞 쪽의 nextCursor(첫 쪽은 뺌), size는 1~50(기본 20).
     * 없거나 비활성인 장소는 PLACE404
     */
    @GET("places/{placeId}/reviews")
    suspend fun list(
        @Path("placeId") placeId: Long,
        @Query("cursor") cursor: Long? = null,
        @Query("size") size: Int? = null,
    ): ApiResponse<PlaceReviewPage>

    /**
     * 내 방문(completionId) 하나에 한줄평을 남김. 성공하면 HTTP 201.
     * 서버 검사 순서: 입력(COMMON400) → 금칙어(REVIEW4001) → 방문 없음(COMPLETION404) → 내 방문이 아님(COMPLETION403) → 이미 씀(REVIEW409)
     */
    @POST("completions/{completionId}/review")
    suspend fun write(
        @Path("completionId") completionId: Long,
        @Body body: PlaceReviewRequest,
    ): ApiResponse<MyPlaceReview>

    /**
     * 내 한줄평의 내용과 키워드를 보낸 값으로 통째로 바꿈 (뺀 칸은 비워짐).
     * 서버 검사 순서: 입력(COMMON400) → 금칙어(REVIEW4001) → 한줄평 없음(REVIEW404) → 내 한줄평이 아님(REVIEW403)
     */
    @PATCH("reviews/{reviewId}")
    suspend fun edit(
        @Path("reviewId") reviewId: Long,
        @Body body: PlaceReviewRequest,
    ): ApiResponse<MyPlaceReview>

    /** 내 한줄평 지우기 (사진도 함께). 지운 방문에는 다시 쓸 수 있음. 성공하면 data는 null */
    @DELETE("reviews/{reviewId}")
    suspend fun delete(@Path("reviewId") reviewId: Long): ApiResponse<Unit>

    /**
     * 내 한줄평에 사진 한 장을 올림 (이미 있으면 바꿈). 파트 이름은 photo, JPEG나 PNG, 10MB까지. 성공하면 HTTP 201.
     * 쓰기 시트에서 사진을 골랐을 때 한줄평을 보낸 다음에 부름 (ui/review/ReviewEditorSheet.kt의 sendReview)
     */
    @Multipart
    @POST("reviews/{reviewId}/photo")
    suspend fun uploadPhoto(
        @Path("reviewId") reviewId: Long,
        @Part photo: MultipartBody.Part,
    ): ApiResponse<MyPlaceReview>

    /** 내 한줄평의 사진 지우기. 사진이 없어도 성공. 성공하면 data는 null. 고치기 시트에서 [사진 빼기]를 했을 때 부름 (sendReview) */
    @DELETE("reviews/{reviewId}/photo")
    suspend fun deletePhoto(@Path("reviewId") reviewId: Long): ApiResponse<Unit>

    /** 한줄평 신고. 성공하면 HTTP 201이고 data는 null. 서버 검사 순서: 없거나 숨김(REVIEW4041) → 내 한줄평(REVIEW4002) → 이미 신고(REVIEW4091) */
    @POST("reviews/{reviewId}/reports")
    suspend fun report(
        @Path("reviewId") reviewId: Long,
        @Body body: ReviewReportRequest,
    ): ApiResponse<Unit>
}

/** 한줄평 API의 Retrofit. 처음 쓸 때 한 번 만듦 */
object ReviewNetwork {
    val api: ReviewApi by lazy { createReviewApi(Network.client) }
}

/**
 * Network.api와 같은 방식으로 만든 한줄평 API.
 * callFactory를 따로 받는 이유: 테스트가 서버 대신 가짜 호출(Call.Factory)을 끼워서 요청 모양을 확인하려고 (OkHttpClient도 Call.Factory)
 */
internal fun createReviewApi(callFactory: Call.Factory): ReviewApi = Retrofit.Builder()
    .baseUrl(BuildConfig.SERVER_URL)
    .callFactory(callFactory)
    .addConverterFactory(Network.json.asConverterFactory("application/json".toMediaType()))
    .build()
    .create(ReviewApi::class.java)

// ---------------- 호출 감싸기 ----------------

/**
 * 한줄평의 모든 호출은 apiCall 대신 이걸로 감싸기 (data가 있는 응답용).
 * 같이 퀘스트의 userQuestCall 그대로: 응답을 읽다가 실패하거나 성공인데 data가 비어 있으면 앱이 죽지 않고 ApiException("DECODE")가 됨
 */
internal suspend fun <T : Any> reviewCall(call: suspend () -> ApiResponse<T>): Result<T> = userQuestCall(call)

/** data가 null인 응답(지우기, 사진 지우기, 신고)용. 같이 퀘스트의 userQuestCallNoData 그대로 */
internal suspend fun reviewCallNoData(call: suspend () -> ApiResponse<Unit>): Result<Unit> = userQuestCallNoData(call)

/**
 * 쓰기·고치기용: 화면이 응답 본문(MyPlaceReview)을 쓰지 않아서(목록을 첫 쪽부터 다시 받음) HTTP가 성공이면 성공으로 봄.
 * 본문을 풀다가 실패해도(SerializationException: 2xx 응답의 본문을 풀 때만 남) 서버에는 이미 반영됐으므로 성공.
 * 이걸 실패로 돌리면 화면은 "실패"라고 하는데 한줄평은 남아 있고, 다시 보내면 "이미 한줄평을 남겼어요"(REVIEW409)가 됨.
 * 서버가 거절했거나(4xx, 5xx) 인터넷이 끊긴 것은 그대로 실패 (apiCall)
 */
internal suspend fun <T> reviewCallIgnoringData(call: suspend () -> ApiResponse<T>): Result<Unit> {
    val result = try {
        apiCall(call)
    } catch (e: SerializationException) {
        return Result.success(Unit)
    }
    val failure = result.exceptionOrNull()
    return if (failure != null) Result.failure(failure) else Result.success(Unit)
}
