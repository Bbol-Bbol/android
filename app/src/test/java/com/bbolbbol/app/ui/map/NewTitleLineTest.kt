package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.ui.title.newTitleLines
import org.junit.Assert.assertEquals
import org.junit.Test

/** 도착 인증 축하 창의 "새 칭호" 한 줄 (MapScreen.kt의 MapUiState.newTitles). 새 칭호를 고르는 규칙은 ui/title/MyTitlesTest */
class NewTitleLineTest {
    private val done = CompletionResponse(completionId = 41, placeId = 7, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)

    // 새 칭호 줄은 받은 점수·보너스 안내 뒤 맨 아래에 붙음. 새 칭호가 없으면 축하 창은 전과 같음
    @Test
    fun newTitleLineComesAfterThePointLines() {
        val ui = MapUiState(checkIn = done, celebrate = true, newTitles = listOf("카페 탐험가 Lv.1"))
        assertEquals(
            listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요.", "새 칭호: 카페 탐험가 Lv.1"),
            celebrationLines(done) + newTitleLines(ui.newTitles),
        )
        assertEquals(celebrationLines(done), celebrationLines(done) + newTitleLines(MapUiState().newTitles))
    }

    // 시트를 닫거나 다른 장소를 열면 새 칭호 줄을 비움: 다음 장소의 축하 창에 앞 장소의 칭호가 남지 않음
    @Test
    fun closingTheSheetClearsNewTitles() {
        val ui = MapUiState(checkIn = done, celebrate = true, newTitles = listOf("새벽 산책자"))
        assertEquals(emptyList<String>(), ui.withoutSheet().newTitles)
    }
}
