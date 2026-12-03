package com.bbolbbol.app.ui.mypage

import androidx.compose.ui.graphics.Color
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.MeResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.ui.theme.BbolPastels
import com.bbolbbol.app.ui.theme.DEFAULT_PROFILE_COLOR
import com.bbolbbol.app.ui.theme.ProfileColorCodes
import com.bbolbbol.app.ui.theme.normalizeProfileColor
import com.bbolbbol.app.ui.theme.parseProfileColor
import com.bbolbbol.app.ui.theme.profileColorOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 마이페이지 "프로필 꾸미기": 색 글자 변환, 실패 문구, 초안(고르는 중)과 [확인] 저장 전후 상태 (ProfileEditSheet.kt, Color.kt) */
class ProfileEditTest {

    // ---------------- 색 글자 ↔ 색 ----------------

    @Test
    fun colorCodeParsesIgnoringCase() {
        assertEquals(Color(0xFFDCEAFF), parseProfileColor("#DCEAFF"))
        assertEquals(Color(0xFFDCEAFF), parseProfileColor("#dceaff")) // 서버는 대문자로 주지만 소문자도 받음
        assertEquals(Color(0xFFF3E3FF), parseProfileColor("#F3e3Ff"))
    }

    @Test
    fun wrongColorCodeIsNull() {
        assertNull(parseProfileColor(null))
        assertNull(parseProfileColor(""))
        assertNull(parseProfileColor("DCEAFF")) // # 없음
        assertNull(parseProfileColor("#DCEAF")) // 5자리
        assertNull(parseProfileColor("#FFDCEAFF")) // 8자리(투명도)는 서버 형식이 아님
        assertNull(parseProfileColor("#GGGGGG"))
        assertNull(parseProfileColor(" #DCEAFF"))
    }

    @Test
    fun missingOrWrongColorFallsBackToDefault() {
        val sky = Color(0xFFDCEAFF)
        assertEquals(sky, profileColorOf(null)) // 아직 안 고름
        assertEquals(sky, profileColorOf("파랑"))
        assertEquals(Color(0xFFFFE9A8), profileColorOf("#ffe9a8"))
    }

    @Test
    fun normalizedCodeIsUppercaseOrDefault() {
        assertEquals("#E8E3FF", normalizeProfileColor("#e8e3ff"))
        assertEquals(DEFAULT_PROFILE_COLOR, normalizeProfileColor(null))
        assertEquals(DEFAULT_PROFILE_COLOR, normalizeProfileColor("#12345"))
    }

    @Test
    fun paletteHasEightColorsStartingWithPastels() {
        assertEquals(8, ProfileColorCodes.size)
        assertEquals(8, ProfileColorCodes.toSet().size) // 겹치는 색 없음
        // 바텀시트가 색 이름을 같은 순서(번호)로 꺼내 씀 → 개수가 다르면 시트가 죽음
        assertEquals(ProfileColorCodes.size, PROFILE_COLOR_NAMES.size)
        assertEquals(BbolPastels, ProfileColorCodes.take(4).map { profileColorOf(it) }) // 앞 4개는 예전 파스텔과 같음
        assertEquals(DEFAULT_PROFILE_COLOR, ProfileColorCodes.first())
        // 모두 서버 형식(대문자 #RRGGBB)이라 PATCH에 그대로 보낼 수 있음
        ProfileColorCodes.forEach { assertEquals(it, normalizeProfileColor(it)) }
    }

    // ---------------- 실패 문구 ----------------

    @Test
    fun photoErrorCodesHaveFriendlyMessages() {
        assertEquals("사진 용량이 너무 커요.", profileErrorMessage(ApiException("FILE413", "파일 용량은 10MB를 넘을 수 없습니다.")))
        assertEquals("사진을 읽을 수 없어요. 다른 사진을 골라 주세요.", profileErrorMessage(ApiException("FILE4001", "파일이 없거나 지원하지 않는 형식입니다.")))
        assertEquals(
            "지금 사진을 처리하는 사람이 많아요. 잠시 뒤 다시 시도해 주세요.",
            profileErrorMessage(ApiException("FILE503", "사진 처리 요청이 많습니다. 잠시 후 다시 시도해주세요.")),
        )
    }

