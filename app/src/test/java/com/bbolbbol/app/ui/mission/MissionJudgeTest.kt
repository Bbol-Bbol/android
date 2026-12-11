package com.bbolbbol.app.ui.mission

import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.zip.ZipFile

/** 임무 판정 규칙 (MissionJudge.kt)과 모델을 불러 판정하기 (MissionLabeler.kt의 judgeWith, MissionLabeler.warmUp) */
class MissionJudgeTest {
    private val drink = mission("CAFE_DRINK")
    private val dessert = mission("CAFE_DESSERT")
    private val seat = mission("STUDY_CAFE_SEAT")
    private val heritage = mission("HERITAGE_ROOF_SKY")
    private val book = mission("LIBRARY_BOOK") // 기본 모델 이름표가 없는 임무. 뽈뽈 전용 모델로만 판정함

    private val everyMission = missionsByCategory.values.flatten() + DEFAULT_MISSION

    /** 기본 모델로 판정하는 임무 (기본 모델 이름표가 있음) */
    private val defaultJudged = everyMission.filter { it.labels.isNotEmpty() }

    /** 기본 모델이 테이크아웃 잔을 잘못 본 이름표 (12-09 휴대폰 시험). 어느 임무의 이름표도 아님 */
    private val misread = labels("Musical instrument" to 0.94)

    private fun mission(code: String) = missionsByCategory.values.flatten().first { it.code == code }

    private fun labels(vararg pairs: Pair<String, Double>) = pairs.map { (text, confidence) -> MissionLabel(text, confidence.toFloat()) }

