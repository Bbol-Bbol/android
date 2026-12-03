package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.UserQuestStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 홈 파티 퀘스트 카드: 공개 목록에서 고르는 모집 중인 파티 2줄과 그 줄의 문구 */
class UserQuestHomeCardTest {
    @Test
    fun theCardShowsTheFirstTwoPartiesICanStillJoin() {
        val open = listOf(
            questSummary(1, isMember = true), // 내가 만들었거나 참여함
            questSummary(2, memberCount = 4, capacity = 4), // 정원이 참
            questSummary(3),
            questSummary(4, status = UserQuestStatus.CLOSED), // 모집 마감 (recruiting = false)
            questSummary(5, status = UserQuestStatus.SUCCEEDED, recruiting = true), // 당일 마감인데 이미 성공함
            questSummary(6),
            questSummary(7),
        )
        assertEquals(listOf(3L, 6L), homePartyRows(open, mine = emptyList()).map { it.userQuestId })
        assertEquals(2, HOME_PARTY_LIMIT)
    }

    @Test
    fun aPartyIJoinedSinceTheListArrivedIsLeftOutByMyActiveList() {
        // 공개 목록을 받은 뒤 참여해서 isMember가 아직 false여도, 내 진행 중 목록에 있으면 뺌
        val open = listOf(questSummary(3), questSummary(6), questSummary(7))
        val mine = listOf(questSummary(6, isMember = true))
        assertEquals(listOf(3L, 7L), homePartyRows(open, mine).map { it.userQuestId })
    }

    @Test
    fun withNothingToJoinTheCardSaysSo() {
        assertTrue(homePartyRows(emptyList(), emptyList()).isEmpty())
        assertTrue(homePartyRows(listOf(questSummary(1, isMember = true)), emptyList()).isEmpty())
        assertEquals("근처에 모집 중인 파티가 없어요. 직접 만들어 보세요.", NO_OPEN_PARTY_MESSAGE)
    }

    @Test
    fun aPartyRowShowsTheScheduleAndHowManyJoined() {
        // 기본 표본: 12.05(토) 수행, 12.04(금)까지 모집, 2/4명
        val q = questSummary(1)
        assertEquals("12.05(토) 수행 · 12.04까지 모집", partyRowSub(q))
        assertEquals("2/4명", partyRowCount(q))
        assertEquals("1/3명", partyRowCount(questSummary(2, memberCount = 1, capacity = 3)))
        // 당일 마감
        assertEquals("12.05(토) 수행 · 당일까지 모집", partyRowSub(questSummary(3, recruitUntil = "2026-12-05")))
    }
}
