package com.bbolbbol.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    // ---------------- 성공 응답인데 본문을 못 읽음: 던지지 않고 DECODE 실패로 ----------------

    private fun ok(data: String) = """{"success":true,"code":"COMMON200","message":"요청 성공","data":$data}"""

    @Test
    fun aSuccessBodyTheAppCannotReadBecomesADecodeFailureInsteadOfThrowing() {
        val bodies = listOf(
            ok("""{"places":[{"placeId":1}]}"""), // 꼭 있어야 할 칸(name, lat 등)이 없음
            ok("""{"places":"없음"}"""), // 타입이 다름
            ok("""{"places":[{"placeId":"하나","name":"경복궁","lat":37.5,"lng":126.9,"isHot":true,"isCompleted":false}]}"""),
            "<html><body>와이파이 로그인</body></html>", // JSON이 아닌 본문 (와이파이 로그인 페이지, 프록시 오류 페이지)
            "", // 빈 본문
            """{"success":true""", // 중간에 끊긴 JSON
        )
        for (body in bodies) {
            val result = runBlocking { apiCall { Network.json.decodeFromString<ApiResponse<PlaceListResponse>>(body) } }
            val e = result.exceptionOrNull() as ApiException
            assertEquals(body, "DECODE", e.code)
            // 서버 오류(COMMON500)와 같은 문구: 사용자가 할 수 있는 일이 같음
            assertEquals(body, "잠시 후 다시 시도해 주세요.", e.message)
        }
        assertEquals("DECODE", DECODE_ERROR)
    }

    // 실제 변환기(Retrofit + kotlinx.serialization)로 받아도 같음: 서버 대신 가짜 호출이 HTTP 200에 읽을 수 없는 본문을 돌려줌
    @Test
    fun anUnreadableSuccessResponseFromRetrofitIsADecodeFailure() {
        for (body in listOf("<html>502 Bad Gateway</html>", ok("""{"categories":[{"code":"CAFE"}]}"""), "")) {
            val api = createApiService(FakeCalls(200, body))
            val e = runBlocking { apiCall { api.placeCategories() } }.exceptionOrNull() as ApiException
            assertEquals(body, "DECODE", e.code)
        }
        // 읽을 수 있는 응답은 그대로 성공
        val good = createApiService(FakeCalls(200, ok("""{"categories":[{"code":"CAFE","name":"카페"}]}""")))
        assertEquals(listOf(Category("CAFE", "카페")), runBlocking { apiCall { good.placeCategories() } }.getOrThrow().categories)
        // 서버가 거절한 응답(4xx, 5xx)의 본문이 JSON이 아니면 전처럼 HTTP 상태 코드로 (DECODE가 아님)
        val gateway = createApiService(FakeCalls(502, "<html>502 Bad Gateway</html>"))
        val e = runBlocking { apiCall { gateway.placeCategories() } }.exceptionOrNull() as ApiException
        assertEquals("HTTP502", e.code)
        assertEquals("잠시 후 다시 시도해 주세요.", e.message)
    }

    // 홈 새로고침처럼 여러 요청을 async로 같이 보낼 때: 하나가 읽을 수 없는 응답이어도 예외가 새지 않아서 나머지 결과를 그대로 씀.
    // (예외가 새면 coroutineScope가 형제 요청을 취소하고 viewModelScope까지 올라가 앱이 죽었음)
    @Test
    fun anUnreadableResponseAmongParallelCallsDoesNotCancelTheOthers() {
        val broken = createApiService(FakeCalls(200, "<html>ok</html>"))
        val good = createApiService(FakeCalls(200, ok("""{"categories":[{"code":"CAFE","name":"카페"}]}""")))
        val (first, second) = runBlocking {
            coroutineScope {
                val a = async { apiCall { broken.placeCategories() } }
                val b = async { apiCall { good.placeCategories() } }
                a.await() to b.await()
            }
        }
        assertEquals("DECODE", (first.exceptionOrNull() as ApiException).code)
        assertTrue(second.isSuccess)
    }
}
