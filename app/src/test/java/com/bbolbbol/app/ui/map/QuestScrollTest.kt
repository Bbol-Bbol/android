package com.bbolbbol.app.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.ApiResponse
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.ui.mission.MissionReward
import com.bbolbbol.app.ui.theme.BbolColors
import com.bbolbbol.app.ui.theme.QuestDoneGray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * 퀘스트 의뢰서(QuestScroll.kt)의 목표 줄과 줄 끝의 점수, 큰 버튼, 주소 줄, 분류 칩 줄, 맨 아래 버튼 줄, 도장 자리의 규칙과
 * 두루마리를 언제 올리는지(MapScreen.kt의 scrollReady)를 확인함
 */
class QuestScrollTest {
    // PlaceDetailTest와 같은 GET /places/1 응답 (첫 방문, 사진 보너스 있음, 반경 300m)
    private val body = """{"success":true,"code":"COMMON200","message":"요청 성공","data":{"placeId":1,"name":"경복궁","category":"HERITAGE","categoryName":"유적지","address":"서울 종로구 세종로 1-1","roadAddress":"서울 종로구 사직로 161","phone":null,"lat":37.5796,"lng":126.977,"radius":300,"notifyRadius":400,"kakaoPlaceUrl":"https://example.com/sample-place/1","rewardPoint":300,"expectedPoint":300,"photoBonusAvailable":true,"isHot":true,"hotType":"CURATED","completedCount":2,"visitedBefore":false,"isCompleted":false,"myLastCompletedAt":null}}"""
    private val first = Network.json.decodeFromString<ApiResponse<PlaceDetail>>(body).data!!

    @Test
    fun goalsShowDistanceOnlyWhileInProgress() {
        // 수락 전: 거리를 알아도 붙이지 않음
        assertEquals("도착하기", questGoals(false, false, accepted = false, distance = 1200f, radius = 300)[0].text)
        // 진행 중, 반경 밖: 남은 거리
        assertEquals("도착하기 · 남은 거리 1.2km", questGoals(false, false, accepted = true, distance = 1200f, radius = 300)[0].text)
        // 진행 중, 반경 안
        assertEquals("도착하기 · 도착했어요!", questGoals(false, false, accepted = true, distance = 120f, radius = 300)[0].text)
        // 도착 인증 끝: 체크되고 거리는 안 붙음
        val done = questGoals(true, false, accepted = true, distance = 120f, radius = 300)
        assertEquals("도착하기", done[0].text)
        assertTrue(done[0].done)
        assertFalse(done[1].done)
        assertTrue(questGoals(true, true, accepted = true, distance = null, radius = 300)[1].done)
    }

    @Test
    fun theBigButtonFollowsTheQuestState() {
        // 수락 전: [퀘스트 수락]
        assertEquals(QuestAction.ACCEPT, questAction(arrived = false, accepted = false))
        // 진행 중: [도착 완료 | 퀘스트 포기]
        assertEquals(QuestAction.CHECK_IN, questAction(arrived = false, accepted = true))
        // 도착 인증을 끝낸 곳(방금 인증, 오늘 인증해 둔 곳): 꺼진 [도착 완료]도 안내 글도 두지 않음
        assertEquals(QuestAction.NONE, questAction(arrived = true, accepted = false))
        // 인증은 끝났는데 진행 중으로 남아 있으면 [퀘스트 포기]에는 닿을 수 있게 함
        assertEquals(QuestAction.GIVE_UP, questAction(arrived = true, accepted = true))
    }

    @Test
    fun theAddressLineShowsTheDistanceOnlyBeforeAccepting() {
        // 수락 전: 주소 줄에 거리를 붙임
        assertEquals("350m", addressDistance(350f, arrived = false, accepted = false))
        assertEquals("1.2km", addressDistance(1200f, arrived = false, accepted = false))
        // 수락하면 목표 첫 줄에 남은 거리가 붙으므로 주소 줄에서는 뺌 (같은 거리가 두 번 나오지 않게)
        assertNull(addressDistance(350f, arrived = false, accepted = true))
        assertEquals("도착하기 · 남은 거리 350m", questGoals(false, false, accepted = true, distance = 350f, radius = 300)[0].text)
        // 도착 인증을 끝냈거나 내 위치를 모르면 없음
        assertNull(addressDistance(350f, arrived = true, accepted = false))
        assertNull(addressDistance(null, arrived = false, accepted = false))
    }

