package com.bbolbbol.app.data

import kotlinx.serialization.Serializable
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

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
}
