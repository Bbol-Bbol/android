package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.UserQuestStatus
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.ui.map.QuestProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 홈 "진행 중인 퀘스트" 카드에 혼자 퀘스트와 내 같이 퀘스트를 섞는 순서와 같이 퀘스트 줄의 문구 */
class UserQuestHomeRowsTest {
    private val today = TEST_TODAY // 2026-12-02(수)

    /** 지도에서 수락한 혼자 퀘스트. distance = 내 위치에서의 거리(모르면 null) */
    private fun solo(id: Long, distance: Float?, arrived: Boolean = false) =
        QuestProgress(AcceptedQuest(id, "장소 $id", 37.57, 126.97, radius = 100, expectedPoint = 50), distance, arrived)

    /** 내 같이 퀘스트 (참여 중) */
    private fun together(
        id: Long,
        status: String,
        questDate: String,
        verified: Boolean = false,
        verifiedCount: Int = 0,
        memberCount: Int = 2,
        rewardPoint: Int = 0,
    ): UserQuestSummary = questSummary(
        id, status = status, isMember = true, verified = verified, memberCount = memberCount, rewardPoint = rewardPoint,
        questDate = questDate, recruitUntil = questDate, verifiedCount = verifiedCount,
    )

    private fun ids(rows: List<HomeProgressRow>): List<String> = rows.map {
        when (it) {
            is HomeProgressRow.Solo -> "s${it.progress.quest.placeId}"
            is HomeProgressRow.Together -> "t${it.quest.userQuestId}"
        }
    }

    @Test
    fun arrivedSoloFirstThenTodaysTogetherThenNearSoloThenTogetherByQuestDate() {
        val solos = listOf(
            solo(1, 800f),
            solo(2, 30f, arrived = true),
            solo(3, 200f),
            solo(4, null), // 거리를 모름: 가까운 순의 맨 뒤
        )
        val togethers = listOf(
            together(11, UserQuestStatus.RECRUITING, "2026-12-06"),
            together(12, UserQuestStatus.TODAY, "2026-12-02"), // 오늘 수행, 아직 인증 안 함
            together(13, UserQuestStatus.CLOSED, "2026-12-04"),
            together(14, UserQuestStatus.TODAY, "2026-12-02", verified = true, verifiedCount = 1), // 인증하고 다른 사람을 기다림
            together(15, UserQuestStatus.SUCCEEDED, "2026-12-02", verified = true, verifiedCount = 2, rewardPoint = 100), // 오늘 할 일 끝
            together(16, UserQuestStatus.SUCCEEDED, "2026-12-02", verifiedCount = 2), // 성공했지만 나는 아직: 오늘 인증하면 +100
        )
        assertEquals(
            listOf("s2", "t12", "t16", "s3", "s1", "s4", "t14", "t13", "t11", "t15"),
            ids(homeProgressRows(solos, togethers, today)),
        )
    }

    @Test
    fun withoutALocationSoloQuestsKeepTheirAcceptedOrder() {
        // 내 위치를 모르면 거리가 모두 null: 최근에 수락한 순(questProgresses의 순서) 그대로
        val solos = listOf(solo(5, null), solo(3, null), solo(9, null))
        assertEquals(listOf("s5", "s3", "s9"), ids(homeProgressRows(solos, emptyList(), today)))
    }

    @Test
    fun onlySoloOrOnlyTogetherQuestsAlsoMakeRows() {
        assertEquals(listOf("s1"), ids(homeProgressRows(listOf(solo(1, 10f)), emptyList(), today)))
        assertEquals(listOf("t7"), ids(homeProgressRows(emptyList(), listOf(together(7, UserQuestStatus.RECRUITING, "2026-12-05")), today)))
        assertTrue(homeProgressRows(emptyList(), emptyList(), today).isEmpty()) // 둘 다 없으면 카드가 안 보임
    }

    @Test
    fun endedAndFailedTogetherQuestsAreLeftOut() {
        val togethers = listOf(
            together(1, UserQuestStatus.ENDED, "2026-12-01"),
            together(2, UserQuestStatus.CANCELLED, "2026-12-03", memberCount = 1),
            together(3, UserQuestStatus.RECRUITING, "2026-12-05"),
        )
        assertEquals(listOf("t3"), ids(homeProgressRows(emptyList(), togethers, today)))
    }

    @Test
    fun theCardShowsThreeRowsAndItsTitleCountsThemAll() {
        assertEquals(3, HOME_PROGRESS_LIMIT)
        assertEquals("진행 중인 퀘스트 5", progressCardTitle(5))
        val rows = homeProgressRows(
            (1L..3L).map { solo(it, it * 100f) },
            listOf(together(11, UserQuestStatus.TODAY, "2026-12-02"), together(12, UserQuestStatus.RECRUITING, "2026-12-05")),
            today,
        )
        assertEquals(5, rows.size)
        // 카드에는 앞의 3줄: 오늘 인증할 같이 퀘스트가 가까운 혼자 퀘스트보다 앞
        assertEquals(listOf("t11", "s1", "s2"), ids(rows.take(HOME_PROGRESS_LIMIT)))
    }

