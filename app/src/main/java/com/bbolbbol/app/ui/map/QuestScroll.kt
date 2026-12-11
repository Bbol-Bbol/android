package com.bbolbbol.app.ui.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.dropUnlessResumed
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.ui.mission.EarlierBonus
import com.bbolbbol.app.ui.mission.MissionStamp
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.ui.mission.MISSION_PHOTO_NOTICE
import com.bbolbbol.app.ui.mission.MissionReward
import com.bbolbbol.app.ui.mission.judged
import com.bbolbbol.app.ui.mission.missionReward
import com.bbolbbol.app.ui.mission.missionStamped
import com.bbolbbol.app.ui.mission.openPoint
import com.bbolbbol.app.ui.mission.photoDoneText
import com.bbolbbol.app.ui.mission.rememberSeoulNow
import com.bbolbbol.app.ui.mission.seoulNow
import com.bbolbbol.app.ui.mission.text
import com.bbolbbol.app.ui.theme.PawIcon
import com.bbolbbol.app.ui.theme.QuestDoneGray
import com.bbolbbol.app.ui.theme.QuestGoalBg
import com.bbolbbol.app.ui.theme.QuestGoalDash
import com.bbolbbol.app.ui.theme.QuestPaper
import com.bbolbbol.app.ui.theme.QuestPaperEdge
import com.bbolbbol.app.ui.theme.QuestRewardBg
import com.bbolbbol.app.ui.theme.QuestRewardInk
import com.bbolbbol.app.ui.theme.QuestRewardPink
import com.bbolbbol.app.ui.theme.QuestRod
import com.bbolbbol.app.ui.theme.QuestStamp
import com.bbolbbol.app.ui.theme.QuestTitlePaw
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.util.Locale

// ======================================================================
// 퀘스트 의뢰서 (지도에서 핀을 눌렀을 때 뜨는 장소 시트)
//
//   QuestScrollPanel이 지도 화면 한가운데에 띄우는 두루마리 (ModalBottomSheet 대신 써서 아래 탭바를 가리지 않음)
//   위 손잡이 막대(ScrollRod) → 흰 종이(QuestPaper, 위아래 가장자리 반원 물결) → 아래 손잡이 막대
//   다 펼쳐진 크기의 자리를 화면 세로 가운데에 처음부터 잡아 두고, 종이는 그 가운데에서 위아래로 같은 길이만 보임 (paperSpan).
//   위 막대는 보이는 범위의 위 끝을, 아래 막대는 아래 끝을 따라감
//   순서: 핀을 누름 → 맞붙은 막대 두 개가 가운데에서 살짝 커지며 나타남(0.18초) → 종이가 가운데에서 위아래로 펼쳐짐(0.7초, 끝에 살짝 튕김)
//   막대가 나타나기 시작할 때 지도도 한 번 움직여서, 가운데에 뜬 의뢰서에 가려질 그 장소의 핀이 의뢰서 위쪽 틈(카테고리 버튼 줄과 윗막대 사이)으로 올라옴.
//   틈에 핀이 온전히 들어갈 때만 (ScrollPinLift.kt. 틈의 아래 끝은 QuestScrollPanel이 onAppear로 알려 주는 윗막대의 위 끝, scrollRodTop)
//   닫을 때는 거꾸로: 두 막대가 가운데로 모이며 종이를 감고(0.35초) 그 자리에서 흐려지며 사라짐. 지도는 옮겨진 자리에 그대로 둠
//   아래로 끌면 위 막대가 손가락을 따라 내려오고 아래 막대가 같은 만큼 올라와 감김
//   (12-10 사용자 의견으로 바꿈. 그 전에는 화면 아래 끝에서 올라와 위에서 아래로 펼쳐지고, 닫을 때는 위 막대가 아래 막대까지 감아 내렸음)
//   종이 안(가운데 정렬): 분홍 발바닥 사이 "퀘스트 의뢰서" / 장소 이름(크게) / 분류 칩 / [위치 아이콘] 주소 · 거리 (한 줄)
//           / 목표 2줄(연보라 칸, 점선 동그라미, 줄 오른쪽 끝에 그 목표의 점수) / 한줄평 띠(한 줄) / 큰 둥근 버튼 / 사진
//           / 맨 아래 연보라 버튼 한 줄 [카드 공유 | 파티 퀘스트 | 카카오맵] (카드 공유는 방금 인증했을 때만)
//   12-10 "글이 많다"는 의견으로 줄임: 같은 말을 두 번 하던 문장을 빼고, 문장은 칩으로("인증 12"), 버튼 아래 안내 글은 작은 글씨로 (HintText)
//   기간 한정 행사 장소(카테고리 EVENT)면 주소 아래에 기간과 행사 이미지가 붙고, 맨 아래 [카카오맵]이 [행사 정보]가 되고 그 아래 출처가 더 붙음 (QuestEvent.kt)
//   인증하면 분홍 발바닥 "CLEAR" 도장이 종이 오른쪽 위 모서리(제목 줄의 오른쪽)에 비스듬히 찍힘 (ClearStamp). 칩 줄과 주소 줄을 가리지 않는 자리이고,
//   도장이 찍힌 의뢰서는 장소 이름이 좌우의 도장 자리를 비우고 다음 줄로 넘어감 (자리와 크기는 아래 "도장 자리" 상수)
//   오늘 인증을 마친 곳은 분류 칩 줄 맨 앞에 지도의 완료 핀과 같은 회색 "오늘 완료" 칩이 붙음 (DoneTodayChip)
//   사진까지 올려 다 끝나면 목표 줄의 점수 대신 그 아래에 분홍 "받은 점수" 한 칸이 생김 (EarnedBox, 12-10 A안. 도장은 사용자 의견으로 이전처럼 두 개 그대로 둠)
//   재방문이면 분류 칩 줄에 옅은 "재방문" 칩이 붙음 (점수가 낮고 사진 보너스가 없는 까닭. 12-10까지 분홍 보상 칸 두 개에 있던 이름과 점수를 칩과 목표 줄로 옮김)
//   누군가 인증한 적이 있는 곳이면 같은 옅은 칩으로 "인증 12" (모든 사용자의 인증 횟수)
//   연작 퀘스트 코스의 장소(궁궐 순례의 다섯 궁, 내 관심사 코스의 장소)면 한줄평 띠 바로 위에 "궁궐 순례 2/5 · 다음: 창경궁 ›" 띠가 붙음 (QuestCourseStrip.kt, 규칙은 ui/course/)
//
// 화면 상태는 그대로 MapUiState(MapScreen.kt)에 있고, 이 파일은 그리기만 함.
//
// 장소 임무 (ui/mission/): 목표 둘째 줄이 "사진 남기기" 대신 그 장소의 오늘 임무 문장("음료 한 잔 찍기")이 되고,
//   판정하는 임무면 그 줄 끝의 점수가 사진 + 임무 보너스 합계가 되고, 임무를 해낸 사진을 올리면 보라색 "임무 완료" 도장이 CLEAR 도장 맞은편(왼쪽 위 모서리)에 찍힘.
//   규칙과 문구는 ui/mission/QuestMission.kt, 사진 판정과 결과 창은 MapScreen.kt(MapViewModel.photoTaken)
//
// 쓰는 API (api-docs.json, API.csv 확인):
//   GET  /places/{placeId}                 → PlaceDetail: expectedPoint(이번에 받을 점수), visitedBefore(재방문인지),
//                                             photoBonusAvailable(사진 보너스가 있는지), isCompleted(오늘 인증했는지), radius
//   POST /places/{placeId}/completions     → CompletionResponse: isFirstVisit, earnedPoint, photoBonusPoint (도착 인증)
//   POST /completions/{completionId}/photo → PhotoUploadResponse: bonusPoint (인증 사진)
//   GET  /places/{placeId}/reviews         → PlaceReviewPage: 목표 줄 아래의 한줄평 띠(한줄평 수, 많이 고른 키워드, 최신 한 줄)와
//                                             인증 뒤 [한줄평 남기기]. 상태와 규칙은 QuestReview.kt, 그리기는 QuestReviewStrip.kt
//   퀘스트 "수락"은 서버 API가 없어서 지금처럼 앱 안의 QuestStore에만 저장함
// ======================================================================

/** 종이가 가운데에서 위아래로 펼쳐지는 시간(ms). 끝의 작은 튕김까지 포함 */
private const val UNROLL_MS = 700

/** 장소 상세를 이 시간(ms)까지만 기다렸다가 두루마리를 띄움. 더 늦으면 로딩 표시가 있는 채로 먼저 엶 */
private const val PANEL_WAIT_MS = 1500L

/** 맞붙은 두 막대가 가운데 자리에 나타나는 시간(ms). 흐림 0 → 1, 크기 PANEL_APPEAR_SCALE → 1 */
private const val PANEL_APPEAR_MS = 180

/** 두 막대가 나타나기 시작할 때의 크기 배율. 1에 가깝게 둬서 살짝 커지는 정도로만 보임 */
private const val PANEL_APPEAR_SCALE = 0.92f

/**
 * 두루마리 칸의 위아래 끝에서 막대까지 띄우는 여백(dp). QuestScrollSheet가 위아래에 똑같이 줌 (내용이 화면보다 길 때 막대가 화면 끝에 딱 붙지 않게).
 * 다 펼쳐진 윗막대의 위 끝 = 칸의 위 끝 + 이 여백 (scrollRodTop)
 */
private const val SCROLL_EDGE_DP = 16

/** 조금만 끌다가 손을 뗐을 때 종이가 다시 펼쳐지는 시간(ms) */
private const val DRAG_BACK_MS = 260

/** 닫을 때 두 막대가 가운데로 모이며 종이를 감는 시간(ms) */
private const val ROLL_CLOSE_MS = 350

/** 다 감은 뒤 그 자리에서 흐려지며 사라지는 시간(ms) */
private const val PANEL_FADE_MS = 180

/** 이만큼(dp) 넘게 아래로 끌어 내리고 손을 떼면 닫힘 */
private const val PANEL_DISMISS_DP = 120

/** 이 속도(px/초)보다 빠르게 아래로 튕기면 조금만 끌어도 닫힘 */
private const val PANEL_DISMISS_VELOCITY = 1500f

/** 종이 위아래 물결 가장자리의 반원 하나의 폭(dp). 종이 폭을 이 폭에 가깝게 나눠서 반원 개수를 정함 */
private const val SCALLOP_W = 16

/** 물결 반원의 깊이(dp). 종이 안쪽으로 이만큼 들어간 곳까지가 물결 */
private const val SCALLOP_D = 5

/** CLEAR 도장이 기울어진 각도(도). 음수 = 왼쪽으로 기울어짐 */
private const val STAMP_TILT = -14f

// ---------------- 도장 자리 ----------------
// CLEAR 도장은 종이 오른쪽 위 모서리, "임무 완료" 도장(ui/mission/MissionViews.kt)은 왼쪽 위 모서리: 제목 "퀘스트 의뢰서" 줄의 양옆 빈자리.
// 두 도장이 같은 값을 써서 늘 좌우 대칭이 됨. 12-10까지는 위에서 72dp 아래, 옆에서 24dp 안쪽에 90dp 크기로 찍어서 분류 칩 줄과 주소 줄을 덮었음.
// 치수의 근거 (360dp 폭 화면: 종이 폭 316dp, 제목 줄은 가운데 약 150dp → 양옆에 83dp씩 빔. 종이 위에서 이름 줄 52~80dp, 칩 줄 88dp~)
//   옆 6dp + 지름 72dp = 78dp → 제목 줄의 발바닥(83dp~)에 닿지 않음
//   위 10dp + 지름 72dp = 82dp → 칩 줄(88dp~)에 닿지 않음. 이름 줄 높이(52~80dp)까지는 내려오므로 이름은 좌우를 비움 (STAMPED_NAME_PADDING)

/** 도장의 지름. 시연에서 잘 보이게 72dp보다 작게 하지 않음 (칩 줄을 가리지 않으면서 모서리에 들어가는 가장 큰 크기) */
internal val STAMP_SIZE = 72.dp

