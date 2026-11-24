package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import org.junit.Assert.assertEquals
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
}
