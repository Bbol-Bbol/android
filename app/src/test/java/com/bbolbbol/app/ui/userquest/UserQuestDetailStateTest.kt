package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.UserQuestCodes
import com.bbolbbol.app.data.UserQuestVerifyResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 상세 화면이 동작(참여, 취소, 인증, 삭제, 내보내기, 신고)과 다시 받기에 따라 상태를 바꾸는 규칙.
 * 이 앱에는 코루틴 테스트 도구가 없어서 상태 바꾸는 규칙을 화면 상태만 받는 함수로 빼 두었고, 여기서 그 함수들을 확인함
 */
class UserQuestDetailStateTest {
    private val detail = questDetail() // 내가 참여한 진행 중 퀘스트
    private val ready = UserQuestDetailUiState(loading = false, detail = detail)

    @Test
    fun anActionStartsOnlyWhenNothingElseIsRunningAndThereIsADetail() {
        val started = ready.begin(DetailAction.JOIN)!!
        assertEquals(DetailAction.JOIN, started.busy)
        assertNull(started.begin(DetailAction.VERIFY)) // 다른 동작은 막힘
        assertNull(started.begin(DetailAction.JOIN)) // 연타도 막힘
        assertNull(UserQuestDetailUiState().begin(DetailAction.JOIN)) // 보여줄 상세가 없음
        // 새 동작을 시작하면 지난 오류와 안내를 지움
        val old = ready.copy(actionError = "지난 오류", notice = "지난 안내")
        assertNull(old.begin(DetailAction.REPORT)!!.actionError)
        assertNull(old.begin(DetailAction.REPORT)!!.notice)
        // 내보내는 참여자와 위치를 잡는 중 표시
        assertEquals(5L, ready.begin(DetailAction.KICK, kickingUserId = 5)!!.kickingUserId)
        assertTrue(ready.begin(DetailAction.VERIFY, locating = true)!!.locating)
    }

    @Test
    fun theButtonsStayLockedUntilTheDetailAfterTheActionArrives() {
        val joined = ready.begin(DetailAction.JOIN)!!.afterSuccess(DetailAction.JOIN)
        assertTrue(joined.reload)
        assertEquals("참여했어요.", joined.state.notice)
        // 서버에서는 끝났어도 상세를 다시 받는 중에는 옛 상세의 버튼이 다시 눌리지 않음
        assertEquals(DetailAction.JOIN, joined.state.busy)
        assertTrue(joined.state.settling)
        assertNull(joined.state.begin(DetailAction.CANCEL))
        // 새 상세가 오면 한 번에 풀림
        val fresh = questDetail(memberCount = 3)
        val after = joined.state.withDetail(fresh)
        assertNull(after.busy)
        assertFalse(after.settling)
        assertEquals(fresh, after.detail)
        assertNotNull(after.begin(DetailAction.CANCEL))
    }

    @Test
    fun aReloadThatIsNotAfterAnActionDoesNotReleaseARunningAction() {
        val running = ready.begin(DetailAction.VERIFY, locating = true)!!
        // 화면이 다시 보여서 받은 상세가 오는 사이에도 인증은 아직 나가 있음
        val reloaded = running.withDetail(questDetail(memberCount = 3))
        assertEquals(DetailAction.VERIFY, reloaded.busy)
        assertTrue(reloaded.locating)
        assertEquals(3, reloaded.detail!!.memberCount)
    }

    @Test
    fun cancellingThatMakesTheQuestSucceedLeavesWithANoticeInsteadOfShowingNotFound() {
        val cancelled = ready.begin(DetailAction.CANCEL)!!.afterSuccess(DetailAction.CANCEL)
        assertEquals("참여를 취소했어요.", cancelled.state.notice)
        // 남은 사람이 모두 인증한 상태였다면 이 취소가 퀘스트를 성공시켜서, 참여자가 아닌 나는 다시 받으면 404임
        val gone = cancelled.state.withGone()
        assertEquals("참여를 취소했어요.", gone.leave)
        assertFalse(gone.notFound) // "찾을 수 없어요" 화면이 아님
        assertNull(gone.busy)
    }

