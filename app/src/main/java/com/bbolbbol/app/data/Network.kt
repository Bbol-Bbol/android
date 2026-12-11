package com.bbolbbol.app.data

import com.bbolbbol.app.BuildConfig
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException

object Network {
    val json = Json { ignoreUnknownKeys = true }

    // 토큰을 붙이고(AuthInterceptor) 만료되면 재발급(TokenAuthenticator)하는 클라이언트.
    // Retrofit 말고도 로그인이 필요한 파일(인증 사진 /files/...)을 직접 받을 때 씀 (ActivityLogScreen.kt의 PhotoLoader)
    internal val client = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor)
        .authenticator(TokenAuthenticator)
        .apply {
            // 디버그 빌드에서만 Logcat에 요청/응답 출력 (태그: okhttp.OkHttpClient)
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BODY
                    redactHeader("Authorization")
                })
            }
        }
        .build()

    // 서버 주소는 local.properties의 SERVER_URL. 안 적으면 에뮬레이터용 주소(http://10.0.2.2:8080/)를 씀 (README "실행하기" 참고)
    val api: ApiService = createApiService(client, json)
}

/**
 * 팀 API(ApiService)의 Retrofit을 만듦. Network.api가 이걸로 만들어짐.
 * callFactory를 따로 받는 이유: 테스트가 서버 대신 가짜 호출(Call.Factory)을 끼워서 요청 모양을 확인하려고
 * (createUserQuestApi와 같은 방식. OkHttpClient도 Call.Factory).
 * json은 Network가 만들어지는 중에 부를 때 Network를 다시 찾지 않도록 받음 (테스트는 넘기지 않고 Network.json을 씀)
 */
internal fun createApiService(callFactory: Call.Factory, json: Json = Network.json): ApiService = Retrofit.Builder()
    .baseUrl(BuildConfig.SERVER_URL)
    .callFactory(callFactory)
    .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
    .build()
    .create(ApiService::class.java)

/** 실패했을 때 화면에 그대로 보여줄 문구(message)와 서버 에러 코드(code) */
class ApiException(val code: String, message: String, val data: JsonElement? = null) : Exception(message)

/** 성공 응답(2xx)의 본문을 읽지 못했을 때의 오류 코드 (apiCall). 서버가 준 코드가 아니라 앱이 붙임 */
internal const val DECODE_ERROR = "DECODE"

/**
 * 모든 API 호출은 이걸로 감싸기.
 *
 *   apiCall { Network.api.login(...) }
 *       .onSuccess { data -> ... }
 *       .onFailure { e -> 화면에 e.message 표시 }
 *
 * 실패는 모두 ApiException으로 돌려줌 (던지지 않음):
 *   서버가 거절함 (4xx, 5xx)              서버가 준 코드와 문구. 못 읽었으면 HTTP{상태}, "잠시 후 다시 시도해 주세요."
 *   인터넷 끊김, 응답 시간 초과           NETWORK, "인터넷 연결을 확인해 주세요."
 *   성공 응답인데 본문을 못 읽음          DECODE, "잠시 후 다시 시도해 주세요." (서버 오류와 같은 문구)
 *     - 서버가 준 모양이 앱의 모델과 다름 (꼭 있어야 할 칸이 없음, 타입이 다름), JSON이 아닌 본문 (와이파이 로그인 페이지 같은 HTML)
 *     - 전에는 이 예외(SerializationException)를 잡지 않아서, 여러 요청을 async로 같이 보내는 화면(홈 새로고침 등)에서 나면 앱이 죽었음
 */
suspend fun <T> apiCall(call: suspend () -> ApiResponse<T>): Result<T> = try {
    @Suppress("UNCHECKED_CAST")
    Result.success(call().data as T)
} catch (e: HttpException) {
    val err = parseError(e.response()?.errorBody()?.string())
    val message = if (err == null || err.code == "COMMON500") "잠시 후 다시 시도해 주세요." else err.message
    Result.failure(ApiException(err?.code ?: "HTTP${e.code()}", message, err?.data))
} catch (e: IOException) {
    Result.failure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
} catch (e: SerializationException) {
    Result.failure(ApiException(DECODE_ERROR, "잠시 후 다시 시도해 주세요."))
}

private fun parseError(body: String?): ApiResponse<JsonElement>? =
    body?.let { runCatching { Network.json.decodeFromString<ApiResponse<JsonElement>>(it) }.getOrNull() }

/** 저장된 access token을 모든 요청에 붙임. 서버는 로그인·재발급 같은 공개 경로에서는 토큰을 무시함 */
private object AuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = runBlocking { TokenStore.accessToken() }
        val request = chain.request().newBuilder()
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .build()
        return chain.proceed(request)
    }
}

/**
 * AUTH401(access token 만료)을 받으면 refresh token으로 재발급하고 원래 요청을 한 번 더 보냄.
 * 로그인 실패(AUTH4011)도 HTTP 401이라서, HTTP 상태가 아니라 응답의 code로 판단함.
 */
private object TokenAuthenticator : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) return null // 재발급하고 다시 보냈는데 또 401이면 포기
        if (parseError(response.peekBody(4096).string())?.code != "AUTH401") return null

        val sentToken = response.request.header("Authorization")?.removePrefix("Bearer ")
        val newToken = refresh(sentToken) ?: return null
        return response.request.newBuilder().header("Authorization", "Bearer $newToken").build()
    }

    // 여러 요청이 동시에 401을 받아도 재발급은 한 번만 해야 함.
    // refresh token이 재발급할 때마다 바뀌어서, 두 번 하면 두 번째는 AUTH4012로 실패하고 로그아웃됨.
    @Synchronized
    private fun refresh(sentToken: String?): String? = runBlocking {
        val current = TokenStore.accessToken()
        if (current != sentToken) return@runBlocking current // 기다리는 사이 다른 요청이 이미 재발급함 (또는 로그아웃해서 null)
        val refreshToken = TokenStore.refreshToken() ?: return@runBlocking null

        // 동기 호출(execute). suspend로 부르면 OkHttp 스레드가 모자라서 멈출 수 있음
        val res = try {
            Network.api.reissue(ReissueRequest(refreshToken)).execute()
        } catch (e: IOException) {
            return@runBlocking null // 네트워크 문제면 토큰은 그대로 둠
        } catch (e: SerializationException) {
            // 재발급 응답(2xx)의 본문을 못 읽음: 토큰은 그대로 둠. execute()는 apiCall을 거치지 않아서 여기서 잡지 않으면
            // 이 예외가 OkHttp 스레드까지 올라가 앱이 죽음
            return@runBlocking null
        }
        if (!res.isSuccessful) {
            if (res.code() == 401) TokenStore.clear() // AUTH4012: 토큰 지우면 로그인 화면으로 이동
            return@runBlocking null
        }
        val tokens = res.body()?.data ?: return@runBlocking null
        TokenStore.save(tokens.accessToken, tokens.refreshToken)
        tokens.accessToken
    }
}
