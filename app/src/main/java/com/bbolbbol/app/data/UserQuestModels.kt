package com.bbolbbol.app.data

import kotlinx.serialization.Serializable

// =====================================================================================
// 같이 퀘스트(사용자가 장소와 수행일을 정해 퀘스트를 만들고, 모집 마감일까지 초대 코드·공개 목록으로 모인 사람들이
// 수행일 당일 장소에서 2명 이상 인증하면 인증한 사람 모두 100점)의 요청/응답 모델. API 목록은 UserQuestApi.kt.
//
// Notion 명세에 없는 기능이라 서버 코드(UserQuestDtos.kt)와 응답 모양 골든을 보고 같은 필드 이름·null 여부로 적음.
//   - 서버가 null을 줄 수 있는 필드만 `? = null`. 그 밖의 필드가 빠지거나 null로 오면 읽기에 실패하고,
//     화면에는 DECODE 오류("잠시 후 다시 시도해 주세요.")가 뜸 (UserQuestApi.kt의 userQuestCall)
//   - 날짜는 서버가 준 그대로의 글자("2026-12-01"), 시각은 한국 시간 글자("2026-12-01T12:00:00")
//   - 요청 모델의 선택 필드는 `= null`. Network.json은 기본값과 같은 값은 보내지 않아서 null이면 JSON에서 빠짐
// =====================================================================================

// ---------------- 장소 검색 (GET user-quests/place-candidates) ----------------

/**
 * 장소 검색 결과 한 곳.
 * category는 뽈뽈의 카테고리 코드(GET place-categories의 code)이고, 맞는 것이 없으면(편의점 등) null.
 * placeId는 이미 뽈뽈에 있는 장소일 때만, distance(m)는 lat·lng를 보냈을 때만 값이 있음
 */
@Serializable
data class PlaceCandidate(
    val kakaoPlaceId: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val category: String? = null,
    val kakaoCategory: String, // 카카오의 카테고리 경로 그대로
    val placeId: Long? = null,
    val distance: Long? = null,
)

@Serializable
data class PlaceCandidateResponse(val candidates: List<PlaceCandidate>)

// ---------------- 요청 ----------------

/**
 * 퀘스트 만들기 요청. 장소는 placeId(뽈뽈에 있는 장소) 또는 kakaoPlaceId(장소 검색 결과) 중 하나만 보냄.
 * kakaoPlaceId를 보낼 때는 서버가 카카오에 다시 검색해 확인하므로
 * placeName(검색 결과의 name 그대로), lat, lng(검색 결과의 좌표)도 함께 보냄
 */
@Serializable
data class UserQuestCreateRequest(
    val placeId: Long? = null,
    val kakaoPlaceId: String? = null,
    val placeName: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val title: String, // 2~30자
    val description: String? = null, // 0~300자. 비었으면 보내지 않음
    val questDate: String, // 수행일(만나서 인증하는 날, 하루). 오늘 ~ 오늘+14일. 예: 2026-12-13
    val recruitUntil: String, // 모집 마감일. 오늘 이후이고 수행일과 같거나 앞 (당일 마감 가능)
    val capacity: Int, // 2~10명 (만든 사람 포함)
    val showCreatorProfile: Boolean? = null, // 만든 사람의 연령대·성별·관심 카테고리를 보여 줄지. 안 보내면 true
)

/**
 * 퀘스트 수정 요청. 보낸 필드만 바뀌고 하나는 있어야 함. 설명을 지우려면 빈 문자열을 보냄.
 * 수행일은 바꿀 수 없어서 없음. 모집 마감일은 모집 중일 때만(오늘 이후, 수행일과 같거나 앞) 바꿀 수 있음
 */
@Serializable
data class UserQuestUpdateRequest(
    val title: String? = null,
    val description: String? = null,
    val recruitUntil: String? = null,
    val capacity: Int? = null, // 지금 참여한 사람 수보다 적게는 안 됨
    val showCreatorProfile: Boolean? = null,
)

