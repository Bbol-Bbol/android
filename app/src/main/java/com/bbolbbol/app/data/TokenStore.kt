package com.bbolbbol.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
 */
object TokenStore {
    private val ACCESS = stringPreferencesKey("access_token")
    private val REFRESH = stringPreferencesKey("refresh_token")
    private lateinit var store: DataStore<Preferences>

    /** BbolApp.onCreate에서 한 번 호출 */
    fun init(context: Context) {
        store = context.applicationContext.authDataStore
    }

    val isLoggedIn: Flow<Boolean> get() = store.data.map { it[ACCESS] != null }

    suspend fun accessToken(): String? = store.data.first()[ACCESS]

    suspend fun refreshToken(): String? = store.data.first()[REFRESH]

    suspend fun save(accessToken: String, refreshToken: String) {
        store.edit {
            it[ACCESS] = accessToken
            it[REFRESH] = refreshToken
        }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }
}
