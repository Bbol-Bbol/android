package com.bbolbbol.app.ui.map

import com.bbolbbol.app.ui.home.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationNoticeTest {
    // 여러 조건이 겹치면 사용자가 먼저 해결해야 하는 것부터 안내함: 권한 > 정확한 위치 > GPS
    @Test
    fun showsMostUrgentNoticeFirst() {
        assertEquals("위치 권한이 없어서 종로구를 둘러보고 있어요.", locationNotice(coarse = false, fine = false, gpsOn = false))
        assertEquals("대략적인 위치만 허용돼 있어요. 도착 인증을 하려면 정확한 위치가 필요해요.", locationNotice(coarse = true, fine = false, gpsOn = false))
        assertEquals("기기의 위치(GPS)가 꺼져 있어요. 켜면 내 위치를 볼 수 있어요.", locationNotice(coarse = true, fine = true, gpsOn = false))
        // 종로구 밖에 있어도 따로 안내하지 않음 (지도는 내 위치를 그대로 보여줌)
        assertNull(locationNotice(coarse = true, fine = true, gpsOn = true))
    }

    // [이 지역 재검색]은 검색한 자리에서 200m 넘게 옮겼을 때만 보임
    @Test
    fun showsResearchOnlyAfterMovingAway() {
        val searched = GeoPoint(37.5796, 126.9770)
        assertFalse(needsResearch(searched, searched))
        assertFalse(needsResearch(searched, GeoPoint(37.5810, 126.9770))) // 북쪽으로 약 156m
        assertTrue(needsResearch(searched, GeoPoint(37.5820, 126.9770))) // 북쪽으로 약 267m
    }
}
