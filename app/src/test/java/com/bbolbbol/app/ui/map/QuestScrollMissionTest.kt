package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.PhotoUploadResponse
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.PointHistoryItem
import com.bbolbbol.app.ui.mission.DEFAULT_MISSION
import com.bbolbbol.app.ui.mission.EarlierBonus
import com.bbolbbol.app.ui.mission.MISSION_BONUS_POINT
import com.bbolbbol.app.ui.mission.MissionReport
import com.bbolbbol.app.ui.mission.MissionResult
import com.bbolbbol.app.ui.mission.MissionReward
import com.bbolbbol.app.ui.mission.MissionUi
import com.bbolbbol.app.ui.mission.MissionVerdict
import com.bbolbbol.app.ui.mission.PhotoUpload
import com.bbolbbol.app.ui.mission.earlierBonus
import com.bbolbbol.app.ui.mission.missionFor
import com.bbolbbol.app.ui.mission.missionReward
import com.bbolbbol.app.ui.mission.missionStamped
import com.bbolbbol.app.ui.mission.openPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 퀘스트 의뢰서에 얹은 장소 임무의 글 (QuestScroll.kt의 questGoals·goalPoints, MapScreen.kt의 photoButtonText·photoHint·celebrationLines)과
 * 사진 판정·올리기가 끝났을 때의 화면 상태 (MapScreen.kt의 afterJudging·afterUpload), 시트를 닫을 때 임무 상태를 비우는지 (MapUiState.withoutSheet).
 * 임무 규칙 자체는 ui/mission/의 테스트가 봄
 */
class QuestScrollMissionTest {
    private val day = LocalDate.of(2026, 12, 9)
    private val now = LocalDateTime.of(2026, 12, 9, 14, 20)

    private fun detail(category: String, visitedBefore: Boolean = false, completed: Boolean = false) = PlaceDetail(
        placeId = 7, name = "뽈뽈 카페", category = category, categoryName = "카페", address = "서울 종로구 세종로 1", lat = 37.57, lng = 126.97,
        radius = 100, kakaoPlaceUrl = "https://place.map.kakao.com/1", rewardPoint = 300, expectedPoint = if (visitedBefore) 150 else 300,
        photoBonusAvailable = !visitedBefore, isHot = false, completedCount = 0, visitedBefore = visitedBefore, isCompleted = completed,
    )

    private fun checkIn(firstVisit: Boolean = true, missionBonusPoint: Int? = 30) = CompletionResponse(
        completionId = 41, placeId = 7, isFirstVisit = firstVisit, earnedPoint = if (firstVisit) 300 else 150, totalPoint = 1300,
        photoBonusPoint = if (firstVisit) 50 else 0, missionBonusPoint = missionBonusPoint, missionDeadline = missionBonusPoint?.let { "2026-12-09T15:05:00" },
    )

    private val cafeMission = missionFor("CAFE", 7, day)
    private val movieMission = missionFor("MOVIE", 7, day) // 판정 없는 임무

    // ---------------- 목표 둘째 줄 ----------------

    @Test
    fun theSecondGoalIsTheMissionSentence() {
        val goals = questGoals(arrived = false, photoDone = false, accepted = false, distance = null, radius = 100, photoGoal = cafeMission.goal)
        assertEquals("도착하기", goals[0].text)
        assertTrue(goals[1].text in setOf("음료 한 잔 찍기", "디저트 찍기"))
        assertNull(goals[1].point) // 줄 끝의 점수는 따로 넘김 (goalPoints). 안 넘기면 없음
        assertFalse(goals[1].done)
        // 판정 없는 임무도 문장은 보임
        assertEquals("오늘 본 영화 포스터 찍기", questGoals(false, false, false, null, 100, photoGoal = movieMission.goal)[1].text)
        // 임무를 아직 모르거나(상세를 받는 중) 모르는 카테고리면 전과 같은 "사진 남기기"
        assertEquals("사진 남기기", questGoals(false, false, false, null, 100)[1].text)
        assertEquals("사진 남기기", questGoals(false, false, false, null, 100, photoGoal = DEFAULT_MISSION.goal)[1].text)
    }

