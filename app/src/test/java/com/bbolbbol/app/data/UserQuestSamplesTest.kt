package com.bbolbbol.app.data

import com.bbolbbol.app.ui.mypage.formatDateTime
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 서버가 실제로 준 응답(UserQuestSamples)을 앱 모델로 읽어서 필드를 확인함.
 * 서버가 필드 이름을 바꾸면 여기서 먼저 깨짐. null이 오는 자리(UserQuestApiTest가 손으로 쓴 본문으로 더 다룸)와 달리
 * 여기는 서버가 실제로 준 값 그대로라서 "서버가 이렇게 준다"는 증거 역할을 함
 */
class UserQuestSamplesTest {
    private inline fun <reified T> read(body: String): T = Network.json.decodeFromString<ApiResponse<T>>(body).data!!

    private fun failureOf(body: String): ApiException {
        val r = Network.json.decodeFromString<ApiResponse<JsonElement>>(body)
        return ApiException(r.code, r.message, r.data)
    }

    // ---------------- 장소 검색, 만들기, 코드로 참여 ----------------

    @Test
    fun placeCandidatesIncludeNewPlacesExistingPlacesAndStudyCafes() {
        val list = read<PlaceCandidateResponse>(UserQuestSamples.PLACE_CANDIDATES).candidates
        assertEquals(listOf("FAKE-1001", "FAKE-1005", "SAMPLE-030", "FAKE-1006", "1746397370"), list.map { it.kakaoPlaceId })
        // STUDY_CAFE처럼 카테고리가 여러 가지로 옴. 이름을 모르는 코드는 화면이 코드 그대로 보여줌
        assertEquals(listOf("CAFE", "STUDY_CAFE", "CAFE", "STUDY_CAFE", "CAFE"), list.map { it.category })
        // placeId가 있는 것은 뽈뽈에 이미 있는 장소(퀘스트를 만들 때 placeId만 보냄), null은 새 장소
        assertEquals(listOf(null, null, 30L, null, 37L), list.map { it.placeId })
        assertEquals(listOf(791L, 811L, 837L, 1279L, 8245L), list.map { it.distance })
        assertEquals("뽈뽈 테스트 카페 광화문점", list[0].name)
        assertEquals(37.5725, list[0].lat, 0.0)
    }

    @Test
    fun createdQuestHasOnlyTheCreatorAndTheShareCode() {
        val d = read<UserQuestDetail>(UserQuestSamples.CREATE)
        assertEquals(6L, d.userQuestId)
        assertEquals("3CUKX8", d.shareCode)
        // 오늘 만들고 오늘 수행하는 퀘스트 (모집 마감 = 수행일 = 오늘): 오늘 수행이면서 아직 참여를 받음
        assertEquals("2026-12-02", d.questDate)
        assertEquals("2026-12-02", d.recruitUntil)
        assertEquals(UserQuestStatus.TODAY, d.status)
        assertTrue(d.recruiting)
        assertEquals(0, d.verifiedCount)
        assertEquals(1, d.memberCount)
        assertEquals(3, d.capacity)
        assertEquals(100, d.radius) // 새 장소는 인증 반경 100m
        assertNull(d.placeId)
        assertNull(d.succeededAt)
        assertEquals(CreatorDetail("뽈뽈이", "TWENTIES", "FEMALE", listOf("CAFE", "PARK")), d.creator)
        assertEquals(listOf(UserQuestMemberItem(userId = 1, nickname = "뽈뽈이", isCreator = true, isMe = true, verified = false)), d.members)
        assertTrue(d.isCreator)
        assertTrue(d.isMember)
        assertEquals("2026-12-02T04:12:01", d.createdAt)
    }

    @Test
    fun codeLookupForSomeoneWhoDidNotJoinHasNoMembers() {
        val d = read<UserQuestDetail>(UserQuestSamples.CODE_LOOKUP)
        assertEquals("3CUKX8", d.shareCode)
        assertTrue(d.members.isEmpty())
        assertEquals(1, d.memberCount) // 인원은 memberCount로만 앎
        assertFalse(d.isMember)
        assertFalse(d.isCreator)
    }

    // ---------------- 상세 ----------------

    @Test
    fun detailForAMemberHasOnlyMyUserId() {
        val d = read<UserQuestDetail>(UserQuestSamples.DETAIL_MEMBER)
        assertEquals(2, d.memberCount)
        assertEquals(listOf(null, 4L), d.members.map { it.userId }) // 만든 사람 줄은 null, 내 줄만 값이 있음
        assertEquals(listOf(true, false), d.members.map { it.isCreator })
        assertEquals(listOf(false, true), d.members.map { it.isMe })
        assertEquals(listOf(true, false), d.members.map { it.verified }) // 만든 사람은 인증함, 나는 아직
        assertFalse(d.verified)
        assertEquals(1, d.verifiedCount) // 인증한 사람 수는 참여하지 않은 사람에게도 보이는 값
        assertEquals(UserQuestStatus.TODAY, d.status)
    }

