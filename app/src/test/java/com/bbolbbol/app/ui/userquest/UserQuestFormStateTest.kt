package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.UserQuestCodes
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 만들기·수정 화면이 저장 버튼을 눌러도 되는지 정하는 규칙 (화면 없이 확인함) */
class UserQuestFormStateTest {
    private val today = LocalDate.of(2026, 12, 2)
    private val ready = UserQuestFormUiState(editing = false, questDate = today.plusDays(3), recruitUntil = today.plusDays(2))

    @Test
    fun aReadyFormCanBeSubmitted() {
        assertTrue(ready.canSubmit())
    }

    @Test
    fun itCannotBeSubmittedWhileLoadingOrAfterALoadErrorOrWhileSaving() {
        assertFalse(ready.copy(loading = true).canSubmit()) // 지도에서 넘어온 장소나 수정할 퀘스트를 받는 중
        assertFalse(ready.copy(loadError = "퀘스트를 찾을 수 없어요.").canSubmit())
        assertFalse(ready.copy(saving = true).canSubmit()) // 저장 요청이 나가 있음 (연타 방지)
    }

    @Test
    fun onceSavedItCanNeverBeSubmittedAgainSoNothingIsCreatedTwice() {
        // 성공했지만 화면이 상세로 넘어가는 동안: saving을 풀지 않아서 버튼이 다시 눌리지 않음
        val saved = ready.copy(saving = true).afterSaved(7)
        assertEquals(7L, saved.savedId)
        assertTrue(saved.saving)
        assertFalse(saved.canSubmit())
        // saving이 풀린 상태가 되더라도 savedId만으로 막힘
        assertFalse(saved.copy(saving = false).canSubmit())
        assertFalse(ready.copy(savedId = 7).canSubmit())
    }

    @Test
    fun changingTheSearchQueryEndsARunningSearchAndClearsItsError() {
        val running = ready.copy(searchQuery = "카페", searching = true, searchError = "지난 오류", searchResults = listOf(candidate("k1")))
        val typed = running.withSearchQuery("카페 광화문")
        assertEquals("카페 광화문", typed.searchQuery)
        assertFalse(typed.searching) // 취소된 검색의 [검색 중]이 남지 않음
        assertNull(typed.searchError)
        assertEquals(running.searchResults, typed.searchResults) // 이미 나온 결과는 다음 검색까지 그대로
    }

    @Test
    fun aRefusedSaveCanBeSubmittedAgainAfterFixingTheInput() {
        // 서버가 거절하면(afterSaveFailed) saving이 풀리고 savedId는 없어서 고친 뒤 다시 저장할 수 있음
        val sending = ready.copy(saving = true)
        assertFalse(sending.canSubmit())
        val refused = sending.afterSaveFailed(ApiException("COMMON400", "입력값을 다시 확인해 주세요."))
        assertFalse(refused.saving) // 풀지 않으면 버튼이 영영 눌리지 않음
        assertNull(refused.savedId)
        assertTrue(refused.canSubmit())
    }

    @Test
    fun aRefusedSaveShowsTheReasonOnTheFieldOrBelowWhenTheFieldIsUnknown() {
        // 서버가 칸별 이유를 주면 그 칸에만 보임
        val titleRefused = Network.json.parseToJsonElement("""{"errors":[{"field":"title","reason":"제목 오류"}]}""")
        val onField = ready.copy(saving = true).afterSaveFailed(ApiException("COMMON400", "입력값을 다시 확인해 주세요.", titleRefused))
        assertEquals("제목 오류", onField.errors.title)
        assertNull(onField.formError)
        assertTrue(onField.canSubmit())
        // 칸을 알 수 없는 이유(하루 한도 등)는 아래쪽 문구로만 보임
        val daily = ready.copy(saving = true).afterSaveFailed(ApiException(UserQuestCodes.DAILY_LIMIT, "서버 문구"))
        assertFalse(daily.errors.any)
        assertEquals("오늘 만들 수 있는 퀘스트 수를 넘었어요. 내일 다시 만들어 주세요.", daily.formError)
        assertTrue(daily.canSubmit())
    }

    @Test
    fun everyRefusalByTheValidationCountsAsANewFieldErrorSoTheScreenScrollsAgain() {
        val errors = FormErrors(title = "제목 오류")
        val first = ready.afterInvalidInput(errors)
        assertEquals(errors, first.errors)
        assertEquals(1, first.errorSeq)
        assertNull(first.formError)
        assertFalse(first.saving) // 요청은 나가지 않았음
        assertTrue(first.canSubmit())
        // 같은 오류로 다시 눌러도 다시 셈: 그 사이 사용자가 다른 곳으로 스크롤해 갔을 수 있음
        assertEquals(2, first.afterInvalidInput(errors).errorSeq)
        // 칸 오류가 없던 처음에는 0 (처음 열 때는 스크롤하지 않음)
        assertEquals(0, ready.errorSeq)
    }

    @Test
    fun theServerRefusingAFieldCountsButAReasonWithoutAFieldDoesNot() {
        val titleRefused = Network.json.parseToJsonElement("""{"errors":[{"field":"title","reason":"제목 오류"}]}""")
        val onField = ready.copy(saving = true).afterSaveFailed(ApiException("COMMON400", "입력값을 다시 확인해 주세요.", titleRefused))
        assertEquals(1, onField.errorSeq)
        // 칸을 알 수 없는 이유(하루 한도 등)는 칸 오류가 아님: 이유가 버튼 바로 위에 보이므로 스크롤하지 않고 세지도 않음
        val daily = onField.copy(saving = true).afterSaveFailed(ApiException(UserQuestCodes.DAILY_LIMIT, "서버 문구"))
        assertEquals(1, daily.errorSeq)
        assertFalse(daily.errors.any)
        // 장소나 정원 문제는 그 칸의 오류라서 셈
        val place = ready.copy(saving = true).afterSaveFailed(ApiException(UserQuestCodes.PLACE_NOT_VERIFIED, "서버 문구"))
        assertEquals(1, place.errorSeq)
        assertEquals(FormSection.PLACE, firstErrorSection(place.errors))
    }
}
