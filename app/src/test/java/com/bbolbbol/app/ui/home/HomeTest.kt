package com.bbolbbol.app.ui.home

import com.bbolbbol.app.data.Badge
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import com.bbolbbol.app.ui.map.RowTag
import com.bbolbbol.app.ui.map.TagKind
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTest {
    @Test
    fun todoComesFirstAndDoneShowsTimeAndPoint() {
        val sections = listOf(
            RecommendationSection(
                "CURATED", "뽈뽈 추천",
                places = listOf(
                    RecommendedPlace(2, "정독도서관", 37.58, 126.98, expectedPoint = 300, isCompleted = false, isHot = true, category = "LIBRARY"),
                    // 오늘 이미 인증한 추천 장소는 아래 "인증 완료" 줄과 겹치므로 뺌
                    RecommendedPlace(1, "경복궁", 37.57, 126.97, expectedPoint = 150, isCompleted = true, isHot = true, category = "HERITAGE"),
                ),
            ),
        )
        val done = listOf(
            CompletionLogItem(completionId = 9, placeId = 1, placeName = "경복궁", earnedPoint = 150, completedAt = "2026-11-29T20:30:12"),
        )
        assertEquals(
            listOf(
                // 배지를 안 주는 옛 서버 응답이면 전처럼 꼬리표(뽈뽈 추천, 카테고리 이름)를 붙임
                HomeQuest(
                    2, "정독도서관", sub = "", "300점", done = false,
                    tags = listOf(RowTag("뽈뽈 추천", TagKind.CURATED), RowTag("도서관", TagKind.CATEGORY)),
                    category = "LIBRARY", // 줄 왼쪽 아이콘 색에 쓰는 카테고리 코드
                ),
                HomeQuest(1, "경복궁", "인증 완료 · 20:30", "+150점", done = true),
            ),
            homeQuests(sections, done, categoryNames = mapOf("LIBRARY" to "도서관")),
        )
        // 카테고리 이름을 못 받았으면 카테고리 꼬리표만 뺌
        assertEquals(listOf("뽈뽈 추천"), homeQuests(sections, done).first().tags.map { it.text })
        // 수락해서 진행 중인 곳은 "진행 중인 퀘스트" 카드에 따로 보이므로 추천에서 뺌
        assertEquals(listOf(true), homeQuests(sections, done, acceptedIds = listOf(2)).map { it.done })
        // 내 위치를 몰라서 추천을 못 받았으면 오늘 인증한 곳만
        assertEquals(listOf(1L), homeQuests(emptyList(), done).map { it.placeId })
    }

    private fun place(id: Long, vararg badges: Badge, category: String = "CAFE", isHot: Boolean = false) =
        RecommendedPlace(id, "장소$id", 37.57, 126.98, expectedPoint = 300, isCompleted = false, isHot = isHot, category = category, badges = badges.toList())

    @Test
    fun sectionsAreFlattenedInOrderWithoutDuplicates() {
        val popular = Badge("AGE_GENDER_POPULAR", "20대 남성 인기")
        val cafe = Badge("INTEREST", "카페")
        val curated = Badge("CURATED", "뽈뽈 추천")
        val sections = listOf(
            RecommendationSection("AGE_GENDER", "20대 남성 인기", places = listOf(place(1, popular, cafe), place(2, popular))),
            RecommendationSection("INTEREST", "카페", category = "CAFE", places = listOf(place(1, popular, cafe), place(3, cafe))),
            RecommendationSection("CURATED", "뽈뽈 추천", places = listOf(place(4, curated, isHot = true), place(2, popular))),
        )
        // 구역 순서대로 펼치고, 여러 구역에 나온 장소(1, 2)는 처음 나온 자리만 남김
        assertEquals(listOf(1L, 2L, 3L, 4L), flattenSections(sections).map { it.placeId })
        // 홈은 그중 앞에서부터 3개
        assertEquals(listOf(1L, 2L, 3L), homeQuests(sections, emptyList()).map { it.placeId })
        assertEquals(emptyList<Long>(), flattenSections(emptyList()).map { it.placeId })
    }

    @Test
    fun homeTagIsFirstBadgeOrCategoryName() {
        val names = mapOf("CAFE" to "카페")
        // 배지가 있으면 첫 배지 하나만 (색은 배지 종류로)
        assertEquals(
            listOf(RowTag("20대 남성 인기", TagKind.POPULAR)),
            homeTags(place(1, Badge("AGE_GENDER_POPULAR", "20대 남성 인기"), Badge("INTEREST", "카페")), names),
        )
        assertEquals(listOf(RowTag("뽈뽈 추천", TagKind.CURATED)), homeTags(place(4, Badge("CURATED", "뽈뽈 추천"), isHot = true), names))
        // 배지가 없으면 카테고리 이름. 이름을 모르면 꼬리표 없음
        assertEquals(listOf(RowTag("카페", TagKind.CATEGORY)), homeTags(place(5), names))
        assertEquals(emptyList<RowTag>(), homeTags(place(5), emptyMap()))
    }

    @Test
    fun recommendIsRefetchedOnlyAfterMovingFar() {
        val palace = GeoPoint(37.5796, 126.977)
        // 위도 0.01도 ≈ 1.1km
        assertEquals(1112.0, distanceMeters(palace, GeoPoint(37.5896, 126.977)), 1.0)
        // 아직 한 번도 안 받았으면 받음
        assertTrue(needsRecommendRefresh(null, palace))
        // 5초마다 오는 위치가 조금씩 움직여도(같은 자리, 약 440m) 다시 받지 않음
        assertFalse(needsRecommendRefresh(palace, palace))
        assertFalse(needsRecommendRefresh(palace, GeoPoint(37.5836, 126.977)))
        // 받은 곳에서 500m 넘게(약 560m) 떨어지면 다시 받음
        assertTrue(needsRecommendRefresh(palace, GeoPoint(37.5846, 126.977)))
    }

    @Test
    fun recommendCardExplainsWhyLocationIsUnknown() {
        // 위치를 알면(기기가 기억하던 마지막 위치 포함) 권한·GPS와 상관없이 추천을 보여줌
        assertEquals(RecommendCard.READY, recommendCard(locationKnown = true, coarse = true, gpsOn = false, timedOut = false))
        // 대략적인 위치도 허용 안 했을 때만 지도에서 허용하라는 안내
        assertEquals(RecommendCard.NEED_PERMISSION, recommendCard(locationKnown = false, coarse = false, gpsOn = true, timedOut = false))
        assertEquals(RecommendCard.GPS_OFF, recommendCard(locationKnown = false, coarse = true, gpsOn = false, timedOut = true))
        assertEquals(RecommendCard.FINDING, recommendCard(locationKnown = false, coarse = true, gpsOn = true, timedOut = false))
        // 시간 안에 못 받으면 스피너 대신 다시 시도
        assertEquals(RecommendCard.NOT_FOUND, recommendCard(locationKnown = false, coarse = true, gpsOn = true, timedOut = true))
    }

    @Test
    fun photoDeadlineIsOneHourAfterCheckIn() {
        val item = CompletionLogItem(completionId = 9, placeId = 1, completedAt = "2026-11-29T20:30:12")
        val now = LocalDateTime.parse("2026-11-29T21:00:00")
        assertEquals(LocalDateTime.parse("2026-11-29T21:30:12"), photoDeadline(item, now))
        assertNull(photoDeadline(item, now.plusHours(1))) // 마감이 지남
        assertNull(photoDeadline(item.copy(photoUrl = "/files/a.jpg"), now)) // 이미 올림
    }

    @Test
    fun photoBonusCountsDownAndDisappearsAtDeadline() {
        val deadline = LocalDateTime.parse("2026-11-29T21:30:12")
        val waiting = listOf(HomeQuest(1, "경복궁", sub = "", "+50점", done = false, deadline = deadline))
        assertEquals(
            listOf("30:12 안에 사진을 올리면 받아요"),
            photoBonusRows(waiting, LocalDateTime.parse("2026-11-29T21:00:00")).map { it.sub },
        )
        assertEquals("00:09", countdownText(deadline, deadline.minusSeconds(9)))
        assertEquals("60:00", countdownText(deadline, deadline.minusHours(1))) // 방금 인증함
        assertEquals(emptyList<HomeQuest>(), photoBonusRows(waiting, deadline)) // 마감이 되면 줄이 사라짐
    }

    @Test
    fun achievementLevelGoesUpAtEachGoal() {
        assertEquals(0, Achievement.POINT.level(999))
        assertEquals(1, Achievement.POINT.level(1_000))
        assertEquals("누적 3,000점 달성", Achievement.POINT.title(Achievement.POINT.level(4_999)))
        // 등수는 낮을수록 좋음
        assertEquals(0, Achievement.RANK.level(11))
        assertEquals("주간 랭킹 3위 안에 진입", Achievement.RANK.title(Achievement.RANK.level(2)))
    }
}
