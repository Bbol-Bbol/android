package com.bbolbbol.app.ui.login

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.KakaoLogin
import com.bbolbbol.app.data.KakaoLoginCancelledException
import com.bbolbbol.app.data.KakaoLoginRequest
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.TokenStore
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.PawMascot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val KakaoYellow = Color(0xFFFEE500)
private val KakaoLabel = Color(0xD9000000)

data class StartUiState(
    val loading: Boolean = false, // 카카오 로그인 ~ 서버 로그인 진행 중 (버튼 중복 클릭 막기)
    val error: String? = null, // 화면에 보여줄 에러 문구
)

class StartViewModel : ViewModel() {
    private val _ui = MutableStateFlow(StartUiState())
    val ui = _ui.asStateFlow()

    /** 기기가 지금 인터넷에 연결돼 있는지 (와이파이·데이터 모두). AndroidManifest에 ACCESS_NETWORK_STATE 권한 필요 */
    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * 카카오 로그인 전체 흐름.
     * 1) 카카오 SDK로 카카오 access token 받기 (KakaoLogin)
     * 2) 서버 POST /auth/kakao 로 보내서 우리 서버 토큰 받기 (처음이면 서버가 자동 가입시킴)
     * 3) TokenStore에 저장하고 isNewUser를 화면에 넘김 (true면 온보딩, false면 지도)
     *    suggestedNickname(카카오 닉네임을 다듬은 추천값, 없으면 null)도 같이 넘겨서 온보딩 닉네임 칸에 미리 채움
     */
    fun kakaoLogin(context: Context, onSuccess: (isNewUser: Boolean, suggestedNickname: String?) -> Unit) {
        // 0) 인터넷 확인. 오프라인이면 카카오 로그인 창이 열렸다 닫히면서 "취소"로 처리돼 아무 문구도 안 뜨므로 먼저 막음
        if (!isOnline(context)) {
            _ui.update { it.copy(error = "인터넷 연결을 확인해 주세요.") }
            return
        }
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            // 1) 카카오 토큰
            val kakaoToken = try {
                KakaoLogin.accessToken(context)
            } catch (e: Exception) {
                if (e is KakaoLoginCancelledException) {
                    // 사용자가 취소했으면 에러 문구 없이 조용히 끝냄
                    _ui.update { it.copy(loading = false) }
                } else {
                    _ui.update { it.copy(loading = false, error = "카카오 로그인에 실패했어요. 다시 시도해 주세요.") }
                }
                return@launch
            }

            // 2) 우리 서버 로그인
            apiCall { Network.api.kakaoLogin(KakaoLoginRequest(kakaoToken)) }
                .onSuccess {
                    // 3) 토큰 저장 → 이후 요청은 AuthInterceptor가 자동으로 토큰을 붙임
                    TokenStore.save(it.accessToken, it.refreshToken)
                    onSuccess(it.isNewUser, it.suggestedNickname)
                }
                .onFailure(::handleError)
            _ui.update { it.copy(loading = false) }
        }
    }

    // 카카오 로그인 관련 코드만 화면용 문구로 바꿈. 나머지는 서버 문구 그대로
    private fun handleError(e: Throwable) {
        val message = when ((e as? ApiException)?.code) {
            "USER4093" -> "이미 이메일로 가입된 계정이에요. 이메일로 로그인해 주세요." // 카카오 이메일 = 기존 이메일 가입 계정
            "KAKAO401" -> "카카오 로그인이 만료됐어요. 다시 시도해 주세요." // 카카오 토큰 만료·무효
            "KAKAO502" -> "카카오 서버에 문제가 있어요. 잠시 후 다시 시도해 주세요." // 카카오 서버 장애
            else -> e.message
        }
        _ui.update { it.copy(error = message) }
    }
}

/**
 * 시작 화면. 카카오로 시작하기 / 이메일로 회원가입 / 로그인하기
 * @param onKakaoLogin 카카오 로그인 성공 시 호출. isNewUser = true면 온보딩 전,
 *   suggestedNickname = 서버가 준 추천 닉네임(온보딩 닉네임 칸에 미리 채움, 없으면 null)
 */
@Composable
fun StartScreen(
    onKakaoLogin: (isNewUser: Boolean, suggestedNickname: String?) -> Unit,
    onSignUp: () -> Unit,
    onLogin: () -> Unit,
    vm: StartViewModel = viewModel(),
){
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current // 카카오 로그인 화면을 띄우려면 Activity context가 필요

    Box(Modifier.fillMaxSize()) {
        // 하늘의 구름. (x, y) = 화면 크기에 대한 비율, w = 구름 너비의 반(dp)
        Canvas(Modifier.fillMaxSize()) {
            fun cloud(x: Float, y: Float, w: Float) {
                val center = Offset(size.width * x, size.height * y)
                val u = w.dp.toPx()
                drawOval(Color.White, center - Offset(u, u * 0.3f), Size(u * 2, u * 0.65f))
                drawCircle(Color.White, u * 0.48f, center + Offset(-u * 0.3f, -u * 0.2f))
                drawCircle(Color.White, u * 0.55f, center + Offset(u * 0.3f, -u * 0.35f))
            }
            cloud(0.12f, 0.12f, 70f)
            cloud(0.92f, 0.38f, 64f)
            cloud(0.06f, 0.6f, 56f)
        }

        Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Text(
                "뽈뽈",
                style = MaterialTheme.typography.displayLarge,
                fontSize = 80.sp,
                lineHeight = 88.sp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text("매일 가던 길이 퀘스트가 돼요", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))

            // 마스코트가 아래 카드 위에 살짝 올라서 있게 겹침
            PawMascot(Modifier.size(170.dp).zIndex(1f).offset(y = 16.dp))
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                Column(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    /**
                     *  에러 문구 자리. 문구가 없어도 높이를 항상 차지함
                     *  에러가 떴다 사라질 때 위의 "뽈뽈" 글자와 버튼이 움직이지 않게 함 (두 줄까지 들어가는 높이)
                     */
                    Box(
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                        contentAlignment = Alignment.BottomStart, // 문구를 버튼 바로 위에 붙임
                    ) {
                        // USER4093이면 아래 "로그인하기"로 이메일 로그인 유도
                        ui.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Button(
                        enabled = !ui.loading,
                        onClick = { vm.kakaoLogin(context, onKakaoLogin) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KakaoYellow,
                            contentColor = KakaoLabel,
                        ),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Text(if (ui.loading) "로그인 중..." else "카카오로 시작하기", fontWeight = FontWeight.SemiBold)
                    }

                    FilledTonalButton(onClick = onSignUp, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("이메일로 회원가입", fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(onClick = onLogin, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("로그인하기", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
