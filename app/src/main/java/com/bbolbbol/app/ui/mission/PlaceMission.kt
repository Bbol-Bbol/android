package com.bbolbbol.app.ui.mission

import java.time.LocalDate

// ======================================================================
// 장소 임무: 장소마다, 날마다 다른 사진 임무.
//
//   의뢰서(ui/map/QuestScroll.kt)의 목표 둘째 줄이 "사진 남기기" 대신 임무 문장("음료 한 잔 찍기")이 되고,
//   찍은 사진을 휴대폰 안의 이미지 인식(ML Kit)으로 확인해서 통과하면 임무 보너스를 받음.
//   판정은 관문이 아니라 보너스: 못 찾아도 사진은 올라가고 사진 보너스는 그대로임.
//
//   임무 목록과 판정 규칙은 앱에 있음. 서버는 임무 코드의 형식만 확인하고 결과를 믿고 기록함
//   (규칙을 바꿀 때 서버를 다시 배포하지 않아도 됨. 대신 앱을 고치면 속일 수 있어서 보너스가 작음)
//
//   PlaceMission.kt    임무 목록과 오늘의 임무 고르기 (이 파일)
//   MissionJudge.kt    모델이 붙인 이름표로 통과 여부를 정하는 규칙
//   MissionLabeler.kt  사진에 이름표를 붙이는 모델 부르기 (ML Kit 기본 모델과 뽈뽈 전용 모델)
//   MissionUpload.kt   사진을 임무 결과와 함께 올리기
//   QuestMission.kt    의뢰서에 붙는 임무의 상태와 문구 규칙 (MapUiState.mission)
//   MissionViews.kt    판정 결과 창과 "임무 완료" 도장
// ======================================================================

/** 임무 보너스 점수. 인증 전에는 서버가 주지 않아서 정해 둔 값을 그대로 씀 (사진 보너스의 PHOTO_BONUS_POINT와 같은 방식) */
internal const val MISSION_BONUS_POINT = 30

/**
 * 사진 임무 하나.
 *   code      = 서버에 보내는 임무 코드 (영문 대문자·숫자·밑줄 1~40자). 서버는 형식만 확인하고 기록함
 *   goal      = 의뢰서 목표 둘째 줄에 쓰는 문장. 예: "음료 한 잔 찍기"
 *   target    = 사진에서 찾는 것. 결과 창 문구에 씀. 예: "음료" → "뽈뽈이 음료를 찾았어요!"
 *   labels    = 통과로 인정하는 기본 모델 이름표 (소문자). 하나라도 threshold 이상이면 통과.
 *               비어 있으면 기본 모델로는 판정하지 않음
 *   threshold = 통과로 볼 최소 확신도
 * 뽈뽈 전용 모델로도 판정하는 임무와 그 분류는 MissionLabeler.kt의 CUSTOM_MISSION_CLASSES에 따로 적음 (임무 코드로 이음)
 */
data class PlaceMission(
    val code: String,
    val goal: String,
    val target: String = "",
    val labels: Set<String> = emptySet(),
    val threshold: Float = DEFAULT_LABEL_CONFIDENCE,
)

/**
 * 카테고리 코드(GET place-categories의 code) → 그 카테고리의 임무들.
 *
 * 이름표는 ML Kit 기본 모델(번들 17.0.9)의 이름표 목록에 있는 것만 씀 (PlaceMissionTest가 목록과 견줌).
 * 2026-12-09 휴대폰 시험에서 아무 사진에나 붙던 넓은 이름표(Food, Tableware, Poster, Building)는 넣지 않음:
 * 그때 Poster는 음식 사진 15장 중 9장에 붙었고, Building은 실내(스터디카페 휴게실)에도 붙었음.
 *
 * 이름표도 없고 전용 모델의 분류도 이어지지 않은 임무는 "사진 주제"만 줌: 판정 없이 올리고 임무 보너스도 없음.
 *   - 영화관, 쇼핑센터, 행사: 쓸 만한 이름표가 없음
 * 도서관 "책 한 권 찍기"는 기본 모델 목록에 책(Book, Bookcase)이 없어서 이름표를 못 적었고,
 * 뽈뽈 전용 모델의 book 분류로만 판정함 (MissionLabeler.kt의 CUSTOM_MISSION_CLASSES)
 */
