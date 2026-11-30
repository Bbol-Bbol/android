package com.bbolbbol.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIconTest {
    @Test
    fun stageGoesUpEveryTwoDaysAndStopsAtLast() {
        val day = 24 * 60 * 60 * 1000L
        assertEquals(0, AppIcon.iconStage(2 * day - 1))
        assertEquals(1, AppIcon.iconStage(2 * day))
        assertEquals(4, AppIcon.iconStage(30 * day)) // 마지막 단계에서 멈춤
        assertEquals(0, AppIcon.iconStage(-day)) // 기기 시계를 뒤로 돌린 경우
    }
}