    @Test
    fun detailForANonMemberHasNoMembersAndAFractionalCreatedAt() {
        val d = read<UserQuestDetail>(UserQuestSamples.DETAIL_NONMEMBER)
        assertTrue(d.members.isEmpty())
        assertEquals("GBGJ23", d.shareCode)
        assertEquals(1L, d.placeId) // 뽈뽈에 있는 장소(경복궁)
        assertEquals(UserQuestStatus.RECRUITING, d.status)
        assertEquals("2026-12-04", d.questDate)
        assertEquals("2026-12-03", d.recruitUntil)
        assertTrue(d.recruiting)
        assertEquals("HERITAGE", d.category)
        assertEquals(300, d.radius)
        assertEquals(CreatorDetail("종로탐험가", null, "MALE", listOf("LIBRARY")), d.creator)
        // 시드 행의 시각은 마이크로초까지 옴 (새로 만든 퀘스트는 초까지). 둘 다 읽히고 팀의 시각 표시 함수도 받아야 함
        assertEquals("2026-12-01T04:08:35.363194", d.createdAt)
        assertEquals("2026.12.01 04:08", formatDateTime(d.createdAt))
        assertEquals("2026.12.02 04:12", formatDateTime("2026-12-02T04:12:01"))
    }

    @Test
    fun detailOfASucceededQuestShowsSuccessAndMyPoint() {
        val d = read<UserQuestDetail>(UserQuestSamples.DETAIL_SUCCEEDED)
        assertEquals(UserQuestStatus.SUCCEEDED, d.status)
        assertEquals(2, d.verifiedCount)
        // 마감 = 수행일이라 성공한 날에도 recruiting은 true. 성공한 뒤에는 참여할 수 없어서 앱은 상태도 같이 봄 (canJoinNow)
        assertTrue(d.recruiting)
        assertEquals("2026-12-02T04:12:06", d.succeededAt)
        assertEquals(100, d.myRewardPoint)
        assertEquals(listOf(1L, 4L), d.members.map { it.userId }) // 만든 사람이 보면 모든 줄에 userId
        assertTrue(d.members.all { it.verified })
    }

    // ---------------- 참여와 인증 ----------------

    @Test
    fun joinAndVerifyResults() {
        assertEquals(UserQuestJoinResponse(userQuestId = 6, memberCount = 2, capacity = 3), read<UserQuestJoinResponse>(UserQuestSamples.JOIN))
        assertEquals(
            UserQuestVerifyResponse("2026-12-02T04:12:04", succeeded = false, earnedPoint = 0, totalPoint = 1050, remainingCount = 1),
            read<UserQuestVerifyResponse>(UserQuestSamples.VERIFY_FIRST),
        )
        assertEquals(
            UserQuestVerifyResponse("2026-12-02T04:12:06", succeeded = true, earnedPoint = 100, totalPoint = 850, remainingCount = 0),
            read<UserQuestVerifyResponse>(UserQuestSamples.VERIFY_SUCCESS),
        )
    }

    @Test
    fun anOrdinaryCheckInDoesNotNeedAcceptanceOnThisServer() {
        // 같이 퀘스트를 넣은 서버도 일반 도착 인증은 수락 없이 됨. 팀 앱의 인증 응답 모델로 읽힘
        val done = read<CompletionResponse>(UserQuestSamples.COMPLETION_NO_ACCEPT)
        assertEquals(63L, done.completionId)
        assertEquals(300, done.earnedPoint)
        assertEquals(50, done.photoBonusPoint)
    }

    // ---------------- 목록 ----------------

    @Test
    fun publicListWithLocationHasDistancesAndANextPage() {
        val page = read<UserQuestListResponse>(UserQuestSamples.LIST_PUBLIC)
        assertEquals(listOf(4L, 3L), page.items.map { it.userQuestId })
        // 공개 목록은 모집 중인 퀘스트만
        assertEquals(listOf(UserQuestStatus.RECRUITING, UserQuestStatus.RECRUITING), page.items.map { it.status })
        assertTrue(page.items.all { it.recruiting })
        assertEquals(listOf("2026-12-04", "2026-12-05"), page.items.map { it.questDate })
        assertEquals(listOf("2026-12-03", "2026-12-05"), page.items.map { it.recruitUntil })
        assertEquals(listOf(791L, 677L), page.items.map { it.distance })
        assertEquals(listOf(true, false), page.items.map { it.isMember })
        assertEquals(listOf("CAFE", "SHOPPING"), page.items.map { it.category })
        assertEquals(CreatorBrief("종로탐험가", null, null), page.items[1].creator) // 정보 공개를 끈 퀘스트
        assertTrue(page.hasNext)
        assertEquals(3L, page.nextCursor)
    }

