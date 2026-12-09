package com.bbolbbol.app.data

import com.bbolbbol.app.BuildConfig
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import java.io.IOException

/**
 * 같이 퀘스트 API: 서버가 실제로 주는 모양의 응답을 읽는지, 요청이 서버 규칙대로 나가는지, 실패를 앱이 안 죽게 바꾸는지.
 * 서버가 필드 이름을 바꾸면 여기서 먼저 깨짐 (본문은 서버 DTO(UserQuestDtos.kt)와 응답 모양 골든을 보고 쓴 것.
 * null인 필드는 키를 넣고 null로 적음)
 */
class UserQuestApiTest {
    private fun ok(data: String, code: String = "COMMON200", message: String = "요청에 성공했습니다.") =
        """{"success":true,"code":"$code","message":"$message","data":$data}"""

    // ---------------- 서버가 실제로 주는 모양의 본문 ----------------

    // 공개 목록의 줄 두 개: 거리·카테고리가 있는 것, 거리·카테고리가 null이고 만든 사람이 탈퇴한 것
    private val summaryNear =
        """{"userQuestId":12,"title":"광화문 카페 같이 인증","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","category":"CAFE","lat":37.5725,"lng":126.9765,"questDate":"2026-12-05","recruitUntil":"2026-12-04","status":"RECRUITING","recruiting":true,"memberCount":2,"verifiedCount":0,"capacity":4,"distance":120,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE"},"isMember":false,"verified":false,"rewardPoint":0}"""
    private val summaryNoPlace =
        """{"userQuestId":11,"title":"편의점 앞 모임","placeName":"뽈뽈 편의점 종각점","address":"서울 종로구 종로1가 10","category":null,"lat":37.5702,"lng":126.983,"questDate":"2026-12-03","recruitUntil":"2026-12-03","status":"RECRUITING","recruiting":true,"memberCount":1,"verifiedCount":0,"capacity":2,"distance":null,"creator":{"nickname":"탈퇴한 사용자","ageGroup":null,"gender":null},"isMember":true,"verified":false,"rewardPoint":0}"""

    private val listBody = ok("""{"items":[$summaryNear,$summaryNoPlace],"nextCursor":11,"hasNext":true}""")

    // 상세 (참여자가 본 것): 참여자 줄에서 userId는 내 줄에만 있고 만든 사람 줄은 null
    private val memberDetailData =
        """{"userQuestId":7,"title":"광화문 카페 같이 인증","description":"카페 앞에서 같이 인증해요.","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":"CAFE","placeId":null,"questDate":"2026-12-02","recruitUntil":"2026-12-01","capacity":4,"memberCount":2,"verifiedCount":1,"status":"TODAY","recruiting":false,"succeededAt":null,"shareCode":"ABC234","showCreatorProfile":true,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":"MALE","interests":["LIBRARY"]},"members":[{"userId":null,"nickname":"종로탐험가","isCreator":true,"isMe":false,"verified":true},{"userId":2,"nickname":"뽈뽈이","isCreator":false,"isMe":true,"verified":false}],"isCreator":false,"isMember":true,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-01T09:00:00"}"""

    // 상세 (참여하지 않은 사람이 본 것): members가 빈 배열이고 인원은 memberCount로만 앎
    private val outsiderDetailData =
        """{"userQuestId":7,"title":"광화문 카페 같이 인증","description":"","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":null,"placeId":null,"questDate":"2026-12-02","recruitUntil":"2026-12-01","capacity":4,"memberCount":2,"verifiedCount":1,"status":"TODAY","recruiting":false,"succeededAt":null,"shareCode":"ABC234","showCreatorProfile":false,"creator":{"nickname":"종로탐험가","ageGroup":null,"gender":null,"interests":[]},"members":[],"isCreator":false,"isMember":false,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-01T09:00:00"}"""

    // 상세 (만든 사람이 본, 성공한 퀘스트): 모든 참여자 줄에 userId가 있고 성공 시각과 받은 점수가 있음. 뽈뽈에 있는 장소라 placeId가 있음
    private val succeededDetailData =
        """{"userQuestId":7,"title":"경복궁 같이 산책","description":"","placeName":"경복궁","address":"서울 종로구 세종로 1-1","lat":37.5796,"lng":126.977,"radius":300,"category":"HERITAGE","placeId":1,"questDate":"2026-12-02","recruitUntil":"2026-12-01","capacity":4,"memberCount":2,"verifiedCount":2,"status":"SUCCEEDED","recruiting":false,"succeededAt":"2026-12-02T12:30:00.123456","shareCode":"GBGJ23","showCreatorProfile":true,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE","interests":["CAFE","PARK"]},"members":[{"userId":1,"nickname":"뽈뽈이","isCreator":true,"isMe":true,"verified":true},{"userId":4,"nickname":"종로탐험가","isCreator":false,"isMe":false,"verified":true}],"isCreator":true,"isMember":true,"verified":true,"myRewardPoint":100,"createdAt":"2026-12-01T09:00:00"}"""

