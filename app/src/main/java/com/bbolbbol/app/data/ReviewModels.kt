package com.bbolbbol.app.data

import kotlinx.serialization.Serializable
import java.time.LocalDateTime

// =====================================================================================
// 장소 한줄평(도착 인증한 방문 하나에 하나씩 남기는 키워드 + 한 줄 후기)의 요청/응답 모델. API 목록은 ReviewApi.kt.
//
// Notion 명세에 없는 기능이라 서버 코드(domain/review/dto/ReviewDtos.kt)를 보고 같은 필드 이름·null 여부로 적음.
//   - 서버가 null을 줄 수 있는 필드만 `? = null`. 그 밖의 필드가 빠지거나 null로 오면 읽기에 실패하고,
//     화면에는 DECODE 오류("잠시 후 다시 시도해 주세요.")가 뜸 (ReviewApi.kt의 reviewCall)
//   - 시각은 시간대 없는 한국 시간 글자라 String으로 받고, 날짜 계산이 필요할 때 parseReviewTime으로 읽음.
//     visitedAt은 초 단위("2026-12-07T14:10:00"), createdAt·updatedAt은 소수 초가 붙을 수 있음("2026-12-07T14:12:03.123456")
//   - 요청 모델의 선택 필드는 `= null`. Network.json은 기본값과 같은 값은 보내지 않아서 null이면 JSON에서 빠짐
//   - 쓴 사람 정보 공개(18-3단계)로 늘어난 칸(shareProfile, writer, matchedInterests, similarItems)은 그 기능이 없는 옛 서버의
//     응답에는 없음. 그래서 이 칸들만 기본값을 둬서 빠져 있어도 읽힘 (false, null, 빈 목록)
// =====================================================================================

// ---------------- 키워드 목록 (GET review-tags) ----------------

/** 키워드 하나. code는 서버에 보내는 값(COZY 등), name은 화면 문구("아늑해요") */
@Serializable
data class ReviewTagItem(val code: String, val name: String)

/** 키워드 큰 분류 하나(group 코드, groupName 문구)와 그 안의 키워드. 받은 순서가 화면 순서 */
@Serializable
data class ReviewTagGroupItem(val group: String, val groupName: String, val tags: List<ReviewTagItem>)

/**
 * 키워드 목록. 키워드 문구와 한도는 앱에 적어 두지 않고 이 응답으로 그림.
 * maxTags = 한 한줄평에 고를 수 있는 키워드 수(지금 3), maxContentLength = 한 줄 후기의 최대 글자 수(지금 100, String.length와 같게 셈)
 */
@Serializable
data class ReviewTagListResponse(val maxTags: Int, val maxContentLength: Int, val groups: List<ReviewTagGroupItem>)

// ---------------- 장소 한줄평 목록 (GET places/{placeId}/reviews) ----------------

/** 한줄평을 아직 안 쓴 내 방문(도착 인증) 하나. 쓰기는 이 completionId로 부름 */
@Serializable
data class WritableVisit(val completionId: Long, val visitedAt: String)

/** 이 장소에서 그 키워드를 고른 한줄평 수. group은 큰 분류 코드(MOOD 등) */
@Serializable
data class ReviewTagCount(val code: String, val name: String, val group: String, val count: Long)

/**
 * 한줄평을 쓴 사람이 공개한 정보. 쓴 사람이 "내 정보도 함께 보이기"에 체크한 한줄평에만 붙음.
 * 값은 서버 코드 그대로: ageGroup(TWENTIES 등), gender(MALE, FEMALE), interests(장소 카테고리 코드, 온보딩에서 고른 순서).
 * 온보딩에서 비공개로 골랐거나 안 쓴 연령대·성별은 null. 화면 문구는 앱이 만듦 (ui/review/ReviewLogic.kt의 writerLine)
 */
@Serializable
data class ReviewWriter(
    val ageGroup: String? = null,
    val gender: String? = null,
    val interests: List<String> = emptyList(),
)