    @Test
    fun whileLeavingTheDetailIsKeptAndTheBannerIsClearedSoNothingFlashesOrShowsTwice() {
        val gone = ready.begin(DetailAction.CANCEL)!!.afterSuccess(DetailAction.CANCEL).state.withGone()
        // 상세를 지우면 떠나는 동안 빈 오류 글자와 [다시 시도]가 비침
        assertNotNull(gone.detail)
        assertNull(gone.error)
        assertFalse(gone.loading)
        // 배너("참여를 취소했어요.")를 두면 곧 뜨는 Toast와 같은 문구가 두 번 보임
        assertNull(gone.notice)
        // 막아 둔 동작은 풀림
        assertFalse(gone.settling)
        assertFalse(gone.settledOk)
    }

    @Test
    fun aCancelThatFailedIsNeverAnnouncedAsCancelledEvenIfTheQuestThenVanishes() {
        // 이미 인증해서 취소할 수 없음(STALE): 앱이 아는 상태를 맞추러 상세를 다시 받는 중
        val stale = ready.begin(DetailAction.CANCEL)!!.afterFailure(ApiException(UserQuestCodes.ALREADY_VERIFIED_LOCKED, "x"))
        assertTrue(stale.reload)
        assertTrue(stale.state.settling)
        assertFalse(stale.state.settledOk) // 취소가 된 것이 아님
        // 그 사이 퀘스트가 사라졌음: "참여를 취소했어요"가 아니라 "찾을 수 없어요"
        val gone = stale.state.withGone()
        assertTrue(gone.notFound)
        assertNull(gone.leave)
        assertNull(gone.detail)
        assertNull(gone.busy)
    }

    @Test
    fun aCancelThatWasAlreadyDoneLeavesLikeASuccessfulCancel() {
        // 이미 참여자가 아님 = 원하던 상태: 상세를 다시 받으러 감
        val already = ready.begin(DetailAction.CANCEL)!!.afterFailure(
            ApiException(UserQuestCodes.NOT_A_MEMBER, "x"),
            wanted = setOf(UserQuestCodes.NOT_A_MEMBER),
        )
        assertTrue(already.reload)
        assertTrue(already.state.settledOk)
        // 다시 받았더니 퀘스트가 사라졌음 (참여자가 아니라서 성공한 퀘스트가 404): 취소한 것으로 알리고 떠남
        val gone = already.state.withGone()
        assertEquals("참여를 취소했어요.", gone.leave)
        assertFalse(gone.notFound)
    }

    @Test
    fun aLeaveThatIsAlreadyPendingSurvivesAReloadThatFindsTheQuestGone() {
        val deleted = ready.begin(DetailAction.DELETE)!!.afterSuccess(DetailAction.DELETE).state
        assertEquals("퀘스트를 삭제했어요.", deleted.leave)
        // 삭제한 직후 화면이 다시 보여서 받은 상세가 404: "찾을 수 없어요"로 바뀌지 않고 떠나는 안내가 그대로
        val gone = deleted.withGone()
        assertEquals("퀘스트를 삭제했어요.", gone.leave)
        assertFalse(gone.notFound)
        assertNotNull(gone.detail)
        // 떠나는 중에 상세가 다시 와도 떠나는 안내는 그대로
        assertEquals("퀘스트를 삭제했어요.", deleted.withDetail(questDetail(memberCount = 3)).leave)
    }

    @Test
    fun aQuestThatVanishesWithoutACancelIsNotFound() {
        val gone = ready.withGone() // 화면이 다시 보여서 받았더니 404
        assertTrue(gone.notFound)
        assertNull(gone.leave)
        assertNull(gone.detail)
        // 참여 같은 다른 동작 뒤에 사라졌어도 안내 없이 "찾을 수 없어요"
        val afterJoin = ready.begin(DetailAction.JOIN)!!.afterSuccess(DetailAction.JOIN).state.withGone()
        assertTrue(afterJoin.notFound)
        assertNull(afterJoin.leave)
    }

    @Test
    fun deletingLeavesAndAnAlreadyDeletedQuestCountsAsDeleted() {
        val started = ready.begin(DetailAction.DELETE)!!
        val done = started.afterSuccess(DetailAction.DELETE)
        assertEquals("퀘스트를 삭제했어요.", done.state.leave)
        assertFalse(done.reload)
        assertNull(done.state.busy)
        // 이미 없어진 퀘스트를 지우려 했음(USERQUEST404): 원하던 상태라서 삭제한 것처럼 떠남
        val already = started.afterFailure(
            ApiException(UserQuestCodes.NOT_FOUND, "x"),
            wanted = setOf(UserQuestCodes.NOT_FOUND),
            leaveIfWanted = DELETED_NOTICE,
        )
        assertEquals(DELETED_NOTICE, already.state.leave)
        assertFalse(already.reload)
        assertFalse(already.state.notFound)
    }

