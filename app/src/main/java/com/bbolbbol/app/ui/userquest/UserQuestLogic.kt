package com.bbolbbol.app.ui.userquest

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CreatorBrief
import com.bbolbbol.app.data.CreatorDetail
import com.bbolbbol.app.data.PlaceCandidate
import com.bbolbbol.app.data.PlaceDetail
import com.bbolbbol.app.data.UserQuestCodes
import com.bbolbbol.app.data.UserQuestCreateRequest
import com.bbolbbol.app.data.UserQuestDetail
import com.bbolbbol.app.data.UserQuestListResponse
import com.bbolbbol.app.data.UserQuestMemberItem
import com.bbolbbol.app.data.UserQuestStatus
import com.bbolbbol.app.data.UserQuestSummary
import com.bbolbbol.app.data.UserQuestUpdateRequest
import com.bbolbbol.app.data.UserQuestVerifyResponse
import com.bbolbbol.app.data.fieldErrorsOf
import com.bbolbbol.app.ui.map.distanceText
import com.bbolbbol.app.ui.map.rejectMessage
import com.bbolbbol.app.ui.mypage.AGE_GROUP_OPTIONS
import com.bbolbbol.app.ui.mypage.GENDER_OPTIONS
import com.bbolbbol.app.ui.mypage.Paged
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

// =====================================================================================
// 같이 퀘스트 화면의 판단을 모은 파일: 버튼 상태, 안내 문구, 입력 검증, 요청 만들기, 공유 문구, 초대 코드, 에러 문구.
//
// 화면(Screen)과 ViewModel은 여기 있는 함수를 부르기만 함. 전부 순수 함수라서 화면 없이 테스트함
// (UserQuestLogicTest). 서버가 같은 규칙을 최종 판단하고, 여기는 미리 안내하고 버튼 상태를 정하는 용도.
//
// 팀 앱 부품은 가져다 쓰기만 하고 고치지 않음:
//   - 연령대·성별 문구: ui/mypage/MyPageCommon.kt의 AGE_GROUP_OPTIONS, GENDER_OPTIONS
//   - 위치·도착 인증 거절 문구: ui/map/MapScreen.kt의 rejectMessage
// 날짜·연령대·성별 표시는 마이페이지의 formatDateOnly, ageGroupLabel, genderLabel을 쓰지 않고 여기 작게 둠
// (마이페이지 개편 PR이 그 함수들을 지울 예정이라서)
// =====================================================================================

// ---------------- 규칙의 숫자 ----------------

/** 서버 규칙의 숫자 (서버 UserQuestPolicy). 서버가 바꾸면 여기도 맞춤 */
internal object UserQuestRules {
    const val TITLE_MIN = 2
    const val TITLE_MAX = 30
    const val DESCRIPTION_MAX = 300
    const val CAPACITY_MIN = 2
    const val CAPACITY_MAX = 10

    /** 만들기 화면에서 처음 보이는 정원과 수행일(오늘부터 며칠 뒤). 모집 마감일은 수행일 전날 (defaultRecruitUntil) */
    const val DEFAULT_CAPACITY = 4
    const val DEFAULT_QUEST_AHEAD_DAYS = 3L

    /**
     * 수행일 당일에 이 수 이상(만든 사람 포함)이 인증하는 순간 퀘스트가 성공함.
     * 모집 마감일이 지났는데 참여자가 이보다 적으면(만든 사람뿐) 모집 실패
     */
    const val MIN_SUCCESS_MEMBERS = 2

    /** 수행일은 오늘부터 이 일수 안이어야 함 (오늘 ~ 오늘 + 14일) */
    const val MAX_QUEST_AHEAD_DAYS = 14L

    /**
     * 성공했을 때 인증한 참여자 한 명이 받는 점수. 한 사람당 하루 1번까지.
     * 성공 전에 인증한 사람은 성공하는 순간에, 성공 뒤 같은 날 인증한 사람은 인증하는 순간에 받고, 인증하지 않은 사람은 못 받음
     */
    const val BONUS_POINT = 100

    const val SHARE_CODE_LENGTH = 6

    /** 초대 코드 입력칸에 담는 글자 수의 위쪽 한계 (공백이 섞여도 6자리가 들어가게 넉넉히). 길게 붙여 넣은 문구는 코드를 뽑은 뒤 이만큼으로 자름 */
    const val SHARE_CODE_INPUT_MAX = 16

    /** 헷갈리는 글자(0, O, 1, I)를 뺀 대문자와 숫자 32자 */
    const val SHARE_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** 목록의 [근처] 반경(m) */
    const val NEAR_RADIUS_M = 3000

    /** 장소 검색어의 최대 글자 수 */
    const val SEARCH_QUERY_MAX = 50
}

/** 정원이 가득 찼을 때의 문구. 에러 문구와 [참여하기] 아래 이유가 같아야 같은 문장이 두 번 안 보임 (visibleActionError) */
internal const val QUEST_FULL_MESSAGE = "정원이 가득 찼어요."

/** 만들기·수정의 "내 정보 함께 보여주기" 스위치 이름과 그 아래 안내 */
internal const val SHOW_PROFILE_LABEL = "내 정보 함께 보여주기"
internal const val SHOW_PROFILE_HINT = "켜 두면 내 연령대·성별·관심사가 다른 사용자에게 보여요(비공개로 고른 값은 안 보여요)."

/** 신고 사유 (서버 값, 화면 문구). 서버 값은 api-docs "퀘스트 신고"의 reason */
internal val REPORT_REASON_OPTIONS = listOf(
    "SPAM" to "광고, 도배",
    "ABUSE" to "욕설, 혐오",
    "INAPPROPRIATE" to "부적절한 내용",
    "DANGEROUS_PLACE" to "위험한 장소",
    "OTHER" to "기타",
)

// ---------------- 상태와 날짜 표시 ----------------

internal fun statusLabel(status: String): String = when (status) {
    UserQuestStatus.RECRUITING -> "모집 중"
    UserQuestStatus.CLOSED -> "모집 마감"
    UserQuestStatus.TODAY -> "오늘 수행"
    UserQuestStatus.SUCCEEDED -> "성공"
    UserQuestStatus.ENDED -> "끝남"
    UserQuestStatus.CANCELLED -> "모집 실패"
    else -> status // 서버에 상태가 추가돼도 깨지지 않게 모르는 값은 그대로
}

/** 상태 꼬리표의 색 종류. 목록과 상세가 같이 씀. 색은 화면이 MaterialTheme.colorScheme에서 고름 */
enum class StatusTone {
    /** 오늘 수행 (가장 눈에 띄게) */
    ACTIVE,

    /** 모집 중, 모집 마감 (수행일을 기다림) */
    WAITING,

    /** 성공 */
    SUCCESS,

    /** 끝남, 모집 실패, 모르는 상태 */
    MUTED,
}

internal fun statusTone(status: String): StatusTone = when (status) {
    UserQuestStatus.TODAY -> StatusTone.ACTIVE
    UserQuestStatus.RECRUITING, UserQuestStatus.CLOSED -> StatusTone.WAITING
    UserQuestStatus.SUCCEEDED -> StatusTone.SUCCESS
    else -> StatusTone.MUTED
}

/** 성공까지 남은 인증 수: 2명 - 인증한 사람 수 (0보다 작으면 0). 서버 인증 응답의 remainingCount와 같은 셈 */
internal fun remainingToSuccess(verifiedCount: Int): Int = (UserQuestRules.MIN_SUCCESS_MEMBERS - verifiedCount).coerceAtLeast(0)

/** 오늘이 이 퀘스트의 수행일인지 (서버 날짜를 읽을 수 없으면 false) */
internal fun isQuestDay(questDate: String, today: LocalDate): Boolean = parseDate(questDate) == today

/**
 * 목록 카드에 보이는 나의 상태 한 줄. 참여하지 않았으면 null.
 * 성공한 퀘스트에서 아직 인증하지 않았으면, 수행일 당일에는 지금 인증하면 점수를 받는다고 알림
 */
