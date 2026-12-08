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
import java.time.LocalDateTime

/**
 * 장소 한줄평 API: 서버가 주는 모양의 응답을 읽는지, 요청이 서버 규칙대로 나가는지, 실패를 앱이 안 죽게 바꾸는지.
 * 본문은 서버 DTO(domain/review/dto/ReviewDtos.kt)와 컨트롤러(PlaceReviewController.kt)를 보고 쓴 것 (null인 필드는 키를 넣고 null로 적음).
 * 서버가 필드 이름을 바꾸면 여기서 먼저 깨짐
 */
class ReviewApiTest {
    private fun ok(data: String, code: String = "COMMON200", message: String = "요청에 성공했습니다.") =
        """{"success":true,"code":"$code","message":"$message","data":$data}"""

    // ---------------- 서버가 주는 모양의 본문 ----------------

    // 남의 한줄평: 프로필 색·사진, 내용, 키워드, 사진이 모두 있고 createdAt에 소수 초(마이크로초)가 붙음
    private val othersReview =
        """{"reviewId":57,"nickname":"뽈뽈이","profileColor":"#DCEAFF","profileImageUrl":"/files/profiles/a1.jpg","content":"해 질 녘 근정전 앞이 제일 예뻐요","tags":[{"code":"TRADITIONAL","name":"고즈넉해요"},{"code":"PHOTO_SPOT","name":"사진 명소"}],"photoUrl":"/files/reviews/b2.jpg","visitedAt":"2026-12-06T17:20:00","createdAt":"2026-12-06T17:25:31.482193","updatedAt":"2026-12-06T17:25:31.482193","isMine":false,"hidden":false}"""

    // 내 한줄평, 키워드만 고름: 색·사진·내용·한줄평 사진이 null
    private val myTagOnlyReview =
        """{"reviewId":52,"nickname":"북촌산책러","profileColor":null,"profileImageUrl":null,"content":null,"tags":[{"code":"TRADITIONAL","name":"고즈넉해요"}],"photoUrl":null,"visitedAt":"2026-12-01T09:05:00","createdAt":"2026-12-01T09:10:00","updatedAt":"2026-12-02T08:00:00.5","isMine":true,"hidden":false}"""

    // 내 한줄평, 신고가 쌓여 숨겨짐: 키워드 없이 내용만
    private val myHiddenReview =
        """{"reviewId":40,"nickname":"북촌산책러","profileColor":null,"profileImageUrl":null,"content":"첫 방문! 생각보다 넓어요","tags":[],"photoUrl":null,"visitedAt":"2026-11-02T11:00:00","createdAt":"2026-11-02T11:03:09.000271","updatedAt":"2026-11-02T11:03:09.000271","isMine":true,"hidden":true}"""

    private val pageData =
        """{"canWrite":true,"writableVisits":[{"completionId":41,"visitedAt":"2026-12-07T14:10:00"},{"completionId":33,"visitedAt":"2026-11-30T10:30:00"}],"totalCount":12,""" +
            """"tagCounts":[{"code":"TRADITIONAL","name":"고즈넉해요","group":"MOOD","count":8},{"code":"PHOTO_SPOT","name":"사진 명소","group":"ACTIVITY","count":5},{"code":"FAMILY","name":"가족","group":"COMPANION","count":3}],""" +
            """"items":[$othersReview,$myTagOnlyReview,$myHiddenReview],"nextCursor":40,"hasNext":true}"""

    private val emptyPageData =
        """{"canWrite":false,"writableVisits":[],"totalCount":0,"tagCounts":[],"items":[],"nextCursor":null,"hasNext":false}"""

    private val myReviewData =
        """{"reviewId":60,"content":"아침에 가면 한적해요","tags":[{"code":"QUIET","name":"조용해요"},{"code":"MORNING","name":"아침 추천"}],"photoUrl":null,"hidden":false,"visitedAt":"2026-12-07T14:10:00","createdAt":"2026-12-07T14:12:03.123456","updatedAt":"2026-12-07T14:12:03.123456"}"""

    // ---- 쓴 사람 정보 공개를 아는 서버(18-3단계)의 본문: 한 줄마다 shareProfile·writer·matchedInterests, 쪽에 similarItems