    // ---------------- 목록 ----------------

    @Test
    fun publicListIsReadWithItsNullFields() {
        val page = Network.json.decodeFromString<ApiResponse<UserQuestListResponse>>(listBody).data!!
        assertEquals(listOf(12L, 11L), page.items.map { it.userQuestId })
        assertTrue(page.hasNext)
        assertEquals(11L, page.nextCursor)

        val near = page.items[0]
        assertEquals("광화문 카페 같이 인증", near.title)
        assertEquals("CAFE", near.category)
        assertEquals(120L, near.distance)
        assertEquals(CreatorBrief("종로탐험가", null, "MALE"), near.creator)
        assertEquals(UserQuestStatus.RECRUITING, near.status)
        assertEquals("2026-12-05", near.questDate)
        assertEquals("2026-12-04", near.recruitUntil)
        assertTrue(near.recruiting)
        assertEquals(0, near.verifiedCount)
        assertFalse(near.isMember)
        assertEquals(37.5725, near.lat, 0.0)

        val noPlace = page.items[1]
        assertNull(noPlace.category) // 편의점처럼 뽈뽈 카테고리가 없는 장소
        assertNull(noPlace.distance) // 위치를 안 보내면 null
        assertEquals(CreatorBrief("탈퇴한 사용자", null, null), noPlace.creator)
        assertEquals(UserQuestStatus.RECRUITING, noPlace.status)
        assertEquals(noPlace.questDate, noPlace.recruitUntil) // 수행일 당일까지 모집
        assertTrue(noPlace.isMember)
    }

    @Test
    fun anEmptyPageThatHasMoreIsStillReadSoTheListCanKeepGoing() {
        // 반경 필터로 거르고 나면 한 쪽이 비어도 hasNext가 true일 수 있음
        val empty = Network.json.decodeFromString<ApiResponse<UserQuestListResponse>>(ok("""{"items":[],"nextCursor":9,"hasNext":true}""")).data!!
        assertTrue(empty.items.isEmpty())
        assertTrue(empty.hasNext)
        assertEquals(9L, empty.nextCursor)
        // 끝 쪽은 nextCursor가 null
        val last = Network.json.decodeFromString<ApiResponse<UserQuestListResponse>>(ok("""{"items":[$summaryNear],"nextCursor":null,"hasNext":false}""")).data!!
        assertFalse(last.hasNext)
        assertNull(last.nextCursor)
    }

    @Test
    fun myListIsReadWithSucceededQuestsAndNoDistance() {
        // 내 목록: 성공한 퀘스트(받은 점수 100)도 나오고 distance는 늘 null
        val mine = """{"userQuestId":3,"title":"경복궁 같이 산책","placeName":"경복궁","address":"서울 종로구 세종로 1-1","category":"HERITAGE","lat":37.5796,"lng":126.977,"questDate":"2026-12-02","recruitUntil":"2026-12-01","status":"SUCCEEDED","recruiting":false,"memberCount":2,"verifiedCount":2,"capacity":4,"distance":null,"creator":{"nickname":"뽈뽈이","ageGroup":"TWENTIES","gender":"FEMALE"},"isMember":true,"verified":true,"rewardPoint":100}"""
        val page = Network.json.decodeFromString<ApiResponse<UserQuestListResponse>>(ok("""{"items":[$mine],"nextCursor":null,"hasNext":false}""")).data!!
        val item = page.items.single()
        assertEquals(100, item.rewardPoint)
        assertEquals(UserQuestStatus.SUCCEEDED, item.status)
        assertEquals(2, item.verifiedCount)
        assertFalse(item.recruiting)
        assertTrue(item.verified)
        assertNull(item.distance)
    }

    // ---------------- 상세 ----------------