internal fun myStateLine(q: UserQuestSummary, today: LocalDate): String? = when {
    !q.isMember -> null
    q.status == UserQuestStatus.SUCCEEDED -> when {
        q.rewardPoint > 0 -> "성공 · +${q.rewardPoint}점을 받았어요"
        q.verified -> "성공 · 점수 없이 완료했어요"
        isQuestDay(q.questDate, today) -> "성공! 오늘 안에 인증하면 +${UserQuestRules.BONUS_POINT}점"
        else -> "성공했지만 인증하지 않아서 점수는 없어요"
    }
    q.status == UserQuestStatus.ENDED -> if (q.verified) "인증했지만 함께 인증한 사람이 없어 끝났어요" else "인증하지 못하고 끝났어요"
    q.status == UserQuestStatus.CANCELLED -> "함께할 사람이 없어 모집에 실패했어요"
    q.status == UserQuestStatus.TODAY -> when {
        !q.verified -> "오늘 수행일 · 장소에서 인증해 주세요"
        remainingToSuccess(q.verifiedCount) > 0 -> "인증 완료 · ${remainingToSuccess(q.verifiedCount)}명 더 인증하면 성공"
        else -> "인증 완료"
    }
    q.verified -> "인증 완료"
    else -> "참여 중"
}

/** 아직 끝나지 않은 상태(모집 중, 모집 마감, 오늘 수행)인지. 성공했거나 끝났거나 모집에 실패했으면 읽기만 함 */
internal fun isOpen(status: String): Boolean =
    status == UserQuestStatus.RECRUITING || status == UserQuestStatus.CLOSED || status == UserQuestStatus.TODAY

/**
 * 지금 새로 참여할 수 있는 때인지: 모집 기간(서버의 recruiting)이고 아직 성공하지 않음.
 * 마감일 = 수행일이면 수행일 당일에도 모집 중이지만, 성공한 뒤에는 참여할 수 없음(서버 USERQUEST4094).
 * [참여하기], 초대 코드 공유, 참여 취소, 내보내기가 같이 봄
 */
internal fun canJoinNow(recruiting: Boolean, status: String): Boolean = recruiting && status != UserQuestStatus.SUCCEEDED

/** 서버 날짜 "2026-12-01" → "2026.12.01" (시각이 붙어 있으면 날짜만) */
internal fun dateText(s: String): String = s.substringBefore('T').replace('-', '.')

/** 서버 날짜 → "12.12(토)". 읽을 수 없는 날짜는 dateText 그대로 */
internal fun dayText(s: String): String =
    parseDate(s)?.let { String.format(Locale.KOREA, "%02d.%02d(%s)", it.monthValue, it.dayOfMonth, dayName(it.dayOfWeek)) } ?: dateText(s)

/** 서버 날짜 → "12.11" (요일 없이). 읽을 수 없는 날짜는 dateText 그대로 */
internal fun shortDayText(s: String): String =
    parseDate(s)?.let { String.format(Locale.KOREA, "%02d.%02d", it.monthValue, it.dayOfMonth) } ?: dateText(s)

/** 서버 날짜 → "12월 12일(토)". 안내 문장에 씀. 읽을 수 없는 날짜는 dateText 그대로 */
internal fun longDayText(s: String): String =
    parseDate(s)?.let { "${it.monthValue}월 ${it.dayOfMonth}일(${dayName(it.dayOfWeek)})" } ?: dateText(s)

/**
 * 일정 한 줄: "12.12(토) 수행 · 12.11까지 모집". 마감이 수행일 당일이면 "당일까지 모집".
 * 모집이 끝났으면(recruiting = false) 마감일은 빼고 "12.12(토) 수행"만 (모집 마감은 상태 꼬리표가 알림)
 */
internal fun scheduleText(questDate: String, recruitUntil: String, recruiting: Boolean): String {
    val quest = "${dayText(questDate)} 수행"
    if (!recruiting) return quest
    val sameDay = parseDate(recruitUntil)?.let { it == parseDate(questDate) } ?: (recruitUntil == questDate)
    return if (sameDay) "$quest · 당일까지 모집" else "$quest · ${shortDayText(recruitUntil)}까지 모집"
}

internal fun memberCountText(memberCount: Int, capacity: Int): String = "참여 $memberCount/${capacity}명"

/** 상세의 "모집" 줄: 모집 중이면 "12.11(금)까지", 끝났으면 "마감" */
internal fun recruitLine(d: UserQuestDetail): String = if (d.recruiting) "${dayText(d.recruitUntil)}까지" else "마감"

/** 상세의 "인원" 줄: "참여 2/4명". 수행일 당일과 성공한 뒤에는 인증한 사람 수도 "참여 3/4명 · 인증 1명" */
internal fun detailMemberLine(d: UserQuestDetail): String {
    val members = memberCountText(d.memberCount, d.capacity)
    val showVerified = d.status == UserQuestStatus.TODAY || d.status == UserQuestStatus.SUCCEEDED
    return if (showVerified) "$members · 인증 ${d.verifiedCount}명" else members
}

// ---------------- 만든 사람 카드 ----------------

private const val UNDISCLOSED = "UNDISCLOSED"
private val AGE_GROUP_LABELS = AGE_GROUP_OPTIONS.toMap()
private val GENDER_LABELS = GENDER_OPTIONS.toMap()

/** 공개된 연령대의 화면 문구. 서버가 비공개로 골랐거나 안 쓴 값은 null로 주지만, 혹시 UNDISCLOSED가 와도 모르는 값처럼 보여주지 않음(null) */
internal fun publicAgeText(code: String?): String? = if (code == null || code == UNDISCLOSED) null else AGE_GROUP_LABELS[code]

/** 공개된 성별의 화면 문구. 비공개·미입력·모르는 값은 null */
internal fun publicGenderText(code: String?): String? = if (code == null || code == UNDISCLOSED) null else GENDER_LABELS[code]

/**
 * "관심 카페, 공원". 없으면 null.
 * categoryNames = 카테고리 코드 → 이름 (fetchCategoryNames()). 못 받았으면(빈 맵) 코드 그대로
 */
internal fun interestsText(codes: List<String>, categoryNames: Map<String, String> = emptyMap()): String? =
    codes.takeIf { it.isNotEmpty() }?.joinToString(", ") { categoryNames[it] ?: it }?.let { "관심 $it" }

/** 상세의 "만든 사람" 카드 한 줄: 있는 값만 "닉네임 · 20대 · 여성 · 관심 카페, 공원" */
internal fun creatorLine(c: CreatorDetail, categoryNames: Map<String, String> = emptyMap()): String =
    listOfNotNull(c.nickname.ifBlank { null }, publicAgeText(c.ageGroup), publicGenderText(c.gender), interestsText(c.interests, categoryNames))
        .joinToString(" · ")

/** 목록 카드의 만든 사람 한 줄: 닉네임, 연령대, 성별 중 있는 값만 */
internal fun creatorBriefLine(c: CreatorBrief): String =
    listOfNotNull(c.nickname.ifBlank { null }, publicAgeText(c.ageGroup), publicGenderText(c.gender)).joinToString(" · ")

// ---------------- 버튼 상태 ----------------

/** 버튼 하나의 상태: 숨기거나, 누를 수 있거나, 이유와 함께 눌리지 않게 보임 */
sealed interface Act {
    data object Hidden : Act
    data object Enabled : Act
    data class Disabled(val reason: String) : Act
}

val Act.visible get() = this !is Act.Hidden
val Act.enabled get() = this is Act.Enabled

/** 상세 화면의 버튼들. 내보내기는 참여자 줄마다 다름 (canKick) */
data class UserQuestActions(
    val join: Act,
    val cancel: Act,
    val verify: Act,
    val share: Act,
    val edit: Act,
    val delete: Act,
    val report: Act,
)

/**
 * 수행일 전에 [도착 인증하기] 아래에 보이는 이유. 서버가 수행일이 아니라고 거절할 때(USERQUEST4001)의 문구와 같아야
 * 다시 받은 상세의 버튼 아래 이유와 오류가 같은 문장으로 두 번 보이지 않음 (visibleActionError)
 */
internal const val QUEST_DAY_ONLY_MESSAGE = "수행일 당일에만 인증할 수 있어요."

/** 모집이 끝나 [참여 취소]가 숨겨졌을 때 그 자리에 보이는 안내. 버튼이 말없이 사라져 나가는 방법을 찾아 헤매지 않게 */
internal const val CANCEL_CLOSED_MESSAGE = "모집이 마감돼 참여를 취소할 수 없어요. 수행일이 지나면 자동으로 끝나요."

/**
 * [참여 취소] 대신 CANCEL_CLOSED_MESSAGE를 보일지. 만든 사람이 아닌 참여자가 아직 인증하지 않았는데 모집이 끝나 취소할 수 없고,
 * 퀘스트가 아직 진행 중일 때(수행일 전 마감, 오늘 수행, 성공한 그날)만. 끝난 퀘스트, 모집 중(취소 버튼이 보임), 인증한 사람, 만든 사람은 null
 */
