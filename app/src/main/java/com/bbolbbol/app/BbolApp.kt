package com.bbolbbol.app

import android.app.Application
import com.bbolbbol.app.data.InterestCourseStore
import com.bbolbbol.app.data.QuestStore
import com.bbolbbol.app.data.TokenStore
import com.kakao.sdk.common.KakaoSdk
import com.kakao.vectormap.KakaoMapSdk
class BbolApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TokenStore.init(this)
        QuestStore.init(this)
        InterestCourseStore.init(this)
        AppIcon.init(this)
        // 키가 비어 있으면 init이 예외를 던져서 앱이 켜지자마자 죽음.
        // 키가 없을 때는 건너뛰고, 지도 탭에서 키를 넣으라는 안내만 보여줌 (MapScreen)
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotBlank()) {
            KakaoMapSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
            // 카카오 로그인 SDK 초기화 (지도와 같은 네이티브 앱 키 사용)
            KakaoSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        }
    }
}
