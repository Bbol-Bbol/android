package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 지도 위 안내 카드(결과 없음·불러오기 실패)를 언제 띄우는지, 어떤 문구인지 확인 (MapNotice.kt의 mapNotice, mapNoticeText) */
class MapNoticeTest {
    // 테스트용 장소. 카테고리만 다르게 만들어 씀
    private fun place(id: Long, category: String) =
        Place(placeId = id, name = "장소$id", lat = 37.57, lng = 126.97, isHot = false, isCompleted = false, category = category)

    // 첫 검색에 성공한 상태 (나머지는 기본값)
    private val searched = MapUiState(searched = true)

    @Test
    fun emptyResults() {
        // 지금 화면에 장소가 하나도 없으면 EMPTY
        assertEquals(MapNotice.EMPTY, mapNotice(searched))
        // 고른 카테고리만 없으면 EMPTY_CATEGORY, 고른 카테고리가 있으면 카드 없음
        val places = searched.copy(places = listOf(place(1, "HERITAGE"), place(2, "PARK")))
        assertEquals(MapNotice.EMPTY_CATEGORY, mapNotice(places.copy(category = "CAFE")))
        assertNull(mapNotice(places.copy(category = "PARK")))
        assertNull(mapNotice(places)) // 전체
    }

    @Test
    fun loadFailed() {
        // 실패하면 예전 결과가 남아 있어도 [다시 시도] 카드
        val failed = searched.copy(places = listOf(place(1, "PARK")), placesError = "인터넷 연결을 확인해 주세요.")
        assertEquals(MapNotice.LOAD_FAILED, mapNotice(failed))
        // 첫 검색부터 실패해도 띄움
        assertEquals(MapNotice.LOAD_FAILED, mapNotice(MapUiState(placesError = "잠시 후 다시 시도해 주세요.")))
        // 다시 시도하는 중(불러오는 중)에는 안 띄움
        assertNull(mapNotice(failed.copy(loading = true)))
    }

    @Test
    fun hiddenWhenSomethingElseIsShown() {
        assertNull(mapNotice(MapUiState())) // 첫 응답 전에는 "없다"고 하지 않음
        assertNull(mapNotice(searched.copy(loading = true)))
        assertNull(mapNotice(searched.copy(researchNotice = ZOOM_IN_NOTICE))) // "지도를 조금 더 확대한 뒤…" 안내가 우선
        assertNull(mapNotice(searched.copy(showResearch = true))) // 지도를 옮김: 예전 자리의 결과라서
        assertNull(mapNotice(searched.copy(selected = place(1, "PARK")))) // 상세 시트
        assertNull(mapNotice(searched.copy(guiding = 1L))) // 길잡이
        assertNull(mapNotice(searched.copy(focus = 1L))) // 목록에서 연 장소
    }

    @Test
    fun texts() {
        assertEquals("이 근처엔 '카페' 퀘스트가 없어요", mapNoticeText(MapNotice.EMPTY_CATEGORY, "카페", null).first)
        assertEquals("인터넷 연결을 확인해 주세요.", mapNoticeText(MapNotice.LOAD_FAILED, null, "인터넷 연결을 확인해 주세요.").second)
        assertEquals("잠시 후 다시 시도해 주세요.", mapNoticeText(MapNotice.LOAD_FAILED, null, null).second)
    }
}