internal fun cancelClosedNotice(d: UserQuestDetail, today: LocalDate): String? {
    val stillOn = d.status == UserQuestStatus.CLOSED || d.status == UserQuestStatus.TODAY ||
        (d.status == UserQuestStatus.SUCCEEDED && isQuestDay(d.questDate, today))
    val locked = d.isMember && !d.isCreator && !d.verified && !canJoinNow(d.recruiting, d.status)
    return if (locked && stillOn) CANCEL_CLOSED_MESSAGE else null
}

/**
 * 서버가 준 상세(상태, 모집 중인지, 나의 상태, 인원)로 정한 버튼 상태. today = 오늘(한국 시간)
 *   - 참여: 참여자가 아니고 모집 중이며 아직 성공하지 않았을 때 (canJoinNow). 정원이 찼으면 이유와 함께 눌리지 않음
 *   - 참여 취소: 만든 사람이 아닌 참여자가 인증하기 전에, 모집 중이고 성공 전일 때
 *   - 인증: 참여자가 아직 인증하지 않았을 때. 오늘 수행이면 누를 수 있고, 성공한 뒤에도 수행일 당일이면 누를 수 있음(+100점).
 *           수행일 전(모집 중, 모집 마감)이면 수행일에 인증한다고 알림. 끝났거나 모집에 실패했으면 숨김
 *   - 공유: 새로 참여할 수 있을 때만 (모집이 끝난 퀘스트의 초대 코드는 쓸모가 없음). 참여하지 않은 사람에게도 보임
 *   - 수정: 만든 사람이 성공 전이고 끝나기 전일 때 (isEditable). 삭제: 만든 사람이면 언제나 (성공했거나 끝난 것도 됨)
 *   - 신고: 만든 사람이 아니면 언제나
 */
internal fun actionsFor(d: UserQuestDetail, today: LocalDate): UserQuestActions {
    val joinable = canJoinNow(d.recruiting, d.status)
    return UserQuestActions(
        join = when {
            d.isMember || !joinable -> Act.Hidden
            d.memberCount >= d.capacity -> Act.Disabled(QUEST_FULL_MESSAGE)
            else -> Act.Enabled
        },
        cancel = if (d.isMember && !d.isCreator && !d.verified && joinable) Act.Enabled else Act.Hidden,
        verify = when {
            !d.isMember || d.verified -> Act.Hidden
            d.status == UserQuestStatus.TODAY -> Act.Enabled
            d.status == UserQuestStatus.SUCCEEDED && isQuestDay(d.questDate, today) -> Act.Enabled
            d.status == UserQuestStatus.RECRUITING || d.status == UserQuestStatus.CLOSED -> Act.Disabled(QUEST_DAY_ONLY_MESSAGE)
            else -> Act.Hidden
        },
        share = if (joinable) Act.Enabled else Act.Hidden,
        edit = if (isEditable(d)) Act.Enabled else Act.Hidden,
        delete = if (d.isCreator) Act.Enabled else Act.Hidden,
        report = if (!d.isCreator) Act.Enabled else Act.Hidden,
    )
}

/**
 * 상세의 [지도에서 보기]를 보일지: 뽈뽈에 있는 장소(placeId가 있음)이고 서버로 나간 동작이 없을 때만.
 * 지도로 가면 같이 퀘스트 화면을 걷어내서 ViewModel이 사라지므로, 동작 중에 누르면 그 결과를 잃음
 */
internal fun canShowOnMap(d: UserQuestDetail, busy: Boolean): Boolean = d.placeId != null && !busy

/**
 * 만든 사람이 이 참여자를 내보낼 수 있는지: 모집 중이고 성공 전이며(canJoinNow), 만든 사람이나 나가 아니며, 인증하기 전이고,
 * 서버가 userId를 줬을 때
 */
internal fun canKick(d: UserQuestDetail, m: UserQuestMemberItem): Boolean =
    d.isCreator && canJoinNow(d.recruiting, d.status) && !m.isCreator && !m.isMe && !m.verified && m.userId != null

// ---------------- 상태 안내와 인증 결과 ----------------

/**
 * 상세 위쪽의 상태 안내 한 줄 (없으면 null). today = 오늘(한국 시간)
 *   - 모집 중·모집 마감: 참여자에게 만나는 날과 성공 규칙. 모집 중인데 아직 혼자면 마감까지 친구를 불러야 한다고 알림
 *   - 오늘 수행: 몇 명 더 인증하면 성공하는지 (서버의 verifiedCount로 셈)
 *   - 성공: 받은 점수. 아직 인증하지 않았는데 수행일 당일이면 지금 인증하면 받는다고 알림
 *   - 끝남·모집 실패: 점수 없이 끝났다는 것
 * 참여하지 않은 사람에게는 진행 중인 퀘스트의 안내가 없음 ([참여하기]와 맨 위 일정이 알림)
 */
internal fun statusNotice(d: UserQuestDetail, today: LocalDate): String? {
    val bonus = UserQuestRules.BONUS_POINT
    val min = UserQuestRules.MIN_SUCCESS_MEMBERS
    return when (d.status) {
        UserQuestStatus.SUCCEEDED -> when {
            !d.isMember -> "파티원이 함께 인증해서 성공한 퀘스트예요."
            d.myRewardPoint > 0 -> "파티 성공! +${d.myRewardPoint}점을 받았어요."
            // 상세는 나중에 다시 볼 수도 있어서 "오늘"이 아니라 "그날"이라고 씀 (인증 직후의 verifySuccessMessage는 "오늘"이 맞음)
            d.verified -> "파티 성공! 그날 이미 성공 보너스를 받아서 점수는 없어요."
            isQuestDay(d.questDate, today) -> "파티가 성공했어요! 오늘 안에 장소에서 인증하면 +${bonus}점을 받아요."
            else -> "파티는 성공했지만 인증하지 않아서 점수는 없어요."
        }
        UserQuestStatus.ENDED ->
            if (d.isMember) "수행일이 지났어요. ${min}명 이상 인증하지 못해서 점수 없이 끝났어요." else "끝난 퀘스트예요."
        UserQuestStatus.CANCELLED ->
            if (d.isMember) "모집 마감까지 함께할 사람이 없어서 모집에 실패했어요." else "모집에 실패한 퀘스트예요."
        UserQuestStatus.TODAY -> when {
            !d.isMember -> null
            // 마감 = 수행일이라 오늘까지 모집 중인데 아직 혼자: 혼자 인증해서는 성공하지 않는다고 알림
            d.memberCount < min -> "아직 혼자예요. 오늘 친구가 참여해서 함께 인증해야 성공해요. 초대 코드를 나눠 보세요."
            else -> {
                val head = if (d.verified) "인증을 마쳤어요." else "오늘이 수행일이에요!"
                "$head ${remainingToSuccess(d.verifiedCount)}명 더 인증하면 성공하고, 인증한 사람은 모두 +${bonus}점을 받아요(하루 한 번)."
            }
        }
        UserQuestStatus.RECRUITING, UserQuestStatus.CLOSED -> when {
            !d.isMember -> null
            // 모집 마감이 지날 때까지 만든 사람 혼자면 모집 실패가 됨
            d.recruiting && d.memberCount < min ->
                "${longDayText(d.recruitUntil)}까지 함께할 친구가 참여하지 않으면 모집에 실패해요. 초대 코드를 나눠 보세요."
            else -> "${longDayText(d.questDate)}에 만나요! 그날 장소에서 ${min}명 이상 인증하면 인증한 사람 모두 +${bonus}점을 받아요(하루 한 번)."
        }
        else -> null
    }
}

/**
 * 화면에 보일 동작 오류. 다시 받은 상세의 버튼 아래에 같은 이유가 이미 보이면(정원이 가득 찼어요, 수행일 당일에만 등) 오류는 숨겨서
 * 같은 문장이 두 번 보이지 않게 함
 */
internal fun visibleActionError(error: String?, d: UserQuestDetail?, today: LocalDate): String? {
    if (error == null || d == null) return error
    val a = actionsFor(d, today)
    val shownAsReason = listOf(a.join, a.verify).mapNotNull { (it as? Act.Disabled)?.reason }
    return error.takeUnless { it in shownAsReason }
}

/**
 * 인증했지만 퀘스트가 아직 성공하지 않았을 때 위쪽 배너에 보일 문구. 한 줄만 둠:
 * 몇 명 더 인증하면 성공하는지는 바로 아래 상태 안내(statusNotice)가 알려서, 배너에도 쓰면 같은 뜻이 두 번 보임
 */
