package com.bbolbbol.app.ui.mission

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.FakeCalls
import com.bbolbbol.app.data.createApiService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 인증 사진을 임무 결과와 함께 올리기 (MissionUpload.kt): 요청이 서버가 받는 모양으로 나가는지,
 * 임무 필드 때문에 거절되면 임무 없이 한 번만 다시 올리는지. 서버 대신 가짜 호출 공장(FakeCalls)으로 Retrofit이 만든 요청을 봄
 */
class MissionUploadTest {
    private val jpeg = "JPEG".toByteArray()

    private val uploaded =
        """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"photoUrl":"/files/completions/41.jpg","bonusPoint":50,"missionBonusPoint":30,"totalPoint":1380}}"""
    private val uploadedWithoutMission =
        """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"photoUrl":"/files/completions/41.jpg","bonusPoint":50,"missionBonusPoint":0,"totalPoint":1350}}"""
    private val invalidInput =
        """{"success":false,"code":"COMMON400","message":"입력값을 다시 확인해 주세요.","data":{"errors":[{"field":"missionPassed","reason":"missionPassed는 true 또는 false여야 합니다."}]}}"""

    /** multipart 본문에서 파트 이름 → 값. 값은 머리글 뒤 빈 줄 다음부터 다음 경계 앞까지 글자 그대로 */
    private fun parts(body: String): Map<String, String> {
        val boundary = body.lineSequence().first().trim()
        return body.split(boundary).mapNotNull { part ->
            val name = Regex("""Content-Disposition: form-data; name="([^"]+)"""").find(part)?.groupValues?.get(1) ?: return@mapNotNull null
            name to part.substringAfter("\r\n\r\n").removeSuffix("\r\n")
        }.toMap()
    }

    @Test
    fun missionFieldsGoOutAsPlainTextWithoutQuotes() {
        val calls = FakeCalls(201, uploaded)
        val result = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, jpeg, MissionReport("CAFE_DRINK", passed = true)) }

        val request = calls.requests.single()
        assertEquals("POST", request.method)
        assertTrue(request.url.encodedPath.endsWith("/completions/41/photo"))
        assertTrue(request.body!!.contentType().toString().startsWith("multipart/form-data"))
        val sent = parts(calls.bodies.single())
        // 값에 따옴표가 붙으면("CAFE_DRINK") 서버가 형식 오류로 거절함
        assertEquals("CAFE_DRINK", sent["missionCode"])
        assertEquals("true", sent["missionPassed"])
        assertEquals("JPEG", sent["photo"])
        assertEquals(setOf("photo", "missionCode", "missionPassed"), sent.keys)
        assertFalse(calls.bodies.single().contains("\"CAFE_DRINK\""))
        // 사진 파트는 파일 이름과 종류가 있고, 임무 필드는 파일 이름이 없어서 서버가 폼 필드로 읽음
        assertTrue(calls.bodies.single().contains("""name="photo"; filename="photo.jpg""""))
        assertFalse(calls.bodies.single().contains("""name="missionCode"; filename"""))

        val upload = result.getOrThrow()
        assertEquals(30, upload.response.missionBonusPoint)
        assertEquals(50, upload.response.bonusPoint)
        assertEquals(1380L, upload.response.totalPoint)
        assertEquals(MissionReport("CAFE_DRINK", passed = true), upload.reported)
    }

    @Test
    fun aFailedMissionIsSentAsFalse() {
        val calls = FakeCalls(201, uploadedWithoutMission)
        val upload = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, jpeg, MissionReport("CAFE_DESSERT", passed = false)) }.getOrThrow()
        val sent = parts(calls.bodies.single())
        assertEquals("CAFE_DESSERT", sent["missionCode"])
        assertEquals("false", sent["missionPassed"])
        assertEquals(MissionReport("CAFE_DESSERT", passed = false), upload.reported)
        assertEquals(0, upload.response.missionBonusPoint)
    }

    @Test
    fun withoutAMissionOnlyThePhotoIsSent() {
        // 판정 없는 임무, 판정 못 함: 전처럼 사진만 올림
        val calls = FakeCalls(201, uploadedWithoutMission)
        val upload = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, jpeg, report = null) }.getOrThrow()
        assertEquals(setOf("photo"), parts(calls.bodies.single()).keys)
        assertNull(upload.reported)
    }

    @Test
    fun whenTheServerRejectsTheMissionFieldsThePhotoIsSentOnceMoreWithoutThem() {
        val calls = FakeCalls(listOf(400 to invalidInput, 201 to uploadedWithoutMission))
        val upload = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, jpeg, MissionReport("CAFE_DRINK", passed = true)) }.getOrThrow()

        assertEquals(2, calls.requests.size)
        assertEquals(setOf("photo", "missionCode", "missionPassed"), parts(calls.bodies[0]).keys)
        assertEquals(setOf("photo"), parts(calls.bodies[1]).keys) // 다시 올릴 때는 사진만
        assertEquals("JPEG", parts(calls.bodies[1])["photo"])
        // 사진과 사진 보너스는 살리고, 임무는 서버에 전해지지 않은 것으로 봄 (도장을 찍지 않음)
        assertEquals(50, upload.response.bonusPoint)
        assertNull(upload.reported)
    }

    @Test
    fun theRetryHappensOnlyOnce() {
        // 다시 올린 것도 입력값 오류면 그 실패를 그대로 돌려주고 더 올리지 않음
        val calls = FakeCalls(400, invalidInput)
        val error = runBlocking { uploadPhotoWithMission(createApiService(calls), 41, jpeg, MissionReport("CAFE_DRINK", passed = true)) }.exceptionOrNull()
        assertEquals(2, calls.requests.size)
        assertEquals("COMMON400", (error as ApiException).code)
    }

    @Test
    fun otherRejectionsAndPlainUploadsAreNotRetried() {
        // 이미 올렸음, 마감이 지남 같은 거절은 다시 올려도 같아서 한 번만 보냄
        val closed = FakeCalls(409, """{"success":false,"code":"COMPLETION4091","message":"이미 사진을 올렸습니다.","data":null}""")
        val again = runBlocking { uploadPhotoWithMission(createApiService(closed), 41, jpeg, MissionReport("CAFE_DRINK", passed = true)) }.exceptionOrNull()
        assertEquals(1, closed.requests.size)
        assertEquals("COMPLETION4091", (again as ApiException).code)

        // 임무 없이 올렸는데 입력값 오류면 다시 보낼 것이 없음
        val plain = FakeCalls(400, invalidInput)
        val error = runBlocking { uploadPhotoWithMission(createApiService(plain), 41, jpeg, report = null) }.exceptionOrNull()
        assertEquals(1, plain.requests.size)
        assertEquals("COMMON400", (error as ApiException).code)
    }
}
