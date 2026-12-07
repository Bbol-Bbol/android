package com.bbolbbol.app.ui.share

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ShareCardTest {
    @Test
    fun dateOnCardIsMonthAndDay() {
        assertEquals("12월 6일", shareCardDate("2026-12-06T14:20:00"))
        assertEquals("1월 15일", shareCardDate(LocalDate.of(2027, 1, 15)))
        assertEquals("12월 6일", shareCardDate("2026-12-06")) // 시각 없이 날짜만 와도 됨
    }

    @Test
    fun unreadableDateLeavesTheDateOut() {
        assertEquals("", shareCardDate(""))
        assertEquals("", shareCardDate("어제"))
    }
}
