package com.bbolbbol.app.ui.mypage

import com.bbolbbol.app.data.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 마이페이지 주변 도감(MyPageCollection.kt): 카테고리별 합, 정렬, "그 밖", 200곳 표시, 위치 안내 */
class MyPageCollectionTest {
    private val names = mapOf(
        "CAFE" to "카페", "HERITAGE" to "유적지", "PARK" to "공원", "MUSEUM" to "박물관", "LIBRARY" to "도서관",
        "MOVIE" to "영화관", "SHOPPING" to "쇼핑센터", "STUDY_CAFE" to "스터디카페", "EVENT" to "행사",
    )
    private var nextId = 1L

    /** category 장소를 count곳 만듦. 앞의 visited곳은 가 본 곳 */
    private fun places(category: String, count: Int, visited: Int = 0): List<Place> = List(count) { index ->
        Place(placeId = nextId++, name = "$category$index", lat = 37.5, lng = 127.0, isHot = false, isCompleted = false, category = category, visitedBefore = index < visited)
    }

    // 카테고리마다 가 본 곳 / 전체를 세고, 맨 위에 전체 합
    @Test
    fun countsVisitedPerCategory() {
        val stats = collectionStats(places("CAFE", 12, visited = 3) + places("HERITAGE", 5, visited = 5) + places("PARK", 2), names)
        assertEquals(8, stats.visited)
        assertEquals(19, stats.total)
        assertEquals(
            listOf(CollectionRow("CAFE", "카페", 3, 12), CollectionRow("HERITAGE", "유적지", 5, 5), CollectionRow("PARK", "공원", 0, 2)),
            stats.rows,
        )
        assertEquals(0, stats.otherCount)
        assertFalse(stats.capped)
    }

    // 전체가 많은 순, 같으면 이름 순
    @Test
    fun sortsByTotalThenName() {
        val stats = collectionStats(places("PARK", 3) + places("CAFE", 3) + places("MUSEUM", 3, visited = 3) + places("HERITAGE", 7), names)
        assertEquals(listOf("유적지", "공원", "박물관", "카페"), stats.rows.map { it.name })
    }

    // 여섯 줄을 넘는 카테고리는 "그 밖 N곳"으로 묶음. 전체 합에는 그대로 들어감
    @Test
    fun foldsBeyondSixRowsIntoOthers() {
        val all = places("CAFE", 8, 1) + places("HERITAGE", 7) + places("PARK", 6) + places("MUSEUM", 5) + places("LIBRARY", 4) +
            places("MOVIE", 3) + places("SHOPPING", 2, 2) + places("STUDY_CAFE", 1)
        val stats = collectionStats(all, names)
        assertEquals(6, stats.rows.size)
        assertEquals(listOf("카페", "유적지", "공원", "박물관", "도서관", "영화관"), stats.rows.map { it.name })
        assertEquals(3, stats.otherCount) // 쇼핑센터 2 + 스터디카페 1
        assertEquals(36, stats.total)
        assertEquals(3, stats.visited) // 줄에 못 든 쇼핑센터의 2곳도 가 본 곳에 들어감
        // 딱 여섯 카테고리면 "그 밖"이 없음
        assertEquals(0, collectionStats(all.filter { it.category != "SHOPPING" && it.category != "STUDY_CAFE" }, names).otherCount)
    }

    // 주변에 장소가 없으면 0/0, 줄 없음
    @Test
    fun nothingNearby() {
        assertEquals(CollectionStats(visited = 0, total = 0, rows = emptyList(), otherCount = 0, capped = false), collectionStats(emptyList(), names))
    }

    // 서버가 줄 수 있는 만큼(200곳) 꽉 채워 왔을 때만 "가까운 200곳 기준"
    @Test
    fun cappedOnlyWhenResponseIsFull() {
        assertFalse(collectionStats(places("CAFE", 199), names).capped)
        assertTrue(collectionStats(places("CAFE", 200), names).capped)
        // 행사 장소를 빼기 전의 응답 크기로 봄
        val withEvents = collectionStats(places("CAFE", 190) + places("EVENT", 10), names)
        assertTrue(withEvents.capped)
        assertEquals(190, withEvents.total)
    }

