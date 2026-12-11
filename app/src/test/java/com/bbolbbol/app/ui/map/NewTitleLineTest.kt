package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.ui.mission.parseServerTime
import com.bbolbbol.app.ui.title.TITLE_LINE_PLACEHOLDER
import com.bbolbbol.app.ui.title.newTitleLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 도착 인증 축하 창의 "새 칭호" 한 줄 (MapScreen.kt의 MapUiState.newTitles). 새 칭호를 고르는 규칙은 ui/title/MyTitlesTest */
class NewTitleLineTest {
    private val done = CompletionResponse(completionId = 41, placeId = 7, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)

    private fun lines(ui: MapUiState) = celebrationLines(done) + newTitleLines(ui.newTitles)

    // 칭호를 받을 수 없는 인증(newTitles = null)이면 축하 창은 전과 같음
    @Test
    fun noLineWhenNoTitleCanBeGained() {
        assertNull(MapUiState().newTitles)
        assertEquals(celebrationLines(done), lines(MapUiState(checkIn = done, celebrate = true)))
    }

    // 받을 수도 있는 인증이면 축하 창이 뜰 때부터 맨 아래에 한 줄 자리를 잡아 둠 → 이름이 늦게 와도 줄 수가 그대로라 아래의 키워드 칩과 버튼이 밀리지 않음
    @Test
    fun theLineIsReservedBeforeTheNameArrives() {
        val waiting = lines(MapUiState(checkIn = done, celebrate = true, newTitles = emptyList()))
        val arrived = lines(MapUiState(checkIn = done, celebrate = true, newTitles = listOf("카페 탐험가 Lv.1")))
        assertEquals(listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요.", TITLE_LINE_PLACEHOLDER), waiting)
        assertEquals(listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요.", "새 칭호: 카페 탐험가 Lv.1"), arrived)
        assertEquals(waiting.size, arrived.size)
        // 둘을 같이 받아도 줄 수는 같음
        assertEquals(waiting.size, lines(MapUiState(checkIn = done, newTitles = listOf("카페 탐험가 Lv.1", "새벽 산책자"))).size)
    }

    // 시트를 닫거나 다른 장소를 열면 새 칭호 줄과 그 자리를 비움: 다음 장소의 축하 창에 앞 장소의 칭호나 빈 줄이 남지 않음
    @Test
    fun closingTheSheetClearsNewTitles() {
        assertNull(MapUiState(checkIn = done, celebrate = true, newTitles = listOf("새벽 산책자")).withoutSheet().newTitles)
        assertNull(MapUiState(checkIn = done, celebrate = true, newTitles = emptyList()).withoutSheet().newTitles)
    }

    // 도착 인증 응답의 인증 시각(completedAt)을 읽음: 새벽 산책자를 받을 수 있는 인증인지 이 시각으로 봄. 소수 초가 붙어 옴
    @Test
    fun checkInResponseCarriesTheServerTime() {
        val body =
            """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"placeId":7,"placeName":"경복궁","isFirstVisit":true,"earnedPoint":300,"totalPoint":1300,"completedAt":"2026-12-10T06:59:58.123456","photoBonusPoint":50,"photoDeadline":"2026-12-10T07:59:58.123456"}}"""
        val response = Network.json.decodeFromString<ApiResponse<CompletionResponse>>(body).data!!
        assertEquals("2026-12-10T06:59:58.123456", response.completedAt)
        assertEquals(6, parseServerTime(response.completedAt)!!.hour)
        assertEquals(41L, response.completionId)
    }

    // 인증 시각을 안 주는 서버여도 읽음 (그때는 휴대폰 시각으로 넉넉히 봄: mayGainTitle)
    @Test
    fun checkInResponseWithoutTheServerTime() {
        val body =
            """{"success":true,"code":"COMMON201","message":"요청에 성공했습니다.","data":{"completionId":41,"placeId":7,"isFirstVisit":false,"earnedPoint":150,"totalPoint":1450,"photoBonusPoint":0}}"""
        val response = Network.json.decodeFromString<ApiResponse<CompletionResponse>>(body).data!!
        assertNull(response.completedAt)
        assertNull(parseServerTime(response.completedAt))
    }
}