    @Test
    fun aFailureIsHandledAccordingToWhatItMeans() {
        val joining = ready.begin(DetailAction.JOIN)!!
        // 이미 참여함 = 원하던 상태: 오류 없이 상세를 다시 받아 맞춤
        val already = joining.afterFailure(ApiException(UserQuestCodes.ALREADY_JOINED, "x"), wanted = setOf(UserQuestCodes.ALREADY_JOINED))
        assertTrue(already.reload)
        assertNull(already.state.actionError)
        assertTrue(already.state.settling)
        // 정원이 참 = 앱이 아는 상태가 서버와 어긋남: 이유를 알리고 상세를 다시 받아 맞춤
        val full = joining.afterFailure(ApiException(UserQuestCodes.FULL, "x"))
        assertTrue(full.reload)
        assertEquals(QUEST_FULL_MESSAGE, full.state.actionError)
        assertTrue(full.state.settling)
        // 퀘스트가 사라짐
        val gone = joining.afterFailure(ApiException(UserQuestCodes.NOT_FOUND, "x"))
        assertTrue(gone.state.notFound)
        assertNull(gone.state.detail)
        assertNull(gone.state.busy)
        assertFalse(gone.reload)
        // 그 밖(인터넷 끊김, 권한 없음 등): 이유만 알리고 버튼이 풀림
        val network = joining.afterFailure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertEquals("인터넷 연결을 확인해 주세요.", network.state.actionError)
        assertNull(network.state.busy)
        assertFalse(network.reload)
        // 어긋난 경우에도 다시 받지 않기로 한 동작(신고)은 이유만 알림
        val noReload = ready.begin(DetailAction.REPORT)!!.afterFailure(ApiException(UserQuestCodes.RECRUIT_CLOSED, "x"), reload = false)
        assertFalse(noReload.reload)
        assertNull(noReload.state.busy)
        assertEquals("모집이 끝났어요.", noReload.state.actionError)
    }

    @Test
    fun verifyingCelebratesOnlyWhenTheQuestSucceeded() {
        val running = ready.begin(DetailAction.VERIFY, locating = true)!!
        // 첫 사람: 아직 성공 아님 (성공까지 1명 더). 점수는 성공하는 순간에 들어감
        val first = running.afterSuccess(DetailAction.VERIFY, UserQuestVerifyResponse("2026-12-02T12:00:00", false, 0, 130, 1))
        assertNull(first.state.celebration)
        // 배너는 한 줄: 남은 사람 수는 다시 받은 상세의 상태 안내가 알려서 같은 뜻을 두 번 쓰지 않음
        assertEquals("인증했어요.", first.state.notice)
        assertTrue(first.reload)
        // 만든 사람이 혼자 인증한 경우(아직 혼자라 성공은 아님)도 같은 한 줄
        val alone = running.afterSuccess(DetailAction.VERIFY, UserQuestVerifyResponse("2026-12-02T12:00:00", false, 0, 130, 1))
        assertEquals("인증했어요.", alone.state.notice)
        assertNull(alone.state.celebration)
        // 두 번째 사람: 이 인증으로 성공, +100점. 축하 창
        val last = running.afterSuccess(DetailAction.VERIFY, UserQuestVerifyResponse("2026-12-02T12:30:00", true, 100, 230, 0))
        assertEquals("파티 성공! +100점을 받았어요.", last.state.celebration)
        assertNull(last.state.notice) // 축하 창이 있어서 배너는 없음
        // 이미 성공한 퀘스트에 같은 날 인증해도 축하 창 (+100점)
        val afterSuccess = running.afterSuccess(DetailAction.VERIFY, UserQuestVerifyResponse("2026-12-02T13:00:00", true, 100, 330, 0))
        assertEquals("파티 성공! +100점을 받았어요.", afterSuccess.state.celebration)
        // 같은 날 두 번째 성공: 점수는 없지만 성공은 성공
        val noPoint = running.afterSuccess(DetailAction.VERIFY, UserQuestVerifyResponse("2026-12-02T12:30:00", true, 0, 230, 0))
        assertEquals("파티 성공! 오늘은 이미 성공 보너스를 받아서 점수는 없어요.", noPoint.state.celebration)
        // 위치를 못 받음 = 서버까지 가지 않은 실패: 이유만 알리고 위치 잡는 중 표시도 풀림
        val noLocation = running.afterFailure(ApiException("LOCATION", LOCATION_FAILED_MESSAGE))
        assertEquals(LOCATION_FAILED_MESSAGE, noLocation.state.actionError)
        assertFalse(noLocation.state.locating)
        assertNull(noLocation.state.busy)
        // 기기의 위치(GPS)가 꺼져 있음 = 역시 서버까지 가지 않은 실패: 켜라고 알리고 위치 잡는 중 표시도 풀림
        val gpsOff = running.afterFailure(ApiException("LOCATION", GPS_OFF_MESSAGE))
        assertEquals(GPS_OFF_MESSAGE, gpsOff.state.actionError)
        assertFalse(gpsOff.state.locating)
        assertNull(gpsOff.state.busy)
        assertFalse(gpsOff.reload)
        // 반경 밖: 지도 화면과 같은 문구
        val outside = running.afterFailure(ApiException("COMPLETION4001", "서버 문구"))
        assertEquals("장소의 인증 반경 밖에 있어요. 조금 더 가까이 가서 다시 시도해 주세요.", outside.state.actionError)
    }

