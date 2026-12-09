package com.bbolbbol.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 장소 카테고리 색(Color.kt의 CategoryColors): 지도 마커와 카테고리 버튼에서 카테고리끼리 구분되는지 */
class CategoryColorTest {
    @Test
    fun eventCategoryHasItsOwnColor() {
        // 표에 없는 코드(서버에 새로 생긴 카테고리)는 박물관과 같은 라벤더로 그려짐
        assertEquals(Color(0xFF8E7CF8), categoryColor("서버에 새로 생긴 코드"))
        assertEquals(categoryColor("MUSEUM"), categoryColor("서버에 새로 생긴 코드"))
        // 기간 한정 행사(EVENT)는 표에 있어서 박물관과 겹치지 않음
        assertNotEquals(categoryColor("MUSEUM"), categoryColor("EVENT"))
    }

    @Test
    fun noTwoCategoriesShareAColor() {
        assertEquals(CategoryColors.size, CategoryColors.values.toSet().size)
    }
}