    @Test
    fun detailForAMemberShowsTheMemberListWithOnlyMyUserId() {
        val d = Network.json.decodeFromString<ApiResponse<UserQuestDetail>>(ok(memberDetailData)).data!!
        assertEquals("ABC234", d.shareCode)
        assertEquals(UserQuestStatus.TODAY, d.status)
        assertEquals("2026-12-02", d.questDate)
        assertEquals("2026-12-01", d.recruitUntil)
        assertFalse(d.recruiting) // 모집은 끝났고 오늘이 수행일
        assertEquals(1, d.verifiedCount)
        assertNull(d.placeId) // 카카오 검색으로 만든 새 장소
        assertNull(d.succeededAt)
        assertEquals(100, d.radius)
        assertEquals(CreatorDetail("종로탐험가", null, "MALE", listOf("LIBRARY")), d.creator)
        assertTrue(d.isMember)
        assertFalse(d.isCreator)
        assertEquals(
            listOf(
                UserQuestMemberItem(userId = null, nickname = "종로탐험가", isCreator = true, isMe = false, verified = true),
                UserQuestMemberItem(userId = 2, nickname = "뽈뽈이", isCreator = false, isMe = true, verified = false),
            ),
            d.members,
        )
    }

    @Test
    fun detailForSomeoneWhoDidNotJoinHasNoMembersAndOnlyTheCount() {
        val d = Network.json.decodeFromString<ApiResponse<UserQuestDetail>>(ok(outsiderDetailData)).data!!
        assertTrue(d.members.isEmpty())
        assertEquals(2, d.memberCount)
        assertFalse(d.isMember)
        assertNull(d.category) // 카테고리가 없는 장소
        assertEquals("", d.description) // 설명이 없으면 빈 문자열
        assertFalse(d.showCreatorProfile)
        assertNull(d.creator.ageGroup) // 만든 사람이 정보 공개를 끈 퀘스트
        assertNull(d.creator.gender)
        assertTrue(d.creator.interests.isEmpty())
    }

    @Test
    fun detailOfASucceededQuestHasTheSuccessTimeAndMyPoint() {
        val d = Network.json.decodeFromString<ApiResponse<UserQuestDetail>>(ok(succeededDetailData)).data!!
        assertEquals(UserQuestStatus.SUCCEEDED, d.status)
        assertEquals("2026-12-02T12:30:00.123456", d.succeededAt) // 시각은 서버가 준 글자 그대로
        assertEquals(100, d.myRewardPoint)
        assertEquals(1L, d.placeId) // 뽈뽈에 있는 장소
        assertEquals(listOf(1L, 4L), d.members.map { it.userId }) // 만든 사람에게는 모든 줄에 userId
        assertEquals(listOf("CAFE", "PARK"), d.creator.interests)
    }

    @Test
    fun createAndEditReturnTheSameDetailShape() {
        // 만들기(201)는 상세와 같은 모양: 만든 사람 혼자인 상태
        val created = """{"userQuestId":8,"title":"카페 같이 가요","description":"","placeName":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"radius":100,"category":"CAFE","placeId":null,"questDate":"2026-12-05","recruitUntil":"2026-12-04","capacity":3,"memberCount":1,"verifiedCount":0,"status":"RECRUITING","recruiting":true,"succeededAt":null,"shareCode":"KHMC67","showCreatorProfile":false,"creator":{"nickname":"뽈뽈이","ageGroup":null,"gender":null,"interests":[]},"members":[{"userId":1,"nickname":"뽈뽈이","isCreator":true,"isMe":true,"verified":false}],"isCreator":true,"isMember":true,"verified":false,"myRewardPoint":0,"createdAt":"2026-12-02T09:00:00"}"""
        val d = Network.json.decodeFromString<ApiResponse<UserQuestDetail>>(ok(created, "COMMON201", "퀘스트를 만들었습니다.")).data!!
        assertEquals(1, d.memberCount)
        assertTrue(d.isCreator)
        assertEquals(1L, d.members.single().userId)
    }

    // ---------------- 참여, 인증, 장소 검색 ----------------

    @Test
    fun joinResultIsRead() {
        val r = Network.json.decodeFromString<ApiResponse<UserQuestJoinResponse>>(
            ok("""{"userQuestId":7,"memberCount":3,"capacity":4}""", "COMMON201", "퀘스트에 참여했습니다."),
        ).data!!
        assertEquals(UserQuestJoinResponse(userQuestId = 7, memberCount = 3, capacity = 4), r)
    }