internal const val VERIFIED_NOTICE = "인증했어요."

/**
 * 인증 뒤 퀘스트가 성공한 상태일 때(이 인증으로 2명이 됐거나, 이미 성공한 퀘스트에 같은 날 인증함) 축하 창에 보일 문구.
 * 받은 점수가 0이면 하루 한 번 규칙 때문에 점수 없이 성공한 것
 */
internal fun verifySuccessMessage(r: UserQuestVerifyResponse): String =
    if (r.earnedPoint > 0) "파티 성공! +${r.earnedPoint}점을 받았어요." else "파티 성공! 오늘은 이미 성공 보너스를 받아서 점수는 없어요."

// ---------------- 공유와 초대 코드 ----------------

internal fun shareSubject(d: UserQuestDetail): String = "[뽈뽈] ${d.title}"

/** 공유 문구 (제목, 장소, 수행일, 모집 마감일, 초대 코드와 입력 방법). 좌표는 넣지 않음 */
internal fun shareText(d: UserQuestDetail): String = listOf(
    "뽈뽈 파티 퀘스트에 초대해요!",
    "「${d.title}」",
    "장소: ${d.placeName}" + d.address.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
    "수행일: ${longDayText(d.questDate)} (그날 장소에서 함께 인증해요)",
    "모집 마감: ${longDayText(d.recruitUntil)}까지",
    "초대 코드: ${d.shareCode}",
    "뽈뽈 앱 홈의 [파티 퀘스트] 카드에서 [코드로 참여]를 눌러 초대 코드를 입력해 주세요.",
).joinToString("\n")

/** 입력한 초대 코드를 서버가 아는 모양으로: 공백을 모두 빼고 대문자로 */
internal fun normalizeShareCode(input: String): String = input.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)

/** 6자리이고 서버가 만드는 글자(0, O, 1, I 제외)만 쓰였는지 */
internal fun isValidShareCode(code: String): Boolean =
    code.length == UserQuestRules.SHARE_CODE_LENGTH && code.all { it in UserQuestRules.SHARE_CODE_ALPHABET }

/** 초대 코드 입력칸의 예시. 초대 코드에 쓰는 글자(SHARE_CODE_ALPHABET)만으로 적어야 함: 0, O, 1, I가 들어 있으면 예시를 그대로 넣어도 거절됨 */
internal const val SHARE_CODE_EXAMPLE = "AB2C3D"

/** 헷갈려서 초대 코드에 쓰지 않는 글자 */
private const val CONFUSABLE_CODE_CHARS = "0O1I"

/** "초대 코드: ABC234"처럼 표시가 붙은 코드. 공유 문구를 통째로 붙여 넣으면 이 줄이 들어 있음 */
private val MARKED_SHARE_CODE =
    Regex("초대\\s*코드\\s*[:：]?\\s*([A-Za-z0-9]{${UserQuestRules.SHARE_CODE_LENGTH}})(?![A-Za-z0-9])")

/** 앞뒤가 글자나 숫자로 이어지지 않는 코드 모양 낱말 (서버가 만드는 글자 6개, 대소문자 무시) */
private val STANDALONE_SHARE_CODE =
    Regex("(?<![A-Za-z0-9])[A-HJ-NP-Za-hj-np-z2-9]{${UserQuestRules.SHARE_CODE_LENGTH}}(?![A-Za-z0-9])")

/**
 * 입력에서 초대 코드를 뽑아 대문자로 돌려줌. 공유 문구를 통째로 붙여 넣어도 "초대 코드" 뒤의 6자리를 찾음
 * (여러 곳이면 마지막이 코드 줄). 표시가 없으면 앞뒤가 이어지지 않는 코드 모양 낱말이 하나일 때 그것을, 아니면 공백을 뺀 입력 전체를 돌려줌.
 * 돌려준 값을 코드로 쓸 수 있는지는 shareCodeProblem이 봄
 */
internal fun extractShareCode(input: String): String {
    MARKED_SHARE_CODE.findAll(input).lastOrNull()?.let { return it.groupValues[1].uppercase(Locale.ROOT) }
    val words = STANDALONE_SHARE_CODE.findAll(input).map { it.value }.toList()
    if (words.size == 1) return words[0].uppercase(Locale.ROOT)
    return normalizeShareCode(input)
}

/** 초대 코드로 쓸 수 없는 이유 (쓸 수 있으면 null). 서버를 부르기 전에 알림. code는 extractShareCode를 거친 값 */
internal fun shareCodeProblem(code: String): String? = when {
    isValidShareCode(code) -> null
    code.length == UserQuestRules.SHARE_CODE_LENGTH && code.all { it in 'A'..'Z' || it in '0'..'9' } && code.any { it in CONFUSABLE_CODE_CHARS } ->
        "초대 코드에는 0, O, 1, I를 쓰지 않아요. 비슷하게 생긴 글자를 다시 확인해 주세요."
    else -> "초대 코드는 영문 대문자와 숫자 ${UserQuestRules.SHARE_CODE_LENGTH}자리예요."
}

/** 초대 코드 입력칸에 담을 값. 짧은 입력은 그대로 두고, 길게 붙여 넣은 문구는 그 안의 코드를 뽑아 담음 (그냥 자르면 코드가 잘려 나감) */
internal fun shareCodeFieldValue(text: String): String =
    if (text.length <= UserQuestRules.SHARE_CODE_INPUT_MAX) text else extractShareCode(text).take(UserQuestRules.SHARE_CODE_INPUT_MAX)

// ---------------- 에러 문구 ----------------

/**
 * 같이 퀘스트 요청이 실패했을 때 화면에 보여줄 문구.
 * 서버 문구는 앱과 말투가 달라서("~습니다") 이 화면에서 만나는 코드는 앱 말투로 바꿈.
 * 도착 인증의 위치·온보딩 거절(COMPLETION400x)은 지도 화면의 rejectMessage를 그대로 쓰고,
 * 그 밖의 실패(NETWORK, DECODE, 서버 문구가 이미 앱 말투인 것)는 받은 문구 그대로
 */
internal fun questErrorMessage(e: Throwable): String = when ((e as? ApiException)?.code) {
    UserQuestCodes.NOT_FOUND -> QUEST_NOT_FOUND_MESSAGE
    UserQuestCodes.CREATOR_ONLY -> "퀘스트를 만든 사람만 할 수 있어요."
    UserQuestCodes.NOT_QUEST_DAY -> QUEST_DAY_ONLY_MESSAGE
    UserQuestCodes.RECRUIT_CLOSED -> "모집이 끝났어요."
    UserQuestCodes.QUEST_CLOSED -> "끝났거나 모집에 실패한 퀘스트예요."
    UserQuestCodes.FORBIDDEN_WORD -> "제목이나 설명에 사용할 수 없는 단어가 들어 있어요."
    UserQuestCodes.PLACE_NOT_VERIFIED -> "서울 안에서 카카오로 확인되는 장소만 고를 수 있어요."
    UserQuestCodes.CAPACITY_BELOW_MEMBERS -> "정원은 지금 참여한 사람 수보다 적게 정할 수 없어요."
    UserQuestCodes.CREATOR_NOT_ALLOWED -> "만든 사람은 할 수 없는 일이에요."
    UserQuestCodes.ALREADY_VERIFIED_LOCKED -> "이미 인증한 참여자는 취소하거나 내보낼 수 없어요."
    UserQuestCodes.NOT_A_MEMBER -> "이 퀘스트의 참여자가 아니에요."
    UserQuestCodes.ALREADY_JOINED -> "이미 참여한 퀘스트예요."
    UserQuestCodes.FULL -> QUEST_FULL_MESSAGE
    UserQuestCodes.ALREADY_VERIFIED -> "이미 인증했어요."
    UserQuestCodes.ALREADY_SUCCEEDED -> "이미 성공한 퀘스트예요."
    UserQuestCodes.ALREADY_REPORTED -> "이미 신고한 퀘스트예요."
    UserQuestCodes.DAILY_LIMIT -> "오늘 만들 수 있는 퀘스트 수를 넘었어요. 내일 다시 만들어 주세요."
    "PLACE404" -> "존재하지 않는 장소예요."
    "KAKAO502" -> "카카오 서버에서 응답이 없어요. 잠시 후 다시 시도해 주세요."
    else -> rejectMessage(e) ?: "잠시 후 다시 시도해 주세요."
}