/** 퀘스트 신고 요청. reason은 SPAM, ABUSE, INAPPROPRIATE, DANGEROUS_PLACE, OTHER 중 하나 */
@Serializable
data class UserQuestReportRequest(val reason: String)

// 퀘스트 인증(POST user-quests/{id}/verifications)의 요청 본문은 도착 인증과 같은 모양이라 CompletionRequest(ApiService.kt)를 그대로 씀

// ---------------- 응답 ----------------

/** 목록 줄에 보이는 만든 사람. 비공개로 골랐거나 입력하지 않은 값, 퀘스트에서 끈 값은 null. 탈퇴한 사람은 닉네임이 "탈퇴한 사용자" */
@Serializable
data class CreatorBrief(
    val nickname: String,
    val ageGroup: String? = null, // TEENS, TWENTIES, ...
    val gender: String? = null, // MALE, FEMALE
)

/** 상세에 보이는 만든 사람. 목록의 값에 관심 카테고리(최대 3개)가 더해짐. 비공개·미입력·끈 값은 null이나 빈 배열 */
@Serializable
data class CreatorDetail(
    val nickname: String,
    val ageGroup: String? = null,
    val gender: String? = null,
    val interests: List<String>, // 카테고리 코드. 화면에서는 fetchCategoryNames()로 받은 이름으로 바꿔 보여줌
)

/**
 * 퀘스트 목록의 한 줄 (공개 목록, 내 목록 공통).
 * status는 UserQuestStatus의 값. distance(m)는 lat·lng를 보낸 공개 목록에서만 값이 있음(내 목록은 늘 null).
 * recruiting = 지금 참여할 수 있는 기간인지(오늘 <= 모집 마감일). 마감일 = 수행일이면 수행일 당일은 TODAY이면서 참여도 돼서 상태만으로는 모름.
 * verifiedCount = 수행일에 인증한 참여자 수.
 * isMember, verified, rewardPoint는 나(요청한 사용자)의 상태이고 rewardPoint는 성공했을 때 내가 받은 점수(못 받았으면 0)
 */
@Serializable
data class UserQuestSummary(
    val userQuestId: Long,
    val title: String,
    val placeName: String,
    val address: String,
    val category: String? = null,
    val lat: Double,
    val lng: Double,
    val questDate: String,
    val recruitUntil: String,
    val status: String,
    val recruiting: Boolean,
    val memberCount: Int,
    val verifiedCount: Int,
    val capacity: Int,
    val distance: Long? = null,
    val creator: CreatorBrief,
    val isMember: Boolean,
    val verified: Boolean,
    val rewardPoint: Int,
)

/**
 * 퀘스트 목록 한 쪽 (공개 목록, 내 목록). nextCursor는 다음 쪽을 받을 때 cursor로 그대로 보냄.
 * hasNext가 true이면 items가 비어 있어도 nextCursor로 이어서 받아야 함
 * (공개 목록은 반경 필터로 거른 뒤 한 쪽을 다 못 채우고 읽기를 멈출 수 있음). false면 끝
 */
@Serializable
data class UserQuestListResponse(
    val items: List<UserQuestSummary>,
    val nextCursor: Long? = null,
    val hasNext: Boolean,
)

/**
 * 참여자 한 명 (닉네임과 인증 여부만 보임. 다른 참여자의 온보딩 정보는 없음).
 * userId는 내보내기에 쓰도록 만든 사람에게만, 그리고 내 줄에는 값이 있음 (그 밖에는 null)
 */
@Serializable
data class UserQuestMemberItem(
    val userId: Long? = null,
    val nickname: String,
    val isCreator: Boolean,
    val isMe: Boolean,
    val verified: Boolean,
)

/**
 * 퀘스트 상세. radius는 도착을 인정하는 반경(m), placeId는 뽈뽈에 있는 장소일 때만 값이 있음.
 * recruiting, verifiedCount는 목록 줄(UserQuestSummary)과 같은 뜻.
 * members는 이 퀘스트에 참여한 사람(만든 사람 포함)에게만 채워지고, 참여하지 않은 사람에게는 빈 배열(인원은 memberCount로만 앎).
 * isCreator, isMember, verified, myRewardPoint는 나(요청한 사용자)의 상태. shareCode는 6자리 초대 코드
 */