    @Test
    fun verifyResultIsReadForTheFirstPersonAndForTheSuccess() {
        // 첫 사람: 아직 성공 아님, 점수 없음, 한 명 남음
        val first = Network.json.decodeFromString<ApiResponse<UserQuestVerifyResponse>>(
            ok("""{"verifiedAt":"2026-12-02T12:00:00","succeeded":false,"earnedPoint":0,"totalPoint":1300,"remainingCount":1}""", "COMMON201", "퀘스트를 인증했습니다."),
        ).data!!
        assertEquals(UserQuestVerifyResponse("2026-12-02T12:00:00", succeeded = false, earnedPoint = 0, totalPoint = 1300, remainingCount = 1), first)
        // 마지막 사람: 성공, +100점
        val last = Network.json.decodeFromString<ApiResponse<UserQuestVerifyResponse>>(
            ok("""{"verifiedAt":"2026-12-02T12:30:00.123456","succeeded":true,"earnedPoint":100,"totalPoint":1400,"remainingCount":0}""", "COMMON201", "퀘스트를 인증했습니다."),
        ).data!!
        assertTrue(last.succeeded)
        assertEquals(100, last.earnedPoint)
        assertEquals(1400L, last.totalPoint)
        assertEquals(0, last.remainingCount)
    }

    @Test
    fun placeCandidatesAreReadWithTheirNullFields() {
        val body = ok(
            """{"candidates":[""" +
                """{"kakaoPlaceId":"FAKE-1001","name":"뽈뽈 테스트 카페 광화문점","address":"서울 종로구 세종로 100","lat":37.5725,"lng":126.9765,"category":"CAFE","kakaoCategory":"음식점 > 카페 > 커피전문점","placeId":null,"distance":null},""" +
                """{"kakaoPlaceId":"SAMPLE-001","name":"경복궁","address":"서울 종로구 세종로 1-1","lat":37.5796,"lng":126.977,"category":"HERITAGE","kakaoCategory":"여행 > 관광,명소 > 고궁","placeId":1,"distance":0},""" +
                """{"kakaoPlaceId":"FAKE-1002","name":"뽈뽈 편의점 종각점","address":"서울 종로구 종로1가 10","lat":37.5702,"lng":126.983,"category":null,"kakaoCategory":"가정,생활 > 편의점","placeId":null,"distance":820}""" +
                """]}""",
        )
        val list = Network.json.decodeFromString<ApiResponse<PlaceCandidateResponse>>(body).data!!.candidates
        assertEquals(listOf("FAKE-1001", "SAMPLE-001", "FAKE-1002"), list.map { it.kakaoPlaceId })
        assertNull(list[0].placeId) // 뽈뽈에 없는 장소: 퀘스트를 만들면 새 장소가 됨
        assertNull(list[0].distance) // 위치를 안 보내면 null
        assertEquals(1L, list[1].placeId) // 뽈뽈에 있는 장소
        assertEquals(0L, list[1].distance) // 0m도 값임 (null과 다름)
        assertNull(list[2].category) // 뽈뽈 카테고리가 없는 장소
        assertEquals(820L, list[2].distance)
        assertEquals("음식점 > 카페 > 커피전문점", list[0].kakaoCategory)
    }

    @Test
    fun noDataResponsesAreReadWhetherDataIsNullOrMissing() {
        // 삭제, 참여 취소, 내보내기, 신고는 성공해도 data가 null
        val withNull = ok("null", message = "퀘스트를 삭제했습니다.")
        val withoutData = """{"success":true,"code":"COMMON200","message":"참여를 취소했습니다."}"""
        for (body in listOf(withNull, withoutData)) {
            val result = runBlocking { userQuestCallNoData { Network.json.decodeFromString<ApiResponse<Unit>>(body) } }
            assertTrue(body, result.isSuccess)
        }
    }

    // ---------------- 호출 감싸기: 앱이 죽지 않고 오류 문구로 ----------------

    private fun decodeFailureOf(body: String): ApiException =
        runBlocking { userQuestCall { Network.json.decodeFromString<ApiResponse<UserQuestJoinResponse>>(body) } }
            .exceptionOrNull() as ApiException

    @Test
    fun aResponseTheAppCannotReadBecomesADecodeErrorInsteadOfCrashing() {
        // 서버가 꼭 있어야 할 필드(memberCount, capacity)를 안 준 응답
        val e = decodeFailureOf(ok("""{"userQuestId":7}"""))
        assertEquals("DECODE", e.code)
        assertEquals("잠시 후 다시 시도해 주세요.", e.message)
        // JSON이 아닌 본문, null이면 안 되는 필드가 null인 응답도 같음
        assertEquals("DECODE", decodeFailureOf("<html>502 Bad Gateway</html>").code)
        assertEquals("DECODE", decodeFailureOf(ok("""{"userQuestId":7,"memberCount":null,"capacity":4}""")).code)
    }

