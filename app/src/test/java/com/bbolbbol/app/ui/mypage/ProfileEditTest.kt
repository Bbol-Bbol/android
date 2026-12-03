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
import org.junit.Assert.assertTrue
import org.junit.Test

/** 마이페이지 "프로필 꾸미기": 색 글자 변환, 실패 문구, 저장 전후 상태 (ProfileEditSheet.kt, Color.kt) */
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

    // ---------------- 저장 전후 상태 ----------------

    @Test
    fun colorSaveSuccessKeepsServerValue() {
        val before = MyPageUiState(profileColor = null)
        val saving = before.profileSaveStarted().copy(profileColor = "#FFE2CC") // 누르자마자 고른 색을 먼저 보여 줌
        assertTrue(saving.profileSaving)
        val after = saving.colorSaveFinished(previous = null, result = Result.success("#FFE2CC"))
        assertFalse(after.profileSaving)
        assertEquals("#FFE2CC", after.profileColor)
        assertNull(after.profileError)
    }

    @Test
    fun colorSaveFailureRevertsToPreviousColor() {
        val saving = MyPageUiState(profileColor = "#DDF3E2").profileSaveStarted().copy(profileColor = "#FFE2CC")
        val after = saving.colorSaveFinished(previous = "#DDF3E2", result = Result.failure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertFalse(after.profileSaving)
        assertEquals("#DDF3E2", after.profileColor)
        assertEquals("인터넷 연결을 확인해 주세요.", after.profileError)
    }

    @Test
    fun imageUploadAndDeleteUpdateUrl() {
        val start = MyPageUiState(profileImageUrl = "/files/profiles/old.jpg", profileError = "전에 난 에러").profileSaveStarted()
        assertNull(start.profileError) // 저장을 시작하면 지난 문구는 지움

        val uploaded = start.imageSaveFinished(Result.success("/files/profiles/new.jpg"), "프로필 사진을 바꿨어요.")
        assertEquals("/files/profiles/new.jpg", uploaded.profileImageUrl)
        assertEquals("프로필 사진을 바꿨어요.", uploaded.profileNotice)
        assertFalse(uploaded.profileSaving)

        val deleted = uploaded.profileSaveStarted().imageSaveFinished(Result.success(null), "프로필 사진을 지웠어요.")
        assertNull(deleted.profileImageUrl) // 지우면 색 발바닥으로 돌아감
        assertEquals("프로필 사진을 지웠어요.", deleted.profileNotice)
    }

    @Test
    fun imageFailureKeepsOldPhoto() {
        val after = MyPageUiState(profileImageUrl = "/files/profiles/old.jpg").profileSaveStarted()
            .imageSaveFinished(Result.failure(ApiException("FILE413", "파일 용량은 10MB를 넘을 수 없습니다.")), "프로필 사진을 바꿨어요.")
        assertEquals("/files/profiles/old.jpg", after.profileImageUrl)
        assertEquals("사진 용량이 너무 커요.", after.profileError)
        assertNull(after.profileNotice)
        assertFalse(after.profileSaving)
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
