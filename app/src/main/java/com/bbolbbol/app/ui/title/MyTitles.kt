package com.bbolbbol.app.ui.title

import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.TitleDoneStore
import com.bbolbbol.app.ui.course.CourseProgress
import com.bbolbbol.app.ui.course.PALACE_TOUR
import com.bbolbbol.app.ui.mission.parseServerTime
import com.bbolbbol.app.ui.mission.passedMission
import java.time.LocalDateTime

// =====================================================================================
// 내 칭호 (20단계): 활동 일지와 연작 퀘스트 진행률만으로 앱이 계산하는 칭호. 화면과 서버 요청 없이 단위 테스트로 확인함 (MyTitlesTest)
//
//   카페 탐험가 Lv.1~3  서로 다른 카페(CAFE) 3 · 10 · 30곳 인증 (같은 카페를 여러 번 가도 1곳)
//   궁궐 지킴이         연작 퀘스트 "궁궐 순례" 완주 (ui/course/의 CourseProgress.complete, 이름은 코스의 completionTitle).
//                      궁궐 순례(PALACE_TOUR)만 봄: 관심사 코스("카페 탐방" 등)는 완주해도 칭호를 주지 않음
//   새벽 산책자         오전 7시 전(한국 시간)에 한 인증이 1번 이상
//   임무 해결사         사진 임무 통과 10번 (ui/mission/의 passedMission: 지도 핀의 보라 점, "임무 완료" 도장과 같은 판단)
//
//   MyTitles.kt     칭호 규칙과 문구 (이 파일)
//   TitleLoader.kt  활동 일지 전체를 이어 받음 (GET /users/me/completions)
//   data/TitleDoneStore.kt  다 받은 것으로 아는 칭호 (도착 인증 뒤 일지를 받을지 정할 때 씀. 로그아웃하면 비움)
//
// 서버에는 칭호가 없음 (명세에 없는 앱 화면 기능). 그래서 다른 사람에게 보이는 곳(랭킹 옆)에는 표시하지 않고 내 마이페이지에만 보임.
// 쓰는 곳: 마이페이지의 "내 칭호" 카드(ui/mypage/MyPageTitleCard.kt), 도착 인증 축하 창의 "새 칭호" 한 줄(ui/map/MapScreen.kt)
// =====================================================================================

/** 카페 탐험가가 세는 카테고리 코드 */
const val TITLE_CAFE_CATEGORY = "CAFE"

/** 카페 탐험가 Lv.1 · 2 · 3을 받는 카페 수 (서로 다른 장소) */
val TITLE_CAFE_LEVELS = listOf(3, 10, 30)

/** 새벽 산책자: 이 시(한국 시간)보다 전에 한 인증. 06:59까지 들어가고 07:00부터는 아님 */
const val TITLE_DAWN_HOUR = 7

/** 임무 해결사를 받는 사진 임무 통과 횟수 */
const val TITLE_MISSION_GOAL = 10

/** 궁궐 지킴이: 궁궐 순례를 완주하면 받는 칭호의 이름. 코스 정의(PALACE_TOUR.completionTitle)에서 가져옴 */
private val PALACE_KEEPER_NAME: String = checkNotNull(PALACE_TOUR.completionTitle)

/** 칭호 종류. 적힌 순서가 배지 줄의 순서 */
enum class TitleCode { CAFE_EXPLORER, PALACE_KEEPER, DAWN_WALKER, MISSION_SOLVER }

/**
 * 칭호 하나의 상태.
 *   name  = 칭호 이름. 단계는 붙이지 않음 ("카페 탐험가"). 단계까지 붙인 이름은 label
 *   badge = 배지 원 안의 한 글자 ("카")
 *   what  = 무엇을 세는지 ("카페", "사진 임무"), unit = 세는 말 ("곳", "번"). "카페 7/10", "카페 2곳 더"에 씀
 *   level / maxLevel = 받은 단계 / 마지막 단계. 단계가 없는 칭호는 받으면 1/1, 못 받았으면 0/1
 *   count = 지금까지 한 수 (카페 7곳, 임무 9번). 모르면 null (활동 일지나 코스 진행률을 아직 못 받았거나 요청이 실패함).
 *           모르는 칭호도 목록에서 빼지 않음: 배지는 흐리게 그리고, 다음 칭호를 고를 때만 뺌
 *   goal  = 다음 단계를 받는 수. 마지막 단계까지 받았으면 그 마지막 단계의 수
 *   open  = 지금 더 채울 수 있는지. 궁궐 순례에서 남은 곳이 모두 "준비 중"(서버에 없는 장소)이면 false → 다음 칭호로 권하지 않음
 *   failed = 모르는 까닭(count = null일 때만 뜻이 있음). true = 요청이 실패함("모름"), false = 아직 받는 중("확인 중")
 */