    @Test
    fun theSecondGoalIsCheckedByTheUploadNotByTheMission() {
        // 임무를 해냈는지와 상관없이 사진을 올렸으면 체크 (임무 불통과로 그냥 올려도 체크)
        assertTrue(questGoals(arrived = true, photoDone = true, accepted = false, distance = null, radius = 100, photoGoal = cafeMission.goal)[1].done)
        assertFalse(questGoals(arrived = true, photoDone = false, accepted = false, distance = null, radius = 100, photoGoal = cafeMission.goal)[1].done)
    }

    // ---------------- 목표 줄 끝의 점수 ----------------

    @Test
    fun aJudgedMissionAddsThePhotoAndMissionBonusOnTheSecondGoal() {
        val first = detail("CAFE")
        // 인증 전: 사진 보너스 50점 + 앱에 정해 둔 임무 30점을 둘째 줄에 합쳐서
        val before = missionReward(MissionUi(current = cafeMission), done = null, photo = null, completedToday = false, now = now)
        assertEquals(GoalPoints("+300점", "+${PHOTO_BONUS_POINT + MISSION_BONUS_POINT}점"), goalPoints(first, null, before))
        // 재방문: 사진 보너스는 없어도 임무 보너스는 있음
        val revisit = detail("CAFE", visitedBefore = true)
        assertEquals(GoalPoints("+150점", "+30점"), goalPoints(revisit, null, before))
        // 그 밖의 둘째 줄 글 (첫 방문 인증 = 사진 보너스 50점)
        assertEquals("시간 지남", goalPoints(first, checkIn(), MissionReward.Expired).photo)
        assertEquals("+50점", goalPoints(first, checkIn(), MissionReward.Missed).photo)
        assertEquals("+80점", goalPoints(first, checkIn(), MissionReward.Earned(30)).photo)
        assertEquals("+80점", goalPoints(first, checkIn(), MissionReward.Open(30)).photo)
        // 재방문 인증 = 사진 보너스 없음
        assertEquals("보너스 없음", goalPoints(revisit, checkIn(firstVisit = false), MissionReward.Missed).photo)
        assertEquals("+30점", goalPoints(revisit, checkIn(firstVisit = false), MissionReward.Earned(30)).photo)
        // 방금 인증했으면 첫 줄은 서버가 준 방문 점수
        assertEquals("+150점", goalPoints(revisit, checkIn(firstVisit = false), MissionReward.Earned(30)).visit)
        // 도서관의 책도 판정하는 임무(뽈뽈 전용 모델)라서 둘째 줄이 합계가 됨
        val library = missionReward(MissionUi(current = missionFor("LIBRARY", 7, day)), done = null, photo = null, completedToday = false, now = now)
        assertEquals(GoalPoints("+300점", "+${PHOTO_BONUS_POINT + MISSION_BONUS_POINT}점"), goalPoints(detail("LIBRARY"), null, library))
    }

    @Test
    fun withoutAJudgedMissionOrOnAnOldServerTheSecondGoalShowsOnlyThePhotoBonus() {
        val plain = GoalPoints("+300점", "+50점")
        // 판정 없는 임무(영화관)
        val movie = missionReward(MissionUi(current = movieMission), null, null, completedToday = false, now = now)
        assertNull(movie)
        assertEquals(plain, goalPoints(detail("MOVIE"), null, movie))
        // 임무를 모르는 옛 서버: 방금 한 인증의 응답에 임무 점수가 없음
        val oldServer = checkIn(missionBonusPoint = null)
        val hidden = missionReward(MissionUi(current = cafeMission), oldServer, null, completedToday = true, now = now)
        assertNull(hidden)
        assertEquals(plain, goalPoints(detail("CAFE"), oldServer, hidden))
        // 임무 칸을 안 넘기면 전과 같음
        assertEquals(plain, goalPoints(detail("CAFE"), null))
    }

    // ---------------- [사진 올리기] 버튼과 안내 ----------------

