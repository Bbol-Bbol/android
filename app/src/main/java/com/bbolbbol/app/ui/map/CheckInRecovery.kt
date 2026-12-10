package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.ui.mission.MISSION_BONUS_POINT
import com.bbolbbol.app.ui.mission.missionDeadlineAfter
import java.time.LocalDateTime

// [도착 완료]를 눌렀는데 서버가 거절했을 때, 그 거절이 무엇인지와 이미 된 인증을 되살리는 규칙 (MapViewModel.checkIn이 씀).
//
// 되살리기가 필요한 까닭: 느린 와이파이에서 [도착 완료]를 누르면 서버는 인증과 점수를 저장했는데 응답이 앱에 닿지 않을 수 있음 ("인터넷 연결을 확인해 주세요.").
// 다시 누르면 서버는 "오늘은 이미 인증함"(COMPLETION409)이라고만 답해서, 전에는 그 문구만 뜨고 축하 창·[사진 올리기]·임무가 나오지 않았고
// 홈의 진행 중인 퀘스트 줄에도 남았음 (의뢰서를 닫았다 다시 열어야 풀림).
//   1. 오늘 활동 일지에서 그 인증을 찾아 방금 성공한 인증으로 되살림 (recoveredCheckIn) → 축하 창부터 평소대로 이어 감
//   2. 되살릴 수 없으면(다른 기기에서 사진까지 올린 인증 등) 상세를 다시 받아 "오늘 인증해 둔 곳"으로 보임 (MapViewModel.showCompletedToday)

/** 서버가 "오늘은 이미 인증함"이라고 거절한 것인지 (COMPLETION409). 하루에 한 장소는 한 번만 인증할 수 있음 */
internal fun alreadyCheckedIn(e: Throwable?): Boolean = (e as? ApiException)?.code == "COMPLETION409"

/**
 * 서버가 "없는 장소"라고 거절한 것인지 (PLACE404: 행사 기간이 끝났거나 내려간 장소).
 * 도착 인증이 이렇게 거절되면 상세를 못 받았을 때와 같이 처리함 (MapViewModel.detailFailure: 진행 중이면 빼고 그 안내)
 */
internal fun placeNotFound(e: Throwable?): Boolean = (e as? ApiException)?.code == "PLACE404"

/**
 * 서버가 "오늘은 이미 인증함"(COMPLETION409)이라고 거절한 도착 인증을, 오늘 활동 일지에 남은 그 인증으로 되살림.
 * 되살린 값은 방금 성공한 인증(POST /places/{id}/complete의 응답)과 똑같이 쓰임: 축하 창, [사진 올리기], 임무 마감, 한줄평 초안, 카드 공유.
 *   before = 거절 전에 받아 둔 이 장소의 상세 = 그 인증을 하기 전의 값 (첫 방문인지, 받을 점수, 사진 보너스가 있는지)
 *   log    = 오늘 활동 일지 (GET users/me/completions, 오늘 하루)
 *   now    = 지금 시각 (한국 시간)
 * 활동 일지에 없는 값은 before와 서버 규칙(CompletionPolicy)으로 채움:
 *   첫 방문인지     = 인증 전에 온 적이 없었는지 (visitedBefore)
 *   사진 보너스     = 인증 전 상세에 보너스가 있다고 돼 있었으면 PHOTO_BONUS_POINT (서버: 첫 방문만 50점)
 *   임무 보너스     = MISSION_BONUS_POINT, 마감은 인증 + 1시간 (오늘 인증해 둔 곳을 다시 열 때와 같은 규칙. ui/mission/QuestMission.kt의 missionReward)
 *   누적 점수       = 모름(0). 화면에 쓰는 곳이 없고, MapViewModel.checkIn이 따로 받아 채움
 * 되살리지 않고 null을 돌려주는 경우 (→ 상세를 다시 받아 "오늘 인증해 둔 곳"으로 조용히 보임):
 *   - 받아 둔 상세가 인증 전의 값이 아님 (이미 "오늘 인증함"으로 돼 있음)
 *   - 일지에 이 장소의 오늘 인증이 없음
 *   - 사진이 이미 올라가 있음: 다른 기기에서 끝낸 인증. 점수에 보너스가 섞여 있고 더 할 일도 없음
 *   - 받은 점수가 인증 전 상세의 "지금 인증하면 받을 점수"와 다름: 상세가 그 인증 전의 값이 아님 (서버는 둘을 같은 규칙으로 셈)
 *   - 인증 시각을 못 읽거나, 인증한 지 1시간이 지남: 방금 누른 것이 아니라 한참 전에 (다른 기기에서) 한 인증. 축하할 때가 지났고 보너스도 끝남
 */
internal fun recoveredCheckIn(before: PlaceDetail, log: List<CompletionLogItem>, now: LocalDateTime): CompletionResponse? {
    if (before.isCompleted) return null
    val item = log.firstOrNull { it.placeId == before.placeId } ?: return null
    if (item.photoUrl != null || item.earnedPoint != before.expectedPoint) return null
    val deadline = missionDeadlineAfter(item.completedAt) ?: return null
    if (now.isAfter(deadline)) return null // 마감 시각 정각까지는 받음 (서버와 같게)
    return CompletionResponse(
        completionId = item.completionId,
        placeId = item.placeId,
        isFirstVisit = !before.visitedBefore,
        earnedPoint = item.earnedPoint,
        totalPoint = 0,
        photoBonusPoint = if (before.photoBonusAvailable) PHOTO_BONUS_POINT else 0,
        missionBonusPoint = MISSION_BONUS_POINT,
        missionDeadline = deadline.toString(),
        completedAt = item.completedAt,
    )
}