/** 종이 위 끝에서 도장까지. 위 가장자리 물결(SCALLOP_D 5dp)에 닿지 않게 */
internal val STAMP_TOP = 10.dp

/** 종이 옆 끝에서 도장까지 */
internal val STAMP_SIDE = 6.dp

/** 종이 안 내용의 좌우 여백 (QuestPaperContent의 Column) */
internal val PAPER_SIDE_PADDING = 20.dp

/**
 * 도착 인증을 끝낸 의뢰서에서 장소 이름의 좌우에 비우는 폭: 도장의 안쪽 끝(옆 6 + 지름 72)에서 4dp 더 띄운 곳까지 = 내용 칸 기준 62dp.
 * 긴 이름이 도장 밑으로 들어가지 않고 다음 줄로 넘어감
 */
internal val STAMPED_NAME_PADDING = STAMP_SIDE + STAMP_SIZE + 4.dp - PAPER_SIDE_PADDING

/** 도장 그림(테두리, 발바닥, 글자)을 처음 맞춘 지름. 다른 크기로 찍을 때는 안의 것을 같은 비율로 줄임 */
private val STAMP_DESIGN_SIZE = 90.dp

/** 붙어 있는 두 글자의 사이. 뒤 글자가 여는 괄호 "("인 곳은 뺌 (keepWordsTogether) */
private val INSIDE_WORD = Regex("(?<=\\S)(?=[^\\s(])")

/**
 * 글이 띄어쓰기와 여는 괄호 앞에서만 줄이 바뀌게 함: 붙어 있는 글자 사이마다 줄바꿈 금지 문자(U+2060, 폭 없음)를 넣음.
 * 한글은 그냥 두면 낱말 가운데에서도 줄이 바뀌어서 "스타벅스 노량진역점"이 "스타벅스 노량진 / 역점"처럼 끊김
 * (지도 탭 진행 중 띠의 QuestRow가 설명 줄에 쓰는 것과 같은 방법. 거기는 장소 이름이 아니라서 괄호를 따로 다루지 않음).
 * 여는 괄호 "(" 앞에는 넣지 않음: "마로니에공원(대학로)"처럼 괄호까지 붙여 쓴 이름은 통째로 한 낱말이 돼서, 도장이 찍힌 의뢰서의 좁은 이름 칸(152dp)에서
 * 낱말 가운데 아무 데서나 끊겼음 (12-10 리뷰) → 괄호 앞에서 다음 줄로 넘어감 ("마로니에공원 / (대학로)"). 괄호와 그 안의 글, 닫는 괄호는 붙어 있음.
 * 한 낱말이 줄보다 길면 안드로이드가 그 낱말 안에서 끊으므로 글이 잘리지는 않음
 */
internal fun keepWordsTogether(text: String): String = text.replace(INSIDE_WORD, "\u2060")

/**
 * 의뢰서 목표 한 줄.
 *   text  = 보여줄 글 (예: "도착하기 · 남은 거리 120m")
 *   done  = 끝냈는지. true면 체크 표시
 *   point = 줄 오른쪽 끝에 보라 글씨로 붙는 점수 글 ("+300점", "+80점", "시간 지남", "보너스 없음"). 없으면 null이고 아무것도 안 붙임
 */
internal data class QuestGoal(val text: String, val done: Boolean, val point: String? = null)

/**
 * 목표 체크리스트 두 줄을 만듦. 화면과 떼어 놓아서 단위 테스트(QuestScrollTest)로 확인함.
 *   arrived  = 도착 인증을 끝냈는지 (이 시트에서 방금 인증했거나, 오늘 이미 인증한 장소)
 *   photoDone = 이 시트에서 사진을 올렸는지
 *   accepted = 수락해서 진행 중인지. 진행 중이고 내 위치를 알면 첫 줄에 남은 거리를 붙임
 *   distance = 내 위치에서 장소까지의 거리(m). 모르면 null
 *   radius   = 인증 반경(m). 이 안이면 "도착했어요"라고 붙임
 *   photoGoal = 둘째 줄의 글 = 이 장소의 오늘 임무 문장("음료 한 잔 찍기", ui/mission/PlaceMission.kt). 아직 모르면 null이고 "사진 남기기".
 *               임무가 판정하는 임무든 아니든 체크는 사진을 올렸는지(photoDone)로만 정함
 *   points   = 두 줄의 오른쪽 끝에 붙일 점수 글 (goalPoints). null이면 두 줄 모두 점수 없이 (받은 점수 칸이 따로 있을 때)
 */
internal fun questGoals(
    arrived: Boolean,
    photoDone: Boolean,
    accepted: Boolean,
    distance: Float?,
    radius: Int,
    photoGoal: String? = null,
    points: GoalPoints? = null,
): List<QuestGoal> {
    // 첫 줄 뒤에 붙는 말. 이미 도착했거나, 수락 전이거나, 위치를 모르면 아무것도 안 붙임
    val suffix = when {
        arrived || !accepted || distance == null -> ""
        distance <= radius -> " · 도착했어요!"
        else -> " · 남은 거리 ${distanceText(distance)}" // distanceText: MapScreen.kt (120m, 1.2km)
    }
    return listOf(
        QuestGoal("도착하기$suffix", arrived, points?.visit),
        QuestGoal(photoGoal ?: "사진 남기기", photoDone, points?.photo),
    )
}

/**
 * 목표 줄 오른쪽 끝의 점수 글 두 개. 12-10까지는 목표 줄 아래 분홍 보상 칸 두 개([첫 방문 300점] [사진 임무 +80점])에 따로 있던 값이고,
 * "글이 많다"는 의견으로 칸을 없애고 목표 줄에 합침 (둘째 줄 끝에 있던 "보너스" 글자 자리).
 *   visit = 도착하기 줄의 방문 점수 "+300점". 모르면 null
 *   photo = 사진·임무 줄의 보너스 "+50점", "+80점", "시간 지남", "보너스 없음". 모르면 null (다시 연 장소의 그 인증이 첫 방문이었는지 모름)
 */
internal data class GoalPoints(val visit: String?, val photo: String?)

/**
 * 오늘 인증해 둔 곳을 다시 열었을 때, 그 인증이 첫 방문이었는지. 활동 일지에는 첫 방문인지가 없어서 받은 점수로 가림:
 * 사진을 올리기 전의 점수(todayEarned)는 방문 점수뿐이고, 서버는 첫 방문에 장소 점수 전액(rewardPoint)을, 재방문에 절반(내림)을 줌.
 *   전액이면 true, 절반이면 false. 일지를 못 받았거나(null) 어느 쪽도 아니면 모름(null). 점수가 없는 장소는 둘이 같아서 모름
 * 사진이 이미 올라간 인증에는 쓰지 않음 (그 점수에는 보너스가 섞여 있음)
 */
internal fun reopenedFirstVisit(detail: PlaceDetail, todayEarned: Int?): Boolean? = when {
    todayEarned == null || detail.rewardPoint <= 0 -> null
    todayEarned == detail.rewardPoint -> true
    todayEarned == detail.rewardPoint / 2 -> false
    else -> null
}

/**
 * 지금 사진을 올리면 그냥 받는 사진 보너스 (임무 보너스는 빼고). 모르면 null.
 * 사진 줄의 점수(goalPoints), [사진 올리기] 글자(MapScreen.kt의 photoButtonText), 판정 결과 창(MapScreen.kt → missionDialogText)이 같은 값을 씀.
 *   방금 인증함 (done)          서버가 준 값 (photoBonusPoint: 첫 방문 50점, 재방문 0점)
 *   인증 전                    장소 상세에 보너스가 있다고 돼 있으면(photoBonusAvailable) 명세 값(PHOTO_BONUS_POINT = 50, MapScreen.kt).
 *                             사진 보너스 점수는 인증 전에는 서버가 주지 않고, 있는지 없는지만 줌
 *   오늘 인증해 둔 곳을 다시 엶   상세의 photoBonusAvailable을 쓸 수 없음: 서버가 "첫 방문이고 오늘 아직 인증 전"일 때만 true를 줘서 오늘 인증한 곳은 늘 false인데,
 *                             첫 방문 인증이면 1시간 안에 올린 사진에 실제로 50점을 줌 (12-10 리뷰: 이때 사진 줄이 "보너스 없음"이었음).
 *                             그래서 일지의 점수로 첫 방문이었는지 가려서(reopenedFirstVisit) 마감(deadline = 인증 + 1시간, MissionUi.deadline) 전이면 50점,
 *                             마감이 지났거나 재방문이면 0점. 첫 방문이었는지 모르거나 첫 방문인데 마감 시각을 모르면 null
 *   now = 지금 시각 (한국 시간). 마감 시각 정각까지는 받음 (서버와 같게)
 */
internal fun openPhotoBonus(detail: PlaceDetail, done: CompletionResponse?, todayEarned: Int?, deadline: LocalDateTime?, now: LocalDateTime): Int? = when {
    done != null -> done.photoBonusPoint
    !detail.isCompleted -> if (detail.photoBonusAvailable) PHOTO_BONUS_POINT else 0
    else -> when (reopenedFirstVisit(detail, todayEarned)) {
        true -> deadline?.let { if (now.isAfter(it)) 0 else PHOTO_BONUS_POINT }
        false -> 0
        null -> null
    }
}

/**
 * 목표 줄 오른쪽 끝의 점수 글을 만듦.
 * 방문 점수 (도착하기 줄)
 *   방금 인증했으면(done != null) 서버가 실제로 준 값(earnedPoint), 인증 전이면 장소 상세의 예상 값(expectedPoint).
 *   오늘 인증해 둔 곳을 다시 열었으면 활동 일지에서 찾은 그 인증의 점수(todayEarned): 상세의 expectedPoint는 다음에 올 때 받을 점수라 쓰지 않음.
 *   일지를 아직 못 받았거나, 사진이 이미 올라가 있어(photoAlready) 그 점수에 보너스가 섞여 있으면 모르는 것으로 봄(null)
 * 사진 점수 (사진·임무 줄). 장소 임무가 판정하는 임무면 사진 보너스와 임무 보너스를 합쳐 보임
 * (12-09 사용자 결정: 임무 사진 한 장이 곧 인증 사진이라 나누지 않음. 서버 적립은 PHOTO_BONUS, MISSION_BONUS 두 건 그대로).
 *   사진 보너스 = 사진을 아직 안 올렸으면 지금 올리면 받을 값 (openBonus = openPhotoBonus: 방금 인증했으면 서버가 준 값, 인증 전이면 명세 값 50점,
 *               오늘 인증해 둔 곳을 다시 열었으면 그 인증이 첫 방문이고 1시간 전일 때 50점),
 *               다시 연 장소에 사진이 이미 있으면 그 인증으로 받은 값 (photoEarned)
 *   재방문이면 사진 보너스가 없어서 "보너스 없음".
 *   사진 보너스를 모르면(다시 연 장소의 일지를 못 받아 첫 방문이었는지 모름, 사진은 이미 있는데 받은 값을 모름) 줄 끝을 비움(null):
 *   모르는 것을 "보너스 없음"이라고 단정하지 않음. 판정하는 임무가 있으면 아는 만큼(임무 보너스)만 보임
 *   mission = 임무 보너스 상태 (ui/mission/QuestMission.kt의 missionReward).
 *             null이면(판정 없는 임무, 임무를 모르는 옛 서버) 사진 보너스만. 재방문도 임무 보너스는 받을 수 있음
 *   photoEarned = 다시 연 장소에서 그 인증으로 이미 받은 사진 보너스 (포인트 내역, EarlierBonus.photo)
 *   openBonus = 지금 사진을 올리면 받을 사진 보너스 (openPhotoBonus). [사진 올리기] 글자와 같은 값이 되게 의뢰서가 한 번 셈해서 넘김.
 *               안 넘기면 마감 시각 없이 셈함 (다시 연 첫 방문 장소는 모름)
 */
