package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.CreatorBrief
import com.bbolbbol.app.data.CreatorDetail
import com.bbolbbol.app.data.PlaceCandidate
import com.bbolbbol.app.data.UserQuestDetail
import com.bbolbbol.app.data.UserQuestMemberItem
import com.bbolbbol.app.data.UserQuestStatus
import com.bbolbbol.app.data.UserQuestSummary
import java.time.LocalDate

// 같이 퀘스트 테스트용 표본 만들기. 필요한 값만 바꿔서 씀.
// 서버가 실제로 주는 응답과 모델이 맞는지는 여기가 아니라 UserQuestApiTest가 서버 JSON을 읽어서 확인함

fun member(
    nickname: String,
    userId: Long? = null,
    isCreator: Boolean = false,
    isMe: Boolean = false,
    verified: Boolean = false,
) = UserQuestMemberItem(userId = userId, nickname = nickname, isCreator = isCreator, isMe = isMe, verified = verified)

/** 테스트의 "오늘". 기본 표본의 수행일이 이날 (TEST_TODAY에 수행, 전날까지 모집) */
val TEST_TODAY: LocalDate = LocalDate.parse("2026-12-02")

/**
 * 기본값은 "내가 참여한, 오늘(TEST_TODAY) 수행하는 퀘스트" (만든 사람 종로탐험가는 인증함, 나 포함 2/4명, 모집은 어제 끝남).
 * 참여자 줄은 서버처럼: 만든 사람이 보면 모든 줄에 userId가 있고, 참여자가 보면 내 줄에만 있음
 */
fun questDetail(
    id: Long = 7,
    title: String = "광화문 카페 같이 인증",
    description: String = "카페 앞에서 같이 인증해요.",
    status: String = UserQuestStatus.TODAY,
    isCreator: Boolean = false,
    isMember: Boolean = true,
    verified: Boolean = false,
    memberCount: Int = 2,
    capacity: Int = 4,
    members: List<UserQuestMemberItem> = when {
        !isMember -> emptyList()
        isCreator -> listOf(
            member("종로탐험가", userId = 1, isCreator = true, isMe = true, verified = verified),
            member("뽈뽈이", userId = 2, verified = false),
        )
        else -> listOf(
            member("종로탐험가", isCreator = true, verified = true),
            member("뽈뽈이", userId = 2, isMe = true, verified = verified),
        )
    },
    creator: CreatorDetail = CreatorDetail("종로탐험가", null, "MALE", listOf("LIBRARY")),
    placeId: Long? = null,
    questDate: String = "2026-12-02",
    recruitUntil: String = "2026-12-01",
    recruiting: Boolean = false,
    verifiedCount: Int = members.count { it.verified },
    shareCode: String = "ABC234",
    myRewardPoint: Int = 0,
    showCreatorProfile: Boolean = true,
) = UserQuestDetail(
    userQuestId = id, title = title, description = description, placeName = "뽈뽈 테스트 카페 광화문점", address = "서울 종로구 세종대로 1",
    lat = 37.5725, lng = 126.9765, radius = 100, category = "CAFE", placeId = placeId, questDate = questDate, recruitUntil = recruitUntil,
    capacity = capacity, memberCount = memberCount, verifiedCount = verifiedCount, status = status, recruiting = recruiting,
    succeededAt = if (status == UserQuestStatus.SUCCEEDED) "2026-12-02T12:00:00" else null,
    shareCode = shareCode, showCreatorProfile = showCreatorProfile, creator = creator, members = members,
    isCreator = isCreator, isMember = isMember, verified = verified, myRewardPoint = myRewardPoint, createdAt = "2026-11-30T09:00:00",
)

/** 기본값은 "모집 중인 남의 퀘스트" (12.05 수행, 12.04까지 모집, 2/4명) */
fun questSummary(
    id: Long,
    title: String = "퀘스트 $id",
    status: String = UserQuestStatus.RECRUITING,
    isMember: Boolean = false,
    verified: Boolean = false,
    memberCount: Int = 2,
    capacity: Int = 4,
    distance: Long? = null,
    creator: CreatorBrief = CreatorBrief("종로탐험가", null, "MALE"),
    rewardPoint: Int = 0,
    questDate: String = "2026-12-05",
    recruitUntil: String = "2026-12-04",
    recruiting: Boolean = status == UserQuestStatus.RECRUITING,
    verifiedCount: Int = 0,
) = UserQuestSummary(
    userQuestId = id, title = title, placeName = "장소 $id", address = "서울 종로구", category = "CAFE", lat = 37.57, lng = 126.97,
    questDate = questDate, recruitUntil = recruitUntil, status = status, recruiting = recruiting, memberCount = memberCount,
    verifiedCount = verifiedCount, capacity = capacity, distance = distance, creator = creator, isMember = isMember, verified = verified,
    rewardPoint = rewardPoint,
)

fun candidate(
    kakaoId: String,
    name: String = "후보 $kakaoId",
    category: String? = "CAFE",
    placeId: Long? = null,
    distance: Long? = null,
) = PlaceCandidate(
    kakaoPlaceId = kakaoId, name = name, address = "서울 종로구 세종대로 1", lat = 37.5725, lng = 126.9765, category = category,
    kakaoCategory = "음식점 > 카페", placeId = placeId, distance = distance,
)
