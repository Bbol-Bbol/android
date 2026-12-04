package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CreatorBrief
import com.bbolbbol.app.data.CreatorDetail
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.UserQuestCodes
import com.bbolbbol.app.data.UserQuestListResponse
import com.bbolbbol.app.data.UserQuestMemberItem
import com.bbolbbol.app.data.UserQuestSamples
import com.bbolbbol.app.data.UserQuestStatus
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.UserQuestVerifyResponse
import com.bbolbbol.app.ui.map.rejectMessage
import com.bbolbbol.app.ui.mypage.Paged
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UserQuestLogicTest {
    private val today = TEST_TODAY // 2026-12-02(수). 기본 표본 questDetail()의 수행일

    // ---------------- 상태와 날짜 ----------------

    @Test
    fun statusLabelsAndWhichStatesAreOpen() {
        assertEquals("모집 중", statusLabel(UserQuestStatus.RECRUITING))
        assertEquals("모집 마감", statusLabel(UserQuestStatus.CLOSED))
        assertEquals("오늘 수행", statusLabel(UserQuestStatus.TODAY))
        assertEquals("성공", statusLabel(UserQuestStatus.SUCCEEDED))
        assertEquals("끝남", statusLabel(UserQuestStatus.ENDED))
        assertEquals("모집 실패", statusLabel(UserQuestStatus.CANCELLED))
        assertEquals("NEW", statusLabel("NEW")) // 모르는 값은 그대로
        assertTrue(isOpen(UserQuestStatus.RECRUITING))
        assertTrue(isOpen(UserQuestStatus.CLOSED))
        assertTrue(isOpen(UserQuestStatus.TODAY))
        assertFalse(isOpen(UserQuestStatus.SUCCEEDED))
        assertFalse(isOpen(UserQuestStatus.ENDED))
        assertFalse(isOpen(UserQuestStatus.CANCELLED))
    }

    @Test
    fun scheduleShowsTheQuestDayAndTheRecruitDeadlineOnlyWhileRecruiting() {
        assertEquals("12.12(토) 수행 · 12.11까지 모집", scheduleText("2026-12-12", "2026-12-11", recruiting = true))
        assertEquals("12.12(토) 수행 · 당일까지 모집", scheduleText("2026-12-12", "2026-12-12", recruiting = true))
        assertEquals("12.12(토) 수행", scheduleText("2026-12-12", "2026-12-11", recruiting = false)) // 모집 마감은 꼬리표가 알림
        assertEquals("12.12(토)", dayText("2026-12-12"))
        assertEquals("12.11", shortDayText("2026-12-11"))
        assertEquals("12월 13일(일)", longDayText("2026-12-13"))
        assertEquals("2026.12.01", dateText("2026-12-01T09:30:00")) // 시각이 붙어 있으면 날짜만
        assertEquals("이상한값", dayText("이상한값")) // 읽을 수 없는 날짜는 그대로
        assertEquals("참여 2/4명", memberCountText(2, 4))
    }

    @Test
    fun theDetailRowsShowTheRecruitDeadlineAndTheVerifiedCountOnTheQuestDay() {
        assertEquals("12.04(금)까지", recruitLine(questDetail(status = UserQuestStatus.RECRUITING, recruitUntil = "2026-12-04", recruiting = true)))
        assertEquals("마감", recruitLine(questDetail(status = UserQuestStatus.CLOSED, recruiting = false)))
        assertEquals("참여 2/4명", detailMemberLine(questDetail(status = UserQuestStatus.RECRUITING, recruiting = true)))
        // 수행일 당일과 성공한 뒤에는 인증한 사람 수도
        assertEquals("참여 2/4명 · 인증 1명", detailMemberLine(questDetail(status = UserQuestStatus.TODAY)))
        assertEquals("참여 2/4명 · 인증 2명", detailMemberLine(questDetail(status = UserQuestStatus.SUCCEEDED, verified = true)))
    }

    @Test
    fun statusChipColorsAreSharedByTheListAndTheDetail() {
        assertEquals(StatusTone.ACTIVE, statusTone(UserQuestStatus.TODAY))
        assertEquals(StatusTone.WAITING, statusTone(UserQuestStatus.RECRUITING))
        assertEquals(StatusTone.WAITING, statusTone(UserQuestStatus.CLOSED))
        assertEquals(StatusTone.SUCCESS, statusTone(UserQuestStatus.SUCCEEDED))
        assertEquals(StatusTone.MUTED, statusTone(UserQuestStatus.ENDED))
        assertEquals(StatusTone.MUTED, statusTone(UserQuestStatus.CANCELLED))
        assertEquals(StatusTone.MUTED, statusTone("NEW")) // 모르는 값
    }

    @Test
    fun remainingToSuccessCountsDownToTwoVerifiedPeople() {
        assertEquals(2, remainingToSuccess(0))
        assertEquals(1, remainingToSuccess(1))
        assertEquals(0, remainingToSuccess(2))
        assertEquals(0, remainingToSuccess(5)) // 성공 뒤에 더 인증해도 0
    }

    @Test
    fun onlyRecruitingQuestsThatHaveNotSucceededCanBeJoined() {
        assertTrue(canJoinNow(recruiting = true, status = UserQuestStatus.RECRUITING))
        assertTrue(canJoinNow(recruiting = true, status = UserQuestStatus.TODAY)) // 마감 = 수행일이면 당일에도 참여
        assertFalse(canJoinNow(recruiting = true, status = UserQuestStatus.SUCCEEDED)) // 성공한 뒤에는 새로 참여 못 함
        assertFalse(canJoinNow(recruiting = false, status = UserQuestStatus.CLOSED))
        assertFalse(canJoinNow(recruiting = false, status = UserQuestStatus.TODAY))
    }

    // ---------------- 만든 사람 카드 ----------------

    private val categoryNames = mapOf("CAFE" to "카페", "PARK" to "공원", "LIBRARY" to "도서관")

    @Test
    fun creatorCardShowsOnlyTheValuesThatArePresent() {
        assertEquals(
            "뽈뽈이 · 20대 · 여성 · 관심 카페, 공원",
            creatorLine(CreatorDetail("뽈뽈이", "TWENTIES", "FEMALE", listOf("CAFE", "PARK")), categoryNames),
        )
        // 연령대를 비공개로 골랐거나 퀘스트에서 끈 값은 서버가 null로 줌
        assertEquals("종로탐험가 · 남성 · 관심 도서관", creatorLine(CreatorDetail("종로탐험가", null, "MALE", listOf("LIBRARY")), categoryNames))
        assertEquals("서촌러", creatorLine(CreatorDetail("서촌러", null, null, emptyList()), categoryNames))
        // 혹시 "비공개" 값이 그대로 와도 보여 주지 않음
        assertEquals("누군가 · 50대 이상", creatorLine(CreatorDetail("누군가", "FIFTIES_PLUS", "UNDISCLOSED", emptyList()), categoryNames))
        assertEquals("30대", creatorLine(CreatorDetail("", "THIRTIES", null, emptyList()), categoryNames))
        assertNull(publicAgeText("UNDISCLOSED"))
        assertNull(publicAgeText("SOMETHING_NEW"))
        assertNull(publicGenderText(null))
        assertNull(publicGenderText("UNDISCLOSED"))
    }

    @Test
    fun interestsFallBackToTheCodeWhenTheCategoryNamesAreMissing() {
        // 카테고리 이름을 못 받았거나(빈 맵) 모르는 코드가 오면 코드 그대로
        assertEquals("관심 CAFE, 새카테고리", interestsText(listOf("CAFE", "새카테고리"), mapOf("PARK" to "공원")))
        assertEquals("관심 카페, 공원", interestsText(listOf("CAFE", "PARK"), categoryNames))
        assertNull(interestsText(emptyList(), categoryNames))
    }

    @Test
    fun listCardShowsTheBriefCreatorWithoutInterests() {
        assertEquals("뽈뽈이 · 20대 · 여성", creatorBriefLine(CreatorBrief("뽈뽈이", "TWENTIES", "FEMALE")))
        assertEquals("탈퇴한 사용자", creatorBriefLine(CreatorBrief("탈퇴한 사용자", null, null)))
    }

    @Test
    fun theListCardShowsMyStateOnlyForQuestsIJoined() {
        assertNull(myStateLine(questSummary(1, isMember = false), today))
        assertEquals("참여 중", myStateLine(questSummary(1, isMember = true), today))
        assertEquals("참여 중", myStateLine(questSummary(1, status = UserQuestStatus.CLOSED, isMember = true), today))
        // 오늘 수행: 인증 전이면 할 일, 인증했으면 몇 명 더 인증하면 성공하는지 (verifiedCount로 셈)
        val todays = questSummary(1, status = UserQuestStatus.TODAY, isMember = true, questDate = "2026-12-02", recruitUntil = "2026-12-01")
        assertEquals("오늘 수행일 · 장소에서 인증해 주세요", myStateLine(todays, today))
        assertEquals("인증 완료 · 1명 더 인증하면 성공", myStateLine(todays.copy(verified = true, verifiedCount = 1), today))
        // 성공: 받은 점수, 하루 한 번 규칙으로 못 받음, 아직 인증 안 함(수행일 당일이면 지금 인증하면 받음)
        val succeeded = todays.copy(status = UserQuestStatus.SUCCEEDED, verifiedCount = 2)
        assertEquals("성공 · +100점을 받았어요", myStateLine(succeeded.copy(verified = true, rewardPoint = 100), today))
        assertEquals("성공 · 점수 없이 완료했어요", myStateLine(succeeded.copy(verified = true, rewardPoint = 0), today))
        assertEquals("성공! 오늘 안에 인증하면 +100점", myStateLine(succeeded, today))
        assertEquals("성공했지만 인증하지 않아서 점수는 없어요", myStateLine(succeeded, today.plusDays(1)))
        // 끝남, 모집 실패
        assertEquals("인증하지 못하고 끝났어요", myStateLine(questSummary(1, status = UserQuestStatus.ENDED, isMember = true), today))
        assertEquals(
            "인증했지만 함께 인증한 사람이 없어 끝났어요",
            myStateLine(questSummary(1, status = UserQuestStatus.ENDED, isMember = true, verified = true), today),
        )
        assertEquals("함께할 사람이 없어 모집에 실패했어요", myStateLine(questSummary(1, status = UserQuestStatus.CANCELLED, isMember = true), today))
    }

    // ---------------- 버튼 상태 ----------------

    /** 모집 중(12.05 수행, 12.04까지 모집)인 퀘스트 */
    private fun recruitingDetail(
        isMember: Boolean = true,
        isCreator: Boolean = false,
        verified: Boolean = false,
        memberCount: Int = 2,
        capacity: Int = 4,
        members: List<UserQuestMemberItem>? = null,
    ) = if (members == null) {
        questDetail(
            status = UserQuestStatus.RECRUITING, questDate = "2026-12-05", recruitUntil = "2026-12-04", recruiting = true,
            isMember = isMember, isCreator = isCreator, verified = verified, memberCount = memberCount, capacity = capacity,
        )
    } else {
        questDetail(
            status = UserQuestStatus.RECRUITING, questDate = "2026-12-05", recruitUntil = "2026-12-04", recruiting = true,
            isMember = isMember, isCreator = isCreator, verified = verified, memberCount = memberCount, capacity = capacity, members = members,
        )
    }

    @Test
    fun aNonMemberCanJoinARecruitingQuestThatIsNotFull() {
        val a = actionsFor(recruitingDetail(isMember = false, memberCount = 2, capacity = 4), today)
        assertTrue(a.join.enabled)
        assertFalse(a.cancel.visible)
        assertFalse(a.verify.visible)
        assertTrue(a.share.enabled) // 참여하지 않은 사람에게도 [공유하기]가 보임
        assertTrue(a.report.enabled)
        assertFalse(a.edit.visible)
        assertFalse(a.delete.visible)
    }

    @Test
    fun aFullQuestShowsWhyItCannotBeJoined() {
        val a = actionsFor(recruitingDetail(isMember = false, memberCount = 4, capacity = 4), today)
        assertEquals(Act.Disabled("정원이 가득 찼어요."), a.join)
    }

    @Test
    fun nobodyCanJoinAfterTheDeadlineOrOnceTheQuestSucceeded() {
        val cases = listOf(
            UserQuestStatus.CLOSED to false, UserQuestStatus.TODAY to false, UserQuestStatus.ENDED to false,
            UserQuestStatus.CANCELLED to false,
            UserQuestStatus.SUCCEEDED to true, // 마감 = 수행일이라 아직 모집 기간이어도 성공했으면 못 들어감
        )
        for ((status, recruiting) in cases) {
            val a = actionsFor(questDetail(isMember = false, status = status, recruiting = recruiting), today)
            assertFalse(status, a.join.visible)
            assertFalse(status, a.share.visible) // 모집이 끝난 퀘스트의 초대 코드는 쓸모가 없음
        }
        // 마감 = 수행일 = 오늘이면 오늘 수행이면서 아직 참여할 수 있음
        val sameDay = actionsFor(questDetail(isMember = false, status = UserQuestStatus.TODAY, recruitUntil = "2026-12-02", recruiting = true), today)
        assertTrue(sameDay.join.enabled)
        assertTrue(sameDay.share.enabled)
    }

    @Test
    fun beforeTheQuestDayVerifyIsShownButTellsWhenItOpensAndCancelFollowsTheDeadline() {
        val recruiting = actionsFor(recruitingDetail(), today)
        assertEquals(Act.Disabled(QUEST_DAY_ONLY_MESSAGE), recruiting.verify)
        assertTrue(recruiting.cancel.enabled) // 모집 중에는 취소할 수 있음
        assertFalse(recruiting.join.visible)
        assertTrue(recruiting.report.enabled)
        assertFalse(recruiting.edit.visible)
        assertFalse(recruiting.delete.visible)
        // 모집이 끝나고 수행일을 기다림: 인증은 아직, 취소는 이제 못 함
        val closed = actionsFor(questDetail(status = UserQuestStatus.CLOSED, questDate = "2026-12-05", recruiting = false), today)
        assertEquals(Act.Disabled(QUEST_DAY_ONLY_MESSAGE), closed.verify)
        assertFalse(closed.cancel.visible)
    }

    @Test
    fun onTheQuestDayAMemberCanVerify() {
        val a = actionsFor(questDetail(), today) // 오늘 수행, 모집은 어제 끝남
        assertTrue(a.verify.enabled)
        assertFalse(a.cancel.visible) // 모집이 끝나서 취소할 수 없음
        assertFalse(a.join.visible)
        // 마감 = 수행일이면 인증 전에는 오늘도 취소할 수 있음
        assertTrue(actionsFor(questDetail(recruitUntil = "2026-12-02", recruiting = true), today).cancel.enabled)
    }

    @Test
    fun whenRecruitingClosedTheMemberIsToldWhyCancelIsGone() {
        // 오늘 수행, 모집 마감: 취소 버튼 대신 안내
        assertEquals(CANCEL_CLOSED_MESSAGE, cancelClosedNotice(questDetail(), today))
        assertEquals(
            CANCEL_CLOSED_MESSAGE,
            cancelClosedNotice(questDetail(status = UserQuestStatus.CLOSED, questDate = "2026-12-05", recruiting = false), today),
        )
        assertEquals(CANCEL_CLOSED_MESSAGE, cancelClosedNotice(questDetail(status = UserQuestStatus.SUCCEEDED), today))
        // 모집 중이면 취소 버튼이 있으니 안내 없음
        assertNull(cancelClosedNotice(recruitingDetail(), today))
        assertNull(cancelClosedNotice(questDetail(recruitUntil = "2026-12-02", recruiting = true), today))
        // 만든 사람, 인증한 사람, 참여하지 않은 사람, 끝난 퀘스트는 안내 없음
        assertNull(cancelClosedNotice(questDetail(isCreator = true), today))
        assertNull(cancelClosedNotice(questDetail(verified = true), today))
        assertNull(cancelClosedNotice(questDetail(isMember = false), today))
        assertNull(cancelClosedNotice(questDetail(status = UserQuestStatus.SUCCEEDED), today.plusDays(1)))
        for (status in listOf(UserQuestStatus.ENDED, UserQuestStatus.CANCELLED)) {
            assertNull(status, cancelClosedNotice(questDetail(status = status), today.plusDays(1)))
        }
    }

    @Test
    fun afterVerifyingTheMemberCanNeitherVerifyAgainNorCancel() {
        val a = actionsFor(questDetail(verified = true, recruitUntil = "2026-12-02", recruiting = true), today)
        assertFalse(a.verify.visible)
        assertFalse(a.cancel.visible)
        assertTrue(a.share.enabled) // 아직 모집 중이라 친구를 더 부를 수 있음
    }

    @Test
    fun afterTheQuestSucceededAMemberWhoHasNotVerifiedCanStillVerifyThatDay() {
        val succeeded = questDetail(status = UserQuestStatus.SUCCEEDED, verified = false)
        val a = actionsFor(succeeded, today)
        assertTrue(a.verify.enabled) // 성공 뒤 같은 날 인증해도 +100
        assertFalse(a.cancel.visible)
        // 수행일이 지나면 숨김 (서버도 ENDED가 아니라 SUCCEEDED로 남지만 인증은 못 함)
        assertFalse(actionsFor(succeeded, today.plusDays(1)).verify.visible)
    }

    @Test
    fun theCreatorCanEditAndDeleteButNotCancelOrReport() {
        val a = actionsFor(recruitingDetail(isCreator = true), today)
        assertTrue(a.edit.enabled)
        assertTrue(a.delete.enabled)
        assertFalse(a.cancel.visible) // 만든 사람은 취소할 수 없고 삭제함
        assertFalse(a.report.visible)
        assertEquals(Act.Disabled(QUEST_DAY_ONLY_MESSAGE), a.verify)
        assertTrue(a.share.enabled)
        // 오늘 수행: 만든 사람도 인증함
        assertTrue(actionsFor(questDetail(isCreator = true), today).verify.enabled)
        assertTrue(actionsFor(questDetail(isCreator = true), today).edit.enabled) // 성공 전에는 고칠 수 있음
    }

    @Test
    fun aFinishedQuestKeepsOnlyDeleteForTheCreatorAndReportForOthers() {
        for (status in listOf(UserQuestStatus.SUCCEEDED, UserQuestStatus.ENDED, UserQuestStatus.CANCELLED)) {
            // 수행일이 지난 뒤에 봄
            val mine = actionsFor(questDetail(isCreator = true, status = status, verified = true), today.plusDays(1))
            assertFalse(status, mine.edit.visible)
            assertTrue(status, mine.delete.enabled)
            assertFalse(status, mine.verify.visible)
            val joined = actionsFor(questDetail(status = status, verified = false), today.plusDays(1))
            assertFalse(status, joined.verify.visible)
            assertFalse(status, joined.cancel.visible)
            assertTrue(status, joined.report.enabled)
        }
    }

    @Test
    fun theCreatorCanKickOnlyUnverifiedOthersWithAUserIdWhileRecruiting() {
        val others = listOf(
            member("만든이", userId = 1, isCreator = true, isMe = true, verified = true),
            member("대기중", userId = 2, verified = false),
            member("인증함", userId = 3, verified = true),
            member("번호없음", userId = null, verified = false),
        )
        val d = recruitingDetail(isCreator = true, memberCount = 4, members = others)
        assertEquals(listOf(false, true, false, false), others.map { canKick(d, it) })
        // 만든 사람이 아니면 아무도 못 내보냄
        val asMember = recruitingDetail(isCreator = false, members = others)
        assertTrue(others.none { canKick(asMember, it) })
        // 모집이 끝났거나 끝난 퀘스트에서는 못 내보냄
        assertTrue(others.none { canKick(questDetail(isCreator = true, status = UserQuestStatus.CLOSED, recruiting = false, members = others), it) })
        assertTrue(others.none { canKick(questDetail(isCreator = true, status = UserQuestStatus.ENDED, members = others), it) })
    }

    // ---------------- 상태 안내와 인증 결과 ----------------

    @Test
    fun beforeTheQuestDayTheNoticeSaysWhenToMeet() {
        val meet = "12월 5일(토)에 만나요! 그날 장소에서 2명 이상 인증하면 인증한 사람 모두 +100점을 받아요(하루 한 번)."
        assertEquals(meet, statusNotice(recruitingDetail(), today))
        assertEquals(meet, statusNotice(questDetail(status = UserQuestStatus.CLOSED, questDate = "2026-12-05", recruiting = false), today))
        assertNull(statusNotice(recruitingDetail(isMember = false), today)) // 참여하지 않은 사람에게는 [참여하기]와 일정이 알림
    }

    @Test
    fun aCreatorAloneWhileRecruitingIsToldToInviteBeforeTheDeadline() {
        val alone = listOf(member("종로탐험가", userId = 1, isCreator = true, isMe = true))
        val notice = statusNotice(recruitingDetail(isCreator = true, memberCount = 1, members = alone), today)
        assertEquals("12월 4일(금)까지 함께할 친구가 참여하지 않으면 모집에 실패해요. 초대 코드를 나눠 보세요.", notice)
    }

    @Test
    fun onTheQuestDayTheNoticeCountsTheVerificationsLeft() {
        // 만든 사람이 인증했고 나는 아직 (인증 1명)
        assertEquals(
            "오늘이 수행일이에요! 1명 더 인증하면 성공하고, 인증한 사람은 모두 +100점을 받아요(하루 한 번).",
            statusNotice(questDetail(), today),
        )
        // 아무도 인증하지 않음
        val nobody = listOf(member("a", isCreator = true), member("b", userId = 2, isMe = true))
        assertEquals(
            "오늘이 수행일이에요! 2명 더 인증하면 성공하고, 인증한 사람은 모두 +100점을 받아요(하루 한 번).",
            statusNotice(questDetail(members = nobody), today),
        )
        // 내가 먼저 인증함
        val meFirst = listOf(member("a", isCreator = true), member("b", userId = 2, isMe = true, verified = true))
        assertEquals(
            "인증을 마쳤어요. 1명 더 인증하면 성공하고, 인증한 사람은 모두 +100점을 받아요(하루 한 번).",
            statusNotice(questDetail(verified = true, members = meFirst), today),
        )
        assertNull(statusNotice(questDetail(isMember = false), today))
    }

    @Test
    fun aCreatorAloneOnTheQuestDayIsToldThatVerifyingAloneIsNotEnough() {
        val alone = listOf(member("종로탐험가", userId = 1, isCreator = true, isMe = true))
        val notice = statusNotice(
            questDetail(isCreator = true, memberCount = 1, members = alone, recruitUntil = "2026-12-02", recruiting = true),
            today,
        )
        assertEquals("아직 혼자예요. 오늘 친구가 참여해서 함께 인증해야 성공해요. 초대 코드를 나눠 보세요.", notice)
    }

    @Test
    fun noticeForASucceededQuestShowsThePointsOrWhatToDo() {
        val succeeded = questDetail(status = UserQuestStatus.SUCCEEDED)
        assertEquals("파티 성공! +100점을 받았어요.", statusNotice(succeeded.copy(verified = true, myRewardPoint = 100), today))
        // 상세는 나중에 다시 볼 수도 있으니 "오늘"이 아니라 "그날"임 (인증 직후의 안내만 "오늘")
        assertEquals("파티 성공! 그날 이미 성공 보너스를 받아서 점수는 없어요.", statusNotice(succeeded.copy(verified = true), today))
        // 아직 인증하지 않음: 수행일 당일이면 지금 인증하면 받음
        assertEquals("파티가 성공했어요! 오늘 안에 장소에서 인증하면 +100점을 받아요.", statusNotice(succeeded, today))
        assertEquals("파티는 성공했지만 인증하지 않아서 점수는 없어요.", statusNotice(succeeded, today.plusDays(1)))
        assertEquals("파티원이 함께 인증해서 성공한 퀘스트예요.", statusNotice(questDetail(status = UserQuestStatus.SUCCEEDED, isMember = false), today))
    }

    @Test
    fun noticeForAnEndedOrFailedQuest() {
        assertEquals("수행일이 지났어요. 2명 이상 인증하지 못해서 점수 없이 끝났어요.", statusNotice(questDetail(status = UserQuestStatus.ENDED), today))
        assertEquals("끝난 퀘스트예요.", statusNotice(questDetail(status = UserQuestStatus.ENDED, isMember = false), today))
        assertEquals("모집 마감까지 함께할 사람이 없어서 모집에 실패했어요.", statusNotice(questDetail(status = UserQuestStatus.CANCELLED), today))
        assertEquals("모집에 실패한 퀘스트예요.", statusNotice(questDetail(status = UserQuestStatus.CANCELLED, isMember = false), today))
    }

    @Test
    fun anActionErrorThatTheButtonAlreadyShowsIsHiddenSoItAppearsOnce() {
        val full = recruitingDetail(isMember = false, members = emptyList(), memberCount = 4, capacity = 4)
        assertEquals(Act.Disabled(QUEST_FULL_MESSAGE), actionsFor(full, today).join)
        assertNull(visibleActionError(QUEST_FULL_MESSAGE, full, today)) // 버튼 아래에 같은 이유가 이미 있음
        assertEquals("이미 인증했어요.", visibleActionError("이미 인증했어요.", full, today)) // 다른 오류는 그대로
        assertNull(visibleActionError(null, full, today))
        // 자리가 있어서 버튼 아래에 이유가 없으면 오류가 보임. 상세가 없을 때도 그대로
        val open = recruitingDetail(isMember = false, members = emptyList())
        assertEquals(QUEST_FULL_MESSAGE, visibleActionError(QUEST_FULL_MESSAGE, open, today))
        assertEquals(QUEST_FULL_MESSAGE, visibleActionError(QUEST_FULL_MESSAGE, null, today))
        // 수행일 전의 [도착 인증] 아래 이유도 마찬가지: 서버의 "수행일이 아님"(4001) 문구와 같은 문장
        val before = recruitingDetail()
        val notQuestDay = questErrorMessage(ApiException(UserQuestCodes.NOT_QUEST_DAY, "수행일이 아닙니다."))
        assertEquals(QUEST_DAY_ONLY_MESSAGE, notQuestDay)
        assertNull(visibleActionError(notQuestDay, before, today))
    }

    @Test
    fun theSuccessMessageShowsThePointsOrWhyThereAreNone() {
        fun r(earned: Int) = UserQuestVerifyResponse("2026-12-02T12:00:00", true, earned, 130, 0)
        assertEquals("파티 성공! +100점을 받았어요.", verifySuccessMessage(r(100)))
        assertEquals("파티 성공! 오늘은 이미 성공 보너스를 받아서 점수는 없어요.", verifySuccessMessage(r(0)))
    }

    @Test
    fun theBannerAfterAVerifyThatDidNotYetSucceedIsOneShortLine() {
        // 몇 명 더 인증하면 성공하는지는 바로 아래 상태 안내가 알림: 배너에도 쓰면 같은 뜻이 두 번 보임
        assertEquals("인증했어요.", VERIFIED_NOTICE)
        val meFirst = listOf(member("a", isCreator = true), member("b", userId = 2, isMe = true, verified = true))
        val card = statusNotice(questDetail(verified = true, members = meFirst), today)!!
        assertTrue(card.contains("1명 더 인증하면 성공")) // 자세한 안내는 카드에 있음
        assertFalse(VERIFIED_NOTICE.contains("명"))
    }

    // ---------------- 공유와 초대 코드 ----------------

    @Test
    fun shareTextHasTheTitlePlaceQuestDayDeadlineAndTheCode() {
        val d = questDetail(shareCode = "ABC234", questDate = "2026-12-12", recruitUntil = "2026-12-11")
        assertEquals("[뽈뽈] 광화문 카페 같이 인증", shareSubject(d))
        val text = shareText(d)
        assertTrue(text, text.contains("「광화문 카페 같이 인증」"))
        assertTrue(text, text.contains("장소: 뽈뽈 테스트 카페 광화문점 (서울 종로구 세종대로 1)"))
        assertTrue(text, text.contains("수행일: 12월 12일(토) (그날 장소에서 함께 인증해요)"))
        assertTrue(text, text.contains("모집 마감: 12월 11일(금)까지"))
        assertTrue(text, text.contains("초대 코드: ABC234"))
        assertTrue(text, text.contains("뽈뽈 파티 퀘스트에 초대해요!"))
        assertTrue(text, text.contains("홈의 [파티 퀘스트] 카드에서 [코드로 참여]"))
    }

    @Test
    fun shareTextHasNoCoordinates() {
        // 장소 이름과 주소만 담고 좌표(lat 37.5725, lng 126.9765)는 담지 않음
        val text = shareText(questDetail())
        assertFalse(text, text.contains("37.57"))
        assertFalse(text, text.contains("126.97"))
    }

    @Test
    fun shareCodeInputIsNormalizedAndChecked() {
        assertEquals("ABC234", normalizeShareCode("  abc 234\n"))
        assertTrue(isValidShareCode("ABC234"))
        assertFalse(isValidShareCode("ABC23")) // 5자리
        assertFalse(isValidShareCode("ABC2345")) // 7자리
        assertFalse(isValidShareCode("ABC10O")) // 서버가 만들지 않는 글자(1, 0, O)
        assertFalse(isValidShareCode("ABC23!"))
    }

    @Test
    fun theExampleCodeInTheFieldIsAValidCode() {
        // 입력칸에 예시로 보이는 코드를 그대로 넣었을 때 거절되면 안 됨 (0, O, 1, I가 들어 있지 않아야 함)
        assertTrue(SHARE_CODE_EXAMPLE, isValidShareCode(SHARE_CODE_EXAMPLE))
        assertNull(shareCodeProblem(extractShareCode(SHARE_CODE_EXAMPLE)))
        assertTrue(SHARE_CODE_EXAMPLE.all { it in UserQuestRules.SHARE_CODE_ALPHABET })
    }

    @Test
    fun theCodeIsPickedOutOfAWholePastedShareText() {
        val text = shareText(questDetail(shareCode = "ABC234"))
        assertEquals("ABC234", extractShareCode(text))
        // 메신저가 줄바꿈을 공백으로 바꾸거나 소문자로 와도, 표시와 코드 사이가 달라도 찾음
        assertEquals("ABC234", extractShareCode(text.replace("\n", " ").lowercase()))
        assertEquals("ABC234", extractShareCode("초대 코드 : abc234"))
        // 이름을 바꾸기 전(같이 퀘스트)에 보낸 공유 문구를 붙여 넣어도 코드를 찾음
        assertEquals("XYZ789", extractShareCode("초대 코드：XYZ789\n뽈뽈 앱 홈의 [같이 퀘스트]에서 [코드로 참여]를 눌러 초대 코드를 입력해 주세요."))
    }

    @Test
    fun withoutAMarkerALoneCodeShapedWordIsUsedOtherwiseTheCompactInput() {
        assertEquals("ABC234", extractShareCode("abc234"))
        assertEquals("ABC234", extractShareCode(" abc 234 ")) // 공백이 섞인 입력은 공백을 뺌
        assertEquals("ABC234", extractShareCode("코드는 abc234 입니다"))
        assertEquals("ABC234XYZ", extractShareCode("ABC234XYZ")) // 이어진 긴 글자 묶음은 코드가 아님(길이 검사가 거름)
        assertEquals("ABC10O", extractShareCode("abc10o")) // 쓰지 않는 글자(1, 0, O)가 있으면 코드 모양이 아니라 입력 그대로
        assertEquals("", extractShareCode("   "))
    }

    @Test
    fun theReasonACodeCannotBeUsedIsSpecificAboutConfusableLetters() {
        assertNull(shareCodeProblem("ABC234"))
        val generic = "초대 코드는 영문 대문자와 숫자 6자리예요."
        assertEquals(generic, shareCodeProblem("ABC23")) // 5자리
        assertEquals(generic, shareCodeProblem("ABC2345")) // 7자리
        assertEquals(generic, shareCodeProblem("ABC23!")) // 다른 글자
        assertEquals(generic, shareCodeProblem("ABC1!O")) // 길이는 맞지만 쓰지 않는 글자 말고도 이상한 글자가 있음
        val confusable = "초대 코드에는 0, O, 1, I를 쓰지 않아요. 비슷하게 생긴 글자를 다시 확인해 주세요."
        for (code in listOf("ABC10O", "0BCDEF", "ABCDE1", "IBCDEF", "OBCDEF")) assertEquals(code, confusable, shareCodeProblem(code))
    }

    @Test
    fun theCodeFieldKeepsShortInputAsTypedAndExtractsFromLongPastes() {
        assertEquals("abc 234", shareCodeFieldValue("abc 234")) // 짧은 입력은 그대로
        assertEquals("ABC234", shareCodeFieldValue(shareText(questDetail(shareCode = "ABC234")))) // 길게 붙여 넣으면 코드만
        assertEquals("가".repeat(16), shareCodeFieldValue("가".repeat(40))) // 코드가 없는 긴 글은 그냥 자름
    }

    // ---------------- 에러 문구 ----------------

    @Test
    fun everyUserQuestCodeIsShownInAppWordingNotTheServersFormalOne() {
        val codes = listOf(
            UserQuestCodes.NOT_FOUND, UserQuestCodes.CREATOR_ONLY, UserQuestCodes.NOT_QUEST_DAY, UserQuestCodes.RECRUIT_CLOSED,
            UserQuestCodes.QUEST_CLOSED, UserQuestCodes.FORBIDDEN_WORD,
            UserQuestCodes.PLACE_NOT_VERIFIED, UserQuestCodes.CAPACITY_BELOW_MEMBERS, UserQuestCodes.CREATOR_NOT_ALLOWED,
            UserQuestCodes.ALREADY_VERIFIED_LOCKED, UserQuestCodes.NOT_A_MEMBER, UserQuestCodes.ALREADY_JOINED, UserQuestCodes.FULL,
            UserQuestCodes.ALREADY_VERIFIED, UserQuestCodes.ALREADY_SUCCEEDED, UserQuestCodes.ALREADY_REPORTED, UserQuestCodes.DAILY_LIMIT,
            "PLACE404", "KAKAO502",
        )
        val formal = "서버가 준 합쇼체 문구입니다."
        for (code in codes) {
            val message = questErrorMessage(ApiException(code, formal))
            assertTrue("$code 문구가 서버 문구 그대로다: $message", message != formal)
            assertTrue("$code 문구는 해요체여야 한다: $message", message.endsWith("요."))
        }
        assertEquals(QUEST_FULL_MESSAGE, questErrorMessage(ApiException(UserQuestCodes.FULL, formal)))
        // 9-3단계의 날짜 규칙 오류
        assertEquals(QUEST_DAY_ONLY_MESSAGE, questErrorMessage(ApiException(UserQuestCodes.NOT_QUEST_DAY, formal)))
        assertEquals("모집이 끝났어요.", questErrorMessage(ApiException(UserQuestCodes.RECRUIT_CLOSED, formal)))
        assertEquals("끝났거나 모집에 실패한 퀘스트예요.", questErrorMessage(ApiException(UserQuestCodes.QUEST_CLOSED, formal)))
        assertEquals("이미 성공한 퀘스트예요.", questErrorMessage(ApiException(UserQuestCodes.ALREADY_SUCCEEDED, formal)))
    }

    @Test
    fun otherFailuresKeepTheirOwnMessageOrTheMapScreensWording() {
        // 도착 인증의 위치·온보딩 거절은 지도 화면과 같은 문구
        for (code in listOf("COMPLETION4001", "COMPLETION4002", "COMPLETION4003", "COMPLETION4031")) {
            val e = ApiException(code, "서버 문구")
            assertEquals(code, rejectMessage(e), questErrorMessage(e))
        }
        // 서버 밖의 실패와 따로 바꾸지 않은 코드는 받은 문구 그대로
        assertEquals("인터넷 연결을 확인해 주세요.", questErrorMessage(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals("잠시 후 다시 시도해 주세요.", questErrorMessage(ApiException("DECODE", "잠시 후 다시 시도해 주세요.")))
        assertEquals("입력값을 다시 확인해 주세요.", questErrorMessage(ApiException("COMMON400", "입력값을 다시 확인해 주세요.")))
        assertEquals("지금 위치를 찾지 못했어요.", questErrorMessage(Exception("지금 위치를 찾지 못했어요.")))
        assertEquals("잠시 후 다시 시도해 주세요.", questErrorMessage(Exception())) // 문구가 없으면 기본 문구
    }

    @Test
    fun theServersRealErrorsAreShownInAppWording() {
        // 서버가 실제로 준 404와 401 (UserQuestSamples)
        fun failureOf(body: String): ApiException {
            val r = Network.json.decodeFromString<ApiResponse<JsonElement>>(body)
            return ApiException(r.code, r.message, r.data)
        }
        val notFound = failureOf(UserQuestSamples.ERROR_404)
        assertEquals("퀘스트를 찾을 수 없어요. 삭제됐거나 이미 끝난 퀘스트일 수 있어요.", questErrorMessage(notFound))
        assertEquals("이 초대 코드로 찾을 수 있는 퀘스트가 없어요. 코드가 틀렸거나 이미 끝난 퀘스트일 수 있어요.", codeLookupMessage(notFound))
        // 따로 바꾸지 않은 코드는 서버 문구 그대로
        assertEquals("로그인이 필요합니다.", questErrorMessage(failureOf(UserQuestSamples.ERROR_401)))
        // 서버 시각은 초까지나 마이크로초까지 오는데 날짜 표시는 둘 다 받음
        assertEquals("2026.12.01", dateText("2026-12-01T04:08:35.363194"))
        assertEquals("2026.12.02", dateText("2026-12-02T04:12:01"))
    }

    @Test
    fun aMissingCodeIsAnsweredWithACodeSpecificMessage() {
        val notFound = ApiException(UserQuestCodes.NOT_FOUND, "존재하지 않거나 삭제된 퀘스트입니다.")
        val message = codeLookupMessage(notFound)
        assertEquals("이 초대 코드로 찾을 수 있는 퀘스트가 없어요. 코드가 틀렸거나 이미 끝난 퀘스트일 수 있어요.", message)
        // 서버는 끝난 퀘스트의 맞는 코드에도 404를 줘서, 코드만 의심하게 하지 않음
        assertTrue(message.contains("이미 끝난"))
        // 상세 화면의 404 문구와는 다름
        assertEquals("퀘스트를 찾을 수 없어요. 삭제됐거나 이미 끝난 퀘스트일 수 있어요.", questErrorMessage(notFound))
        assertEquals("인터넷 연결을 확인해 주세요.", codeLookupMessage(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals("입력값을 다시 확인해 주세요.", codeLookupMessage(ApiException("COMMON400", "입력값을 다시 확인해 주세요.")))
    }

    // ---------------- 목록의 범위와 실패의 분류 ----------------

    @Test
    fun theListStartsNearbyOnlyWhenTheLocationIsKnown() {
        assertEquals(ListScope.NEARBY, startScope(hasLocation = true))
        assertEquals(ListScope.ALL, startScope(hasLocation = false))
    }

    // ---------------- 목록 카드와 쪽 이어 붙이기 ----------------

    @Test
    fun listCardLinesShowPlaceCategoryScheduleAndMembers() {
        val q = questSummary(1) // 장소 이름 "장소 1", 카테고리 CAFE, 12.05 수행, 12.04까지 모집, 참여 2/4명
        assertEquals("장소 1 · 카페", questPlaceLine(q, categoryNames))
        assertEquals("장소 1 · CAFE", questPlaceLine(q, emptyMap())) // 카테고리 이름을 못 받았으면 코드 그대로
        assertEquals("장소 1 · STUDY_CAFE", questPlaceLine(q.copy(category = "STUDY_CAFE"), categoryNames)) // 모르는 코드도 깨지지 않음
        assertEquals("장소 1", questPlaceLine(q.copy(category = null), categoryNames)) // 편의점처럼 카테고리가 없는 장소
        assertEquals("12.05(토) 수행 · 12.04까지 모집 · 참여 2/4명", questMetaLine(q))
        // 모집이 끝났으면 수행일만 (모집 마감은 꼬리표가 알림)
        assertEquals("12.05(토) 수행 · 참여 2/4명", questMetaLine(q.copy(status = UserQuestStatus.CLOSED, recruiting = false)))
    }

    @Test
    fun placeSearchResultsShowAddressCategoryAndDistance() {
        assertEquals("서울 종로구 세종대로 1 · 카페 · 791m", candidateLine(candidate("FAKE-1001", distance = 791), categoryNames))
        assertEquals("서울 종로구 세종대로 1 · STUDY_CAFE", candidateLine(candidate("FAKE-1005", category = "STUDY_CAFE"), categoryNames))
        assertEquals("서울 종로구 세종대로 1", candidateLine(candidate("FAKE-1002", category = null), categoryNames))
        assertEquals("서울 종로구 세종대로 1 · 카페 · 1.3km", candidateLine(candidate("FAKE-1006", distance = 1279), categoryNames)) // 1km부터 km
    }

    private fun page(vararg ids: Long, next: Long? = null, hasNext: Boolean = false) =
        UserQuestListResponse(ids.map { questSummary(it) }, next, hasNext)

    @Test
    fun theFirstPageReplacesTheListAndTheNextPageIsAppended() {
        val first = firstQuestPage(page(9, 8, next = 8, hasNext = true))
        assertEquals(listOf(9L, 8L), first.items.map { it.userQuestId })
        assertTrue(first.loaded)
        assertTrue(first.hasNext)
        assertEquals(8L, first.nextCursor)
        val second = first.copy(loading = true).withNextPage(page(7, 6))
        assertEquals(listOf(9L, 8L, 7L, 6L), second.items.map { it.userQuestId })
        assertFalse(second.hasNext)
        assertNull(second.nextCursor)
        assertFalse(second.loading)
    }

    @Test
    fun aQuestThatComesTwiceIsKeptOnce() {
        // 쪽 사이에 목록이 바뀌면 같은 퀘스트가 두 쪽에 올 수 있음. 목록의 key가 겹치면 화면이 죽으니 한 번만 둠
        val first = firstQuestPage(page(9, 8, 8, next = 8, hasNext = true))
        assertEquals(listOf(9L, 8L), first.items.map { it.userQuestId })
        val second = first.withNextPage(page(8, 7))
        assertEquals(listOf(9L, 8L, 7L), second.items.map { it.userQuestId })
    }

    @Test
    fun anEmptyPageThatHasMoreIsNotAnEmptyList() {
        val emptyButMore = firstQuestPage(page(next = 5, hasNext = true))
        assertFalse(isQuestListEmpty(emptyButMore)) // 목록 끝이 다음 쪽을 이어 받음
        assertTrue(emptyButMore.hasNext)
        assertEquals(5L, emptyButMore.nextCursor)
        assertTrue(isQuestListEmpty(firstQuestPage(page())))
        assertFalse(isQuestListEmpty(firstQuestPage(page(1))))
        assertFalse(isQuestListEmpty(Paged())) // 아직 받기 전
        assertFalse(isQuestListEmpty(Paged<UserQuestSummary>(loaded = true, error = "실패"))) // 받기 실패
        assertTrue(isQuestListEmpty(emptyButMore.withNextPage(page()))) // 이어 받다 보니 끝까지 비었음
    }

    @Test
    fun theFirstResumeAfterTheFirstStartNeverRefreshesBecauseTheFirstLoadIsAlreadyOnItsWay() {
        // 처음 들어옴: ON_START(1) → 전환이 끝나고 ON_RESUME. 처음 받기가 이미 나갔으니 또 받지 않음
        assertFalse(shouldRefreshOnResume(startCount = 1, resumedBefore = false))
        assertFalse(shouldRefreshOnResume(startCount = 0, resumedBefore = false)) // ON_START를 못 센 일은 없지만 받지는 않음
    }

    @Test
    fun comingBackBeforeTheFirstResumeStillRefreshes() {
        // 들어오자마자(전환이 끝나기 전에) 다른 화면으로 떠났다 돌아옴: 첫 ON_RESUME을 못 받았지만 ON_START는 두 번 왔음.
        // 예) 목록 → 바로 [만들기] → 만들고 돌아옴: 방금 만든 퀘스트가 목록에 보여야 함
        assertTrue(shouldRefreshOnResume(startCount = 2, resumedBefore = false))
    }

    @Test
    fun comingBackFromAnotherScreenRefreshes() {
        // 상세·수정 같은 다른 화면에서 돌아옴: ON_START가 또 오고, 전에 ON_RESUME도 받았음
        assertTrue(shouldRefreshOnResume(startCount = 2, resumedBefore = true))
        assertTrue(shouldRefreshOnResume(startCount = 9, resumedBefore = true))
    }

    @Test
    fun comingBackFromAShareOrPermissionDialogRefreshesWithoutANewStart() {
        // 공유 창·권한 창은 화면을 멈추기만 해서 ON_START 없이 ON_RESUME만 옴. 전에 ON_RESUME을 받았으니 받음
        assertTrue(shouldRefreshOnResume(startCount = 1, resumedBefore = true))
    }

    @Test
    fun theMapButtonShowsOnlyForAKnownPlaceWhileNothingIsRunning() {
        val known = questDetail(placeId = 5)
        assertTrue(canShowOnMap(known, busy = false))
        // 동작 중에 누르면 화면이 걷히면서 동작 결과를 잃으므로 숨김
        assertFalse(canShowOnMap(known, busy = true))
        // 뽈뽈에 없는 장소(카카오 검색으로 만든 새 장소)는 지도에서 열 수 없음
        assertFalse(canShowOnMap(questDetail(placeId = null), busy = false))
    }

    @Test
    fun theLeaveNoticeForAVanishedQuestExistsOnlyForCancelling() {
        assertEquals("참여를 취소했어요.", leaveNoticeWhenGone(DetailAction.CANCEL))
        for (action in DetailAction.entries.filter { it != DetailAction.CANCEL }) assertNull(action.name, leaveNoticeWhenGone(action))
        assertNull(leaveNoticeWhenGone(null))
    }

    @Test
    fun verifyIsBlockedOnlyWhenTheDistanceIsKnownAndBeyondTheRadius() {
        assertNull(verifyBlocker(100, null)) // 거리를 모르면 막지 않음 (눌렀을 때 권한을 요청함)
        assertNull(verifyBlocker(100, 0f))
        assertNull(verifyBlocker(100, 100f)) // 경계는 반경 안
        assertEquals("장소에서 101m 떨어져 있어요. 100m 안으로 오면 인증할 수 있어요.", verifyBlocker(100, 101.4f))
        assertEquals("장소에서 350m 떨어져 있어요. 300m 안으로 오면 인증할 수 있어요.", verifyBlocker(300, 350f))
    }

    @Test
    fun locationPermissionMessagesSayWhatToDo() {
        assertEquals("위치 권한을 허용하면 도착을 인증할 수 있어요.", verifyPermissionMessage(coarse = false, needSettings = false))
        assertEquals("정확한 위치를 허용해야 도착을 인증할 수 있어요.", verifyPermissionMessage(coarse = true, needSettings = false))
        // 시스템 권한 창을 더 못 띄우면 설정에서 허용하라고 알림
        assertTrue(verifyPermissionMessage(coarse = false, needSettings = true).contains("설정"))
        assertTrue(verifyPermissionMessage(coarse = true, needSettings = true).contains("설정"))
        assertTrue(LOCATION_FAILED_MESSAGE.endsWith("요."))
    }

    @Test
    fun aMissingLocationTellsWhetherTheDeviceLocationIsOff() {
        assertEquals(LOCATION_FAILED_MESSAGE, locationFailedMessage(gpsOn = true))
        // 기기의 위치(GPS)가 꺼져 있으면 잠시 후 다시 시도하라고 하지 않고 켜라고 알림
        assertEquals(GPS_OFF_MESSAGE, locationFailedMessage(gpsOn = false))
        assertTrue(GPS_OFF_MESSAGE.contains("GPS") && GPS_OFF_MESSAGE.endsWith("요."))
        assertFalse(GPS_OFF_MESSAGE.contains("잠시 후"))
    }

    @Test
    fun theEmptyMyQuestListPointsToTheHomeCardAndTheEditScreenIsCalledASharedQuest() {
        // 마이페이지에서 들어온 사람은 "파티 퀘스트에서"라고만 하면 갈 길을 모름
        assertTrue(MineFilter.ALL.emptyText.contains("홈의 파티 퀘스트 카드"))
        assertEquals("파티 퀘스트 수정", formScreenTitle(editing = true))
        assertEquals("파티 퀘스트 만들기", formScreenTitle(editing = false))
    }

    @Test
    fun myQuestFiltersSendTheServersRoleValues() {
        // 서버 role 값은 CREATED(내가 만든 것), JOINED(참여한 것), 없으면 둘 다
        assertEquals(listOf(null, "CREATED", "JOINED"), MineFilter.entries.map { it.role })
        assertEquals(listOf("전체", "만든 것", "참여한 것"), MineFilter.entries.map { it.label })
        assertTrue(MineFilter.entries.all { it.emptyText.endsWith("요.") || it.emptyText.endsWith("요!") })
    }

    @Test
    fun actionFailuresAreClassifiedByTheirCode() {
        val joined = setOf(UserQuestCodes.ALREADY_JOINED)
        // 원하던 상태가 이미 됨
        assertEquals(FailureKind.WANTED_STATE, classifyActionFailure(UserQuestCodes.ALREADY_JOINED, joined))
        // 삭제는 이미 없는 것도 원하던 상태임. 그 밖의 동작에서 퀘스트가 사라졌다면 "찾을 수 없다"
        assertEquals(FailureKind.WANTED_STATE, classifyActionFailure(UserQuestCodes.NOT_FOUND, setOf(UserQuestCodes.NOT_FOUND)))
        assertEquals(FailureKind.GONE, classifyActionFailure(UserQuestCodes.NOT_FOUND, joined))
        assertEquals(FailureKind.GONE, classifyActionFailure(UserQuestCodes.NOT_FOUND))
        // 앱이 아는 상태가 서버와 어긋나 있었음: 이유를 알리고 다시 받음 (원하던 상태로 정해 두지 않았다면)
        val stale = listOf(
            UserQuestCodes.NOT_QUEST_DAY, UserQuestCodes.RECRUIT_CLOSED, UserQuestCodes.QUEST_CLOSED,
            UserQuestCodes.NOT_A_MEMBER, UserQuestCodes.ALREADY_JOINED, UserQuestCodes.FULL,
            UserQuestCodes.ALREADY_VERIFIED, UserQuestCodes.ALREADY_SUCCEEDED, UserQuestCodes.ALREADY_VERIFIED_LOCKED,
        )
        for (code in stale) assertEquals(code, FailureKind.STALE, classifyActionFailure(code))
        // 그 밖: 이유만 알리고 다시 받지 않음 (위치 거절, 권한, 신고 중복, 서버 오류, 코드 없음)
        val showOnly = listOf(
            "COMPLETION4001", "COMPLETION4002", "COMPLETION4003", UserQuestCodes.CREATOR_ONLY, UserQuestCodes.CREATOR_NOT_ALLOWED,
            UserQuestCodes.ALREADY_REPORTED, "COMMON500", "AUTH401", "NETWORK", "DECODE",
        )
        for (code in showOnly) assertEquals(code, FailureKind.SHOW_ONLY, classifyActionFailure(code))
        assertEquals(FailureKind.SHOW_ONLY, classifyActionFailure(null))
        assertEquals(FailureKind.SHOW_ONLY, classifyActionFailure(null, joined))
    }

    @Test
    fun serverRefusalsOfTheFormAreSplitIntoFieldErrors() {
        val fields = mapOf("title" to "제목 오류", "questDate" to "수행일 오류", "capacity" to "정원 오류", "kakaoPlaceId" to "장소 오류")
        assertEquals(
            FormErrors(place = "장소 오류", title = "제목 오류", dates = "수행일 오류", capacity = "정원 오류"),
            formErrorsOfFailure("COMMON400", fields, "첫 이유"),
        )
        assertEquals("마감 오류", formErrorsOfFailure("COMMON400", mapOf("recruitUntil" to "마감 오류"), "m").dates)
        assertEquals("설명 오류", formErrorsOfFailure("COMMON400", mapOf("description" to "설명 오류"), "m").description)
        // 장소를 쓸 수 없거나 정원이 모자라면 그 칸에 안내를 붙임
        assertEquals(FormErrors(place = "m"), formErrorsOfFailure(UserQuestCodes.PLACE_NOT_VERIFIED, emptyMap(), "m"))
        assertEquals(FormErrors(place = "m"), formErrorsOfFailure("PLACE404", emptyMap(), "m"))
        assertEquals(FormErrors(capacity = "m"), formErrorsOfFailure(UserQuestCodes.CAPACITY_BELOW_MEMBERS, emptyMap(), "m"))
        // 모집이 끝나서 마감일을 바꿀 수 없으면 날짜 칸에
        assertEquals(FormErrors(dates = "m"), formErrorsOfFailure(UserQuestCodes.RECRUIT_CLOSED, emptyMap(), "m"))
        // 칸을 알 수 없는 이유는 빈 오류 (화면이 아래쪽 안내로 보임)
        val noField = listOf(
            UserQuestCodes.DAILY_LIMIT, UserQuestCodes.FORBIDDEN_WORD, UserQuestCodes.QUEST_CLOSED, UserQuestCodes.ALREADY_SUCCEEDED,
            UserQuestCodes.NOT_FOUND, "COMMON500",
        )
        for (code in noField) assertFalse(code, formErrorsOfFailure(code, emptyMap(), "m").any)
        assertFalse(formErrorsOfFailure("COMMON400", emptyMap(), "m").any) // 칸 이름이 하나도 없음
        assertFalse(formErrorsOfFailure("COMMON400", mapOf("showCreatorProfile" to "x"), "m").any) // 모르는 칸 이름만 있음
    }

    @Test
    fun whenTheServerRejectsBothDatesTheQuestDateReasonFillsTheOneDateSlot() {
        // 기간 단계의 오류 자리는 하나(FormErrors.dates). 수행일과 모집 마감일 이유가 같이 오면 수행일 이유만 보임:
        // 수행일을 고치면 마감일이 기본값으로 다시 맞춰져서 마감일 이유는 남겨 봐야 틀린 안내가 됨
        val both = mapOf("questDate" to "수행일 오류", "recruitUntil" to "마감 오류")
        assertEquals(FormErrors(dates = "수행일 오류"), formErrorsOfFailure("COMMON400", both, "첫 이유"))
        // 칸에 보였으므로 아래쪽 문구는 없음 (같은 이유가 두 번 보이지 않음)
        val bothRefused = Network.json.parseToJsonElement(
            """{"errors":[{"field":"questDate","reason":"수행일 오류"},{"field":"recruitUntil","reason":"마감 오류"}]}""",
        )
        val failure = formFailureOf(ApiException("COMMON400", "첫 이유", bothRefused))
        assertEquals("수행일 오류", failure.errors.dates)
        assertNull(failure.message)
    }

    @Test
    fun aRefusedFormShowsTheServersReasonOnTheFieldOrBelowWhenTheFieldIsUnknown() {
        fun failureOf(body: String): ApiException {
            val r = Network.json.decodeFromString<ApiResponse<JsonElement>>(body)
            return ApiException(r.code, r.message, r.data)
        }
        // 서버가 실제로 준 입력값 오류 (UserQuestSamples): 칸에 보이고 아래쪽에는 안 보임
        val one = formFailureOf(failureOf(UserQuestSamples.ERROR_400_FIELDS))
        assertEquals(FormErrors(title = "제목은 2자 이상 30자 이하여야 합니다."), one.errors)
        assertNull(one.message)
        val multi = formFailureOf(failureOf(UserQuestSamples.ERROR_400_FIELDS_MULTI))
        assertEquals("제목은 2자 이상 30자 이하여야 합니다.", multi.errors.title)
        assertEquals("정원은 2명 이상 10명 이하여야 합니다(만든 사람 포함).", multi.errors.capacity)
        assertNull(multi.message)
        // 칸 이름이 하나도 안 맞는 입력값 오류는 아래쪽 문구로 (빈 수정의 body 같은 것)
        val noField = formFailureOf(ApiException("COMMON400", "입력값을 다시 확인해 주세요.", Network.json.parseToJsonElement("""{"errors":[{"field":"body","reason":"바꿀 값이 없습니다."}]}""")))
        assertFalse(noField.errors.any)
        assertEquals("입력값을 다시 확인해 주세요.", noField.message)
        // 장소나 정원 문제는 그 칸에 앱 말투로
        val place = formFailureOf(ApiException(UserQuestCodes.PLACE_NOT_VERIFIED, "서버 문구"))
        assertEquals("서울 안에서 카카오로 확인되는 장소만 고를 수 있어요.", place.errors.place)
        assertNull(place.message)
        assertEquals("정원은 지금 참여한 사람 수보다 적게 정할 수 없어요.", formFailureOf(ApiException(UserQuestCodes.CAPACITY_BELOW_MEMBERS, "서버 문구")).errors.capacity)
        // 칸을 알 수 없는 이유는 아래쪽 문구로
        val daily = formFailureOf(ApiException(UserQuestCodes.DAILY_LIMIT, "서버 문구"))
        assertFalse(daily.errors.any)
        assertEquals("오늘 만들 수 있는 퀘스트 수를 넘었어요. 내일 다시 만들어 주세요.", daily.message)
        assertEquals("인터넷 연결을 확인해 주세요.", formFailureOf(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")).message)
    }

    // ---------------- 입력 검증 ----------------

    private val place = PickedPlace.from(candidate("FAKE-1001"))

    /** 기본값: 사흘 뒤(12.05) 수행, 그 전날(12.04)까지 모집 (만들기 화면의 처음 값과 같은 모양) */
    private fun input(
        title: String = "광화문 카페",
        description: String = "",
        questDate: LocalDate = today.plusDays(3),
        recruitUntil: LocalDate = today.plusDays(2),
        capacity: Int = 4,
        place: PickedPlace? = this.place,
    ) = FormInput(place, title, description, questDate, recruitUntil, capacity)

    @Test
    fun aGoodInputHasNoErrors() {
        assertFalse(validateForm(input(), today).any)
        assertFalse(validateForm(input(questDate = today.plusDays(14), recruitUntil = today.plusDays(14), capacity = 10), today).any) // 한도 끝
        assertFalse(validateForm(input(title = "가나", capacity = 2), today).any) // 한도 끝
        // 오늘 만들고 오늘 수행 (마감 = 수행일 = 오늘): 시연에서 쓰는 모양
        assertFalse(validateForm(input(questDate = today, recruitUntil = today), today).any)
    }

    @Test
    fun theStartingValuesOfTheFormAreValid() {
        // 만들기 화면이 처음 보여 주는 값(사흘 뒤 수행, 그 전날까지 모집, 정원 4명)이 규칙 안에 있어야 제목과 장소만 정하면 바로 만들 수 있음
        val questDate = today.plusDays(UserQuestRules.DEFAULT_QUEST_AHEAD_DAYS)
        val recruitUntil = defaultRecruitUntil(questDate, today)
        assertEquals(questDate.minusDays(1), recruitUntil)
        assertTrue(questDate in questDateRange(today))
        assertTrue(recruitUntil in recruitUntilRange(questDate, today))
        assertFalse(validateForm(input(questDate = questDate, recruitUntil = recruitUntil, capacity = UserQuestRules.DEFAULT_CAPACITY), today).any)
    }

    @Test
    fun theDefaultDeadlineIsTheDayBeforeTheQuestOrTheSameDayForToday() {
        assertEquals(today, defaultRecruitUntil(today, today)) // 오늘 수행이면 오늘 마감
        assertEquals(today, defaultRecruitUntil(today.plusDays(1), today)) // 내일 수행이면 오늘 마감
        assertEquals(today.plusDays(9), defaultRecruitUntil(today.plusDays(10), today))
        // 수행일을 어떻게 골라도 기본 마감일은 규칙 안
        for (days in 0L..UserQuestRules.MAX_QUEST_AHEAD_DAYS) {
            val q = today.plusDays(days)
            assertNull("$days", validateForm(input(questDate = q, recruitUntil = defaultRecruitUntil(q, today)), today).dates)
        }
    }

    @Test
    fun placeAndTitleAndDescriptionAreChecked() {
        assertEquals("장소를 골라 주세요.", validateForm(input(place = null), today).place)
        assertEquals("제목은 2~30자로 써 주세요.", validateForm(input(title = "가"), today).title)
        assertEquals("제목은 2~30자로 써 주세요.", validateForm(input(title = "  가  "), today).title) // 공백은 자르고 셈
        assertEquals("제목은 2~30자로 써 주세요.", validateForm(input(title = "가".repeat(31)), today).title)
        assertNull(validateForm(input(title = "가".repeat(30)), today).title)
        assertEquals("제목에는 줄바꿈을 쓸 수 없어요.", validateForm(input(title = "가\n나"), today).title)
        assertEquals("설명은 300자까지 쓸 수 있어요.", validateForm(input(description = "가".repeat(301)), today).description)
        assertNull(validateForm(input(description = "가".repeat(300)), today).description)
        assertNull(validateForm(input(description = "첫 줄\n둘째 줄\t탭"), today).description) // 줄바꿈과 탭은 설명에 쓸 수 있음
        assertEquals("설명에 쓸 수 없는 문자가 들어 있어요.", validateForm(input(description = "가\u0000나"), today).description)
    }

    @Test
    fun aPastedMultilineTitleBecomesOneLine() {
        assertEquals("광화문 카페", titleFieldValue("광화문 카페")) // 보통 입력은 그대로
        assertEquals("", titleFieldValue(""))
        assertEquals("광화문 카페", titleFieldValue("광화문\n카페"))
        assertEquals("광화문  카페", titleFieldValue("광화문\r\n카페")) // 글자 하나를 공백 하나로: 글자 수가 그대로라 커서가 안 어긋남
        assertEquals("가 나 다 라", titleFieldValue("가\t나 다\u000B라"))
        assertEquals(" 가 ", titleFieldValue("\n가\n")) // 앞뒤 줄바꿈도 공백이 됨. 저장할 때 앞뒤 공백은 잘림
        for (text in listOf("가\n나", "가\r\n나\r다", "\t가\u0085나 ")) assertEquals(text, text.length, titleFieldValue(text).length)
        // 바꾸기 전에는 값에 줄바꿈이 남아 저장할 때 오류만 났고, 바꾼 값은 검증을 통과함
        assertEquals("제목에는 줄바꿈을 쓸 수 없어요.", validateForm(input(title = "광화문\n카페"), today).title)
        assertNull(validateForm(input(title = titleFieldValue("광화문\n카페")), today).title)
    }

    @Test
    fun datesFollowTheServerRules() {
        assertEquals("수행일은 오늘 이후여야 해요.", validateForm(input(questDate = today.minusDays(1), recruitUntil = today.minusDays(1)), today).dates)
        assertEquals(
            "수행일은 오늘부터 14일 안이어야 해요.",
            validateForm(input(questDate = today.plusDays(15), recruitUntil = today.plusDays(14)), today).dates,
        )
        assertEquals("모집 마감일은 오늘 이후여야 해요.", validateForm(input(questDate = today.plusDays(3), recruitUntil = today.minusDays(1)), today).dates)
        assertEquals(
            "모집 마감일은 수행일과 같거나 앞이어야 해요.",
            validateForm(input(questDate = today.plusDays(3), recruitUntil = today.plusDays(4)), today).dates,
        )
        assertNull(validateForm(input(questDate = today.plusDays(3), recruitUntil = today.plusDays(3)), today).dates) // 당일 마감
        assertNull(validateForm(input(questDate = today.plusDays(3), recruitUntil = today), today).dates) // 오늘 마감
    }

    @Test
    fun theQuestDateMayBeExactlyFourteenDaysAhead() {
        val lastDay = today.plusDays(UserQuestRules.MAX_QUEST_AHEAD_DAYS) // 2026-12-16
        assertEquals(today.plusDays(14), lastDay)
        assertNull(validateForm(input(questDate = lastDay, recruitUntil = defaultRecruitUntil(lastDay, today)), today).dates) // 전날까지 모집
        assertNull(validateForm(input(questDate = lastDay, recruitUntil = lastDay), today).dates) // 당일 마감
        assertNull(validateForm(input(questDate = lastDay, recruitUntil = today), today).dates) // 오늘 마감
        assertTrue(lastDay in questDateRange(today)) // 날짜 고르기 창도 고를 수 있음
        // 하루 더 가면 안 됨
        assertEquals(
            "수행일은 오늘부터 14일 안이어야 해요.",
            validateForm(input(questDate = lastDay.plusDays(1), recruitUntil = lastDay), today).dates,
        )
    }

    @Test
    fun capacityIsTwoToTen() {
        assertEquals("정원은 2~10명이에요(만든 사람 포함).", validateForm(input(capacity = 1), today).capacity)
        assertEquals("정원은 2~10명이에요(만든 사람 포함).", validateForm(input(capacity = 11), today).capacity)
    }

    @Test
    fun theLengthCounterCountsTheTrimmedTextLikeTheValidation() {
        assertEquals("0/30자", lengthCounter("", UserQuestRules.TITLE_MAX))
        assertEquals("2/30자", lengthCounter("가나", UserQuestRules.TITLE_MAX))
        assertEquals("2/30자", lengthCounter("  가나  ", UserQuestRules.TITLE_MAX)) // 앞뒤 공백은 안 셈 (validateForm과 같음)
        assertEquals("3/30자", lengthCounter("가 나", UserQuestRules.TITLE_MAX)) // 가운데 공백은 셈
        assertEquals("0/300자", lengthCounter("   ", UserQuestRules.DESCRIPTION_MAX))
        assertEquals("301/300자", lengthCounter("가".repeat(301), UserQuestRules.DESCRIPTION_MAX))
    }

    @Test
    fun theCounterTurnsRedExactlyWhenValidationWouldRefuseTheLength() {
        val max = UserQuestRules.TITLE_MAX
        assertFalse(isOverLength("가".repeat(max), max)) // 한도 끝은 괜찮음
        assertTrue(isOverLength("가".repeat(max + 1), max))
        assertFalse(isOverLength(" " + "가".repeat(max) + " ", max)) // 앞뒤 공백까지 합쳐 넘어도 자른 길이로 봄
        // 검증이 길이를 거절하는 경계와 같아야 함: 글자 수가 오류 색인데 저장은 되거나, 저장이 거절되는데 글자 수가 멀쩡하면 안 됨
        assertNull(validateForm(input(title = "가".repeat(max)), today).title)
        assertNotNull(validateForm(input(title = "가".repeat(max + 1)), today).title)
        val description = UserQuestRules.DESCRIPTION_MAX
        assertFalse(isOverLength("가".repeat(description), description))
        assertTrue(isOverLength("가".repeat(description + 1), description))
        assertNull(validateForm(input(description = "가".repeat(description)), today).description)
        assertNotNull(validateForm(input(description = "가".repeat(description + 1)), today).description)
    }

    @Test
    fun theErrorSummaryNamesTheFieldsWithErrorsInScreenOrder() {
        assertNull(formErrorSummary(FormErrors()))
        assertEquals("입력한 내용을 확인해 주세요: 장소", formErrorSummary(FormErrors(place = "p")))
        assertEquals("입력한 내용을 확인해 주세요: 설명, 정원", formErrorSummary(FormErrors(description = "e", capacity = "c")))
        // 오류가 생긴 순서가 아니라 화면 순서 (장소, 제목, 설명, 날짜, 정원)
        assertEquals(
            "입력한 내용을 확인해 주세요: 장소, 제목, 설명, 날짜, 정원",
            formErrorSummary(FormErrors(capacity = "c", dates = "d", description = "e", title = "t", place = "p")),
        )
    }

    @Test
    fun anEmptyFormIsRefusedWithTheSummaryAndScrollsToThePlace() {
        // 빈 만들기 화면에서 [퀘스트 만들기]: 장소와 제목이 비어 있음
        val errors = validateForm(input(place = null, title = ""), today)
        assertEquals("입력한 내용을 확인해 주세요: 장소, 제목", formErrorSummary(errors))
        assertEquals(FormSection.PLACE, firstErrorSection(errors))
        // 장소는 골랐고 제목만 비었으면 내용 카드로
        assertEquals(FormSection.CONTENT, firstErrorSection(validateForm(input(title = ""), today)))
        assertNull(firstErrorSection(validateForm(input(), today)))
    }

    @Test
    fun theFirstErrorCardIsTheTopmostOneOnTheScreen() {
        assertNull(firstErrorSection(FormErrors()))
        assertEquals(FormSection.PLACE, firstErrorSection(FormErrors(place = "p", title = "t", capacity = "c")))
        assertEquals(FormSection.CONTENT, firstErrorSection(FormErrors(title = "t", dates = "d")))
        assertEquals(FormSection.CONTENT, firstErrorSection(FormErrors(description = "e", capacity = "c"))) // 제목과 설명은 같은 카드
        assertEquals(FormSection.PERIOD, firstErrorSection(FormErrors(dates = "d", capacity = "c")))
        assertEquals(FormSection.CAPACITY, firstErrorSection(FormErrors(capacity = "c")))
    }

    @Test
    fun editingIgnoresThePlaceAndTheQuestDayAndChecksTheDeadlineOnlyWhenItChanged() {
        // 오늘 수행 중인 퀘스트(모집은 어제 끝남): 마감일을 그대로 두면 지난 날이어도 다른 칸을 고칠 수 있음
        val closed = input(place = null, questDate = today, recruitUntil = today.minusDays(1))
        assertFalse(validateForm(closed, today, editing = true, memberCount = 2, originalRecruitUntil = today.minusDays(1)).any)
        // 모집 중인 퀘스트의 마감일을 바꾸면: 오늘 ~ 수행일
        val original = today.plusDays(1)
        val moved = { until: LocalDate -> input(place = null, questDate = today.plusDays(3), recruitUntil = until) }
        assertNull(validateForm(moved(today.plusDays(3)), today, editing = true, originalRecruitUntil = original).dates)
        assertNull(validateForm(moved(today), today, editing = true, originalRecruitUntil = original).dates)
        assertEquals(
            "모집 마감일은 오늘 이후여야 해요.",
            validateForm(moved(today.minusDays(1)), today, editing = true, originalRecruitUntil = original).dates,
        )
        assertEquals(
            "모집 마감일은 수행일과 같거나 앞이어야 해요.",
            validateForm(moved(today.plusDays(4)), today, editing = true, originalRecruitUntil = original).dates,
        )
        // 수행일은 고칠 수 없어서 지난 날이어도 보지 않음
        assertNull(validateForm(input(place = null, questDate = today.minusDays(1), recruitUntil = today.minusDays(2)), today, editing = true, originalRecruitUntil = today.minusDays(2)).dates)
        assertEquals(
            "정원은 지금 참여한 3명보다 적게 정할 수 없어요.",
            validateForm(input(place = null, capacity = 2), today, editing = true, memberCount = 3, originalRecruitUntil = today.plusDays(2)).capacity,
        )
        assertNull(validateForm(input(place = null, capacity = 3), today, editing = true, memberCount = 3, originalRecruitUntil = today.plusDays(2)).capacity)
    }

    @Test
    fun formStepsAreNumberedInScreenOrderWithTheirQuestions() {
        assertEquals(listOf(1, 2, 3, 4, 5), FormStep.entries.map { it.number })
        assertEquals(
            listOf("어디서 만날까요?", "이름을 지어 주세요", "언제 만날까요?", "몇 명이서 갈까요?", "내 정보를 보여 줄까요?"),
            FormStep.entries.map { it.question },
        )
    }

    @Test
    fun aStepIsFilledWhenThePlaceIsPickedOrTheTitleHasAGoodLength() {
        assertFalse(isStepFilled(FormStep.PLACE, place = null, title = "광화문 카페"))
        assertTrue(isStepFilled(FormStep.PLACE, place = place, title = ""))
        // 제목: 앞뒤 공백을 뺀 길이가 2~30자
        assertFalse(isStepFilled(FormStep.CONTENT, place, title = ""))
        assertFalse(isStepFilled(FormStep.CONTENT, place, title = "가"))
        assertFalse(isStepFilled(FormStep.CONTENT, place, title = "  가  ")) // 공백을 빼면 1자
        assertTrue(isStepFilled(FormStep.CONTENT, place, title = "가나"))
        assertTrue(isStepFilled(FormStep.CONTENT, place, title = "가".repeat(UserQuestRules.TITLE_MAX)))
        assertFalse(isStepFilled(FormStep.CONTENT, place, title = "가".repeat(UserQuestRules.TITLE_MAX + 1)))
        assertTrue(isStepFilled(FormStep.CONTENT, place, title = " " + "가".repeat(UserQuestRules.TITLE_MAX) + " "))
        // 날짜·정원·정보 공개는 기본값이 있어 늘 채워짐
        for (step in listOf(FormStep.PERIOD, FormStep.CAPACITY, FormStep.PROFILE)) assertTrue(step.name, isStepFilled(step, null, ""))
        // 채워짐 판단의 제목 길이는 저장 전 검증과 같음
        for (t in listOf("", "가", "가나", "가".repeat(30), "가".repeat(31))) {
            assertEquals(t, validateForm(input(title = t), today).title == null, isStepFilled(FormStep.CONTENT, place, t))
        }
    }

    @Test
    fun theStepMarkShowsErrorsFirstThenFilledSteps() {
        assertEquals(StepMark.TODO, stepMark(FormStep.PLACE, null, "", FormErrors()))
        assertEquals(StepMark.DONE, stepMark(FormStep.PLACE, place, "", FormErrors()))
        assertEquals(StepMark.ERROR, stepMark(FormStep.PLACE, null, "", FormErrors(place = "p")))
        assertEquals(StepMark.ERROR, stepMark(FormStep.PLACE, place, "", FormErrors(place = "p"))) // 서버가 고른 장소를 거절함
        assertEquals(StepMark.TODO, stepMark(FormStep.CONTENT, place, "가", FormErrors()))
        assertEquals(StepMark.DONE, stepMark(FormStep.CONTENT, place, "가나", FormErrors()))
        assertEquals(StepMark.ERROR, stepMark(FormStep.CONTENT, place, "가나", FormErrors(description = "d"))) // 설명 오류도 이름 단계
        assertEquals(StepMark.ERROR, stepMark(FormStep.PERIOD, place, "", FormErrors(dates = "d")))
        assertEquals(StepMark.ERROR, stepMark(FormStep.CAPACITY, place, "", FormErrors(capacity = "c")))
        assertEquals(StepMark.DONE, stepMark(FormStep.PERIOD, place, "", FormErrors(capacity = "c"))) // 다른 단계 오류는 상관없음
        assertEquals(StepMark.DONE, stepMark(FormStep.PROFILE, null, "", FormErrors(place = "p", title = "t", description = "d", dates = "d", capacity = "c")))
    }

    @Test
    fun capacityButtonsStayInTheAllowedRange() {
        assertEquals(5, changedCapacity(4, +1, editing = false, memberCount = 0))
        assertEquals(3, changedCapacity(4, -1, editing = false, memberCount = 0))
        assertEquals(2, changedCapacity(2, -1, editing = false, memberCount = 0)) // 2명 아래로는 안 내려감
        assertEquals(10, changedCapacity(10, +1, editing = false, memberCount = 0)) // 10명 위로는 안 올라감
        // 수정: 지금 참여한 사람 수 아래로는 안 내려감
        assertEquals(3, changedCapacity(3, -1, editing = true, memberCount = 3))
        assertEquals(2, changedCapacity(3, -1, editing = true, memberCount = 1))
        assertEquals(10, changedCapacity(10, -1, editing = true, memberCount = 10))
        // 참여자가 상한보다 많게 와도 앱이 죽지 않음
        assertEquals(10, changedCapacity(10, -1, editing = true, memberCount = 11))
    }

    @Test
    fun capacityPillsAreTwoToTenAndOnlyNumbersInTheAllowedRangeCanBePicked() {
        assertEquals((2..10).toList(), CAPACITY_CHOICES.toList())
        // 만들기: 모두 고를 수 있음
        assertTrue(CAPACITY_CHOICES.all { isCapacitySelectable(it, editing = false, memberCount = 0) })
        // 수정: 지금 참여한 사람 수보다 적은 수는 못 고름
        assertEquals((4..10).toList(), CAPACITY_CHOICES.filter { isCapacitySelectable(it, editing = true, memberCount = 4) })
        assertEquals((2..10).toList(), CAPACITY_CHOICES.filter { isCapacitySelectable(it, editing = true, memberCount = 1) })
        assertEquals(listOf(10), CAPACITY_CHOICES.filter { isCapacitySelectable(it, editing = true, memberCount = 10) })
        assertEquals(listOf(10), CAPACITY_CHOICES.filter { isCapacitySelectable(it, editing = true, memberCount = 11) }) // 상한보다 많게 와도 죽지 않음
        // 범위 밖의 수
        assertFalse(isCapacitySelectable(1, editing = false, memberCount = 0))
        assertFalse(isCapacitySelectable(11, editing = false, memberCount = 0))
        // 고를 수 있는 알약과 저장 전 검증이 어긋나지 않음
        for (members in 0..10) for (n in CAPACITY_CHOICES) {
            val edited = validateForm(input(place = null, capacity = n), today, editing = true, memberCount = members, originalRecruitUntil = today.plusDays(2))
            assertEquals("$members/$n", edited.capacity == null, isCapacitySelectable(n, editing = true, memberCount = members))
        }
        // 알약을 누르면 setCapacity가 changedCapacity(n, 0, ...)로 맞춤: 고를 수 있는 수는 그대로
        assertEquals(7, changedCapacity(7, 0, editing = false, memberCount = 0))
        assertEquals(4, changedCapacity(3, 0, editing = true, memberCount = 4)) // 고를 수 없는 수가 와도 범위 안으로
    }

    @Test
    fun onlyTheCreatorCanEditAnOpenQuestAndTheEditButtonFollowsTheSameRule() {
        assertTrue(isEditable(questDetail(isCreator = true))) // 오늘 수행, 성공 전
        assertTrue(isEditable(questDetail(isCreator = true, status = UserQuestStatus.RECRUITING, recruiting = true)))
        assertTrue(isEditable(questDetail(isCreator = true, status = UserQuestStatus.CLOSED)))
        assertFalse(isEditable(questDetail(isCreator = false)))
        for (status in listOf(UserQuestStatus.SUCCEEDED, UserQuestStatus.ENDED, UserQuestStatus.CANCELLED)) {
            assertFalse(status, isEditable(questDetail(isCreator = true, status = status)))
        }
        // 상세의 [수정] 버튼과 같은 규칙이어야 버튼은 있는데 열면 못 고친다고 하는 일이 없음
        val details = listOf(
            questDetail(), questDetail(isCreator = true), questDetail(isCreator = true, status = UserQuestStatus.RECRUITING, recruiting = true),
            questDetail(isCreator = true, status = UserQuestStatus.CLOSED), questDetail(isCreator = true, status = UserQuestStatus.ENDED),
            questDetail(isCreator = true, status = UserQuestStatus.SUCCEEDED), questDetail(isCreator = true, status = UserQuestStatus.CANCELLED),
        )
        for (d in details) assertEquals(d.status + d.isCreator, isEditable(d), actionsFor(d, today).edit.enabled)
        assertTrue(NOT_EDITABLE_MESSAGE.endsWith("요."))
    }

    @Test
    fun aFailedLoadOfTheFormGetsRetryOnlyWhenTryingAgainCanHelp() {
        assertFalse(isRetryableLoad(ApiException(UserQuestCodes.NOT_FOUND, "x"))) // 퀘스트가 없어짐
        assertFalse(isRetryableLoad(ApiException("PLACE404", "x"))) // 장소가 없어짐
        assertTrue(isRetryableLoad(ApiException("NETWORK", "x")))
        assertTrue(isRetryableLoad(ApiException("DECODE", "x")))
        assertTrue(isRetryableLoad(ApiException("COMMON500", "x")))
        assertTrue(isRetryableLoad(Exception("x")))
    }

    @Test
    fun serverDatesAreReadOrIgnoredWithoutCrashing() {
        assertEquals(LocalDate.of(2026, 12, 2), parseDate("2026-12-02"))
        assertEquals(LocalDate.of(2026, 12, 2), parseDate("2026-12-02T04:12:01.363194")) // 시각이 붙어 있어도 날짜만
        assertNull(parseDate(""))
        assertNull(parseDate("12/02/2026"))
        assertNull(parseDate("2026-13-40"))
    }

    @Test
    fun placeSearchNeedsAShortNonEmptyQuery() {
        assertEquals("장소 이름을 입력해 주세요.", searchQueryProblem(""))
        assertEquals("장소 이름을 입력해 주세요.", searchQueryProblem("   "))
        assertNull(searchQueryProblem(" 카페 "))
        assertNull(searchQueryProblem("가".repeat(50)))
        assertEquals("검색어는 50자까지 쓸 수 있어요.", searchQueryProblem("가".repeat(51)))
        assertNull(searchQueryProblem(" " + "가".repeat(50) + " ")) // 앞뒤 공백은 자르고 셈
    }

    // ---------------- 요청 만들기 ----------------

    @Test
    fun aKakaoPlaceIsSentWithItsNameAndCoordinatesAsFound() {
        val kakao = PickedPlace.from(candidate("FAKE-1001", name = "뽈뽈 테스트 카페 광화문점", placeId = null))
        val r = createRequestOf(input(title = " 카페 같이 가요 ", description = "  ", place = kakao, capacity = 3), showCreatorProfile = false)
        assertNull(r.placeId)
        assertEquals("FAKE-1001", r.kakaoPlaceId)
        assertEquals("뽈뽈 테스트 카페 광화문점", r.placeName) // 검색 결과의 name 그대로
        assertEquals(37.5725, r.lat!!, 0.0)
        assertEquals(126.9765, r.lng!!, 0.0)
        assertEquals("카페 같이 가요", r.title)
        assertNull(r.description) // 비어 있으면 보내지 않음
        assertEquals("2026-12-05", r.questDate)
        assertEquals("2026-12-04", r.recruitUntil)
        assertEquals(3, r.capacity)
        assertEquals(false, r.showCreatorProfile)
    }

    @Test
    fun aPlaceThatAlreadyExistsIsSentByIdOnly() {
        val existing = PickedPlace.from(candidate("SAMPLE-005", placeId = 5))
        val r = createRequestOf(input(place = existing), showCreatorProfile = true)
        assertEquals(5L, r.placeId)
        assertNull(r.kakaoPlaceId)
        assertNull(r.placeName)
        assertNull(r.lat)
        assertNull(r.lng)
        assertEquals(true, r.showCreatorProfile)
    }

    @Test
    fun aPlaceFromTheMapIsSentById() {
        val d = PlaceDetail(
            placeId = 9, name = "경복궁", category = "HERITAGE", categoryName = "유적지", address = "서울 종로구 세종로",
            roadAddress = "서울 종로구 사직로 161", lat = 37.58, lng = 126.97, radius = 300, kakaoPlaceUrl = "https://example.com/p/9",
            rewardPoint = 300, expectedPoint = 300, photoBonusAvailable = true, isHot = true, completedCount = 0,
            visitedBefore = false, isCompleted = false,
        )
        val picked = PickedPlace.from(d)
        assertEquals("서울 종로구 사직로 161", picked.address) // 도로명 주소가 있으면 그것
        assertEquals("HERITAGE", picked.category)
        assertEquals(9L, createRequestOf(input(place = picked), true).placeId)
        // 도로명 주소가 없으면 지번 주소, 카테고리를 못 받았으면 null
        val noRoad = PickedPlace.from(d.copy(roadAddress = null, category = ""))
        assertEquals("서울 종로구 세종로", noRoad.address)
        assertNull(noRoad.category)
    }

    @Test
    fun updateSendsOnlyWhatChangedAndNothingWhenNothingDid() {
        val original = questDetail(
            isCreator = true, title = "원래 제목", description = "원래 설명", status = UserQuestStatus.RECRUITING,
            questDate = "2026-12-05", recruitUntil = "2026-12-03", recruiting = true, capacity = 4, showCreatorProfile = true,
        )
        val same = FormInput(null, "원래 제목", "원래 설명", LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 3), 4)
        assertNull(updateRequestOf(original, same, true))
        val changed = updateRequestOf(original, same.copy(title = " 새 제목 ", recruitUntil = LocalDate.of(2026, 12, 4), capacity = 6), false)
        assertNotNull(changed)
        assertEquals("새 제목", changed!!.title)
        assertNull(changed.description)
        assertEquals("2026-12-04", changed.recruitUntil)
        assertEquals(6, changed.capacity)
        assertEquals(false, changed.showCreatorProfile)
        // 마감일을 안 바꾸면 보내지 않음 (모집이 끝난 퀘스트도 다른 칸은 고칠 수 있게)
        assertNull(updateRequestOf(original, same.copy(capacity = 5), true)!!.recruitUntil)
        // 설명을 지우면 빈 문자열을 보냄 (서버는 빈 문자열로 지움)
        assertEquals("", updateRequestOf(original, same.copy(description = "  "), true)!!.description)
    }

    // ---------------- 날짜 선택기 ----------------

    @Test
    fun dateRangesFollowTheRules() {
        // 수행일: 오늘 ~ 오늘 + 14일
        assertEquals(DateRange(today, today.plusDays(14)), questDateRange(today))
        assertTrue(today in questDateRange(today))
        assertFalse(today.plusDays(15) in questDateRange(today))
        // 모집 마감일: 오늘 ~ 수행일 (당일 마감 가능)
        assertEquals(DateRange(today, today.plusDays(5)), recruitUntilRange(today.plusDays(5), today))
        assertEquals(DateRange(today, today), recruitUntilRange(today, today))
    }

    @Test
    fun theDatePickerUsesUtcMidnightMillis() {
        val d = LocalDate.of(2026, 12, 1)
        assertEquals(d, pickerMillisToDate(d.toPickerMillis()))
        assertEquals(1_796_083_200_000L, d.toPickerMillis()) // 2026-12-01T00:00:00Z
        assertTrue(isSelectableDay(d.toPickerMillis(), DateRange(d, d.plusDays(1))))
        assertFalse(isSelectableDay(d.minusDays(1).toPickerMillis(), DateRange(d, d.plusDays(1))))
        assertEquals("2026.12.01 (화)", dateLabel(d))
    }

    @Test
    fun theShortDateLabelDropsTheYearForTheHalfWidthDateField() {
        assertEquals("12.01 (화)", shortDateLabel(LocalDate.of(2026, 12, 1)))
        assertEquals("12.02 (수)", shortDateLabel(LocalDate.of(2026, 12, 2)))
        assertEquals("01.05 (월)", shortDateLabel(LocalDate.of(2026, 1, 5))) // 한 자리 월·일은 0을 채움
        assertEquals("12.06 (일)", shortDateLabel(LocalDate.of(2026, 12, 6)))
        // 연도만 뺀 것: 화면 낭독이 읽는 dateLabel의 뒷부분과 같음
        val d = LocalDate.of(2026, 12, 3)
        assertEquals(dateLabel(d).substringAfter('.'), shortDateLabel(d))
    }

    // ---------------- 화면 문구와 신고 사유 ----------------

    @Test
    fun reportReasonsMatchTheServerValues() {
        // 서버 @Pattern(SPAM|ABUSE|INAPPROPRIATE|DANGEROUS_PLACE|OTHER)과 같아야 함. 다르면 서버가 COMMON400으로 거절함
        assertEquals(listOf("SPAM", "ABUSE", "INAPPROPRIATE", "DANGEROUS_PLACE", "OTHER"), REPORT_REASON_OPTIONS.map { it.first })
        assertTrue(REPORT_REASON_OPTIONS.all { it.second.isNotBlank() })
    }

    @Test
    fun theProfileSwitchExplainsWhatOthersCanSee() {
        assertEquals("내 정보 함께 보여주기", SHOW_PROFILE_LABEL)
        assertTrue(SHOW_PROFILE_HINT, SHOW_PROFILE_HINT.contains("연령대") && SHOW_PROFILE_HINT.contains("성별") && SHOW_PROFILE_HINT.contains("관심사"))
        assertTrue(SHOW_PROFILE_HINT, SHOW_PROFILE_HINT.contains("비공개로 고른 값은 안 보여요"))
    }
}