internal fun goalPoints(
    detail: PlaceDetail,
    done: CompletionResponse?,
    mission: MissionReward? = null,
    photoEarned: Int? = null,
    todayEarned: Int? = null,
    photoAlready: Boolean = false,
    openBonus: Int? = openPhotoBonus(detail, done, todayEarned, deadline = null, now = seoulNow()),
): GoalPoints {
    val visitPoint = when {
        done != null -> done.earnedPoint
        detail.isCompleted -> todayEarned.takeIf { !photoAlready }
        else -> detail.expectedPoint
    }
    // 방금 인증했으면 서버가 준 값. 사진이 이미 있으면 받은 값(모르면 null: 지금 받을 수 있는 값으로 채우지 않음), 아직 없으면 지금 올리면 받을 값
    val photoBonus = done?.photoBonusPoint ?: photoEarned ?: openBonus.takeIf { !photoAlready }
    return GoalPoints(
        visit = visitPoint?.let { "+${it}점" },
        photo = when {
            mission != null -> photoMissionText(photoBonus ?: 0, mission)
            photoBonus == null -> null
            photoBonus > 0 -> "+${photoBonus}점"
            else -> "보너스 없음"
        },
    )
}

/**
 * 분류 칩 줄에 "재방문" 칩을 붙일지. 보상 칸에 있던 "첫 방문/재방문" 이름을 대신함: 점수가 낮고 사진 보너스가 없는 까닭을 알려 주는 칩이라
 * 재방문일 때만 붙이고 첫 방문에는 아무것도 붙이지 않음.
 *   방금 인증했으면 서버가 알려 준 값(isFirstVisit), 인증 전이면 전에 온 적이 있는지(visitedBefore).
 *   오늘 인증해 둔 곳을 다시 열었으면 붙이지 않음: 오늘 인증 때문에 visitedBefore가 늘 true라서, 상세만으로는 그 인증이 첫 방문이었는지 알 수 없음
 */
internal fun revisitChip(detail: PlaceDetail, done: CompletionResponse?): Boolean = when {
    done != null -> !done.isFirstVisit
    detail.isCompleted -> false
    else -> detail.visitedBefore
}

/**
 * 다 끝난 의뢰서(도착 + 사진)의 "받은 점수" 칸. total = 이 방문으로 받은 점수 합계, parts = "방문 300 · 사진 50 · 임무 30"(모르면 빈 글).
 * 12-10 사용자 결정(A안): 다 끝났으면 받을 점수처럼 보이는 줄별 점수 대신 받은 점수 한 칸
 */
internal data class EarnedSummary(val total: Int, val parts: String)

/**
 * 받은 점수 칸에 쓸 값. 아직 사진 전이거나 받은 점수를 모르면 null이고, 그러면 목표 줄 오른쪽 끝에 줄별 점수를 그대로 보임 (goalPoints).
 *   photo = 이 시트에서 방금 올린 사진. 방문 점수는 방금 한 인증(done)이나, 다시 연 장소면 활동 일지의 점수(todayEarned, 사진 전이라 방문 점수만)
 *   다시 연 장소에 사진이 이미 있으면(photoAlready + earlier): 활동 일지의 합계(todayEarned)에서 보너스를 빼서 방문 점수를 셈.
 *     사진 보너스를 모르면(포인트 내역을 못 받음) 합계만 보임
 */
internal fun earnedSummary(
    done: CompletionResponse?,
    photo: PhotoUploadResponse?,
    todayEarned: Int?,
    photoAlready: Boolean,
    earlier: EarlierBonus?,
): EarnedSummary? {
    fun of(visit: Int, photoBonus: Int, missionBonus: Int) = EarnedSummary(
        total = visit + photoBonus + missionBonus,
        parts = listOfNotNull("방문 $visit", "사진 $photoBonus".takeIf { photoBonus > 0 }, "임무 $missionBonus".takeIf { missionBonus > 0 }).joinToString(" · "),
    )
    if (photo != null) {
        val visit = done?.earnedPoint ?: todayEarned ?: return null
        return of(visit, photo.bonusPoint, photo.missionBonusPoint ?: 0)
    }
    if (!photoAlready || earlier == null || todayEarned == null) return null
    val photoBonus = earlier.photo ?: return EarnedSummary(todayEarned, "")
    return of(todayEarned - photoBonus - earlier.mission, photoBonus, earlier.mission)
}

/**
 * 판정하는 임무가 있을 때 사진·임무 줄의 점수 글. 사진 보너스와 임무 보너스를 더해 보임.
 *   받을 수 있음·받음: 두 보너스의 합 ("+80점", 재방문이면 "+30점")
 *   시간 지남: 첫 방문 사진 보너스도 같은 1시간 마감이라 함께 끝남 → "시간 지남"
 *   임무는 못 함: 사진 보너스만 ("+50점"), 그것도 없으면 "보너스 없음"
 */
internal fun photoMissionText(photoBonus: Int, mission: MissionReward): String = when (mission) {
    is MissionReward.Open -> "+${photoBonus + mission.point}점"
    is MissionReward.Earned -> "+${photoBonus + mission.point}점"
    MissionReward.Expired -> "시간 지남"
    MissionReward.Missed -> if (photoBonus > 0) "+${photoBonus}점" else "보너스 없음"
}

/**
 * 의뢰서의 큰 버튼 자리에 그릴 것.
 *   ACCEPT   = [퀘스트 수락] (아직 수락 전)
 *   CHECK_IN = [도착 완료 | 퀘스트 포기] (수락해서 진행 중)
 *   GIVE_UP  = [퀘스트 포기] 혼자 (도착 인증은 끝났는데 진행 중인 퀘스트로 남아 있음)
 *   NONE     = 아무것도 그리지 않음 (도착 인증을 끝냄)
 */
internal enum class QuestAction { ACCEPT, CHECK_IN, GIVE_UP, NONE }

/**
 * 큰 버튼 자리에 무엇을 그릴지.
 *   arrived  = 도착 인증을 끝냈는지 (이 시트에서 방금 인증했거나, 오늘 이미 인증한 장소)
 *   accepted = 수락해서 진행 중인지 (QuestStore)
 * 도착 인증을 끝낸 곳에는 버튼도 안내 글도 두지 않음: CLEAR 도장, "오늘 완료" 칩, 체크된 목표 줄이 이미 알려 줌.
 * GIVE_UP은 지금 흐름에서는 생기지 않음: 인증에 성공할 때(MapViewModel.checkIn)와 오늘 인증해 둔 장소의 상세를 받을 때(findPhotoTarget)
 * 모두 그 장소를 진행 중에서 바로 뺌. 그래도 진행 중 목록은 여러 화면이 고치는 저장소라, 어긋난 채 남으면 포기할 길이 막히지 않게 둠
 */
internal fun questAction(arrived: Boolean, accepted: Boolean): QuestAction = when {
    arrived && accepted -> QuestAction.GIVE_UP
    arrived -> QuestAction.NONE
    accepted -> QuestAction.CHECK_IN
    else -> QuestAction.ACCEPT
}

/**
 * 주소 줄 끝에 붙일 거리 글 ("350m", "1.2km"). 붙이지 않으면 null.
 * 수락 전에만 붙임: 수락하면 목표 첫 줄에 "남은 거리 350m"가 붙어서 같은 거리가 두 번 나옴. 도착 인증을 끝냈거나 내 위치를 모르면 없음
 */
internal fun addressDistance(distance: Float?, arrived: Boolean, accepted: Boolean): String? =
    if (distance == null || arrived || accepted) null else distanceText(distance) // distanceText: MapScreen.kt

/** 주소 맨 앞에 붙는 시·도 이름. 서울 장소만 다루는 앱이라 주소마다 붙어 있어서 줄만 길어짐 (shortAddress가 뗌) */
private val ADDRESS_CITY = setOf("서울", "서울시", "서울특별시")

/**
 * 주소 줄에 보일 주소: 맨 앞의 시·도("서울", "서울시", "서울특별시")만 뗌. "서울 동작구 노량진로 150" → "동작구 노량진로 150".
 * 좁은 화면에서 주소가 두 줄로 넘어가던 것을 한 줄로 줄이려는 것 (그래도 길면 화면에서 말줄임).
 * 시·도로 시작하지 않거나("동작구 노량진로 150", "서울역 앞") 주소가 한 토막뿐이면("서울") 받은 그대로 돌려줌
 */
internal fun shortAddress(address: String): String {
    val trimmed = address.trim()
    val rest = trimmed.substringAfter(' ', missingDelimiterValue = "").trim()
    return if (trimmed.substringBefore(' ') in ADDRESS_CITY && rest.isNotEmpty()) rest else address
}

/**
 * 분류 칩 줄의 "인증 12" 칩 글: 모든 사용자가 이 장소를 인증한 횟수 (PlaceDetail.completedCount). 천 단위마다 쉼표("인증 1,204").
 * 아직 아무도 인증하지 않았으면(0) null이고 칩을 붙이지 않음
 */
internal fun certifiedChip(completedCount: Long): String? =
    if (completedCount > 0) "인증 ${"%,d".format(Locale.KOREA, completedCount)}" else null

/**
 * 맨 아래 버튼 줄의 칸 폭(px)을 정함. 합은 늘 total (버튼이 종이 폭을 꽉 채움).
 *   wanted = 버튼마다 글자를 한 줄에 다 보이려면 필요한 폭
 *   total  = 버튼들이 나눠 쓸 폭 (종이 안쪽 폭에서 칸 사이 간격을 뺀 값)
 * 규칙
 *   1. 똑같이 나눠도 모든 버튼이 들어가면 똑같이 나눔 (인증 전의 두 칸 [파티 퀘스트 | 카카오맵])
 *   2. 아니면 저마다 필요한 폭을 주고 남는 폭을 똑같이 더함 (세 칸: 글자가 긴 [파티 퀘스트]가 조금 넓어짐)
 *   3. 필요한 폭의 합이 total보다 크면(큰 글자 설정) 필요한 폭에 비례해 줄임 → 버튼 안의 글자가 말줄임됨
 * 나눗셈에서 남은 px는 앞 칸부터 1px씩 얹음
 */
internal fun paperButtonWidths(wanted: List<Int>, total: Int): List<Int> {
    if (wanted.isEmpty()) return emptyList()
    val count = wanted.size
    val room = total.coerceAtLeast(0)
    val sum = wanted.sum()
    val base = when {
        wanted.all { it <= room / count } -> List(count) { room / count }
        sum <= room -> wanted.map { it + (room - sum) / count }
        else -> wanted.map { (it.toLong() * room / sum).toInt() }
    }
    val rest = room - base.sum()
    return base.mapIndexed { i, width -> if (i < rest) width + 1 else width }
}

// ---------------- 두루마리의 움직임 (펼치기, 감기, 끌기) ----------------
// 화면과 떼어 놓은 계산. QuestScrollSheet(막대 자리, 종이 자르기)와 QuestScrollPanel(끌기, 윗막대의 자리)이 쓰고 QuestScrollMotionTest가 확인함

/**
 * 지금 보이는 종이 범위 (종이 위 끝에서 잰 px). 늘 종이 가운데에서 위아래로 같은 길이.
 *   top    = 보이는 범위의 위 끝. 위 막대는 다 펼쳐진 자리(종이 위 끝)에서 이만큼 내려와 있음
 *   bottom = 보이는 범위의 아래 끝. 아래 막대는 다 펼쳐진 자리(종이 아래 끝)에서 (높이 − bottom)만큼 올라와 있음 = top과 같은 거리
 */
internal data class PaperSpan(val top: Float, val bottom: Float)

/**
 * 보이는 종이 범위 = 가운데 ± (높이 × 펼쳐진 정도 × (1 − 감은 정도)) / 2. 열기·닫기·끌기를 이 식 하나로 그림.
 *   height = 다 펼쳐진 종이의 높이(px)
 *   unroll = 펼쳐진 정도(0~1). 열 때 0 → 1: 맞붙어 있던 두 막대가 가운데에서 위아래로 같은 거리씩 벌어짐
 *   rolled = 감은 정도(0~1). 닫거나 끌 때 0 → 1: 두 막대가 가운데로 같은 거리씩 모임 (rolledNow)
 * 0~1을 벗어난 값은 잘라서, 종이가 내용보다 길어지거나 위아래가 뒤집히지 않음
 */
