package com.bbolbbol.app.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// ======================================================================
// 색 (Theme.kt에서 분리)
//
// 뽈뽈 디자인 ("구름 파스텔"): 하늘색 바탕 + 흰 카드 + 라벤더, 포인트는 젤리 핑크.
// 화면에서는 색을 직접 적지 말고 MaterialTheme.colorScheme에서 꺼내 씀.
// 그래야 이 파일만 고쳐도 모든 화면이 같이 바뀜.
// BbolColors는 Theme.kt의 BbolTheme이 MaterialTheme에 넣어 줌
// ======================================================================

/** 시작 화면의 하늘색. 그 밖의 화면 바탕은 colorScheme.background */
val BbolSky = Color(0xFFCFE2FF)

/** 프로필 동그라미 등에 번갈아 쓰는 파스텔 색 */
val BbolPastels = listOf(Color(0xFFDCEAFF), Color(0xFFFFE9A8), Color(0xFFFFE6ED), Color(0xFFDDF3E2))

/** 랭킹 시상대의 메달 색: 금, 은, 동 (1~3위 순서). 금색은 왕관에도 씀 */
val MedalColors = listOf(Color(0xFFFFC94D), Color(0xFFD5D9E6), Color(0xFFF0B48A))

/** 왕관의 띠와 구슬. 금색보다 조금 진함 */
val CrownShade = Color(0xFFF2AE1C)

/** 장소 카테고리별 색 (지도 마커, 지도 위 카테고리 버튼). 키 = 카테고리 코드(GET place-categories의 code) */
internal val CategoryColors = mapOf(
    "HERITAGE" to Color(0xFFE8963A), // 유적지: 주황
    "MUSEUM" to Color(0xFF8E7CF8), // 박물관: 라벤더
    "PARK" to Color(0xFF4CB782), // 공원: 초록
    "CAFE" to Color(0xFFB07A56), // 카페: 커피색
    "LIBRARY" to Color(0xFF4A9FE0), // 도서관: 하늘색
    "MOVIE" to Color(0xFFE5607A), // 영화관: 빨강
    "SHOPPING" to Color(0xFFEF7FB5), // 쇼핑센터: 분홍
    "STUDY_CAFE" to Color(0xFF3FB8B0), // 스터디카페: 청록
)

/** 카테고리의 색. 표에 없는 코드(서버에 새로 생긴 카테고리)는 라벤더 */
fun categoryColor(code: String): Color = CategoryColors[code] ?: Color(0xFF8E7CF8)

/** 기본 글자색 (진한 남보라). 아래 색표의 onBackground, onSurface */
private val Ink = Color(0xFF2A2550)

/** 젤리 핑크. 마스코트 발바닥 젤리(Paw.kt의 PawMascot)에서 씀. 같은 패키지에서만 쓰게 internal */
internal val Jelly = Color(0xFFFF9DB5)

/** Material 색 역할에 뽈뽈 색을 연결한 색표. Theme.kt의 BbolTheme에서만 씀 */
internal val BbolColors = lightColorScheme(
    primary = Color(0xFF6753E0), // 흰 글자와 하늘색 바탕 위 보라 글자 모두 대비 4.5:1 이상
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E3FF),
    onPrimaryContainer = Color(0xFF3A2A9B),
    // secondary는 primary와 같게 둠. 아래 탭의 고른 칸, FilledTonalButton이 secondaryContainer를 씀
    secondary = Color(0xFF6753E0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E3FF),
    onSecondaryContainer = Color(0xFF3A2A9B),
    // tertiary = 젤리 핑크 (뽈뽈 추천, 사진 보너스)
    tertiary = Color(0xFFA12B55),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6ED),
    onTertiaryContainer = Color(0xFFA12B55),
    background = Color(0xFFEEF3FF),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF0EDFF),
    onSurfaceVariant = Color(0xFF66628C),
    // 바텀시트, 아래 탭, 떠 있는 버튼은 흰색. 카드 안에서 한 번 더 구분할 때만 연보라
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF7F5FF),
    surfaceContainerHighest = Color(0xFFF0EDFF),
    outline = Color(0xFF8E8AB5),
    outlineVariant = Color(0xFFDAD6F0),
)
