package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.DECODE_ERROR
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.ui.mission.MISSION_BONUS_POINT
import com.bbolbbol.app.ui.mission.missionDeadlineAfter

// [도착 완료]를 눌렀는데 서버가 거절했을 때, 그 거절이 무엇인지와 이미 된 인증을 되살리는 규칙 (MapViewModel.checkIn이 씀).
//
// 되살리기가 필요한 까닭: 느린 와이파이에서 [도착 완료]를 누르면 서버는 인증과 점수를 저장했는데 응답이 앱에 닿지 않을 수 있음 ("인터넷 연결을 확인해 주세요.").
// 다시 누르면 서버는 "오늘은 이미 인증함"(COMPLETION409)이라고만 답해서, 전에는 그 문구만 뜨고 축하 창·[사진 올리기]·임무가 나오지 않았고
// 홈의 진행 중인 퀘스트 줄에도 남았음 (의뢰서를 닫았다 다시 열어야 풀림).
//   1. 이 휴대폰이 그 장소로 [도착 완료]를 보냈는데 응답을 못 받았던 것이면(표시: unansweredAfter, mayRecoverCheckIn)
//      오늘 활동 일지에서 그 인증을 찾아 방금 성공한 인증으로 되살림 (recoveredCheckIn) → 축하 창부터 평소대로 이어 감
//   2. 그런 표시가 없거나(같은 계정의 다른 기기가 한 인증일 수 있음) 되살릴 수 없으면 축하하지 않고
//      상세를 다시 받아 "오늘 인증해 둔 곳"으로 보임 (MapViewModel.showCompletedToday)
// 방금 한 인증인지는 이 휴대폰이 보낸 요청의 결과로만 가림. 휴대폰 시계와 서버가 적은 인증 시각은 견주지 않음 (두 시계가 어긋나 있을 수 있음)

/** 서버가 "오늘은 이미 인증함"이라고 거절한 것인지 (COMPLETION409). 하루에 한 장소는 한 번만 인증할 수 있음 */
internal fun alreadyCheckedIn(e: Throwable?): Boolean = (e as? ApiException)?.code == "COMPLETION409"

/**
 * 서버가 "없는 장소"라고 거절한 것인지 (PLACE404: 행사 기간이 끝났거나 내려간 장소).
 * 도착 인증이 이렇게 거절되면 상세를 못 받았을 때와 같이 처리함 (MapViewModel.detailFailure: 진행 중이면 빼고 그 안내)
 */
internal fun placeNotFound(e: Throwable?): Boolean = (e as? ApiException)?.code == "PLACE404"

/**
 * [도착 완료]를 보냈는데 응답을 못 받고 끝난 것인지: 서버가 인증을 저장했는지 앱이 모르는 실패.
 *   NETWORK = 인터넷이 끊겼거나 응답을 기다리다 시간이 넘음 (요청은 서버에 닿았을 수 있음)
 *   DECODE  = 성공 응답(2xx)이 왔는데 본문을 못 읽음 (서버는 저장했음)
 * 서버가 이유를 대며 거절한 것(반경 밖 등)과 요청을 보내지도 못한 것(내 위치를 못 찾음)은 아님
 */
internal fun checkInUnanswered(e: Throwable?): Boolean = (e as? ApiException)?.code.let { it == "NETWORK" || it == DECODE_ERROR }

/**
 * "[도착 완료]를 보냈는데 응답을 못 받은 장소" 표시(MapViewModel.unansweredCheckIn)를 방금 끝난 [도착 완료]의 결과로 바꿈.
 *   marked  = 지금 표시된 장소. 없으면 null
 *   placeId = 방금 [도착 완료]를 보낸 장소
 *   result  = 그 결과 (되살리기를 했으면 되살린 뒤의 결과)
 * 응답을 못 받았으면 그 장소를 표시하고, 성공했으면(되살린 것 포함) 그 장소의 표시를 지움. 그 밖의 실패는 그대로 둠:
 * 앞서 보낸 요청이 저장됐는지는 여전히 모름. 의뢰서를 새로 열 때도 지움 (MapViewModel.selectPlace, openPlace: 새로 받은 상세가 인증됐는지 알려 줌)
 */
internal fun unansweredAfter(marked: Long?, placeId: Long, result: Result<*>): Long? = when {
    checkInUnanswered(result.exceptionOrNull()) -> placeId
    result.isSuccess && marked == placeId -> null
    else -> marked
}

