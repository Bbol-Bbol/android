package com.bbolbbol.app.ui.home

import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.RecommendedPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTest {
    @Test
    fun todoComesFirstAndDoneShowsTimeAndPoint() {
        val recommended = listOf(
            RecommendedPlace(2, "정독도서관", 37.58, 126.98, expectedPoint = 300, isCompleted = false, reason = "아직 안 가본 곳이에요"),
            // 오늘 이미 인증한 추천 장소는 아래 "인증 완료" 줄과 겹치므로 뺌
            RecommendedPlace(1, "경복궁", 37.57, 126.97, expectedPoint = 150, isCompleted = true, reason = "가까운 곳이에요"),
        )
        val done = listOf(
            CompletionLogItem(completionId = 9, placeId = 1, placeName = "경복궁", earnedPoint = 150, completedAt = "2026-11-29T20:30:12"),
        )
        assertEquals(
            listOf(
                HomeQuest(2, "정독도서관", "아직 안 가본 곳이에요", "300점", done = false),
                HomeQuest(1, "경복궁", "인증 완료 · 20:30", "+150점", done = true),
            ),
            homeQuests(recommended, done),
        )
    }
}