/**
 * 초대 코드로 퀘스트를 찾지 못했을 때의 안내. 코드 찾기의 404는 상세 화면의 404 문구와 구분함.
 * 서버는 코드가 틀렸을 때뿐 아니라 참여하지 않은 사람에게 끝났거나 성공했거나 모집에 실패했거나 숨겨진 퀘스트의 맞는 코드에도 404를 주므로
 * "코드를 다시 확인해 주세요"라고만 하면 맞는 코드를 의심하게 됨
 */
internal fun codeLookupMessage(e: Throwable): String =
    if ((e as? ApiException)?.code == UserQuestCodes.NOT_FOUND) {
        "이 초대 코드로 찾을 수 있는 퀘스트가 없어요. 코드가 틀렸거나 이미 끝난 퀘스트일 수 있어요."
    } else {
        questErrorMessage(e)
    }

// ---------------- 상세 화면의 동작 ----------------

/** 상세 화면에서 서버로 나가는 동작. 한 번에 하나만 보냄 (서로 부딪히는 동작이라서) */
enum class DetailAction { JOIN, CANCEL, VERIFY, DELETE, KICK, REPORT }

/** 상세를 못 찾았을 때 (삭제됐거나, 참여자가 아닌데 끝났거나 숨겨졌거나 성공했거나 모집에 실패함) */
internal const val QUEST_NOT_FOUND_MESSAGE = "퀘스트를 찾을 수 없어요. 삭제됐거나 이미 끝난 퀘스트일 수 있어요."

/** 인증하려고 지금 위치를 받았는데 못 받았을 때 (지도 화면의 도착 인증과 같은 문구) */
internal const val LOCATION_FAILED_MESSAGE = "지금 위치를 찾지 못했어요. 잠시 후 다시 시도해 주세요."

/** 기기의 위치(GPS)를 꺼 둔 채 인증을 눌렀을 때. 켜기 전에는 위치를 받을 수 없어서 기다리지 않고 바로 알림 (지도 화면의 안내와 같은 말투) */
internal const val GPS_OFF_MESSAGE = "기기의 위치(GPS)가 꺼져 있어요. 켜면 도착을 인증할 수 있어요."

/** 위치를 못 받았을 때의 안내: 기기의 위치(GPS)가 꺼져 있으면 그것을, 아니면 잠시 후 다시 해 보라고 함 */
internal fun locationFailedMessage(gpsOn: Boolean): String = if (gpsOn) LOCATION_FAILED_MESSAGE else GPS_OFF_MESSAGE

internal const val CANCELLED_NOTICE = "참여를 취소했어요."
internal const val DELETED_NOTICE = "퀘스트를 삭제했어요."

/**
 * 동작이 서버에서 잘 끝난 뒤 상세를 다시 받았더니 퀘스트가 보이지 않을 때(USERQUEST404) 알릴 안내. null이면 정말 "찾을 수 없어요".
 * 참여를 취소하면 나는 더 이상 참여자가 아니라서, 참여자에게만 보이는 퀘스트(신고가 쌓여 숨겨진 것 등)는 다시 받을 때 404가 됨.
 * 이때 "찾을 수 없어요"를 보이면 안 됨: 취소는 잘 됐으니 그렇게 알리고 이전 화면으로 돌아감
 */
internal fun leaveNoticeWhenGone(action: DetailAction?): String? = when (action) {
    DetailAction.CANCEL -> CANCELLED_NOTICE
    else -> null
}

/**
 * [도착 인증하기]를 누를 수 없는 이유 (누를 수 있으면 null). distance = 내 위치에서 장소까지의 거리(m), 아직 모르면 null.
 * 거리를 모르면 막지 않음: 위치 권한을 요청하는 것도, 반경 안인지 판정하는 것도 인증을 눌렀을 때 하고, 서버가 최종 판단함
 */
internal fun verifyBlocker(radius: Int, distance: Float?): String? =
    if (distance != null && distance > radius) "장소에서 ${distance.toInt()}m 떨어져 있어요. ${radius}m 안으로 오면 인증할 수 있어요." else null

/**
 * 정확한 위치 권한을 못 받았을 때의 안내. coarse = 대략적인 위치는 허용했는지.
 * needSettings = 시스템 권한 창을 더 띄울 수 없어서 설정 화면에서 허용해야 하는 상태
 */
internal fun verifyPermissionMessage(coarse: Boolean, needSettings: Boolean): String = when {
    needSettings -> "도착 인증에는 정확한 위치가 필요해요. 설정에서 위치 권한을 허용해 주세요."
    !coarse -> "위치 권한을 허용하면 도착을 인증할 수 있어요."
    else -> "정확한 위치를 허용해야 도착을 인증할 수 있어요."
}

// ---------------- 목록의 범위와 동작 실패의 분류 ----------------

/** 공개 목록의 범위: 내 주변(NEAR_RADIUS_M 안, 카드에 거리를 보여 줌) 또는 전체. 둘 다 최신순 */
enum class ListScope(val label: String) {
    NEARBY("근처"),
    ALL("전체"),
}

/** 목록을 처음 받을 때의 범위: 위치를 알면 근처, 모르면 전체. 그 뒤에는 사용자가 고른 범위를 둠 */
internal fun startScope(hasLocation: Boolean): ListScope = if (hasLocation) ListScope.NEARBY else ListScope.ALL

/**
 * 화면이 다시 보일 때(ON_RESUME) 조용히 새로 받을지.
 *   startCount    = 이 화면이 보이기 시작한 횟수 (ON_START, 이번 포함, 1부터)
 *   resumedBefore = 전에 ON_RESUME을 받은 적이 있는지
 *
 * 처음 들어온 것(startCount 1, 아직 resume한 적 없음)은 받지 않음: 처음 받기는 ViewModel이 만들어질 때(목록은 위치를 알았을 때) 이미 나갔는데,
 * 화면 전환(약 0.7초)이 끝나고 오는 첫 ON_RESUME에서 또 받으면 같은 요청이 두 번 나감.
 * 그 밖에는 새로 받음:
 *   - startCount가 2 이상: 상세·수정 같은 다른 화면에 갔다가 돌아옴. 화면에 들어오자마자(전환이 끝나기 전에) 떠났다 돌아온 것도 여기임:
 *     ON_RESUME은 전환이 끝나야 오므로 그때는 한 번도 못 받았지만, ON_START는 전환을 기다리지 않고 와서 센다
 *   - resumedBefore: 공유 창·권한 창·다른 앱에서 돌아옴. 잠깐 멈췄다 돌아온 것이라 ON_START 없이 ON_RESUME만 옴
 */
internal fun shouldRefreshOnResume(startCount: Int, resumedBefore: Boolean): Boolean = startCount > 1 || resumedBefore

// ---------------- 목록 카드와 쪽 이어 붙이기 ----------------

/** 목록 카드의 장소 줄: "장소 이름 · 카테고리 이름". 뽈뽈 카테고리가 없는 장소(편의점 등)는 장소 이름만. 이름을 모르는 카테고리는 코드 그대로(마이페이지와 같음) */
internal fun questPlaceLine(q: UserQuestSummary, categoryNames: Map<String, String>): String =
    listOfNotNull(q.placeName.ifBlank { null }, q.category?.let { categoryNames[it] ?: it }).joinToString(" · ")

/** 목록 카드의 날짜·인원 줄: "12.12(토) 수행 · 12.11까지 모집 · 참여 2/3명" (모집이 끝났으면 "12.12(토) 수행 · 참여 2/3명") */
internal fun questMetaLine(q: UserQuestSummary): String =
    "${scheduleText(q.questDate, q.recruitUntil, q.recruiting)} · ${memberCountText(q.memberCount, q.capacity)}"

/** 장소 검색 결과 한 줄: "주소 · 카테고리 이름 · 거리" (있는 것만). 거리는 내 위치를 보냈을 때만 옴 */
internal fun candidateLine(c: PlaceCandidate, categoryNames: Map<String, String>): String =
    listOfNotNull(c.address.ifBlank { null }, c.category?.let { categoryNames[it] ?: it }, c.distance?.let { distanceText(it.toFloat()) })
        .joinToString(" · ")

/** 목록의 첫 쪽을 받았을 때의 상태 */
internal fun firstQuestPage(page: UserQuestListResponse): Paged<UserQuestSummary> =
    Paged(items = page.items.distinctBy { it.userQuestId }, nextCursor = page.nextCursor, hasNext = page.hasNext, loaded = true)

/** 다음 쪽을 이어 붙인 상태. 쪽 사이에 목록이 바뀌어 같은 퀘스트가 두 번 와도 한 번만 둠 (목록의 key가 겹치면 화면이 죽음) */
internal fun Paged<UserQuestSummary>.withNextPage(page: UserQuestListResponse): Paged<UserQuestSummary> = copy(
    items = (items + page.items).distinctBy { it.userQuestId },
    nextCursor = page.nextCursor,
    hasNext = page.hasNext,
    loaded = true,
    loading = false,
    error = null,
)

