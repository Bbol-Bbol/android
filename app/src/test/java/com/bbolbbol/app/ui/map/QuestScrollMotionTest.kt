package com.bbolbbol.app.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 두루마리 의뢰서가 화면 가운데에서 펼쳐지고 감기는 계산을 확인함 (QuestScroll.kt의 paperSpan, dragRoll, rolledNow, scrollDragLimit, closesOnRelease).
 * 보이는 종이 범위 = 가운데 ± (높이 × 펼쳐진 정도 × (1 − 감은 정도)) / 2. 위 막대는 그 범위의 위 끝을, 아래 막대는 아래 끝을 따라감.
 * 다 펼쳐진 윗막대의 자리(scrollRodTop)도 여기서 봄: 의뢰서가 뜰 때 그 장소의 핀을 올려 둘 틈의 아래 끝 (그 뒤의 계산은 ScrollPinLiftTest)
 */
class QuestScrollMotionTest {
    private val height = 800f // 다 펼쳐진 종이 높이(px)
    private val eps = 0.001f

    /** 위 막대가 다 펼쳐진 자리에서 내려온 거리 (QuestScrollSheet의 위 막대 translationY) */
    private fun topRodDown(span: PaperSpan) = span.top

    /** 아래 막대가 다 펼쳐진 자리에서 올라온 거리 (QuestScrollSheet의 아래 막대 translationY의 크기) */
    private fun bottomRodUp(span: PaperSpan) = height - span.bottom

    @Test
    fun thePaperUnrollsFromTheCentreBothWays() {
        // 말려 있음: 보이는 종이가 없고 두 막대가 가운데에서 맞붙음
        assertEquals(PaperSpan(400f, 400f), paperSpan(height, unroll = 0f, rolled = 0f))
        // 절반 펼쳐짐: 가운데에서 위아래로 200px씩
        assertEquals(PaperSpan(200f, 600f), paperSpan(height, unroll = 0.5f, rolled = 0f))
        // 다 펼쳐짐: 종이 전체가 보이고 두 막대는 제자리
        assertEquals(PaperSpan(0f, 800f), paperSpan(height, unroll = 1f, rolled = 0f))
        // 끝의 작은 튕김(0.97): 위아래가 같은 만큼 살짝 되감김
        val bounce = paperSpan(height, unroll = 0.97f, rolled = 0f)
        assertEquals(12f, bounce.top, eps)
        assertEquals(788f, bounce.bottom, eps)
    }

    @Test
    fun theTwoRodsAlwaysMoveTheSameDistance() {
        for (unroll in listOf(0f, 0.1f, 0.5f, 0.97f, 1f)) {
            for (rolled in listOf(0f, 0.3f, 0.5f, 1f)) {
                val span = paperSpan(height, unroll, rolled)
                assertEquals(topRodDown(span), bottomRodUp(span), eps) // 위 막대가 내려온 만큼 아래 막대가 올라옴
                assertEquals(height / 2f, (span.top + span.bottom) / 2f, eps) // 보이는 범위의 가운데는 늘 종이의 가운데
                assertTrue(span.top <= span.bottom) // 위아래가 뒤집히지 않음
                assertTrue(span.top >= 0f && span.bottom <= height) // 종이 밖으로 나가지 않음
            }
        }
    }

    @Test
    fun rollingClosesTowardsTheCentre() {
        // 다 펼쳐진 종이를 감음: 절반 감으면 가운데 절반만 남고, 다 감으면 두 막대가 가운데에서 맞붙음
        assertEquals(PaperSpan(200f, 600f), paperSpan(height, unroll = 1f, rolled = 0.5f))
        assertEquals(PaperSpan(400f, 400f), paperSpan(height, unroll = 1f, rolled = 1f))
        // 펼치던 중에 닫음(절반 펼쳐진 데서 절반 감음): 보이던 길이의 절반
        assertEquals(PaperSpan(300f, 500f), paperSpan(height, unroll = 0.5f, rolled = 0.5f))
        // 0~1을 벗어난 값은 잘림: 종이가 내용보다 길어지거나 위아래가 뒤집히지 않음
        assertEquals(PaperSpan(0f, 800f), paperSpan(height, unroll = 1.2f, rolled = -0.5f))
        assertEquals(PaperSpan(400f, 400f), paperSpan(height, unroll = 1f, rolled = 1.5f))
        assertEquals(PaperSpan(400f, 400f), paperSpan(height, unroll = -1f, rolled = 0f))
        // 높이를 아직 못 쟀으면(0) 범위도 없음
        assertEquals(PaperSpan(0f, 0f), paperSpan(0f, unroll = 1f, rolled = 0f))
    }