    @Test
    fun theAddressLineDropsOnlyTheLeadingCityName() {
        // 서버가 주는 모양 그대로: 맨 앞의 시·도만 뗌
        assertEquals("동작구 노량진로 150", shortAddress("서울 동작구 노량진로 150"))
        assertEquals("종로구 사직로 161", shortAddress("서울특별시 종로구 사직로 161"))
        assertEquals("중구 세종대로 110", shortAddress("서울시 중구 세종대로 110"))
        assertEquals("종로구 사직로 161", shortAddress(first.roadAddress ?: first.address))
        // 앞뒤와 사이의 빈칸이 여럿이어도 같음
        assertEquals("종로구 사직로 161", shortAddress("  서울   종로구 사직로 161 "))
        // 시·도로 시작하지 않으면 그대로 ("서울역"처럼 서울로 시작하는 다른 낱말, 주소 가운데의 "서울"도 건드리지 않음)
        assertEquals("동작구 노량진로 150", shortAddress("동작구 노량진로 150"))
        assertEquals("서울역 앞 광장", shortAddress("서울역 앞 광장"))
        assertEquals("경기 과천시 서울대공원로 102", shortAddress("경기 과천시 서울대공원로 102"))
        // 주소가 한 토막뿐이면 그대로 (떼면 빈 줄이 됨)
        assertEquals("서울", shortAddress("서울"))
        assertEquals("서울특별시 ", shortAddress("서울특별시 "))
        assertEquals("", shortAddress(""))
    }

    @Test
    fun thePlaceNameBreaksOnlyAtSpacesAndBeforeAnOpeningBracket() {
        val joiner = "\u2060" // 줄바꿈 금지 문자 (폭 없음)
        // 붙어 있는 글자 사이마다 넣고, 띄어쓰기 앞뒤에는 넣지 않음 → 띄어쓰기에서만 줄이 바뀜
        assertEquals("경${joiner}복${joiner}궁", keepWordsTogether("경복궁"))
        assertEquals("스${joiner}타${joiner}벅${joiner}스 노${joiner}량${joiner}진${joiner}역${joiner}점", keepWordsTogether("스타벅스 노량진역점"))
        // 보이는 글자는 그대로
        assertEquals("스타벅스 노량진역점", keepWordsTogether("스타벅스 노량진역점").replace(joiner, ""))
        // 여는 괄호 앞에는 넣지 않음 → 괄호까지 붙여 쓴 이름이 낱말 가운데가 아니라 괄호 앞에서 다음 줄로 넘어감 ("마로니에공원 / (대학로)").
        // 괄호와 그 안의 글, 닫는 괄호는 붙어 있음
        assertEquals("마${joiner}로${joiner}니${joiner}에${joiner}공${joiner}원(${joiner}대${joiner}학${joiner}로${joiner})", keepWordsTogether("마로니에공원(대학로)"))
        assertEquals("마로니에공원(대학로)", keepWordsTogether("마로니에공원(대학로)").replace(joiner, ""))
        // 띄어 쓴 괄호는 전과 같음 (띄어쓰기에서 줄이 바뀜), 괄호로 시작하는 글은 맨 앞에 아무것도 넣지 않음
        assertEquals("서${joiner}울${joiner}숲 (${joiner}성${joiner}수${joiner})", keepWordsTogether("서울숲 (성수)"))
        assertEquals("(${joiner}주${joiner})${joiner}뽈${joiner}뽈", keepWordsTogether("(주)뽈뽈"))
        assertEquals("A", keepWordsTogether("A"))
        assertEquals("", keepWordsTogether(""))
    }

    @Test
    fun theStampsSitInTheTopCornersClearOfTheTitleAndTheChipRow() {
        // 시연에서 잘 보이게 키운 도장: 72dp보다 작게 하지 않음
        assertTrue(STAMP_SIZE >= 72.dp)
        // 360dp 폭 화면: 종이 폭 316dp, 제목 줄(발바닥 포함 약 150dp)이 가운데 → 양옆에 83dp씩 빔. 도장이 제목 줄에 닿지 않음
        assertTrue(STAMP_SIDE + STAMP_SIZE <= 83.dp)
        // 분류 칩 줄은 종이 위에서 약 88dp 아래에서 시작: 도장이 칩 줄(과 그 아래 주소 줄, 목표 줄)을 덮지 않음
        assertTrue(STAMP_TOP + STAMP_SIZE <= 88.dp)
        // 도장이 찍힌 의뢰서의 장소 이름은 도장의 안쪽 끝보다 안쪽에서 시작 (이름이 도장 밑으로 들어가지 않음)
        assertTrue(PAPER_SIDE_PADDING + STAMPED_NAME_PADDING > STAMP_SIDE + STAMP_SIZE)
        // 그래도 이름에 150dp는 남김 (22sp 글자 일곱 자 안팎. 종이 안쪽 폭 = 316 - 좌우 여백)
        assertTrue(316.dp - (PAPER_SIDE_PADDING + STAMPED_NAME_PADDING) * 2 >= 150.dp)
    }

