package com.bbolbbol.app.data

import android.content.Context
import com.bbolbbol.app.BuildConfig
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.user.UserApiClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 사용자가 카카오 로그인 창을 닫거나 취소함. 에러 문구를 띄우지 않으려고 따로 구분 */
class KakaoLoginCancelledException : Exception("카카오 로그인을 취소했어요.")

/**
 * 카카오 SDK로 로그인해서 "카카오 access token"을 받아 오는 곳.
 * 이 토큰을 서버 POST /auth/kakao 로 보내면 우리 서버 토큰(accessToken, refreshToken)을 받음 (StartViewModel 참고).
 *
 * context는 Activity여야 함 (카카오톡/웹 로그인 화면을 띄우기 때문).
 * Compose에서는 LocalContext.current를 넘기면 됨.
 */
object KakaoLogin {

    /**
     * 로컬 서버 테스트용 가짜 카카오 토큰.
     * 로컬 서버(local 프로파일)는 진짜 카카오 토큰을 받지 않고 "DEV-KAKAO|kakaoId|이메일|닉네임" 형식만 받음 (서버 docs/local-demo.md).
     * - 로컬 서버로 테스트할 때: 아래 값을 예) "DEV-KAKAO|1001|kakao1@example.com|bbolTester" 로 바꾸기
     * - 진짜 카카오로 테스트할 때: null 로 두기
     * 디버그 빌드에서만 쓰이고, 릴리스 빌드에서는 값이 있어도 무시됨.
     */
    private val DEV_TOKEN: String = BuildConfig.KAKAO_DEV_TOKEN

    /** 카카오 access token을 돌려줌. 취소하면 KakaoLoginCancelledException, 그 밖의 실패는 카카오 SDK 예외 */
    suspend fun accessToken(context: Context): String {
        // 디버그 빌드 + 가짜 토큰이 있으면 카카오 SDK를 건너뜀
        if (BuildConfig.DEBUG && !DEV_TOKEN.isNullOrBlank()) return DEV_TOKEN

        val client = UserApiClient.instance
        // 카카오톡 앱이 깔려 있으면 카카오톡으로 먼저 시도
        if (client.isKakaoTalkLoginAvailable(context)) {
            try {
                return loginWithKakaoTalk(context).accessToken
            } catch (e: ClientError) {
                // 카카오톡 로그인 화면에서 사용자가 뒤로가기 → 취소로 처리 (웹 로그인으로 넘어가지 않음)
                if (e.reason == ClientErrorCause.Cancelled) throw KakaoLoginCancelledException()
                // 그 밖의 경우(카카오톡에 로그인된 계정이 없는 등)는 아래 카카오계정 웹 로그인으로 다시 시도
            } catch (e: Exception) {
                // 카카오톡 쪽 다른 오류도 웹 로그인으로 다시 시도
            }
        }
        return loginWithKakaoAccount(context).accessToken
    }

    /** 카카오톡 앱으로 로그인 (카카오 SDK의 콜백 방식을 suspend 함수로 바꿈) */
    private suspend fun loginWithKakaoTalk(context: Context): OAuthToken =
        suspendCancellableCoroutine { cont ->
            UserApiClient.instance.loginWithKakaoTalk(context) { token, error ->
                when {
                    error != null -> cont.resumeWithException(error)
                    token != null -> cont.resume(token)
                    else -> cont.resumeWithException(IllegalStateException("카카오 토큰이 없습니다."))
                }
            }
        }

    /**
     * 카카오계정(웹 브라우저)으로 로그인.
     * 로그인 후 앱으로 돌아올 때 AndroidManifest의 AuthCodeHandlerActivity를 거침 (없으면 돌아오지 못함)
     */
    private suspend fun loginWithKakaoAccount(context: Context): OAuthToken =
        suspendCancellableCoroutine { cont ->
            UserApiClient.instance.loginWithKakaoAccount(context) { token, error ->
                when {
                    error is ClientError && error.reason == ClientErrorCause.Cancelled ->
                        cont.resumeWithException(KakaoLoginCancelledException())
                    error != null -> cont.resumeWithException(error)
                    token != null -> cont.resume(token)
                    else -> cont.resumeWithException(IllegalStateException("카카오 토큰이 없습니다."))
                }
            }
        }
}
