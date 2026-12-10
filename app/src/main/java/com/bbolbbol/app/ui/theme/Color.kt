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

/**
 * 마이페이지 "프로필 꾸미기"에서 고를 수 있는 바탕색 8개 (서버에 보내는 "#RRGGBB" 대문자 글자 그대로).
 * 앞 4개는 BbolPastels와 같은 색: 연하늘, 연노랑, 연분홍, 연초록 / 뒤 4개: 연보라, 살구, 민트, 연자주.
 * 서버는 형식(#RRGGBB)만 보고 목록은 앱이 정함
 */
val ProfileColorCodes = listOf("#DCEAFF", "#FFE9A8", "#FFE6ED", "#DDF3E2", "#E8E3FF", "#FFE2CC", "#D6F5F0", "#F3E3FF")

/** 아직 색을 안 골랐을 때(GET /users/me의 profileColor가 null)의 바탕색 = 연하늘. 예전 마이페이지 발바닥과 같은 색 */
const val DEFAULT_PROFILE_COLOR = "#DCEAFF"

/** "#RRGGBB" 한 형식만 받음 (서버 ProfileColorPolicy와 같은 규칙, 대소문자 모두) */
private val PROFILE_COLOR_FORMAT = Regex("^#[0-9A-Fa-f]{6}$")

/** 서버 글자 "#dceaff" / "#DCEAFF" → 색. 형식이 다르거나 null이면 null */
fun parseProfileColor(code: String?): Color? {
    if (code == null || !PROFILE_COLOR_FORMAT.matches(code)) return null
    return Color(0xFF000000 or code.substring(1).toLong(16)) // 앞에 불투명(FF)을 붙인 ARGB
}

/** 프로필 동그라미에 칠할 색. 잘못된 값이나 null이면 기본색(연하늘) */
fun profileColorOf(code: String?): Color = parseProfileColor(code) ?: parseProfileColor(DEFAULT_PROFILE_COLOR)!!

/** 비교용으로 맞춘 글자: "#dceaff" → "#DCEAFF", 잘못된 값이나 null → 기본색 글자. 고른 색 동그라미에 테두리를 그릴 때 씀 */
fun normalizeProfileColor(code: String?): String =
    if (code != null && PROFILE_COLOR_FORMAT.matches(code)) code.uppercase() else DEFAULT_PROFILE_COLOR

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
    "EVENT" to Color(0xFF3048A8), // 행사(기간 한정): 진한 남색
)

/** 카테고리의 색. 표에 없는 코드(서버에 새로 생긴 카테고리)는 라벤더 */
fun categoryColor(code: String): Color = CategoryColors[code] ?: Color(0xFF8E7CF8)

/** 기본 글자색 (진한 남보라). 아래 색표의 onBackground, onSurface */
private val Ink = Color(0xFF2A2550)

/** 젤리 핑크. 마스코트 발바닥 젤리(Paw.kt의 PawMascot)에서 씀. 같은 패키지에서만 쓰게 internal */
internal val Jelly = Color(0xFFFF9DB5)

/** 퀘스트 의뢰서(ui/map/QuestScroll.kt)의 종이. 크림색보다 깔끔하게 흰색 (시안 v10에서도 흰색 유지) */
val QuestPaper = Color(0xFFFFFFFF)

/** 퀘스트 의뢰서 종이 양옆 테두리. 아주 연한 보라 */
val QuestPaperEdge = Color(0xFFE6E1F7)

/** 의뢰서 위아래 손잡이 막대(ScrollRod)의 연보라. 흰 테두리·흰 발바닥과 대비되게 조금 진하게 (시안 v10) */
val QuestRod = Color(0xFFC9BEF7)

/** "퀘스트 의뢰서" 제목 양옆의 연분홍 발바닥 (시안 v10) */
val QuestTitlePaw = Color(0xFFF4A3B8)

/** 의뢰서 목표 칸(GoalRow) 바탕. 흰 종이 위에서 칸이 보이게 연한 보라 (시안 v10) */
val QuestGoalBg = Color(0xFFF1EEFF)

/** 목표 칸의 아직 안 끝낸 점선 동그라미 */
val QuestGoalDash = Color(0xFFA99BE8)

/** 의뢰서의 받은 점수 칸(EarnedBox) 바탕 분홍 (시안 v10의 보상 칸 색. 보상 칸 두 개는 12-10에 목표 줄의 점수로 합쳐 없앰) */
val QuestRewardPink = Color(0xFFFBE8EE)

/** 받은 점수 칸의 점수 글씨. 분홍 바탕 위에서 잘 읽히게 진한 자주 */
val QuestRewardInk = Color(0xFF4A1F2E)

/** 의뢰서의 한줄평 띠와 맨 아래 버튼 줄([카드 공유], [파티 퀘스트], [카카오맵]) 바탕. 흰 종이와 구분되게 아주 연한 보라 (예전에는 보상 칸 바탕도 이 색) */
val QuestRewardBg = Color(0xFFF4F2FF)

/** 퀘스트 의뢰서의 CLEAR 도장 분홍. 젤리 핑크(Jelly)보다 진하게 해서 흰 종이 위에서도 잘 보이게 */
val QuestStamp = Color(0xFFF06A93)

/**
 * 오늘 인증을 마친 곳의 회색. 지도의 완료 핀(ui/map/MapPin.kt)과 의뢰서의 "오늘 완료" 칩(QuestScroll.kt)이 같이 씀.
 * 이 회색 위의 글자는 흰색(대비 2.1:1) 대신 기본 글자색 Ink(6.8:1)로 씀
 */
val QuestDoneGray = Color(0xFFB4B1C8)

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
