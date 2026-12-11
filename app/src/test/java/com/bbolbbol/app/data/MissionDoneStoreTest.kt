package com.bbolbbol.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/**
 * 오늘 사진 임무까지 해낸 장소 (MissionDoneStore.kt): 서버 목록 바꿔 끼우기, 이 앱이 직접 안 장소 더하기, 날짜가 바뀔 때, 로그아웃할 때.
 * 지도는 이 목록으로 회색 핀에 보라 점을 붙임 (ui/map/MapPinTest)
 */
class MissionDoneStoreTest {
    private val day = LocalDate.of(2026, 12, 10)
    private val tomorrow = day.plusDays(1)

    // 저장소는 앱 전체에 하나라서 테스트마다 비우고 시작함
    @Before
    @After
    fun clearStore() = MissionDoneStore.clear()

    // ---------------- 목록 규칙 (MissionDonePlaces) ----------------

    @Test
    fun theServerListIsReplacedOnEveryLoad() {
        val first = MissionDonePlaces().withServer(day, listOf(10L, 11L))
        assertEquals(setOf(10L, 11L), first.on(day))
        // 다시 받으면 통째로 바뀜: 앞 목록에만 있던 장소는 빠짐 (다른 계정으로 들어왔을 때 앞 사람의 장소가 남지 않음)
        val second = first.withServer(day, listOf(11L, 12L))
        assertEquals(setOf(11L, 12L), second.on(day))
        assertEquals(emptySet<Long>(), second.withServer(day, emptyList()).on(day))
    }

    @Test
    fun whatThisAppLearnedSurvivesALateServerResponse() {
        // 사진을 올리기 전에 보낸 요청의 응답(방금 올린 것이 아직 없음)이 늦게 와도 방금 붙인 점은 남음
        val uploaded = MissionDonePlaces().withServer(day, listOf(10L)).adding(day, listOf(7L))
        assertEquals(setOf(10L, 7L), uploaded.on(day))
        val lateResponse = uploaded.withServer(day, listOf(10L))
        assertEquals(setOf(10L, 7L), lateResponse.on(day))
        // 서버 목록이 비어 와도(옛 서버는 활동 일지에 임무 칸이 없음) 그대로
        assertEquals(setOf(7L), uploaded.withServer(day, emptyList()).on(day))
        // 더하기는 쌓임. 더할 것이 없으면 그대로
        assertEquals(setOf(10L, 7L, 8L), uploaded.adding(day, listOf(8L)).on(day))
        assertSame(uploaded, uploaded.adding(day, emptyList()))
    }

    @Test
    fun aNewDayStartsFromAnEmptyList() {
        val today = MissionDonePlaces().withServer(day, listOf(10L)).adding(day, listOf(7L))
        // 자정이 지나면 어제 것은 쓰지 않음
        assertEquals(emptySet<Long>(), today.on(tomorrow))
        // 다음 날의 일지를 받으면 어제의 서버 목록과 직접 안 장소를 모두 버림
        val nextDay = today.withServer(tomorrow, listOf(12L))
        assertEquals(setOf(12L), nextDay.on(tomorrow))
        assertEquals(emptySet<Long>(), nextDay.on(day))
        // 다음 날 처음 올린 임무 사진도 마찬가지
        assertEquals(setOf(13L), today.adding(tomorrow, listOf(13L)).on(tomorrow))
    }

    @Test
    fun somethingFromYesterdayThatArrivesLateDoesNotWipeToday() {
        // 23시 59분에 보낸 요청·올리기가 자정이 지나 끝남: 이미 오늘 목록이면 건드리지 않음
        val today = MissionDonePlaces().withServer(tomorrow, listOf(12L)).adding(tomorrow, listOf(13L))
        assertSame(today, today.adding(day, listOf(7L)))
        assertSame(today, today.withServer(day, listOf(10L)))
        assertEquals(setOf(12L, 13L), today.adding(day, listOf(7L)).on(tomorrow))
    }

    // ---------------- 저장소 ----------------

    @Test
    fun theStoreMergesTheServerListWithWhatThisAppLearned() {
        MissionDoneStore.replaceServer(day, listOf(10L))
        MissionDoneStore.add(day, 7L)
        assertEquals(setOf(10L, 7L), MissionDoneStore.places.value.on(day))
        // 지도에 다시 들어와 일지를 다시 받음: 서버 목록만 바뀜
        MissionDoneStore.replaceServer(day, listOf(11L))
        assertEquals(setOf(11L, 7L), MissionDoneStore.places.value.on(day))
    }

    @Test
    fun loggingOutClearsThePlacesSoTheNextAccountStartsEmpty() {
        MissionDoneStore.replaceServer(day, listOf(10L))
        MissionDoneStore.add(day, 7L) // 앞 계정이 이번 실행에서 올린 임무 사진
        MissionDoneStore.clear() // TokenStore.clear()가 부름
        assertEquals(MissionDonePlaces(), MissionDoneStore.places.value)
        // 다음 계정의 일지를 받으면 그 계정의 장소만 있음
        MissionDoneStore.replaceServer(day, listOf(20L))
        assertEquals(setOf(20L), MissionDoneStore.places.value.on(day))
    }
}
