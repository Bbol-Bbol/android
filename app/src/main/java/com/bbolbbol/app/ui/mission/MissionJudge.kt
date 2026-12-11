package com.bbolbbol.app.ui.mission

// ======================================================================
// 임무 판정 규칙. 모델이 사진에 붙인 이름표를 보고 통과 여부를 정함. 화면도 모델도 쓰지 않아서 단위 테스트로 확인함 (MissionJudgeTest)
//
// 2026-12-09 휴대폰 시험(갤럭시 A13, ML Kit 기본 모델)에서 정한 값:
//   - 확신도 0.6 이상만 인정 (0.5에서는 거의 모든 사진이 통과했음)
//   - 화면을 찍은 사진(Screenshot, Web page)은 통과시키지 않음
//   - 기본 모델은 "흔한 물건이 크게 찍힌 사진"만 잘 알아봄. 테이크아웃 잔은 Musical instrument 0.94로 봤고 Cup은 나오지 않았음
//     → 모델이 붙이지 않은 이름표는 값을 조정해도 살릴 수 없어서, 판정은 보너스로만 쓰고 못 찾아도 사진은 올림
// ======================================================================

/** 모델이 사진에 붙인 이름표 하나. text = 이름(기본 모델은 영어. 예: "Cup"), confidence = 확신도(0~1) */
data class MissionLabel(val text: String, val confidence: Float)

/** 판정 결과. UNKNOWN = 판정 못 함 (모델이 이름표를 하나도 못 붙였거나, 실패했거나, 시간 안에 끝나지 않음) */
enum class MissionVerdict { PASSED, FAILED, UNKNOWN }

/** 기본 모델 이름표를 통과로 볼 최소 확신도 */
internal const val DEFAULT_LABEL_CONFIDENCE = 0.6f

/**
 * 뽈뽈 전용 모델의 분류를 통과로 볼 최소 확신도. 분류가 몇 개뿐이라 아무 사진에나 높게 나오기 쉬워서 더 높게 잡음.
 * 2026-12-10에 학습한 모델은 검증 사진 29장 중 20장을 0.8 이상으로 맞혔고, 0.8 이상으로 틀린 것은 1장(디저트를 book으로 봄)
 */
internal const val CUSTOM_LABEL_CONFIDENCE = 0.8f

/** 화면을 찍은 사진에 붙는 기본 모델 이름표 (소문자). 이 확신도 이상이면 임무를 통과시키지 않음 */
private val SCREEN_LABELS = setOf("screenshot", "web page")
private const val SCREEN_LABEL_CONFIDENCE = 0.6f

/** 화면을 찍은 사진인지: 기본 모델이 화면 이름표를 SCREEN_LABEL_CONFIDENCE 이상으로 붙였음 */
internal fun isScreenPhoto(labels: List<MissionLabel>): Boolean =
    labels.any { it.confidence >= SCREEN_LABEL_CONFIDENCE && it.text.lowercase() in SCREEN_LABELS }

/**
 * 사진의 이름표로 임무를 판정함. 두 모델이 모두 결과를 낸 뒤의 규칙이고, 모델이 실패하거나 늦었을 때는 아래 judgeBoth가 정함.
 *   labels        = 기본 모델이 붙인 이름표. 이름은 대소문자를 가리지 않고 견줌
 *   mission       = 오늘의 임무
 *   customLabels  = 뽈뽈 전용 모델이 붙인 분류. 이 임무에 전용 모델을 쓰지 않으면 null
 *   customClasses = 이 임무로 인정하는 전용 모델 분류 (MissionLabeler.kt의 CUSTOM_MISSION_CLASSES)
 *
 * 규칙
 *   1) 화면을 찍은 사진이면 불통과 (전용 모델이 통과시켜도)
 *   2) 판정할 수 있는 모델이 없으면 판정 못 함: 기본 모델이 이름표를 하나도 못 붙였거나 이 임무에 기본 이름표가 없고,
 *      전용 모델도 결과가 없거나 이 임무에 이어진 분류가 없음
 *   3) 기본 모델(확신도 mission.threshold 이상)과 전용 모델(CUSTOM_LABEL_CONFIDENCE 이상) 중 하나라도 통과면 통과
 *   4) 그 밖에는 불통과
 */
internal fun judge(
    labels: List<MissionLabel>,
    mission: PlaceMission,
    customLabels: List<MissionLabel>? = null,
    customClasses: Set<String> = CUSTOM_MISSION_CLASSES[mission.code].orEmpty(),
): MissionVerdict {
    if (isScreenPhoto(labels)) return MissionVerdict.FAILED
    val byDefault = labels.isNotEmpty() && mission.labels.isNotEmpty()
    val byCustom = !customLabels.isNullOrEmpty() && customClasses.isNotEmpty()
    if (!byDefault && !byCustom) return MissionVerdict.UNKNOWN
    val passedDefault = byDefault && labels.any { it.confidence >= mission.threshold && it.text.lowercase() in mission.labels }
    val passedCustom = byCustom && customLabels.orEmpty().any { it.confidence >= CUSTOM_LABEL_CONFIDENCE && it.text in customClasses }
    return if (passedDefault || passedCustom) MissionVerdict.PASSED else MissionVerdict.FAILED
}

/**
 * 두 모델을 돌린 결과로 임무를 판정함. 모델을 돌리는 쪽(MissionLabeler.kt의 judgeWith, 디버그 빌드의 시험 화면)이 씀.
 *   labels       = 기본 모델의 이름표. 못 받았으면(실패, 시간 초과) null
 *   usesCustom   = 이 임무에 전용 모델도 돌리는지
 *   customLabels = 전용 모델의 분류를 받아 옴. 못 받았으면(실패, 시간 초과) null. 기본 모델만으로 결과가 정해지면 부르지 않음
 *
 * 규칙
 *   1) 기본 모델의 결과가 없으면 판정 못 함. 화면을 찍은 사진인지는 기본 이름표로만 알 수 있어서, 전용 모델만으로는 판정하지 않음
 *   2) 기본 모델만으로 결과가 정해지면 그대로: 전용 모델을 안 쓰는 임무, 기본 모델이 통과시킨 사진, 화면을 찍은 사진
 *   3) 전용 모델의 결과가 없으면 판정 못 함. 전용 모델이 통과시켰을 수도 있어서 불통과로 못 박지 않음
 *      (불통과로 올리면 서버에 임무 실패로 남음. 판정 못 함이면 임무 없이 올림)
 *   4) 그 밖에는 두 결과를 합쳐 판정 (judge)
 */
internal inline fun judgeBoth(
    labels: List<MissionLabel>?,
    mission: PlaceMission,
    usesCustom: Boolean,
    customLabels: () -> List<MissionLabel>?,
): MissionVerdict {
    if (labels == null) return MissionVerdict.UNKNOWN
    val alone = judge(labels, mission)
    if (!usesCustom || alone == MissionVerdict.PASSED || isScreenPhoto(labels)) return alone
    val fromCustom = customLabels() ?: return MissionVerdict.UNKNOWN
    return judge(labels, mission, fromCustom)
}