    /** 끝나지 않는 모델 (1분 뒤에야 답함). 제한 시간에 걸리거나, 결과가 필요 없어져서 그만두게 해야 끝남 */
    private fun never(vararg pairs: Pair<String, Double>): suspend () -> List<MissionLabel> = {
        delay(60_000)
        labels(*pairs)
    }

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
        // 아이스 아메리카노 테이크아웃 잔: Musical instrument 0.94로 봤고 Cup·Coffee는 나오지 않았음 → 기본 모델만으로는 음료 임무 불통과
        assertEquals(MissionVerdict.FAILED, judge(misread, drink))
        defaultJudged.forEach { assertEquals(it.code, MissionVerdict.FAILED, judge(misread, it)) }
        // 뽈뽈 전용 모델이 drink로 알아보면 통과
        assertEquals(MissionVerdict.PASSED, judge(misread, drink, labels("drink" to 0.93)))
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
        // 음식 사진에 흔히 붙던 넓은 이름표만 있는 사진, 핸드폰, 신발: 기본 모델로 판정하는 어느 임무도 통과하지 못함
        val photos = listOf(
            labels("Poster" to 0.7, "Food" to 0.8, "Tableware" to 0.7),
            labels("Poster" to 0.9),
            labels("Mobile phone" to 0.90),
            labels("Shoe" to 0.86),
        )
        photos.forEach { photo ->
            defaultJudged.forEach { assertEquals("${it.code} $photo", MissionVerdict.FAILED, judge(photo, it)) }
            // 전용 모델이 other(그 밖의 사진)로 봐도 마찬가지
            everyMission.forEach { assertNotEquals("${it.code} $photo", MissionVerdict.PASSED, judge(photo, it, labels("other" to 0.97))) }
        }
    }

    // ---------------- 뽈뽈 전용 모델 (분류 5개: book, dessert, drink, other, skytree) ----------------

    @Test
    fun eachCustomClassIsTiedToItsOwnMission() {
        assertEquals(
            mapOf(
                "CAFE_DRINK" to setOf("drink"),
                "CAFE_DESSERT" to setOf("dessert"),
                "LIBRARY_BOOK" to setOf("book"),
                "PARK_SKY_TREE" to setOf("skytree"),
            ),
            CUSTOM_MISSION_CLASSES,
        )
        CUSTOM_MISSION_CLASSES.forEach { (code, classes) ->
            val own = mission(code) // 표의 임무 코드는 모두 실제 임무
            assertTrue(code, own.usesCustomModel)
            classes.forEach { name ->
                // 기본 모델이 못 알아본 사진도 그 분류가 0.8 이상이면 통과
                assertEquals("$code $name", MissionVerdict.PASSED, judge(misread, own, labels(name to 0.8)))
                // 다른 임무는 그 분류가 아무리 높아도 통과하지 못함
                everyMission.filter { it.code != code }.forEach {
                    assertNotEquals("${it.code} $name", MissionVerdict.PASSED, judge(misread, it, labels(name to 0.99)))
                }
            }
        }
    }

    @Test
    fun theOtherClassPassesNoMission() {
        assertTrue(CUSTOM_MISSION_CLASSES.values.none { "other" in it })
        everyMission.forEach { assertNotEquals(it.code, MissionVerdict.PASSED, judge(misread, it, labels("other" to 0.99))) }
        assertEquals(MissionVerdict.FAILED, judge(misread, drink, labels("other" to 0.99)))
        assertEquals(MissionVerdict.FAILED, judge(emptyList(), book, labels("other" to 0.99)))
    }

    @Test
    fun theHeritageMissionDoesNotUseTheCustomModel() {
        // 지붕과 하늘: 지붕이 있어야 하는 임무라서 skytree(하늘과 나무)를 잇지 않음 → 전용 모델을 부르지 않고, 결과가 있어도 보지 않음
        assertFalse(heritage.usesCustomModel)
        assertEquals(MissionVerdict.FAILED, judge(misread, heritage, labels("skytree" to 0.99)))
        assertEquals(MissionVerdict.UNKNOWN, judge(emptyList(), heritage, labels("skytree" to 0.99)))
        assertEquals(MissionVerdict.PASSED, judge(labels("Roof" to 0.7), heritage, labels("other" to 0.99)))
        // 전용 모델을 쓰는 임무는 표의 넷뿐
        assertEquals(
            setOf("CAFE_DRINK", "CAFE_DESSERT", "LIBRARY_BOOK", "PARK_SKY_TREE"),
            everyMission.filter { it.usesCustomModel }.map { it.code }.toSet(),
        )
    }

    @Test
    fun theCustomModelPassesFromPointEightAndEitherModelIsEnough() {
        // 기본 모델은 불통과 + 전용 모델 0.8 이상 = 통과 (경계: 0.8은 통과, 0.79는 불통과)
        assertEquals(0.8f, CUSTOM_LABEL_CONFIDENCE)
        assertEquals(MissionVerdict.PASSED, judge(misread, drink, labels("drink" to 0.8, "other" to 0.2)))
        assertEquals(MissionVerdict.FAILED, judge(misread, drink, labels("drink" to 0.79, "other" to 0.21)))
        assertEquals(MissionVerdict.FAILED, judge(misread, drink, labels("dessert" to 0.95, "drink" to 0.05)))
        // 분류 이름은 모델이 준 그대로 견줌 (기본 모델 이름표와 달리 대소문자를 가림)
        assertEquals(MissionVerdict.FAILED, judge(misread, drink, labels("Drink" to 0.95)))
        // 기본 모델이 통과시켰으면 전용 모델이 아니라고 해도 통과
        assertEquals(MissionVerdict.PASSED, judge(labels("Cup" to 0.7), drink, labels("other" to 0.99)))
        // 화면을 찍은 사진은 전용 모델이 통과시켜도 불통과
        assertEquals(MissionVerdict.FAILED, judge(labels("Screenshot" to 0.9), drink, labels("drink" to 0.99)))
        // 기본 모델이 이름표를 못 붙였어도 전용 모델로 판정함
        assertEquals(MissionVerdict.PASSED, judge(emptyList(), drink, labels("drink" to 0.9)))
        assertEquals(MissionVerdict.FAILED, judge(emptyList(), drink, labels("other" to 0.9)))
        // 전용 모델을 쓰지 않으면(null. 전용 모델을 못 쓰는 기기) 기본 모델의 판정 그대로
        assertEquals(MissionVerdict.FAILED, judge(misread, drink, null))
        assertEquals(MissionVerdict.PASSED, judge(labels("Cup" to 0.7), drink, null))
        // 두 모델 모두 결과가 없으면 판정 못 함
        assertEquals(MissionVerdict.UNKNOWN, judge(emptyList(), drink, null))
        assertEquals(MissionVerdict.UNKNOWN, judge(emptyList(), drink, emptyList()))
    }

    @Test
    fun theLibraryBookIsJudgedOnlyByTheCustomModel() {
        // 도서관의 책: 기본 이름표가 없어서 전용 모델의 book 분류로만 판정함. 표에 이어져 있어서 판정하는 임무임
        assertTrue(book.labels.isEmpty())
        assertTrue(book.judged)
        assertEquals(book, missionFor("LIBRARY", 1, LocalDate.of(2026, 12, 9)))
        assertEquals(MissionVerdict.PASSED, judge(labels("Paper" to 0.7), book, labels("book" to 0.91)))
        assertEquals(MissionVerdict.PASSED, judge(emptyList(), book, labels("book" to 0.8)))
        assertEquals(MissionVerdict.FAILED, judge(labels("Paper" to 0.7), book, labels("book" to 0.79, "other" to 0.21)))
        assertEquals(MissionVerdict.FAILED, judge(labels("Paper" to 0.7), book, labels("dessert" to 0.91)))
        // 전용 모델의 결과가 없거나(null) 아무것도 못 붙였으면 판정 못 함: 기본 모델로는 책을 알 수 없음
        assertEquals(MissionVerdict.UNKNOWN, judge(labels("Paper" to 0.7), book, null))
        assertEquals(MissionVerdict.UNKNOWN, judge(labels("Paper" to 0.7), book, emptyList()))
        // 화면을 찍은 사진은 책으로 봐도 불통과
        assertEquals(MissionVerdict.FAILED, judge(labels("Screenshot" to 0.7), book, labels("book" to 0.99)))
    }

    @Test
    fun theModelFileInTheAppHasTheClassNamesOfTheTable() {
        // 앱에 넣은 모델 파일 (app/src/main/assets/ml/). 단위 테스트는 app 폴더에서 돎
        val model = File("src/main/assets", CUSTOM_MODEL_ASSET)
        assertTrue("모델 파일이 없음: ${model.absolutePath}", model.isFile)
        fun names(lines: List<String>) = lines.map { it.trim() }.filter { it.isNotEmpty() }
        // 모델 파일에 든 이름표(메타데이터의 labels.txt. ML Kit이 분류 이름으로 돌려줌)는 출력 순서대로 이 다섯
        val zip = runCatching { ZipFile(model) }.getOrNull()
        assertNotNull("모델 파일에 메타데이터(이름표 파일)가 붙어 있지 않음: ${model.name}", zip)
        val inModel = zip!!.use {
            val entry = it.getEntry("labels.txt")
            assertNotNull("모델 파일에 이름표 파일(labels.txt)이 들어 있지 않음: ${model.name}", entry)
            names(it.getInputStream(entry).bufferedReader().readLines())
        }
        assertEquals(listOf("book", "dessert", "drink", "other", "skytree"), inModel)
        // 옆에 같이 둔 labels.txt도 같은 내용
        assertEquals(inModel, names(File(model.parentFile, "labels.txt").readLines()))
        // 표에 적은 분류는 모두 모델에 있는 이름
        CUSTOM_MISSION_CLASSES.values.flatten().forEach { assertTrue(it, it in inModel) }
    }

    // ---------------- 모델이 결과를 못 냈을 때 (judgeBoth) ----------------

    @Test
    fun withoutAModelsResultTheVerdictIsNeverAGuess() {
        val drinkSeen = labels("drink" to 0.9)
        // 기본 모델의 결과가 없으면 판정 못 함: 전용 모델이 알아봐도 전용 모델만으로는 판정하지 않음 (화면을 찍은 사진인지 모름)
        assertEquals(MissionVerdict.UNKNOWN, judgeBoth(null, drink, usesCustom = true) { drinkSeen })
        assertEquals(MissionVerdict.UNKNOWN, judgeBoth(null, drink, usesCustom = false) { null })
        // 기본 모델만으로 결과가 정해지면 전용 모델의 결과를 받으러 가지 않음: 통과, 화면을 찍은 사진, 전용 모델을 안 쓰는 임무
        var asked = 0
        assertEquals(MissionVerdict.PASSED, judgeBoth(labels("Cup" to 0.7), drink, usesCustom = true) { asked++; null })
        assertEquals(MissionVerdict.FAILED, judgeBoth(labels("Screenshot" to 0.9), drink, usesCustom = true) { asked++; drinkSeen })
        assertEquals(MissionVerdict.FAILED, judgeBoth(misread, heritage, usesCustom = false) { asked++; drinkSeen })
        assertEquals(0, asked)
        // 전용 모델의 결과가 없으면 판정 못 함: 통과였을 수도 있어서 기본 모델의 불통과로 못 박지 않음
        assertEquals(MissionVerdict.UNKNOWN, judgeBoth(misread, drink, usesCustom = true) { null })
        assertEquals(MissionVerdict.UNKNOWN, judgeBoth(emptyList(), drink, usesCustom = true) { null })
        assertEquals(MissionVerdict.UNKNOWN, judgeBoth(labels("Paper" to 0.7), book, usesCustom = true) { null })
        // 두 결과가 다 있으면 합쳐서 판정
        assertEquals(MissionVerdict.PASSED, judgeBoth(misread, drink, usesCustom = true) { drinkSeen })
        assertEquals(MissionVerdict.FAILED, judgeBoth(misread, drink, usesCustom = true) { labels("other" to 0.9) })
        assertEquals(MissionVerdict.PASSED, judgeBoth(emptyList(), drink, usesCustom = true) { drinkSeen })
        // 전용 모델을 못 쓰는 기기(usesCustom = false)에서는 기본 모델의 판정 그대로
        assertEquals(MissionVerdict.FAILED, judgeBoth(misread, drink, usesCustom = false) { null })
        assertEquals(MissionVerdict.UNKNOWN, judgeBoth(labels("Paper" to 0.7), book, usesCustom = false) { null })
    }

    @Test
    fun aBrokenCustomModelTurnsItsMissionsBackToTheDefaultModel() {
        assertFalse(customModelBroken)
        try {
            customModelBroken = true
            // 어느 임무에도 전용 모델을 부르지 않음
            assertTrue(everyMission.none { it.usesCustomModel })
            // 도서관의 책은 전용 모델로만 판정하던 임무라서 판정 없는 임무로 돌아감 → 보상 칸에 받을 수 없는 임무 보너스를 보이지 않음
            assertFalse(book.judged)
            assertNull(missionReward(MissionUi(current = book), done = null, photo = null, completedToday = false, now = LocalDateTime.of(2026, 12, 10, 9, 0)))
            // 기본 모델 이름표가 있는 임무는 그대로 판정하는 임무 (기본 모델만으로)
            assertEquals(defaultJudged, everyMission.filter { it.judged })
            assertTrue(drink.judged)
        } finally {
            customModelBroken = false
        }
        assertTrue(book.judged)
        assertTrue(book.usesCustomModel)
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
        // 전용 모델만 못 불러왔을 때: 기본 모델이 통과시킨 사진은 그대로 통과
        val unloadable: suspend () -> List<MissionLabel> = { throw UnsatisfiedLinkError("라이브러리 없음") }
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { labels("Cup" to 0.8) }, custom = unloadable))
        // 그 밖의 Error는 삼키지 않음
        assertThrows(StackOverflowError::class.java) {
            runBlocking { judgeWith(drink, default = { throw StackOverflowError() }) }
        }
        Unit
    }

    @Test
    fun bothModelsAreAskedAndEitherCanPass() = runBlocking {
        // 기본 모델은 테이크아웃 잔을 못 알아보고 전용 모델이 drink로 알아봄 → 통과
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { misread }, custom = { labels("drink" to 0.8) }))
        assertEquals(MissionVerdict.FAILED, judgeWith(drink, default = { misread }, custom = { labels("drink" to 0.79) }))
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { labels("Cup" to 0.8) }, custom = { labels("other" to 0.99) }))
        assertEquals(MissionVerdict.PASSED, judgeWith(book, default = { labels("Paper" to 0.7) }, custom = { labels("book" to 0.9) }))
        assertEquals(MissionVerdict.FAILED, judgeWith(book, default = { labels("Paper" to 0.7) }, custom = { labels("other" to 0.9) }))
        // 둘 다 아무것도 못 붙이면 판정 못 함
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { emptyList() }, custom = { emptyList() }))
    }

    @Test
    fun eachModelHasItsOwnTimeLimit() = runBlocking {
        // 기본 모델이 통과시키면 전용 모델을 기다리지 않음: 전용 모델이 끝나지 않아도 바로 통과 (제한 시간 5초를 다 쓰지 않음)
        assertEquals(
            MissionVerdict.PASSED,
            withTimeout(2_000) { judgeWith(drink, default = { labels("Cup" to 0.8) }, custom = never("drink" to 0.9)) },
        )
        // 화면을 찍은 사진도 기본 모델만으로 정해짐
        assertEquals(
            MissionVerdict.FAILED,
            withTimeout(2_000) { judgeWith(drink, default = { labels("Screenshot" to 0.9) }, custom = never("drink" to 0.9)) },
        )
        // 기본 모델이 시간 안에 못 끝내면 판정 못 함: 전용 모델이 알아봐도 전용 모델만으로는 판정하지 않음
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = never("Cup" to 0.9), custom = { labels("drink" to 0.9) }, timeoutMs = 50))
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(book, default = never("Paper" to 0.9), custom = { labels("book" to 0.9) }, timeoutMs = 50))
        // 전용 모델이 시간 안에 못 끝내면 판정 못 함: 통과였을 수도 있어서 기본 모델의 불통과로 못 박지 않음
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { misread }, custom = never("drink" to 0.9), timeoutMs = 50))
        assertEquals(MissionVerdict.UNKNOWN, judgeWith(book, default = { labels("Paper" to 0.7) }, custom = never("book" to 0.9), timeoutMs = 50))
        // 전용 모델이 제한 시간 안에만 끝나면 그 결과로 판정함 (기본 모델보다 늦어도)
        val late: suspend () -> List<MissionLabel> = {
            delay(30)
            labels("drink" to 0.9)
        }
        assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { misread }, custom = late, timeoutMs = 2_000))
        // 전용 모델을 안 쓰는 임무(문화유산)는 전용 모델을 돌리지도 기다리지도 않음
        var asked = false
        val unused: suspend () -> List<MissionLabel> = {
            asked = true
            delay(60_000)
            labels("skytree" to 0.9)
        }
        assertEquals(MissionVerdict.FAILED, withTimeout(2_000) { judgeWith(heritage, default = { misread }, custom = unused) })
        assertFalse(asked)
    }

    @Test
    fun aFailingCustomModelNeverMakesAFailedVerdict() = runBlocking {
        // 전용 모델 파일이 없거나 읽지 못함(ML Kit이 예외로 알림), 클래스나 라이브러리를 못 불러옴 → 앱이 죽지 않음
        val broken: List<suspend () -> List<MissionLabel>> = listOf(
            { error("전용 모델을 읽지 못함") },
            { throw java.io.FileNotFoundException("ml/mission_model.tflite") },
            { throw UnsatisfiedLinkError("라이브러리 없음") },
            { throw NoClassDefFoundError("클래스 없음") },
        )
        broken.forEach { custom ->
            // 기본 모델이 통과시킨 사진은 그대로 통과
            assertEquals(MissionVerdict.PASSED, judgeWith(drink, default = { labels("Cup" to 0.8) }, custom = custom))
            // 기본 모델이 못 찾은 사진: 전용 모델이 통과시켰을 수도 있어서 불통과가 아니라 판정 못 함
            assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { labels("Shoe" to 0.8) }, custom = custom))
            assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { misread }, custom = custom))
            assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { emptyList() }, custom = custom))
            // 책은 전용 모델로만 판정해서, 전용 모델이 없으면 판정 못 함
            assertEquals(MissionVerdict.UNKNOWN, judgeWith(book, default = { labels("Paper" to 0.7) }, custom = custom))
            // 화면을 찍은 사진은 전용 모델과 상관없이 불통과
            assertEquals(MissionVerdict.FAILED, judgeWith(drink, default = { labels("Screenshot" to 0.9) }, custom = custom))
            // 두 모델이 모두 실패해도 판정 못 함으로 끝남
            assertEquals(MissionVerdict.UNKNOWN, judgeWith(drink, default = { error("기본 모델도 읽지 못함") }, custom = custom))
        }
    }

    @Test
    fun failuresAreReportedAndOnlyACustomModelFailingAloneCountsAsBroken() = runBlocking {
        val errors = mutableListOf<String>()
        var broken = 0
        suspend fun judged(
            mission: PlaceMission,
            default: suspend () -> List<MissionLabel>,
            custom: suspend () -> List<MissionLabel>,
            timeoutMs: Long = JUDGE_TIMEOUT_MS,
        ) = judgeWith(
            mission, default, custom, timeoutMs,
            onError = { isCustom, error -> errors += "${if (isCustom) "전용" else "기본"}: ${error.message}" },
            onCustomBroken = { broken++ },
        )
        val paper: suspend () -> List<MissionLabel> = { labels("Paper" to 0.7) }

        // 기본 모델은 사진을 읽었는데 전용 모델이 실패함 → 실패를 알리고, 못 쓰는 모델로 봄
        assertEquals(MissionVerdict.UNKNOWN, judged(book, paper, { error("모델 파일 없음") }))
        assertEquals(listOf("전용: 모델 파일 없음"), errors)
        assertEquals(1, broken)
        assertEquals(MissionVerdict.UNKNOWN, judged(drink, { misread }, { throw UnsatisfiedLinkError("라이브러리 없음") }))
        assertEquals(listOf("전용: 모델 파일 없음", "전용: 라이브러리 없음"), errors)
        assertEquals(2, broken)
        // 시간 안에 못 끝낸 것은 실패도 고장도 아님
        assertEquals(MissionVerdict.UNKNOWN, judged(book, paper, never("book" to 0.9), timeoutMs = 50))
        // 잘 돌았으면 알리지 않음
        assertEquals(MissionVerdict.PASSED, judged(book, paper, { labels("book" to 0.9) }))
        assertEquals(2, errors.size)
        assertEquals(2, broken)
        // 기본 모델도 실패했으면(사진을 못 읽었을 수 있음) 둘 다 알리지만, 전용 모델을 못 쓰는 것으로 보지는 않음
        val defaultFailsLater: suspend () -> List<MissionLabel> = {
            delay(30)
            error("사진을 읽지 못함")
        }
        assertEquals(MissionVerdict.UNKNOWN, judged(book, defaultFailsLater, { error("사진을 읽지 못함") }))
        assertEquals(listOf("전용: 사진을 읽지 못함", "기본: 사진을 읽지 못함"), errors.drop(2))
        assertEquals(2, broken)
    }

    // ---------------- 모델 미리 불러 두기 (MissionLabeler.warmUp) ----------------

    /** 미리 불러 달라고 하면 warmed에 이름을 적는 가짜 모델. fail이 있으면 그 예외를 던짐 */
    private fun fakeModel(name: String, warmed: MutableList<String>, fail: Throwable? = null) = object : LabelModel {
        override suspend fun label(image: InputImage): List<MissionLabel> = emptyList()

        override fun warmUp() {
            warmed += name
            fail?.let { throw it }
        }
    }

    @Test
    fun warmingUpLoadsTheModelsTheMissionWillUse() {
        val warmed = mutableListOf<String>()
        val labeler = MissionLabeler(fakeModel("기본", warmed), fakeModel("전용", warmed), log = { })
        fun warmedFor(mission: PlaceMission?): List<String> {
            warmed.clear()
            labeler.warmUp(mission)
            return warmed.toList()
        }
        // 전용 모델도 쓰는 임무는 둘 다, 기본 모델만 쓰는 임무는 기본 모델만
        assertEquals(listOf("기본", "전용"), warmedFor(drink))
        assertEquals(listOf("기본", "전용"), warmedFor(book)) // 책도 기본 모델을 돌림 (화면을 찍은 사진인지 봄)
        assertEquals(listOf("기본"), warmedFor(heritage))
        assertEquals(listOf("기본"), warmedFor(seat))
        // 판정 없는 임무와 임무를 아직 모를 때는 아무것도 부르지 않음
        assertEquals(emptyList<String>(), warmedFor(mission("MOVIE_POSTER")))
        assertEquals(emptyList<String>(), warmedFor(DEFAULT_MISSION))
        assertEquals(emptyList<String>(), warmedFor(null))
        // 전용 모델이 없으면(null) 기본 모델만
        warmed.clear()
        MissionLabeler(fakeModel("기본", warmed), customModel = null, log = { }).warmUp(drink)
        assertEquals(listOf("기본"), warmed)
    }

    @Test
    fun aModelThatCannotBeWarmedUpIsOnlyLogged() {
        val warmed = mutableListOf<String>()
        val logged = mutableListOf<String>()
        val labeler = MissionLabeler(
            fakeModel("기본", warmed, fail = UnsatisfiedLinkError("라이브러리 없음")),
            fakeModel("전용", warmed, fail = IllegalStateException("모델 파일 없음")),
            log = { logged += it },
        )
        labeler.warmUp(drink) // 예외가 밖으로 나오지 않고, 기본 모델이 실패해도 전용 모델까지 부름
        assertEquals(listOf("기본", "전용"), warmed)
        assertEquals(listOf("기본 모델 실패: UnsatisfiedLinkError: 라이브러리 없음", "전용 모델 실패: IllegalStateException: 모델 파일 없음"), logged)
        // 미리 부르다 실패한 것만으로는 전용 모델을 못 쓰는 기기로 적지 않음 (판정할 때 다시 봄)
        assertFalse(customModelBroken)
    }
}