internal fun paperSpan(height: Float, unroll: Float, rolled: Float): PaperSpan {
    val half = height * unroll.coerceIn(0f, 1f) * (1f - rolled.coerceIn(0f, 1f)) / 2f
    return PaperSpan(top = height / 2f - half, bottom = height / 2f + half)
}

/**
 * 손가락으로 아래로 끌어 내린 거리(px) → 감은 정도(0~1).
 * 위 막대가 손가락을 그대로 따라 내려오게 맞춤: 감은 정도가 r이면 위 막대는 (펼쳐진 종이 길이의 절반 × r)만큼 내려오므로 r = 끈 거리 ÷ (높이 × unroll ÷ 2).
 * 펼쳐진 종이 길이의 절반을 끌면 두 막대가 가운데에서 만나 다 감기고(1), 더 끌어도 1. 아직 펼쳐지지 않았으면(unroll = 0) 감을 것이 없어서 0
 */
internal fun dragRoll(dragY: Float, paperHeight: Float, unroll: Float): Float {
    val half = paperHeight * unroll / 2f // 위 막대가 가운데까지 내려오는 거리
    return if (half > 0f) (dragY / half).coerceIn(0f, 1f) else 0f
}

/**
 * 지금 감은 정도. 닫히는 중이 아니면 손가락으로 끈 만큼(dragged = dragRoll의 값), 닫히는 중이면 닫기 애니메이션 값(closeRoll).
 * 닫히는 중에도 손가락으로 감아 둔 만큼보다 덜 감기지는 않게 둘 중 큰 값을 씀:
 * 닫기가 시작된 첫 프레임에는 애니메이션 값이 아직 끈 자리로 옮겨지기 전이라 0인데, 그대로 쓰면 그 한 프레임 동안 종이가 다 펼쳐진 모양으로 그려져서
 * 끌어 내리다 놓을 때 종이가 번쩍 펼쳐졌다가 다시 감기는 잔상이 보였음
 */
internal fun rolledNow(closing: Boolean, closeRoll: Float, dragged: Float): Float = if (closing) maxOf(closeRoll, dragged) else dragged

/**
 * 끌어 내릴 수 있는 가장 먼 거리(px) = 두루마리 칸 높이의 절반: 두 막대가 가운데에서 만나는 거리(종이 길이의 절반)를 조금 지난 곳.
 * 여기서 멈춰야, 다 감은 뒤에 위로 밀었을 때 헛도는 구간이 길지 않고 곧 다시 펼쳐짐
 */
internal fun scrollDragLimit(panelHeight: Int): Float = panelHeight / 2f

/**
 * 끌다가 손을 뗐을 때 마저 감고 닫을지. 아니면 다시 펼침.
 * 충분히 끌었거나(dismissDistance = PANEL_DISMISS_DP 120dp), 빠르게 아래로 튕겼거나(PANEL_DISMISS_VELOCITY), 끌 수 있는 끝까지 끌었으면(dragLimit) 닫음.
 * 끝까지 끈 것도 치는 까닭: 오류 글만 있는 짧은 두루마리는 끝까지 끌어도 120dp가 안 돼서, 이것이 없으면 천천히 끌어서는 닫을 수 없음
 */
internal fun closesOnRelease(dragY: Float, velocityY: Float, dismissDistance: Float, dragLimit: Float): Boolean =
    dragY > dismissDistance || velocityY > PANEL_DISMISS_VELOCITY || (dragLimit > 0f && dragY >= dragLimit)

/**
 * 다 펼쳐진 두루마리의 윗막대 위 끝이 지도 화면의 위 끝에서 얼마나 내려와 있는지(px).
 * 칸(panelHeight)은 지도 화면(rootHeight)의 세로 가운데에 있고, 윗막대는 칸의 위 끝에서 edge만큼 내려온 자리 (SCROLL_EDGE_DP).
 * 내용이 화면보다 길면 칸이 화면 높이와 같아서 edge만 남음.
 * 의뢰서가 뜰 때 그 장소의 핀을 올려 둘 틈(지도 위쪽 줄 ~ 윗막대)의 아래 끝으로 씀 (ScrollPinLift.kt의 pinLift)
 */
internal fun scrollRodTop(rootHeight: Int, panelHeight: Int, edge: Float): Float = (rootHeight - panelHeight) / 2f + edge

/**
 * 장소 시트 전체 = 두루마리 퀘스트 의뢰서. MapScreen에서 QuestScrollPanel 안에 넣어 부름.
 * 퀘스트 흐름: [퀘스트 수락] → 진행 중(목표 첫 줄에 남은 거리, 버튼이 [도착 완료]) → 인증하면 CLEAR 도장 → [사진 올리기](보너스)
 *   appeared = 맞붙은 두 막대가 가운데 자리에 다 나타났는지 (QuestScrollPanel). true가 되면 그때 종이를 가운데에서 위아래로 펼침
 *   closing  = 닫히는 중인지 (QuestScrollPanel). true가 되면 두 막대가 가운데로 모이며 종이를 감음
 *   dragY    = 손가락으로 아래로 끌어 내린 거리(px)를 읽는 함수 (QuestScrollPanel). 끄는 동안 위 막대가 손가락을 따라 내려오고
 *              아래 막대가 같은 만큼 올라와 종이를 감음.
 *              함수로 받는 까닭: 끄는 동안 매 프레임 바뀌는 값을 그리기 단계(graphicsLayer)에서만 읽어서 화면 전체를 다시 구성하지 않게
 *   name     = 장소 이름 (상세가 오기 전에도 바로 보여줌)
 *   ui       = 지도 화면 상태. detail, checkIn, photo 등을 읽음
 *   blocker  = [도착 완료]를 누를 수 없는 이유 (누를 수 있으면 null). MapScreen.kt의 checkInBlocker
 *   accepted = 수락해서 진행 중인 퀘스트인지 (QuestStore)
 *   distance = 내 위치에서 장소까지 거리(m). 모르면 null
 *   onShareCard = 방금 인증한 곳을 [카드 공유] (ui/share/ShareCard.kt). 사진을 올린 뒤에 누르면 그 사진이 카드에 들어감
 *   onOpenReviews = 한줄평 띠를 누름 → 이 장소의 한줄평 화면 (ui/review/). 띠에 보일 내용은 ui.review
 *   onWriteReview = 인증 뒤 [한줄평 남기기] → 화면을 옮기지 않고 지도 화면 위에 쓰기 시트를 띄움
 *   onCourseNext  = 연작 퀘스트 띠의 "다음: ○○ ›"를 누름 → 다음 목적지를 수락하고 길잡이를 엶. 띠에 보일 내용은 ui.course
 *   나머지 on... = 버튼을 눌렀을 때 (예전 PlaceSheet와 같음)
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
internal fun QuestScrollSheet(
    appeared: Boolean,
    closing: Boolean,
    dragY: () -> Float,
    name: String,
    ui: MapUiState,
    blocker: String?,
    accepted: Boolean,
    distance: Float?,
    onAccept: () -> Unit,
    onGiveUp: () -> Unit,
    onCheckIn: () -> Unit,
    onTakePhoto: () -> Unit,
    onShareCard: () -> Unit,
    onCreateUserQuest: () -> Unit,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
    onCourseNext: () -> Unit,
) {
    // 종이가 펼쳐진 정도. 0 = 말려 있음(두 막대가 가운데에서 맞붙음), 1 = 다 펼쳐짐. 시트가 처음 뜰 때 한 번만 0 → 1
    val unroll = remember { Animatable(0f) }

    /**
     * 종이를 펼침. 이미 펼쳤거나 펼치는 중이면 아무것도 안 함 (두 번 펼치지 않게).
     * keyframes: 0.56초에 다 펼쳐진 뒤 0.97까지 살짝 되감겼다가 0.7초에 다시 1 → 끝에 작게 "툭" 튕기는 느낌.
     * 1을 넘지 않게 해서 종이가 내용보다 길어지지 않음
     */
    suspend fun unrollOnce() {
        if (unroll.value > 0f || unroll.isRunning) return
        unroll.animateTo(1f, keyframes {
            durationMillis = UNROLL_MS
            0f at 0 using FastOutSlowInEasing // 0 → 1 구간: 빠르게 시작해서 천천히 다 펼쳐짐
            1f at 560
            0.97f at 630
            1f at UNROLL_MS
        })
    }
    // 두 막대가 가운데 자리에 다 나타난 뒤에 펼침. 두 동작이 겹치면 펼쳐지는 게 나타나는 데 묻혀서 잘 안 보임
    LaunchedEffect(appeared) { if (appeared) unrollOnce() }
    // 닫을 때 종이를 감은 정도. 0 = 안 감음, 1 = 다 감음(두 막대가 가운데에서 맞붙음)
    val closeRoll = remember { Animatable(0f) }
    // 종이의 원래(다 펼쳐진) 높이(px). 두 막대를 보이는 종이 범위의 위아래 끝에 맞춰 옮기는 데 씀
    var paperHeight by remember { mutableIntStateOf(0) }

    /** 손가락으로 끌어 내린 만큼 감은 정도(0~1). 위 막대가 손가락을 그대로 따라옴 (dragRoll) */
    fun draggedRoll(): Float = dragRoll(dragY(), paperHeight.toFloat(), unroll.value)

    /**
     * 지금 보이는 종이 범위 (paperSpan). height = 다 펼쳐진 종이 높이(px).
     * 감은 정도는 닫히는 중이면 닫기 애니메이션 값, 아니면 손가락으로 끈 만큼. 닫히는 첫 프레임에 종이가 다 펼쳐진 모양으로 번쩍이지 않게 하는 것은 rolledNow
     */
    fun span(height: Float): PaperSpan = paperSpan(height, unroll.value, rolledNow(closing, closeRoll.value, draggedRoll()))

    // 닫을 때: 두 막대가 가운데로 모이며 종이를 감음.
    // 손가락으로 끌다가 놓아서 닫히면 그 자리(끈 만큼 감긴 곳)부터 이어서 감음. 펼치던 중이었으면 펼치기를 멈추고 그 자리에서 감음
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        unroll.stop()
        closeRoll.snapTo(draggedRoll())
        closeRoll.animateTo(1f, tween(ROLL_CLOSE_MS, easing = FastOutSlowInEasing))
    }

    // 위아래를 16dp씩 띄움 (SCROLL_EDGE_DP): 내용이 화면보다 길 때 두루마리 끝이 화면 끝에 딱 붙지 않게. 위아래가 같아야 종이의 가운데가 칸의 가운데와 맞음
    // (QuestScrollPanel이 칸을 화면 세로 가운데에 두고, 나타날 때 칸의 가운데를 중심으로 살짝 키움. 윗막대의 위 끝 자리도 이 여백으로 계산함: scrollRodTop).
    // 양옆 여백은 8dp: 막대가 종이보다 넓게 보이도록 막대 자리를 넓힘
    // 펼치는 방식: 다 펼쳐진 크기의 자리를 처음부터 잡아 둠 → 종이는 가운데에서 위아래로 같은 길이만 보이고(paperSpan),
    // 위 막대는 보이는 범위의 위 끝에, 아래 막대는 아래 끝에 붙어서 따라감 = 가운데에서 위아래로 펼쳐짐. 감을 때는 거꾸로 가운데로 모임
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = SCROLL_EDGE_DP.dp)) {
        // 위 손잡이 막대. 자리는 다 펼쳐진 종이의 위 끝이고, 보이는 범위의 위 끝까지 내려서 그림 (다 펼쳐지면 제자리)
        // 내려온 위 막대가 종이에 가려지지 않는 까닭: 종이는 보이는 범위 밖(막대가 지나온 위쪽)을 잘라 내고 그 아래만 그림 (UnrolledShape)
        ScrollRod(modifier = Modifier.graphicsLayer { translationY = span(paperHeight.toFloat()).top })
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp) // 종이는 막대보다 양옆 14dp씩 좁게 → 막대가 양옆으로 튀어나와 손잡이처럼 보임
                .onSizeChanged { paperHeight = it.height } // 다 펼쳐진 종이 높이를 기억
                // 가운데에서 위아래로 보이는 범위만 남기고 자름. 자리는 처음부터 다 차지함.
                // 잘린 위아래 가장자리는 반원 물결 모양(UnrolledShape)이라, 펼쳐지거나 감기는 동안에도 끝이 물결로 보임.
                // 그림자(shadowElevation)도 잘린 모양을 따라 함께 늘어남
                .graphicsLayer {
                    clip = true
                    val visible = span(size.height)
                    shape = UnrolledShape(visible.top, visible.bottom, scallopWidth = SCALLOP_W.dp.toPx(), scallopDepth = SCALLOP_D.dp.toPx())
                    shadowElevation = 3.dp.toPx() // 지도 위에 살짝 떠 보이게 하는 그림자
                }
                .background(QuestPaper)
                // 종이 양옆 옅은 보라 테두리 (흰 종이가 지도 위에서 묻히지 않게). 위아래는 물결 가장자리라 테두리를 그리지 않음
                .drawBehind {
                    val w = 1.5.dp.toPx()
                    drawLine(QuestPaperEdge, Offset(w / 2, 0f), Offset(w / 2, size.height), strokeWidth = w)
                    drawLine(QuestPaperEdge, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), strokeWidth = w)
                },
        ) {
            QuestPaperContent(name, ui, blocker, accepted, distance, onAccept, onGiveUp, onCheckIn, onTakePhoto, onShareCard, onCreateUserQuest, onOpenReviews, onWriteReview, onCourseNext)
        }
        // 아래 손잡이 막대. 위 막대와 똑같이 생김
        // 자리는 다 펼쳐진 종이의 아래 끝이고, 보이는 범위의 아래 끝까지 올려서 그림: 위 막대가 내려온 만큼 똑같이 올라옴
        ScrollRod(modifier = Modifier.graphicsLayer { translationY = span(paperHeight.toFloat()).bottom - paperHeight })
    }
}

