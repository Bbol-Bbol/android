package com.bbolbbol.app.ui.mission

import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.data.PointHistoryItem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

// ======================================================================
// 퀘스트 의뢰서(ui/map/QuestScroll.kt)에 붙는 장소 임무의 상태와 문구 규칙. 화면 없이 테스트함 (QuestMissionTest)
//
//   목표 둘째 줄   "사진 남기기" 대신 오늘의 임무 문장. 체크는 전처럼 사진을 올렸는지로 정함
//   둘째 줄의 점수  줄 오른쪽 끝 "+80점". 판정하는 임무일 때만 사진 + 임무 보너스 합계가 되고, 임무를 모르는 옛 서버면 사진 보너스 "+50점" 그대로
//                  (12-10까지는 목표 줄 아래 분홍 보상 칸 [첫 방문 300점] [사진 임무 +80점]에 있던 값. 아래 주석의 "임무 칸"은 이 임무 점수 자리를 가리킴)
//   [사진 올리기]  카메라 → "뽈뽈이 사진을 보는 중…" → 결과 창
//                    통과      "뽈뽈이 음료를 찾았어요!"  [올리기]                  → 임무 통과로 올림
//                    불통과    "뽈뽈이 음료를 못 찾았어요" [다시 찍기] [그냥 올리기]  → 그냥 올리면 임무 불통과로 올림
//                    판정 못 함 "사진을 확인하지 못했어요" [잠시 뒤 다시] [그냥 올리기] → 그냥 올리면 임무 없이 올림.
//                              저절로 올리지는 않음: 사진은 인증 하나에 한 번만 올릴 수 있어서, 올려 버리면 그 인증의 임무 기회가 사라짐
//                  판정 없는 임무("사진 주제")는 결과 창 없이 전처럼 바로 올림
//   올린 뒤        서버가 임무 보너스를 줬으면 "임무 완료" 도장과 +30점. 통과했는데 0점이면 시간이 지나 보너스가 없다고 알림
//
// 임무 보너스는 인증하고 1시간 안에 올린 사진에만 줌 (첫 방문·재방문 모두). 마감은 서버가 정하고, 앱은 보여 주기만 함
// ======================================================================

/** 판정 결과 창에 띄울 것: 어느 임무를 어떻게 판정했는지 */
data class MissionResult(val mission: PlaceMission, val verdict: MissionVerdict)

/**
 * 의뢰서에 붙는 임무의 상태 (MapUiState.mission). 장소 시트를 닫거나 다른 장소를 열면 비움.
 *   current  = 이 장소의 오늘 임무. 장소 상세를 받으면 정해짐 (카테고리를 알아야 해서)
 *   deadline = 임무 보너스 마감(인증 + 1시간, 한국 시간). 이 시트에서 방금 인증했으면 서버가 준 값,
 *              오늘 인증해 둔 장소를 다시 열었으면 활동 일지의 인증 시각 + 1시간. 모르면 null
 *   judging  = 찍은 사진을 보는 중. [사진 올리기]가 "뽈뽈이 사진을 보는 중…"으로 바뀜
 *   result   = 판정 결과 창. null이면 닫힘
 *   reported = 이 시트에서 올린 사진과 함께 서버에 전한 임무 결과. 임무 없이 올렸으면 null
 */
data class MissionUi(
    val current: PlaceMission? = null,
    val deadline: LocalDateTime? = null,
    val judging: Boolean = false,
    val result: MissionResult? = null,
    val reported: MissionReport? = null,
    val earlier: EarlierBonus? = null,
)

/**
 * 오늘 인증해 둔 장소를 다시 열었는데 사진이 이미 올라가 있을 때, 그 인증의 임무 결과와 받은 보너스 (MapViewModel.findPhotoTarget).
 * 다시 열어도 "임무 완료" 도장과 받은 점수를 그대로 보이려고 씀.
 *   mission, passed = 활동 일지 줄의 missionBonusPoint, missionPassed (서버 19부터). 옛 서버면 포인트 내역의 MISSION_BONUS로 mission만 앎
 *   photo = 포인트 내역의 PHOTO_BONUS (활동 일지에는 사진 보너스만 따로 없음). 포인트 내역을 못 받았으면 null(모름)
 */
data class EarlierBonus(val photo: Int?, val mission: Int, val passed: Boolean = false)

/** 다시 연 장소의 보너스: 활동 일지 줄에 임무 칸이 있으면(서버 19) 그 값을, 없으면 포인트 내역에서 찾은 값을 씀 */
internal fun earlierBonus(item: CompletionLogItem, histories: List<PointHistoryItem>?): EarlierBonus {
    val fromHistory = histories?.let { earlierBonus(it, item.completionId) }
    val mission = item.missionBonusPoint ?: fromHistory?.mission ?: 0
    return EarlierBonus(photo = fromHistory?.photo, mission = mission, passed = item.missionPassed == true || mission > 0)
}