data class TitleState(
    val code: TitleCode,
    val name: String,
    val badge: String,
    val what: String,
    val unit: String,
    val level: Int,
    val maxLevel: Int,
    val count: Int?,
    val goal: Int,
    val open: Boolean = true,
    val failed: Boolean = false,
) {
    /** 받은 칭호인지 (단계가 있으면 Lv.1 이상) */
    val earned: Boolean get() = level > 0

    /** 마지막 단계까지 받았는지 (더 받을 것이 없음) */
    val complete: Boolean get() = level >= maxLevel

    /** 화면에 쓰는 이름. 단계가 있는 칭호를 받았으면 단계를 붙임 ("카페 탐험가 Lv.2"), 그 밖에는 이름 그대로 */
    val label: String get() = if (maxLevel > 1 && earned) "$name Lv.$level" else name

    /** 다음 단계까지 남은 수. 다 받았거나, 모르거나, 지금은 더 채울 수 없으면 null */
    val remaining: Int? get() = if (complete || !open) null else count?.let { goal - it }
}

/** 단계가 있는 칭호: 넘긴 단계 수가 받은 단계 */
private fun leveled(
    code: TitleCode, name: String, badge: String, what: String, unit: String, count: Int?, levels: List<Int>, failed: Boolean,
): TitleState {
    val level = count?.let { c -> levels.count { c >= it } } ?: 0
    return TitleState(code, name, badge, what, unit, level, levels.size, count, goal = levels.getOrElse(level) { levels.last() }, failed = failed)
}

/** 활동 일지 한 줄이 새벽(오전 7시 전)에 한 인증인지. 서버가 한국 시간으로 주는 시각을 그대로 읽음. 시각을 못 읽으면 아님 */
internal fun isDawnVisit(item: CompletionLogItem): Boolean = parseServerTime(item.completedAt)?.let { it.hour < TITLE_DAWN_HOUR } == true

/**
 * 내 칭호 네 개의 상태 (TitleCode 순서).
 *   log            = 활동 일지 전체 (TitleLoader.kt). 아직 못 받았으면 null → 카페·새벽·임무 칭호는 "모름"
 *   courseProgress = 궁궐 순례(PALACE_TOUR)의 진행률. 아직 못 받았으면 null → 완주 칭호는 "모름" (빼지 않고 흐린 배지로 둠).
 *                    관심사 코스의 진행률은 넘기지 않음 (완주 칭호는 궁궐 순례만. 이름과 배지 글자도 궁궐 순례에서 가져옴)
 *   logFailed / courseFailed = 활동 일지 / 코스 진행률 요청이 실패했는지. 모르는 칭호를 "확인 중"(받는 중)과 "모름"(실패)으로 가름
 */
fun earnedTitles(
    log: List<CompletionLogItem>?,
    courseProgress: CourseProgress?,
    logFailed: Boolean = false,
    courseFailed: Boolean = false,
): List<TitleState> {
    // 카페: 서로 다른 장소 수. 같은 카페를 여러 번 인증해도 1곳
    val cafes = log?.filter { it.category == TITLE_CAFE_CATEGORY }?.map { it.placeId }?.distinct()?.size
    val dawns = log?.count(::isDawnVisit)
    val missions = log?.count(::passedMission)
    val noLog = log == null && logFailed
    return listOf(
        leveled(TitleCode.CAFE_EXPLORER, "카페 탐험가", "카", "카페", "곳", cafes, TITLE_CAFE_LEVELS, noLog),
        TitleState(
            TitleCode.PALACE_KEEPER, PALACE_KEEPER_NAME, PALACE_TOUR.badge, "궁궐", "곳",
            level = if (courseProgress?.complete == true) 1 else 0,
            maxLevel = 1,
            count = courseProgress?.done,
            goal = courseProgress?.total ?: PALACE_TOUR.stops.size,
            // 다음 목적지가 없는데 완주도 아니면 남은 곳이 모두 "준비 중"
            open = courseProgress == null || courseProgress.complete || courseProgress.next != null,
            failed = courseProgress == null && courseFailed,
        ),
        leveled(TitleCode.DAWN_WALKER, "새벽 산책자", "새", "오전 ${TITLE_DAWN_HOUR}시 전 인증", "번", dawns, listOf(1), noLog),
        leveled(TitleCode.MISSION_SOLVER, "임무 해결사", "임", "사진 임무", "번", missions, listOf(TITLE_MISSION_GOAL), noLog),
    )
}