/** 종이 안의 글과 버튼. 예전 PlaceSheet의 내용을 의뢰서 순서로 다시 놓은 것 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun QuestPaperContent(
    name: String,
    ui: MapUiState,
    blocker: String?,
    accepted: Boolean,
    distance: Float?,
    onAccept: () -> Unit,
    onGiveUp: () -> Unit,
    onCheckIn: () -> Unit,
    onTakePhoto: () -> Unit,
    onShareCard: () -> Unit,
    onCreateUserQuest: () -> Unit,
    onOpenReviews: () -> Unit,
    onWriteReview: () -> Unit,
    onCourseNext: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val detail = ui.detail
    val error = ui.detailError
    // 도착 인증을 끝낸 의뢰서인지 (이 시트에서 방금 인증했거나, 오늘 인증해 둔 장소). CLEAR 도장이 찍히고 장소 이름이 도장 자리를 비움
    val stamped = ui.checkIn != null || detail?.isCompleted == true
    // 종이 안 글은 모두 가운데 정렬. 기본 글씨 = bodyMedium(14sp)에 가운데 정렬을 더해서,
    // style을 따로 주지 않은 글(오류, 행사 기간, 사진을 올린 뒤의 결과 등)이 여러 줄이 되어도 가운데로 모이게 함
    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center)) {
        // Box: 내용 위에 도장을 종이 위쪽 양 모서리에 겹쳐 찍기 위해 감쌈 (CLEAR = 오른쪽, 임무 완료 = 왼쪽)
        Box(Modifier.fillMaxWidth()) {
            Column(
                // 위아래 여백 16dp → 20dp: 위아래 물결 가장자리(SCALLOP_D 5dp)가 글자에 닿지 않게
                Modifier.fillMaxWidth().padding(horizontal = PAPER_SIDE_PADDING, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, // 칩·이름·주소·버튼을 모두 가운데에
            ) {
                // 맨 위 제목: 분홍 발바닥 두 개 사이 "퀘스트 의뢰서"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PawIcon, contentDescription = null, Modifier.size(16.dp), tint = QuestTitlePaw)
                    Spacer(Modifier.width(10.dp))
                    Text("퀘스트 의뢰서", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Icon(PawIcon, contentDescription = null, Modifier.size(16.dp), tint = QuestTitlePaw)
                }
                // 장소 이름: 제목 바로 아래 크게, 가운데. 띄어쓰기와 여는 괄호 앞에서만 줄이 바뀜 (keepWordsTogether)
                // 도착 인증을 끝낸 곳은 좌우를 도장 폭만큼 비움 (STAMPED_NAME_PADDING): 위 양 모서리의 도장이 이름 줄 높이까지 내려와서,
                // 긴 이름이 도장 밑으로 들어가지 않고 다음 줄로 넘어가게 함.
                //   - "임무 완료" 도장(왼쪽)이 없어도 양쪽을 똑같이 비움: 이름이 가운데에 있고, 나중에 그 도장이 찍혀도 줄이 다시 바뀌지 않음
                //   - 축하 창이 떠 있는 동안(도장은 아직)에도 미리 비움: 창을 닫고 도장이 찍힐 때 이름이 움직이지 않음
                Text(
                    keepWordsTogether(name),
                    modifier = if (stamped) Modifier.padding(horizontal = STAMPED_NAME_PADDING) else Modifier,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                // 분류 칩 줄. 추천 근거 배지도 같은 모양으로 붙이고, 많으면 다음 줄로 넘어감. 가운데 정렬
                // ([퀘스트 포기]는 여기 두지 않고, 아래 [도착 완료] 옆에 나란히 둠)
                if (detail != null) FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // 오늘 인증을 마친 곳: 지도의 완료 핀과 같은 회색 칩. 도장을 못 보고 지나쳐도 오늘 끝낸 곳인지 칩 줄에서 바로 앎.
                    // 맨 앞에 둠: 칩 줄에서 가장 먼저 읽히는 자리 (12-10까지는 도장이 칩 줄 끝을 덮어서 앞에 뒀고, 도장을 위 모서리로 올린 뒤에도 그대로 둠)
                    if (doneTodayChip(detail, ui.checkIn)) DoneTodayChip()
                    QuestChip(detail.categoryName, MaterialTheme.colorScheme.primaryContainer)
                    if (detail.isHot) QuestChip(HOT_LABEL, MaterialTheme.colorScheme.tertiaryContainer)
                    detailBadgeTags(detail).forEach { QuestChip(it.text, it.kind.color()) }
                    if (accepted) QuestChip("진행 중", MaterialTheme.colorScheme.primary)
                    // 재방문일 때만: 점수가 낮고 사진 보너스가 없는 까닭 (보상 칸에 있던 "첫 방문/재방문" 이름을 대신함. 첫 방문은 칩 없음)
                    if (revisitChip(detail, ui.checkIn)) QuietChip("재방문")
                    // 모든 사용자가 이 장소를 인증한 횟수 "인증 12". 12-10까지는 목표 줄 아래의 문장 "지금까지 12번 인증된 곳이에요."였고 칩으로 줄임. 0번이면 칩 없음
                    certifiedChip(detail.completedCount)?.let { QuietChip(it) }
                }
                when {
                    error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                    detail == null -> CircularProgressIndicator()
                    else -> {
                        val done = ui.checkIn
                        val arrived = done != null || detail.isCompleted
                        // 장소 임무의 보상 (ui/mission/QuestMission.kt). 판정 없는 임무와 임무를 모르는 옛 서버에서는 null이라 둘째 목표 줄의 점수가 사진 보너스뿐임.
                        // 시각을 30초마다 다시 읽어서, 열어 둔 채 임무 보너스 마감(인증 + 1시간)이 지나면 "시간 지남"으로 바뀜
                        val now by rememberSeoulNow()
                        val missionBonus = missionReward(ui.mission, done, ui.photo, completedToday = detail.isCompleted, now = now, photoAlready = ui.photoAlready)
                        // 지금 사진을 올리면 그냥 받는 사진 보너스 (모르면 null). 사진 줄의 점수와 [사진 올리기] 글자가 같은 값을 씀 (openPhotoBonus).
                        // 오늘 인증해 둔 곳을 다시 열었어도 그 인증이 첫 방문이었고 마감(인증 + 1시간) 전이면 50점. 열어 둔 채 마감이 지나면 같이 빠짐
                        val photoBonus = openPhotoBonus(detail, done, ui.todayEarned, ui.mission.deadline, now)
                        // [위치 아이콘] 주소 · 거리 한 줄. 주소는 맨 앞의 "서울"을 떼고(shortAddress), 길면 끝이 "…"이 됨 (거리는 잘리지 않음).
                        // 거리는 수락 전에만 붙임: 수락하면 목표 첫 줄에 남은 거리가 붙어서 두 번 나오게 됨 (addressDistance)
                        // 전화번호 줄은 뺌 (12-10: 글이 많다는 의견. 맨 아래 [카카오맵]에서 볼 수 있음)
                        val address = shortAddress(detail.roadAddress ?: detail.address)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val gray = MaterialTheme.colorScheme.onSurfaceVariant
                                if (address.isNotBlank()) {
                                    Icon(Icons.Default.Place, contentDescription = null, Modifier.size(14.dp), tint = gray)
                                    Spacer(Modifier.width(2.dp))
                                }
                                // weight(fill = false): 짧은 주소는 제 폭만 써서 줄이 가운데에 오고, 긴 주소는 거리에 폭을 내주고 남은 폭에서 말줄임
                                Text(address, Modifier.weight(1f, fill = false), color = gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                addressDistance(distance, arrived, accepted)?.let {
                                    Text(if (address.isBlank()) it else " · $it", color = gray, maxLines = 1, softWrap = false)
                                }
                            }
                            // 행사 기간 "기간 12/12 ~ 12/25" (QuestEvent.kt). 기간이 없는 장소는 아무것도 그리지 않음
                            QuestPeriodLine(detail.availableFrom, detail.availableUntil)
                        }
                        // 행사 이미지 (QuestEvent.kt). 이미지 주소가 없거나 못 받으면 아무것도 그리지 않아서 줄 간격도 생기지 않음
                        EventPoster(detail.imageUrl)
                        // ---- 목표 두 줄 (연보라 둥근 칸). 줄 오른쪽 끝에 그 목표의 점수 ----
                        // 둘째 줄은 이 장소의 오늘 임무 문장 (ui/mission/PlaceMission.kt)
                        // 체크는 사진이 올라가 있는지 (ui.photoDone: 방금 올렸거나, 올리려 했더니 이미 올라가 있었음)
                        // 점수는 12-10까지 아래의 분홍 보상 칸 두 개에 따로 있던 값 (goalPoints). 판정하는 임무가 있으면 둘째 줄이 사진 + 임무 보너스 합계.
                        // 다 끝났으면(도착 + 사진) 받은 점수 한 칸이 생기고(earnedSummary), 같은 숫자를 두 번 보이지 않게 줄의 점수는 숨김
                        val earned = earnedSummary(done, ui.photo, ui.todayEarned, ui.photoAlready, ui.mission.earlier)
                        val points = if (earned != null) null else goalPoints(
                            detail, done, missionBonus,
                            photoEarned = ui.mission.earlier?.photo, todayEarned = ui.todayEarned, photoAlready = ui.photoAlready, openBonus = photoBonus,
                        )
                        questGoals(arrived, photoDone = ui.photoDone, accepted, distance, detail.radius, photoGoal = ui.mission.current?.goal, points = points)
                            .forEach { GoalRow(it) }
                        if (earned != null) EarnedBox(earned)
                        // ---- 연작 퀘스트 띠 (옅은 보라 둥근 띠, QuestCourseStrip.kt) ----
                        // 코스 장소(궁궐 순례의 다섯 궁, 내 관심사 코스의 장소)의 의뢰서에만. "궁궐 순례 2/5 · 다음: 창경궁 ›"을 누르면 다음 목적지의 길잡이로 감.
                        // 진행률은 장소 상세와 따로 받아서 늦게 올 수 있음 → 받는 중에도 같은 높이의 띠를 먼저 그려 아래 버튼이 밀리지 않음.
                        // 칩 줄 바로 아래가 아니라 여기 둠: 12-10까지 그 자리가 CLEAR·임무 완료 도장에 가려서 정한 자리이고, 도장을 위 모서리로 올린 뒤에도 옮기지 않음
                        ui.course.strip(detail.placeId)?.let { CourseStripRow(it, onClick = onCourseNext) }
                        // ---- 한줄평 띠 (연보라 둥근 칸 한 줄, QuestReviewStrip.kt) ----
                        // "한줄평 12" + 많이 고른 키워드 2개 + "›". 띠 어디를 눌러도 이 장소의 한줄평 화면으로 감
                        // 한줄평은 장소 상세와 따로 받아서 늦게 올 수 있음 → 받는 중·실패·0개·있음 모두 높이가 같아서 아래 버튼이 밀리지 않음
                        // dropUnlessResumed: 연타해도 한줄평 화면이 두 겹 쌓이지 않게 (아래 [파티 퀘스트]와 같음)
                        ReviewStrip(reviewStripOf(ui.review), onClick = dropUnlessResumed(block = onOpenReviews))

                        // ---- 큰 버튼 (questAction) ----
                        // 수락 전이면 [퀘스트 수락], 진행 중이면 [도착 완료 | 퀘스트 포기], 도착 인증을 끝냈으면 아무것도 그리지 않음.
                        // 12-10 "글이 많다"는 의견으로 같은 말을 두 번 하던 것을 뺌:
                        //   - 인증을 끝낸 곳의 꺼진 [도착 완료]와 "오늘은 이미 인증했어요…", 인증 직후의 "첫 방문 N점을 받았어요!…"
                        //     (CLEAR 도장, "오늘 완료" 칩, 체크된 목표 줄과 그 점수가 이미 알려 줌)
                        //   - [퀘스트 수락] 아래 "수락하면 홈과 지도에…", 누를 수 있는 [도착 완료] 아래 "장소에 도착했어요!…" (목표 줄에 "도착했어요!"가 붙음)
                        when (questAction(arrived, accepted)) {
                            QuestAction.ACCEPT -> Button(onClick = onAccept, modifier = Modifier.fillMaxWidth().height(48.dp), shape = CircleShape) {
                                Text("퀘스트 수락", style = MaterialTheme.typography.titleMedium)
                            }
                            QuestAction.CHECK_IN -> {
                                // [도착 완료 | 퀘스트 포기]를 한 줄에 나란히 둠
                                //   도착 완료 = 진한 보라, 폭 2칸 → 해야 할 일이라 크게
                                //   퀘스트 포기 = 빨간 테두리만, 폭 1칸 → 있다는 건 바로 보이지만 실수로 누르기는 어렵게
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onCheckIn,
                                        enabled = blocker == null && !ui.checkingIn,
                                        modifier = Modifier.weight(2f).height(48.dp),
                                        shape = CircleShape,
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(22.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (ui.checkingIn) "완료하는 중..." else "도착 완료", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    }
                                    GiveUpButton(onGiveUp, Modifier.weight(1f))
                                }
                                // 완료에 실패했으면 그 이유를(빨간 글, 본문 크기), 아니면 버튼을 누를 수 없는 이유를(작은 안내 글) 보여줌. 누를 수 있으면 아무 글도 없음
                                if (ui.checkInError != null) {
                                    Text(ui.checkInError, color = MaterialTheme.colorScheme.error)
                                } else if (blocker != null) {
                                    HintText(blocker)
                                }
                            }
                            // 인증은 끝났는데 진행 중인 퀘스트로 남아 있음: 포기할 길은 남겨 둠 (지금 흐름에서는 생기지 않는 상태, questAction 참고)
                            QuestAction.GIVE_UP -> GiveUpButton(onGiveUp, Modifier.fillMaxWidth())
                            QuestAction.NONE -> Unit
                        }

                        // 방금 올렸으면 결과를, 올릴 수 있는 인증이 있으면 [사진 올리기]를 보여줌
                        val photo = ui.photo
                        if (photo != null) {
                            // 받은 사진 보너스와 임무 보너스를 같이 알려줌 (ui/mission/QuestMission.kt의 photoDoneText)
                            Text(photoDoneText(photo, ui.mission.reported), color = MaterialTheme.colorScheme.primary)
                        } else {
                            if (ui.photoFor != null) {
                                // 보라색(primary) 44dp 둥근 버튼. 사진 보너스는 1시간 안에만 받을 수 있어서 공유 줄보다 위에 크게 둠
                                // 먼저 사진을 올리면 그 사진이 공유 카드에 들어가니까 위→아래로 "사진 → 공유" 순서가 맞음
                                // 찍은 사진을 휴대폰에서 보는 동안(임무 판정, ui.mission.judging)에도 꺼 둠. 판정이 끝나면 결과 창이 뜸 (MapScreen.kt)
                                Button(
                                    onClick = onTakePhoto,
                                    enabled = !ui.uploadingPhoto && !ui.mission.judging,
                                    modifier = Modifier.fillMaxWidth().height(44.dp), // 40dp → 44dp, 둥근 모양
                                    shape = CircleShape,
                                ) {
                                    Text(
                                        photoButtonText(done, ui.uploadingPhoto, ui.mission.judging, missionBonus.openPoint(), photoPoint = photoBonus ?: 0),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                            // 버튼을 치운 뒤에도(마감이 지남, 이미 올림) 왜 못 올렸는지는 보여줌
                            if (ui.photoError != null) {
                                // 이미 올라가 있었던 것(photoAlready)은 실패가 아니라서 빨간 글 대신 작은 안내 글로 보임
                                if (ui.photoAlready) HintText(ui.photoError) else Text(ui.photoError, color = MaterialTheme.colorScheme.error)
                            } else if (ui.photoFor != null) {
                                HintText(photoHint(done, missionBonus.openPoint()))
                                // 올린 사진이 임무 인식을 다듬는 데 쓰일 수 있다는 안내. 판정하는 임무는 판정 결과 창 아래에 있고,
                                // 판정 없는 임무는 결과 창 없이 바로 올라가서 여기에 작게 둠
                                // (12-10 글 줄이기에서도 지우지 않음: [사진 올리기]가 카메라 앱을 바로 열어서, 찍기 전에 뜨는 창이 없어 옮길 자리가 없음)
                                if (ui.mission.current?.judged != true) {
                                    Text(MISSION_PHOTO_NOTICE, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        // 방금 인증했으면 [한줄평 남기기] 한 줄, 남긴 뒤에는 "한줄평을 남겼어요" (QuestReviewStrip.kt). 그 밖에는 아무것도 그리지 않음
                        // 누르면 화면을 옮기지 않고 지도 화면 위에 쓰기 시트가 뜸 (옮기면 돌아올 때 두루마리 펼침과 CLEAR 도장이 다시 재생됨)
                        WriteReviewLine(writeReviewRow(done, ui.review), ui.review.photoFailed, onWrite = onWriteReview)
                        // ---- 아래 버튼 줄 (PaperButtonRow) ----
                        // 인증 전: [파티 퀘스트 | 카카오맵], 방금 인증했으면 앞에 [카드 공유]가 붙어 세 칸. 모두 작은 아이콘 + 짧은 글자 한 줄 (40dp)
                        //   모두 연보라 바탕(QuestRewardBg), 테두리 없이 양끝이 둥근 모양(CircleShape)
                        //   (진한 보라는 위의 [사진 올리기] 버튼 하나만 써서, 지금 가장 먼저 할 일이 한눈에 보이게 함)
                        // 12-10까지는 [카드로 공유 | 파티 퀘스트 만들기] 한 줄 + 밑줄 링크 "카카오맵에서 보기" 한 줄이었고, "글이 많다"는 의견으로 한 줄로 묶음
                        PaperButtonRow {
                            // 방금 인증한 곳을 카드로 공유. 사진을 올린 뒤에 누르면 그 사진이 카드에 들어감 (ui/share/)
                            // 공유할 기록은 이 시트에서 인증했을 때만 있어서(done) 그때만 보임
                            if (done != null) PaperButton("카드 공유", Icons.Default.Share, onClick = onShareCard)
                            // 이 장소로 파티 퀘스트 만들기 (ui/userquest/). 예전 UserQuestPlaceButton과 같이
                            // dropUnlessResumed: 지금 보이는 화면에서만 누름이 먹게 함 → 연타해도 만들기 화면이 두 겹 쌓이지 않음
                            PaperButton("파티 퀘스트", Icons.Default.Person, onClick = dropUnlessResumed(block = onCreateUserQuest))
                            // 별점과 영업 정보는 서버가 주지 않아서 카카오맵 장소 페이지로 보냄. 열 수 있는 앱이 없으면 아무 일도 안 함
                            // 행사 장소는 kakaoPlaceUrl에 행사 상세 페이지 주소가 들어 있어서 글자와 아이콘만 [행사 정보]로 바뀜 (placeLinkLabel, QuestEvent.kt)
                            PaperButton(
                                placeLinkLabel(detail.category),
                                if (isEventPlace(detail.category)) Icons.Default.Info else Icons.Default.Place,
                                onClick = { runCatching { uriHandler.openUri(detail.kakaoPlaceUrl) } },
                            )
                        }
                        // 행사 장소에만: 행사 정보 출처 한 줄 (작은 글씨). 그 밖의 장소는 아무것도 그리지 않음
                        eventSourceText(detail.category)?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            // CLEAR 도장: 도착 인증을 끝냈으면 종이 오른쪽 위 모서리(제목 "퀘스트 의뢰서" 줄의 오른쪽)에 찍음. 자리는 STAMP_TOP, STAMP_SIDE
            // 방금 인증했으면 축하 창(폭죽, ui.celebrate)이 먼저 뜨므로, 축하 창을 닫은 뒤에 "쾅" 찍히게 함 (시연에서 잘 보이게)
            // 오늘 이미 인증해 둔 장소를 다시 열었으면 애니메이션 없이 찍힌 채로 보여줌
            if (stamped && !ui.celebrate) {
                ClearStamp(
                    animate = ui.checkIn != null,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = STAMP_TOP, end = STAMP_SIDE),
                )
            }
            // "임무 완료" 도장 (ui/mission/MissionViews.kt): 임무를 해낸 사진을 올렸으면 CLEAR 도장 맞은편(왼쪽 위 모서리)에 같은 크기로 찍음
            // (12-10 사용자: A안의 COMPLETE 도장 하나보다 이전 도장 두 개가 나음)
            if (missionStamped(ui.photo, ui.mission.reported, ui.mission.earlier)) {
                MissionStamp(STAMP_SIZE, Modifier.align(Alignment.TopStart).padding(top = STAMP_TOP, start = STAMP_SIDE))
            }
        }
    }
}

/**
 * 종이를 위 끝에서 잰 top ~ bottom(px) 범위만 보이게 자르는 모양. 범위는 paperSpan이 줌: 종이 가운데에서 위아래로 같은 길이이고, top = bottom이면 안 보임.
 * graphicsLayer의 shape로 써서, 자르기(clip)와 그림자가 같은 모양을 따라가게 함.
 * 보이는 범위의 위아래 끝을 반원 물결로 깎음. 펼치거나 감는 동안에도 잘린 끝이 늘 물결 모양.
 *   scallopWidth = 반원 하나의 폭(px). 종이 폭을 이 폭에 가장 가깝게 똑같이 나눔
 *   scallopDepth = 반원의 깊이(px). 위 끝은 아래로, 아래 끝은 위로 이만큼 파임
 */
