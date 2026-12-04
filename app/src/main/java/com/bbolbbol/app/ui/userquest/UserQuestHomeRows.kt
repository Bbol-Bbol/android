package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bbolbbol.app.data.UserQuestNetwork
import com.bbolbbol.app.data.UserQuestStatus
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.userQuestCall
import com.bbolbbol.app.ui.map.QuestProgress
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.PlaceIcon
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

// =====================================================================================
// 홈 "진행 중인 퀘스트" 카드에 내 같이 퀘스트를 섞는 부품 (카드와 [전체 보기] 시트는 팀 파일 HomeScreen.kt).
//
//   개인 퀘스트   지도에서 [퀘스트 수락]을 누른 곳 (QuestStore, 거리·도착은 questProgresses). 줄에 "개인" 꼬리표(회색)
//   파티 퀘스트   내가 만들었거나 참여한, 아직 할 일이 남은 같이 퀘스트 (GET /users/me/user-quests?active=true). "파티" 꼬리표(보라)
// 두 종류가 한 카드에 섞여 보여서 모든 줄에 종류 꼬리표를 붙임 (ProgressKind). 발바닥·체크 모양은 그대로
//
// 순서 (homeProgressRows):
//   1. 도착해 있는 혼자 퀘스트            ([도착 완료]를 바로 누를 수 있음)
//   2. 오늘 수행이고 아직 인증 안 한 같이 퀘스트
//   3. 나머지 혼자 퀘스트, 가까운 순      (내 위치를 모르면 최근에 수락한 순 그대로)
//   4. 나머지 같이 퀘스트, 수행일이 가까운 순 (오늘 할 일을 다 마친 것은 맨 아래)
// 홈 카드는 앞의 3줄만 보이고, 더 있으면 [전체 보기]로 시트에서 전부 보임
// =====================================================================================

/** 홈 진행 중인 퀘스트 카드에 보이는 줄 수. 더 있으면 [전체 보기] */
internal const val HOME_PROGRESS_LIMIT = 3

/** 홈 진행 중인 퀘스트 카드의 한 줄: 혼자 퀘스트이거나 같이 퀘스트 */
internal sealed interface HomeProgressRow {
    /** 목록에서 줄을 구별하는 값 (Compose key). 한 줄이 빠져도 다른 줄의 상태가 섞이지 않게 */
    val rowKey: String

    /** 혼자 퀘스트 (지도에서 수락한 곳). 누르면 지도에서 그 장소, 도착해 있으면 [도착 완료] */
    data class Solo(val progress: QuestProgress) : HomeProgressRow {
        override val rowKey get() = "solo-${progress.quest.placeId}"
    }

    /** 내 같이 퀘스트. 누르면 같이 퀘스트 상세 */
    data class Together(val quest: UserQuestSummary) : HomeProgressRow {
        override val rowKey get() = "party-${quest.userQuestId}"
    }
}

/** 카드 제목: "진행 중인 퀘스트 4" (혼자 + 같이 모두 센 수) */
internal fun progressCardTitle(count: Int): String = "진행 중인 퀘스트 $count"

/** 홈에 보일 만한 같이 퀘스트 상태인지. 끝남·모집 실패는 할 일이 없어서 뺌 (서버의 active=true도 빼지만 날이 바뀐 사이를 위해 한 번 더) */
private fun isHomeStatus(status: String): Boolean = isOpen(status) || status == UserQuestStatus.SUCCEEDED

/** 오늘 내가 장소에 가서 인증해야 하는 같이 퀘스트인지: 오늘이 수행일이고 아직 인증하지 않았고 오늘 수행 중이거나 이미 성공함 */
internal fun isDueToday(q: UserQuestSummary, today: LocalDate): Boolean =
    isQuestDay(q.questDate, today) && !q.verified &&
        (q.status == UserQuestStatus.TODAY || q.status == UserQuestStatus.SUCCEEDED)

/** 오늘 할 일을 다 마친 같이 퀘스트인지: 성공했고 나도 인증함 (줄에 체크를 보이고 맨 아래로) */
internal fun isTogetherDone(q: UserQuestSummary): Boolean = q.status == UserQuestStatus.SUCCEEDED && q.verified

/**
 * 혼자 퀘스트와 같이 퀘스트를 홈에 보일 순서로 섞음 (순서는 파일 머리 주석).
 * 같은 무리 안에서 값이 같으면 받은 순서를 그대로 둠 (정렬이 안정적이라 혼자 퀘스트는 최근에 수락한 순, 같이 퀘스트는 서버의 최신순)
 */
