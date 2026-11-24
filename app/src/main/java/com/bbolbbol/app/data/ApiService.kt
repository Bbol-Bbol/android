package com.bbolbbol.app.data

import kotlinx.serialization.Serializable
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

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

/** 주변 장소 하나(지도 마커). 서버는 필드를 더 주지만 지금 쓰는 것만 적음. 필요하면 스웨거 보고 추가 */
@Serializable
data class Place(
    val placeId: Long,
    val name: String,
    val lat: Double,
    val lng: Double,
    val isHot: Boolean, // 뽈뽈 추천 장소
    val isCompleted: Boolean, // 오늘 이미 인증함
)

/**
 * 노션 API 명세서의 API를 여기에 하나씩 추가하면 됨.
 * 경로 앞에 /를 붙이지 않기 (BASE_URL 뒤에 그대로 이어 붙음).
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

    /** (lat, lng)에서 radius(m, 최대 5000) 안의 장소. 가까운 순 */
    @GET("places")
    suspend fun places(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius") radius: Int,
    ): ApiResponse<PlaceListResponse>
}