// ---------------- 날짜와 시각 (한국 시간) ----------------

private val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")

/** 오늘 날짜. 서버의 "오늘"과 같게 한국 시간 기준 */
internal fun seoulToday(): LocalDate = LocalDate.now(SEOUL)

/** 지금 시각 (한국 시간). 서버가 주는 시각(인증 시각, 임무 마감)과 견줌 */
internal fun seoulNow(): LocalDateTime = LocalDateTime.now(SEOUL)

/** 서버가 준 시각("2026-12-09T14:05:00", 소수 초가 붙기도 함)을 읽음. 비었거나 모양이 다르면 null */
internal fun parseServerTime(text: String?): LocalDateTime? =
    text?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

/** 활동 일지의 인증 시각으로 임무 보너스 마감을 계산함: 인증 + 1시간 (서버 규칙과 같게) */
internal fun missionDeadlineAfter(completedAt: String?): LocalDateTime? = parseServerTime(completedAt)?.plusHours(1)

// ---------------- 임무 칸 (둘째 목표 줄 끝의 임무 점수) ----------------

/** 임무 칸(둘째 목표 줄 끝의 임무 점수)에 보일 것. 숨길 때는 null (missionReward) */
internal sealed interface MissionReward {
    /** 아직 받을 수 있음 → "+30점" */
    data class Open(val point: Int) : MissionReward

    /** 인증한 지 1시간이 지나 받을 수 없음 → "시간 지남" */
    data object Expired : MissionReward

    /** 받음 → "+30점" */
    data class Earned(val point: Int) : MissionReward

    /** 사진은 올렸지만 임무 보너스는 없음 (임무를 통과하지 못했거나 임무 확인 없이 올림) → "보너스 없음" */
    data object Missed : MissionReward
}

/**
 * 임무 칸(둘째 목표 줄 끝의 임무 점수). 숨길 때는 null이고 그 줄에는 사진 보너스만 보임.
 *   done  = 이 시트에서 방금 한 도착 인증 (없으면 null)
 *   photo = 이 시트에서 방금 올린 사진 (없으면 null)
 *   completedToday = 오늘 인증한 장소인지 (PlaceDetail.isCompleted)
 *   now   = 지금 시각 (한국 시간)
 *   photoAlready = 올리려 했더니 이 인증에 사진이 이미 올라가 있었는지 (MapUiState.photoAlready)
 *
 * 숨기는 경우
 *   - 판정 없는 임무("사진 주제")
 *   - 사진이 이미 올라가 있었음(photoAlready): 더 올릴 수 없고, 그때 임무 보너스를 받았는지도 모름
 *   - 임무를 모르는 옛 서버: 방금 한 인증이나 올린 사진의 응답에 missionBonusPoint가 없음(null)
 *   - 오늘 인증해 둔 장소를 다시 열었는데 사진을 올릴 인증이 없음 (이미 올림): 임무를 해냈는지 활동 일지로는 알 수 없음
 * 인증 전에는 서버가 점수를 주지 않아서 정해 둔 값(MISSION_BONUS_POINT)을 보임
 */
internal fun missionReward(
    mission: MissionUi,
    done: CompletionResponse?,
    photo: PhotoUploadResponse?,
    completedToday: Boolean,
    now: LocalDateTime,
    photoAlready: Boolean = false,
): MissionReward? {
    if (mission.current?.judged != true) return null
    // 사진이 이미 올라가 있음: 다시 연 장소면 포인트 내역에서 찾은 임무 보너스를 보임. 모르거나(응답이 끊겨 4091) 0점이면 칸을 숨김
    if (photoAlready) {
        val earlier = mission.earlier ?: return null
        return when {
            earlier.mission > 0 -> MissionReward.Earned(earlier.mission)
            earlier.passed -> MissionReward.Expired // 통과했는데 0점 = 1시간이 지나서 올림
            else -> null
        }
    }
    if (photo != null) {
        val earned = photo.missionBonusPoint ?: return null
        return when {
            earned > 0 -> MissionReward.Earned(earned)
            mission.reported?.passed == true -> MissionReward.Expired // 통과했는데 0점 = 1시간이 지남
            else -> MissionReward.Missed
        }
    }
    val point = when {
        done != null -> done.missionBonusPoint ?: return null
        completedToday && mission.deadline == null -> return null
        else -> MISSION_BONUS_POINT
    }
    if (point <= 0) return null
    val expired = mission.deadline?.let { now.isAfter(it) } == true // 마감 시각 정각까지는 받음 (서버와 같게)
    return if (expired) MissionReward.Expired else MissionReward.Open(point)
}

