package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import com.bbolbbol.app.data.UserQuestNetwork
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.userQuestCall
import com.bbolbbol.app.ui.map.QuestRow
import com.bbolbbol.app.ui.mypage.CARD_H_PADDING
import com.bbolbbol.app.ui.mypage.CARD_V_PADDING
import com.bbolbbol.app.ui.mypage.CardHeader
import com.bbolbbol.app.ui.mypage.MyPageCard
import kotlin.coroutines.cancellation.CancellationException

/**
 * 홈의 "파티 퀘스트" 카드 (진행 중인 퀘스트 아래, 추천 퀘스트 위). 내가 참여한 파티는 위의 진행 중인 퀘스트 카드에 섞여 보이고,
 * 이 카드는 새 파티를 찾거나 시작하는 곳:
 *
 *   파티 퀘스트                                  전체 보기
 *   (발바닥) 광화문 카페 함께 인증                    1/4명
 *            12.05(토) 수행 · 12.04까지 모집
 *   (발바닥) ...                                     (최대 2줄)
 *   [ 코드로 참여 ]  [ 파티 만들기 ]
 *
 *   제목 줄·[전체 보기]  파티 퀘스트 목록 (모집 중인 공개 파티)
 *   파티 한 줄          그 파티의 상세 (홈이 연타 막기를 씌운 onOpenQuest)
 *   [코드로 참여]       목록을 열고 초대 코드 창을 바로 띄움
 *   [파티 만들기]       목록을 거쳐 만들기 화면으로 (뒤로 가면 목록)
 *
 * 모집 중인 파티가 없으면 줄 대신 NO_OPEN_PARTY_MESSAGE 한 줄. 아직 못 받았으면(null) 줄도 안내도 없이 버튼만.
 * 홈은 팀 파일이라 목록으로 가는 콜백(onOpenList)과 상세로 가는 콜백(onOpenQuest)만 받음.
 * 버튼은 목록이 열리자마자 이어서 할 일을 UserQuestListEntry에 남기고 onOpenList를 부름
 */
@Composable
internal fun UserQuestHomeCard(
    open: List<UserQuestSummary>?, // 공개 목록에서 받은 모집 중인 파티 (fetchOpenParties). 아직 못 받았으면 null
    mine: List<UserQuestSummary>, // 내가 참여한 진행 중인 파티 (홈 진행 중인 퀘스트 카드와 같은 목록)
    onOpenList: () -> Unit,
    onOpenQuest: (id: Long) -> Unit,
) {
    // 지금 보이는 화면에서만 누름이 먹게 함: 연타해도 같은 화면이 두 겹 쌓이지 않음.
    // 이어서 할 일도 이 안에서 남김: 누름이 버려졌는데 할 일만 남아 다음에 목록을 열 때 엉뚱하게 실행되는 일이 없게
    val openList = dropUnlessResumed(block = onOpenList)
    val joinByCode = dropUnlessResumed {
        UserQuestListEntry.request(ListEntryAction.JOIN_BY_CODE)
        onOpenList()
    }
    val create = dropUnlessResumed {
        UserQuestListEntry.request(ListEntryAction.CREATE)
        onOpenList()
    }
    val parties = remember(open, mine) { open?.let { homePartyRows(it, mine) } }
    MyPageCard {
        Column(Modifier.padding(bottom = CARD_V_PADDING)) {
            // 제목 줄 어디를 눌러도 목록 (홈의 다른 카드와 같은 방식)
            Box(Modifier.clickable(onClick = openList)) {
                CardHeader(title = "파티 퀘스트", action = "전체 보기", onAction = openList)
            }
            parties?.forEach { q ->
                QuestRow(
                    name = q.title,
                    sub = partyRowSub(q),
                    trailing = partyRowCount(q),
                    onClick = { onOpenQuest(q.userQuestId) },
                    horizontalPadding = CARD_H_PADDING,
                )
            }
            if (parties?.isEmpty() == true) {
                Text(
                    NO_OPEN_PARTY_MESSAGE,
                    Modifier.padding(horizontal = CARD_H_PADDING, vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING).padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = joinByCode, modifier = Modifier.weight(1f)) { Text("코드로 참여") }
                Button(onClick = create, modifier = Modifier.weight(1f)) { Text("파티 만들기") }
            }
        }
    }
}

/** 홈 파티 퀘스트 카드에 보이는 모집 중인 파티 수. 더 보려면 [전체 보기] */
internal const val HOME_PARTY_LIMIT = 2

/** 모집 중인 파티가 없을 때 파티 퀘스트 카드의 안내 */
internal const val NO_OPEN_PARTY_MESSAGE = "근처에 모집 중인 파티가 없어요. 직접 만들어 보세요."

/**
 * 공개 목록(open)에서 홈 카드에 보일 모집 중인 파티. 받은 순서(서버의 최신순) 그대로 앞에서 HOME_PARTY_LIMIT개.
 * 뺌: 내가 이미 참여한 것(isMember, 또는 내 진행 중 목록 mine에 있는 것: 목록을 받은 사이에 참여한 경우),
 *     지금 참여할 수 없는 것(모집이 끝났거나 이미 성공함, 정원이 참)
 */
internal fun homePartyRows(open: List<UserQuestSummary>, mine: List<UserQuestSummary>): List<UserQuestSummary> {
    val myIds = mine.mapTo(HashSet()) { it.userQuestId }
    return open.asSequence()
        .filterNot { it.isMember || it.userQuestId in myIds }
        .filter { canJoinNow(it.recruiting, it.status) && it.memberCount < it.capacity }
        .take(HOME_PARTY_LIMIT)
        .toList()
}

/** 모집 중인 파티 줄의 설명: "12.05(토) 수행 · 12.04까지 모집" (목록 카드와 같은 일정 줄) */
internal fun partyRowSub(q: UserQuestSummary): String = scheduleText(q.questDate, q.recruitUntil, q.recruiting)

/** 모집 중인 파티 줄의 오른쪽: "1/4명" */
internal fun partyRowCount(q: UserQuestSummary): String = "${q.memberCount}/${q.capacity}명"

/** 홈이 한 번에 받는 공개 파티 수. 내가 참여한 것과 정원이 찬 것을 빼고도 2개가 남도록 넉넉히 (서버 기본 쪽 크기) */
private const val HOME_PARTY_FETCH_SIZE = 20

/**
 * 홈 파티 퀘스트 카드에 보일 모집 중인 공개 파티를 받음 (목록 화면과 같은 GET /user-quests).
 * 내 위치를 알면 근처(NEAR_RADIUS_M 안), 모르면 전체. 실패하면 null:
 * 홈은 오류 배너를 띄우지 않고 전에 받은 목록을 그대로 둠 (파티를 못 받아도 나머지 홈은 그대로 보여야 함).
 * 홈 ViewModel이 다른 요청과 같이 async로 부르므로, 뜻밖의 예외도 여기서 삼켜서 홈 새로 고침 전체가 깨지지 않게 함
 */
internal suspend fun fetchOpenParties(lat: Double?, lng: Double?): List<UserQuestSummary>? = try {
    userQuestCall {
        if (lat != null && lng != null) {
            UserQuestNetwork.api.list(lat = lat, lng = lng, radius = UserQuestRules.NEAR_RADIUS_M, size = HOME_PARTY_FETCH_SIZE)
        } else {
            UserQuestNetwork.api.list(size = HOME_PARTY_FETCH_SIZE)
        }
    }.getOrNull()?.items
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