    @Test
    fun theTopRodFollowsTheFinger() {
        // 다 펼쳐진 종이를 끌어 내림: 위 막대가 끈 거리만큼 그대로 내려오고, 아래 막대가 같은 만큼 올라옴
        for (drag in listOf(0f, 1f, 120f, 250f, 400f)) {
            val span = paperSpan(height, unroll = 1f, rolled = dragRoll(drag, height, unroll = 1f))
            assertEquals(drag, topRodDown(span), eps)
            assertEquals(drag, bottomRodUp(span), eps)
        }
        // 4분의 1을 끌면 절반 감김. 종이 길이의 절반을 끌면 두 막대가 가운데에서 만나 다 감기고, 더 끌어도 그대로
        assertEquals(0.5f, dragRoll(200f, height, unroll = 1f), eps)
        assertEquals(1f, dragRoll(400f, height, unroll = 1f), eps)
        assertEquals(1f, dragRoll(650f, height, unroll = 1f), eps)
        assertEquals(PaperSpan(400f, 400f), paperSpan(height, 1f, dragRoll(650f, height, 1f)))
        // 끌지 않았거나 위로 끈 값(음수)은 0
        assertEquals(0f, dragRoll(0f, height, unroll = 1f), eps)
        assertEquals(0f, dragRoll(-30f, height, unroll = 1f), eps)
    }

    @Test
    fun draggingAHalfUnrolledPaperAlsoFollowsTheFinger() {
        // 펼쳐지는 도중(절반)에 끎: 위 막대는 그때 있던 자리(200px)에서 끈 만큼 더 내려오고 아래 막대는 같은 만큼 올라옴
        val before = paperSpan(height, unroll = 0.5f, rolled = 0f)
        val dragged = paperSpan(height, unroll = 0.5f, rolled = dragRoll(100f, height, unroll = 0.5f))
        assertEquals(before.top + 100f, dragged.top, eps)
        assertEquals(before.bottom - 100f, dragged.bottom, eps)
        // 보이는 길이의 절반(200px)을 끌면 다 감김
        assertEquals(1f, dragRoll(200f, height, unroll = 0.5f), eps)
        // 아직 펼쳐지지 않았거나 높이를 못 쟀으면 감을 것이 없음 (0으로 나누지 않음)
        assertEquals(0f, dragRoll(100f, height, unroll = 0f), eps)
        assertEquals(0f, dragRoll(100f, 0f, unroll = 1f), eps)
    }

    @Test
    fun closingContinuesFromWhereTheFingerLeftThePaper() {
        // 닫히는 중이 아니면 손가락으로 끈 만큼
        assertEquals(0.4f, rolledNow(closing = false, closeRoll = 0f, dragged = 0.4f), eps)
        assertEquals(0.4f, rolledNow(closing = false, closeRoll = 0.9f, dragged = 0.4f), eps)
        // 닫기가 시작된 첫 프레임: 애니메이션 값이 아직 0이어도 끈 만큼은 감겨 있음 → 종이가 다 펼쳐진 모양으로 번쩍이지 않음
        assertEquals(0.4f, rolledNow(closing = true, closeRoll = 0f, dragged = 0.4f), eps)
        val firstFrame = paperSpan(height, 1f, rolledNow(closing = true, closeRoll = 0f, dragged = dragRoll(160f, height, 1f)))
        assertEquals(160f, firstFrame.top, eps) // 손을 뗀 자리 그대로
        assertEquals(640f, firstFrame.bottom, eps)
        // 그 뒤로는 애니메이션 값이 끈 자리에서 이어서 1까지 감음
        assertEquals(0.7f, rolledNow(closing = true, closeRoll = 0.7f, dragged = 0.4f), eps)
        assertEquals(1f, rolledNow(closing = true, closeRoll = 1f, dragged = 0.4f), eps)
        // 덮개나 뒤로 가기로 닫음(끌지 않음): 애니메이션 값 그대로 0 → 1, 끝나면 두 막대가 가운데에서 맞붙음
        assertEquals(0f, rolledNow(closing = true, closeRoll = 0f, dragged = 0f), eps)
        assertEquals(PaperSpan(400f, 400f), paperSpan(height, 1f, rolledNow(closing = true, closeRoll = 1f, dragged = 0f)))
    }