/**
 * 받아 봤는데 정말 한 줄도 없는지. hasNext가 남아 있으면 지금 받은 쪽만 비어 있는 것이라(공개 목록은 반경 필터로 거른 뒤
 * 한 쪽을 못 채우고 읽기를 멈출 수 있음) 빈 목록이 아니고, 목록 끝이 다음 쪽을 이어 받음
 */
internal fun isQuestListEmpty(list: Paged<UserQuestSummary>): Boolean =
    list.loaded && list.items.isEmpty() && !list.hasNext && list.error == null

/** 같이 퀘스트 동작(참여, 취소, 인증 등)이 실패했을 때 화면이 해야 할 일 */
enum class FailureKind {
    /** 원하던 상태가 이미 됐다(이미 참여했다, 이미 참여자가 아니다 등). 오류로 보이지 않고 상세를 다시 받아 맞춤 */
    WANTED_STATE,

    /** 퀘스트가 사라졌다(USERQUEST404). "찾을 수 없어요"로 바꿈 */
    GONE,

    /** 앱이 아는 상태가 서버와 어긋나 있었다. 이유를 알리고 상세를 다시 받아 맞춤 */
    STALE,

    /** 그 밖의 실패. 이유만 알림 */
    SHOW_ONLY,
}

/** 실패한 동작의 에러 코드(code, 네트워크 오류처럼 코드가 없으면 null)를 화면이 할 일로 나눔. wanted = 그 동작이 원하던 상태가 이미 된 코드들 */
internal fun classifyActionFailure(code: String?, wanted: Set<String> = emptySet()): FailureKind = when {
    code == null -> FailureKind.SHOW_ONLY
    code in wanted -> FailureKind.WANTED_STATE
    code == UserQuestCodes.NOT_FOUND -> FailureKind.GONE
    code in UserQuestCodes.STALE_STATE -> FailureKind.STALE
    else -> FailureKind.SHOW_ONLY
}

/** 서버가 거절한 요청 필드 중 장소에 해당하는 것들 */
private val PLACE_FIELDS = listOf("placeId", "kakaoPlaceId", "placeName", "lat", "lng")

/**
 * 만들기·수정을 서버가 거절한 이유를 입력칸별 오류로 나눔. COMMON400이면 서버가 준 칸별 이유(fields)를 그 칸에,
 * 장소를 쓸 수 없거나 정원이 모자라면 message를 그 칸에 붙임. 모집이 끝나서 마감일을 바꿀 수 없으면(USERQUEST4007) 날짜 칸에.
 * 칸을 알 수 없는 이유(하루 한도, 금칙어 등)는 빈 오류를 돌려주고, 화면이 아래쪽 안내로 보임
 */
internal fun formErrorsOfFailure(code: String, fields: Map<String, String>, message: String): FormErrors = when {
    code == "COMMON400" && fields.isNotEmpty() -> FormErrors(
        place = PLACE_FIELDS.firstNotNullOfOrNull { fields[it] },
        title = fields["title"],
        description = fields["description"],
        // 날짜 오류 자리는 기간 단계에 하나뿐이라 둘 다 오면 수행일 이유만 보임. 수행일을 고치면 모집 마감일이 기본값으로
        // 다시 맞춰져서(onQuestDate) 마감일 이유는 쓸모가 없어지고, 수정 요청은 수행일을 보내지 않아 마감일 이유만 옴
        dates = fields["questDate"] ?: fields["recruitUntil"],
        capacity = fields["capacity"],
    )
    code == UserQuestCodes.PLACE_NOT_VERIFIED || code == "PLACE404" -> FormErrors(place = message)
    code == UserQuestCodes.CAPACITY_BELOW_MEMBERS -> FormErrors(capacity = message)
    // 수정에서 4007은 모집 마감일을 바꾸려 했는데 그새 모집이 끝난 것뿐 (수행일은 보내지 않음)
    code == UserQuestCodes.RECRUIT_CLOSED -> FormErrors(dates = message)
    else -> FormErrors()
}

/** 만들기·수정이 서버에 거절됐을 때 화면이 보일 것: 칸별 오류와, 칸을 알 수 없을 때 아래쪽에 보일 문구(칸에 보였으면 null) */
internal data class FormFailure(val errors: FormErrors, val message: String?)

/**
 * 실패(e)를 화면이 보일 모양으로 바꿈. 서버가 칸별 이유(COMMON400)를 줬거나 장소·정원 문제면 그 칸에 보이고,
 * 그 밖의 이유(하루 한도, 금칙어, 카카오 오류, 인터넷 끊김, 어느 칸인지 모르는 입력 오류 등)는 아래쪽 문구로 보임.
 * 같은 이유가 칸과 아래쪽에 두 번 보이지 않게 칸에 보였으면 message는 null
 */
internal fun formFailureOf(e: Throwable): FormFailure {
    val message = questErrorMessage(e)
    val errors = formErrorsOfFailure((e as? ApiException)?.code.orEmpty(), fieldErrorsOf(e), message)
    return FormFailure(errors, message.takeUnless { errors.any })
}

// ---------------- 만들기와 수정 입력 ----------------

/** 만들기·수정 화면 제목. 수정 화면도 "파티 퀘스트"라고 불러서 어떤 퀘스트를 고치는지 헷갈리지 않게 함 */
internal fun formScreenTitle(editing: Boolean): String = if (editing) "파티 퀘스트 수정" else "파티 퀘스트 만들기"

/** 만들기에서 고른 장소. placeId가 있으면 뽈뽈에 있는 장소라서 placeId만 보내고, 없으면 카카오 검색 결과라서 kakaoPlaceId와 좌표를 보냄 */
data class PickedPlace(
    val name: String,
    val address: String,
    val category: String?,
    val lat: Double,
    val lng: Double,
    val placeId: Long?,
    val kakaoPlaceId: String?,
) {
    companion object {
        /** 장소 검색 결과에서 고른 장소 */
        fun from(c: PlaceCandidate) = PickedPlace(
            name = c.name, address = c.address, category = c.category, lat = c.lat, lng = c.lng,
            placeId = c.placeId, kakaoPlaceId = c.kakaoPlaceId,
        )

        /** 지도에서 고른 장소 (뽈뽈에 있는 장소) */
        fun from(d: PlaceDetail) = PickedPlace(
            name = d.name,
            address = d.roadAddress?.ifBlank { null } ?: d.address,
            category = d.category.ifEmpty { null },
            lat = d.lat, lng = d.lng, placeId = d.placeId, kakaoPlaceId = null,
        )
    }
}

/** 만들기·수정 화면의 입력값 */
data class FormInput(
    val place: PickedPlace?,
    val title: String,
    val description: String,
    val questDate: LocalDate, // 수행일 (만나서 인증하는 날)
    val recruitUntil: LocalDate, // 모집 마감일
    val capacity: Int,
)

/** 칸별 사전 검증 결과 (null이면 문제 없음) */
data class FormErrors(
    val place: String? = null,
    val title: String? = null,
    val description: String? = null,
    val dates: String? = null,
    val capacity: String? = null,
) {
    val any get() = place != null || title != null || description != null || dates != null || capacity != null
}

/**
 * [퀘스트 만들기]·[수정하기] 바로 위에 보일 요약: "입력한 내용을 확인해 주세요: 장소, 제목". 칸 순서는 화면 순서(장소, 제목, 설명, 날짜, 정원).
 * 화면이 길어서 칸의 오류 문구가 이 버튼에서 멀리 있고(위쪽 밖일 수도 있음), 요약이 없으면 버튼을 눌러도 아무 일도 없어 보임.
 * 칸 오류가 없으면 null
 */
internal fun formErrorSummary(errors: FormErrors): String? {
    val names = listOfNotNull(
        "장소".takeIf { errors.place != null },
        "제목".takeIf { errors.title != null },
        "설명".takeIf { errors.description != null },
        "날짜".takeIf { errors.dates != null },
        "정원".takeIf { errors.capacity != null },
    )
    return if (names.isEmpty()) null else "입력한 내용을 확인해 주세요: ${names.joinToString(", ")}"
}

/** 만들기·수정 화면의 입력 카드. 칸 오류가 생겼을 때 어느 카드로 스크롤할지 정하려고 나눔 (제목과 설명은 같은 "내용" 카드) */
internal enum class FormSection { PLACE, CONTENT, PERIOD, CAPACITY }