    @Test
    fun thePhotoButtonNamesTheBonusesThatCanStillBeEarned() {
        val first = checkIn()
        val revisit = checkIn(firstVisit = false)
        assertEquals("사진 올리고 최대 +80점 받기", photoButtonText(first, uploading = false, judging = false, missionPoint = 30))
        assertEquals("임무 사진 올리고 +30점 받기", photoButtonText(revisit, uploading = false, judging = false, missionPoint = 30))
        // 오늘 인증해 둔 장소를 다시 엶 (사진 보너스가 있는지는 모름)
        assertEquals("임무 사진 올리고 +30점 받기", photoButtonText(null, uploading = false, judging = false, missionPoint = 30))
        // 임무 보너스를 받을 수 없으면(판정 없는 임무, 시간이 지남, 옛 서버) 전과 같음
        assertEquals("사진 올리고 +50점 받기", photoButtonText(first, uploading = false))
        assertEquals("사진 올리기", photoButtonText(revisit, uploading = false))
        assertEquals("사진 올리기", photoButtonText(null, uploading = false))
    }

    @Test
    fun thePhotoButtonOfAReopenedFirstVisitNamesTheSameBonusAsTheGoalRow() {
        // 오늘 첫 방문으로 인증해 둔 곳(일지 점수 300 = 장소 점수 전액)을 1시간 안에 다시 엶:
        // 사진 줄의 점수(goalPoints)와 버튼이 같은 사진 보너스를 씀 (QuestScroll.kt의 openPhotoBonus)
        val reopened = detail("CAFE", visitedBefore = true, completed = true)
        val deadline = LocalDateTime.of(2026, 12, 9, 15, 5)
        val open = openPhotoBonus(reopened, null, todayEarned = 300, deadline = deadline, now = now)
        assertEquals("+50점", goalPoints(reopened, null, todayEarned = 300, openBonus = open).photo)
        assertEquals("사진 올리고 +50점 받기", photoButtonText(null, uploading = false, photoPoint = open ?: 0))
        // 판정하는 임무가 있으면 둘 다 합계
        assertEquals("+80점", goalPoints(reopened, null, MissionReward.Open(30), todayEarned = 300, openBonus = open).photo)
        assertEquals("사진 올리고 최대 +80점 받기", photoButtonText(null, uploading = false, missionPoint = 30, photoPoint = open ?: 0))
        // 마감이 지났거나, 재방문이거나, 첫 방문이었는지 모르면 버튼은 사진 보너스를 말하지 않음
        val late = openPhotoBonus(reopened, null, todayEarned = 300, deadline = deadline, now = LocalDateTime.of(2026, 12, 9, 15, 6))
        val revisit = openPhotoBonus(reopened, null, todayEarned = 150, deadline = deadline, now = now)
        val unknown = openPhotoBonus(reopened, null, todayEarned = null, deadline = null, now = now)
        assertEquals(listOf(0, 0, null), listOf(late, revisit, unknown))
        listOf(late, revisit, unknown).forEach { assertEquals("사진 올리기", photoButtonText(null, uploading = false, photoPoint = it ?: 0)) }
        assertEquals("임무 사진 올리고 +30점 받기", photoButtonText(null, uploading = false, missionPoint = 30, photoPoint = revisit ?: 0))
    }

    @Test
    fun thePhotoButtonShowsJudgingAndUploading() {
        assertEquals("뽈뽈이 사진을 보는 중…", photoButtonText(checkIn(), uploading = false, judging = true, missionPoint = 30))
        assertEquals("사진 올리는 중...", photoButtonText(checkIn(), uploading = true, judging = false, missionPoint = 30))
    }

    @Test
    fun thePhotoHintKeepsOnlyTheDeadline() {
        // 점수는 목표 줄과 버튼 글자에 나오므로 안내에는 기한만: 방금 인증했고 받을 점수(사진 보너스나 임무 보너스)가 있으면 1시간 안에 올려야 함
        val bonus = "1시간 안에 올려야 점수를 받아요."
        assertEquals(bonus, photoHint(checkIn(), missionPoint = 30))
        assertEquals(bonus, photoHint(checkIn(firstVisit = false), missionPoint = 30)) // 재방문도 임무 보너스는 1시간 안에
        assertEquals(bonus, photoHint(checkIn())) // 임무 보너스는 없어도 첫 방문 사진 보너스가 있음
        // 재방문이고 받을 임무 보너스도 없으면 기한 없이 올릴 수 있음
        assertEquals("사진을 올리면 활동 일지에 남아요.", photoHint(checkIn(firstVisit = false)))
        // 오늘 인증해 둔 장소를 다시 엶: 첫 방문이었는지 몰라서 서버 규칙(첫 방문 사진은 1시간 뒤 거절)을 알림. 임무 점수가 있어도 같은 글
        val reopened = "첫 방문 사진은 인증 뒤 1시간 안에만 올릴 수 있어요."
        assertEquals(reopened, photoHint(null))
        assertEquals(reopened, photoHint(null, missionPoint = 30))
        // 어느 안내든 한 문장
        listOf(bonus, reopened, photoHint(checkIn(firstVisit = false))).forEach { hint -> assertEquals(hint, 1, hint.count { it == '.' }) }
    }

