package com.bbolbbol.app.data

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ApiCallTest {
    private fun httpError(status: Int, body: String) =
        HttpException(Response.error<Any>(status, body.toResponseBody("application/json".toMediaType())))

    private fun failureOf(block: suspend () -> ApiResponse<Unit>) =
        runBlocking { apiCall(block).exceptionOrNull() as ApiException }

    @Test
    fun serverMessageIsShownAsIs() {
        val e = failureOf {
            throw httpError(401, """{"success":false,"code":"AUTH4011","message":"이메일 또는 비밀번호가 일치하지 않습니다.","data":null}""")
        }
        assertEquals("AUTH4011", e.code)
        assertEquals("이메일 또는 비밀번호가 일치하지 않습니다.", e.message)
    }

    @Test
    fun serverErrorShowsRetryMessage() {
        val e = failureOf {
            throw httpError(500, """{"success":false,"code":"COMMON500","message":"Internal error","data":null}""")
        }
        assertEquals("COMMON500", e.code)
        assertEquals("잠시 후 다시 시도해 주세요.", e.message)
    }

    // 서버(local 프로파일)가 실제로 준 GET /places 응답. 서버가 필드 이름을 바꾸면 여기서 먼저 깨짐
    @Test
    fun placesResponseFromServerDecodes() {
        val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"places":[{"placeId":1,"name":"경복궁","category":"HERITAGE","lat":37.5796,"lng":126.977,"distance":0,"radius":300,"notifyRadius":400,"rewardPoint":300,"expectedPoint":300,"isHot":true,"hotType":"CURATED","visitedBefore":false,"isCompleted":false}]}}"""
        val place = Network.json.decodeFromString<ApiResponse<PlaceListResponse>>(body).data!!.places.single()
        assertEquals(
            Place(
                placeId = 1, name = "경복궁", lat = 37.5796, lng = 126.977, isHot = true, isCompleted = false, category = "HERITAGE",
                // 퀘스트 뽑기가 쓰는 필드 (ui/draw/)
                distance = 0, radius = 300, expectedPoint = 300, visitedBefore = false,
            ),
            place,
        )
    }

    @Test
    fun networkErrorShowsConnectionMessage() {
        val e = failureOf { throw IOException("timeout") }
        assertEquals("NETWORK", e.code)
        assertEquals("인터넷 연결을 확인해 주세요.", e.message)
    }
}
