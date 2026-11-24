package com.bbolbbol.app

import android.app.Application
import com.bbolbbol.app.data.TokenStore
import com.kakao.vectormap.KakaoMapSdk

class BbolApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TokenStore.init(this)
        KakaoMapSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
    }
}
