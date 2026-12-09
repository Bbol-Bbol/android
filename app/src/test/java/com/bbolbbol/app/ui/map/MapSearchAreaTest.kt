package com.bbolbbol.app.ui.map

import com.bbolbbol.app.ui.home.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapSearchAreaTest {
    // 경복궁 근처. 위도 0.001도 ≈ 111m, 경도 0.001도 ≈ 88m
    private val center = GeoPoint(37.5796, 126.9770)

    private fun areaAround(c: GeoPoint, dLat: Double, dLng: Double) =
        VisibleArea(c.lat - dLat, c.lat + dLat, c.lng - dLng, c.lng + dLng)

    // 화면 네 모서리를 돌려 받아도(지도 회전) 모두 담는 사각형을 만듦
    @Test
    fun buildsAreaFromCornersInAnyOrder() {
        val area = VisibleArea.of(
            listOf(GeoPoint(37.581, 126.975), GeoPoint(37.578, 126.979), GeoPoint(37.582, 126.976), GeoPoint(37.577, 126.978)),
        )
        assertEquals(VisibleArea(37.577, 37.582, 126.975, 126.979), area)
    }

    // 화면 안 장소만 남기고, 원의 가장자리(화면 밖) 장소는 뺌. 경계 위는 화면 안으로 봄
    @Test
    fun containsOnlyPointsOnScreen() {
        val area = areaAround(center, 0.005, 0.003)
        assertTrue(area.contains(center))
        assertTrue(area.contains(GeoPoint(center.lat + 0.005, center.lng - 0.003))) // 모서리
        assertFalse(area.contains(GeoPoint(center.lat + 0.006, center.lng))) // 위로 벗어남
        assertFalse(area.contains(GeoPoint(center.lat, center.lng + 0.004))) // 옆으로 벗어남
    }

    // 반경은 가운데에서 가장 먼 모서리까지라서 화면 전체를 덮음. 고정 2km가 아니라 확대 정도를 따라감
    @Test
    fun radiusCoversWholeScreenAndFollowsZoom() {
        val zoomedIn = areaAround(center, 0.002, 0.001) // 대략 440m × 180m 화면
        val radius = searchRadiusFor(center, zoomedIn)!!
        zoomedIn.corners.forEach { assertTrue(distanceToCorner(it) <= radius) }
        assertTrue(radius in 200..300) // 반 대각선 ≈ 240m

        val zoomedOut = areaAround(center, 0.012, 0.008)
        assertTrue(searchRadiusFor(center, zoomedOut)!! > radius)
    }

    // 아주 크게 확대해도 최소 반경(100m)보다 좁게 찾지 않음
    @Test
    fun radiusHasFloor() {
        assertEquals(100, searchRadiusFor(center, areaAround(center, 0.0001, 0.0001)))
    }

    // 서버 최대(5km)를 넘을 만큼 축소했으면 찾지 않음(null → 확대해 달라고 안내)
    @Test
    fun tooZoomedOutReturnsNull() {
        assertNotNull(searchRadiusFor(center, areaAround(center, 0.03, 0.03))) // 반 대각선 ≈ 4.2km
        assertNull(searchRadiusFor(center, areaAround(center, 0.04, 0.04))) // 반 대각선 ≈ 5.6km
    }

    private fun distanceToCorner(corner: GeoPoint) = com.bbolbbol.app.ui.home.distanceMeters(center, corner)
}