    @Test
    fun aTogetherQuestIsDueTodayOnlyOnItsQuestDayBeforeIVerified() {
        assertTrue(isDueToday(together(1, UserQuestStatus.TODAY, "2026-12-02"), today))
        assertTrue(isDueToday(together(1, UserQuestStatus.SUCCEEDED, "2026-12-02", verifiedCount = 2), today))
        assertFalse(isDueToday(together(1, UserQuestStatus.TODAY, "2026-12-02", verified = true, verifiedCount = 1), today))
        assertFalse(isDueToday(together(1, UserQuestStatus.RECRUITING, "2026-12-05"), today))
        assertFalse(isDueToday(together(1, UserQuestStatus.TODAY, "2026-12-02"), today.plusDays(1))) // 날이 바뀜
    }

    @Test
    fun togetherRowsSayWhatIsLeftToDo() {
        // 수행일 전: 상태 · 인원 · 수행일
        assertEquals("모집 중 · 2/4명 · 12.05(토)", togetherRowSub(together(1, UserQuestStatus.RECRUITING, "2026-12-05"), today))
        assertEquals("모집 마감 · 3/4명 · 12.05(토)", togetherRowSub(together(1, UserQuestStatus.CLOSED, "2026-12-05", memberCount = 3), today))
        // 오늘 수행: 성공까지 남은 인증 수
        assertEquals("오늘 수행 · 1명 더 인증하면 성공", togetherRowSub(together(1, UserQuestStatus.TODAY, "2026-12-02", verifiedCount = 1), today))
        assertEquals("오늘 수행 · 2명 더 인증하면 성공", togetherRowSub(together(1, UserQuestStatus.TODAY, "2026-12-02"), today))
        assertEquals(
            "인증 완료 · 1명 더 인증하면 성공",
            togetherRowSub(together(1, UserQuestStatus.TODAY, "2026-12-02", verified = true, verifiedCount = 1), today),
        )
        assertEquals(
            "오늘 수행 · 함께 갈 친구를 초대해 주세요",
            togetherRowSub(together(1, UserQuestStatus.TODAY, "2026-12-02", memberCount = 1), today),
        )
        // 성공
        assertEquals(
            "성공 · +100점 받았어요",
            togetherRowSub(together(1, UserQuestStatus.SUCCEEDED, "2026-12-02", verified = true, verifiedCount = 2, rewardPoint = 100), today),
        )
        assertEquals(
            "성공 · 오늘은 이미 보너스를 받았어요",
            togetherRowSub(together(1, UserQuestStatus.SUCCEEDED, "2026-12-02", verified = true, verifiedCount = 2), today),
        )
        assertEquals("성공! 오늘 인증하면 +100점", togetherRowSub(together(1, UserQuestStatus.SUCCEEDED, "2026-12-02", verifiedCount = 2), today))
    }

    @Test
    fun theRightSideShowsTheBonusAndFinishedRowsGetACheck() {
        val waiting = together(1, UserQuestStatus.RECRUITING, "2026-12-05")
        assertEquals("+100점", togetherRowPoint(waiting))
        assertFalse(isTogetherDone(waiting))
        val earned = together(2, UserQuestStatus.SUCCEEDED, "2026-12-02", verified = true, verifiedCount = 2, rewardPoint = 100)
        assertEquals("+100점", togetherRowPoint(earned))
        assertTrue(isTogetherDone(earned))
        val noBonus = together(3, UserQuestStatus.SUCCEEDED, "2026-12-02", verified = true, verifiedCount = 2)
        assertEquals("0점", togetherRowPoint(noBonus)) // 하루 한 번 규칙으로 못 받음
        assertTrue(isTogetherDone(noBonus))
        // 성공했지만 나는 아직 인증 안 함: 할 일이 남음
        assertFalse(isTogetherDone(together(4, UserQuestStatus.SUCCEEDED, "2026-12-02", verifiedCount = 2)))
    }

    @Test
    fun everyRowSaysWhetherItIsPersonalOrAParty() {
        assertEquals("개인", ProgressKind.PERSONAL.label)
        assertEquals("파티", ProgressKind.PARTY.label)
        val rows = homeProgressRows(listOf(solo(1, 10f)), listOf(together(7, UserQuestStatus.RECRUITING, "2026-12-05")), today)
        assertEquals(listOf(ProgressKind.PERSONAL, ProgressKind.PARTY), rows.map(::progressKindOf))
    }

    @Test
    fun theHomeCardButtonsLeaveOneActionThatTheListTakesOnce() {
        assertNull(UserQuestListEntry.take()) // 카드(버튼 밖)를 누르면 남긴 것이 없어서 목록만 보임
        UserQuestListEntry.request(ListEntryAction.JOIN_BY_CODE)
        assertEquals(ListEntryAction.JOIN_BY_CODE, UserQuestListEntry.take())
        assertNull(UserQuestListEntry.take()) // 꺼내면 비워서 돌아와도 코드 창이 다시 뜨지 않음
        // 마지막으로 누른 버튼만 남음
        UserQuestListEntry.request(ListEntryAction.JOIN_BY_CODE)
        UserQuestListEntry.request(ListEntryAction.CREATE)
        assertEquals(ListEntryAction.CREATE, UserQuestListEntry.take())
        assertNull(UserQuestListEntry.take())
    }
}
