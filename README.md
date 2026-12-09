# 뽈뽈(BbolBbol) Android

종로구 장소를 퀘스트로 방문하고 인증하는 앱 **뽈뽈**의 Android 앱입니다. (Kotlin + Jetpack Compose)

## 실행하기

1. Android Studio로 이 폴더를 엽니다 (Gradle 동기화는 자동으로 됨).
2. 카카오 키를 넣습니다 (지도에 필요, 처음 한 번만).
   - `local.properties`에 `KAKAO_NATIVE_APP_KEY=팀원에게_받은_네이티브_앱_키` 한 줄을 추가합니다. 이 파일은 git에 올라가지 않습니다.
   - 내 PC의 키 해시를 카카오 디벨로퍼스 앱의 Android 플랫폼에 등록합니다. 등록하지 않으면 지도 화면에 401 오류가 뜹니다.
     ```bash
     keytool -exportcert -alias androiddebugkey -keystore ~/.android/debug.keystore -storepass android -keypass android | openssl sha1 -binary | openssl base64
     ```
   - 카카오 로그인도 같은 키를 씁니다. 카카오 디벨로퍼스에서 제품 설정 > 카카오 로그인 > 사용 설정을 ON으로 해 두어야 합니다(꺼져 있으면 KOE004).
   - 로컬 서버(local 프로파일)는 실제 카카오 토큰을 받지 않고 가짜 토큰만 받습니다. 카카오 설정 없이 카카오 로그인을 테스트하려면 'local.properties'에 아래 줄을 추가하고 Gradle Sync 합니다. 디버그 빌드에서만 쓰입니다.
     ```
      # 형식: DEV-KAKAO|카카오ID|이메일(비우면 이메일 없음)|카카오 닉네임
      KAKAO_DEV_TOKEN=DEV-KAKAO|1001|kakao1@example.com|bbolTester
     ```
   - 카카오ID를 바꾸면 새 사용자로 가입됩니다. DEV-KAKAO-EXPIRED는 KAKAO401, DEV-KAKAO-DOWN은 KAKAO502를 확인할 때 씁니다. 실제 카카오로 테스트할 때는 이 줄을 지우거나 #으로 주석 처리하고, 서버도 local이 아닌 프로파일로 띄웁니다.

3. 서버를 내 PC에서 띄웁니다 ([Bbol-Bbol/server](https://github.com/Bbol-Bbol/server) README 참고).
4. 에뮬레이터에서 ▶ 실행. 에뮬레이터는 `10.0.2.2:8080`으로 내 PC의 서버에 접속합니다.
   - 실제 폰이나 다른 서버에 붙일 때는 `local.properties`에 `SERVER_URL=주소` 한 줄을 추가하고 다시 빌드합니다. 이 줄을 지우면 에뮬레이터용 주소로 돌아갑니다.
   - 실제 폰에서 내 PC의 서버에 붙일 때: `SERVER_URL=http://PC의_와이파이_IP:8080`. 폰과 PC가 같은 와이파이에 연결돼 있어야 합니다.
     PC의 와이파이 IP는 Mac은 `ipconfig getifaddr en0`, Windows는 `ipconfig`의 IPv4 주소로 확인합니다.
   - 실서버(AWS)에 붙이려면 `SERVER_URL`을 바꾸지 말고 아래 "빌드 종류"의 `demo`를 고릅니다.
5. 에뮬레이터의 내 위치를 종로구로 맞춥니다. 에뮬레이터 옆 메뉴의 ⋮ > Location에서 경복궁 근처를 찍고 Set Location.
   기본 위치는 미국이라서, 그대로 두면 지도가 미국에서 열리고 주변에 장소가 하나도 없습니다 (지도는 종로구 밖에 있어도 내 위치에서 시작합니다).

## 빌드 종류: debug와 demo

GitHub에서 받은 코드 그대로 두 가지 중 하나를 골라 빌드합니다.

| 빌드 종류 | 접속하는 서버 | 쓰는 때 |
| --- | --- | --- |
| `debug` | `local.properties`의 `SERVER_URL`(없으면 에뮬레이터의 내 PC 서버 `10.0.2.2:8080`) | 평소 개발. 내 PC에서 서버를 띄워 씁니다 |
| `demo` | 실서버 `https://54-180-70-224.sslip.io` (AWS) | 시연, 제출용 APK, 서버 없이 앱만 확인할 때 |

- **Android Studio**: View > Tool Windows > Build Variants에서 `app`의 Active Build Variant를 `debug` 또는 `demo`로 고르고 ▶ 실행합니다.
- **명령**: `./gradlew installDebug` / `./gradlew installDemo` (폰에 바로 설치). APK 파일만 만들 때는 `./gradlew assembleDemo`이고 결과는 `app/build/outputs/apk/demo/app-demo.apk`입니다.
- `demo`는 `local.properties`의 `SERVER_URL`과 `KAKAO_DEV_TOKEN`을 쓰지 않습니다(실서버와 진짜 카카오 로그인). `KAKAO_NATIVE_APP_KEY`는 그대로 필요합니다.
- `demo`는 Logcat에 요청 내용을 출력하지 않습니다(로그인 비밀번호가 찍히지 않게).
- 두 빌드는 앱 ID가 같아서 한 폰에 하나만 깔립니다. 바꿔 깔면 서버가 바뀌므로 다시 로그인합니다.
- 실서버에서 카카오 로그인을 하려면 빌드한 PC의 키 해시가 카카오 디벨로퍼스에 등록돼 있어야 합니다(위 2번). 이메일 로그인은 등록 없이 됩니다.
- `release`는 서명 설정이 없어 쓰지 않습니다.

## 폴더 구조

```
app/src/main/java/com/bbolbbol/app/
├── BbolApp.kt, MainActivity.kt   앱 시작점
├── data/
│   ├── ApiService.kt   API 목록 + 요청/응답 모델 (명세서 보고 여기에 추가)
│   ├── Network.kt      Retrofit 설정, 토큰 자동 첨부·재발급, apiCall { } 에러 처리
│   ├── TokenStore.kt   로그인 토큰 저장 (DataStore)
│   └── QuestStore.kt   수락해서 진행 중인 퀘스트 저장 (기기에만 저장)
└── ui/
    ├── AppNavHost.kt   화면 주소(Route)와 하단 탭
    ├── login/          ← 화면 만드는 예시 (UiState + ViewModel + Screen)
    ├── onboarding/, mypage/      김세원
    └── map/, ranking/            강성준
```

## 새 화면 만드는 순서

1. `ApiService.kt`에 API 함수와 모델 추가
2. `ui/xxx/XxxScreen.kt`에 `login/LoginScreen.kt`처럼 UiState, ViewModel, Screen 작성
3. `AppNavHost.kt`의 `Route`에 추가하고 `NavHost`에 `composable<Route.Xxx>` 등록

## 협업 규칙

- 브랜치: `main`에서 `feature/기능이름` 브랜치를 만들어 작업하고 PR로 합칩니다.
- 커밋: 노션 커밋 컨벤션 `[타입] 작업 내용` (예: `[Feat] 카카오 로그인 기능 개발`, 타입은 Feat, Fix, Refactor, Docs, Test, Chore, Design)
