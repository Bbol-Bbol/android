package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals("오늘 인증에 사진을 올릴 수 있어요. 첫 방문 보너스는 인증하고 1시간 안에 올려야 받아요.", photoHint(null))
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
            "장소에서 301m 떨어져 있어요. 300m 안으로 오면 인증할 수 있어요.",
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
}
