package com.bbolbbol.app.ui.mypage

import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.course.courseProgress
import com.bbolbbol.app.ui.title.earnedTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 마이페이지 내 칭호 카드(MyPageTitleCard.kt)의 맨 아래 한 줄. 칭호 규칙과 문구는 ui/title/MyTitlesTest */
class MyPageTitleCardTest {
    private val oneCafe = listOf(CompletionLogItem(completionId = 1, placeId = 101, category = "CAFE", completedAt = "2026-12-01T14:00:00"))

    // 활동 일지를 받았으면 다음 칭호를 알려 줌
    @Test
    fun showsTheNextTitleOnceLoaded() {
        assertEquals("다음 칭호까지: 카페 2곳 더", titleCardText(earnedTitles(oneCafe, courseProgress = null), loaded = true, failed = false))
    }

    // 받는 중(아직 못 받음)에는 확인하는 중, 요청이 실패했으면 실패 안내
    @Test
    fun loadingAndFailure() {
        val unknown = earnedTitles(log = null, courseProgress = null)
        assertEquals("칭호를 확인하는 중…", titleCardText(unknown, loaded = false, failed = false))
        assertEquals("칭호를 불러오지 못했어요. 마이 탭에 다시 들어와 주세요", titleCardText(unknown, loaded = false, failed = true))
    }

    // "받은 칭호 n/4"는 네 칭호를 모두 알 때만: 코스 진행률을 받기 전이나 못 받았을 때는 숨김 (1/4였다가 2/4로 바뀌지 않게)
    @Test
    fun earnedCountOnlyWhenEveryTitleIsKnown() {
        val threeCafes = (1..3L).map { CompletionLogItem(completionId = it, placeId = 100 + it, category = "CAFE", completedAt = "2026-12-01T14:00:00") }
        val noStops = courseProgress(PALACE_TOUR, emptyList()) // 진행률은 받았고 가 본 궁이 없음
        assertEquals("받은 칭호 1/4", titleCountText(earnedTitles(threeCafes, noStops)))
        assertEquals("받은 칭호 0/4", titleCountText(earnedTitles(emptyList(), noStops)))
        assertNull(titleCountText(earnedTitles(threeCafes, courseProgress = null))) // 코스 진행률을 받는 중
        assertNull(titleCountText(earnedTitles(threeCafes, courseProgress = null, courseFailed = true)))
        assertNull(titleCountText(earnedTitles(log = null, courseProgress = noStops))) // 활동 일지를 받는 중
    }

    // 다시 받는 중에는 전에 받은 일지로 그대로 보여 줌 (실패 표시는 새로 받기 시작할 때 지워짐)
    @Test
    fun keepsShowingTheLoadedLog() {
        assertEquals("다음 칭호까지: 카페 2곳 더", titleCardText(earnedTitles(oneCafe, courseProgress = null), loaded = true, failed = true))
    }
}
