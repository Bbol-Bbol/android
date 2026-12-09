package com.bbolbbol.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** 진행 중인 퀘스트 저장소(QuestStore.kt): 저장해 둔 값을 읽기, 기간이 끝난 행사 퀘스트 빼기 */
class QuestStoreTest {
    private val today = LocalDate.parse("2026-12-20")

    private fun quest(id: Long, until: String?) =
        AcceptedQuest(id, "장소$id", 37.57, 126.98, radius = 300, expectedPoint = 500, category = "EVENT", availableUntil = until)

    @Test
    fun eventQuestsPastTheirEndDateAreDropped() {
        val yesterday = quest(1, "2026-12-19")
        val lastDay = quest(2, "2026-12-20")
        val later = quest(3, "2026-12-31")
        val nextYear = quest(4, "2027-01-05")
        val lastYear = quest(5, "2025-12-31")
        // 종료일이 오늘보다 앞이면 빠지고, 종료일 당일(서버 규칙: 종료일 >= 오늘이면 열림)과 그 뒤는 남음. 순서는 그대로
        assertEquals(listOf(lastDay, later, nextYear), withoutExpired(listOf(yesterday, lastDay, later, nextYear, lastYear), today))
        // 날짜가 하루 넘어가면 어제까지였던 것이 빠짐
        assertEquals(listOf(later, nextYear), withoutExpired(listOf(lastDay, later, nextYear), today.plusDays(1)))
        assertEquals(emptyList<AcceptedQuest>(), withoutExpired(emptyList(), today))
    }

    @Test
    fun questsWithoutAReadableEndDateAreKept() {
        // 일반 장소(종료일 없음)와, 날짜로 읽을 수 없는 글자는 건드리지 않음
        val kept = listOf(
            quest(1, null),
            quest(2, ""),
            quest(3, "12/19"),
            quest(4, "2026-12-19T23:59:59"),
            quest(5, "2026-02-30"), // 없는 날
            quest(6, "어제"),
        )
        assertEquals(kept, withoutExpired(kept, today))
    }

    @Test
    fun savedQuestsFromOlderAppVersionsAreStillRead() {
        // 맨 처음 모양(category도 없음), category만 있는 모양: 나중에 생긴 필드는 기본값으로 읽힘
        val oldest = """[{"placeId":1,"name":"경복궁","lat":37.5796,"lng":126.977,"radius":300,"expectedPoint":300}]"""
        assertEquals(listOf(AcceptedQuest(1, "경복궁", 37.5796, 126.977, radius = 300, expectedPoint = 300)), readAccepted(oldest))
        val old = """[{"placeId":1,"name":"경복궁","lat":37.5796,"lng":126.977,"radius":300,"expectedPoint":300,"category":"HERITAGE"}]"""
        val palace = readAccepted(old).single()
        assertEquals("HERITAGE", palace.category)
        assertNull(palace.availableUntil)
        // 종료일이 없는 옛 퀘스트는 날짜가 아무리 지나도 빠지지 않음
        assertEquals(listOf(palace), withoutExpired(readAccepted(old), LocalDate.parse("2030-01-01")))

        // 저장한 적이 없거나(null) 못 읽는 값이면 빈 목록으로 시작
        assertEquals(emptyList<AcceptedQuest>(), readAccepted(null))
        assertEquals(emptyList<AcceptedQuest>(), readAccepted("[]"))
        assertEquals(emptyList<AcceptedQuest>(), readAccepted("깨진 값"))
    }

    @Test
    fun endDateIsSavedAndExpiredQuestsAreDroppedWhenReadBack() {
        val palace = AcceptedQuest(1, "경복궁", 37.5796, 126.977, radius = 300, expectedPoint = 300, category = "HERITAGE")
        val ended = quest(2, "2026-12-19")
        val open = quest(3, "2026-12-25")
        // QuestStore가 저장하는 방식 그대로 글자로 바꿨다가 다시 읽음
        val saved = Network.json.encodeToString(listOf(palace, ended, open))
        assertEquals(listOf(palace, ended, open), readAccepted(saved))
        // 앱을 켤 때(QuestStore.init): 읽은 뒤 기간이 끝난 것만 빠짐
        assertEquals(listOf(palace, open), withoutExpired(readAccepted(saved), today))
        // 새 앱이 저장한 값(availableUntil 있음)도 종료일이 없는 퀘스트에는 그 키를 쓰지 않아서 전과 같은 모양
        assertEquals(
            """[{"placeId":1,"name":"경복궁","lat":37.5796,"lng":126.977,"radius":300,"expectedPoint":300,"category":"HERITAGE"}]""",
            Network.json.encodeToString(listOf(palace)),
        )
    }
}