    @Test
    fun theBottomButtonsShareThePaperWidth() {
        // 두 칸 [파티 퀘스트 | 카카오맵]: 똑같이 나눠도 둘 다 들어가면 반반
        assertEquals(listOf(405, 405), paperButtonWidths(listOf(276, 231), total = 810))
        // 세 칸 [카드 공유 | 파티 퀘스트 | 카카오맵]: 똑같이 나누면(264) 가운데 칸이 모자람 → 저마다 필요한 폭 + 남는 폭(42)을 똑같이(14씩)
        assertEquals(listOf(257, 290, 245), paperButtonWidths(listOf(243, 276, 231), total = 792))
        // 필요한 폭의 합이 더 큼(큰 글자 설정): 필요한 폭에 비례해 줄임
        assertEquals(listOf(200, 400, 200), paperButtonWidths(listOf(300, 600, 300), total = 800))
        // 어느 경우든 합은 늘 total (버튼 줄이 종이 폭을 꽉 채움). 나눗셈에서 남은 px는 앞 칸부터
        assertEquals(listOf(34, 33, 33), paperButtonWidths(listOf(10, 10, 10), total = 100))
        assertEquals(listOf(41, 31, 28), paperButtonWidths(listOf(40, 30, 28), total = 100))
        assertEquals(listOf(34, 34, 32), paperButtonWidths(listOf(50, 50, 48), total = 100))
        listOf(listOf(243, 276, 231), listOf(276, 231), listOf(500, 100, 700), listOf(1)).forEach { wanted ->
            listOf(0, 1, 97, 792, 1080).forEach { total -> assertEquals("$wanted / $total", total, paperButtonWidths(wanted, total).sum()) }
        }
        // 버튼이 하나면 전체 폭, 없으면 빈 목록. 폭이 음수로 와도 죽지 않음
        assertEquals(listOf(300), paperButtonWidths(listOf(120), total = 300))
        assertEquals(emptyList<Int>(), paperButtonWidths(emptyList(), total = 300))
        assertEquals(listOf(0, 0), paperButtonWidths(listOf(10, 10), total = -5))
    }

    @Test
    fun theCertifiedChipCountsEveryonesCheckIns() {
        assertEquals("인증 2", certifiedChip(first.completedCount))
        assertEquals("인증 1", certifiedChip(1))
        assertEquals("인증 1,204", certifiedChip(1204)) // 천 단위 쉼표
        // 아직 아무도 인증하지 않은 곳에는 칩을 붙이지 않음
        assertNull(certifiedChip(0))
        assertNull(certifiedChip(-1))
    }