/**
 * 다음에 받을 칭호 하나: 하나라도 해 둔 것(count 1 이상) 중에서 남은 수가 가장 적은 것. 해 둔 것이 없으면 남은 수가 가장 적은 것.
 * 남은 수가 같으면 배지 줄의 앞쪽. 해 둔 것을 먼저 보는 까닭: 한 번이면 받는 새벽 산책자가 "카페 2곳 더"를 늘 가리지 않게.
 * 다 받았거나 모르는 칭호, 지금 더 채울 수 없는 칭호는 고르지 않음. 고를 것이 없으면 null
 */
fun nextTitle(titles: List<TitleState>): TitleState? = titles
    .filter { it.remaining != null }
    .minWithOrNull(compareBy<TitleState> { it.count == 0 }.thenBy { it.remaining })

/**
 * 배지 줄 아래 한 줄.
 *   "다음 칭호까지: 카페 2곳 더"     다음에 받을 칭호가 있음 (nextTitle)
 *   "칭호를 모두 받았어요!"          마지막 단계까지 다 받음
 *   "다음 칭호를 확인하는 중…"       남은 칭호를 아직 모름 (받는 중)
 *   "다음 칭호를 확인하지 못했어요"   남은 칭호를 모름 (요청이 실패함)
 *   "남은 칭호는 준비 중이에요"      남은 칭호를 지금은 더 채울 수 없음
 */
fun nextTitleText(titles: List<TitleState>): String {
    val next = nextTitle(titles)
    val unknown = titles.filter { !it.complete && it.count == null }
    return when {
        next != null -> "다음 칭호까지: ${next.what} ${next.remaining}${next.unit} 더"
        titles.all { it.complete } -> "칭호를 모두 받았어요!"
        unknown.any { !it.failed } -> "다음 칭호를 확인하는 중…"
        unknown.isNotEmpty() -> "다음 칭호를 확인하지 못했어요"
        else -> "남은 칭호는 준비 중이에요"
    }
}

/**
 * 배지 아래 둘째 줄의 짧은 글.
 *   "확인 중"  아직 모름 (받는 중)
 *   "모름"    요청이 실패해서 모름 (카드 아래의 "불러오지 못했어요"와 같은 때)
 *   "Lv.2"    단계가 있는 칭호를 받음
 *   "획득"    단계가 없는 칭호를 받음
 *   "7/10"    아직 못 받음 (지금 / 받는 수)
 */
fun titleCaption(title: TitleState): String = when {
    title.count == null -> if (title.failed) "모름" else "확인 중"
    title.earned && title.maxLevel > 1 -> "Lv.${title.level}"
    title.earned -> "획득"
    else -> "${title.count}/${title.goal}"
}

/** 배지를 누르면 뜨는 설명 창의 글. title = 칭호 이름(받은 단계 포함), condition = 받는 조건, status = 지금 내 진행 */
data class TitleInfo(val title: String, val condition: String, val status: String)

/**
 * 배지를 누르면 뜨는 설명: 받는 조건과 지금 진행.
 *   "카페 7/10 · Lv.2까지 3곳 남았어요"   단계가 있는 칭호 (다음 단계까지)
 *   "사진 임무 9/10 · 1번 남았어요"       단계가 없는 칭호
 *   "받았어요! 지금까지 카페 32곳"        마지막 단계까지 받음
 *   "진행 상황을 확인하는 중이에요."       아직 모름 (받는 중). 요청이 실패했으면 "확인하지 못했어요. 마이 탭에 다시 들어와 주세요."
 * 완주 칭호의 조건에는 궁궐 순례의 이름을 적음
 */