private class UnrolledShape(
    private val top: Float,
    private val bottom: Float,
    private val scallopWidth: Float = 0f,
    private val scallopDepth: Float = 0f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        // 물결을 그릴 수 없을 만큼 좁거나(펼치기 시작·감기 끝) 물결 크기가 없으면 네모로 자름
        if (scallopWidth <= 0f || scallopDepth <= 0f || bottom - top < scallopDepth * 2) {
            return Outline.Rectangle(Rect(0f, top, size.width, bottom))
        }
        val count = maxOf(1, (size.width / scallopWidth).toInt()) // 반원 개수
        val w = size.width / count // 실제 반원 폭 (종이 폭을 똑같이 나눔 → 양끝이 반원 중간에서 잘리지 않음)
        val d = scallopDepth
        val path = Path().apply {
            // 위 끝: 왼쪽에서 오른쪽으로 볼록한 반원(위로 솟은 모양)을 이어 붙임. 반원 사이 골은 top + d
            moveTo(0f, top + d)
            for (k in 0 until count) {
                arcTo(Rect(k * w, top, (k + 1) * w, top + 2 * d), 180f, 180f, false)
            }
            // 오른쪽 옆선을 따라 아래 끝까지
            lineTo(size.width, bottom - d)
            // 아래 끝: 오른쪽에서 왼쪽으로 아래로 볼록한 반원을 이어 붙임
            for (k in count - 1 downTo 0) {
                arcTo(Rect(k * w, bottom - 2 * d, (k + 1) * w, bottom), 0f, 180f, false)
            }
            close() // 왼쪽 옆선을 따라 처음 자리로
        }
        return Outline.Generic(path)
    }
}