    // 표에 없는 카테고리 코드(서버에 새로 생김, 이름을 못 받음)는 코드 그대로
    @Test
    fun unknownCategoryKeepsItsCode() {
        assertEquals(listOf("BAKERY"), collectionStats(places("BAKERY", 2), names).rows.map { it.name })
        assertEquals(listOf("CAFE"), collectionStats(places("CAFE", 2), emptyMap()).rows.map { it.name })
    }

    // 기간 한정 행사는 도감에 넣지 않음 (가 봤어도)
    @Test
    fun eventPlacesAreLeftOut() {
        val stats = collectionStats(places("EVENT", 4, visited = 2) + places("CAFE", 3, visited = 1), names)
        assertEquals(1, stats.visited)
        assertEquals(3, stats.total)
        assertEquals(listOf("CAFE"), stats.rows.map { it.category })
        // 행사 장소뿐이면 빈 도감
        assertEquals(0, collectionStats(places("EVENT", 4), names).total)
    }

    // 위치를 몰라 도감을 못 받을 때: 권한 없음 / GPS 꺼짐 / 시간 초과를 나눠 안내하고, 그 밖에는 찾는 중
    @Test
    fun locationNotice() {
        assertNull(collectionLocationNotice(locationKnown = true, coarse = false, gpsOn = false, timedOut = true))
        val noPermission = collectionLocationNotice(locationKnown = false, coarse = false, gpsOn = true, timedOut = false)!!
        val gpsOff = collectionLocationNotice(locationKnown = false, coarse = true, gpsOn = false, timedOut = false)!!
        val timedOut = collectionLocationNotice(locationKnown = false, coarse = true, gpsOn = true, timedOut = true)!!
        val finding = collectionLocationNotice(locationKnown = false, coarse = true, gpsOn = true, timedOut = false)!!
        assertTrue(noPermission.contains("허용"))
        assertTrue(gpsOff.contains("GPS"))
        assertTrue(timedOut.contains("찾지 못했어요"))
        assertTrue(finding.contains("찾는 중"))
        assertEquals(4, setOf(noPermission, gpsOff, timedOut, finding).size)
        // 권한이 없으면 GPS·시간 초과보다 권한 안내가 먼저, GPS가 꺼져 있으면 시간 초과보다 GPS 안내가 먼저
        assertEquals(noPermission, collectionLocationNotice(locationKnown = false, coarse = false, gpsOn = false, timedOut = true))
        assertEquals(gpsOff, collectionLocationNotice(locationKnown = false, coarse = true, gpsOn = false, timedOut = true))
    }

    // 도감 줄 대신 보이는 안내: 위치를 모르면 지난번 실패보다 위치 안내가 먼저, 받았는데 비었으면 "장소가 없어요"
    @Test
    fun messageWhenThereAreNoRows() {
        val notice = collectionLocationNotice(locationKnown = false, coarse = false, gpsOn = true, timedOut = false)
        assertEquals(notice, collectionMessage(stats = null, failed = true, notice = notice))
        assertEquals(notice, collectionMessage(stats = null, failed = false, notice = notice))
        assertTrue(collectionMessage(stats = null, failed = true, notice = null).contains("불러오지 못했어요"))
        assertTrue(collectionMessage(stats = null, failed = false, notice = null).contains("불러오는 중"))
        // 받은 도감이 비었으면(주변에 장소 없음) 위치 안내나 실패보다 그 말이 먼저
        val empty = collectionStats(emptyList(), names)
        assertTrue(collectionMessage(empty, failed = false, notice = null).contains("장소가 아직 없어요"))
        assertTrue(collectionMessage(empty, failed = true, notice = notice).contains("장소가 아직 없어요"))
    }

    // 가로 막대: 가 본 곳이 없으면 비어 있고, 한 곳이라도 있으면 보일 만큼은 채움
    @Test
    fun barFraction() {
        assertEquals(0f, collectionBarFraction(0, 12), 0f)
        assertEquals(0f, collectionBarFraction(0, 0), 0f)
        assertEquals(0.25f, collectionBarFraction(3, 12), 0.0001f)
        assertEquals(1f, collectionBarFraction(5, 5), 0f)
        assertEquals(0.06f, collectionBarFraction(1, 100), 0.0001f)
    }
}
