package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.AcceptedQuest
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.RecommendedPlaceListResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceDetailTest {
    // 서버(local 프로파일)가 실제로 준 GET /places/1 응답. 서버가 필드 이름을 바꾸면 여기서 먼저 깨짐
    private val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"placeId":1,"name":"경복궁","category":"HERITAGE","categoryName":"유적지","address":"서울 종로구 세종로 1-1","roadAddress":"서울 종로구 사직로 161","phone":null,"lat":37.5796,"lng":126.977,"radius":300,"notifyRadius":400,"kakaoPlaceUrl":"https://example.com/sample-place/1","rewardPoint":300,"expectedPoint":300,"photoBonusAvailable":true,"isHot":true,"hotType":"CURATED","completedCount":2,"visitedBefore":false,"isCompleted":false,"myLastCompletedAt":null}}"""

    @Test
    fun pointTextFollowsVisitState() {
        val first = Network.json.decodeFromString<ApiResponse<PlaceDetail>>(body).data!!
        assertEquals("첫 방문 300점 + 사진 보너스 50점", pointText(first))

        val revisit = first.copy(visitedBefore = true, expectedPoint = 150, photoBonusAvailable = false)
        assertEquals("재방문 150점", pointText(revisit))
        assertEquals("오늘 인증 완료", pointText(revisit.copy(isCompleted = true)))
    }

    @Test
    fun photoHintDependsOnWhatIsKnownAboutTheCheckIn() {
        val first = CompletionResponse(completionId = 1, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 300, photoBonusPoint = 50)
        assertEquals("1시간 안에 사진을 올리면 50점을 더 받아요.", photoHint(first))
        assertEquals("사진을 올리면 활동 일지에 남아요.", photoHint(first.copy(isFirstVisit = false, photoBonusPoint = 0)))
        // 앱을 껐다 켠 뒤처럼 방금 한 인증이 아니면 보너스 여부를 모름
        assertEquals("오늘 인증에 사진을 올릴 수 있어요. 첫 방문이었다면 인증하고 1시간 안에 올려야 해요.", photoHint(null))
    }

    @Test
    fun serverRejectionsAreShownInAppWording() {
        assertEquals(
            "모의 위치로는 도착을 인증할 수 없어요.",
            rejectMessage(ApiException("COMPLETION4003", "모의 위치는 사용할 수 없습니다.")),
        )
        // 따로 바꾸지 않은 코드와 서버 밖의 실패(위치를 못 찾음, 사진을 못 읽음)는 받은 문구 그대로
        assertEquals("인터넷 연결을 확인해 주세요.", rejectMessage(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals("사진을 읽지 못했어요. 다시 찍어 주세요.", rejectMessage(Exception("사진을 읽지 못했어요. 다시 찍어 주세요.")))
        assertNull(rejectMessage(null))
        // 마감이 지났거나 이미 올린 인증은 다시 해도 안 되니 [사진 올리기]를 치움
        assertTrue(photoClosed(ApiException("COMPLETION4004", "사진 업로드 마감 시각이 지났습니다.")))
        assertTrue(photoClosed(ApiException("COMPLETION4091", "이미 사진을 올렸습니다.")))
        assertFalse(photoClosed(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
    }

    @Test
    fun photoIsShrunkUntilLongSideFitsIn1920() {
        assertEquals(1, sampleSizeFor(1920)) // 그대로
        assertEquals(2, sampleSizeFor(1921))
        assertEquals(3, sampleSizeFor(4000)) // 4000x3000 -> 1333x1000
        assertEquals(5, sampleSizeFor(8160))
    }

    // 경복궁의 인증 반경은 300m
    @Test
    fun checkInIsAllowedOnlyInsideRadiusWithPreciseLocation() {
        val place = Network.json.decodeFromString<ApiResponse<PlaceDetail>>(body).data!!
        assertNull(checkInBlocker(place, coarse = true, fine = true, distance = 300f))
        assertEquals(
            "장소에서 301m 떨어져 있어요. 300m 안으로 오면 완료할 수 있어요.",
            checkInBlocker(place, coarse = true, fine = true, distance = 301.4f),
        )
        assertEquals("내 위치를 찾고 있어요.", checkInBlocker(place, coarse = true, fine = true, distance = null))
        assertEquals("정확한 위치를 허용해야 도착을 인증할 수 있어요.", checkInBlocker(place, coarse = true, fine = false, distance = 10f))
        assertEquals("위치 권한을 허용하면 도착을 인증할 수 있어요.", checkInBlocker(place, coarse = false, fine = false, distance = null))
        // 오늘 이미 인증했으면 가까이 있어도 막음
        assertEquals(
            "오늘은 이미 인증했어요. 내일 다시 인증할 수 있어요.",
            checkInBlocker(place.copy(isCompleted = true), coarse = true, fine = true, distance = 10f),
        )
    }

    @Test
    fun recommendedPlacesAreReadAndDistanceIsShort() {
        // 서버(local 프로파일)가 실제로 준 GET /places/recommendations 응답에서 장소 하나만 남김
        val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"places":[{"placeId":23,"name":"국립현대미술관 서울관","category":"MUSEUM","lat":37.5791,"lng":126.9804,"distance":219,"radius":100,"notifyRadius":200,"rewardPoint":300,"expectedPoint":300,"isHot":true,"hotType":"CURATED","visitedBefore":false,"isCompleted":false,"reason":"뽈뽈이 고른 추천 장소, 아직 가보지 않았어요"}]}}"""
        val place = Network.json.decodeFromString<ApiResponse<RecommendedPlaceListResponse>>(body).data!!.places.single()
        // 목록의 꼬리표에 쓰는 값. 서버가 주는 추천 이유(reason) 문장은 화면에 안 써서 읽지 않음
        assertEquals("MUSEUM", place.category)
        assertTrue(place.isHot)
        assertEquals(300, place.expectedPoint)

        assertEquals("219m", distanceText(219.6f))
        assertEquals("1.2km", distanceText(1234f))
    }

    @Test
    fun questProgressShowsDistanceAndArrival() {
        val palace = AcceptedQuest(1, "경복궁", 37.5796, 126.977, radius = 300, expectedPoint = 300)
        val museum = AcceptedQuest(23, "국립현대미술관 서울관", 37.5791, 126.9804, radius = 100, expectedPoint = 300)

        // 최근에 수락한 것이 맨 앞. 반경 안이면 도착 (경복궁 300m, 미술관 100m)
        val quests = questProgresses(listOf(palace, museum)) { if (it == palace) 250f else 150f }
        assertEquals(listOf(QuestProgress(museum, 150f, arrived = false), QuestProgress(palace, 250f, arrived = true)), quests)
        assertEquals("진행 중 · 여기서 150m · 1/2", questPagerSub(quests[0], page = 0, count = 2))
        assertEquals("도착했어요! · 2/2", questPagerSub(quests[1], page = 1, count = 2))
        assertEquals("도착했어요!", questPagerSub(quests[1], page = 0, count = 1)) // 하나뿐이면 몇 번째인지 안 보여줌

        // 내 위치를 모르면 거리 없이 도착 전으로 봄
        val unknown = questProgresses(listOf(palace), distanceTo = null).single()
        assertEquals(QuestProgress(palace, null, arrived = false), unknown)
        assertEquals("도착하면 완료할 수 있어요", questStatus(unknown))
    }

    @Test
    fun vibratesOncePerArrival() {
        val palace = AcceptedQuest(1, "경복궁", 37.5796, 126.977, radius = 300, expectedPoint = 300)
        fun at(distance: Float?) = questProgresses(listOf(palace), distanceTo = distance?.let { d -> { _: AcceptedQuest -> d } })
        val notified = mutableSetOf<Long>()

        assertFalse(hasNewArrival(notified, at(400f))) // 아직 반경(300m) 밖
        assertTrue(hasNewArrival(notified, at(290f))) // 반경 안에 들어옴 → 진동
        assertFalse(hasNewArrival(notified, at(280f))) // 계속 안에 있으면 다시 안 울림
        // GPS가 경계에서 흔들려 잠깐 밖으로 나갔다 와도, 화면을 옮겨 위치를 잠깐 몰라도 다시 안 울림
        assertFalse(hasNewArrival(notified, at(330f)))
        assertFalse(hasNewArrival(notified, at(null)))
        assertFalse(hasNewArrival(notified, at(290f)))
        // 50m 넘게 벗어났다가 다시 오면 또 울림
        assertFalse(hasNewArrival(notified, at(351f)))
        assertTrue(hasNewArrival(notified, at(290f)))
        // 완료·포기해서 목록에서 빠지면 잊음
        assertFalse(hasNewArrival(notified, emptyList()))
        assertTrue(notified.isEmpty())
    }

    @Test
    fun photoBonusIsAnnouncedAfterCompletion() {
        val first = CompletionResponse(completionId = 1, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 300, photoBonusPoint = 50)
        assertEquals(listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요."), celebrationLines(first))
        assertEquals("사진 올리고 +50점 받기", photoButtonText(first, uploading = false))

        val revisit = first.copy(isFirstVisit = false, earnedPoint = 150, photoBonusPoint = 0)
        assertEquals(listOf("재방문 150점을 받았어요!"), celebrationLines(revisit))
        assertEquals("사진 올리기", photoButtonText(revisit, uploading = false))
        assertEquals("사진 올리기", photoButtonText(null, uploading = false)) // 전에 완료해 둔 곳은 보너스 여부를 모름
        assertEquals("사진 올리는 중...", photoButtonText(first, uploading = true))
    }
}