@Serializable
data class UserQuestDetail(
    val userQuestId: Long,
    val title: String,
    val description: String, // 없으면 빈 문자열
    val placeName: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val radius: Int,
    val category: String? = null,
    val placeId: Long? = null,
    val questDate: String,
    val recruitUntil: String,
    val capacity: Int,
    val memberCount: Int,
    val verifiedCount: Int,
    val status: String,
    val recruiting: Boolean,
    val succeededAt: String? = null, // 성공한 시각(인증한 사람이 2명이 된 때). 성공하지 않았으면 null
    val shareCode: String,
    val showCreatorProfile: Boolean,
    val creator: CreatorDetail,
    val members: List<UserQuestMemberItem>,
    val isCreator: Boolean,
    val isMember: Boolean,
    val verified: Boolean,
    val myRewardPoint: Int,
    val createdAt: String,
)

/** 참여 성공(HTTP 201)의 data. memberCount는 참여한 뒤의 참여자 수(만든 사람 포함) */
@Serializable
data class UserQuestJoinResponse(
    val userQuestId: Long,
    val memberCount: Int,
    val capacity: Int,
)

/**
 * 퀘스트 인증 성공(HTTP 201)의 data.
 * succeeded = 이 인증 뒤에 퀘스트가 성공한 상태인지 (이 인증으로 2명이 됐거나, 이미 성공한 퀘스트에 같은 날 인증함),
 * earnedPoint = 이 인증으로 내가 받은 점수 (성공했고 오늘 처음 받을 때만 100, 아니면 0),
 * remainingCount = 성공까지 남은 인증 수 (2 - 인증한 사람 수, 0보다 작으면 0)
 */
@Serializable
data class UserQuestVerifyResponse(
    val verifiedAt: String,
    val succeeded: Boolean,
    val earnedPoint: Int,
    val totalPoint: Long, // 받은 뒤 내 누적 점수
    val remainingCount: Int,
)

/** 입력값 오류(COMMON400)의 data. ApiException.data를 이 모양으로 읽음 (UserQuestApi.kt의 fieldErrorsOf) */
@Serializable
data class FieldErrorList(val errors: List<FieldErrorItem> = emptyList())

/** 어떤 입력(field)이 왜(reason) 틀렸는지. reason은 서버가 준 한국어 문장 */
@Serializable
data class FieldErrorItem(val field: String, val reason: String)

// ---------------- 값 목록과 에러 코드 ----------------

/**
 * 퀘스트 상태. 서버가 날짜, 성공 여부, 참여자 수로 계산해서 주므로 앱은 그대로 믿음. 모르는 값이 와도 읽히게 모델에서는 String.
 * 서버의 우선순위: SUCCEEDED → CANCELLED → ENDED → TODAY → RECRUITING → CLOSED
 */
object UserQuestStatus {
    const val RECRUITING = "RECRUITING" // 모집 중 (오늘 <= 모집 마감일, 수행일 전). 참여할 수 있지만 아직 인증할 수 없음
    const val CLOSED = "CLOSED" // 모집 마감 (마감이 지났고 수행일 전). 참여자가 2명 이상이라 수행일을 기다림
    const val TODAY = "TODAY" // 오늘이 수행일이고 아직 성공하지 않음. 참여자가 인증할 수 있음
    const val SUCCEEDED = "SUCCEEDED" // 수행일에 인증한 사람이 2명이 되어 성공. 그날 안에는 남은 참여자도 인증하면 점수를 받음
    const val ENDED = "ENDED" // 수행일이 지났는데 성공하지 못함 (점수 없음)
    const val CANCELLED = "CANCELLED" // 모집 실패: 모집 마감이 지났는데 참여자가 만든 사람뿐. 인증할 수 없음
}

/** GET users/me/user-quests의 role. 안 보내면 둘 다 */
object UserQuestRole {
    const val CREATED = "CREATED" // 내가 만든 퀘스트
    const val JOINED = "JOINED" // 내가 참여한 퀘스트 (내가 만든 것은 빠짐)
}