    @Test
    fun theHintStopsPromisingTheBonusAfterTheDeadline() {
        // 인증하고 1시간이 지나면 임무 칸이 "시간 지남"이 되고, 버튼에서 임무 점수가 빠지고 안내도 점수를 말하지 않음
        val ui = MissionUi(current = cafeMission, deadline = LocalDateTime.of(2026, 12, 9, 15, 5))
        val revisit = checkIn(firstVisit = false)
        val open = missionReward(ui, revisit, null, completedToday = true, now = now).openPoint()
        val late = missionReward(ui, revisit, null, completedToday = true, now = LocalDateTime.of(2026, 12, 9, 15, 6)).openPoint()
        assertEquals(30, open)
        assertEquals(0, late)
        assertEquals("임무 사진 올리고 +30점 받기", photoButtonText(revisit, uploading = false, judging = false, missionPoint = open))
        assertEquals("사진 올리기", photoButtonText(revisit, uploading = false, judging = false, missionPoint = late))
        assertEquals("1시간 안에 올려야 점수를 받아요.", photoHint(revisit, open))
        assertEquals("사진을 올리면 활동 일지에 남아요.", photoHint(revisit, late))
    }

    // ---------------- 축하 창 ----------------

    @Test
    fun theCelebrationMentionsTheMissionBonus() {
        assertEquals(
            listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요.", "임무까지 해내면 30점을 더 받아요."),
            celebrationLines(checkIn(), missionPoint = 30),
        )
        // 재방문도 임무 보너스는 받을 수 있음
        assertEquals(
            listOf("재방문 150점을 받았어요!", "임무 사진을 올리면 30점을 더 받아요."),
            celebrationLines(checkIn(firstVisit = false), missionPoint = 30),
        )
        // 받을 수 없으면 전과 같음
        assertEquals(listOf("첫 방문 300점을 받았어요!", "사진을 올리면 50점을 더 받아요."), celebrationLines(checkIn()))
        assertEquals(listOf("재방문 150점을 받았어요!"), celebrationLines(checkIn(firstVisit = false), missionPoint = 0))
    }

    // ---------------- 사진 판정이 끝났을 때 ----------------

    /** 인증 41에 사진을 올리려고 찍어서 판정하는 중인 시트 */
    private val judging = MapUiState(photoFor = 41, mission = MissionUi(current = cafeMission, judging = true))

    @Test
    fun theVerdictOpensTheResultDialog() {
        val result = MissionResult(cafeMission, MissionVerdict.PASSED)
        val shown = judging.afterJudging(41, result)
        assertEquals(result, shown.mission.result)
        assertFalse(shown.mission.judging)
        assertNull(shown.photoError)
        assertEquals(41L, shown.photoFor) // 아직 올리지 않았으니 [사진 올리기]는 그대로
        assertNull(shown.photo)
        // 판정 못 함도 결과 창을 띄움 (저절로 올리지 않음)
        val unknown = MissionResult(cafeMission, MissionVerdict.UNKNOWN)
        assertEquals(unknown, judging.afterJudging(41, unknown).mission.result)
        assertFalse(judging.afterJudging(41, unknown).uploadingPhoto)
    }