    // 정보를 공개한 남의 한줄평: 성별은 비공개라 null, 관심사 셋 중 카페가 나와 겹침
    private val sharedReview =
        """{"reviewId":61,"nickname":"공원산책","profileColor":null,"profileImageUrl":null,"content":"라떼가 맛있어요","tags":[],"photoUrl":null,"visitedAt":"2026-12-09T10:00:00","createdAt":"2026-12-09T10:05:00","updatedAt":"2026-12-09T10:05:00","isMine":false,"hidden":false,"shareProfile":true,"writer":{"ageGroup":"THIRTIES","gender":null,"interests":["PARK","CAFE","SHOPPING"]},"matchedInterests":["CAFE"]}"""

    // 공개하지 않은 남의 한줄평: writer는 null, 겹친 관심사는 빈 배열
    private val privateReview =
        """{"reviewId":58,"nickname":"뽈뽈이","profileColor":null,"profileImageUrl":null,"content":"조용해요","tags":[],"photoUrl":null,"visitedAt":"2026-12-08T10:00:00","createdAt":"2026-12-08T10:05:00","updatedAt":"2026-12-08T10:05:00","isMine":false,"hidden":false,"shareProfile":false,"writer":null,"matchedInterests":[]}"""

    // 공개한 내 한줄평: 남에게 보이는 대로 writer가 오고, 내 것이라 겹친 관심사는 빈 배열
    private val mySharedReview =
        """{"reviewId":55,"nickname":"북촌산책러","profileColor":null,"profileImageUrl":null,"content":"또 올게요","tags":[],"photoUrl":null,"visitedAt":"2026-12-07T10:00:00","createdAt":"2026-12-07T10:05:00","updatedAt":"2026-12-07T10:05:00","isMine":true,"hidden":false,"shareProfile":true,"writer":{"ageGroup":"TWENTIES","gender":"MALE","interests":["CAFE","HISTORIC"]},"matchedInterests":[]}"""

    private val sharedPageData =
        """{"canWrite":false,"writableVisits":[],"totalCount":3,"tagCounts":[],"items":[$sharedReview,$privateReview,$mySharedReview],"nextCursor":null,"hasNext":false,"similarItems":[$sharedReview]}"""

    private val tagListData =
        """{"maxTags":3,"maxContentLength":100,"groups":[{"group":"MOOD","groupName":"분위기","tags":[{"code":"COZY","name":"아늑해요"},{"code":"QUIET","name":"조용해요"}]},{"group":"TIP","groupName":"방문 팁","tags":[{"code":"MORNING","name":"아침 추천"}]}]}"""

    // ---------------- 응답 읽기 ----------------