    @Test
    fun goalPointsUseExpectedThenActualPoints() {
        // 인증 전 첫 방문: 예상 점수 + 명세의 사진 보너스 50점
        assertEquals(GoalPoints("+300점", "+50점"), goalPoints(first, null))
        // 재방문: 사진 보너스 없음
        val revisit = first.copy(visitedBefore = true, expectedPoint = 150, photoBonusAvailable = false)
        assertEquals(GoalPoints("+150점", "보너스 없음"), goalPoints(revisit, null))
        // 인증 뒤: 서버가 준 값 (장소 상세의 예상 값이 달라도 서버 값을 씀)
        val done = CompletionResponse(completionId = 9, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        assertEquals(GoalPoints("+300점", "+50점"), goalPoints(first.copy(isCompleted = true, visitedBefore = true, expectedPoint = 150), done))
    }

    @Test
    fun aReopenedPlaceShowsTheVisitPointFromTheActivityLogNotTheNextVisitPoint() {
        // 오늘 첫 방문으로 300점을 받은 곳을 다시 엶: 상세의 expectedPoint(150)는 다음에 올 때의 점수라 도착하기 줄에 쓰지 않음
        val reopened = first.copy(isCompleted = true, visitedBefore = true, expectedPoint = 150)
        // 활동 일지를 아직 못 받음: 방문 점수를 모름
        assertNull(goalPoints(reopened, null).visit)
        // 일지를 받음 (사진 전이라 그 인증의 점수 = 방문 점수)
        assertEquals("+300점", goalPoints(reopened, null, todayEarned = 300).visit)
        // 사진이 이미 올라가 있으면 일지의 점수에 보너스가 섞여 있어서 방문 점수만 알 수 없음
        assertNull(goalPoints(reopened, null, todayEarned = 380, photoAlready = true).visit)
        // 인증 전에는 일지 값을 넘겨도 쓰지 않음
        assertEquals("+300점", goalPoints(first, null, todayEarned = 999).visit)
    }

    // 오늘 인증해 둔 경복궁(장소 점수 300)을 다시 엶. 서버는 오늘 인증한 곳의 상세에 photoBonusAvailable = false를 줌
    private val completedToday = first.copy(isCompleted = true, visitedBefore = true, expectedPoint = 150, photoBonusAvailable = false)
    private val photoDeadline = LocalDateTime.of(2026, 12, 10, 15, 5) // 14:05에 인증 + 1시간
    private val inTime = LocalDateTime.of(2026, 12, 10, 14, 30)
    private val tooLate = LocalDateTime.of(2026, 12, 10, 15, 6)

    @Test
    fun aReopenedPlaceTellsTheFirstVisitFromTheLoggedPoint() {
        // 사진을 올리기 전의 일지 점수 = 방문 점수: 전액이면 첫 방문, 절반이면 재방문 (서버 CompletionPolicy.earnedPoint)
        assertEquals(true, reopenedFirstVisit(completedToday, 300))
        assertEquals(false, reopenedFirstVisit(completedToday, 150))
        // 일지를 못 받았거나 어느 쪽도 아니면 모름
        assertNull(reopenedFirstVisit(completedToday, null))
        assertNull(reopenedFirstVisit(completedToday, 200))
        // 홀수 점수의 절반은 내림 (서버와 같게)
        assertEquals(true, reopenedFirstVisit(completedToday.copy(rewardPoint = 75), 75))
        assertEquals(false, reopenedFirstVisit(completedToday.copy(rewardPoint = 75), 37))
        assertNull(reopenedFirstVisit(completedToday.copy(rewardPoint = 75), 38))
        // 점수가 없는 장소는 전액과 절반이 같아서 가릴 수 없음
        assertNull(reopenedFirstVisit(completedToday.copy(rewardPoint = 0), 0))
    }

    @Test
    fun thePhotoBonusOfAReopenedFirstVisitStaysOpenUntilTheDeadline() {
        // 첫 방문(일지 점수 = 전액)이고 마감 전: 상세가 보너스 없음이라고 해도 사진을 올리면 50점을 받음. 마감 시각 정각까지
        assertEquals(PHOTO_BONUS_POINT, openPhotoBonus(completedToday, null, todayEarned = 300, deadline = photoDeadline, now = inTime))
        assertEquals(PHOTO_BONUS_POINT, openPhotoBonus(completedToday, null, todayEarned = 300, deadline = photoDeadline, now = photoDeadline))
        // 마감이 지남: 없음
        assertEquals(0, openPhotoBonus(completedToday, null, todayEarned = 300, deadline = photoDeadline, now = tooLate))
        // 재방문이 확실함(일지 점수 = 절반): 없음. 마감과 상관없음
        assertEquals(0, openPhotoBonus(completedToday, null, todayEarned = 150, deadline = photoDeadline, now = inTime))
        assertEquals(0, openPhotoBonus(completedToday, null, todayEarned = 150, deadline = null, now = inTime))
        // 모름: 일지를 못 받음, 일지의 점수가 전액도 절반도 아님, 첫 방문인데 마감 시각을 모름
        assertNull(openPhotoBonus(completedToday, null, todayEarned = null, deadline = null, now = inTime))
        assertNull(openPhotoBonus(completedToday, null, todayEarned = 200, deadline = photoDeadline, now = inTime))
        assertNull(openPhotoBonus(completedToday, null, todayEarned = 300, deadline = null, now = inTime))
        // 인증 전: 장소 상세를 따름 (일지 값이나 마감을 넘겨도 쓰지 않음)
        assertEquals(PHOTO_BONUS_POINT, openPhotoBonus(first, null, todayEarned = 150, deadline = photoDeadline, now = tooLate))
        val revisit = first.copy(visitedBefore = true, expectedPoint = 150, photoBonusAvailable = false)
        assertEquals(0, openPhotoBonus(revisit, null, todayEarned = null, deadline = null, now = inTime))
        // 방금 인증함: 서버가 준 값
        val done = CompletionResponse(completionId = 9, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        assertEquals(50, openPhotoBonus(completedToday, done, todayEarned = null, deadline = null, now = inTime))
        assertEquals(0, openPhotoBonus(completedToday, done.copy(isFirstVisit = false, earnedPoint = 150, photoBonusPoint = 0), null, null, inTime))
    }

    @Test
    fun theReopenedPhotoRowSaysNoBonusOnlyWhenThatIsKnown() {
        // 의뢰서가 하는 대로: 지금 올리면 받을 사진 보너스를 한 번 셈해서 넘김
        fun points(todayEarned: Int?, now: LocalDateTime = inTime, mission: MissionReward? = null) = goalPoints(
            completedToday, null, mission, todayEarned = todayEarned, openBonus = openPhotoBonus(completedToday, null, todayEarned, photoDeadline, now),
        )
        // 첫 방문, 마감 전: 사진을 올리면 실제로 받는 50점 (12-10까지는 "보너스 없음"이었음). 판정하는 임무가 있으면 임무 보너스와 더함
        assertEquals(GoalPoints("+300점", "+50점"), points(300))
        assertEquals("+80점", points(300, mission = MissionReward.Open(30)).photo)
        // 재방문이 확실함: 사진 보너스 없음. 임무 보너스는 받을 수 있음
        assertEquals(GoalPoints("+150점", "보너스 없음"), points(150))
        assertEquals("+30점", points(150, mission = MissionReward.Open(30)).photo)
        // 첫 방문인데 마감이 지남: 받을 보너스가 없음. 임무가 있으면 임무 칸과 같이 "시간 지남"
        assertEquals("보너스 없음", points(300, now = tooLate).photo)
        assertEquals("시간 지남", points(300, now = tooLate, mission = MissionReward.Expired).photo)
        // 일지를 못 받음: 첫 방문이었는지 몰라서 줄 끝을 비움 ("보너스 없음"이라고 단정하지 않음). 값을 안 넘겨도 같음
        assertEquals(GoalPoints(null, null), points(null))
        assertEquals(GoalPoints(null, null), goalPoints(completedToday, null))
        // 마감 시각을 안 넘기면 첫 방문이어도 모름, 재방문은 마감 없이도 앎
        assertEquals(GoalPoints("+300점", null), goalPoints(completedToday, null, todayEarned = 300))
        assertEquals(GoalPoints("+150점", "보너스 없음"), goalPoints(completedToday, null, todayEarned = 150))
        // 사진이 이미 올라가 있는데 받은 보너스를 모름: 지금 받을 수 있는 값으로 채우지 않음
        assertNull(goalPoints(completedToday, null, todayEarned = 300, photoAlready = true, openBonus = PHOTO_BONUS_POINT).photo)
        // 목표 줄은 모르는 줄만 점수 없이 그림
        assertEquals(listOf("+300점", null), questGoals(true, false, false, null, 300, points = GoalPoints("+300점", null)).map { it.point })
    }

    @Test
    fun goalsCarryThePointsAtTheRightEndUnlessTheEarnedBoxShowsThem() {
        val goals = questGoals(false, false, accepted = true, distance = 1200f, radius = 300, points = goalPoints(first, null))
        assertEquals(QuestGoal("도착하기 · 남은 거리 1.2km", done = false, point = "+300점"), goals[0])
        assertEquals(QuestGoal("사진 남기기", done = false, point = "+50점"), goals[1])
        // 받은 점수 칸이 따로 있으면(다 끝남) 줄에는 점수를 붙이지 않음: 같은 숫자가 두 번 나오지 않게
        val finished = questGoals(true, true, accepted = false, distance = null, radius = 300, points = null)
        assertEquals(listOf(null, null), finished.map { it.point })
        // 방문 점수를 모르면 그 줄만 비움
        assertEquals(listOf(null, "+50점"), questGoals(true, false, false, null, 300, points = GoalPoints(null, "+50점")).map { it.point })
    }

    @Test
    fun theRevisitChipShowsOnlyWhenTheVisitIsKnownToBeARevisit() {
        // 첫 방문: 칩 없음
        assertFalse(revisitChip(first, null))
        // 전에 온 적이 있는 곳 (인증 전): 점수가 낮고 사진 보너스가 없는 까닭을 알림
        val revisit = first.copy(visitedBefore = true, expectedPoint = 150, photoBonusAvailable = false)
        assertTrue(revisitChip(revisit, null))
        // 방금 인증함: 서버가 알려 준 값을 따름 (인증 뒤에는 상세의 visitedBefore가 늘 true라서 그것으로는 알 수 없음)
        val done = CompletionResponse(completionId = 9, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        val afterCheckIn = first.copy(isCompleted = true, visitedBefore = true)
        assertFalse(revisitChip(afterCheckIn, done))
        assertTrue(revisitChip(afterCheckIn, done.copy(isFirstVisit = false, earnedPoint = 150, photoBonusPoint = 0)))
        // 오늘 인증해 둔 곳을 다시 엶: 그 인증이 첫 방문이었는지 알 수 없어서 붙이지 않음
        assertFalse(revisitChip(afterCheckIn, null))
    }

    @Test
    fun theDoneTodayChipShowsForAPlaceCompletedTodayOrJustCheckedIn() {
        // 아직 인증 전: 칩 없음
        assertFalse(doneTodayChip(first, null))
        // 오늘 인증해 둔 장소를 다시 엶
        assertTrue(doneTodayChip(first.copy(isCompleted = true), null))
        // 이 시트에서 방금 도착 인증에 성공함 (장소 상세가 아직 옛 값이어도 칩이 보임)
        val done = CompletionResponse(completionId = 9, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        assertTrue(doneTodayChip(first, done))
        assertTrue(doneTodayChip(first.copy(isCompleted = true), done))
    }

    @Test
    fun theDoneTodayChipTextIsReadableOnTheGrayOfTheCompletedPin() {
        // WCAG 대비 = (밝은 쪽 + 0.05) / (어두운 쪽 + 0.05). 보통 글자는 4.5:1 이상이어야 읽기 좋음
        fun contrast(a: Color, b: Color): Float {
            val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
            return (light + 0.05f) / (dark + 0.05f)
        }
        // 칩 글자색 = 기본 글자색(onSurface, 진한 남보라)
        assertTrue(contrast(QuestDoneGray, BbolColors.onSurface) >= 4.5f)
        // 흰 글씨는 이 회색 위에서 3:1도 안 돼서 쓰지 않음
        assertTrue(contrast(QuestDoneGray, Color.White) < 3f)
    }

    @Test
    fun theScrollWaitsForTodaysRecordOnlyWhenThePlaceWasCompletedToday() {
        // 상세를 아직 못 받음: 기다림. 못 받은 것으로 끝났으면(오류 글만 보임) 바로 올림
        assertFalse(MapUiState().scrollReady())
        assertTrue(MapUiState(detailError = "인터넷 연결을 확인해 주세요.").scrollReady())
        // 인증 안 한 곳: 상세만 받으면 올림 (찾을 인증 기록이 없음)
        assertTrue(MapUiState(detail = first).scrollReady())
        // 오늘 인증해 둔 곳을 다시 엶: 그 인증의 기록 찾기가 끝날 때까지 기다림 (받은 점수 칸이나 [사진 올리기]가 종이를 펼친 뒤에 생기지 않게)
        val reopened = MapUiState(detail = first.copy(isCompleted = true, visitedBefore = true))
        assertFalse(reopened.scrollReady())
        assertTrue(reopened.copy(todayLookupDone = true).scrollReady())
        // 찾는 도중에 온 값(활동 일지의 사진·점수)만으로는 올리지 않음: 포인트 내역까지 받아야 끝남
        assertFalse(reopened.copy(photoAlready = true, todayEarned = 380).scrollReady())
        assertFalse(reopened.copy(photoFor = 9, todayEarned = 300).scrollReady())
        // 기록 찾기가 실패로 끝나도(찾은 값 없음) 끝난 것이라 올림: 영영 안 뜨는 일이 없음
        assertTrue(reopened.copy(todayLookupDone = true, photoFor = null, todayEarned = null).scrollReady())
        // 이 시트에서 방금 인증함: 이미 떠 있는 시트이고 기록은 찾지 않으므로 기다리게 하지 않음
        val done = CompletionResponse(completionId = 9, placeId = 1, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50)
        assertTrue(reopened.copy(checkIn = done).scrollReady())
        // 시트를 닫거나 다른 장소를 열면 처음으로: 앞 장소의 "끝남"이 다음 장소로 넘어가지 않음
        val next = reopened.copy(todayLookupDone = true).withoutSheet()
        assertFalse(next.todayLookupDone)
        assertFalse(next.scrollReady())
        assertFalse(next.copy(detail = first.copy(placeId = 2, isCompleted = true)).scrollReady())
    }
}
