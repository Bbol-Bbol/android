package com.bbolbbol.app.ui.map

import com.bbolbbol.app.ui.home.GeoPoint

// ======================================================================
// 의뢰서가 뜰 때 그 장소의 핀을 의뢰서 위쪽 빈 곳으로 올려 보이기 (12-10 사용자 의견으로 더함)
//
//   의뢰서(QuestScroll.kt)는 지도 화면 세로 가운데에 떠서, 목록에서 열어 한가운데로 옮긴 장소의 핀이나 화면 가운데쯤에서 누른 핀을 가림.
//   → 의뢰서가 나타나기 시작할 때 지도를 한 번 옮겨서, 핀이 "지도 위쪽 줄(카테고리 버튼)의 아래 끝"과 "의뢰서 윗막대의 위 끝" 사이 틈에 오게 함.
//     확대 정도와 지도 방향은 그대로 두고 자리만 옮김
//     틈의 위 끝: 위쪽 줄에 떠 있는 것 가운데 [이 지역 재검색] 버튼은 빼고 잼 (까닭은 MapScreen의 centerLifting). 화면 폭을 다 쓰는 안내(위치 권한, 오류)는 넣음
//
//   규칙 (계산은 이 파일, 지도를 옮기는 일은 MapScreen.kt):
//     - 핀 그림이 틈에 온전히 들어갈 때만 옮김. 의뢰서가 길어서 틈이 모자라면 옮기지 않음 (반쯤 가려진 자리로 억지로 옮기지 않음)
//       → 그때는 예전 그대로: 목록에서 열었으면 장소가 화면 한가운데, 핀을 눌러 열었으면 지도가 안 움직임
//     - 핀이 이미 틈 안에 온전히 보이면 옮기지 않음
//     - 한 번 열 때 한 번만: 닫을 때 되돌리지 않고, 열린 채 의뢰서 높이가 바뀌어도(인증 직후, 사진을 올린 뒤) 다시 옮기지 않음
//     - 길잡이 중에 연 의뢰서(길잡이 카드의 [자세히 보기]·[도착 완료], 길잡이 핀을 누름)에는 옮기지 않음: 길잡이가 맞춰 둔 화면을 그대로 둠
//     - 의뢰서의 높이를 모르는 채 뜬 경우(응답을 1.5초 기다리다 먼저 띄움)에도 옮기지 않음: 틈을 알 수 없음
//     - 이 이동은 사용자가 지도를 옮긴 것으로 치지 않음: 이것 때문에 [이 지역 재검색]이 뜨지 않음.
//       "마지막으로 검색한 자리"를 지도와 같이 옮겨 두고(MapViewModel.cameraLifted), 의뢰서가 떠 있는 동안 끝난 이동은 자리를 따지지 않음 (MapScreen.kt의 leftSearchedSpot)
//
//   언제, 어떻게 옮기나:
//     - 지도에서 핀을 눌러 열었을 때: 의뢰서가 나타나기 시작할 때(두 막대가 나타나고 종이가 펼쳐지는 동안) 0.3초에 걸쳐 부드럽게 (PIN_LIFT_MS)
//     - 목록(홈, 퀘스트 뽑기, 연작 퀘스트, 추천, 랭킹)에서 열었을 때: 상세를 받자마자 그 장소를 한가운데로 옮겨 두는 것은 예전 그대로이고(의뢰서 높이를 알기 전),
//       의뢰서가 나타나기 시작할 때 같은 0.3초 이동으로 핀을 틈까지 올림 = 핀을 눌러 열었을 때와 같은 움직임 하나.
//       의뢰서가 먼저 나타나 있었으면(다른 탭에서 넘어와 지도가 늦게 준비됨) 한가운데를 거치지 않고 처음부터 그 자리로 한 번에 옮김
// ======================================================================

/** 의뢰서가 나타나기 시작할 때 핀을 틈까지 올리는 지도 이동의 시간(ms). 막대가 나타나고(0.18초) 종이가 펼쳐지는(0.7초) 동안에 끝남 */
internal const val PIN_LIFT_MS = 300

/**
 * 핀 그림과 틈의 위아래 끝 사이에 남기는 여유(dp). 핀 머리가 위쪽 줄에, 핀 끝이 윗막대에 딱 붙지 않게 하고 좌표를 화면 점으로 바꿀 때의 1px 오차도 덮음.
 * 작게 둠: 화면이 작은 기기에서는 틈이 핀 높이와 비슷해서, 여유를 크게 잡으면 들어갈 핀도 "틈이 모자람"이 됨
 */
internal const val PIN_SLOT_MARGIN_DP = 2f

/**
 * 의뢰서를 연 장소의 핀이 차지하는 높이(dp). 핀은 뾰족한 아래 끝이 장소 좌표에 오고 그림은 그 위로 솟음 (MapPin.kt)
 *   now  = 지금 지도에 그려진 핀 그림의 높이
 *   room = 틈에 잡아 둘 높이: 의뢰서가 떠 있는 동안 이 핀이 가장 커졌을 때의 높이 (liftPin)
 */
