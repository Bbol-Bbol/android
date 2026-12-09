import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// git에 올리지 않고 각자 local.properties에 넣는 값 (README "실행하기" 참고)
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val kakaoNativeAppKey: String = localProperties.getProperty("KAKAO_NATIVE_APP_KEY", "")

// 로컬 서버(FakeKakaoClient) 테스트용 가짜 카카오 토큰. 예) DEV-KAKAO|1001|kakao1@example.com|bbolTester
// 비워 두면(줄이 없으면) 진짜 카카오 SDK로 로그인. 디버그 빌드에서만 쓰임 (KakaoLogin.kt)
val kakaoDevToken: String = localProperties.getProperty("KAKAO_DEV_TOKEN", "")

// 앱이 접속할 서버 주소. 안 적으면 에뮬레이터에서 내 PC의 서버로 접속함 (10.0.2.2 = 에뮬레이터에서 본 PC의 localhost).
// Retrofit은 주소가 /로 끝나지 않으면 앱이 죽어서, 끝의 /는 여기서 맞춰 줌
val serverUrl: String = localProperties.getProperty("SERVER_URL", "").trim()
    .ifEmpty { "http://10.0.2.2:8080" }.trimEnd('/') + "/"

// 실서버 주소(AWS, 시연·제출용). demo 빌드는 local.properties의 SERVER_URL과 상관없이 이 주소로 접속함.
// 도메인이 바뀌면 이 한 줄만 고침
val demoServerUrl = "https://54-180-70-224.sslip.io/"

// 나침반 카드 아래에 센서 값 한 줄(방위, 편각, 정확도, 자기장 세기)을 보일지. COMPASS_DEBUG=true라고 적었을 때만 보임 (기본은 안 보임).
// 시연용 APK도 디버그 빌드라서 BuildConfig.DEBUG만으로는 발표 화면에 나옴. 디버그 빌드에서만 쓰임 (QuestCompass.kt)
val compassDebug: Boolean = localProperties.getProperty("COMPASS_DEBUG", "").trim() == "true"

android {
    namespace = "com.bbolbbol.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // 카카오 디벨로퍼스에 등록할 패키지명
        applicationId = "com.bbolbbol.app"
        minSdk = 26
        // 37로 올리면 Android 17에서 내 PC 서버(10.0.2.2, 192.168.x.x) 접속이 막힘.
        // 올리려면 ACCESS_LOCAL_NETWORK 권한을 선언하고 실행 중에 허용받아야 함
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoNativeAppKey\"")
        buildConfigField("String", "KAKAO_DEV_TOKEN", "\"$kakaoDevToken\"")
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        buildConfigField("boolean", "COMPASS_DEBUG", "$compassDebug")
        manifestPlaceholders["KAKAO_NATIVE_APP_KEY"] = kakaoNativeAppKey
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
        // 빌드 종류는 둘 중 하나를 골라 씀 (README "빌드 종류: debug와 demo")
        // - debug: 개발용. local.properties의 SERVER_URL(없으면 에뮬레이터의 내 PC 서버)로 접속
        // - demo: 시연·제출용. 실서버(demoServerUrl)로 접속
        create("demo") {
            initWith(getByName("debug"))
            // 디버그 키로 서명: 카카오에 등록한 키 해시가 debug와 같고, debug 앱 위에 덮어 깔 수 있음
            signingConfig = signingConfigs.getByName("debug")
            // BuildConfig.DEBUG=false: Logcat 요청 본문 출력(로그인 비밀번호 포함, Network.kt)과
            // 가짜 카카오 토큰(KakaoLogin.kt)을 끔
            isDebuggable = false
            buildConfigField("String", "SERVER_URL", "\"$demoServerUrl\"")
            buildConfigField("String", "KAKAO_DEV_TOKEN", "\"\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // 뽈뽈 전용 인식 모델(assets/ml/mission_model.tflite)은 압축하지 않고 넣음. ML Kit이 APK 안의 파일을 그대로 열어 읽어서, 압축돼 있으면 못 읽음.
        // 지금 AGP는 적지 않아도 .tflite를 압축하지 않지만 분명히 적어 둠. 점 없이 "tflite"라고 적으면 이름이 _tflite로 끝나는
        // ML Kit 기본 모델까지 압축이 풀려서 APK가 1MB쯤 더 커짐
        noCompress += ".tflite"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kakao.map)
    implementation(libs.kakao.user)
    implementation(libs.play.services.location)
    // 19단계 장소 임무: 사진 인식(ML Kit, 기기 안 번들 모델). 맞춤판은 뽈뽈 전용 모델(assets/ml/mission_model.tflite)을 부르는 데 씀
    implementation(libs.mlkit.image.labeling)
    implementation(libs.mlkit.image.labeling.custom)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
