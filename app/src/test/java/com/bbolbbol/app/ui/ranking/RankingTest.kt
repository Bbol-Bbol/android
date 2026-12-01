package com.bbolbbol.app.ui.ranking

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.StreakRankingResponse
import com.bbolbbol.app.data.UserRankingResponse
import org.junit.Assert.assertEquals
import org.junit.Test

class RankingTest {
    // 서버(local 프로파일)가 실제로 준 GET /rankings/users?period=MONTH 응답. 서버가 필드 이름을 바꾸면 여기서 먼저 깨짐
    private val body = """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"period":"MONTH","startDate":"2026-11-01","endDate":"2026-11-30","rankings":[{"rank":1,"nickname":"뽈뽈이","point":2650,"completionCount":12,"isMe":true},{"rank":2,"nickname":"종로탐험가","point":750,"completionCount":3,"isMe":false}],"me":{"rank":1,"nickname":"뽈뽈이","point":2650,"completionCount":12},"updatedAt":"2026-11-24T17:14:48"}}"""

    @Test
    fun myRankIsShownOrInvitesToStart() {
        val data = Network.json.decodeFromString<ApiResponse<UserRankingResponse>>(body).data!!
        assertEquals(listOf(true, false), data.rankings.map { it.isMe })
        assertEquals("내 순위 1위 · 2650점 · 인증 12회", myRankText(data.me, Period.MONTH))
        // 기간 동안 받은 포인트가 없으면 me가 null로 옴
        assertEquals("오늘 첫 퀘스트를 완료하고 랭킹에 올라가 보세요.", myRankText(null, Period.DAY))
    }

    @Test
    fun podiumShowsPeriodRange() {
        val data = Network.json.decodeFromString<ApiResponse<UserRankingResponse>>(body).data!!
        assertEquals("11월 1일 ~ 11월 30일", rangeText(data.startDate, data.endDate))
        assertEquals("12월 1일", rangeText("2026-12-01", "2026-12-01")) // 일간은 하루
        assertEquals("", rangeText("", "")) // 날짜가 안 왔으면 비워 둠
    }

    // 서버(local 프로파일)가 실제로 준 GET /rankings/streaks 응답 (오늘 인증한 계정으로 받음)
    private val streakBody = """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"rankings":[{"rank":1,"nickname":"뽈뽈이","streakDays":1,"isMe":false},{"rank":1,"nickname":"종로탐험가","streakDays":1,"isMe":true}],"me":{"rank":1,"nickname":"종로탐험가","streakDays":1,"longestStreakDays":1}}}"""

    @Test
    fun myStreakIsShownOrInvitesToStart() {
        val data = Network.json.decodeFromString<ApiResponse<StreakRankingResponse>>(streakBody).data!!
        assertEquals(listOf(false, true), data.rankings.map { it.isMe })
        assertEquals("내 순위 1위 · 1일 연속 · 최장 1일", myStreakText(data.me))
        // 지금 이어지고 있는 연속 참여가 없으면 me가 null로 옴
        assertEquals("오늘 퀘스트를 완료하고 연속 참여를 시작해 보세요.", myStreakText(null))
    }
}
