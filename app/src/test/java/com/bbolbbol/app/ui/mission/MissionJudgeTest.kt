package com.bbolbbol.app.ui.mission

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

/** 임무 판정 규칙 (MissionJudge.kt)과 모델을 불러 판정하기 (MissionLabeler.kt의 judgeWith) */
class MissionJudgeTest {
    private val drink = mission("CAFE_DRINK")
    private val dessert = mission("CAFE_DESSERT")
    private val seat = mission("STUDY_CAFE_SEAT")
    private val heritage = mission("HERITAGE_ROOF_SKY")
    private val book = mission("LIBRARY_BOOK") // 기본 모델 이름표가 없는 임무

    private val judgedMissions = missionsByCategory.values.flatten().filter { it.judged }

    private fun mission(code: String) = missionsByCategory.values.flatten().first { it.code == code }

    private fun labels(vararg pairs: Pair<String, Double>) = pairs.map { (text, confidence) -> MissionLabel(text, confidence.toFloat()) }

    // ---------------- 기본 모델 ----------------

    @Test
    fun aLabelPassesFromConfidencePointSix() {
        assertEquals(MissionVerdict.PASSED, judge(labels("Cup" to 0.6), drink)) // 경계: 0.6은 통과
        assertEquals(MissionVerdict.FAILED, judge(labels("Cup" to 0.59), drink))
        assertEquals(MissionVerdict.PASSED, judge(labels("Chair" to 0.2, "Coffee" to 0.93), drink)) // 하나라도 넘으면 통과
        // 다른 임무의 이름표는 높아도 통과가 아님
        assertEquals(MissionVerdict.FAILED, judge(labels("Cake" to 0.95), drink))
        assertEquals(MissionVerdict.PASSED, judge(labels("Cake" to 0.95), dessert))
    }

    @Test
    fun labelNamesAreComparedIgnoringCase() {
        assertEquals(MissionVerdict.PASSED, judge(labels("Cup" to 0.7), drink))
        assertEquals(MissionVerdict.PASSED, judge(labels("CUP" to 0.7), drink))
        assertEquals(MissionVerdict.PASSED, judge(labels("cup" to 0.7), drink))
    }

    @Test
    fun aPhotoOfAScreenNeverPasses() {
        // 화면을 찍은 사진: 찾는 것이 보여도 통과시키지 않음
        assertEquals(MissionVerdict.FAILED, judge(labels("Screenshot" to 0.6, "Cup" to 0.9), drink))
        assertEquals(MissionVerdict.FAILED, judge(labels("Web page" to 0.8, "Coffee" to 0.9), drink))
        assertEquals(MissionVerdict.FAILED, judge(labels("WEB PAGE" to 0.8, "Coffee" to 0.9), drink))
        // 확신도가 0.6에 못 미치면 화면 사진으로 보지 않음
        assertEquals(MissionVerdict.PASSED, judge(labels("Screenshot" to 0.59, "Cup" to 0.9), drink))
    }

    @Test
    fun noLabelsAtAllMeansTheJudgeCouldNotTell() {
        assertEquals(MissionVerdict.UNKNOWN, judge(emptyList(), drink))
        // 이름표는 있는데 찾는 것이 없으면 불통과 (판정 못 함과 다름)
        assertEquals(MissionVerdict.FAILED, judge(labels("Shoe" to 0.86), drink))
        // 기본 모델 이름표가 없는 임무는 기본 모델만으로는 판정하지 못함
        assertEquals(MissionVerdict.UNKNOWN, judge(labels("Paper" to 0.9), book))
    }

    // ---------------- 2026-12-09 휴대폰 시험에서 본 이름표 (갤럭시 A13, 기본 모델) ----------------

    @Test
    fun theTakeoutCupThatTheDefaultModelMisread() {
        // 아이스 아메리카노 테이크아웃 잔: Musical instrument 0.94로 봤고 Cup·Coffee는 나오지 않았음 → 음료 임무 불통과
        val takeoutCup = labels("Musical instrument" to 0.94)
        assertEquals(MissionVerdict.FAILED, judge(takeoutCup, drink))
        judgedMissions.forEach { assertEquals(it.code, MissionVerdict.FAILED, judge(takeoutCup, it)) }
        // 쇼케이스 케이크: Cake가 0.3에 못 미쳤음 → 디저트 임무 불통과
        assertEquals(MissionVerdict.FAILED, judge(labels("Cake" to 0.29), dessert))
    }

    @Test
    fun theStudyCafeLoungeIsNotAHeritageSite() {
        // 스터디카페 휴게실: Building 0.67, Desk 0.56, Chair 0.62. Building을 인정하던 때는 "건물" 임무를 통과했음
        val lounge = labels("Building" to 0.67, "Desk" to 0.56, "Chair" to 0.62)
        assertEquals(MissionVerdict.FAILED, judge(lounge, heritage))
        assertEquals(MissionVerdict.PASSED, judge(lounge, seat)) // 공부할 자리 임무는 Chair 0.62로 통과
    }