    @Test
    fun theVerdictIsDroppedWhenTheSheetWasClosedOrAnotherPlaceOpened() {
        val result = MissionResult(cafeMission, MissionVerdict.PASSED)
        // 판정 중에 시트를 닫음: 사진을 올릴 인증이 없어짐
        val closed = judging.withoutSheet()
        assertEquals(closed, closed.afterJudging(41, result))
        assertNull(closed.afterJudging(41, result).mission.result)
        // 판정 중에 다른 장소를 엶: 그 장소의 인증(52)에는 앞 장소의 결과 창을 띄우지 않음
        val other = MapUiState(photoFor = 52, mission = MissionUi(current = movieMission))
        assertEquals(other, other.afterJudging(41, result))
    }

    @Test
    fun anUnreadablePhotoAsksToRetake() {
        val failed = judging.afterJudging(41, result = null)
        assertEquals("사진을 읽지 못했어요. 다시 찍어 주세요.", failed.photoError)
        assertFalse(failed.mission.judging)
        assertNull(failed.mission.result)
        assertEquals(41L, failed.photoFor)
    }

    // ---------------- 사진 올리기가 끝났을 때 ----------------

    private val uploading = MapUiState(photoFor = 41, uploadingPhoto = true, mission = MissionUi(current = cafeMission))

    private fun uploaded(missionBonusPoint: Int?, reported: MissionReport?) = Result.success(
        PhotoUpload(PhotoUploadResponse(completionId = 41, bonusPoint = 50, totalPoint = 1380, missionBonusPoint = missionBonusPoint), reported),
    )

    @Test
    fun aPassedMissionUploadShowsTheBonusAndTheStamp() {
        val passed = MissionReport(cafeMission.code, passed = true)
        val done = uploading.afterUpload(41, uploaded(30, passed))
        assertFalse(done.uploadingPhoto)
        assertNull(done.photoFor) // 올렸으니 버튼을 치움
        assertEquals(30, done.photo?.missionBonusPoint)
        assertEquals(passed, done.mission.reported)
        assertTrue(missionStamped(done.photo, done.mission.reported))
        assertEquals(MissionReward.Earned(30), missionReward(done.mission, checkIn(), done.photo, completedToday = true, now = now))
        // 임무 없이 올렸거나(판정 못 함, 안전장치로 다시 올림) 불통과면 도장이 없음
        val plain = uploading.afterUpload(41, uploaded(0, null))
        assertNull(plain.mission.reported)
        assertFalse(missionStamped(plain.photo, plain.mission.reported))
        val failed = uploading.afterUpload(41, uploaded(0, MissionReport(cafeMission.code, passed = false)))
        assertFalse(missionStamped(failed.photo, failed.mission.reported))
        // 임무를 모르는 옛 서버: 통과로 올렸어도 도장과 임무 칸이 없음
        val oldServer = uploading.afterUpload(41, uploaded(null, passed))
        assertFalse(missionStamped(oldServer.photo, oldServer.mission.reported))
        assertNull(missionReward(oldServer.mission, checkIn(missionBonusPoint = null), oldServer.photo, completedToday = true, now = now))
    }