    @Test
    fun aSuccessWithoutDataIsADecodeErrorSoTheScreenNeverMeetsNull() {
        val e = decodeFailureOf(ok("null"))
        assertEquals("DECODE", e.code)
        assertEquals("잠시 후 다시 시도해 주세요.", e.message)
    }

    @Test
    fun aGoodResponsePassesThroughAndNetworkAndServerFailuresKeepTheirCodes() {
        val good = ok("""{"userQuestId":7,"memberCount":3,"capacity":4}""")
        val result = runBlocking { userQuestCall { Network.json.decodeFromString<ApiResponse<UserQuestJoinResponse>>(good) } }
        assertEquals(UserQuestJoinResponse(7, 3, 4), result.getOrNull())

        val offline = runBlocking { userQuestCall<UserQuestJoinResponse> { throw IOException("timeout") } }.exceptionOrNull() as ApiException
        assertEquals("NETWORK", offline.code)
        assertEquals("인터넷 연결을 확인해 주세요.", offline.message)
        val offlineNoData = runBlocking { userQuestCallNoData { throw IOException("timeout") } }.exceptionOrNull() as ApiException
        assertEquals("NETWORK", offlineNoData.code)
    }

    @Test
    fun noDataCallsAlsoTurnUnreadableResponsesIntoDecodeErrors() {
        val e = runBlocking { userQuestCallNoData { Network.json.decodeFromString<ApiResponse<Unit>>("not json") } }.exceptionOrNull() as ApiException
        assertEquals("DECODE", e.code)
    }

    // ---------------- 입력값 오류(COMMON400)의 칸별 이유 ----------------

    private fun failure(code: String, message: String, data: String?) =
        ApiException(code, message, data?.let { Network.json.parseToJsonElement(it) })

    @Test
    fun fieldErrorsAreReadAsFieldToReason() {
        val e = failure(
            "COMMON400", "입력값을 다시 확인해 주세요.",
            """{"errors":[{"field":"title","reason":"제목은 2자 이상 30자 이하여야 합니다."},{"field":"capacity","reason":"정원은 2명 이상 10명 이하여야 합니다(만든 사람 포함)."}]}""",
        )
        assertEquals(
            mapOf("title" to "제목은 2자 이상 30자 이하여야 합니다.", "capacity" to "정원은 2명 이상 10명 이하여야 합니다(만든 사람 포함)."),
            fieldErrorsOf(e),
        )
        // 같은 칸이 여러 번이면 첫 이유
        val twice = failure("COMMON400", "m", """{"errors":[{"field":"title","reason":"첫째"},{"field":"title","reason":"둘째"}]}""")
        assertEquals(mapOf("title" to "첫째"), fieldErrorsOf(twice))
    }