internal fun homeProgressRows(solo: List<QuestProgress>, together: List<UserQuestSummary>, today: LocalDate): List<HomeProgressRow> {
    val (arrived, away) = solo.partition { it.arrived }
    val (dueToday, others) = together.filter { isHomeStatus(it.status) }.partition { isDueToday(it, today) }
    val nearFirst = away.sortedWith(compareBy(nullsLast<Float>()) { it.distance })
    val byQuestDate = others.sortedWith(compareBy<UserQuestSummary> { isTogetherDone(it) }.thenBy { parseDate(it.questDate) ?: LocalDate.MAX })
    return arrived.map(HomeProgressRow::Solo) +
        dueToday.map(HomeProgressRow::Together) +
        nearFirst.map(HomeProgressRow::Solo) +
        byQuestDate.map(HomeProgressRow::Together)
}

/**
 * 같이 퀘스트 줄의 설명 한 줄:
 *   모집 중 · 2/4명 · 12.12(토)            모집 마감 · 2/4명 · 12.12(토)
 *   오늘 수행 · 1명 더 인증하면 성공        인증 완료 · 1명 더 인증하면 성공
 *   오늘 수행 · 함께 갈 친구를 초대해 주세요 (아직 혼자)
 *   성공 · +100점 받았어요                  성공! 오늘 인증하면 +100점
 */
internal fun togetherRowSub(q: UserQuestSummary, today: LocalDate): String {
    val remaining = remainingToSuccess(q.verifiedCount)
    return when (q.status) {
        UserQuestStatus.RECRUITING, UserQuestStatus.CLOSED ->
            "${statusLabel(q.status)} · ${q.memberCount}/${q.capacity}명 · ${dayText(q.questDate)}"
        UserQuestStatus.TODAY -> when {
            q.verified -> "인증 완료 · ${remaining}명 더 인증하면 성공"
            q.memberCount < UserQuestRules.MIN_SUCCESS_MEMBERS -> "오늘 수행 · 함께 갈 친구를 초대해 주세요"
            else -> "오늘 수행 · ${remaining}명 더 인증하면 성공"
        }
        UserQuestStatus.SUCCEEDED -> when {
            q.rewardPoint > 0 -> "성공 · +${q.rewardPoint}점 받았어요"
            q.verified -> "성공 · 오늘은 이미 보너스를 받았어요"
            isQuestDay(q.questDate, today) -> "성공! 오늘 인증하면 +${UserQuestRules.BONUS_POINT}점"
            else -> "성공"
        }
        else -> statusLabel(q.status)
    }
}

/** 같이 퀘스트 줄의 오른쪽 점수: 받을(받은) 성공 보너스. 성공했는데 하루 한 번 규칙으로 못 받았으면 "0점" */
internal fun togetherRowPoint(q: UserQuestSummary): String = when {
    q.rewardPoint > 0 -> "+${q.rewardPoint}점"
    isTogetherDone(q) -> "0점"
    else -> "+${UserQuestRules.BONUS_POINT}점"
}

/** 홈 진행 중인 퀘스트 줄의 종류. 줄 이름 밑에 꼬리표(label)로 보임 */
internal enum class ProgressKind(val label: String) {
    PERSONAL("개인"), // 혼자 하는 퀘스트 (지도에서 수락한 곳)
    PARTY("파티"), // 파티 퀘스트 (같이 퀘스트)
}

/** 이 줄의 종류 꼬리표 */
internal fun progressKindOf(row: HomeProgressRow): ProgressKind = when (row) {
    is HomeProgressRow.Solo -> ProgressKind.PERSONAL
    is HomeProgressRow.Together -> ProgressKind.PARTY
}

/**
 * 꼬리표 바탕색. 색은 앱 색표(ui/theme)에서 꺼냄:
 *   개인 = 회색: 글자색(onSurface)을 흰 바탕에 8%만 섞은 연회색 (#EEEEF1 정도), 글자 onSurfaceVariant (대비 약 4.9:1)
 *   파티 = 보라: primaryContainer (#E8E3FF), 글자 onPrimaryContainer (대비 약 8.5:1)
 * 팀의 꼬리표 종류(TagKind)는 넓히지 않고 여기에만 둠
 */
@Composable
private fun ProgressKind.containerColor(): Color = when (this) {
    ProgressKind.PERSONAL -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f).compositeOver(MaterialTheme.colorScheme.surface)
    ProgressKind.PARTY -> MaterialTheme.colorScheme.primaryContainer
}

@Composable
private fun ProgressKind.contentColor(): Color = when (this) {
    ProgressKind.PERSONAL -> MaterialTheme.colorScheme.onSurfaceVariant
    ProgressKind.PARTY -> MaterialTheme.colorScheme.onPrimaryContainer
}

