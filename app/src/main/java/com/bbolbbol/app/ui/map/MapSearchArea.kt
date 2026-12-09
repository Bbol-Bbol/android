package com.bbolbbol.app.ui.map

import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.home.distanceMeters
import kotlin.math.ceil

/** 서버 주변 장소 조회(GET /places)가 받는 가장 큰 반경(m) */
internal const val MAX_SEARCH_RADIUS_M = 5000

/** 화면이 아주 작아도 이 반경(m)보다 좁게는 찾지 않음 (좌표 오차로 화면 가장자리 장소가 빠지지 않게) */
private const val MIN_SEARCH_RADIUS_M = 100

/**
 * 지금 화면에 보이는 지도 범위. 화면 네 모서리의 위경도로 만든 사각형.
 * [이 지역 재검색]은 이 범위 안 장소만 핀으로 보여줌
 */
internal data class VisibleArea(val minLat: Double, val maxLat: Double, val minLng: Double, val maxLng: Double) {
    fun contains(point: GeoPoint): Boolean = point.lat in minLat..maxLat && point.lng in minLng..maxLng

    val corners: List<GeoPoint>
        get() = listOf(GeoPoint(minLat, minLng), GeoPoint(minLat, maxLng), GeoPoint(maxLat, minLng), GeoPoint(maxLat, maxLng))

    companion object {
        /** 화면 모서리 좌표들로 사각형을 만듦. 지도를 돌려도(회전) 네 모서리를 모두 담음 */
        fun of(corners: List<GeoPoint>): VisibleArea = VisibleArea(
            minLat = corners.minOf { it.lat }, maxLat = corners.maxOf { it.lat },
            minLng = corners.minOf { it.lng }, maxLng = corners.maxOf { it.lng },
        )
    }
}

/**
 * 지도 한가운데(center)에서 화면 범위(area)를 모두 덮는 검색 반경(m). 가장 먼 모서리까지의 거리.
 * 서버가 받는 반경(MAX_SEARCH_RADIUS_M)을 넘을 만큼 지도를 축소했으면 null (확대해 달라고 안내)
 */
internal fun searchRadiusFor(center: GeoPoint, area: VisibleArea): Int? {
    val farthest = area.corners.maxOf { distanceMeters(center, it) }
    val radius = ceil(farthest).toInt().coerceAtLeast(MIN_SEARCH_RADIUS_M)
    return if (radius > MAX_SEARCH_RADIUS_M) null else radius
}
