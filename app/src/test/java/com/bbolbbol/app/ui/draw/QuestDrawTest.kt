package com.bbolbbol.app.ui.draw

import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.RecommendationSection
import com.bbolbbol.app.data.RecommendedPlace
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestDrawTest {
    private fun cand(id: Long, visited: Boolean = false, completed: Boolean = false) = DrawCandidate(
        id, "장소$id", "CAFE", 37.57, 126.98, distance = 100, radius = 50, expectedPoint = 300, visitedBefore = visited, isCompleted = completed,
    )

    private fun place(id: Long, category: String = "CAFE", completed: Boolean = false) = Place(
        id, "장소$id", 37.57, 126.98, isHot = false, isCompleted = completed, category = category,
        distance = 100, radius = 50, expectedPoint = 300, visitedBefore = false,
    )

    private fun recommended(id: Long, distance: Long?, completed: Boolean = false) = RecommendedPlace(
        id, "추천$id", 37.57, 126.98, expectedPoint = 300, isCompleted = completed, isHot = false, category = "PARK",
        distance = distance, radius = 50,
    )

    @Test
    fun completedTodayAndInProgressAreNotDrawn() {
        val inRange = listOf(cand(1), cand(2, completed = true), cand(3), cand(4))
        // 오늘 인증한 곳(2)과 기기에 수락해 둔 진행 중인 곳(3)은 뺌
        assertEquals(listOf(1L, 4L), drawable(inRange, acceptedIds = setOf(3L)).map { it.placeId })
    }

    @Test
    fun recommendedAreFlattenedWithoutDuplicatesAndCutAt2km() {
        val sections = listOf(
            RecommendationSection("AGE", "20대 인기", places = listOf(recommended(1, 300), recommended(2, 2000))),
            RecommendationSection("CURATED", "뽈뽈 추천", places = listOf(recommended(1, 300), recommended(3, 2001), recommended(4, null))),
        )
        // 여러 구역에 나온 1은 한 번만. 2km(2000m)까지는 넣고, 서버가 3km로 넓혀 채운 3은 뺌. 거리를 안 주는 옛 서버(4)는 그대로
        assertEquals(listOf(1L, 2L, 4L), recommendedCandidates(sections).map { it.placeId })
        // 받은 필드가 후보로 그대로 넘어옴
        assertEquals(DrawCandidate(2, "추천2", "PARK", 37.57, 126.98, 2000, 50, 300, false, false), recommendedCandidates(sections)[1])
    }

    @Test
    fun candidatesKeepTheEventEndDate() {
        // 기간 한정 행사 장소의 종료일은 후보까지 넘어와서, 뽑은 곳을 수락할 때 진행 중인 퀘스트에 같이 저장됨
        assertEquals("2026-12-25", place(1, "EVENT").copy(availableUntil = "2026-12-25").toCandidate().availableUntil)
        assertEquals("2026-12-25", recommended(2, 300).copy(availableUntil = "2026-12-25").toCandidate().availableUntil)
        // 일반 장소는 null
        assertNull(place(3).toCandidate().availableUntil)
        assertNull(recommended(4, 300).toCandidate().availableUntil)
    }

    @Test
    fun candidatesComeFromTheChosenSource() {
        val places = listOf(place(1, "CAFE"), place(2, "PARK"))
        val recommended = listOf(cand(9))
        assertEquals(listOf(9L), candidatesIn(DrawSource.Recommended, places, emptyMap(), recommended)!!.map { it.placeId })
        assertEquals(listOf(2L), candidatesIn(DrawSource.Category("PARK"), places, emptyMap(), recommended)!!.map { it.placeId })
        assertEquals(emptyList<Long>(), candidatesIn(DrawSource.Category("MUSEUM"), places, emptyMap(), recommended)!!.map { it.placeId })
        // 아직 못 받았으면 null
        assertNull(candidatesIn(DrawSource.Recommended, places, emptyMap(), null))
        assertNull(candidatesIn(DrawSource.Category("PARK"), null, emptyMap(), recommended))
    }

    @Test
    fun categoryCountsAreDrawablePlaces() {
        val places = listOf(place(1, "CAFE"), place(2, "CAFE", completed = true), place(3, "CAFE"), place(4, "CAFE"), place(5, "MUSEUM"))
        val counts = categoryCounts(listOf("CAFE", "MUSEUM", "PARK"), places, emptyMap(), acceptedIds = setOf(3L))
        // 카페 4곳 중 오늘 인증한 곳(2)과 진행 중인 곳(3)을 빼고 2곳
        assertEquals(ChipCount(2), counts["CAFE"])
        assertEquals(ChipCount(1), counts["MUSEUM"])
        assertEquals("2", counts.getValue("CAFE").text)
        // 0곳인 칩은 흐림
        assertEquals(ChipCount(0), counts["PARK"])
        assertTrue(counts.getValue("PARK").dimmed)
        assertFalse(counts.getValue("CAFE").dimmed)
    }

    @Test
    fun fullResponseMayBeTruncated() {
        assertTrue(isTruncated(200))
        assertFalse(isTruncated(199))
        val places = List(200) { place(it + 1L, if (it < 150) "CAFE" else "PARK") }
        val counts = categoryCounts(listOf("CAFE", "MUSEUM"), places, emptyMap(), emptySet())
        // 200곳으로 꽉 차면 뒤쪽이 잘렸을 수 있어서 "N+"이고, 0곳이어도 흐리지 않음
        assertEquals("150+", counts.getValue("CAFE").text)
        assertEquals("0+", counts.getValue("MUSEUM").text)
        assertFalse(counts.getValue("MUSEUM").dimmed)
        // 잘렸으면 그 카테고리만 다시 받기 전까지 후보를 모름 (받는 중)
        assertNull(candidatesIn(DrawSource.Category("MUSEUM"), places, emptyMap(), null))
        // 다시 받은 뒤에는 그쪽 개수와 후보가 정확함
        val again = mapOf("MUSEUM" to listOf(place(500, "MUSEUM")))
        assertEquals(ChipCount(1), categoryCounts(listOf("MUSEUM"), places, again, emptySet())["MUSEUM"])
        assertEquals(listOf(500L), candidatesIn(DrawSource.Category("MUSEUM"), places, again, null)!!.map { it.placeId })
    }

    @Test
    fun emptyReasonTellsNoneNearbyFromAllDone() {
        val museum = DrawSource.Category("MUSEUM")
        assertEquals(EmptyReason.NONE_NEARBY, emptyReason(museum, emptyList(), emptySet()))
        assertEquals(EmptyReason.ALL_DONE, emptyReason(museum, listOf(cand(1, completed = true)), emptySet()))
        assertEquals(EmptyReason.ALL_DONE, emptyReason(museum, listOf(cand(1)), acceptedIds = setOf(1L)))
        assertEquals(EmptyReason.NO_RECOMMEND, emptyReason(DrawSource.Recommended, emptyList(), emptySet()))
        assertEquals(EmptyReason.NO_RECOMMEND, emptyReason(DrawSource.Recommended, listOf(cand(1, completed = true)), emptySet()))
        // 뽑을 곳이 하나라도 있으면 null
        assertNull(emptyReason(museum, listOf(cand(1, completed = true), cand(2)), emptySet()))

        assertEquals("2km 안에 박물관 퀘스트가 없어요", emptyMessage(EmptyReason.NONE_NEARBY, "박물관"))
        assertEquals("근처 박물관은 오늘 다 다녀왔어요", emptyMessage(EmptyReason.ALL_DONE, "박물관"))
        assertEquals("근처 카페는 오늘 다 다녀왔어요", emptyMessage(EmptyReason.ALL_DONE, "카페"))
        assertEquals("근처 박물관 퀘스트는 모두 진행 중이거나 오늘 다녀왔어요", emptyMessage(EmptyReason.ALL_DONE, "박물관", onlyCompleted = false))
        assertEquals("지금 위치에서 추천할 퀘스트가 없어요", emptyMessage(EmptyReason.NO_RECOMMEND, "추천 퀘스트"))
    }

    @Test
    fun topicParticleFollowsFinalConsonant() {
        assertEquals("은", topicParticle("박물관"))
        assertEquals("은", topicParticle("유적지공원"))
        assertEquals("는", topicParticle("카페"))
        assertEquals("는", topicParticle("스터디카페"))
        assertEquals("은(는)", topicParticle("CAFE"))
        assertEquals("은(는)", topicParticle(""))
    }

    @Test
    fun newPlaceIsDrawnFirstAboutTwoThirdsOfTheTime() {
        val newPlace = cand(1, visited = false)
        val visited = cand(2, visited = true)
        assertEquals(2, drawWeight(newPlace))
        assertEquals(1, drawWeight(visited))
        val random = Random(42)
        val trials = 6000
        // 매번 새 바퀴의 첫 뽑기. 무게 2:1이라 안 가 본 곳이 약 2/3
        val newFirst = (1..trials).count { drawFrom(listOf(newPlace, visited), DrawBag(), random)!!.first.placeId == 1L }
        val ratio = newFirst.toDouble() / trials
        assertTrue("안 가 본 곳 비율 $ratio", ratio in 0.63..0.70)
    }

    @Test
    fun shuffleBagShowsEveryCandidateOncePerRound() {
        val candidates = (1L..5L).map { cand(it, visited = it % 2 == 0L) }
        repeat(50) { seed ->
            val random = Random(seed)
            var bag = DrawBag()
            val drawn = mutableListOf<Long>()
            repeat(15) {
                val (pick, next) = drawFrom(candidates, bag, random)!!
                drawn += pick.placeId
                bag = next
            }
            // 한 바퀴(5번) 안에는 모든 후보가 한 번씩 나옴
            drawn.chunked(5).forEach { round -> assertEquals("seed $seed: $drawn", (1L..5L).toSet(), round.toSet()) }
            // 다음 바퀴의 첫 결과는 바로 직전 결과와 다름
            assertNotEquals("seed $seed: $drawn", drawn[4], drawn[5])
            assertNotEquals("seed $seed: $drawn", drawn[9], drawn[10])
        }
    }

    @Test
    fun shuffleBagHandlesFewOrChangingCandidates() {
        assertNull(drawFrom(emptyList(), DrawBag(), Random(1)))
        // 후보가 1곳이면 다시 뽑아도 그곳
        var bag = DrawBag()
        repeat(3) {
            val (pick, next) = drawFrom(listOf(cand(7)), bag, Random(1))!!
            assertEquals(7L, pick.placeId)
            bag = next
        }
        // 뽑는 사이에 한 곳을 수락해 후보가 줄어도, 남은 곳만으로 바퀴를 마저 돎
        val all = listOf(cand(1), cand(2), cand(3))
        val (x, afterX) = drawFrom(all, DrawBag(), Random(3))!!
        val remaining = all - all.first { it != x }
        val (z, afterZ) = drawFrom(remaining, afterX, Random(3))!!
        assertNotEquals(x.placeId, z.placeId)
        // 바퀴가 끝나면 새 바퀴. 첫 결과는 직전(z)이 아님
        assertEquals(x.placeId, drawFrom(remaining, afterZ, Random(3))!!.first.placeId)
    }

    @Test
    fun walkMinutesAreRoundedAndAtLeastOne() {
        assertEquals(10, walkMinutes(670.0))
        assertEquals(15, walkMinutes(1005.0)) // 15.0분
        assertEquals(15, walkMinutes(1020.0)) // 15.2분 → 15
        assertEquals(16, walkMinutes(1040.0)) // 15.5분 → 16
        assertEquals(1, walkMinutes(20.0)) // 0.3분 → 최소 1분
        assertEquals(1, walkMinutes(0.0))
    }

    @Test
    fun spinStopsByItselfAndSlowsDownOntoTheResult() {
        assertEquals(3_000L, autoStopMs(SpinStart.BUTTON))
        assertEquals(2_000L, autoStopMs(SpinStart.SHAKE))
        // 약 0.6초 동안 점점 느려짐
        assertEquals(600L, SLOWDOWN_FRAMES_MS.sum())
        assertEquals(SLOWDOWN_FRAMES_MS.sorted(), SLOWDOWN_FRAMES_MS)
        repeat(20) { seed ->
            val shown = slowdownNames(listOf("A", "B", "C"), result = "B", frames = 4, random = Random(seed))
            assertEquals(4, shown.size)
            assertEquals("B", shown.last()) // 결과에서 멈춤
            assertTrue(shown.dropLast(1).none { it == "B" })
            shown.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) } // 같은 이름이 연달아 안 나옴
        }
        assertEquals(listOf("A", "A", "A"), slowdownNames(listOf("A"), "A", 3, Random(1)))
    }

    // ---------------- 흔들기 판정 ----------------

    /**
     * 20ms마다(50Hz) 가속도 값을 넣음. spikesAt 시각에는 x축으로 spikeX(m/s²)만큼 세게 움직이고, 그 밖에는 가만히(중력은 z축).
     * busy(t) = 그 시각에 연출 중인지. 흔들었다고 판정한 시각들을 돌려줌
     */
    private fun shakesAt(
        judge: ShakeJudge,
        spikesAt: List<Long>,
        until: Long,
        busy: (Long) -> Boolean = { false },
        spikeX: Float = 30f,
    ): List<Long> {
        val found = mutableListOf<Long>()
        var t = 0L
        while (t <= until) {
            if (judge.onSample(if (t in spikesAt) spikeX else 0f, 0f, 9.81f, t, busy(t))) found += t
            t += 20
        }
        return found
    }

    @Test
    fun twoPeaksWithinHalfASecondAreOneShake() {
        // 한 번만 넘으면 흔든 게 아님
        assertEquals(emptyList<Long>(), shakesAt(ShakeJudge(), listOf(200L), until = 1000))
        // 0.2초 사이에 두 번 → 두 번째 순간에 한 번 흔든 것
        assertEquals(listOf(400L), shakesAt(ShakeJudge(), listOf(200L, 400L), until = 1000))
        // 0.6초 떨어지면 따로따로라 흔든 게 아님
        assertEquals(emptyList<Long>(), shakesAt(ShakeJudge(), listOf(200L, 800L), until = 1200))
    }

    @Test
    fun shakesWithinCooldownAreIgnored() {
        // 400에 흔듦 → 1.5초 안(800, 1000)은 무시 → 그 뒤(2000, 2200)는 다시 흔든 것
        assertEquals(
            listOf(400L, 2200L),
            shakesAt(ShakeJudge(), listOf(200L, 400L, 800L, 1000L, 2000L, 2200L), until = 3000),
        )
    }

    @Test
    fun shakesWhileSpinningAreIgnored() {
        // 연출 중(400까지)에 흔든 것은 무시
        assertEquals(emptyList<Long>(), shakesAt(ShakeJudge(), listOf(200L, 400L), until = 1000, busy = { it <= 400 }))
        // 연출 중에 넘은 순간(400)은 세지 않아서, 끝난 뒤 한 번(600)과 짝이 되지 않음
        assertEquals(emptyList<Long>(), shakesAt(ShakeJudge(), listOf(200L, 400L, 600L), until = 1000, busy = { it <= 400 }))
        // 연출이 끝난 뒤 두 번이면 흔든 것
        assertEquals(listOf(900L), shakesAt(ShakeJudge(), listOf(200L, 400L, 700L, 900L), until = 1200, busy = { it <= 400 }))
    }

    @Test
    fun gravityIsSubtracted() {
        // 기울여 들고 가만히 있으면(중력이 y, z에 나뉨) 중력을 뺀 값은 0에 가깝고 흔든 게 아님
        val judge = ShakeJudge()
        var t = 0L
        repeat(100) {
            assertFalse(judge.onSample(0f, 6.94f, 6.94f, t, busy = false))
            t += 20
        }
        assertEquals(0f, judge.lastLinearG, 0.01f)

        // 중력 방향(z)으로 2g를 더하면 센서 값 크기는 3g로 문턱값(2.5g)을 넘지만, 중력을 빼면 2g라 흔든 게 아님
        val zJudge = ShakeJudge()
        val spike = 9.81f + 2 * EARTH_GRAVITY
        val found = mutableListOf<Long>()
        val peaks = mutableListOf<Float>()
        t = 0L
        while (t <= 1000) {
            val z = if (t == 200L || t == 400L) spike else 9.81f
            if (zJudge.onSample(0f, 0f, z, t, busy = false)) found += t
            if (t == 200L) peaks += zJudge.lastLinearG
            t += 20
        }
        assertEquals(emptyList<Long>(), found)
        assertEquals(2f, peaks.single(), 0.01f)

        // 폰을 2초 동안 천천히 90도 돌려도(중력이 z에서 y로 옮겨 감) 흔든 게 아님
        val turning = ShakeJudge()
        for (i in 0..100) {
            val angle = Math.toRadians(90.0 * i / 100)
            val moved = turning.onSample(0f, (9.81 * Math.sin(angle)).toFloat(), (9.81 * Math.cos(angle)).toFloat(), i * 20L, busy = false)
            assertFalse(moved)
        }
        assertTrue(turning.lastLinearG < 0.2f)
    }

    @Test
    fun narrowSensorLowersThreshold() {
        // ±8g 센서는 그대로 2.5g
        assertEquals(SHAKE_THRESHOLD_G, shakeThresholdFor(8 * EARTH_GRAVITY), 1e-4f)
        // ±2g 센서는 2.5g까지 못 올라가서 범위의 90%(1.8g)로 낮춤
        assertEquals(1.8f, shakeThresholdFor(2 * EARTH_GRAVITY), 1e-4f)
        // 범위를 모르면 그대로
        assertEquals(SHAKE_THRESHOLD_G, shakeThresholdFor(0f), 0f)
        // 낮춘 문턱값으로는 2g 흔들기도 잡힘
        assertEquals(listOf(400L), shakesAt(ShakeJudge(shakeThresholdFor(2 * EARTH_GRAVITY)), listOf(200L, 400L), until = 1000, spikeX = 19.6f))
    }
}
