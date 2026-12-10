package com.bbolbbol.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.authDataStore by preferencesDataStore(name = "auth")

/**
 * 로그인 토큰 저장소. 앱을 껐다 켜도 남아 있음.
 * 토큰이 지워지면(로그아웃, refresh token 만료) AppNavHost가 알아서 로그인 화면으로 보냄.
 *
 * "온보딩 중" 표시(ONBOARDING_PENDING)도 같이 저장함.
 * 회원가입하면 토큰이 바로 저장되기 때문에, 토큰만 보고는 온보딩을 끝냈는지 알 수 없음.
 * 그래서 온보딩 화면에 들어갈 때 true로 저장하고, 온보딩 저장에 성공하면 false로 바꿈.
 * AppNavHost는 앱을 켤 때 이 값이 true면 홈 대신 온보딩 화면부터 보여줌.
 */
object TokenStore {
    private val ACCESS = stringPreferencesKey("access_token")
    private val REFRESH = stringPreferencesKey("refresh_token")
    private val ONBOARDING_PENDING = booleanPreferencesKey("onboarding_pending")
    private lateinit var store: DataStore<Preferences>

    /** BbolApp.onCreate에서 한 번 호출 */
    fun init(context: Context) {
        store = context.applicationContext.authDataStore
    }

    val isLoggedIn: Flow<Boolean> get() = store.data.map { it[ACCESS] != null }

    /** true = 온보딩 화면에 들어갔지만 아직 저장하지 않음. 값이 없으면(예전 사용자 등) false */
    val onboardingPending: Flow<Boolean> get() = store.data.map { it[ONBOARDING_PENDING] ?: false }

    /** OnboardingViewModel에서 호출. 들어올 때 true, 저장 성공하면 false */
    suspend fun setOnboardingPending(pending: Boolean) {
        store.edit { it[ONBOARDING_PENDING] = pending }
    }

    suspend fun accessToken(): String? = store.data.first()[ACCESS]

    suspend fun refreshToken(): String? = store.data.first()[REFRESH]

    suspend fun save(accessToken: String, refreshToken: String) {
        store.edit {
            it[ACCESS] = accessToken
            it[REFRESH] = refreshToken
        }
    }

    /**
     * 로그아웃·탈퇴 시. 토큰과 "온보딩 중" 표시, 진행 중인 퀘스트, 오늘 사진 임무를 해낸 장소(지도 핀의 점), 다 받은 것으로 아는 칭호,
     * 만들어 둔 관심사 코스까지 모두 지움
     */
    suspend fun clear() {
        store.edit { it.clear() }
        QuestStore.clear()
        MissionDoneStore.clear()
        TitleDoneStore.clear()
        InterestCourseStore.clear()
    }
}