private val MISSIONS: Map<String, List<PlaceMission>> = mapOf(
    "CAFE" to listOf(
        PlaceMission("CAFE_DRINK", "음료 한 잔 찍기", "음료", setOf("cup", "coffee", "cappuccino", "saucer")),
        PlaceMission("CAFE_DESSERT", "디저트 찍기", "디저트", setOf("cake", "cookie", "gelato", "bread", "icing")),
    ),
    "PARK" to listOf(PlaceMission("PARK_SKY_TREE", "하늘과 나무 담기", "하늘과 나무", setOf("sky", "forest"))),
    "LIBRARY" to listOf(PlaceMission("LIBRARY_BOOK", "책 한 권 찍기", "책")),
    // 시험: 스터디카페 휴게실 사진에 Desk 0.56, Chair 0.62가 붙었음
    "STUDY_CAFE" to listOf(PlaceMission("STUDY_CAFE_SEAT", "오늘 공부할 자리 찍기", "공부할 자리", setOf("desk", "chair", "computer"))),
    "HERITAGE" to listOf(
        PlaceMission("HERITAGE_ROOF_SKY", "지붕과 하늘 함께 담기", "지붕과 하늘", setOf("sky", "roof", "temple", "palace", "monument", "castle")),
    ),
    // ponytail: 박물관 이름표는 휴대폰으로 시험하지 못함. 전시물이 잘 안 잡히면 여기를 고침
    "MUSEUM" to listOf(PlaceMission("MUSEUM_EXHIBIT", "전시물 하나 찍기", "전시물", setOf("statue", "porcelain"))),
    "MOVIE" to listOf(PlaceMission("MOVIE_POSTER", "오늘 본 영화 포스터 찍기")),
    "SHOPPING" to listOf(PlaceMission("SHOPPING_PICK", "마음에 든 것 하나 찍기")),
    "EVENT" to listOf(PlaceMission("EVENT_SCENE", "행사 현장 담기")),
)

/** 모르는 카테고리(서버에 새로 생긴 카테고리)의 임무. 전처럼 "사진 남기기"이고 판정은 없음 */
internal val DEFAULT_MISSION = PlaceMission("PHOTO_FREE", "사진 남기기")

/** 임무가 있는 카테고리 코드와 그 임무들 (테스트가 목록 전체를 훑을 때 씀) */
internal val missionsByCategory: Map<String, List<PlaceMission>> get() = MISSIONS

/**
 * 그 장소의 그날 임무. 카테고리 안의 임무 중 (placeId, 날짜)로 하나를 고름.
 * 같은 장소도 날마다 임무가 바뀌고(임무가 여럿인 카테고리), 같은 날에는 옆 장소와 임무가 엇갈림.
 * 도착 인증은 하루에 한 번이라 같은 날 안에서는 그 장소의 임무가 같음.
 *   date = 한국 시간 기준 날짜 (서버의 "오늘"과 같게)
 */
internal fun missionFor(category: String, placeId: Long, date: LocalDate): PlaceMission {
    val candidates = MISSIONS[category] ?: return DEFAULT_MISSION
    return candidates[Math.floorMod(placeId + date.toEpochDay(), candidates.size.toLong()).toInt()]
}

/**
 * 사진을 보고 판정하는 임무인지: 기본 모델 이름표가 있거나, 뽈뽈 전용 모델의 분류가 이어져 있음.
 * 아니면 "사진 주제"만 주는 임무라서 판정 없이 올리고, 의뢰서에 임무 점수도 보이지 않음.
 * 이 기기에서 전용 모델을 못 쓰면(MissionLabeler.kt의 customModelBroken) 전용 모델로만 판정하던 임무도 판정 없는 임무가 됨
 */
internal val PlaceMission.judged: Boolean get() = labels.isNotEmpty() || usesCustomModel

/** 목적격 조사. 마지막 글자에 받침이 있으면 "을", 없으면 "를". 한글이 아니면 "를" */
internal fun objectParticle(word: String): String {
    val last = word.lastOrNull() ?: return "를"
    if (last !in '가'..'힣') return "를"
    return if ((last - '가') % 28 == 0) "를" else "을"
}