/** 임무 칸의 글자 (임무 보너스만. 의뢰서는 사진 보너스와 더한 글을 씀: ui/map/QuestScroll.kt의 photoMissionText) */
internal fun MissionReward.text(): String = when (this) {
    is MissionReward.Open -> "+${point}점"
    is MissionReward.Earned -> "+${point}점"
    MissionReward.Expired -> "시간 지남"
    MissionReward.Missed -> "보너스 없음"
}

/** 지금 임무 사진을 올리면 받을 임무 보너스. 받을 수 없으면 0 */
internal fun MissionReward?.openPoint(): Int = (this as? MissionReward.Open)?.point ?: 0

// ---------------- 판정 결과 창 ----------------

/** 결과 창 버튼이 하는 일. UPLOAD = 이 사진을 올림, RETAKE = 카메라를 다시 엶(새로 찍기 전까지 창과 사진은 그대로), LATER = 창만 닫음(사진을 올리지 않음) */
internal enum class MissionDialogAction { UPLOAD, RETAKE, LATER }

internal data class MissionDialogButton(val label: String, val action: MissionDialogAction)

/** 결과 창의 글과 버튼. primary = 오른쪽(주 버튼), secondary = 왼쪽 (없으면 버튼 하나) */
internal data class MissionDialogText(
    val title: String,
    val body: String,
    val primary: MissionDialogButton,
    val secondary: MissionDialogButton? = null,
)

/** 결과 창 맨 아래에 작게 넣는 안내: 올린 사진이 임무 인식을 다듬는 데 쓰일 수 있음 */
internal const val MISSION_PHOTO_NOTICE = "올린 사진은 임무 인식을 더 똑똑하게 만드는 데 쓰일 수 있어요."

/**
 * 판정 결과 창의 글과 버튼.
 *   reward = 지금의 임무 칸 (missionReward). 받을 보너스가 있을 때만 점수를 말하고, 그냥 올리면 못 받는다고 알림
 *   photoBonus = 그냥 올려도 받는 사진 보너스 (첫 방문 50점, 재방문·모름은 0). 있으면 그냥 올려도 받는다고 알림
 *               (12-10 사용자: 실패해도 사진 점수는 받는다는 말이 있어야 [그냥 올리기]를 고를 수 있음).
 *               사진 보너스도 같은 1시간 마감이라 임무 칸이 "시간 지남"이면 말하지 않음
 */
internal fun missionDialogText(result: MissionResult, reward: MissionReward?, photoBonus: Int = 0): MissionDialogText {
    val target = result.mission.target.ifEmpty { "임무 사진" }
    val what = target + objectParticle(target)
    val bonus = reward.openPoint()
    val photo = if (reward == MissionReward.Expired) 0 else photoBonus
    // 그냥 올릴 때 받는 것과 못 받는 것
    val anyway = when {
        photo > 0 && bonus > 0 -> "그냥 올려도 사진 보너스 ${photo}점은 받지만, 임무 보너스 ${bonus}점은 받지 못해요."
        photo > 0 -> "그냥 올려도 사진 보너스 ${photo}점은 받아요."
        bonus > 0 -> "그냥 올리면 임무 보너스는 받지 못해요."
        else -> null
    }
    val upload = MissionDialogButton("그냥 올리기", MissionDialogAction.UPLOAD)
    return when (result.verdict) {
        MissionVerdict.PASSED -> MissionDialogText(
            title = "뽈뽈이 $what 찾았어요!",
            body = when {
                bonus > 0 -> "사진을 올리면 임무 보너스 ${bonus}점을 받아요."
                reward == MissionReward.Expired -> "인증한 지 1시간이 지나서 임무 보너스는 받지 못해요. 사진은 올릴 수 있어요."
                else -> "이 사진을 올릴게요."
            },
            primary = MissionDialogButton("올리기", MissionDialogAction.UPLOAD),
        )
        MissionVerdict.FAILED -> MissionDialogText(
            // 12-09 사용자 결정: 실패를 탓하지 않고 다시 찍기를 권하는 말투. [그냥 올리기]는 남김(기본 모델이 자주 틀려서)
            title = "뽈뽈이 $what 못 찾았어요",
            body = "$what 크게 담아서 다시 한번 찍어 주실래요?" + (anyway?.let { " $it" } ?: ""),
            primary = MissionDialogButton("다시 찍기", MissionDialogAction.RETAKE),
            secondary = upload,
        )
        MissionVerdict.UNKNOWN -> MissionDialogText(
            title = "사진을 확인하지 못했어요",
            body = "잠시 뒤에 다시 찍어 보거나, 임무 확인 없이 올릴 수 있어요." +
                (anyway?.let { " 사진은 한 번만 올릴 수 있어요. $it" } ?: ""),
            primary = MissionDialogButton("잠시 뒤 다시", MissionDialogAction.LATER),
            secondary = upload,
        )
    }
}