/** 같이 퀘스트의 에러 코드. 모두 Notion 명세에 없는 임시 번호. 화면이 서버 상태에 맞춰 동작을 바꾸는 코드를 모음 */
object UserQuestCodes {
    /** 없거나, 삭제됐거나, 숨겨졌는데 참여자가 아니거나, 끝났거나 성공했거나 모집에 실패했는데 참여자가 아니거나, 초대 코드가 틀림 */
    const val NOT_FOUND = "USERQUEST404"

    /** 만든 사람만 할 수 있는 일 (수정, 삭제, 내보내기) */
    const val CREATOR_ONLY = "USERQUEST403"

    /** 오늘이 수행일이 아님 (인증) */
    const val NOT_QUEST_DAY = "USERQUEST4001"

    /** 제목이나 설명에 금칙어가 있음 */
    const val FORBIDDEN_WORD = "USERQUEST4002"

    /** 서울 밖의 장소이거나 카카오에서 확인되지 않는 장소 */
    const val PLACE_NOT_VERIFIED = "USERQUEST4003"

    /** 정원을 지금 참여한 사람 수보다 적게 줄이려 함 */
    const val CAPACITY_BELOW_MEMBERS = "USERQUEST4004"

    /** 만든 사람은 할 수 없는 일 (참여 취소, 자기 퀘스트 신고, 자기를 내보내기) */
    const val CREATOR_NOT_ALLOWED = "USERQUEST4005"

    /** 이미 인증한 참여자는 참여를 취소하거나 내보낼 수 없음 */
    const val ALREADY_VERIFIED_LOCKED = "USERQUEST4006"

    /** 모집이 끝남 (참여, 참여 취소, 내보내기, 모집 마감일 수정. 마감이 지난 뒤 마감일을 늘려 다시 모집할 수도 없음) */
    const val RECRUIT_CLOSED = "USERQUEST4007"

    /** 수행일이 지났거나 모집에 실패한 퀘스트 (모집 실패 퀘스트 인증, 끝났거나 모집 실패한 퀘스트 수정) */
    const val QUEST_CLOSED = "USERQUEST4008"

    /** 이 퀘스트의 참여자가 아님 */
    const val NOT_A_MEMBER = "USERQUEST4041"

    /** 이미 참여한 퀘스트에 다시 참여함 */
    const val ALREADY_JOINED = "USERQUEST4091"

    /** 정원이 가득 참 */
    const val FULL = "USERQUEST4092"

    /** 이미 인증함 */
    const val ALREADY_VERIFIED = "USERQUEST4093"

    /** 이미 성공한 퀘스트 (참여, 참여 취소, 내보내기, 수정). 성공한 뒤에도 수행일 당일에는 이미 참여한 사람이 인증할 수 있어서 인증에는 안 옴 */
    const val ALREADY_SUCCEEDED = "USERQUEST4094"

    /** 이미 신고한 퀘스트 */
    const val ALREADY_REPORTED = "USERQUEST4095"

    /** 하루에 만들 수 있는 퀘스트 수를 넘음 (삭제한 퀘스트도 셈) */
    const val DAILY_LIMIT = "USERQUEST429"

    /**
     * 앱이 아는 상태가 서버와 어긋나 있었다는 뜻의 코드들 (이미 참여했거나, 이미 성공했거나, 수행일이 아니거나, 모집이 끝났거나,
     * 끝났거나 모집에 실패했거나, 참여자가 아니거나, 사라짐). 화면은 이유를 알린 뒤 상세를 서버에서 다시 받아 맞춤
     */
    val STALE_STATE = setOf(
        NOT_FOUND, NOT_QUEST_DAY, RECRUIT_CLOSED, QUEST_CLOSED, NOT_A_MEMBER, ALREADY_JOINED, FULL, ALREADY_VERIFIED, ALREADY_SUCCEEDED,
        ALREADY_VERIFIED_LOCKED,
    )
}