fun titleInfo(title: TitleState): TitleInfo {
    val condition = when (title.code) {
        TitleCode.CAFE_EXPLORER ->
            "서로 다른 카페를 ${TITLE_CAFE_LEVELS.joinToString(" · ") { "${it}곳" }} 인증하면 " +
                "${TITLE_CAFE_LEVELS.indices.joinToString(" · ") { "Lv.${it + 1}" }}을 받아요. 같은 카페는 여러 번 가도 한 곳으로 세요."
        TitleCode.PALACE_KEEPER -> "연작 퀘스트 \"${PALACE_TOUR.title}\"의 ${title.goal}곳을 모두 인증해 완주하면 받아요."
        TitleCode.DAWN_WALKER -> "오전 ${TITLE_DAWN_HOUR}시 전에 도착 인증을 한 번 하면 받아요."
        TitleCode.MISSION_SOLVER -> "사진 임무를 ${TITLE_MISSION_GOAL}번 통과하면 받아요."
    }
    val count = title.count
    val remaining = title.remaining
    val progress = "${title.what} ${count}/${title.goal}"
    val status = when {
        count == null && title.failed -> "진행 상황을 확인하지 못했어요. 마이 탭에 다시 들어와 주세요."
        count == null -> "진행 상황을 확인하는 중이에요."
        // 마지막 단계까지 받음: 지금까지 한 수만 알려 줌
        title.complete -> "받았어요! 지금까지 ${title.what} ${count}${title.unit}"
        // 지금은 더 채울 수 없음 (궁궐 순례의 남은 곳이 모두 "준비 중")
        remaining == null -> "$progress · 남은 곳은 준비 중이에요"
        // 단계가 있으면 다음 단계 이름을 같이
        title.maxLevel > 1 -> "$progress · Lv.${title.level + 1}까지 ${remaining}${title.unit} 남았어요"
        else -> "$progress · ${remaining}${title.unit} 남았어요"
    }
    return TitleInfo(title.label, condition, status)
}

/**
 * before에서 after로 넘어가며 새로 받은 칭호의 이름 ("카페 탐험가 Lv.1"). 단계가 오른 것도 새 칭호로 봄.
 * 앞 상태를 모르던 칭호(count = null)는 넣지 않음: "모름 → 받음"은 이번에 받은 것인지 알 수 없음
 */
fun newTitles(before: List<TitleState>, after: List<TitleState>): List<String> = after.filter { now ->
    val was = before.firstOrNull { it.code == now.code }
    was?.count != null && now.level > was.level
}.map { it.label }

/**
 * 방금 한 도착 인증(completionId)으로 새로 받은 칭호의 이름. 인증한 뒤에 받은 활동 일지에서 그 인증을 뺀 것과 넣은 것을 견줌.
 *   log          = 인증한 뒤에 받은 활동 일지 전체. 그 인증이 안 들어 있으면(받는 사이 어긋남) 알 수 없어서 빈 목록
 *   courseBefore / courseAfter = 인증 전과 후의 궁궐 순례 진행률. 궁궐 순례의 장소가 아니거나(관심사 코스의 장소 포함) 모르면 둘 다 null
 * 사진 임무는 사진을 올릴 때 통과하므로 여기서는 나오지 않음 (방금 한 인증에는 아직 사진이 없음)
 */
fun titlesGainedBy(
    log: List<CompletionLogItem>,
    completionId: Long,
    courseBefore: CourseProgress?,
    courseAfter: CourseProgress?,
): List<String> {
    if (log.none { it.completionId == completionId }) return emptyList()
    val before = earnedTitles(log.filter { it.completionId != completionId }, courseBefore)
    return newTitles(before, earnedTitles(log, courseAfter))
}