/**
 * 서버가 "오늘은 이미 인증함"(COMPLETION409)이라고 거절했을 때, 그 인증을 방금 한 것으로 되살려 축하해도 되는지.
 * 이 휴대폰이 그 장소로 [도착 완료]를 보냈는데 응답을 못 받았을 때만 (marked == placeId): 그 요청이 서버에는 저장된 것.
 * 표시가 없으면 같은 계정의 다른 기기가 한 인증일 수 있어서 되살리지 않음 (축하 없이 상세만 다시 받음)
 */
internal fun mayRecoverCheckIn(marked: Long?, placeId: Long, e: Throwable?): Boolean = alreadyCheckedIn(e) && marked == placeId

/**
 * 이 의뢰서에 그 장소의 도착 인증 결과가 이미 들어가 있는지 (방금 성공했거나 되살림).
 * 들어가 있으면 그 뒤에 도착한 [도착 완료]의 결과는 버림 (MapViewModel.checkIn): 인증한 뒤에는 [도착 완료]를 다시 누를 수 없어서,
 * 뒤에 오는 결과는 앞서 보내 둔 요청의 것뿐임 (응답을 기다리는 동안 의뢰서를 닫았다 다시 열고 한 번 더 누름).
 *   - 같은 인증의 성공이 한 번 더 옴 → 다시 받아들이면 축하 창, 인증 횟수 +1, 한줄평 초안, 새 칭호, 아이콘이 한 번 더 됨
 *   - "오늘은 이미 인증함" 같은 거절이 옴 → 다시 받아들이면 떠 있는 축하 창과 [사진 올리기]가 지워짐
 */
internal fun MapUiState.holdsCheckIn(placeId: Long): Boolean = checkIn?.placeId == placeId

/**
 * 서버가 "오늘은 이미 인증함"(COMPLETION409)이라고 거절한 도착 인증을, 오늘 활동 일지에 남은 그 인증으로 되살림.
 * 이 휴대폰이 보냈다가 응답을 못 받은 인증일 때만 부름 (mayRecoverCheckIn).
 * 되살린 값은 방금 성공한 인증(POST /places/{id}/complete의 응답)과 똑같이 쓰임: 축하 창, [사진 올리기], 임무 마감, 한줄평 초안, 카드 공유.
 *   before = 거절 전에 받아 둔 이 장소의 상세 = 그 인증을 하기 전의 값 (첫 방문인지, 받을 점수, 사진 보너스가 있는지)
 *   log    = 오늘 활동 일지 (GET users/me/completions, 오늘 하루)
 * 활동 일지에 없는 값은 before와 서버 규칙(CompletionPolicy)으로 채움:
 *   첫 방문인지     = 인증 전에 온 적이 없었는지 (visitedBefore)
 *   사진 보너스     = 인증 전 상세에 보너스가 있다고 돼 있었으면 PHOTO_BONUS_POINT (서버: 첫 방문만 50점)
 *   임무 보너스     = MISSION_BONUS_POINT, 마감은 서버가 적은 인증 시각 + 1시간
 *                    (오늘 인증해 둔 곳을 다시 열 때와 같은 규칙. ui/mission/QuestMission.kt의 missionReward)
 *   누적 점수       = 모름(0). 화면에 쓰는 곳이 없고, MapViewModel.checkIn이 따로 받아 채움
 * 되살리지 않고 null을 돌려주는 경우 (→ 상세를 다시 받아 "오늘 인증해 둔 곳"으로 조용히 보임):
 *   - 받아 둔 상세가 인증 전의 값이 아님 (이미 "오늘 인증함"으로 돼 있음)
 *   - 일지에 이 장소의 오늘 인증이 없음
 *   - 사진이 이미 올라가 있음: 다른 기기에서 끝낸 인증. 점수에 보너스가 섞여 있고 더 할 일도 없음
 *   - 받은 점수가 인증 전 상세의 "지금 인증하면 받을 점수"와 다름: 상세가 그 인증 전의 값이 아님 (서버는 둘을 같은 규칙으로 셈)
 *   - 인증 시각을 못 읽음: 임무 보너스 마감을 채울 수 없음
 */
internal fun recoveredCheckIn(before: PlaceDetail, log: List<CompletionLogItem>): CompletionResponse? {
    if (before.isCompleted) return null
    val item = log.firstOrNull { it.placeId == before.placeId } ?: return null
    if (item.photoUrl != null || item.earnedPoint != before.expectedPoint) return null
    val deadline = missionDeadlineAfter(item.completedAt) ?: return null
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