/**
 * 목록의 한 줄. 쓴 사람의 닉네임·프로필 색·프로필 사진과 한줄평.
 * content는 키워드만 골랐으면 null, photoUrl("/files/reviews/...")은 사진이 없으면 null.
 * isMine = 내가 쓴 한줄평(수정·삭제 버튼), hidden = 신고가 쌓여 다른 사람에게 숨겨짐 (쓴 사람의 목록에만 true로 옴)
 * shareProfile = 쓴 사람이 자기 정보를 공개하기로 한 한줄평. 내 한줄평을 고칠 때 체크의 처음 값으로 씀
 * writer = 쓴 사람이 공개한 정보. 공개하지 않았거나, 공개할 값이 하나도 없거나, 탈퇴한 사람이면 null. 내 한줄평도 남에게 보이는 대로 옴
 * matchedInterests = writer.interests 중 나(보는 사람)의 관심사와 겹치는 카테고리 코드. writer가 없거나 내 한줄평이면 빈 목록
 */
@Serializable
data class PlaceReviewItem(
    val reviewId: Long,
    val nickname: String,
    val profileColor: String? = null,
    val profileImageUrl: String? = null,
    val content: String? = null,
    val tags: List<ReviewTagItem>,
    val photoUrl: String? = null,
    val visitedAt: String, // 이 한줄평이 묶인 방문(도착 인증) 시각
    val createdAt: String,
    val updatedAt: String,
    val isMine: Boolean,
    val hidden: Boolean,
    val shareProfile: Boolean = false,
    val writer: ReviewWriter? = null,
    val matchedInterests: List<String> = emptyList(),
)

/**
 * 장소 한줄평 한 쪽 (최신순). nextCursor는 다음 쪽을 받을 때 cursor로 그대로 보냄.
 * totalCount와 tagCounts(많은 순)는 쪽과 상관없이 장소 전체 기준이고 숨긴 한줄평은 세지 않음.
 * writableVisits = 이 장소에서 한줄평을 안 쓴 내 방문(최신순), canWrite = 그것이 하나라도 있음
 * similarItems = "나와 취향이 비슷한 사람"의 한줄평: 정보를 공개한 남의 한줄평 중 나와 관심사가 겹치는 것, 비슷한 순으로 3개까지.
 *                같은 한줄평이 items에도 들어 있을 수 있음. 첫 쪽(cursor 없이 부른 쪽)에만 채워지고 다음 쪽은 빈 목록.
 *                null = 이 칸을 모르는 옛 서버 → 쓴 사람 정보 공개 기능이 없다고 보고 쓰기 시트의 체크 줄을 숨김
 */
@Serializable
data class PlaceReviewPage(
    val canWrite: Boolean,
    val writableVisits: List<WritableVisit>,
    val totalCount: Long,
    val tagCounts: List<ReviewTagCount>,
    val items: List<PlaceReviewItem>,
    val nextCursor: Long? = null,
    val hasNext: Boolean,
    val similarItems: List<PlaceReviewItem>? = null,
)

// ---------------- 쓰기, 고치기, 신고 ----------------

/**
 * 한줄평 쓰기·고치기 요청. content(앞뒤 공백을 지우고 maxContentLength자까지)와 tags(키워드 코드, maxTags개까지) 중 하나는 있어야 함.
 * 고치기는 보낸 값으로 통째로 바꿈: 뺀 칸은 비워지므로 바꾸지 않은 칸도 지금 값을 그대로 담아 보냄 (ui/review의 reviewRequestOf)
 * shareProfile = 이 한줄평에 내 정보(연령대, 성별, 관심 카테고리)를 함께 보일지. false면 JSON에서 빠지고 서버는 빠진 칸을 false로 봄
 *                → 체크하지 않은 요청은 이 칸이 생기기 전과 본문이 똑같음 (옛 서버에도 그대로 보낼 수 있음)
 */
@Serializable
data class PlaceReviewRequest(
    val content: String? = null,
    val tags: List<String>? = null,
    val shareProfile: Boolean = false,
)