    @Test
    fun aFailedUploadKeepsTheButtonUnlessThePhotoCanNeverBeUploaded() {
        // 인터넷 끊김, 입력값 오류(임무 없이 다시 올린 것도 거절됨): 다시 올릴 수 있게 버튼을 둠
        val offline = uploading.afterUpload(41, Result.failure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요.")))
        assertEquals(41L, offline.photoFor)
        assertEquals("인터넷 연결을 확인해 주세요.", offline.photoError)
        assertFalse(offline.uploadingPhoto)
        assertNull(offline.photo)
        val invalid = ApiException("COMMON400", "입력값을 다시 확인해 주세요.")
        assertFalse(photoClosed(invalid)) // 입력값 오류는 "더 올릴 수 없음"이 아님
        assertEquals(41L, uploading.afterUpload(41, Result.failure(invalid)).photoFor)
        // 이미 올렸거나 마감이 지났으면 버튼을 치움
        val closed = uploading.afterUpload(41, Result.failure(ApiException("COMPLETION4091", "이미 사진을 올렸습니다.")))
        assertNull(closed.photoFor)
        assertEquals("이 인증에는 이미 사진을 올렸어요.", closed.photoError)
    }

    @Test
    fun aFinishedQuestShowsOneEarnedScoreInsteadOfThePointsOnTheGoals() {
        val done = CompletionResponse(completionId = 41, placeId = 7, isFirstVisit = true, earnedPoint = 300, totalPoint = 1300, photoBonusPoint = 50, missionBonusPoint = 30)
        // 사진 전: 받은 점수 칸 없이 목표 줄의 점수 그대로
        assertNull(earnedSummary(done, null, null, photoAlready = false, earlier = null))
        // 이 시트에서 임무 사진까지 올림
        val photo = PhotoUploadResponse(completionId = 41, bonusPoint = 50, totalPoint = 1380, missionBonusPoint = 30)
        assertEquals(EarnedSummary(380, "방문 300 · 사진 50 · 임무 30"), earnedSummary(done, photo, null, photoAlready = false, earlier = null))
        // 재방문 + 임무 못 함 + 옛 서버(missionBonusPoint 없음): 방문 점수만
        val revisit = done.copy(isFirstVisit = false, earnedPoint = 150, photoBonusPoint = 0)
        assertEquals(EarnedSummary(150, "방문 150"), earnedSummary(revisit, photo.copy(bonusPoint = 0, missionBonusPoint = null), null, photoAlready = false, earlier = null))
        // 다시 연 장소에서 이제 사진을 올림: 방문 점수는 활동 일지(사진 전이라 방문 점수만)
        assertEquals(EarnedSummary(380, "방문 300 · 사진 50 · 임무 30"), earnedSummary(null, photo, 300, photoAlready = false, earlier = null))
        // 다시 연 장소에 사진이 이미 있음: 활동 일지 합계에서 보너스를 빼서 방문 점수
        assertEquals(EarnedSummary(380, "방문 300 · 사진 50 · 임무 30"), earnedSummary(null, null, 380, photoAlready = true, earlier = EarlierBonus(photo = 50, mission = 30, passed = true)))
        // 포인트 내역을 못 받아 사진 보너스를 모름: 합계만
        assertEquals(EarnedSummary(380, ""), earnedSummary(null, null, 380, photoAlready = true, earlier = EarlierBonus(photo = null, mission = 30, passed = true)))
        // 사진이 이미 있다는 것(4091)만 알고 받은 점수는 모름: 목표 줄의 점수 그대로
        assertNull(earnedSummary(done, null, null, photoAlready = true, earlier = null))
    }

    @Test
    fun aCheckInTurnsBothTheSearchedPinAndTheOpenedFarPinGray() {
        val near = Place(placeId = 1, name = "가까운 곳", lat = 37.5, lng = 126.9, isHot = false, isCompleted = false)
        val far = Place(placeId = 9, name = "먼 곳", lat = 37.6, lng = 127.0, isHot = false, isCompleted = false)
        // 목록·길잡이로 연 먼 장소는 검색 결과(places)에 없고 selected가 핀이 됨
        val farOpened = MapUiState(places = listOf(near), selected = far).markedCompleted(9)
        assertTrue(farOpened.selected!!.isCompleted)
        assertFalse(farOpened.places.single().isCompleted)
        // 검색 결과에 있는 장소는 둘 다 바뀜
        val nearOpened = MapUiState(places = listOf(near), selected = near).markedCompleted(1)
        assertTrue(nearOpened.places.single().isCompleted)
        assertTrue(nearOpened.selected!!.isCompleted)
        // 시트를 닫았으면(selected 없음) 검색 결과만
        assertNull(MapUiState(places = listOf(near)).markedCompleted(1).selected)
    }

    @Test
    fun reopeningAPlaceWhosePhotoIsUploadedKeepsTheMissionStampFromThePointHistory() {
        // 오늘 인증하고 임무 사진까지 올린 장소를 닫았다 다시 엶: 활동 일지에는 임무 결과가 없어서 포인트 내역으로 찾음
        val histories = listOf(
            PointHistoryItem(historyId = 3, type = "MISSION_BONUS", point = 30, completionId = 41, placeId = 7, placeName = "카공족", category = "STUDY_CAFE", createdAt = "2026-12-10T01:21:24"),
            PointHistoryItem(historyId = 2, type = "PHOTO_BONUS", point = 50, completionId = 41, placeId = 7, placeName = "카공족", category = "STUDY_CAFE", createdAt = "2026-12-10T01:21:24"),
            PointHistoryItem(historyId = 1, type = "PHOTO_BONUS", point = 50, completionId = 40, placeId = 8, placeName = "이공커피", category = "CAFE", createdAt = "2026-12-10T00:33:25"),
        )
        val earlier = earlierBonus(histories, 41)
        assertEquals(EarlierBonus(photo = 50, mission = 30, passed = true), earlier)
        assertEquals(EarlierBonus(photo = 50, mission = 0), earlierBonus(histories, 40)) // 임무는 못 하고 사진 보너스만
        assertEquals(EarlierBonus(photo = 0, mission = 0), earlierBonus(histories, 99))

        // 서버 19는 활동 일지 줄에 임무 결과를 줌: 그 값을 먼저 쓰고, 사진 보너스는 포인트 내역에서
        val log = CompletionLogItem(completionId = 41, placeId = 7, photoUrl = "/p.jpg", missionCode = "STUDY_CAFE_SEAT", missionPassed = true, missionBonusPoint = 30)
        assertEquals(EarlierBonus(photo = 50, mission = 30, passed = true), earlierBonus(log, histories))
        assertEquals(EarlierBonus(photo = null, mission = 30, passed = true), earlierBonus(log, null)) // 포인트 내역을 못 받음
        // 통과했는데 1시간이 지나 0점: 도장은 찍고 칸은 "시간 지남"
        val late = earlierBonus(log.copy(missionBonusPoint = 0), null)
        assertTrue(missionStamped(null, null, late))
        assertEquals(MissionReward.Expired, missionReward(MissionUi(current = cafeMission, earlier = late), null, null, completedToday = true, now = now, photoAlready = true))
        // 불통과로 올림: 도장 없음
        assertFalse(missionStamped(null, null, earlierBonus(log.copy(missionPassed = false, missionBonusPoint = 0), null)))
        // 옛 서버(활동 일지에 임무 칸 없음): 포인트 내역의 MISSION_BONUS로만 앎
        assertEquals(earlier, earlierBonus(CompletionLogItem(completionId = 41, placeId = 7, photoUrl = "/p.jpg"), histories))

        val reopened = MissionUi(current = cafeMission, earlier = earlier)
        // 도장과 둘째 줄의 "+80점"(사진 50 + 임무 30)이 그대로 보임.
        // 첫 줄의 방문 점수는 비움: 일지의 합계(380)에 보너스가 섞여 있어서 방문 점수만 알 수 없음 (화면에서는 받은 점수 칸이 대신 보임)
        assertTrue(missionStamped(null, null, earlier))
        val reward = missionReward(reopened, null, null, completedToday = true, now = now, photoAlready = true)
        assertEquals(MissionReward.Earned(30), reward)
        assertEquals(
            GoalPoints(null, "+80점"),
            goalPoints(detail("CAFE", completed = true), null, reward, photoEarned = earlier.photo, todayEarned = 380, photoAlready = true),
        )
        // 임무 보너스가 없었으면 도장도 임무 칸도 없음 (받은 사진 보너스만)
        val photoOnly = MissionUi(current = cafeMission, earlier = earlierBonus(histories, 40))
        assertFalse(missionStamped(null, null, photoOnly.earlier))
        assertNull(missionReward(photoOnly, null, null, completedToday = true, now = now, photoAlready = true))
        assertEquals("+50점", goalPoints(detail("CAFE", completed = true), null, null, photoEarned = 50, todayEarned = 350, photoAlready = true).photo)
        // 포인트 내역을 아직 못 받았으면(earlier == null) 전처럼 도장 없음
        assertFalse(missionStamped(null, null, null))
        assertNull(missionReward(MissionUi(current = cafeMission), null, null, completedToday = true, now = now, photoAlready = true))
    }

    @Test
    fun aPhotoThatWasAlreadyUploadedCountsAsDoneWithoutMissionRewards() {
        // 앞서 올린 것이 서버에는 닿았는데 응답만 못 받고 다시 올리면 "이미 올렸음"(COMPLETION4091)이 옴
        val checkedIn = uploading.copy(checkIn = checkIn(), mission = MissionUi(current = cafeMission, deadline = LocalDateTime.of(2026, 12, 9, 15, 5)))
        assertEquals(MissionReward.Open(30), missionReward(checkedIn.mission, checkedIn.checkIn, null, completedToday = true, now = now)) // 올리기 전에는 +30점
        val already = checkedIn.afterUpload(41, Result.failure(ApiException("COMPLETION4091", "이미 사진을 올렸습니다.")))
        assertTrue(already.photoAlready)
        assertTrue(already.photoDone) // 사진을 올린 것으로 봄 → 둘째 목표 줄 체크
        assertNull(already.photoFor) // [사진 올리기]를 치움
        assertFalse(already.uploadingPhoto)
        assertEquals("이 인증에는 이미 사진을 올렸어요.", already.photoError)
        // 그때 받은 보너스를 몰라서 "임무 완료" 도장도 임무 칸("+30점")도 보이지 않음
        assertNull(already.photo)
        assertFalse(missionStamped(already.photo, already.mission.reported))
        assertNull(missionReward(already.mission, already.checkIn, already.photo, completedToday = true, now = now, photoAlready = already.photoAlready))
        assertEquals(
            GoalPoints("+300점", "+50점"),
            goalPoints(detail("CAFE", completed = true), already.checkIn, null, photoAlready = already.photoAlready),
        )
        // 다시 받은 누적 점수를 방금 한 인증의 결과에 넣음. 다른 인증의 시트나 방금 한 인증이 없는 시트는 그대로
        assertEquals(1380L, already.withTotalPoint(41, 1380).checkIn?.totalPoint)
        assertEquals(already, already.withTotalPoint(52, 1380))
        assertEquals(uploading, uploading.withTotalPoint(41, 1380))
        // 다른 거절과 실패는 올린 것으로 보지 않음
        assertFalse(uploading.afterUpload(41, Result.failure(ApiException("COMPLETION4004", "사진 업로드 마감 시각이 지났습니다."))).photoDone)
        assertFalse(uploading.afterUpload(41, Result.failure(ApiException("NETWORK", "인터넷 연결을 확인해 주세요."))).photoDone)
        // 올린 것이 성공했으면 그 응답으로 봄 (photoAlready가 아님)
        val uploadedNow = uploading.afterUpload(41, uploaded(30, MissionReport(cafeMission.code, passed = true)))
        assertTrue(uploadedNow.photoDone)
        assertFalse(uploadedNow.photoAlready)
        // 시트를 닫으면 비움
        assertFalse(already.withoutSheet().photoAlready)
        assertFalse(already.withoutSheet().photoDone)
    }

    @Test
    fun anUploadThatFinishesAfterTheSheetClosedDoesNotTouchTheNewSheet() {
        val passed = MissionReport(cafeMission.code, passed = true)
        val closed = uploading.withoutSheet()
        assertEquals(closed, closed.afterUpload(41, uploaded(30, passed)))
        val other = MapUiState(photoFor = 52, mission = MissionUi(current = movieMission))
        assertEquals(other, other.afterUpload(41, uploaded(30, passed)))
    }

    // ---------------- 시트를 닫을 때 ----------------

    @Test
    fun closingTheSheetClearsTheMission() {
        // 판정 중이거나 결과 창이 떠 있어도, 시트를 닫거나 다른 장소를 열면 임무 상태를 모두 비움 → 늦게 온 판정 결과가 다른 장소에 뜨지 않음
        val open = MapUiState(
            photoFor = 41,
            mission = MissionUi(
                current = cafeMission,
                deadline = LocalDateTime.of(2026, 12, 9, 15, 5),
                judging = true,
                result = MissionResult(cafeMission, MissionVerdict.PASSED),
                reported = MissionReport(cafeMission.code, passed = true),
            ),
        )
        val closed = open.withoutSheet()
        assertEquals(MissionUi(), closed.mission)
        assertNull(closed.photoFor) // 판정을 마친 쪽이 인증 id를 견줘서 결과를 버림 (MapViewModel.photoTaken)
        assertEquals(MissionUi(), MapUiState().mission) // 처음에는 임무 없음
    }
}
