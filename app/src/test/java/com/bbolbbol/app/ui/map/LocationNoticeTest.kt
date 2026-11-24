package com.bbolbbol.app.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocationNoticeTest {
    // 여러 조건이 겹치면 사용자가 먼저 해결해야 하는 것부터 안내함: 권한 > 정확한 위치 > GPS > 종로구 밖
    @Test
    fun showsMostUrgentNoticeFirst() {
        assertEquals("위치 권한이 없어서 종로구를 둘러보고 있어요.", locationNotice(coarse = false, fine = false, gpsOn = false, outside = false))
        assertEquals("대략적인 위치만 허용돼 있어요. 도착 인증을 하려면 정확한 위치가 필요해요.", locationNotice(coarse = true, fine = false, gpsOn = false, outside = true))
        assertEquals("기기의 위치(GPS)가 꺼져 있어요. 켜면 내 위치를 볼 수 있어요.", locationNotice(coarse = true, fine = true, gpsOn = false, outside = true))
        assertEquals("지금 종로구 밖에 계세요. 장소는 종로구에만 있어요.", locationNotice(coarse = true, fine = true, gpsOn = true, outside = true))
        assertNull(locationNotice(coarse = true, fine = true, gpsOn = true, outside = false))
    }
}
