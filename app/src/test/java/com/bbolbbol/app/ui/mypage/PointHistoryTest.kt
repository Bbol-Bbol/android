package com.bbolbbol.app.ui.mypage

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PointHistoryItem
import com.bbolbbol.app.data.PointHistoryPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PointHistoryTest {
    // 서버가 실제로 줄 GET /users/me/point-histories 응답. 같이 퀘스트 성공 보너스 줄(USER_QUEST_BONUS)은
    // completionId와 placeId가 null이고 userQuestId가 있으며, placeName은 퀘스트 제목, category는 퀘스트의 카테고리(없으면 빈 문자열).
    // 팀 앱 모델이 이 줄을 못 읽으면 앱이 죽어서 포인트 내역을 못 봄
    private val body =
        """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"histories":[""" +
            """{"historyId":12,"type":"USER_QUEST_BONUS","point":100,"completionId":null,"placeId":null,"userQuestId":7,"placeName":"광화문 카페 같이 인증","category":"","createdAt":"2026-12-02T12:30:00"},""" +
            """{"historyId":11,"type":"PHOTO_BONUS","point":50,"completionId":4,"placeId":5,"userQuestId":null,"placeName":"경복궁","category":"HERITAGE","createdAt":"2026-12-02T10:05:00"},""" +
            """{"historyId":10,"type":"QUEST_COMPLETE","point":300,"completionId":4,"placeId":5,"userQuestId":null,"placeName":"경복궁","category":"HERITAGE","createdAt":"2026-12-02T10:00:00"},""" +
            """{"historyId":9,"type":"USER_QUEST_BONUS","point":100,"completionId":null,"placeId":null,"userQuestId":6,"placeName":"카페 같이 가요","category":"CAFE","createdAt":"2026-12-01T18:00:00"}""" +
            """],"nextCursor":9,"hasNext":true}}"""

    @Test
    fun bonusRowsWithNullIdsAreReadAndOtherRowsKeepTheirIds() {
        val page = Network.json.decodeFromString<ApiResponse<PointHistoryPage>>(body).data!!
        assertEquals(listOf("USER_QUEST_BONUS", "PHOTO_BONUS", "QUEST_COMPLETE", "USER_QUEST_BONUS"), page.histories.map { it.type })
        assertEquals(9L, page.nextCursor)
        assertEquals(true, page.hasNext)

        val bonus = page.histories[0]
        assertNull(bonus.completionId)
        assertNull(bonus.placeId) // 0번 장소처럼 읽히면 안 됨
        assertEquals(7L, bonus.userQuestId)
        assertEquals("광화문 카페 같이 인증", bonus.placeName) // 줄 제목으로 보여줌
        assertEquals("", bonus.category)
        assertEquals(100, bonus.point)
        assertEquals("2026-12-02T12:30:00", bonus.createdAt)

        val photo = page.histories[1]
        assertEquals(4L, photo.completionId)
        assertEquals(5L, photo.placeId)
        assertNull(photo.userQuestId)
        assertEquals("HERITAGE", photo.category)

        // 퀘스트의 장소에 뽈뽈 카테고리가 있으면 보너스 줄의 category에도 그 코드가 옴 (없을 때만 빈 문자열)
        val bonusWithCategory = page.histories[3]
        assertNull(bonusWithCategory.completionId)
        assertEquals(6L, bonusWithCategory.userQuestId)
        assertEquals("CAFE", bonusWithCategory.category)
    }

    @Test
    fun bonusRowsAreSeparateLinesAndNotMergedIntoVisitsOrEachOther() {
        val items = Network.json.decodeFromString<ApiResponse<PointHistoryPage>>(body).data!!.histories
        // 보너스 두 건(completionId null)이 한 방문으로 뭉치지 않고 각자 따로
        assertEquals(listOf("b12", "v4", "v4", "b9"), items.map { pointVisitKey(it) })

        val days = PointHistoryUiState(histories = Paged(items = items, loaded = true)).dayGroups
        assertEquals(listOf("2026-12-02", "2026-12-01"), days.map { it.date })

        val dec2 = days[0]
        // 최신순: 보너스(12:30) → 경복궁 방문(10:00, 도착 인증 + 사진 보너스 합침)
        assertEquals(listOf("b12", "v4"), dec2.visits.map { it.key })
        val bonus = dec2.visits[0]
        assertTrue(bonus.isUserQuestBonus)
        assertEquals("광화문 카페 같이 인증", bonus.placeName) // 이름 자리는 퀘스트 제목
        assertEquals(100, bonus.point)
        assertFalse(bonus.hasQuest)
        assertFalse(bonus.isRevisit)
        assertNull(bonus.completionId)
        val visit = dec2.visits[1]
        assertFalse(visit.isUserQuestBonus)
        assertEquals(350, visit.point)
        assertTrue(visit.hasQuest && visit.hasPhotoBonus)
        // 날짜 합계에는 보너스도 들어감
        assertEquals(450, dec2.total)

        assertEquals(listOf("b9"), days[1].visits.map { it.key })
        assertEquals(100, days[1].total)
    }

    @Test
    fun bonusRowsDoNotAffectRevisitDetection() {
        fun quest(id: Long, completion: Long, place: Long, at: String) =
            PointHistoryItem(historyId = id, type = "QUEST_COMPLETE", point = 300, completionId = completion, placeId = place, placeName = "경복궁", category = "HERITAGE", createdAt = at)
        fun bonus(id: Long, at: String) =
            PointHistoryItem(historyId = id, type = "USER_QUEST_BONUS", point = 100, placeName = "같이 가요", category = "", createdAt = at, userQuestId = id)
        val items = listOf(
            bonus(5, "2026-12-03T12:00:00"),
            quest(4, completion = 2, place = 1, at = "2026-12-03T10:00:00"),
            bonus(3, "2026-12-02T12:00:00"),
            quest(1, completion = 1, place = 1, at = "2026-12-01T10:00:00"),
        )
        val visits = PointHistoryUiState(histories = Paged(items = items, loaded = true)).dayGroups.flatMap { it.visits }
        assertEquals(listOf("b5", "v2", "b3", "v1"), visits.map { it.key })
        assertEquals(listOf(false, true, false, false), visits.map { it.isRevisit }) // 두 번째 경복궁만 재방문
        assertEquals(listOf(true, false, true, false), visits.map { it.isUserQuestBonus })
    }

    @Test
    fun responsesFromAServerWithoutUserQuestIdStillDecode() {
        // 같이 퀘스트가 없는 서버(지금 GitHub 서버)는 userQuestId 키가 아예 없음
        val old = """{"success":true,"code":"COMMON200","message":"요청에 성공했습니다.","data":{"histories":[{"historyId":10,"type":"QUEST_COMPLETE","point":300,"completionId":4,"placeId":5,"placeName":"경복궁","category":"HERITAGE","createdAt":"2026-12-02T10:00:00"}],"nextCursor":null,"hasNext":false}}"""
        val item = Network.json.decodeFromString<ApiResponse<PointHistoryPage>>(old).data!!.histories.single()
        assertNull(item.userQuestId)
        assertEquals(4L, item.completionId)
        assertEquals(5L, item.placeId)
    }
}