/** 종류 꼬리표 하나. 모양(동그란 알약, 글자 크기, 여백)은 팀의 퀘스트 줄 꼬리표(MapScreen.kt의 QuestTag)와 같게 */
@Composable
private fun ProgressKindTag(kind: ProgressKind, modifier: Modifier = Modifier) = Surface(
    modifier = modifier,
    color = kind.containerColor(),
    contentColor = kind.contentColor(),
    shape = CircleShape,
) {
    Text(kind.label, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/**
 * 홈 진행 중인 퀘스트 카드(와 [전체 보기] 시트)의 한 줄: 동그라미 | 이름 + 종류 꼬리표 + 설명 | 오른쪽 값이나 버튼.
 * 팀의 퀘스트 줄(MapScreen.kt의 QuestRow)과 같은 모양인데 꼬리표 색만 우리 것(ProgressKind)을 씀.
 * QuestRow의 꼬리표 색은 팀 enum(TagKind)으로만 정해져서, 팀 파일을 고치지 않으려고 같은 모양을 여기에 둠.
 * done이면 발바닥 대신 체크. action이 있으면 오른쪽 값 대신 그림 (개인 퀘스트의 [도착 완료])
 */
@Composable
internal fun ProgressQuestRow(
    kind: ProgressKind,
    name: String,
    sub: String,
    trailing: String,
    onClick: () -> Unit,
    horizontalPadding: Dp,
    category: String = "", // 장소 카테고리 코드. 왼쪽 아이콘(PlaceIcon) 색. 모르면 기본색
    done: Boolean = false,
    action: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null, // 꾹 누름 (개인 퀘스트: 포기 확인 창, ui/guide/QuestGiveUp.kt)
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (done) {
            Box(Modifier.size(40.dp).background(BbolPastels[3], CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        } else {
            PlaceIcon(category, 48.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressKindTag(kind, Modifier.padding(top = 4.dp))
            if (sub.isNotEmpty()) Text(
                // QuestRow와 같이: 붙어 있는 글자 사이에 줄바꿈 금지 문자(U+2060)를 넣어 띄어쓰기에서만 줄이 바뀌게 함
                sub.replace(Regex("(?<=\\S)(?=\\S)"), "\u2060"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (action != null) action() else Text(trailing, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * 진행 중인 퀘스트 카드의 파티 퀘스트 한 줄 ("파티" 꼬리표). 이름은 퀘스트 제목. 오늘 할 일을 다 마쳤으면 발바닥 대신 체크
 */
@Composable
internal fun UserQuestProgressRow(q: UserQuestSummary, today: LocalDate, onClick: () -> Unit, horizontalPadding: Dp) = ProgressQuestRow(
    kind = ProgressKind.PARTY,
    name = q.title,
    sub = togetherRowSub(q, today),
    trailing = togetherRowPoint(q),
    onClick = onClick,
    horizontalPadding = horizontalPadding,
    done = isTogetherDone(q),
)

/**
 * dropUnlessResumed(라이브러리)와 같은데 값을 하나 받는 동작용: 부르는 그때 이 화면이 맨 위(RESUMED)일 때만 action을 함.
 * 홈의 같이 퀘스트 줄을 연타하거나 [전체 보기] 시트에서 연타해도 상세가 두 겹 쌓이지 않게 함
 * (시트는 닫고 한 프레임 뒤에 넘어가므로 누를 때가 아니라 넘어가는 그때 봐야 함)
 */
@Composable
internal fun <T> resumedOnly(action: (T) -> Unit): (T) -> Unit {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latest by rememberUpdatedState(action)
    return remember(lifecycle) { { value: T -> if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) latest(value) } }
}

/** 홈이 한 번에 받는 내 같이 퀘스트 수 (서버 한 쪽의 최대). 아직 할 일이 남은 것만이라 이보다 많을 일은 거의 없음 */
private const val HOME_FETCH_SIZE = 50

/**
 * 홈에 섞을 내 같이 퀘스트(아직 할 일이 남은 것)를 받음. 실패하면 null:
 * 홈은 오류 배너를 띄우지 않고 전에 받은 목록을 그대로 둠 (같이 퀘스트를 못 받아도 혼자 퀘스트는 그대로 보여야 함).
 * 홈 ViewModel이 다른 요청과 같이 async로 부르므로, 뜻밖의 예외도 여기서 삼켜서 홈 새로 고침 전체가 깨지지 않게 함
 */
internal suspend fun fetchActiveUserQuests(): List<UserQuestSummary>? = try {
    userQuestCall { UserQuestNetwork.api.mine(active = true, size = HOME_FETCH_SIZE) }.getOrNull()?.items
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