/** 쓰기·고치기·사진 올리기의 응답(내 한줄평). 닉네임과 isMine이 없어서 목록에 끼우지 않고 목록을 다시 받음. shareProfile = 내 정보를 공개한 한줄평 */
@Serializable
data class MyPlaceReview(
    val reviewId: Long,
    val content: String? = null,
    val tags: List<ReviewTagItem>,
    val photoUrl: String? = null,
    val hidden: Boolean,
    val visitedAt: String,
    val createdAt: String,
    val updatedAt: String,
    val shareProfile: Boolean = false,
)

/** 한줄평 신고 요청. reason은 ReviewReportReason의 값 */
@Serializable
data class ReviewReportRequest(val reason: String)

// ---------------- 값 목록과 에러 코드 ----------------

/** 신고 사유 (POST reviews/{reviewId}/reports의 reason) */
object ReviewReportReason {
    const val SPAM = "SPAM" // 광고, 도배
    const val ABUSE = "ABUSE" // 욕설, 혐오
    const val INAPPROPRIATE = "INAPPROPRIATE" // 부적절한 내용 (사진 포함)
    const val MISLEADING = "MISLEADING" // 장소와 상관없거나 사실과 다름
    const val OTHER = "OTHER"
}

/** 한줄평 화면이 만나는 에러 코드. REVIEW*는 Notion 명세에 없는 임시 번호 (서버 ReviewErrorCode.kt) */
object ReviewCodes {
    /** 내용에 금칙어가 있음 (쓰기, 고치기). data.errors에 content 칸이 담김 */
    const val FORBIDDEN_WORD = "REVIEW4001"

    /** 내 한줄평은 신고할 수 없음 */
    const val SELF_REPORT = "REVIEW4002"

    /** 내 한줄평이 아님 (고치기, 지우기) */
    const val NOT_MINE = "REVIEW403"

    /** 없는(지워진) 한줄평 (고치기, 지우기) */
    const val NOT_FOUND = "REVIEW404"

    /** 신고하려는 한줄평이 없거나(지워짐) 이미 숨겨짐 */
    const val REPORT_TARGET_GONE = "REVIEW4041"

    /** 이 방문에는 이미 한줄평을 씀 (쓰기) */
    const val ALREADY_WRITTEN = "REVIEW409"

    /** 이미 신고한 한줄평 */
    const val ALREADY_REPORTED = "REVIEW4091"

    /** 없거나 비활성인 장소 (목록) */
    const val PLACE_NOT_FOUND = "PLACE404"

    /** 없는 방문 기록 (쓰기) */
    const val COMPLETION_NOT_FOUND = "COMPLETION404"

    /** 내 방문 기록이 아님 (쓰기) */
    const val NOT_MY_COMPLETION = "COMPLETION403"

    /** 입력값 오류. 이유는 data.errors에 칸별로 담김 (fieldErrorsOf) */
    const val INVALID_INPUT = "COMMON400"

    /**
     * 화면이 아는 목록이 서버와 어긋나 있었다는 뜻의 코드들 (이미 쓴 방문, 지워졌거나 숨겨진 한줄평, 없는 방문).
     * 화면은 이유를 알린 뒤 목록을 첫 쪽부터 다시 받아 맞춤
     */
    val STALE_LIST = setOf(ALREADY_WRITTEN, NOT_MINE, NOT_FOUND, REPORT_TARGET_GONE, COMPLETION_NOT_FOUND, NOT_MY_COMPLETION)
}

/**
 * 서버 시각 글자를 LocalDateTime으로. 초가 없거나("2026-12-07T14:10") 소수 초가 붙어도("2026-12-07T14:12:03.123456") 읽음.
 * 모양이 다른 값이면 null (화면은 날짜 문구를 비워 둠)
 */
fun parseReviewTime(s: String): LocalDateTime? = runCatching { LocalDateTime.parse(s) }.getOrNull()