    @Test
    fun broadLabelsAloneDoNotPassAnyMission() {
        // 음식 사진에 흔히 붙던 넓은 이름표만 있는 사진, 핸드폰, 신발: 어느 판정 임무도 통과하지 못함
        val photos = listOf(
            labels("Poster" to 0.7, "Food" to 0.8, "Tableware" to 0.7),
            labels("Poster" to 0.9),
            labels("Mobile phone" to 0.90),
            labels("Shoe" to 0.86),
        )
        photos.forEach { photo ->
            judgedMissions.forEach { assertEquals("${it.code} $photo", MissionVerdict.FAILED, judge(photo, it)) }
        }
    }

    // ---------------- 뽈뽈 전용 모델 (아직 없음. 이어졌을 때의 규칙) ----------------

    @Test
    fun theCustomModelPassesFromPointEightAndEitherModelIsEnough() {
        val classes = setOf("음료")
        val nothing = labels("Musical instrument" to 0.94) // 기본 모델은 테이크아웃 잔을 못 알아봄
        assertEquals(MissionVerdict.PASSED, judge(nothing, drink, labels("음료" to 0.8), classes))
        assertEquals(MissionVerdict.FAILED, judge(nothing, drink, labels("음료" to 0.79), classes))
        assertEquals(MissionVerdict.FAILED, judge(nothing, drink, labels("디저트" to 0.95), classes))
        // 기본 모델이 통과시켰으면 전용 모델이 아니라고 해도 통과
        assertEquals(MissionVerdict.PASSED, judge(labels("Cup" to 0.7), drink, labels("기타" to 0.99), classes))
        // 화면을 찍은 사진은 전용 모델이 통과시켜도 불통과
        assertEquals(MissionVerdict.FAILED, judge(labels("Screenshot" to 0.9), drink, labels("음료" to 0.99), classes))
        // 기본 모델이 이름표를 못 붙였어도 전용 모델로 판정함
        assertEquals(MissionVerdict.PASSED, judge(emptyList(), drink, labels("음료" to 0.9), classes))
    }

    @Test
    fun aMissionJudgedOnlyByTheCustomModel() {
        // 도서관의 책: 기본 이름표가 없어서 전용 모델의 "책" 분류로만 판정함
        val classes = setOf("책")
        assertEquals(MissionVerdict.PASSED, judge(labels("Paper" to 0.7), book, labels("책" to 0.91), classes))
        assertEquals(MissionVerdict.FAILED, judge(labels("Paper" to 0.7), book, labels("기타" to 0.91), classes))
        // 전용 모델이 실패했거나(null) 아무것도 못 붙였으면 판정 못 함
        assertEquals(MissionVerdict.UNKNOWN, judge(labels("Paper" to 0.7), book, null, classes))
        assertEquals(MissionVerdict.UNKNOWN, judge(labels("Paper" to 0.7), book, emptyList(), classes))
        // 지금은 전용 모델이 없어서 이어진 분류가 없음 → 책 임무는 판정하지 않는 임무
        assertEquals(emptyMap<String, Set<String>>(), CUSTOM_MISSION_CLASSES)
        assertEquals(false, missionFor("LIBRARY", 1, LocalDate.of(2026, 12, 9)).judged)
    }

    // ---------------- 모델 부르기 ----------------

    @Test
    fun judgingUsesWhatTheModelReturned() = runBlocking {
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { labels("Cup" to 0.8) }))
        assertEquals(MissionVerdict.FAILED, judgeWith(drink, default = { labels("Shoe" to 0.8) }))
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { emptyList() }))
    }

    @Test
    fun aFailingOrSlowModelMeansTheJudgeCouldNotTell() = runBlocking {
        // 모델이 실패함
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { error("모델을 읽지 못함") }))
        // 제한 시간 안에 끝나지 않음 (앱은 5초. 여기서는 짧게)
        val slow: suspend () -> List<MissionLabel> = {
            delay(5_000)
            labels("Cup" to 0.9)
        }
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = slow, timeoutMs = 50))
        assertEquals(5_000L, JUDGE_TIMEOUT_MS)
    }

    @Test
    fun aModelThatCannotBeLoadedMeansTheJudgeCouldNotTell() = runBlocking {
        // 네이티브 라이브러리나 클래스를 못 불러오면 Exception이 아니라 LinkageError가 남 → 앱이 죽지 않고 판정 못 함
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { throw UnsatisfiedLinkError("라이브러리 없음") }))
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { throw NoClassDefFoundError("클래스 없음") }))
        // 전용 모델만 못 불러왔으면 기본 모델의 판정 그대로
        val unloadable: suspend () -> List<MissionLabel> = { throw UnsatisfiedLinkError("라이브러리 없음") }
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { labels("Cup" to 0.8) }, custom = unloadable))
        // 그 밖의 Error는 삼키지 않음
        assertThrows(StackOverflowError::class.java) {
            runBlocking { judgeWith(drink, default = { throw StackOverflowError() }) }
        }
        Unit
    }

    @Test
    fun aFailingCustomModelLeavesTheDefaultModelsVerdict() = runBlocking {
        val broken: suspend () -> List<MissionLabel> = { error("전용 모델을 읽지 못함") }
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { labels("Cup" to 0.8) }, custom = broken))
        assertEquals(MissionVerdict.FAILED, judgeWith(drink, default = { labels("Shoe" to 0.8) }, custom = broken))
    }
}