/** 칸 오류가 있는 맨 위 카드 (화면 순서: 장소, 내용, 날짜, 정원). 칸 오류가 없으면 null */
internal fun firstErrorSection(errors: FormErrors): FormSection? = when {
    errors.place != null -> FormSection.PLACE
    errors.title != null || errors.description != null -> FormSection.CONTENT
    errors.dates != null -> FormSection.PERIOD
    errors.capacity != null -> FormSection.CAPACITY
    else -> null
}

/**
 * 만들기·수정 화면의 단계 ("발자국 따라가기"). 카드 왼쪽 번호 동그라미가 number, 카드 맨 위 질문이 question.
 * 화면 순서와 같음: 장소, 이름(제목·설명), 날짜(수행일·모집 마감일), 정원, 만든 사람 정보
 */
internal enum class FormStep(val question: String) {
    PLACE("어디서 만날까요?"),
    CONTENT("이름을 지어 주세요"),
    PERIOD("언제 만날까요?"),
    CAPACITY("몇 명이서 갈까요?"),
    PROFILE("내 정보를 보여 줄까요?"),
    ;

    val number: Int get() = ordinal + 1
}

/** 번호 동그라미의 모양: 아직(연보라), 채워짐(보라), 오류(연한 빨강) */
internal enum class StepMark { TODO, DONE, ERROR }

/**
 * 단계가 채워졌는지. 장소는 골랐을 때, 이름은 제목이 앞뒤 공백을 빼고 TITLE_MIN~TITLE_MAX자일 때 (validateForm의 길이 규칙과 같음).
 * 날짜·정원·정보 공개는 처음부터 기본값이 있어서 늘 채워짐
 */
internal fun isStepFilled(step: FormStep, place: PickedPlace?, title: String): Boolean = when (step) {
    FormStep.PLACE -> place != null
    FormStep.CONTENT -> title.trim().length in UserQuestRules.TITLE_MIN..UserQuestRules.TITLE_MAX
    FormStep.PERIOD, FormStep.CAPACITY, FormStep.PROFILE -> true
}

/** 단계에 칸 오류가 있는지 (이름 단계는 제목·설명 둘 다. 정보 공개는 오류가 없음) */
internal fun stepHasError(step: FormStep, errors: FormErrors): Boolean = when (step) {
    FormStep.PLACE -> errors.place != null
    FormStep.CONTENT -> errors.title != null || errors.description != null
    FormStep.PERIOD -> errors.dates != null
    FormStep.CAPACITY -> errors.capacity != null
    FormStep.PROFILE -> false
}

/** 번호 동그라미의 모양. 오류가 채워짐보다 먼저 (제목 길이는 맞아도 서버가 거절한 경우 등) */
internal fun stepMark(step: FormStep, place: PickedPlace?, title: String, errors: FormErrors): StepMark = when {
    stepHasError(step, errors) -> StepMark.ERROR
    isStepFilled(step, place, title) -> StepMark.DONE
    else -> StepMark.TODO
}

/** 고를 수 있는 날짜 범위(양끝 포함). LocalDate는 Comparable<LocalDate>가 아니라서 Kotlin의 ClosedRange를 쓰지 않음 */
data class DateRange(val first: LocalDate, val last: LocalDate) {
    operator fun contains(day: LocalDate) = !day.isBefore(first) && !day.isAfter(last)
}

/** 수행일로 고를 수 있는 날: 오늘부터 14일 뒤까지 */
internal fun questDateRange(today: LocalDate) = DateRange(today, today.plusDays(UserQuestRules.MAX_QUEST_AHEAD_DAYS))

/** 모집 마감일로 고를 수 있는 날: 오늘부터 수행일까지 (수행일 당일 마감도 됨: 오늘 만들고 바로 같이 수행할 수 있음) */
internal fun recruitUntilRange(questDate: LocalDate, today: LocalDate) = DateRange(today, questDate)

/**
 * 수행일을 정했을 때의 모집 마감일: 수행일이 오늘이면 오늘(당일 마감), 아니면 수행일 전날.
 * 만들기 화면이 처음 보일 때와 수행일을 바꿀 때마다 이 날로 맞춤 (그 뒤 사용자가 마감일을 따로 고를 수 있음)
 */
internal fun defaultRecruitUntil(questDate: LocalDate, today: LocalDate): LocalDate =
    if (questDate.isAfter(today)) questDate.minusDays(1) else questDate

/** 수정 화면을 열 수 없을 때의 안내. 다시 해도 같아서 [다시 시도]는 붙이지 않음 */
internal const val NOT_EDITABLE_MESSAGE = "이 퀘스트는 고칠 수 없어요. 만든 사람만, 성공하기 전이고 수행일이 지나기 전에 고칠 수 있어요."

/**
 * 수정 화면이 열 수 있는 퀘스트인지: 만든 사람이 모집 중·모집 마감·오늘 수행(성공 전)일 때만 (상세의 [수정] 버튼과 같은 규칙).
 * 그중 모집 마감일은 모집 중(recruiting)일 때만 바꿀 수 있고, 수행일은 언제나 못 바꿈
 */
internal fun isEditable(d: UserQuestDetail): Boolean = d.isCreator && isOpen(d.status)

/**
 * 만들기·수정 화면이 장소나 퀘스트를 받지 못했을 때 [다시 시도]를 붙일지.
 * 없어졌거나(퀘스트 USERQUEST404, 장소 PLACE404) 다시 받아도 같은 이유는 붙이지 않고, 인터넷이 끊겼거나 서버 오류는 붙임
 */
internal fun isRetryableLoad(e: Throwable): Boolean = (e as? ApiException)?.code.let { it != UserQuestCodes.NOT_FOUND && it != "PLACE404" }

/** 서버 날짜("2026-12-02", 시각이 붙어 있어도 날짜만)를 읽음. 읽을 수 없으면 null (앱이 죽지 않게) */
internal fun parseDate(s: String): LocalDate? = runCatching { LocalDate.parse(s.substringBefore('T')) }.getOrNull()

/**
 * 정원을 current에서 delta만큼 바꾼 값. 2~10명 안에서만, 수정이면 지금 참여한 memberCount명 아래로는 내려가지 않음.
 * 정원 알약을 누르면 delta = 0으로 불러 고른 수를 범위 안으로 맞춤 (UserQuestFormViewModel.setCapacity)
 */
internal fun changedCapacity(current: Int, delta: Int, editing: Boolean, memberCount: Int): Int {
    // 참여자가 서버 상한(10명)보다 많게 오는 일은 없지만, 범위가 거꾸로 되면 coerceIn이 앱을 죽이므로 상한을 넘지 않게 함
    val min = (if (editing) maxOf(UserQuestRules.CAPACITY_MIN, memberCount) else UserQuestRules.CAPACITY_MIN)
        .coerceAtMost(UserQuestRules.CAPACITY_MAX)
    return (current + delta).coerceIn(min, UserQuestRules.CAPACITY_MAX)
}

/** 정원 알약으로 보일 수들 (2~10명) */
internal val CAPACITY_CHOICES: IntRange = UserQuestRules.CAPACITY_MIN..UserQuestRules.CAPACITY_MAX

/**
 * 정원 알약 n을 고를 수 있는지. changedCapacity가 n을 그대로 두면(범위 안이면) 고를 수 있음.
 * 수정 화면에서 지금 참여한 사람 수보다 적은 수는 고를 수 없어서 흐리게 보이고 눌리지 않음
 */
internal fun isCapacitySelectable(n: Int, editing: Boolean, memberCount: Int): Boolean = changedCapacity(n, 0, editing, memberCount) == n

/**
 * 제목·설명 칸 아래에 보일 글자 수 "3/30자". 앞뒤 공백을 자른 길이로 셈 (validateForm과 같은 기준이라 안내와 검증이 어긋나지 않음)
 */
internal fun lengthCounter(text: String, max: Int): String = "${text.trim().length}/${max}자"

/** 글자 수(앞뒤 공백을 자른 길이)가 max를 넘었는지. 넘으면 글자 수를 오류 색으로 보임 */
internal fun isOverLength(text: String, max: Int): Boolean = text.trim().length > max

/** 장소 검색어로 쓸 수 없는 이유 (쓸 수 있으면 null). 서버를 부르기 전에 알림 */
internal fun searchQueryProblem(query: String): String? = when {
    query.trim().isEmpty() -> "장소 이름을 입력해 주세요."
    query.trim().length > UserQuestRules.SEARCH_QUERY_MAX -> "검색어는 ${UserQuestRules.SEARCH_QUERY_MAX}자까지 쓸 수 있어요."
    else -> null
}