/**
 * 결과 창에서 이 사진을 올릴 때 서버에 전할 임무 결과.
 * 통과면 통과로, 불통과인데 그냥 올리면 불통과로 전함. 판정 못 함이면 임무 필드 없이 올림 (null)
 */
internal fun MissionResult.report(): MissionReport? = when (verdict) {
    MissionVerdict.PASSED -> MissionReport(mission.code, passed = true)
    MissionVerdict.FAILED -> MissionReport(mission.code, passed = false)
    MissionVerdict.UNKNOWN -> null
}

// ---------------- 올린 뒤 ----------------

/**
 * "임무 완료" 도장을 찍을지: 이 시트에서 임무를 통과한 사진을 올렸고 서버가 임무를 앎, 또는 다시 연 장소에서 그 인증의 임무 보너스 기록이 있음(earlier).
 * 시간이 지나 보너스를 못 받았어도 임무는 해낸 것이라 도장은 찍음 (보너스가 없다는 것은 글로 알림: photoDoneText)
 */
internal fun missionStamped(photo: PhotoUploadResponse?, reported: MissionReport?, earlier: EarlierBonus? = null): Boolean =
    (photo?.missionBonusPoint != null && reported?.passed == true) || earlier?.passed == true

/** 방금 올린 사진이 임무를 해낸 사진인지. "임무 완료" 도장을 찍는 규칙(missionStamped)과 같아서 의뢰서의 도장과 지도 핀의 점이 어긋나지 않음 */
internal fun PhotoUpload.missionDone(): Boolean = missionStamped(response, reported)

/**
 * 활동 일지 한 줄(방문 하나)이 임무를 해낸 방문인지: 임무를 통과했다고 올렸거나(missionPassed) 임무 보너스를 받음.
 * 다시 연 장소에 "임무 완료" 도장을 찍는 규칙(earlierBonus의 passed)을 그대로 씀. 임무를 모르는 옛 서버는 두 칸이 없어서(null) 늘 false
 */
internal fun passedMission(item: CompletionLogItem): Boolean = earlierBonus(item, histories = null).passed

/** 활동 일지 줄들에서 임무를 해낸 방문의 장소를 고름. 지도는 오늘 줄로 핀의 보라 점을 정함 (data/MissionDoneStore.kt, ui/map/MapPin.kt) */
internal fun missionPassedPlaces(completions: List<CompletionLogItem>): Set<Long> =
    completions.filter(::passedMission).map { it.placeId }.toSet()

/**
 * 사진을 올린 뒤 [사진 올리기] 자리에 보이는 글.
 *   "사진 보너스 50점과 임무 보너스 30점을 받아서 모두 1380점이 됐어요."  둘 다 받음
 *   "사진 보너스 50점을 받아서 모두 1350점이 됐어요."                     사진 보너스만 (임무 불통과, 임무 없이 올림, 옛 서버)
 *   "임무 보너스 30점을 받아서 모두 1180점이 됐어요."                     재방문에서 임무를 해냄
 *   "사진을 올렸어요."                                                   받은 보너스가 없음
 * 임무를 통과했는데 서버가 0점을 줬으면(인증한 지 1시간이 지남) 뒤에 "임무 완료! (시간이 지나 보너스 없음)"을 붙임
 */
internal fun photoDoneText(photo: PhotoUploadResponse, reported: MissionReport?): String {
    val missionPoint = photo.missionBonusPoint ?: 0
    val bonuses = listOfNotNull(
        if (photo.bonusPoint > 0) "사진 보너스 ${photo.bonusPoint}점" else null,
        if (missionPoint > 0) "임무 보너스 ${missionPoint}점" else null,
    )
    val uploaded = if (bonuses.isEmpty()) "사진을 올렸어요." else "${bonuses.joinToString("과 ")}을 받아서 모두 ${photo.totalPoint}점이 됐어요."
    val late = missionStamped(photo, reported) && missionPoint == 0
    return if (late) "$uploaded 임무 완료! (시간이 지나 보너스 없음)" else uploaded
}

/**
 * 포인트 내역에서 한 인증(completionId)으로 받은 사진 보너스(PHOTO_BONUS)와 임무 보너스(MISSION_BONUS)를 찾음.
 * 사진을 올린 기록이 내역에 없으면(아직 안 보임) 0점으로 봄
 */
internal fun earlierBonus(histories: List<PointHistoryItem>, completionId: Long): EarlierBonus {
    val mine = histories.filter { it.completionId == completionId }
    val mission = mine.filter { it.type == "MISSION_BONUS" }.sumOf { it.point }
    return EarlierBonus(photo = mine.filter { it.type == "PHOTO_BONUS" }.sumOf { it.point }, mission = mission, passed = mission > 0)
}