    @Test
    fun reportingDoesNotReloadBecauseAHiddenQuestWouldBeNotFoundForANonMember() {
        val done = ready.begin(DetailAction.REPORT)!!.afterSuccess(DetailAction.REPORT)
        assertFalse(done.reload)
        assertNull(done.state.busy)
        assertEquals("신고했어요. 여러 명이 신고하면 퀘스트가 숨겨져요.", done.state.notice)
    }

    @Test
    fun aFailedReloadKeepsTheDetailAndOnlyTellsWhy() {
        val kept = ready.withLoadError("인터넷 연결을 확인해 주세요.")
        assertNotNull(kept.detail)
        assertEquals("인터넷 연결을 확인해 주세요.", kept.refreshError)
        assertNull(kept.actionError) // 동작이 실패한 것이 아니라서 동작 오류 칸에 넣지 않음
        assertNull(kept.error)
        // 보여줄 상세가 없으면 오류 화면
        val none = UserQuestDetailUiState().withLoadError("m")
        assertEquals("m", none.error)
        assertNull(none.detail)
        assertFalse(none.loading)
        // 동작 뒤의 다시 받기가 실패해도 버튼은 풀림 (영영 막히지 않게)
        val settlingFailed = ready.begin(DetailAction.JOIN)!!.afterSuccess(DetailAction.JOIN).state.withLoadError("m")
        assertNull(settlingFailed.busy)
        assertFalse(settlingFailed.settling)
    }

    @Test
    fun theReloadFailureNoticeGoesAwayOnceTheNextReloadSucceedsOrANewActionStarts() {
        val failed = ready.withLoadError("인터넷 연결을 확인해 주세요.")
        // 다음 다시 받기가 성공하면 지워짐 (옛 문구가 영영 남지 않음)
        val recovered = failed.withDetail(questDetail(memberCount = 3))
        assertNull(recovered.refreshError)
        assertEquals(3, recovered.detail!!.memberCount)
        // 다시 받기가 실패해도 동작 오류는 건드리지 않음: 동작 실패 문구는 따로 다음 동작까지 있음
        val both = ready.copy(actionError = "수행일 당일에만 인증할 수 있어요.").withLoadError("인터넷 연결을 확인해 주세요.")
        assertEquals("수행일 당일에만 인증할 수 있어요.", both.actionError)
        assertEquals("인터넷 연결을 확인해 주세요.", both.refreshError)
        // 새 동작을 시작하면 지난 오류와 같이 지움
        assertNull(failed.begin(DetailAction.JOIN)!!.refreshError)
        // 상세가 없어서 오류 화면이 되는 경우에는 refreshError를 쓰지 않음
        assertNull(UserQuestDetailUiState().withLoadError("m").refreshError)
    }
}
