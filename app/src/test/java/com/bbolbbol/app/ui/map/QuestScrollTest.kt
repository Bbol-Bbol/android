package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 퀘스트 의뢰서(QuestScroll.kt)의 목표 줄과 보상 칸 글을 확인함 */
class QuestScrollTest {
    // PlaceDetailTest와 같은 GET /places/1 응답 (첫 방문, 사진 보너스 있음, 반경 300m)
    private val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"placeId":1,"name":"경복궁","category":"HERITAGE","categoryName":"유적지","address":"서울 종로구 세종로 1-1","roadAddress":"서울 종로구 사직로 161","phone":null,"lat":37.5796,"lng":126.977,"radius":300,"notifyRadius":400,"kakaoPlaceUrl":"https://example.com/sample-place/1","rewardPoint":300,"expectedPoint":300,"photoBonusAvailable":true,"isHot":true,"hotType":"CURATED","completedCount":2,"visitedBefore":false,"isCompleted":false,"myLastCompletedAt":null}}"""
    private val first = Network.json.decodeFromString<ApiResponse<PlaceDetail>>(body).data!!

    @Test
    fun goalsShowDistanceOnlyWhileInProgress() {
        // 수락 전: 거리를 알아도 붙이지 않음
        assertEquals("도착하기", questGoals(false, false, accepted = false, distance = 1200f, radius = 300)[0].text)
        // 진행 중, 반경 밖: 남은 거리
        assertEquals("도착하기 · 남은 거리 1.2km", questGoals(false, false, accepted = true, distance = 1200f, radius = 300)[0].text)
        // 진행 중, 반경 안
        assertEquals("도착하기 · 도착했어요!", questGoals(false, false, accepted = true, distance = 120f, radius = 300)[0].text)
        // 도착 인증 끝: 체크되고 거리는 안 붙음
        val done = questGoals(true, false, accepted = true, distance = 120f, radius = 300)
        assertEquals("도착하기", done[0].text)
        assertTrue(done[0].done)
        assertFalse(done[1].done)
        assertTrue(questGoals(true, true, accepted = true, distance = null, radius = 300)[1].done)
    }

    @Test
    fun rewardCellsUseExpectedThenActualPoints() {
        // 인증 전 첫 방문: 예상 점수 + 명세의 사진 보너스 50점
        assertEquals(listOf(RewardCell("첫 방문", "300점"), RewardCell("사진", "+50점")), rewardCells(first, null))
        // 재방문: 사진 보너스 없음
        val revisit = first.copy(visitedBefore = true, expectedPoint = 150, photoBonusAvailable = false)
        assertEquals(listOf(RewardCell("재방문", "150점"), RewardCell("사진", "보너스 없음")), rewardCells(revisit, null))
        // 인증 뒤: 서버가 준 값
        val done = CompletionResponse(completionId = 9, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        assertEquals(listOf(RewardCell("첫 방문", "300점"), RewardCell("사진", "+50점")), rewardCells(first, done))
    }
}
