package com.bbolbbol.app.ui.guide

import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.map.IN_PROGRESS_PIN_HEIGHT_DP
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestGuideTest {
    // ---------------- 여는 방식 ----------------

    // 길잡이는 진행 중인 퀘스트에만 엶. 그사이 포기했거나 완료해서 진행 중이 아니면 상세 시트로
    @Test
    fun guideOpensOnlyForQuestsInProgress() {
        assertEquals(PlaceOpen.GUIDE, resolvePlaceOpen(PlaceOpen.GUIDE, placeId = 1, acceptedIds = listOf(1L, 2L)))
        assertEquals(PlaceOpen.DETAIL, resolvePlaceOpen(PlaceOpen.GUIDE, placeId = 3, acceptedIds = listOf(1L, 2L)))
        assertEquals(PlaceOpen.DETAIL, resolvePlaceOpen(PlaceOpen.GUIDE, placeId = 1, acceptedIds = emptyList()))
    }

    // 상세 시트와 [도착 완료]는 진행 중이든 아니든 받은 그대로 엶
    @Test
    fun detailAndCompleteStayAsRequested() {
        assertEquals(PlaceOpen.DETAIL, resolvePlaceOpen(PlaceOpen.DETAIL, placeId = 1, acceptedIds = listOf(1L)))
        assertEquals(PlaceOpen.DETAIL, resolvePlaceOpen(PlaceOpen.DETAIL, placeId = 1, acceptedIds = emptyList()))
        assertEquals(PlaceOpen.COMPLETE, resolvePlaceOpen(PlaceOpen.COMPLETE, placeId = 1, acceptedIds = listOf(1L)))
        assertEquals(PlaceOpen.COMPLETE, resolvePlaceOpen(PlaceOpen.COMPLETE, placeId = 1, acceptedIds = emptyList()))
    }

    // ---------------- 닫는 규칙 ----------------

    // 길잡이 장소가 진행 중에서 빠지면(포기, 도착 인증 성공, 다른 기기에서 완료) 닫음
    @Test
    fun guideClosesWhenQuestLeavesProgress() {
        assertFalse(shouldCloseGuide(guiding = 1, acceptedIds = listOf(1L, 2L)))
        assertTrue(shouldCloseGuide(guiding = 1, acceptedIds = listOf(2L)))
        assertTrue(shouldCloseGuide(guiding = 1, acceptedIds = emptyList()))
        // 길잡이가 없으면 닫을 것도 없음
        assertFalse(shouldCloseGuide(guiding = null, acceptedIds = emptyList()))
        assertFalse(shouldCloseGuide(guiding = null, acceptedIds = listOf(1L)))
    }

    // ---------------- 지도 맞추기 ----------------

    // 길잡이를 열면 한 번 맞추고, 내 위치를 몰라 장소로만 옮겼으면 위치를 처음 알 때 한 번 더 맞춤. 그 뒤로는 안 맞춤
    @Test
    fun fitsOnceAndAgainWhenLocationFirstKnown() {
        assertTrue(shouldFitGuide(GuideCamera.PENDING, locationKnown = true))
        assertTrue(shouldFitGuide(GuideCamera.PENDING, locationKnown = false))
        assertFalse(shouldFitGuide(GuideCamera.PLACE_ONLY, locationKnown = false))
        assertTrue(shouldFitGuide(GuideCamera.PLACE_ONLY, locationKnown = true))
        assertFalse(shouldFitGuide(GuideCamera.DONE, locationKnown = true))
        assertFalse(shouldFitGuide(GuideCamera.DONE, locationKnown = false))

        assertEquals(GuideCamera.DONE, guideCameraAfterFit(withLocation = true))
        assertEquals(GuideCamera.PLACE_ONLY, guideCameraAfterFit(withLocation = false))
    }

    private val cityHall = GeoPoint(37.5663, 126.9779) // 서울시청
    private val palace = GeoPoint(37.5796, 126.9770) // 경복궁. 시청에서 거의 정북으로 약 1.5km
    private val station = GeoPoint(37.5547, 126.9707) // 서울역
    private val tower = GeoPoint(37.5512, 126.9882) // N서울타워. 서울역에서 거의 정동으로 약 1.6km

    // 1080 x 1920 화면. 위 300px(카테고리 줄), 아래 1100px(버튼 줄 + 길잡이 카드), 양옆 144px이 가려짐
    private val width = 1080
    private val height = 1920
    private val insets = ScreenInsets(left = 144, top = 300, right = 144, bottom = 1100)

    /** 네모를 화면에 꽉 채웠을 때 그 점이 놓이는 화면 좌표(px). 왼쪽 위가 (0, 0) */
    private fun GeoBox.screenX(point: GeoPoint): Double = (point.lng - west) / (east - west) * width
    private fun GeoBox.screenY(point: GeoPoint): Double = (north - point.lat) / (north - south) * height

    // 남북으로 떨어진 두 점: 위쪽 줄 바로 아래와 길잡이 카드 바로 위에 하나씩, 좌우로는 가운데 근처
    @Test
    fun northSouthPairFillsTheGapBetweenTopRowAndCard() {
        val box = guideCameraBox(cityHall, palace, width, height, insets, minMetersPerPx = 0.1)!!
        assertEquals(300.0, box.screenY(palace), 0.5) // 북쪽 점이 위
        assertEquals(820.0, box.screenY(cityHall), 0.5) // 1920 - 1100
        listOf(cityHall, palace).forEach { assertTrue(box.screenX(it) in 144.0..936.0) }
        // 두 점의 가운데가 가려지지 않는 자리의 한가운데
        val mid = GeoPoint((cityHall.lat + palace.lat) / 2, (cityHall.lng + palace.lng) / 2)
        assertEquals(540.0, box.screenX(mid), 0.5)
        assertEquals(560.0, box.screenY(mid), 0.5)
        // 점을 넘겨준 순서는 상관없음
        assertEquals(box, guideCameraBox(palace, cityHall, width, height, insets, minMetersPerPx = 0.1))
    }

    // 동서로 떨어진 두 점: 양옆 여백에 맞춰지고, 위아래로는 가려지지 않는 자리 안
    @Test
    fun eastWestPairFitsBetweenSideMargins() {
        val box = guideCameraBox(station, tower, width, height, insets, minMetersPerPx = 0.1)!!
        assertEquals(144.0, box.screenX(station), 0.5)
        assertEquals(936.0, box.screenX(tower), 0.5)
        listOf(station, tower).forEach { assertTrue(box.screenY(it) in 300.0..820.0) }
    }

    // 네모의 가로세로 비율(m)은 화면과 같음. 그래야 화면에 맞췄을 때 확대 정도와 가운데가 한 가지로 정해짐
    @Test
    fun boxHasTheSameAspectRatioAsTheScreen() {
        val box = guideCameraBox(station, tower, width, height, insets, minMetersPerPx = 0.1)!!
        val widthMeters = (box.east - box.west) * cos(Math.toRadians(box.center.lat))
        val heightMeters = box.north - box.south
        assertEquals(width.toDouble() / height, widthMeters / heightMeters, 0.001)
    }

    // 두 점이 붙어 있어도(도착 직전) 정해 둔 것보다 더 확대하지 않음. 장소 하나만 보여줄 때도 같은 계산을 씀
    @Test
    fun doesNotZoomInPastTheLimit() {
        val near = GeoPoint(palace.lat + 0.0001, palace.lng) // 약 11m 북쪽
        val box = guideCameraBox(palace, near, width, height, insets, minMetersPerPx = 0.5)!!
        // 화면 세로 1920px가 960m (1px = 0.5m). 위도 1도는 111,320m
        assertEquals(960.0, (box.north - box.south) * 111_320, 0.01)

        val single = guideCameraBox(palace, palace, width, height, insets, minMetersPerPx = 0.5)!!
        assertEquals(960.0, (single.north - single.south) * 111_320, 0.01)
        assertEquals(540.0, single.screenX(palace), 0.5)
        assertEquals(560.0, single.screenY(palace), 0.5)
    }

    // 가려지는 부분이 화면보다 커도, 화면의 1/4은 남게 같은 비율로 줄여서 두 점이 화면 안에 들어옴
    @Test
    fun shrinksInsetsThatCoverMostOfTheScreen() {
        val huge = ScreenInsets(left = 0, top = 800, right = 0, bottom = 1400) // 합 2200 > 1920
        val box = guideCameraBox(cityHall, palace, width, height, huge, minMetersPerPx = 0.1)!!
        // 위아래 합을 1920의 3/4(1440)으로 줄임: 위 800 → 523.6, 아래 1400 → 916.4
        assertEquals(523.6, box.screenY(palace), 0.5)
        assertEquals(1003.6, box.screenY(cityHall), 0.5)
    }

    // 위쪽 여백은 진행 중 핀 그림("!" 말풍선까지 약 74dp)보다 커서, 장소가 맨 위에 와도 핀이 카테고리 버튼 줄에 가리지 않음
    @Test
    fun theTopMarginKeepsTheWholeInProgressPinBelowTheTopRow() {
        val density = 3f
        // 위쪽 줄 240px(80dp), 아래쪽(버튼 줄 + 길잡이 카드) 700px
        val layout = GuideLayout().apply { width = this@QuestGuideTest.width; height = this@QuestGuideTest.height; top = 240; bottom = 700 }
        val pinHeight = IN_PROGRESS_PIN_HEIGHT_DP * density // 지도에 그려지는 진행 중 핀 그림의 높이(px). 뾰족한 끝이 장소 좌표, 그림은 그 위로
        val margins = guideInsets(layout, density)
        // 위 = 가려지는 240 + 올림(80.58dp x 3 = 241.74) 242, 아래 = 700 + 24dp, 양옆 = 48dp
        assertEquals(ScreenInsets(left = 144, top = 482, right = 144, bottom = 772), margins)
        assertTrue(margins.top - layout.top >= pinHeight)
        // 말풍선이 생기기 전의 여백(56dp)으로는 핀 위쪽이 가렸음
        assertTrue(56 * density < pinHeight)
        // 북쪽에 있는 장소가 가장 위에 오는 경우: 핀의 맨 위(말풍선)가 위쪽 줄보다 아래
        val box = guideCameraBox(cityHall, palace, width, height, margins, minMetersPerPx = 0.1)!!
        assertEquals(482.0, box.screenY(palace), 0.5)
        assertTrue(box.screenY(palace) - pinHeight >= layout.top)
        // 화면 밀도가 달라도 (2.625 = 흔한 FHD+ 휴대폰)
        val other = guideInsets(layout, 2.625f)
        assertTrue(other.top - layout.top >= IN_PROGRESS_PIN_HEIGHT_DP * 2.625f)
    }

    // 화면 크기를 아직 모르면 계산하지 않음 (지도는 장소로만 옮김)
    @Test
    fun noBoxWithoutScreenSize() {
        assertNull(guideCameraBox(cityHall, palace, 0, 0, insets, minMetersPerPx = 0.1))
        assertNull(guideCameraBox(cityHall, palace, width, 0, insets, minMetersPerPx = 0.1))
    }

    // 내 위치가 너무 멀면(해외·에뮬레이터 기본 위치) 지도에 같이 넣지 않고 장소로만 맞춤
    @Test
    fun farLocationIsLeftOut() {
        assertEquals(cityHall, guideFitPoint(cityHall, palace))
        assertNull(guideFitPoint(null, palace))
        assertNull(guideFitPoint(GeoPoint(37.77, -122.42), palace)) // 샌프란시스코
        assertNull(guideFitPoint(GeoPoint(35.18, 129.08), palace)) // 부산 (약 320km)
    }

    // 서쪽 경도(음수)에서도 네모가 두 점을 감싸고 위경도 범위 안에 있음
    @Test
    fun boxWorksOnWesternLongitudes() {
        val a = GeoPoint(40.70, -74.01)
        val b = GeoPoint(40.72, -73.99)
        val box = guideCameraBox(a, b, width, height, insets, minMetersPerPx = 0.1)!!
        assertTrue(box.west < -74.01 && box.east > -73.99)
        assertTrue(box.south < 40.70 && box.north > 40.72)
        assertTrue(box.west >= -180 && box.east <= 180 && box.south >= -90 && box.north <= 90)
    }

    // 길잡이 중에는 그 장소의 핀만 그림. 길잡이가 없으면 그대로
    @Test
    fun onlyGuidedPlaceIsDrawn() {
        val ids = listOf(1L, 2L, 3L)
        assertEquals(ids, onlyGuided(ids, null) { it })
        assertEquals(listOf(2L), onlyGuided(ids, 2L) { it })
        assertEquals(emptyList<Long>(), onlyGuided(ids, 9L) { it })
    }

    // 홈 줄 밀어서 포기: 줄 폭의 40% 넘게 끌어야 확인 창. 살짝 밀거나 오른쪽으로 민 것, 폭을 모를 때는 안 뜸
    @Test
    fun swipedToGiveUp_needsFortyPercentOfRowWidth() {
        assertFalse(swipedToGiveUp(-100f, 1000))
        assertFalse(swipedToGiveUp(-399f, 1000))
        assertTrue(swipedToGiveUp(-400f, 1000))
        assertTrue(swipedToGiveUp(-1000f, 1000))
        assertFalse(swipedToGiveUp(500f, 1000))
        assertFalse(swipedToGiveUp(-500f, 0))
    }

    // 다른 장소를 열면 길잡이를 닫고, 길잡이 장소 자신을 열 때만 남김
    @Test
    fun openingAnotherPlaceClosesTheGuide() {
        assertEquals(5L, guideAfterOpening(5L, 5L))
        assertNull(guideAfterOpening(5L, 9L))
        assertNull(guideAfterOpening(null, 9L))
    }

    // 상세를 연 장소는 검색 결과에 없어도 핀을 그림. 이미 있으면 겹쳐 넣지 않음
    @Test
    fun selectedPlaceIsAlwaysDrawn() {
        fun place(id: Long) = Place(id, "곳$id", 37.57, 126.97, isHot = false, isCompleted = false)
        val places = listOf(place(1), place(2))
        assertEquals(places, withSelected(places, null))
        assertEquals(places, withSelected(places, place(2)))
        assertEquals(listOf(1L, 2L, 9L), withSelected(places, place(9)).map { it.placeId })
    }
}