internal data class LiftPin(val now: Float, val room: Float)

/**
 * 의뢰서를 연 장소의 핀 높이.
 *   inProgress     = 지금 진행 중인 퀘스트의 핀인지: 1.3배 핀 + "!" 말풍선 (약 74dp). 아니면 보통 핀 (38dp. 오늘 인증한 회색 핀도 같은 크기)
 *   completedToday = 오늘 인증을 마친 곳인지
 * room: 오늘 인증 전인 곳은 의뢰서에서 [퀘스트 수락]을 누르면 그 자리에서 핀이 커지고 말풍선이 붙음 → 진행 중 핀의 높이를 잡아 둠.
 *       오늘 인증한 곳은 더 커질 일이 없어서 지금 높이 그대로
 */
internal fun liftPin(inProgress: Boolean, completedToday: Boolean): LiftPin {
    val now = if (inProgress) IN_PROGRESS_PIN_HEIGHT_DP else PLAIN_PIN_HEIGHT_DP
    return LiftPin(now, room = if (completedToday) now else IN_PROGRESS_PIN_HEIGHT_DP)
}

/**
 * 의뢰서가 뜰 때 핀이 의뢰서 위쪽 틈에 보이게 하려면 핀을 화면에서 세로로 얼마나 옮겨야 하는지(px). 음수 = 위로, 양수 = 아래로.
 * 옮기지 않으면 null: 틈이 모자라거나, 핀이 이미 틈 안에 온전히 보임.
 * 모두 지도 화면의 위 끝에서 잰 px.
 *   slotTop    = 틈의 위 끝: 지도 위쪽 줄(카테고리 버튼, 그 아래에 떠 있는 안내)의 아래 끝. [이 지역 재검색] 버튼은 빼고 잰 값 (MapScreen의 centerLifting)
 *   slotBottom = 틈의 아래 끝: 다 펼쳐진 의뢰서 윗막대의 위 끝 (QuestScroll.kt의 scrollRodTop)
 *   pinHeight  = 지금 핀 그림의 높이 (LiftPin.now)
 *   roomHeight = 틈에 잡아 둘 높이 (LiftPin.room). 지금 핀보다 클 수 있음
 *   pinY       = 지금 핀 끝(장소 좌표)의 화면 세로 자리. 핀 그림은 pinY − pinHeight부터 pinY까지
 *   margin     = 핀 그림과 틈의 위아래 끝 사이에 남길 여유 (PIN_SLOT_MARGIN_DP)
 *
 * 어디에 두나: 잡아 둘 높이(roomHeight)를 틈의 가운데에 놓고, 핀 끝을 그 아래 끝에 맞춤.
 *   → 진행 중인 핀은 말풍선까지 그림 전체가 틈의 가운데에 오고, 보통 핀은 가운데보다 조금 아래에 와서 나중에 말풍선이 붙어도 위쪽 줄에 걸리지 않음.
 *   틈이 지금 핀은 들어가는데 잡아 둘 높이까지는 안 되면, 지금 핀만 틈의 가운데에 둠 (수락해서 핀이 커지면 말풍선이 위쪽 줄에 걸릴 수 있음. 다시 옮기지는 않음)
 */
internal fun pinLift(slotTop: Float, slotBottom: Float, pinHeight: Float, roomHeight: Float, pinY: Float, margin: Float): Float? {
    val top = slotTop + margin
    val bottom = slotBottom - margin
    if (bottom - top < pinHeight) return null // 틈이 모자람 (의뢰서가 화면보다 길어 틈이 없을 때도 여기서 걸림)
    if (pinY - pinHeight >= top && pinY <= bottom) return null // 이미 틈 안에 온전히 보임
    val room = if (roomHeight <= bottom - top) maxOf(roomHeight, pinHeight) else pinHeight
    val tipY = (top + bottom + room) / 2f // room을 틈의 가운데에 놓았을 때 그 아래 끝
    return tipY - pinY
}

/**
 * 이 자리를 위경도로 (latDelta, lngDelta)만큼 옮긴 자리.
 * 의뢰서 때문에 지도를 옮길 때 "마지막으로 검색한 자리"를 지도와 같이 옮기는 데 씀 (MapViewModel.cameraLifted):
 * 같이 옮기면 검색한 자리에서 지도 한가운데까지의 거리가 그대로라서, 의뢰서를 닫은 뒤에도 이 이동 때문에 [이 지역 재검색]이 뜨지 않음 (needsResearch)
 */
internal fun GeoPoint.shifted(latDelta: Double, lngDelta: Double): GeoPoint = GeoPoint(lat + latDelta, lng + lngDelta)