/** 줄바꿈 문자(줄 바꿈, 캐리지 리턴, 세로 탭, 쪽 넘김, NEL, 줄·문단 구분자)와 탭. 제목 칸에서 공백으로 바꿈 (titleFieldValue) */
private val TITLE_BREAK_CHARS = setOf('\n', '\r', '\u000B', '\u000C', '\u0085', ' ', ' ', '\t')

/**
 * 제목 입력칸에 담을 값. 제목은 한 줄인데 여러 줄을 붙여 넣으면 줄바꿈이 값에 남았고, 한 줄 칸에서는 보이지 않아서
 * 저장할 때 "줄바꿈을 쓸 수 없어요" 오류만 났음. 줄바꿈과 탭을 공백으로 바꿈.
 * 글자 하나를 공백 하나로 바꿔서 글자 수가 그대로라 커서 위치가 어긋나지 않음 (붙여 넣은 글 뒤에 커서가 있음)
 */
internal fun titleFieldValue(text: String): String =
    if (text.none { it in TITLE_BREAK_CHARS }) text else text.map { if (it in TITLE_BREAK_CHARS) ' ' else it }.joinToString("")

private val CONTROL_ALLOWED_IN_DESCRIPTION = setOf('\n', '\r', '\t')

private fun hasControlChar(text: String, allowed: Set<Char> = emptySet()) = text.any { it.isISOControl() && it !in allowed }

/**
 * 만들기 입력의 사전 검증 (서버 UserQuestPolicy.validateCreate·validateUpdate와 같은 규칙). 제목과 설명은 앞뒤 공백을 자른 길이로 봄.
 *   만들기: 수행일은 오늘 ~ 오늘+14일, 모집 마감일은 오늘 ~ 수행일
 *   수정(editing): 장소와 수행일은 고치지 않으니 보지 않음. 모집 마감일은 원래 값(originalRecruitUntil)에서 바꿨을 때만 봄
 *                 (모집이 끝난 퀘스트는 지난 마감일을 그대로 두고 다른 칸만 고침). 정원은 지금 참여한 memberCount명 이상
 */
internal fun validateForm(
    input: FormInput,
    today: LocalDate,
    editing: Boolean = false,
    memberCount: Int = 0,
    originalRecruitUntil: LocalDate? = null,
): FormErrors {
    val title = input.title.trim()
    val description = input.description.trim()
    val titleError = when {
        title.length < UserQuestRules.TITLE_MIN || title.length > UserQuestRules.TITLE_MAX ->
            "제목은 ${UserQuestRules.TITLE_MIN}~${UserQuestRules.TITLE_MAX}자로 써 주세요."
        hasControlChar(title) -> "제목에는 줄바꿈을 쓸 수 없어요."
        else -> null
    }
    val descriptionError = when {
        description.length > UserQuestRules.DESCRIPTION_MAX -> "설명은 ${UserQuestRules.DESCRIPTION_MAX}자까지 쓸 수 있어요."
        hasControlChar(description, CONTROL_ALLOWED_IN_DESCRIPTION) -> "설명에 쓸 수 없는 문자가 들어 있어요."
        else -> null
    }
    val datesError = when {
        editing -> if (input.recruitUntil == originalRecruitUntil) null else recruitUntilProblem(input.recruitUntil, input.questDate, today)
        input.questDate.isBefore(today) -> "수행일은 오늘 이후여야 해요."
        input.questDate.isAfter(today.plusDays(UserQuestRules.MAX_QUEST_AHEAD_DAYS)) ->
            "수행일은 오늘부터 ${UserQuestRules.MAX_QUEST_AHEAD_DAYS}일 안이어야 해요."
        else -> recruitUntilProblem(input.recruitUntil, input.questDate, today)
    }
    val minCapacity = if (editing) maxOf(UserQuestRules.CAPACITY_MIN, memberCount) else UserQuestRules.CAPACITY_MIN
    val capacityError = when {
        input.capacity < UserQuestRules.CAPACITY_MIN || input.capacity > UserQuestRules.CAPACITY_MAX ->
            "정원은 ${UserQuestRules.CAPACITY_MIN}~${UserQuestRules.CAPACITY_MAX}명이에요(만든 사람 포함)."
        input.capacity < minCapacity -> "정원은 지금 참여한 ${memberCount}명보다 적게 정할 수 없어요."
        else -> null
    }
    return FormErrors(
        place = if (!editing && input.place == null) "장소를 골라 주세요." else null,
        title = titleError,
        description = descriptionError,
        dates = datesError,
        capacity = capacityError,
    )
}

/** 모집 마감일로 쓸 수 없는 이유 (오늘 <= 마감 <= 수행일이 아니면). 쓸 수 있으면 null */
private fun recruitUntilProblem(recruitUntil: LocalDate, questDate: LocalDate, today: LocalDate): String? = when {
    recruitUntil.isBefore(today) -> "모집 마감일은 오늘 이후여야 해요."
    recruitUntil.isAfter(questDate) -> "모집 마감일은 수행일과 같거나 앞이어야 해요."
    else -> null
}

/**
 * 만들기 요청. 뽈뽈에 있는 장소는 placeId만, 카카오 검색 결과는 kakaoPlaceId와 이름(검색 결과의 name 그대로), 좌표를 보냄.
 * 설명이 비어 있으면 보내지 않음. 장소를 고르지 않았으면 부르지 않음 (validateForm이 먼저 막음)
 */
internal fun createRequestOf(input: FormInput, showCreatorProfile: Boolean): UserQuestCreateRequest {
    val place = requireNotNull(input.place) { "장소를 고른 뒤에 부른다" }
    val existing = place.placeId != null
    return UserQuestCreateRequest(
        placeId = place.placeId,
        kakaoPlaceId = place.kakaoPlaceId.takeUnless { existing },
        placeName = place.name.takeUnless { existing },
        lat = place.lat.takeUnless { existing },
        lng = place.lng.takeUnless { existing },
        title = input.title.trim(),
        description = input.description.trim().ifEmpty { null },
        questDate = input.questDate.toString(),
        recruitUntil = input.recruitUntil.toString(),
        capacity = input.capacity,
        showCreatorProfile = showCreatorProfile,
    )
}

/**
 * 수정 요청: 원래 값과 달라진 필드만 담음. 하나도 안 바뀌었으면 null (서버는 빈 수정을 COMMON400으로 거절함).
 * 수행일은 바꿀 수 없어서 보내지 않음
 */
internal fun updateRequestOf(original: UserQuestDetail, input: FormInput, showCreatorProfile: Boolean): UserQuestUpdateRequest? {
    val title = input.title.trim().takeIf { it != original.title }
    val description = input.description.trim().takeIf { it != original.description }
    val recruitUntil = input.recruitUntil.toString().takeIf { parseDate(original.recruitUntil) != input.recruitUntil }
    val capacity = input.capacity.takeIf { it != original.capacity }
    val show = showCreatorProfile.takeIf { it != original.showCreatorProfile }
    if (title == null && description == null && recruitUntil == null && capacity == null && show == null) return null
    return UserQuestUpdateRequest(title, description, recruitUntil, capacity, show)
}

// ---------------- 날짜 표시와 날짜 선택기 ----------------

/** 한국 시간. 오늘과 날짜 선택기는 기기 시간대가 아니라 이 시간대로 셈 */
private val KOREA_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

internal fun todayInKorea(): LocalDate = LocalDate.now(KOREA_ZONE)

/** "2026.12.01 (화)" */
internal fun dateLabel(d: LocalDate): String =
    String.format(Locale.KOREA, "%d.%02d.%02d (%s)", d.year, d.monthValue, d.dayOfMonth, dayName(d.dayOfWeek))

/** "12.01 (화)". 반쪽 폭의 날짜 칸에 연도 없이 보임 (화면 낭독에는 연도까지 있는 dateLabel을 씀) */
internal fun shortDateLabel(d: LocalDate): String =
    String.format(Locale.KOREA, "%02d.%02d (%s)", d.monthValue, d.dayOfMonth, dayName(d.dayOfWeek))

private fun dayName(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.KOREAN)

/** Material 날짜 선택기는 날짜를 UTC 자정의 밀리초로 주고받음 */
internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** 날짜 선택기에서 고를 수 있는 날인지 (range 안) */
internal fun isSelectableDay(millis: Long, range: DateRange): Boolean = pickerMillisToDate(millis) in range