/**
 * 방금 한 도착 인증으로 칭호를 새로 받을 수도 있는 경우인지. 아니면 활동 일지를 받지 않고, 축하 창에 새 칭호 줄의 자리도 잡지 않음
 * (인증할 때마다 일지 전체를 받지 않으려는 것).
 *   category    = 인증한 장소의 카테고리. 카페면 카페 탐험가의 단계가 오를 수 있음
 *   completedAt = 서버가 적은 인증 시각 (도착 인증 응답의 completedAt, 한국 시간). 활동 일지에 적히는 시각과 같아서 새벽인지 정확히 앎.
 *                 이 칸을 안 주는 서버거나 못 읽었으면 null
 *   now         = 지금 시각 (한국 시간). completedAt을 모를 때만 씀: 휴대폰 시계와 서버 시각이 7시 앞뒤로 어긋날 수 있어서
 *                 오전 7시대까지 넉넉히 받아 봄 (실제 판단은 받은 일지의 인증 시각으로 함: titlesGainedBy)
 *   courseBefore / courseAfter = 인증 전과 후의 궁궐 순례 진행률. 이번에 완주했으면 완주 칭호. 관심사 코스의 진행률은 넘기지 않음 (칭호 없음)
 *   done        = 더 받을 것이 없다고 이미 아는 칭호 (doneTitles). 카페 탐험가 Lv.3을 받았으면 카페 인증으로, 새벽 산책자를 받았으면
 *                 새벽 인증으로 일지를 받지 않음. 모르면 비어 있고 그때는 받아 봄
 */
fun mayGainTitle(
    category: String?,
    completedAt: LocalDateTime?,
    now: LocalDateTime,
    courseBefore: CourseProgress?,
    courseAfter: CourseProgress?,
    done: Set<TitleCode> = emptySet(),
): Boolean {
    val cafe = category == TITLE_CAFE_CATEGORY && TitleCode.CAFE_EXPLORER !in done
    val atDawn = completedAt?.let { it.hour < TITLE_DAWN_HOUR } ?: (now.hour <= TITLE_DAWN_HOUR)
    val dawn = atDawn && TitleCode.DAWN_WALKER !in done
    val finished = courseBefore?.complete == false && courseAfter?.complete == true
    return cafe || dawn || finished
}

/**
 * 받은 활동 일지에서 더 받을 것이 없는 칭호(마지막 단계까지 받음)를 기억해 둠 (data/TitleDoneStore.kt). 활동 일지 전체를 받을 때마다 부름 (마이페이지, 지도).
 * 일지로 세는 칭호만 봄: 완주 칭호는 코스 진행률로 따로 앎 (mayGainTitle의 courseBefore)
 */
fun rememberDoneTitles(log: List<CompletionLogItem>) =
    TitleDoneStore.replace(earnedTitles(log, courseProgress = null).filter { it.complete }.map { it.code.name }.toSet())

/** 더 받을 것이 없다고 이미 아는 칭호. 활동 일지를 받은 적이 없으면(앱을 막 켰거나 로그아웃함) 비어 있음 */
fun doneTitles(): Set<TitleCode> = TitleCode.entries.filter { TitleDoneStore.has(it.name) }.toSet()

/** 축하 창에서 새 칭호 줄의 자리만 잡아 두는 빈 줄: 줄 바꿈 없는 빈칸 한 글자 (보이지 않지만 한 줄 높이를 차지함) */
const val TITLE_LINE_PLACEHOLDER = "\u00A0"

/**
 * 축하 창에 더할 새 칭호 줄. 늘 0줄이거나 1줄.
 *   names = null     칭호를 받을 수 없는 인증 → 줄 없음 (축하 창이 전과 같음)
 *   names = 빈 목록   받을 수도 있는 인증인데 아직 확인하는 중이거나, 확인했더니 새 칭호가 없음 → 자리만 잡는 빈 줄.
 *                   창이 뜰 때부터 자리를 잡아 둬서, 조금 뒤에 온 새 칭호가 아래의 키워드 칩과 버튼을 밀어 내지 않음
 *   names = 이름들    "새 칭호: 카페 탐험가 Lv.1" (둘을 같이 받았으면 " · "로 이어 한 줄)
 */
fun newTitleLines(names: List<String>?): List<String> = when {
    names == null -> emptyList()
    names.isEmpty() -> listOf(TITLE_LINE_PLACEHOLDER)
    else -> listOf("새 칭호: ${names.joinToString(" · ")}")
}