/**
 * 두루마리 위아래 손잡이 막대
 * 연보라(QuestRod) 알약 모양 막대 + 흰 테두리 3dp + 가운데 흰 발바닥 3개. 그림자로 지도 위에 살짝 떠 보이게 함.
 *   modifier = 막대를 펼쳐지는/감기는 만큼 위아래로 옮길 때 씀 (graphicsLayer의 translationY)
 */
@Composable
private fun ScrollRod(modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(34.dp)
            .shadow(4.dp, CircleShape) // 막대 아래 옅은 그림자
            .background(QuestRod, CircleShape)
            .border(3.dp, Color.White, CircleShape),
        horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), // 발바닥 3개를 가운데에 모음
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { Icon(PawIcon, contentDescription = null, Modifier.size(15.dp), tint = Color.White) }
    }
}

/** 분류 칩 하나. Surface가 글자색을 바탕색에 맞춰 줌 (primaryContainer → onPrimaryContainer) */
@Composable
private fun QuestChip(text: String, color: Color) = Surface(color = color, shape = CircleShape) {
    Text(text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
}

/**
 * 눈에 덜 띄는 칩: 흰 바탕에 연한 테두리, 옅은 글자 (한줄평의 키워드 칩 ReviewTagChip과 같은 색). 크기는 분류 칩(QuestChip)과 같음.
 * 장소의 종류가 아니라 곁들이는 사실("재방문", "인증 12")에 씀
 */
@Composable
private fun QuietChip(text: String) = Surface(
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    shape = CircleShape,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
) {
    Text(text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
}

/** 맨 아래 버튼 줄의 높이와 칸 사이 간격 */
private val PAPER_BUTTON_HEIGHT = 40.dp
private val PAPER_BUTTON_GAP = 6.dp

/**
 * 의뢰서 맨 아래 버튼 줄: 버튼(PaperButton) 두세 개를 종이 폭에 꽉 차게 한 줄로 놓음. 칸 폭은 paperButtonWidths가 정함.
 * Row + weight(1f)로 똑같이 나누지 않은 까닭: 세 칸일 때 360dp 폭 화면에서 한 칸이 88dp인데,
 * 글자가 긴 [파티 퀘스트]는 그보다 넓어야 하고 [카카오맵]은 남아서, 저마다 필요한 폭을 먼저 주고 남는 폭을 나눔
 */
@Composable
private fun PaperButtonRow(content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = PAPER_BUTTON_GAP.roundToPx()
        val height = PAPER_BUTTON_HEIGHT.roundToPx()
        val gaps = gap * (measurables.size - 1).coerceAtLeast(0)
        // 버튼이 글자를 한 줄에 다 보이려면 필요한 폭 (아이콘 + 글자 + 좌우 여백)
        val wanted = measurables.map { it.maxIntrinsicWidth(height) }
        // 줄의 폭 = 종이 안쪽 폭. 폭이 정해지지 않은 채로 재면(끝없는 폭) 버튼들이 필요한 만큼만 씀
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else wanted.sum() + gaps
        val widths = paperButtonWidths(wanted, width - gaps)
        val placeables = measurables.mapIndexed { i, measurable -> measurable.measure(Constraints.fixed(widths[i], height)) }
        layout(width, height) {
            var x = 0
            placeables.forEach {
                it.placeRelative(x, 0)
                x += it.width + gap
            }
        }
    }
}

/**
 * 맨 아래 버튼 줄의 버튼 하나: 연보라 바탕(QuestRewardBg) + 진한 보라 글씨, 테두리 없이 양끝이 둥근 모양. 작은 아이콘 + 짧은 글자 한 줄.
 * 글자는 labelMedium(12sp): 세 칸이 360dp 폭 화면에 잘리지 않고 들어가는 크기 (두 칸일 때도 같은 크기로 둬서 인증 전후에 글자 크기가 바뀌지 않음).
 * 폭과 높이는 PaperButtonRow가 정해 줌. 글자 크기 설정을 크게 키워 그래도 모자라면 끝이 "…"이 됨
 */
@Composable
private fun PaperButton(text: String, icon: ImageVector, onClick: () -> Unit) = OutlinedButton(
    onClick = onClick,
    shape = CircleShape,
    colors = ButtonDefaults.outlinedButtonColors(
        containerColor = QuestRewardBg,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    border = null,
    contentPadding = PaddingValues(horizontal = 6.dp), // 세 칸이라 좌우 여백을 줄여 글자가 안 잘리게
) {
    Icon(icon, contentDescription = null, Modifier.size(14.dp)) // 글자가 무엇인지 말해 주므로 화면 낭독은 아이콘을 건너뜀
    Spacer(Modifier.width(3.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

/**
 * 버튼 아래의 안내 글 (버튼을 누를 수 없는 이유, 사진을 올릴 수 있는 기한). 본문(bodyMedium 14sp)보다 한 단계 작은 bodySmall(12sp), 옅은 색.
 * 12-10 "글이 많다"는 의견으로 낮춤: 읽으면 도움이 되지만 버튼과 목표 줄보다 먼저 눈에 들어올 글은 아님.
 * 실패 이유(빨간 글)는 놓치면 안 돼서 이것을 쓰지 않고 본문 크기 그대로 둠
 */
@Composable
private fun HintText(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

/**
 * [퀘스트 포기]: 빨간 테두리만 있는 버튼. [도착 완료] 옆의 좁은 칸(폭 1칸)에 들어가므로 좌우 여백을 줄여 글자가 안 잘리게 함
 *   modifier = 폭 (옆에 [도착 완료]가 있으면 weight(1f), 혼자면 fillMaxWidth)
 */
@Composable
private fun GiveUpButton(onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) { Text("퀘스트 포기", style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

/**
 * 분류 칩 줄에 "오늘 완료" 칩을 보일지: 오늘 이미 인증한 장소이거나(detail.isCompleted), 이 시트에서 방금 도착 인증에 성공함(done).
 * CLEAR 도장과 같은 조건이지만, 도장은 축하 창을 닫은 뒤에 찍히고 칩은 인증하자마자 보임
 */
internal fun doneTodayChip(detail: PlaceDetail, done: CompletionResponse?): Boolean = detail.isCompleted || done != null

/**
 * "오늘 완료" 칩: 지도의 완료 핀과 같은 회색(QuestDoneGray) 바탕 + 체크 + "오늘 완료". 크기는 다른 분류 칩(QuestChip)과 같음.
 * 글자와 체크는 흰색 대신 기본 글자색(onSurface, 진한 남보라): 이 회색 위에서 흰 글씨는 대비가 2.1:1뿐이라 읽기 어렵고, 진한 글씨는 6.8:1
 */
@Composable
private fun DoneTodayChip() = Surface(color = QuestDoneGray, contentColor = MaterialTheme.colorScheme.onSurface, shape = CircleShape) {
    Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("오늘 완료", style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * 목표 한 줄: 연보라 둥근 칸(QuestGoalBg) 안에 [동그라미] 글 ...... [점수].
 *   아직이면 점선 동그라미(QuestGoalDash), 끝냈으면 보라로 채운 동그라미 + 흰 체크. 끝낸 목표는 글이 옅어짐
 *   goal.point가 있으면 줄 오른쪽 끝에 보라 글씨로 그 점수 ("+300점", "시간 지남")
 * 늘 한 줄 높이(44dp). 글이 길면("도착하기 · 남은 거리 1.2km" + 점수) 왼쪽 글만 줄어듦: 한 줄에 들어갈 때까지 글자를 줄이고,
 * 가장 작게 줄여도 안 들어가면(큰 글자 설정) 끝이 "…"이 됨. 점수는 줄이지도 자르지도 않음
 */
@Composable
private fun GoalRow(goal: QuestGoal) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(color = QuestGoalBg, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.height(44.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (goal.done) {
                Box(Modifier.size(22.dp).background(primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, contentDescription = "완료", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            } else {
                // 점선 동그라미: 선 2dp, 4dp 긋고 3dp 띄움
                Canvas(Modifier.size(22.dp)) {
                    val w = 2.dp.toPx()
                    drawCircle(
                        QuestGoalDash,
                        radius = (size.minDimension - w) / 2,
                        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                goal.text,
                // 남은 폭을 다 써서 점수를 오른쪽 끝으로 밀어 냄. Row는 weight 없는 점수의 폭을 먼저 정하므로 점수는 잘리지 않음
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (goal.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
            )
            goal.point?.let {
                Spacer(Modifier.width(8.dp))
                Text(it, style = MaterialTheme.typography.labelLarge, color = primary, maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * 다 끝난 의뢰서의 받은 점수 칸 (분홍 QuestRewardPink, 글자는 진분홍 tertiary와 진한 자주 QuestRewardInk).
 * "받은 점수" / 큰 합계 "380점" / 나눈 점수 "방문 300 · 사진 50 · 임무 30"
 */
@Composable
private fun EarnedBox(earned: EarnedSummary) {
    Surface(color = QuestRewardPink, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("받은 점수", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            Text("${earned.total}점", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = QuestRewardInk)
            if (earned.parts.isNotEmpty()) {
                Text(earned.parts, style = MaterialTheme.typography.labelSmall, color = QuestRewardInk)
            }
        }
    }
}

/**
 * 분홍 발바닥 CLEAR 도장. 동그라미 두 겹 테두리 안에 발바닥 + "CLEAR", 비스듬히(STAMP_TILT) 찍힘. 지름은 STAMP_SIZE.
 *   animate = true면 크게(2.4배) 투명하게 시작해서 통통 튀며 제자리로 내려와 "쾅" 찍히는 느낌을 줌
 *             false면(이미 인증해 둔 장소를 다시 열었을 때) 처음부터 찍혀 있음
 * 안의 테두리·발바닥·글자는 처음 맞춘 크기(STAMP_DESIGN_SIZE 90dp)의 값에 같은 비율(k)을 곱해서 모양이 그대로 줄어듦.
 * 글자 크기는 dp로 정해 sp로 바꿔 씀: 휴대폰의 글자 크기 설정을 키워도 정해진 크기의 동그라미 밖으로 글자가 넘치지 않음
 */
@Composable
private fun ClearStamp(animate: Boolean, modifier: Modifier = Modifier) {
    val k = STAMP_SIZE / STAMP_DESIGN_SIZE
    val density = LocalDensity.current
    val scale = remember { Animatable(if (animate) 2.4f else 1f) }
    val alpha = remember { Animatable(if (animate) 0f else 0.9f) }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        launch { alpha.animateTo(0.9f, tween(150)) } // 살짝 비치게 0.9 (도장 잉크 느낌)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = STAMP_TILT
            }
            .size(STAMP_SIZE)
            .border(3.dp * k, QuestStamp, CircleShape) // 바깥 테두리
            .padding(5.dp * k)
            .border(1.5.dp * k, QuestStamp, CircleShape), // 안쪽 얇은 테두리
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(PawIcon, contentDescription = null, Modifier.size(28.dp * k), tint = QuestStamp)
            Text(
                "CLEAR",
                color = QuestStamp,
                fontSize = with(density) { (18.dp * k).toSp() },
                lineHeight = with(density) { (20.dp * k).toSp() },
                fontWeight = FontWeight.Black,
                letterSpacing = with(density) { (1.2.dp * k).toSp() },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 두루마리를 지도 화면 한가운데에 띄우는 칸. ModalBottomSheet 대신 씀.
 * ModalBottomSheet는 화면 맨 위에 새 창(Window)으로 떠서 아래 탭바까지 덮었음.
 * 이 칸은 지도 화면 안(AppNavHost의 Scaffold가 탭바 높이만큼 비워 둔 곳)에만 그리므로 탭바를 가리지 않고, 탭바도 그대로 누를 수 있음.
 * 12-10 사용자 의견으로 자리를 화면 아래 끝에서 세로 가운데로 옮기고, 아래에서 올라오던 것을 가운데에서 펼쳐지게 바꿈.
 *   - 열릴 때: 맞붙은 두 막대가 가운데 자리에서 흐림 0 → 1로 살짝 커지며 나타남 (다 나타나면 content의 appeared = true → 종이를 가운데에서 위아래로 펼침)
 *   - 아래로 쓸어 내리면 위 막대가 손가락을 따라 내려오고 아래 막대가 같은 만큼 올라와 종이를 감고, 충분히 감으면 닫힘 (조금만 내리면 다시 펼쳐짐)
 *   - 뒤의 옅은 덮개를 누르거나 뒤로 가기를 누르면 닫힘
 *   - 닫힐 때는 두 막대가 가운데로 모이며 종이를 감은 뒤(content의 closing = true) 그 자리에서 흐려지며 사라짐
 *   - 내용이 화면보다 길면 칸이 화면 높이까지만 커지고 안에서 위아래로 스크롤됨 (이때는 종이의 가운데가 화면 가운데보다 조금 아래)
 *   ready     = 의뢰서의 높이를 정하는 응답을 다 받았는지 (MapScreen.kt의 scrollReady): 장소 상세(GET /places/{placeId}, 실패도 포함)와,
 *               오늘 인증해 둔 곳이면 그 인증의 기록(활동 일지, 포인트 내역)까지. 받은 뒤에 띄워야 다 펼쳐진 크기를 알고 한 번에 펼칠 수 있음.
 *               PANEL_WAIT_MS(1.5초)가 지나도 안 오면 기다리지 않고 로딩 표시가 있는 채로 먼저 띄움
 *   onAppear  = 나타나기 시작할 때 한 번 부름. rodTop = 다 펼쳐진 윗막대의 위 끝이 지도 화면의 위 끝에서 내려온 거리(px, scrollRodTop).
 *               MapScreen이 이때 지도를 옮겨 그 장소의 핀을 의뢰서 위쪽 틈에 보이게 함 (ScrollPinLift.kt).
 *               한 번 열 때 한 번만 부름: 열린 채 높이가 바뀌어도(인증 직후, 사진을 올린 뒤) 다시 부르지 않음.
 *               ready를 못 기다리고 먼저 띄운 경우(1.5초)에는 부르지 않음: 높이가 아직 정해지지 않아서 윗막대의 자리가 곧 바뀜
 *   onDismiss = 다 감기고 사라진 뒤에 부름 (MapViewModel.closePlace)
 */
@Composable
internal fun QuestScrollPanel(
    ready: Boolean,
    onAppear: (rodTop: Float) -> Unit,
    onDismiss: () -> Unit,
    content: @Composable (appeared: Boolean, closing: Boolean, dragY: () -> Float) -> Unit,
) {
    val readyNow by rememberUpdatedState(ready) // 아래 LaunchedEffect 안에서 늘 최신 값을 읽게 함
    val onAppearNow by rememberUpdatedState(onAppear)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissDistance = with(density) { PANEL_DISMISS_DP.dp.toPx() } // 이만큼 넘게 내리면 닫힘
    val edge = with(density) { SCROLL_EDGE_DP.dp.toPx() } // 칸의 위 끝에서 윗막대까지의 여백(px)
    var rootHeight by remember { mutableIntStateOf(0) } // 지도 화면(탭바 위)의 높이(px). 나타나기 전의 칸을 화면 밖으로 치워 두는 데 씀
    var panelHeight by remember { mutableIntStateOf(0) } // 칸의 높이(px) = 다 펼쳐진 두루마리의 높이. 내용이 화면보다 길면 화면 높이
    var started by remember { mutableStateOf(false) } // 나타나기 시작했는지. 그 전에는 칸을 화면 아래에 치워 둠
    var appeared by remember { mutableStateOf(false) } // 두 막대가 다 나타났는지
    var dismissing by remember { mutableStateOf(false) } // 닫히는 중인지 (두 번 닫지 않게)
    // 나타난 정도. 0 = 안 보임, 1 = 다 나타남. 열릴 때 한 번만 0 → 1 (흐림과 크기에 같이 씀)
    var appear by remember { mutableFloatStateOf(0f) }
    // 손가락으로 아래로 끌어 내린 거리(px). 칸은 움직이지 않고, content가 이만큼 위 막대를 내리고 아래 막대를 올려서 종이를 감음.
    // 손가락으로 끌 때 바로 바뀌어야 해서 Animatable 대신 상태값을 씀
    var dragY by remember { mutableFloatStateOf(0f) }
    var fade by remember { mutableFloatStateOf(1f) } // 칸과 덮개의 불투명도. 닫을 때 1 → 0

    /**
     * 닫기: 두 막대가 가운데로 모이며 종이를 감은 뒤(content의 closing = true, ROLL_CLOSE_MS) 그 자리에서 흐려지며 사라지고 onDismiss.
     * 아래로 쓸기·덮개 누르기·뒤로 가기 모두 이 모션. 쓸어서 닫으면 손가락으로 감은 자리부터 이어서 마저 감음
     */
    fun dismiss() {
        if (dismissing) return
        dismissing = true // content에 closing으로 넘어가서 두 막대가 종이를 감기 시작함
        scope.launch {
            delay(ROLL_CLOSE_MS.toLong()) // 다 감길 때까지 기다림
            animate(1f, 0f, animationSpec = tween(PANEL_FADE_MS)) { v, _ -> fade = v }
            onDismiss()
        }
    }

    /** 손을 뗐을 때: 충분히 감았거나 빠르게 튕겨 내렸으면 마저 감고 닫음 (closesOnRelease). 아니면 다시 펼침(dragY → 0) */
    suspend fun settle(velocityY: Float) {
        if (closesOnRelease(dragY, velocityY, dismissDistance, scrollDragLimit(panelHeight))) {
            dismiss()
        } else {
            animate(dragY, 0f, animationSpec = tween(DRAG_BACK_MS)) { v, _ -> dragY = v }
        }
    }

    // 칸 안의 스크롤과 "끌어서 감기"를 이어 줌 (ModalBottomSheet의 끌어서 닫기와 같은 방식)
    val connection = remember {
        object : NestedScrollConnection {
            // 감겨 있을 때 위로 밀면, 내용을 스크롤하기 전에 종이부터 다시 펼침
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (dismissing || available.y >= 0f || dragY <= 0f) return Offset.Zero
                val before = dragY
                dragY = (dragY + available.y).coerceAtLeast(0f)
                return Offset(0f, dragY - before)
            }

            // 내용이 맨 위라 더 못 내려가면, 남은 만큼 위 막대를 끌어 내려 종이를 감음 (두 막대가 만나는 곳을 조금 지난 데까지만: scrollDragLimit)
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (dismissing || available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                dragY = (dragY + available.y).coerceAtMost(scrollDragLimit(panelHeight))
                return Offset(0f, available.y)
            }

            // 손을 뗐는데 감겨 있으면, 마저 감고 닫을지 다시 펼칠지 정함 (내용 스크롤 튕김은 막음)
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dismissing || dragY <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }

    // 상세가 오면(또는 1.5초가 지나면) 높이를 잰 뒤에 가운데 자리에서 나타남. 이때는 종이가 말려 있어서 맞붙은 두 막대만 보임
    LaunchedEffect(Unit) {
        // 상세(와 오늘 인증 기록)를 기다림 (최대 1.5초). settled = 그 안에 다 받았는지 = 지금 재는 높이가 다 펼쳐진 높이인지
        val settled = withTimeoutOrNull(PANEL_WAIT_MS) { snapshotFlow { readyNow }.first { it } } != null
        snapshotFlow { panelHeight }.first { it > 0 } // 높이를 잴 때까지
        // 상세가 막 도착했으면 그 내용으로 다시 그리고 잰 높이를 써야 하므로 두 프레임 기다림
        withFrameNanos { }
        withFrameNanos { }
        if (dismissing) return@LaunchedEffect // 기다리는 사이에 닫기 시작했으면 나타나지 않고 그대로 사라짐
        // 높이가 정해졌으면 윗막대가 올 자리를 알려 줌 → 지도가 이때 움직여 핀을 그 위쪽 틈으로 올림 (나타나고 펼쳐지는 동안 같이 움직임)
        if (settled) onAppearNow(scrollRodTop(rootHeight, panelHeight, edge))
        started = true
        animate(0f, 1f, animationSpec = tween(PANEL_APPEAR_MS, easing = FastOutSlowInEasing)) { v, _ -> appear = v }
        if (!dismissing) appeared = true // 나타나는 사이에 닫기 시작했으면 펼치지 않음
    }
    BackHandler(onBack = ::dismiss) // 뒤로 가기 = 닫기

    Box(Modifier.fillMaxSize().onSizeChanged { rootHeight = it.height }) {
        // 뒤의 옅은 덮개(8%). 지도는 그대로 보이고, 누르면 닫힘. 덮개가 지도 터치를 막아서 시트가 떠 있는 동안 손으로는 지도를 못 움직임
        // (나타날 때 핀을 올려 보이려고 지도가 한 번 움직이는 것은 MapScreen이 함: onAppear)
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = fade } // 닫을 때 같이 흐려짐
                .background(Color.Black.copy(alpha = 0.08f))
                .pointerInput(Unit) { detectTapGestures { dismiss() } },
        )
        // 칸은 화면 세로 가운데. 높이는 다 펼쳐진 두루마리만큼이고(화면보다 길면 화면 높이까지), 종이는 그 안에서 가운데부터 펼쳐짐
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .onSizeChanged { panelHeight = it.height }
                .graphicsLayer {
                    // 나타나기 전에는 화면 높이만큼 아래로 치워 둠 → 첫 화면에 번쩍 보이지 않고, 그 자리의 덮개를 눌러도 닫을 수 있음
                    translationY = if (started) 0f else rootHeight.toFloat()
                    // 열릴 때: 흐림 0 → 1, 크기 PANEL_APPEAR_SCALE → 1 (칸의 가운데 = 맞붙은 두 막대의 자리를 중심으로 살짝 커짐).
                    // 닫을 때: 다 감은 뒤 흐려지며 사라짐 (fade)
                    alpha = appear * fade
                    val scale = PANEL_APPEAR_SCALE + (1f - PANEL_APPEAR_SCALE) * appear
                    scaleX = scale
                    scaleY = scale
                }
                .nestedScroll(connection)
                .verticalScroll(rememberScrollState()),
        ) {
            content(appeared, dismissing) { dragY }
        }
    }
}