    @Test
    fun otherErrorsUseApiCallMessage() {
        assertEquals("인터넷 연결을 확인해 주세요.", profileErrorMessage(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals("사용자를 찾을 수 없습니다.", profileErrorMessage(ApiException("USER404", "사용자를 찾을 수 없습니다.")))
        assertEquals(PROFILE_PHOTO_READ_FAIL, profileErrorMessage(Exception(PROFILE_PHOTO_READ_FAIL))) // 고른 파일을 못 읽음
        assertEquals("잠시 후 다시 시도해 주세요.", profileErrorMessage(Exception()))
    }

    // ---------------- 초안(고르는 중)과 [확인] ----------------

    private val saved = MyPageUiState(profileColor = "#DDF3E2", profileImageUrl = "/files/profiles/old.jpg")
    private fun photo() = PickedPhoto(byteArrayOf(1, 2, 3), preview = null)

    @Test
    fun openingSheetStartsDraftFromSavedValues() {
        val open = saved.copy(profileError = "지난 문구").openProfileDraft()
        assertEquals(ProfileDraft("#DDF3E2"), open.profileDraft)
        assertNull(open.profileError)
        assertFalse(open.canConfirmProfile()) // 아무것도 안 바꿨으면 [확인]을 누를 수 없음
        // 색을 안 골랐던 사람(null)은 기본색으로 시작하고, 기본색 그대로면 바뀐 것이 아님
        val fresh = MyPageUiState().openProfileDraft()
        assertEquals(DEFAULT_PROFILE_COLOR, fresh.profileDraft!!.color)
        assertNull(fresh.pendingColor())
    }

    @Test
    fun pickingColorChangesOnlyDraft() {
        val picked = saved.openProfileDraft().draftColor("#ffe2cc")
        assertEquals("#FFE2CC", picked.profileDraft!!.color) // 비교하기 좋게 대문자로
        assertEquals("#DDF3E2", picked.profileColor) // 저장된 색은 그대로 (마이페이지 동그라미도 그대로)
        assertEquals("#FFE2CC", picked.pendingColor())
        assertNull(picked.pendingPhotoChange())
        assertTrue(picked.canConfirmProfile())
        // 원래 색으로 다시 고르면 바뀐 것이 없음
        assertFalse(picked.draftColor("#DDF3E2").canConfirmProfile())
    }

    @Test
    fun pickingPhotoStoresItInDraft() {
        val p = photo()
        val reading = saved.openProfileDraft().copy(profilePhotoReading = true)
        assertFalse(reading.draftColor("#FFE2CC").canConfirmProfile()) // 사진을 읽는 중에는 [확인]을 막음
        val picked = reading.draftPhoto(p)
        assertFalse(picked.profilePhotoReading)
        assertEquals("/files/profiles/old.jpg", picked.profileImageUrl) // 아직 안 올림
        assertSame(p, (picked.pendingPhotoChange() as PhotoChange.Upload).photo)
        assertTrue(picked.draftHasPhoto())
        assertTrue(picked.canConfirmProfile())
    }

    @Test
    fun removingPhotoMarksSavedPhotoAndDropsNewOne() {
        // 저장된 사진 지우기 → [확인] 때 DELETE. 미리보기는 색 발바닥
        val removed = saved.openProfileDraft().draftRemovePhoto()
        assertEquals("/files/profiles/old.jpg", removed.profileImageUrl) // 아직 안 지움
        assertNull(removed.draftPhotoUrl())
        assertFalse(removed.draftHasPhoto()) // [사진 지우기] 버튼이 사라짐
        assertEquals(PhotoChange.Delete, removed.pendingPhotoChange())
        assertTrue(removed.canConfirmProfile())

        // 사진이 없던 사람이 새로 고른 사진을 지우면 그냥 버림 → 바뀐 것 없음
        val noPhoto = MyPageUiState().openProfileDraft().draftPhoto(photo())
        assertTrue(noPhoto.canConfirmProfile())
        val dropped = noPhoto.draftRemovePhoto()
        assertNull(dropped.profileDraft!!.newPhoto)
        assertFalse(dropped.profileDraft!!.removeSavedPhoto)
        assertNull(dropped.pendingPhotoChange())
        assertFalse(dropped.canConfirmProfile())

        // 저장된 사진이 있는데 새 사진을 골랐다가 지우면 새 사진은 버리고 저장된 사진도 지우기로 함 (미리보기 = 색 발바닥)
        val both = saved.openProfileDraft().draftPhoto(photo()).draftRemovePhoto()
        assertNull(both.profileDraft!!.newPhoto)
        assertFalse(both.draftHasPhoto())
        assertEquals(PhotoChange.Delete, both.pendingPhotoChange())

        // 지우기로 한 뒤 새 사진을 고르면 지우기는 취소되고 새 사진으로 바꿈
        val replaced = removed.draftPhoto(photo())
        assertFalse(replaced.profileDraft!!.removeSavedPhoto)
        assertTrue(replaced.pendingPhotoChange() is PhotoChange.Upload)
    }

    @Test
    fun cancelDiscardsDraftButNotWhileSaving() {
        val edited = saved.openProfileDraft().draftColor("#FFE2CC").draftRemovePhoto()
        val cancelled = edited.discardProfileDraft()
        assertNull(cancelled.profileDraft) // 시트가 닫힘
        assertEquals("#DDF3E2", cancelled.profileColor) // 저장된 값은 그대로
        assertEquals("/files/profiles/old.jpg", cancelled.profileImageUrl)
        // 다시 열면 저장된 값부터 다시 시작
        assertEquals(ProfileDraft("#DDF3E2"), cancelled.openProfileDraft().profileDraft)

        // 저장 중에는 닫지 않고 고르기도 무시함
        val saving = edited.profileSaveStarted()
        assertFalse(saving.canConfirmProfile())
        assertSame(saving, saving.discardProfileDraft())
        assertSame(saving, saving.draftColor("#E8E3FF"))
        assertSame(saving, saving.draftRemovePhoto())
    }

    @Test
    fun confirmSavesAllAndClosesSheet() {
        val saving = saved.openProfileDraft().draftPhoto(photo()).draftColor("#FFE2CC").profileSaveStarted()
        assertTrue(saving.profileSaving)
        val done = saving.photoSaved("/files/profiles/new.jpg").colorSaved("#FFE2CC").profileSaveDone()
        assertFalse(done.profileSaving)
        assertNull(done.profileDraft) // 시트가 닫힘
        assertEquals("/files/profiles/new.jpg", done.profileImageUrl) // 마이페이지 동그라미에 새 사진
        assertEquals("#FFE2CC", done.profileColor)
    }

    @Test
    fun partialFailureKeepsSavedPartAndRetriesOnlyTheRest() {
        // 사진은 올라갔고 색 저장이 실패함
        val failed = saved.openProfileDraft().draftPhoto(photo()).draftColor("#FFE2CC").profileSaveStarted()
            .photoSaved("/files/profiles/new.jpg")
            .profileSaveFailed(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))
        assertFalse(failed.profileSaving)
        assertEquals("인터넷 연결을 확인해 주세요.", failed.profileError) // 시트 안에 실패 문구
        assertEquals("/files/profiles/new.jpg", failed.profileImageUrl) // 성공한 사진은 저장된 값
        assertEquals("#DDF3E2", failed.profileColor) // 실패한 색은 저장 안 됨
        // 시트는 열려 있고 초안에는 고른 색이 남아 있어서 [확인]은 색만 다시 저장함
        assertEquals("#FFE2CC", failed.profileDraft!!.color)
        assertNull(failed.pendingPhotoChange())
        assertEquals("#FFE2CC", failed.pendingColor())
        assertTrue(failed.canConfirmProfile())
    }

    @Test
    fun photoFailureKeepsOldPhotoAndShowsMessage() {
        val failed = saved.openProfileDraft().draftPhoto(photo()).profileSaveStarted()
            .profileSaveFailed(ApiException("FILE413", "파일 용량은 10MB를 넘을 수 없습니다."))
        assertEquals("/files/profiles/old.jpg", failed.profileImageUrl)
        assertEquals("사진 용량이 너무 커요.", failed.profileError)
        assertTrue(failed.pendingPhotoChange() is PhotoChange.Upload) // 다시 [확인]하면 같은 사진을 다시 올림
        assertTrue(failed.canConfirmProfile())
        // 다시 [확인]을 누르면 지난 실패 문구는 지움
        assertNull(failed.profileSaveStarted().profileError)
    }

    @Test
    fun deleteSuccessReturnsToColorPaw() {
        val done = saved.openProfileDraft().draftRemovePhoto().profileSaveStarted().photoSaved(null).profileSaveDone()
        assertNull(done.profileImageUrl)
        assertEquals("#DDF3E2", done.profileColor) // 바탕색은 그대로
    }

    // ---------------- GET /users/me 응답 ----------------

    @Test
    fun meResponseReadsProfileFields() {
        val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"userId":1,"email":"a@b.c","nickname":"뽈뽈이","loginType":"EMAIL","onboardingCompleted":true,"profileColor":"#FFE6ED","profileImageUrl":"/files/profiles/abc.jpg"}}"""
        val me = Network.json.decodeFromString<ApiResponse<MeResponse>>(body).data!!
        assertEquals("#FFE6ED", me.profileColor)
        assertEquals("/files/profiles/abc.jpg", me.profileImageUrl)
    }

    @Test
    fun meResponseWithoutProfileFieldsStillDecodes() {
        // 프로필 필드가 없는 옛 서버, 또는 아직 안 고른 사용자(null)
        val old = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"userId":1,"nickname":"뽈뽈이","loginType":"KAKAO","onboardingCompleted":true}}"""
        val me = Network.json.decodeFromString<ApiResponse<MeResponse>>(old).data!!
        assertNull(me.profileColor)
        assertNull(me.profileImageUrl)
        val nulls = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"userId":1,"loginType":"EMAIL","onboardingCompleted":true,"profileColor":null,"profileImageUrl":null}}"""
        assertNull(Network.json.decodeFromString<ApiResponse<MeResponse>>(nulls).data!!.profileColor)
    }
}
