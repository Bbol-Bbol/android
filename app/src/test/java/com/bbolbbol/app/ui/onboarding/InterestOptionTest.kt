package com.bbolbbol.app.ui.onboarding

import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.Category
import com.bbolbbol.app.data.CategoryListResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.ui.mypage.SettingUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 관심 카테고리로 고르는 목록에서 기간 한정 행사(EVENT)를 빼는 규칙 (OnboardingScreen.kt의 isInterestOption, 개인정보 관리도 같이 씀) */
class InterestOptionTest {
    // 실서버가 주는 GET /place-categories 모양 (행사가 맨 뒤에 있음)
    private val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"categories":[
        {"code":"CAFE","name":"카페"},{"code":"RESTAURANT","name":"음식점"},{"code":"PARK","name":"공원"},
        {"code":"HERITAGE","name":"유적지"},{"code":"MUSEUM","name":"박물관"},{"code":"LIBRARY","name":"도서관"},
        {"code":"THEATER","name":"영화관"},{"code":"SHOPPING","name":"쇼핑센터"},{"code":"EVENT","name":"행사"}]}}"""
    private val categories = Network.json.decodeFromString<ApiResponse<CategoryListResponse>>(body).data!!.categories

    @Test
    fun onlyTheEventCategoryIsNotAnInterestOption() {
        assertFalse(isInterestOption("EVENT"))
        categories.filter { it.code != "EVENT" }.forEach { assertTrue(it.code, isInterestOption(it.code)) }
        // 서버가 나중에 더한 모르는 카테고리는 그대로 고를 수 있음. 대소문자가 다른 코드는 다른 코드
        assertTrue(isInterestOption("GALLERY"))
        assertTrue(isInterestOption("event"))
        assertTrue(isInterestOption(""))
    }

    @Test
    fun theOnboardingTilesLeaveOutTheEventCategoryAndKeepTheServerOrder() {
        val options = interestOptions(categories)
        assertEquals(listOf("CAFE", "RESTAURANT", "PARK", "HERITAGE", "MUSEUM", "LIBRARY", "THEATER", "SHOPPING"), options.map { it.code })
        assertEquals(Category("CAFE", "카페"), options.first())
        // 행사가 가운데나 맨 앞에 있어도, 없어도 같음
        assertEquals(listOf("CAFE", "PARK"), interestOptions(listOf(Category("EVENT", "행사"), Category("CAFE", "카페"), Category("PARK", "공원"))).map { it.code })
        assertEquals(listOf(Category("CAFE", "카페")), interestOptions(listOf(Category("CAFE", "카페"))))
        assertEquals(emptyList<Category>(), interestOptions(emptyList()))
    }

    @Test
    fun aSavedEventInterestIsDroppedSoTheChipsAndTheCountAgree() {
        // 전에 행사를 골라 둔 사용자: 칩 목록에 행사가 없으니 고른 값에서도 뺌 (고른 순서는 그대로)
        assertEquals(listOf("CAFE", "PARK"), selectableInterests(listOf("CAFE", "EVENT", "PARK")))
        assertEquals(listOf("CAFE", "PARK", "MUSEUM"), selectableInterests(listOf("CAFE", "PARK", "MUSEUM")))
        assertEquals(emptyList<String>(), selectableInterests(listOf("EVENT")))
        assertEquals(emptyList<String>(), selectableInterests(emptyList()))
    }

    @Test
    fun theSettingScreenStaysUsableForAUserWhoHadPickedTheEventCategory() {
        fun loaded(saved: List<String>) = SettingUiState(
            profileLoaded = true, gender = "FEMALE", ageGroup = "TWENTIES",
            interests = selectableInterests(saved),
            categories = categories.map { it.code to it.name }.filter { isInterestOption(it.first) },
        )
        // 3개를 꽉 채워 둔 사용자(행사 포함): 2개만 고른 것으로 보여서 하나를 더 고를 수 있고, 그대로 저장할 수도 있음
        val full = loaded(listOf("CAFE", "EVENT", "PARK"))
        assertEquals(2, full.interests.size)
        assertTrue(full.interests.all { code -> full.categories.any { it.first == code } }) // 고른 것은 모두 칩으로 보임
        assertTrue(full.canSaveProfile)
        assertNull(full.profileHint)
        // 행사만 골라 둔 사용자: 고른 것이 없는 상태로 보이고, 하나를 골라야 저장할 수 있다고 안내함 (화면은 그대로 뜸)
        val onlyEvent = loaded(listOf("EVENT"))
        assertTrue(onlyEvent.interests.isEmpty())
        assertFalse(onlyEvent.canSaveProfile)
        assertEquals("관심 카테고리를 1개 이상 골라 주세요.", onlyEvent.profileHint)
        // 칩 목록에는 어느 쪽이든 행사가 없음
        assertFalse(full.categories.any { it.first == "EVENT" })
        assertEquals(8, full.categories.size)
    }
}