    @Test
    fun aReviewPageIsReadWithItsAggregatesAndWritableVisits() {
        val page = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(pageData)).data!!
        assertTrue(page.canWrite)
        assertEquals(listOf(WritableVisit(41, "2026-12-07T14:10:00"), WritableVisit(33, "2026-11-30T10:30:00")), page.writableVisits)
        assertEquals(12L, page.totalCount)
        assertEquals(
            listOf(
                ReviewTagCount("TRADITIONAL", "고즈넉해요", "MOOD", 8),
                ReviewTagCount("PHOTO_SPOT", "사진 명소", "ACTIVITY", 5),
                ReviewTagCount("FAMILY", "가족", "COMPANION", 3),
            ),
            page.tagCounts,
        )
        assertEquals(listOf(57L, 52L, 40L), page.items.map { it.reviewId })
        assertEquals(40L, page.nextCursor)
        assertTrue(page.hasNext)
    }

    @Test
    fun reviewItemsAreReadWithTheirNullFields() {
        val items = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(pageData)).data!!.items

        val others = items[0]
        assertEquals("뽈뽈이", others.nickname)
        assertEquals("#DCEAFF", others.profileColor)
        assertEquals("/files/profiles/a1.jpg", others.profileImageUrl)
        assertEquals("해 질 녘 근정전 앞이 제일 예뻐요", others.content)
        assertEquals(listOf(ReviewTagItem("TRADITIONAL", "고즈넉해요"), ReviewTagItem("PHOTO_SPOT", "사진 명소")), others.tags)
        assertEquals("/files/reviews/b2.jpg", others.photoUrl)
        assertEquals("2026-12-06T17:20:00", others.visitedAt)
        assertFalse(others.isMine)
        assertFalse(others.hidden)

        // 키워드만 고른 한줄평: 내용이 null. 프로필 색·사진을 안 고른 사람은 둘 다 null
        val tagOnly = items[1]
        assertNull(tagOnly.content)
        assertNull(tagOnly.profileColor)
        assertNull(tagOnly.profileImageUrl)
        assertNull(tagOnly.photoUrl)
        assertTrue(tagOnly.isMine)

        // 숨겨진 한줄평은 쓴 사람의 목록에만 hidden = true로 옴. 키워드가 없으면 빈 배열
        val hidden = items[2]
        assertTrue(hidden.isMine)
        assertTrue(hidden.hidden)
        assertEquals(emptyList<ReviewTagItem>(), hidden.tags)
    }

    @Test
    fun anEmptyPageIsReadWithNoCursor() {
        val page = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(emptyPageData)).data!!
        assertFalse(page.canWrite)
        assertTrue(page.writableVisits.isEmpty())
        assertEquals(0L, page.totalCount)
        assertTrue(page.tagCounts.isEmpty())
        assertTrue(page.items.isEmpty())
        assertNull(page.nextCursor)
        assertFalse(page.hasNext)
    }

    @Test
    fun fieldsTheAppDoesNotKnowAreIgnored() {
        // 서버가 칸을 더해도(좋아요 수, 방문 횟수 등) 앱이 읽다가 죽지 않음
        val item = othersReview.dropLast(1) + ""","likeCount":3,"badge":{"kind":"FIRST"}}"""
        val data = """{"canWrite":false,"writableVisits":[],"totalCount":1,"tagCounts":[],"items":[$item],"nextCursor":null,"hasNext":false,"sort":"LATEST"}"""
        val page = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(data)).data!!
        assertEquals(57L, page.items.single().reviewId)
        assertEquals("뽈뽈이", page.items.single().nickname)

        val tags = tagListData.dropLast(1) + ""","maxPhotos":1}"""
        assertEquals(3, Network.json.decodeFromString<ApiResponse<ReviewTagListResponse>>(ok(tags)).data!!.maxTags)
    }

    @Test
    fun theTagListKeepsTheServerOrderAndTheLimits() {
        val list = Network.json.decodeFromString<ApiResponse<ReviewTagListResponse>>(ok(tagListData)).data!!
        assertEquals(3, list.maxTags)
        assertEquals(100, list.maxContentLength)
        assertEquals(listOf("MOOD" to "분위기", "TIP" to "방문 팁"), list.groups.map { it.group to it.groupName })
        assertEquals(listOf(ReviewTagItem("COZY", "아늑해요"), ReviewTagItem("QUIET", "조용해요")), list.groups[0].tags)
    }

    @Test
    fun myReviewIsReadFromTheWriteResponse() {
        val mine = Network.json.decodeFromString<ApiResponse<MyPlaceReview>>(ok(myReviewData, "COMMON201", "한줄평을 남겼습니다.")).data!!
        assertEquals(60L, mine.reviewId)
        assertEquals("아침에 가면 한적해요", mine.content)
        assertEquals(listOf("QUIET", "MORNING"), mine.tags.map { it.code })
        assertNull(mine.photoUrl)
        assertFalse(mine.hidden)
        assertEquals("2026-12-07T14:10:00", mine.visitedAt)
        assertEquals("2026-12-07T14:12:03.123456", mine.createdAt)
    }

    // ---------------- 쓴 사람 정보 공개 (18-3단계 칸) ----------------

    @Test
    fun theWriterFieldsAndSimilarItemsAreReadFromANewServer() {
        val page = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(sharedPageData)).data!!

        val shared = page.items[0]
        assertTrue(shared.shareProfile)
        // 값은 서버 코드 그대로 (문구는 화면이 만듦). 비공개로 고른 성별은 null
        assertEquals(ReviewWriter(ageGroup = "THIRTIES", gender = null, interests = listOf("PARK", "CAFE", "SHOPPING")), shared.writer)
        assertEquals(listOf("CAFE"), shared.matchedInterests)

        val unshared = page.items[1]
        assertFalse(unshared.shareProfile)
        assertNull(unshared.writer)
        assertEquals(emptyList<String>(), unshared.matchedInterests)

        // 내 한줄평도 공개했으면 남에게 보이는 대로 writer가 옴
        val mine = page.items[2]
        assertTrue(mine.isMine)
        assertTrue(mine.shareProfile)
        assertEquals(ReviewWriter("TWENTIES", "MALE", listOf("CAFE", "HISTORIC")), mine.writer)
        assertEquals(emptyList<String>(), mine.matchedInterests)

        // "나와 취향이 비슷한 사람": 아래 목록에도 있는 한줄평이 같은 모양으로 한 번 더 옴
        assertEquals(listOf(shared), page.similarItems)
    }

    @Test
    fun aPageFromAnOlderServerIsReadWithTheNewFieldsAtTheirDefaults() {
        // 새 칸이 하나도 없는 지금 실서버의 본문: 읽다가 실패하지 않고 "공개 안 함"으로 읽음
        val page = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(pageData)).data!!
        assertNull(page.similarItems) // null = 이 기능을 모르는 서버 (쓰기 시트의 체크 줄을 숨김)
        assertEquals(3, page.items.size)
        page.items.forEach { item ->
            assertFalse(item.shareProfile)
            assertNull(item.writer)
            assertEquals(emptyList<String>(), item.matchedInterests)
        }
        assertNull(Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(emptyPageData)).data!!.similarItems)
    }

    @Test
    fun anEmptySimilarListIsNotTheSameAsAMissingOne() {
        // 새 서버는 비슷한 사람이 없어도(다음 쪽도) 빈 배열을 줌 → null이 아님 (기능은 있음)
        val data = emptyPageData.dropLast(1) + ""","similarItems":[]}"""
        val page = Network.json.decodeFromString<ApiResponse<PlaceReviewPage>>(ok(data)).data!!
        assertEquals(emptyList<PlaceReviewItem>(), page.similarItems)
    }

    @Test
    fun aWriterWithOnlySomeFieldsIsRead() {
        // 관심사만 공개된 사람, 연령대만 공개된 사람 (칸이 빠져 있어도 읽힘)
        assertEquals(
            ReviewWriter(interests = listOf("CAFE")),
            Network.json.decodeFromString<ReviewWriter>("""{"ageGroup":null,"gender":null,"interests":["CAFE"]}"""),
        )
        assertEquals(ReviewWriter(ageGroup = "TEENS"), Network.json.decodeFromString<ReviewWriter>("""{"ageGroup":"TEENS"}"""))
    }

    @Test
    fun myReviewCarriesTheShareChoiceWhenTheServerSendsIt() {
        val shared = myReviewData.dropLast(1) + ""","shareProfile":true}"""
        assertTrue(Network.json.decodeFromString<ApiResponse<MyPlaceReview>>(ok(shared, "COMMON201")).data!!.shareProfile)
        // 옛 서버의 응답에는 칸이 없음 → 공개 안 함
        assertFalse(Network.json.decodeFromString<ApiResponse<MyPlaceReview>>(ok(myReviewData, "COMMON201")).data!!.shareProfile)
    }

    @Test
    fun shareProfileIsSentOnlyWhenChecked() {
        val calls = ReviewFakeCalls(201, ok(myReviewData, "COMMON201", "한줄평을 남겼습니다."))
        val api = createReviewApi(calls)
        // 체크함: 본문에 shareProfile이 들어감
        runBlocking { api.write(41, PlaceReviewRequest(content = "좋아요", tags = listOf("QUIET"), shareProfile = true)) }
        assertEquals("""{"content":"좋아요","tags":["QUIET"],"shareProfile":true}""", calls.bodies.last())
        // 체크하지 않음: 칸이 빠져서 이 칸이 생기기 전과 본문이 똑같음 (서버는 빠진 칸을 false로 봄)
        runBlocking { api.write(41, PlaceReviewRequest(content = "좋아요", tags = listOf("QUIET"), shareProfile = false)) }
        assertEquals("""{"content":"좋아요","tags":["QUIET"]}""", calls.bodies.last())
        assertEquals(calls.bodies.last(), Network.json.encodeToString(PlaceReviewRequest.serializer(), PlaceReviewRequest("좋아요", listOf("QUIET"))))
        // 고치기도 같은 본문 모양
        runBlocking { api.edit(60, PlaceReviewRequest(tags = listOf("QUIET"), shareProfile = true)) }
        assertEquals("PATCH /reviews/60", calls.requests.last().line())
        assertEquals("""{"tags":["QUIET"],"shareProfile":true}""", calls.bodies.last())
    }

    // ---------------- 시각 읽기 ----------------

    @Test
    fun serverTimesAreParsedWithOrWithoutFractionalSeconds() {
        // visitedAt은 초 단위
        assertEquals(LocalDateTime.of(2026, 12, 7, 14, 10, 0), parseReviewTime("2026-12-07T14:10:00"))
        // createdAt·updatedAt은 자르지 않아서 소수 초가 붙을 수 있음 (자릿수는 그때그때 다름)
        assertEquals(LocalDateTime.of(2026, 12, 6, 17, 25, 31, 482_193_000), parseReviewTime("2026-12-06T17:25:31.482193"))
        assertEquals(LocalDateTime.of(2026, 12, 2, 8, 0, 0, 500_000_000), parseReviewTime("2026-12-02T08:00:00.5"))
        assertEquals(LocalDateTime.of(2026, 12, 2, 8, 0, 0, 123_456_789), parseReviewTime("2026-12-02T08:00:00.123456789"))
        // 초가 0이라 빠진 모양도 읽음
        assertEquals(LocalDateTime.of(2026, 12, 7, 14, 10, 0), parseReviewTime("2026-12-07T14:10"))
    }

    @Test
    fun aTimeInAnotherShapeIsNullInsteadOfACrash() {
        assertNull(parseReviewTime(""))
        assertNull(parseReviewTime("2026-12-07"))
        assertNull(parseReviewTime("2026-12-07 14:10:00"))
        assertNull(parseReviewTime("2026-12-07T14:10:00+09:00")) // 서버는 시간대를 붙이지 않음
    }

    // ---------------- 요청 모양: 서버 컨트롤러와 같은 방식·경로·쿼리·본문 ----------------

    @Test
    fun theEightEndpointsMatchTheServerController() {
        val declared = ReviewApi::class.java.declaredMethods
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
                "tags" to "GET review-tags",
                "list" to "GET places/{placeId}/reviews",
                "write" to "POST completions/{completionId}/review",
                "edit" to "PATCH reviews/{reviewId}",
                "delete" to "DELETE reviews/{reviewId}",
                "uploadPhoto" to "POST reviews/{reviewId}/photo",
                "deletePhoto" to "DELETE reviews/{reviewId}/photo",
                "report" to "POST reviews/{reviewId}/reports",
            ),
            declared,
        )
    }

    // 서버 주소(local.properties의 SERVER_URL)에 경로가 붙어 있어도 맞도록 그 부분은 뺌
    private val basePath = BuildConfig.SERVER_URL.toHttpUrl().encodedPath.trimEnd('/')

    private fun Request.line() = "$method ${url.encodedPath.removePrefix(basePath)}"

    private fun Request.queries(): Map<String, String?> = url.queryParameterNames.associateWith { url.queryParameter(it) }

    @Test
    fun theListSendsTheCursorAndSizeOnlyWhenGiven() {
        val calls = ReviewFakeCalls(200, ok(emptyPageData))
        val api = createReviewApi(calls)
        // 첫 쪽: cursor와 size를 모두 뺌 (서버 기본 20개)
        runBlocking { api.list(5) }
        assertEquals("GET /places/5/reviews", calls.requests.last().line())
        assertEquals(emptyMap<String, String?>(), calls.requests.last().queries())
        // 다음 쪽: 앞 쪽의 nextCursor를 그대로
        runBlocking { api.list(5, cursor = 40) }
        assertEquals(mapOf("cursor" to "40"), calls.requests.last().queries())
        runBlocking { api.list(5, cursor = 40, size = 3) }
        assertEquals(mapOf("cursor" to "40", "size" to "3"), calls.requests.last().queries())
    }

    @Test
    fun theTagListIsRequestedWithoutParameters() {
        val calls = ReviewFakeCalls(200, ok(tagListData))
        val list = runBlocking { reviewCall { createReviewApi(calls).tags() } }.getOrThrow()
        assertEquals(2, list.groups.size)
        assertEquals("GET /review-tags", calls.requests.single().line())
        assertEquals(emptyMap<String, String?>(), calls.requests.single().queries())
    }

    @Test
    fun writeGoesToTheVisitAndLeavesOutAnEmptyContent() {
        val calls = ReviewFakeCalls(201, ok(myReviewData, "COMMON201", "한줄평을 남겼습니다."))
        val api = createReviewApi(calls)
        val written = runBlocking { reviewCall { api.write(41, PlaceReviewRequest(content = "아침에 가면 한적해요", tags = listOf("QUIET", "MORNING"))) } }
        assertEquals(60L, written.getOrThrow().reviewId) // HTTP 201도 성공으로 읽음
        assertEquals("POST /completions/41/review", calls.requests.last().line())
        assertEquals("""{"content":"아침에 가면 한적해요","tags":["QUIET","MORNING"]}""", calls.bodies.last())
        // 키워드만 고름: content는 JSON에서 빠짐 (서버는 없는 칸을 "내용 없음"으로 봄)
        runBlocking { api.write(41, PlaceReviewRequest(tags = listOf("QUIET"))) }
        assertEquals("""{"tags":["QUIET"]}""", calls.bodies.last())
        // 내용만 씀: 키워드는 빈 배열로 보내도 됨
        runBlocking { api.write(41, PlaceReviewRequest(content = "좋아요", tags = emptyList())) }
        assertEquals("""{"content":"좋아요","tags":[]}""", calls.bodies.last())
    }

    @Test
    fun editGoesToTheReviewWithTheSameBodyShape() {
        val calls = ReviewFakeCalls(200, ok(myReviewData, message = "한줄평을 고쳤습니다."))
        val edited = runBlocking {
            reviewCall { createReviewApi(calls).edit(60, PlaceReviewRequest(content = "아침에 가면 한적해요", tags = listOf("QUIET"))) }
        }
        assertTrue(edited.isSuccess)
        assertEquals("PATCH /reviews/60", calls.requests.single().line())
        assertEquals("""{"content":"아침에 가면 한적해요","tags":["QUIET"]}""", calls.bodies.single())
    }

    @Test
    fun deleteAndDeletePhotoSendNoBodyAndReadTheEmptyData() {
        val calls = ReviewFakeCalls(200, ok("null", message = "한줄평을 지웠습니다."))
        val api = createReviewApi(calls)
        assertTrue(runBlocking { reviewCallNoData { api.delete(60) } }.isSuccess)
        assertEquals("DELETE /reviews/60", calls.requests.last().line())
        assertTrue(runBlocking { reviewCallNoData { api.deletePhoto(60) } }.isSuccess)
        assertEquals("DELETE /reviews/60/photo", calls.requests.last().line())
        assertTrue(calls.bodies.all { it.isEmpty() })
    }

    @Test
    fun reportSendsTheReasonAndReadsTheEmptyData() {
        val calls = ReviewFakeCalls(201, ok("null", "COMMON201", "신고했습니다."))
        val result = runBlocking { reviewCallNoData { createReviewApi(calls).report(57, ReviewReportRequest(ReviewReportReason.MISLEADING)) } }
        assertTrue(result.isSuccess)
        assertEquals("POST /reviews/57/reports", calls.requests.single().line())
        assertEquals("""{"reason":"MISLEADING"}""", calls.bodies.single())
    }

    @Test
    fun everyReportReasonIsSentAsAValueTheServerAccepts() {
        // 서버 ReviewReportRequest의 @Pattern: SPAM|ABUSE|INAPPROPRIATE|MISLEADING|OTHER. 실제로 나가는 요청 본문으로 확인
        val calls = ReviewFakeCalls(201, ok("null", "COMMON201", "신고했습니다."))
        val api = createReviewApi(calls)
        val reasons = listOf(ReviewReportReason.SPAM, ReviewReportReason.ABUSE, ReviewReportReason.INAPPROPRIATE, ReviewReportReason.MISLEADING, ReviewReportReason.OTHER)
        reasons.forEach { reason -> assertTrue(runBlocking { reviewCallNoData { api.report(57, ReviewReportRequest(reason)) } }.isSuccess) }
        assertEquals(
            listOf("SPAM", "ABUSE", "INAPPROPRIATE", "MISLEADING", "OTHER").map { """{"reason":"$it"}""" },
            calls.bodies,
        )
    }

    // ---------------- 쓰기·고치기는 HTTP 성공만 봄 ----------------

    @Test
    fun writeAndEditSucceedOnHttpSuccessWhateverTheBody() {
        // 화면은 쓰기·고치기 응답 본문을 쓰지 않음(목록을 다시 받음). 본문에 칸이 빠졌거나 JSON이 아니어도 서버에는 반영된 것이라 성공
        val request = PlaceReviewRequest(content = "좋아요")
        val bodies = listOf(ok(myReviewData, "COMMON201"), ok("""{"reviewId":60}""", "COMMON201"), ok("null", "COMMON201"), "", "<html>ok</html>")
        for (body in bodies) {
            val api = createReviewApi(ReviewFakeCalls(201, body))
            assertTrue(body, runBlocking { reviewCallIgnoringData { api.write(41, request) } }.isSuccess)
            assertTrue(body, runBlocking { reviewCallIgnoringData { api.edit(60, request) } }.isSuccess)
        }
        // 같은 응답을 본문까지 읽으면 DECODE 오류 → 화면이 "실패"라고 하게 됨 (그래서 쓰기·고치기는 본문을 안 봄)
        val missing = ReviewFakeCalls(201, ok("""{"reviewId":60}""", "COMMON201"))
        val decode = runBlocking { reviewCall { createReviewApi(missing).write(41, request) } }.exceptionOrNull() as ApiException
        assertEquals("DECODE", decode.code)
    }

    @Test
    fun writeAndEditStillFailWhenTheServerRejects() {
        val request = PlaceReviewRequest(content = "좋아요")
        val written = ReviewFakeCalls(409, """{"success":false,"code":"REVIEW409","message":"이 방문에는 이미 한줄평을 남겼습니다.","data":null}""")
        val again = runBlocking { reviewCallIgnoringData { createReviewApi(written).write(41, request) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.ALREADY_WRITTEN, again.code)

        val deleted = ReviewFakeCalls(404, """{"success":false,"code":"REVIEW404","message":"존재하지 않는 한줄평입니다.","data":null}""")
        val gone = runBlocking { reviewCallIgnoringData { createReviewApi(deleted).edit(60, request) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.NOT_FOUND, gone.code)

        // 금칙어: 걸린 칸(data.errors)도 그대로 전해짐
        val forbidden = ReviewFakeCalls(
            400,
            """{"success":false,"code":"REVIEW4001","message":"한줄평에 사용할 수 없는 단어가 들어 있습니다.","data":{"errors":[{"field":"content","reason":"한줄평에 사용할 수 없는 단어가 들어 있습니다."}]}}""",
        )
        val bad = runBlocking { reviewCallIgnoringData { createReviewApi(forbidden).write(41, request) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.FORBIDDEN_WORD, bad.code)
        assertEquals(mapOf("content" to "한줄평에 사용할 수 없는 단어가 들어 있습니다."), fieldErrorsOf(bad))

        // 서버 앞단이 JSON이 아닌 오류를 줘도(본문을 못 읽음) 실패
        val down = ReviewFakeCalls(502, "<html>Bad Gateway</html>")
        val unavailable = runBlocking { reviewCallIgnoringData { createReviewApi(down).write(41, request) } }.exceptionOrNull() as ApiException
        assertEquals("HTTP502", unavailable.code)
    }

    // ---------------- 실패 ----------------

    @Test
    fun serverRejectionsKeepTheirCodeAndTheFieldErrors() {
        // 금칙어: COMMON400과 같은 모양의 data로 걸린 칸을 알려 줌
        val forbidden = ReviewFakeCalls(
            400,
            """{"success":false,"code":"REVIEW4001","message":"한줄평에 사용할 수 없는 단어가 들어 있습니다.","data":{"errors":[{"field":"content","reason":"한줄평에 사용할 수 없는 단어가 들어 있습니다."}]}}""",
        )
        val bad = runBlocking { reviewCall { createReviewApi(forbidden).write(41, PlaceReviewRequest(content = "나쁜 말")) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.FORBIDDEN_WORD, bad.code)
        assertEquals(mapOf("content" to "한줄평에 사용할 수 없는 단어가 들어 있습니다."), fieldErrorsOf(bad))

        // 입력값 오류: 서버 문구는 하나뿐이고 이유는 data.errors에 있음
        val invalid = ReviewFakeCalls(
            400,
            """{"success":false,"code":"COMMON400","message":"입력값을 다시 확인해 주세요.","data":{"errors":[{"field":"tags","reason":"키워드는 3개까지 고를 수 있습니다."}]}}""",
        )
        val tooMany = runBlocking { reviewCall { createReviewApi(invalid).edit(60, PlaceReviewRequest(tags = listOf("A", "B", "C", "D"))) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.INVALID_INPUT, tooMany.code)
        assertEquals(mapOf("tags" to "키워드는 3개까지 고를 수 있습니다."), fieldErrorsOf(tooMany))

        val written = ReviewFakeCalls(409, """{"success":false,"code":"REVIEW409","message":"이 방문에는 이미 한줄평을 남겼습니다.","data":null}""")
        val again = runBlocking { reviewCall { createReviewApi(written).write(41, PlaceReviewRequest(content = "또")) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.ALREADY_WRITTEN, again.code)

        val reported = ReviewFakeCalls(409, """{"success":false,"code":"REVIEW4091","message":"이미 신고한 한줄평입니다.","data":null}""")
        val twice = runBlocking { reviewCallNoData { createReviewApi(reported).report(57, ReviewReportRequest("SPAM")) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.ALREADY_REPORTED, twice.code)

        val closed = ReviewFakeCalls(404, """{"success":false,"code":"PLACE404","message":"존재하지 않는 장소입니다.","data":null}""")
        val gone = runBlocking { reviewCall { createReviewApi(closed).list(999) } }.exceptionOrNull() as ApiException
        assertEquals(ReviewCodes.PLACE_NOT_FOUND, gone.code)
    }

    @Test
    fun theErrorCodesAreTheServerNumbers() {
        // 서버 ReviewErrorCode.kt의 번호 그대로 (임시 번호라 불규칙함)
        assertEquals("REVIEW4001", ReviewCodes.FORBIDDEN_WORD)
        assertEquals("REVIEW4002", ReviewCodes.SELF_REPORT)
        assertEquals("REVIEW403", ReviewCodes.NOT_MINE)
        assertEquals("REVIEW404", ReviewCodes.NOT_FOUND)
        assertEquals("REVIEW4041", ReviewCodes.REPORT_TARGET_GONE)
        assertEquals("REVIEW409", ReviewCodes.ALREADY_WRITTEN)
        assertEquals("REVIEW4091", ReviewCodes.ALREADY_REPORTED)
        // 한줄평 API가 돌려주는 다른 도메인의 코드 (장소, 도착 인증, 공통)
        assertEquals("PLACE404", ReviewCodes.PLACE_NOT_FOUND)
        assertEquals("COMPLETION404", ReviewCodes.COMPLETION_NOT_FOUND)
        assertEquals("COMPLETION403", ReviewCodes.NOT_MY_COMPLETION)
        assertEquals("COMMON400", ReviewCodes.INVALID_INPUT)
    }

    @Test
    fun aResponseMissingARequiredFieldBecomesADecodeErrorInsteadOfACrash() {
        // 목록에 꼭 있어야 할 칸(items 등)이 빠진 응답
        val broken = ReviewFakeCalls(200, ok("""{"canWrite":true,"totalCount":1}"""))
        val e = runBlocking { reviewCall { createReviewApi(broken).list(5) } }.exceptionOrNull() as ApiException
        assertEquals("DECODE", e.code)
        // 성공인데 data가 null인 응답도 같음 (목록·쓰기는 data가 있어야 함)
        val empty = ReviewFakeCalls(200, ok("null"))
        val none = runBlocking { reviewCall { createReviewApi(empty).list(5) } }.exceptionOrNull() as ApiException
        assertEquals("DECODE", none.code)
    }
}

/** 서버 대신 요청을 기록하고 정해 둔 응답을 돌려주는 가짜 호출 공장 (UserQuestApiTest의 것과 같은 방식) */
private class ReviewFakeCalls(private val status: Int, private val body: String) : Call.Factory {
    val requests = mutableListOf<Request>()

    /** 요청 본문(글자). 본문은 한 번만 읽을 수 있어서 받자마자 바꿔 둠. 본문이 없으면 빈 글자 */
    val bodies = mutableListOf<String>()

    override fun newCall(request: Request): Call {
        requests += request
        bodies += request.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
        return ReviewFakeCall(request, status, body)
    }
}

private class ReviewFakeCall(private val request: Request, private val status: Int, private val body: String) : Call {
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
    override fun clone(): Call = ReviewFakeCall(request, status, body)
}