    @Test
    fun publicListWithoutLocationHasNoDistanceAndEndsInOnePage() {
        val page = read<UserQuestListResponse>(UserQuestSamples.LIST_PUBLIC_NOCOORDS)
        assertEquals(listOf(4L, 3L, 2L, 1L), page.items.map { it.userQuestId })
        assertTrue(page.items.all { it.distance == null })
        // 마감 = 수행일 = 오늘인 퀘스트는 오늘 수행이면서 모집 중이라 공개 목록에도 나옴
        assertEquals(
            listOf(UserQuestStatus.RECRUITING, UserQuestStatus.RECRUITING, UserQuestStatus.TODAY, UserQuestStatus.RECRUITING),
            page.items.map { it.status },
        )
        assertFalse(page.hasNext)
        assertNull(page.nextCursor)
    }

    @Test
    fun secondPageEndsTheList() {
        val page = read<UserQuestListResponse>(UserQuestSamples.LIST_PUBLIC_PAGE2)
        assertEquals(listOf(2L, 1L), page.items.map { it.userQuestId })
        assertEquals(listOf(699L, 0L), page.items.map { it.distance }) // 0m도 값임
        assertFalse(page.hasNext)
        assertNull(page.nextCursor)
    }

    @Test
    fun myListHasTheSucceededQuestWithItsPoint() {
        val page = read<UserQuestListResponse>(UserQuestSamples.LIST_MINE)
        assertEquals(listOf(6L, 4L, 2L), page.items.map { it.userQuestId })
        val done = page.items[0]
        assertEquals(UserQuestStatus.SUCCEEDED, done.status)
        assertTrue(done.verified)
        assertEquals(100, done.rewardPoint)
        assertEquals(2, done.verifiedCount)
        assertEquals(listOf(UserQuestStatus.SUCCEEDED, UserQuestStatus.RECRUITING, UserQuestStatus.TODAY), page.items.map { it.status })
        assertTrue(page.items.all { it.isMember && it.distance == null })
    }

    // ---------------- 포인트 내역 ----------------

    @Test
    fun pointHistoryHasTheUserQuestBonusRowWithoutCompletionOrPlace() {
        val page = read<PointHistoryPage>(UserQuestSamples.POINT_HISTORIES)
        assertEquals(listOf("QUEST_COMPLETE", "USER_QUEST_BONUS", "QUEST_COMPLETE", "QUEST_COMPLETE", "QUEST_COMPLETE", "QUEST_COMPLETE"), page.histories.map { it.type })
        val bonus = page.histories[1]
        assertNull(bonus.completionId)
        assertNull(bonus.placeId)
        assertEquals(6L, bonus.userQuestId)
        assertEquals("카페 같이 가요", bonus.placeName)
        assertEquals("CAFE", bonus.category) // 카테고리가 없는 장소일 때만 빈 문자열
        assertEquals(100, bonus.point)
        assertEquals("2026.12.02 04:12", formatDateTime(bonus.createdAt))
        // 다른 줄은 전과 같음
        assertEquals(63L, page.histories[0].completionId)
        assertEquals(1L, page.histories[0].placeId)
        assertNull(page.histories[0].userQuestId)
        assertFalse(page.hasNext)
        assertNull(page.nextCursor)
    }

    // ---------------- 실패 ----------------

    @Test
    fun errorSamplesAreReadWithTheirCodeAndFieldErrors() {
        val notFound = failureOf(UserQuestSamples.ERROR_404)
        assertEquals(UserQuestCodes.NOT_FOUND, notFound.code)
        assertEquals("존재하지 않거나 삭제된 퀘스트입니다.", notFound.message)
        assertEquals(emptyMap<String, String>(), fieldErrorsOf(notFound))

        val one = failureOf(UserQuestSamples.ERROR_400_FIELDS)
        assertEquals("COMMON400", one.code)
        assertEquals(mapOf("title" to "제목은 2자 이상 30자 이하여야 합니다."), fieldErrorsOf(one))

        val multi = failureOf(UserQuestSamples.ERROR_400_FIELDS_MULTI)
        assertEquals(
            mapOf("title" to "제목은 2자 이상 30자 이하여야 합니다.", "capacity" to "정원은 2명 이상 10명 이하여야 합니다(만든 사람 포함)."),
            fieldErrorsOf(multi),
        )

        // 9-3단계의 날짜 규칙 오류: 코드마다 앱이 알아듣는 상수가 있고 앱 문구로 바뀜
        assertEquals(UserQuestCodes.NOT_QUEST_DAY, failureOf(UserQuestSamples.ERROR_NOT_QUEST_DAY).code)
        assertEquals(UserQuestCodes.RECRUIT_CLOSED, failureOf(UserQuestSamples.ERROR_RECRUIT_CLOSED).code)
        assertEquals(UserQuestCodes.QUEST_CLOSED, failureOf(UserQuestSamples.ERROR_QUEST_CLOSED).code)
        val succeeded = failureOf(UserQuestSamples.ERROR_ALREADY_SUCCEEDED)
        assertEquals(UserQuestCodes.ALREADY_SUCCEEDED, succeeded.code)
        assertEquals("이미 성공한 퀘스트입니다.", succeeded.message)

        val loggedOut = failureOf(UserQuestSamples.ERROR_401)
        assertEquals("AUTH401", loggedOut.code)
        assertEquals("로그인이 필요합니다.", loggedOut.message)
        assertNull(loggedOut.data)
    }
}
