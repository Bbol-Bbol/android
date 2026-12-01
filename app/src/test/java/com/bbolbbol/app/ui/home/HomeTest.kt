package com.bbolbbol.app.ui.home

import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.RecommendedPlace
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTest {
    @Test
    fun todoComesFirstAndDoneShowsTimeAndPoint() {
        val recommended = listOf(
            RecommendedPlace(2, "정독도서관", 37.58, 126.98, expectedPoint = 300, isCompleted = false, isHot = true, category = "LIBRARY"),
            // 오늘 이미 인증한 추천 장소는 아래 "인증 완료" 줄과 겹치므로 뺌
            RecommendedPlace(1, "경복궁", 37.57, 126.97, expectedPoint = 150, isCompleted = true, isHot = true, category = "HERITAGE"),
        )
        val done = listOf(
            CompletionLogItem(completionId = 9, placeId = 1, placeName = "경복궁", earnedPoint = 150, completedAt = "2026-11-29T20:30:12"),
        )
        assertEquals(
            listOf(
                // 추천 장소 줄은 설명 대신 꼬리표(뽈뽈 추천, 카테고리 이름)를 붙임
                HomeQuest(2, "정독도서관", sub = "", "300점", done = false, category = "도서관", hot = true),
                HomeQuest(1, "경복궁", "인증 완료 · 20:30", "+150점", done = true),
            ),
            homeQuests(recommended, done, categoryNames = mapOf("LIBRARY" to "도서관")),
        )
        // 카테고리 이름을 못 받았으면 카테고리 꼬리표만 뺌
        assertNull(homeQuests(recommended, done).first().category)
        // 수락해서 진행 중인 곳은 "진행 중인 퀘스트" 카드에 따로 보이므로 추천에서 뺌
        assertEquals(listOf(true), homeQuests(recommended, done, acceptedIds = listOf(2)).map { it.done })
    }

    @Test
    fun photoDeadlineIsOneHourAfterCheckIn() {
        val item = CompletionLogItem(completionId = 9, placeId = 1, completedAt = "2026-11-29T20:30:12")
        val now = LocalDateTime.parse("2026-11-29T21:00:00")
        assertEquals(LocalDateTime.parse("2026-11-29T21:30:12"), photoDeadline(item, now))
        assertNull(photoDeadline(item, now.plusHours(1))) // 마감이 지남
        assertNull(photoDeadline(item.copy(photoUrl = "/files/a.jpg"), now)) // 이미 올림
    }

    @Test
    fun photoBonusCountsDownAndDisappearsAtDeadline() {
        val deadline = LocalDateTime.parse("2026-11-29T21:30:12")
        val waiting = listOf(HomeQuest(1, "경복궁", sub = "", "+50점", done = false, deadline = deadline))
        assertEquals(
            listOf("30:12 안에 사진을 올리면 받아요"),
            photoBonusRows(waiting, LocalDateTime.parse("2026-11-29T21:00:00")).map { it.sub },
        )
        assertEquals("00:09", countdownText(deadline, deadline.minusSeconds(9)))
        assertEquals("60:00", countdownText(deadline, deadline.minusHours(1))) // 방금 인증함
        assertEquals(emptyList<HomeQuest>(), photoBonusRows(waiting, deadline)) // 마감이 되면 줄이 사라짐
    }

    @Test
    fun achievementLevelGoesUpAtEachGoal() {
        assertEquals(0, Achievement.POINT.level(999))
        assertEquals(1, Achievement.POINT.level(1_000))
        assertEquals("누적 3,000점 달성", Achievement.POINT.title(Achievement.POINT.level(4_999)))
        // 등수는 낮을수록 좋음
        assertEquals(0, Achievement.RANK.level(11))
        assertEquals("주간 랭킹 3위 안에 진입", Achievement.RANK.title(Achievement.RANK.level(2)))
    }
}