    @Test
    fun fieldErrorsAreEmptyWhenThereIsNothingToRead() {
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(null))
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(Exception("그냥 예외")))
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(ApiException("USERQUEST429", "m"))) // data가 없음
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(failure("COMMON400", "m", """{"errors":[]}""")))
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(failure("COMMON400", "m", """["이상한","모양"]"""))) // 객체가 아님
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(failure("COMMON400", "m", """{"errors":[{"field":"title"}]}"""))) // reason이 없음
    }

    // ---------------- 요청 모양: 서버 컨트롤러와 같은 방식·경로·쿼리·본문 ----------------

    @Test
    fun theThirteenEndpointsMatchTheServerController() {
        val declared = UserQuestApi::class.java.declaredMethods
            .filter { !it.isSynthetic }
            .associate { m ->
                val line = m.getAnnotation(GET::class.java)?.let { "GET ${it.value}" }
                    ?: m.getAnnotation(POST::class.java)?.let { "POST ${it.value}" }
                    ?: m.getAnnotation(PATCH::class.java)?.let { "PATCH ${it.value}" }
                    ?: m.getAnnotation(DELETE::class.java)?.let { "DELETE ${it.value}" }
                m.name to line
            }
        assertEquals(
            mapOf(
                "placeCandidates" to "GET user-quests/place-candidates",
                "create" to "POST user-quests",
                "list" to "GET user-quests",
                "detail" to "GET user-quests/{userQuestId}",
                "detailByCode" to "GET user-quests/codes/{shareCode}",
                "update" to "PATCH user-quests/{userQuestId}",
                "delete" to "DELETE user-quests/{userQuestId}",
                "mine" to "GET users/me/user-quests",
                "join" to "POST user-quests/{userQuestId}/members",
                "cancel" to "DELETE user-quests/{userQuestId}/members/me",
                "kick" to "DELETE user-quests/{userQuestId}/members/{userId}",
                "verify" to "POST user-quests/{userQuestId}/verifications",
                "report" to "POST user-quests/{userQuestId}/reports",
            ),
            declared,
        )
    }

    // 서버 주소(local.properties의 SERVER_URL)에 경로가 붙어 있어도 맞도록 그 부분은 뺌
    private val basePath = BuildConfig.SERVER_URL.toHttpUrl().encodedPath.trimEnd('/')

    private fun Request.apiPath() = url.encodedPath.removePrefix(basePath)

    private fun Request.queries(): Map<String, String?> = url.queryParameterNames.associateWith { url.queryParameter(it) }

    @Test
    fun listSendsOnlyTheQueryParametersThatAreGiven() {
        val calls = FakeCalls(200, ok("""{"items":[],"nextCursor":null,"hasNext":false}"""))
        val api = createUserQuestApi(calls)
        runBlocking { api.list(lat = 37.5796, lng = 126.977, radius = 3000, cursor = 20, size = 10) }
        val withLocation = calls.requests.last()
        assertEquals("GET", withLocation.method)
        assertEquals("/user-quests", withLocation.apiPath())
        assertEquals(mapOf("lat" to "37.5796", "lng" to "126.977", "radius" to "3000", "cursor" to "20", "size" to "10"), withLocation.queries())
        // 위치를 모르면 lat, lng, radius를 모두 뺌 (좌표가 하나뿐이면 서버가 COMMON400)
        runBlocking { api.list(cursor = 20) }
        assertEquals(mapOf("cursor" to "20"), calls.requests.last().queries())
        runBlocking { api.list() }
        assertEquals(emptyMap<String, String?>(), calls.requests.last().queries())
    }

    @Test
    fun mineSendsTheRoleAndActiveOnlyWhenGiven() {
        val calls = FakeCalls(200, ok("""{"items":[],"nextCursor":null,"hasNext":false}"""))
        val api = createUserQuestApi(calls)
        runBlocking { api.mine(role = UserQuestRole.CREATED, cursor = 5, size = 20) }
        assertEquals("/users/me/user-quests", calls.requests.last().apiPath())
        assertEquals(mapOf("role" to "CREATED", "cursor" to "5", "size" to "20"), calls.requests.last().queries())
        // 홈의 진행 중인 퀘스트: 아직 할 일이 남은 것만 (active=true)
        runBlocking { api.mine(active = true, size = 50) }
        assertEquals(mapOf("active" to "true", "size" to "50"), calls.requests.last().queries())
        runBlocking { api.mine() }
        assertEquals(emptyMap<String, String?>(), calls.requests.last().queries())
    }

    @Test
    fun placeSearchSendsTheQueryAndTheLocationOnlyWhenGiven() {
        val calls = FakeCalls(200, ok("""{"candidates":[]}"""))
        val api = createUserQuestApi(calls)
        runBlocking { api.placeCandidates("스타벅스 중앙대점", 37.5796, 126.977) }
        assertEquals("/user-quests/place-candidates", calls.requests.last().apiPath())
        assertEquals(mapOf("query" to "스타벅스 중앙대점", "lat" to "37.5796", "lng" to "126.977"), calls.requests.last().queries())
        runBlocking { api.placeCandidates("카페") }
        assertEquals(mapOf("query" to "카페"), calls.requests.last().queries())
    }

    @Test
    fun pathsCarryTheIdsAndTheCode() {
        val calls = FakeCalls(200, ok(outsiderDetailData))
        val api = createUserQuestApi(calls)
        runBlocking { api.detail(7) }
        assertEquals("GET /user-quests/7", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
        runBlocking { api.detailByCode("ABC234") }
        assertEquals("GET /user-quests/codes/ABC234", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
    }

    @Test
    fun createSendsKakaoPlaceFieldsOrOnlyThePlaceId() {
        val calls = FakeCalls(201, ok(memberDetailData, "COMMON201", "퀘스트를 만들었습니다."))
        val api = createUserQuestApi(calls)
        runBlocking {
            api.create(
                UserQuestCreateRequest(
                    kakaoPlaceId = "FAKE-1001", placeName = "뽈뽈 테스트 카페 광화문점", lat = 37.5725, lng = 126.9765, title = "카페 같이 가요",
                    description = "설명", questDate = "2026-12-05", recruitUntil = "2026-12-04", capacity = 3, showCreatorProfile = false,
                ),
            )
        }
        assertEquals("POST /user-quests", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
        assertEquals(
            """{"kakaoPlaceId":"FAKE-1001","placeName":"뽈뽈 테스트 카페 광화문점","lat":37.5725,"lng":126.9765,"title":"카페 같이 가요",""" +
                """"description":"설명","questDate":"2026-12-05","recruitUntil":"2026-12-04","capacity":3,"showCreatorProfile":false}""",
            calls.bodies.last(),
        )
        // 뽈뽈에 있는 장소는 placeId만. 안 쓴 선택 필드는 JSON에서 빠짐
        runBlocking { api.create(UserQuestCreateRequest(placeId = 5, title = "경복궁 산책", questDate = "2026-12-02", recruitUntil = "2026-12-02", capacity = 2)) }
        assertEquals("""{"placeId":5,"title":"경복궁 산책","questDate":"2026-12-02","recruitUntil":"2026-12-02","capacity":2}""", calls.bodies.last())
    }

    @Test
    fun updateSendsOnlyTheChangedFieldsAndAnEmptyDescriptionClearsIt() {
        val calls = FakeCalls(200, ok(memberDetailData, message = "퀘스트를 수정했습니다."))
        val api = createUserQuestApi(calls)
        runBlocking { api.update(7, UserQuestUpdateRequest(title = "새 제목", capacity = 5)) }
        assertEquals("PATCH /user-quests/7", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
        assertEquals("""{"title":"새 제목","capacity":5}""", calls.bodies.last())
        // 설명을 지우려면 빈 문자열을 보냄 (null과 달라서 JSON에 들어감)
        runBlocking { api.update(7, UserQuestUpdateRequest(description = "")) }
        assertEquals("""{"description":""}""", calls.bodies.last())
        // 모집 마감일만 바꿈 (수행일은 바꿀 수 없어서 요청에 칸이 없음)
        runBlocking { api.update(7, UserQuestUpdateRequest(recruitUntil = "2026-12-05")) }
        assertEquals("""{"recruitUntil":"2026-12-05"}""", calls.bodies.last())
    }

    @Test
    fun joinCancelKickAndDeleteSendNoBody() {
        val joinCalls = FakeCalls(201, ok("""{"userQuestId":7,"memberCount":3,"capacity":4}""", "COMMON201", "퀘스트에 참여했습니다."))
        val joined = runBlocking { createUserQuestApi(joinCalls).join(7) }.data!!
        assertEquals(UserQuestJoinResponse(7, 3, 4), joined)
        assertEquals("POST /user-quests/7/members", joinCalls.requests.single().let { "${it.method} ${it.apiPath()}" })
        assertEquals("", joinCalls.bodies.single())

        val calls = FakeCalls(200, ok("null", message = "처리했습니다."))
        val api = createUserQuestApi(calls)
        assertTrue(runBlocking { userQuestCallNoData { api.cancel(7) } }.isSuccess)
        assertEquals("DELETE /user-quests/7/members/me", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
        assertTrue(runBlocking { userQuestCallNoData { api.kick(7, 42) } }.isSuccess)
        assertEquals("DELETE /user-quests/7/members/42", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
        assertTrue(runBlocking { userQuestCallNoData { api.delete(7) } }.isSuccess)
        assertEquals("DELETE /user-quests/7", calls.requests.last().let { "${it.method} ${it.apiPath()}" })
        assertTrue(calls.bodies.all { it.isEmpty() })
    }

    @Test
    fun verifyUsesTheSameBodyAsTheArrivalCheckIn() {
        val calls = FakeCalls(
            201,
            ok("""{"verifiedAt":"2026-12-02T12:00:00","succeeded":false,"earnedPoint":0,"totalPoint":1300,"remainingCount":1}""", "COMMON201", "퀘스트를 인증했습니다."),
        )
        val r = runBlocking {
            createUserQuestApi(calls).verify(7, CompletionRequest(lat = 37.5725, lng = 126.9765, accuracy = 10.0, isMockLocation = false))
        }.data!!
        assertEquals(1, r.remainingCount)
        assertEquals("POST /user-quests/7/verifications", calls.requests.single().let { "${it.method} ${it.apiPath()}" })
        assertEquals("""{"lat":37.5725,"lng":126.9765,"accuracy":10.0,"isMockLocation":false}""", calls.bodies.single())
    }

    @Test
    fun reportSendsTheReasonAndReadsTheEmptyData() {
        val calls = FakeCalls(201, ok("null", "COMMON201", "신고했습니다."))
        val result = runBlocking { userQuestCallNoData { createUserQuestApi(calls).report(7, UserQuestReportRequest("DANGEROUS_PLACE")) } }
        assertTrue(result.isSuccess)
        assertEquals("POST /user-quests/7/reports", calls.requests.single().let { "${it.method} ${it.apiPath()}" })
        assertEquals("""{"reason":"DANGEROUS_PLACE"}""", calls.bodies.single())
    }

    // ---------------- 서버 응답을 Retrofit으로 받았을 때의 실패 ----------------

    @Test
    fun serverRejectionsKeepTheirCodeAndMessageAndTheFieldErrors() {
        val notFound = FakeCalls(404, """{"success":false,"code":"USERQUEST404","message":"존재하지 않거나 삭제된 퀘스트입니다.","data":null}""")
        val e = runBlocking { userQuestCall { createUserQuestApi(notFound).detail(9) } }.exceptionOrNull() as ApiException
        assertEquals(UserQuestCodes.NOT_FOUND, e.code)
        assertEquals("존재하지 않거나 삭제된 퀘스트입니다.", e.message)

        val invalid = FakeCalls(
            400,
            """{"success":false,"code":"COMMON400","message":"입력값을 다시 확인해 주세요.","data":{"errors":[{"field":"recruitUntil","reason":"모집 마감일은 수행일과 같거나 앞이어야 합니다."}]}}""",
        )
        val request = UserQuestCreateRequest(placeId = 5, title = "경복궁 산책", questDate = "2026-12-05", recruitUntil = "2026-12-06", capacity = 2)
        val bad = runBlocking { userQuestCall { createUserQuestApi(invalid).create(request) } }.exceptionOrNull()
        assertEquals("COMMON400", (bad as ApiException).code)
        assertEquals(mapOf("recruitUntil" to "모집 마감일은 수행일과 같거나 앞이어야 합니다."), fieldErrorsOf(bad))

        // 서버 오류(JSON이 아닌 본문 포함)는 팀 apiCall과 같이 다시 시도 문구
        val broken = FakeCalls(502, "<html>Bad Gateway</html>")
        val gateway = runBlocking { userQuestCall { createUserQuestApi(broken).detail(9) } }.exceptionOrNull() as ApiException
        assertEquals("HTTP502", gateway.code)
        assertEquals("잠시 후 다시 시도해 주세요.", gateway.message)
    }

    @Test
    fun aServerResponseMissingARequiredFieldBecomesADecodeError() {
        // 상세에 꼭 있어야 할 필드(shareCode 등)가 빠진 응답을 실제 변환기로 받음
        val calls = FakeCalls(200, ok("""{"userQuestId":7,"title":"x"}"""))
        val e = runBlocking { userQuestCall { createUserQuestApi(calls).detail(7) } }.exceptionOrNull() as ApiException
        assertEquals("DECODE", e.code)
    }
}

/**
 * 서버 대신 요청을 기록하고 정해 둔 응답을 돌려주는 가짜 호출 공장. MockWebServer 없이 Retrofit이 만든 요청의 모양을 확인함.
 * 다른 테스트(장소 임무의 사진 업로드: ui/mission/MissionUploadTest)도 같이 씀.
 *   responses = (HTTP 상태, 본문)을 요청 순서대로. 요청이 더 오면 마지막 응답을 되풀이함
 */
internal class FakeCalls(private val responses: List<Pair<Int, String>>) : Call.Factory {
    /** 모든 요청에 같은 응답을 돌려줌 */
    constructor(status: Int, body: String) : this(listOf(status to body))

    val requests = mutableListOf<Request>()

    /** 요청 본문(글자). 본문은 한 번만 읽을 수 있어서 받자마자 바꿔 둠. 본문이 없으면 빈 글자 */
    val bodies = mutableListOf<String>()

    override fun newCall(request: Request): Call {
        val (status, body) = responses[minOf(requests.size, responses.lastIndex)]
        requests += request
        bodies += request.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
        return FakeCall(request, status, body)
    }
}

private class FakeCall(private val request: Request, private val status: Int, private val body: String) : Call {
    private fun response(): Response = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(status)
        .message("test")
        .body(body.toResponseBody("application/json".toMediaType()))
        .build()

    override fun request(): Request = request
    override fun execute(): Response = response()
    override fun enqueue(responseCallback: Callback) = responseCallback.onResponse(this, response())
    override fun cancel() = Unit
    override fun isExecuted(): Boolean = false
    override fun isCanceled(): Boolean = false
    override fun timeout(): Timeout = Timeout.NONE
    override fun clone(): Call = FakeCall(request, status, body)
}