    @Test
    fun theDragStopsJustPastWhereTheRodsMeetAndClosesWhenFarEnough() {
        val dismiss = 315f // 120dp (화면 배율 2.625)
        // 끌 수 있는 거리는 칸 높이의 절반: 두 막대가 만나는 곳(종이 길이의 절반)을 조금 지난 데까지
        assertEquals(550f, scrollDragLimit(1100), eps)
        assertEquals(0f, scrollDragLimit(0), eps)
        val limit = scrollDragLimit(1100)
        // 조금만 끌다 놓음: 다시 펼쳐짐. 딱 120dp까지도 안 닫힘
        assertFalse(closesOnRelease(dragY = 100f, velocityY = 0f, dismissDistance = dismiss, dragLimit = limit))
        assertFalse(closesOnRelease(dragY = 315f, velocityY = 0f, dismissDistance = dismiss, dragLimit = limit))
        // 120dp를 넘게 끌었거나, 조금 끌었어도 빠르게 아래로 튕겼으면 닫힘. 위로 튕긴 것은 아님
        assertTrue(closesOnRelease(dragY = 316f, velocityY = 0f, dismissDistance = dismiss, dragLimit = limit))
        assertTrue(closesOnRelease(dragY = 20f, velocityY = 4000f, dismissDistance = dismiss, dragLimit = limit))
        assertFalse(closesOnRelease(dragY = 20f, velocityY = -4000f, dismissDistance = dismiss, dragLimit = limit))
        // 짧은 두루마리(오류 글만 있음): 끝까지 끌어도 120dp가 안 되지만, 끝까지 끌었으면 닫힘
        val short = scrollDragLimit(500) // 250px < 315px
        assertFalse(closesOnRelease(dragY = 249f, velocityY = 0f, dismissDistance = dismiss, dragLimit = short))
        assertTrue(closesOnRelease(dragY = 250f, velocityY = 0f, dismissDistance = dismiss, dragLimit = short))
        // 높이를 아직 못 쟀으면(끝 = 0) 끌지도 않은 것을 닫지 않음
        assertFalse(closesOnRelease(dragY = 0f, velocityY = 0f, dismissDistance = dismiss, dragLimit = scrollDragLimit(0)))
    }

    @Test
    fun theTopRodOfTheUnrolledScrollSitsBelowTheCentredPanelsTopEdge() {
        val edge = 32f // 칸의 위 끝에서 윗막대까지의 여백 16dp (화면 배율 2)
        // 칸은 지도 화면의 세로 가운데: 화면 1328px에 칸 1052px이면 칸의 위 끝이 138px, 윗막대의 위 끝은 그 아래 32px
        assertEquals(170f, scrollRodTop(rootHeight = 1328, panelHeight = 1052, edge = edge), eps)
        // 남는 높이가 홀수여도 절반 그대로 (반올림하지 않음)
        assertEquals(170.5f, scrollRodTop(rootHeight = 1329, panelHeight = 1052, edge = edge), eps)
        // 짧은 두루마리(오류 글만)는 윗막대가 한가운데 가까이로 내려옴 → 그 위의 틈이 넓어짐
        assertEquals(446f, scrollRodTop(rootHeight = 1328, panelHeight = 500, edge = edge), eps)
        // 내용이 화면보다 길면 칸이 화면 높이와 같아서 여백만 남음 (윗막대가 화면 맨 위에 붙음)
        assertEquals(edge, scrollRodTop(rootHeight = 1328, panelHeight = 1328, edge = edge), eps)
    }
}
