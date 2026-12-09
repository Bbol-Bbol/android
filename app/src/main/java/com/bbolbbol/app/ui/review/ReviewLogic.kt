package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.OnboardingInfo
import com.bbolbbol.app.data.PlaceReviewItem
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewCodes
import com.bbolbbol.app.data.ReviewReportReason
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.ReviewTagListResponse
import com.bbolbbol.app.data.ReviewWriter
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.data.fieldErrorsOf
import com.bbolbbol.app.data.parseReviewTime
import com.bbolbbol.app.ui.mypage.PickedPhoto
import com.bbolbbol.app.ui.userquest.publicAgeText
import com.bbolbbol.app.ui.userquest.publicGenderText
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

// =====================================================================================
// 장소 한줄평 화면의 문구와 규칙 (화면 없이 테스트함: ReviewLogicTest).
//
//   날짜 문구      "12월 6일 방문", "12월 7일 (월) 오후 2:10", "오늘 · 가장 최근 방문", "1주 전"
//                 오늘 날짜는 기기 시각을 직접 읽지 않고 인자(today)로 받음 → 테스트가 고정 날짜를 넣음. 화면은 reviewToday()를 넘김
//   키워드 막대    집계 카드의 상위 3개와 막대 길이
//   쓴 사람 정보   목록 한 줄의 "20대 · 남성 · 카페" (정보를 공개한 한줄평에만)
//   쓰기 시트      초안(ReviewDraft), 키워드 고르기, 보내기 전 검사, 요청 만들기, 닫을 때 적던 것을 버릴지 물을지
//   내 정보 공개   쓰기 시트의 "내 정보도 함께 보이기" 줄을 보일지와, 체크하면 남에게 보일 글("20대 · 남성 · 카페·유적지")
//   방문 고르기    쓸 수 있는 방문이 1개면 바로 쓰기, 2개 이상이면 고르기 시트
//   에러 문구      서버 에러 코드 → 화면 문구
// =====================================================================================

// ---------------- 날짜 문구 ----------------

private val KOREA_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

/** 한국 시간의 오늘. 서버 시각이 한국 시간이라 "오늘", "1주 전"도 한국 날짜로 셈 */
internal fun reviewToday(): LocalDate = LocalDate.now(KOREA_ZONE)

/** 화면 제목: "경복궁 한줄평". 장소 이름을 모르면 "한줄평" */
internal fun reviewScreenTitle(placeName: String): String =
    if (placeName.isBlank()) "한줄평" else "${placeName.trim()} 한줄평"

/** 방문 날짜: "12월 6일". 올해가 아니면 "2025년 12월 6일". 읽을 수 없는 값이면 null */
internal fun visitDay(visitedAt: String, today: LocalDate): String? {
    val d = parseReviewTime(visitedAt)?.toLocalDate() ?: return null
    val md = "${d.monthValue}월 ${d.dayOfMonth}일"
    return if (d.year == today.year) md else "${d.year}년 $md"
}

/** 목록 한 줄의 방문 날짜: "12월 6일 방문". 읽을 수 없는 값이면 빈 글자 */
internal fun visitDayLine(visitedAt: String, today: LocalDate): String =
    visitDay(visitedAt, today)?.let { "$it 방문" }.orEmpty()

/** 방문 고르기·쓰기 시트의 방문 시각: "12월 7일 (월) 오후 2:10". 읽을 수 없는 값이면 빈 글자 */
internal fun visitDateTimeLine(visitedAt: String, today: LocalDate): String {
    val t = parseReviewTime(visitedAt) ?: return ""
    val week = t.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN) // "월"
    val half = if (t.hour < 12) "오전" else "오후"
    val hour = (t.hour % 12).let { if (it == 0) 12 else it } // 0시 → 오전 12시, 12시 → 오후 12시
    return "${visitDay(visitedAt, today)} ($week) $half $hour:${"%02d".format(t.minute)}"
}

/**
 * 방문이 며칠 전인지: "오늘", "어제", "3일 전", "1주 전", "2달 전", "1년 전". 날짜만 보고 셈 (어젯밤 11시 방문도 "어제").
 * latest(가장 최근 방문)면 뒤에 " · 가장 최근 방문"을 붙임. 기기 날짜가 방문보다 앞이면 "오늘"로 봄. 읽을 수 없는 값이면 빈 글자
 */
internal fun visitAgoLine(visitedAt: String, today: LocalDate, latest: Boolean): String {
    val d = parseReviewTime(visitedAt)?.toLocalDate() ?: return ""
    val days = ChronoUnit.DAYS.between(d, today).coerceAtLeast(0)
    val months = ChronoUnit.MONTHS.between(d, today).coerceAtLeast(0)
    val ago = when {
        days == 0L -> "오늘"
        days == 1L -> "어제"
        days < 7 -> "${days}일 전"
        months < 1 -> "${days / 7}주 전"
        months < 12 -> "${months}달 전"
        else -> "${months / 12}년 전"
    }
    return if (latest) "$ago · 가장 최근 방문" else ago
}

// ---------------- 안 쓴 방문 배너, 이미 쓴 방문 안내 ----------------

/** 배너에 날짜를 보여 줄 방문 수 (최신순 앞에서부터) */
private const val BANNER_VISIT_DATES = 2

/** 방문 고르기의 "이미 쓴 방문" 안내에 적을 날짜 수. 넘으면 "등"으로 줄임 */
private const val WRITTEN_VISIT_DATES = 3

/** 배너 제목: "한줄평을 안 쓴 방문이 2번 있어요" */
internal fun writableBannerTitle(count: Int): String = "한줄평을 안 쓴 방문이 ${count}번 있어요"

/** 배너 둘째 줄: 최신 방문 2개의 날짜 "12월 7일 · 11월 30일 방문". 읽을 수 있는 날짜가 없으면 빈 글자 */
internal fun writableBannerDates(visits: List<WritableVisit>, today: LocalDate): String {
    val days = visits.take(BANNER_VISIT_DATES).mapNotNull { visitDay(it.visitedAt, today) }
    return if (days.isEmpty()) "" else days.joinToString(" · ") + " 방문"
}

/**
 * 방문 고르기 시트의 안내: "12월 1일, 11월 2일 방문에는 이미 한줄평을 남겼어요. 고치려면 목록에서 내 한줄평의 수정을 눌러 주세요."
 * writtenVisits = 목록 첫 쪽 안에 있는 내 한줄평들의 방문 시각 (그 밖의 쪽에 있는 것은 생략). 없으면 null
 */
internal fun writtenVisitsNotice(writtenVisits: List<String>, today: LocalDate): String? {
    val days = writtenVisits.mapNotNull { visitDay(it, today) }
    if (days.isEmpty()) return null
    val shown = days.take(WRITTEN_VISIT_DATES).joinToString(", ")
    val subject = if (days.size > WRITTEN_VISIT_DATES) "$shown 등의 방문" else "$shown 방문"
    return "${subject}에는 이미 한줄평을 남겼어요. 고치려면 목록에서 내 한줄평의 수정을 눌러 주세요."
}

// ---------------- 키워드 집계 카드 ----------------

/** 집계 카드에 보일 키워드 수 */
private const val TAG_BAR_COUNT = 3

/** 집계 카드의 막대 하나. fraction = 1위 대비 길이(0~1), top = 1위(진한 색 막대) */
internal data class TagBar(val name: String, val count: Long, val fraction: Float, val top: Boolean)

/** 서버가 준 순서(많은 순) 그대로 앞에서 3개. 막대 길이는 1위를 꽉 채운 것에 견준 비율 */
internal fun tagBars(tagCounts: List<ReviewTagCount>): List<TagBar> {
    val shown = tagCounts.take(TAG_BAR_COUNT)
    val max = shown.firstOrNull()?.count?.takeIf { it > 0 } ?: return emptyList()
    return shown.mapIndexed { i, t ->
        TagBar(t.name, t.count, (t.count.toFloat() / max).coerceIn(0f, 1f), top = i == 0)
    }
}

// ---------------- 쓴 사람 정보 ("20대 · 남성 · 카페") ----------------

/** 연령대, 성별, 관심사, 방문 날짜 사이에 넣는 가운뎃점 */
internal const val REVIEW_INFO_SEPARATOR = " · "

/** 가운뎃점으로 이어 그리는 글 조각 하나. accent = 화면이 그 글자만 보라색으로 그림 (나와 겹치는 관심사) */
internal data class InfoPiece(val text: String, val accent: Boolean = false)

/**
 * 쓴 사람이 공개한 정보 → 목록 한 줄의 글 조각: "20대", "남성", "카페". 쓴 사람이 정보를 공개한 한줄평에만 있음.
 * 연령대·성별 문구는 파티 퀘스트의 만든 사람 카드와 같고(UserQuestLogic.kt), 비공개·미입력인 것은 빠짐.
 * 관심사는 하나만 보임: 나와 겹치는 것(matched, 쓴 사람이 고른 순서)이 있으면 그중 첫째를 보라색으로, 없으면 쓴 사람의 첫 관심사.
 * 이름을 모르는 관심사(카테고리 이름을 못 받았거나 목록에 없는 코드)는 건너뜀: 코드("CAFE")를 그대로 보이지 않음.
 * writer가 없거나(공개 안 함) 보여 줄 것이 하나도 없으면 빈 목록
 *   matched       = PlaceReviewItem.matchedInterests (나와 겹치는 카테고리 코드)
 *   categoryNames = 카테고리 코드 → 이름 (MyPageCommon.kt의 fetchCategoryNames)
 */
internal fun writerLine(writer: ReviewWriter?, matched: List<String>, categoryNames: Map<String, String>): List<InfoPiece> {
    if (writer == null) return emptyList()
    val matchedName = matched.firstNotNullOfOrNull { categoryNames[it] }
    val interest = matchedName ?: writer.interests.firstNotNullOfOrNull { categoryNames[it] }
    return listOfNotNull(
        publicAgeText(writer.ageGroup)?.let { InfoPiece(it) },
        publicGenderText(writer.gender)?.let { InfoPiece(it) },
        interest?.let { InfoPiece(it, accent = matchedName != null) },
    )
}

/**
 * 목록 한 줄에서 닉네임 아래에 적는 작은 글의 조각들: "20대 · 남성 · 카페 · 12월 9일 방문".
 * 쓴 사람 정보(writerLine)가 있으면 그 뒤에 방문 날짜, 없으면 지금처럼 방문 날짜만. 방문 시각을 읽을 수 없으면 날짜 조각이 빠짐
 */
internal fun reviewInfoLine(item: PlaceReviewItem, categoryNames: Map<String, String>, today: LocalDate): List<InfoPiece> =
    writerLine(item.writer, item.matchedInterests, categoryNames) +
        listOfNotNull(visitDayLine(item.visitedAt, today).takeIf { it.isNotEmpty() }?.let { InfoPiece(it) })

// ---------------- 쓰기·고치기 시트 ----------------

// 아래 세 타입은 지도 화면 상태(MapUiState.review, ui/map/QuestReview.kt)에도 들어가서 internal이 아님 (그 상태가 공개 클래스)

/**
 * 쓰기 시트에 적는 중인 값. tags는 고른 키워드 코드 (고른 순서).
 * shareProfile = "내 정보도 함께 보이기"에 체크함. 새로 쓸 때는 늘 꺼진 채로 시작함 (마지막 선택을 기억하지 않음)
 * photo        = 앨범에서 새로 고른 사진 (아직 안 올림. [남기기]를 누르면 한줄평을 보낸 다음에 올림: ReviewEditorSheet.kt의 sendReview)
 * removePhoto  = 고칠 때 붙어 있던 사진(ReviewEditorState.savedPhotoUrl)을 떼기로 함
 */
data class ReviewDraft(
    val content: String = "",
    val tags: List<String> = emptyList(),
    val shareProfile: Boolean = false,
    val photo: PickedPhoto? = null,
    val removePhoto: Boolean = false,
)

/** 쓰기 시트가 어디로 보낼지: 새로 쓰기(방문 id)나 고치기(한줄평 id). visitedAt은 시트 위쪽에 보일 방문 시각 */
sealed interface EditorTarget {
    val visitedAt: String

    data class Write(val completionId: Long, override val visitedAt: String) : EditorTarget
    data class Edit(val reviewId: Long, override val visitedAt: String) : EditorTarget
}

/**
 * 쓰기·고치기 시트의 상태.
 *   initial   = 시트를 열었을 때의 값 (새로 쓰기는 빈 값, 고치기는 고치기 전 한줄평). 닫을 때 적던 것이 있는지 견주는 기준
 *   sending   = 서버로 나가 있음 ([남기기]를 끄고 시트가 닫히지 않게 함)
 *   error     = 보내기 전 검사에 걸렸거나 서버가 거절한 이유. 값을 고치면 지움
 *   tagNotice = 키워드를 한도보다 더 고르려 할 때의 안내. 키워드를 다시 누르면 지움
 *   savedPhotoUrl = 고칠 때 이미 붙어 있는 사진 ("/files/reviews/..."). 새로 쓰기이거나 사진이 없으면 null
 */
data class ReviewEditorState(
    val target: EditorTarget,
    val draft: ReviewDraft = ReviewDraft(),
    val initial: ReviewDraft = draft,
    val sending: Boolean = false,
    val error: String? = null,
    val tagNotice: String? = null,
    val savedPhotoUrl: String? = null,
)

/** 방문 하나에 새로 쓰는 시트 (빈 초안) */
internal fun editorForWrite(visit: WritableVisit): ReviewEditorState =
    ReviewEditorState(EditorTarget.Write(visit.completionId, visit.visitedAt))

/**
 * 내 한줄평을 고치는 시트: 지금 값(내용, 키워드, 내 정보 공개 여부)을 채워서 엶.
 * 고치기는 통째로 바꾸는 API라서 공개 여부도 지금 값을 채워 둬야 손대지 않고 보냈을 때 그대로 남음 (빼고 보내면 서버가 공개를 끔)
 */
internal fun editorForEdit(item: PlaceReviewItem): ReviewEditorState =
    ReviewEditorState(
        target = EditorTarget.Edit(item.reviewId, item.visitedAt),
        draft = ReviewDraft(content = item.content.orEmpty(), tags = item.tags.map { it.code }, shareProfile = item.shareProfile),
        savedPhotoUrl = item.photoUrl,
    )

/**
 * 초안이 시트를 열었을 때의 값에서 달라졌는지. 서버가 보는 값으로 견줌:
 * 한 줄은 앞뒤 공백을 지운 글, 키워드는 고른 순서와 상관없이 같은 묶음인지 (뺐다가 다시 고른 것은 안 달라진 것),
 * 내 정보 공개는 체크가 처음과 다른지 (켰다가 도로 끈 것은 안 달라진 것),
 * 사진은 새로 골랐거나 붙어 있던 것을 떼기로 했는지 (골랐다가 도로 뺀 것은 안 달라진 것)
 */
internal fun draftChanged(initial: ReviewDraft, now: ReviewDraft): Boolean =
    initial.content.trim() != now.content.trim() || initial.tags.toSet() != now.tags.toSet() || initial.shareProfile != now.shareProfile ||
        initial.photo != now.photo || initial.removePhoto != now.removePhoto

/**
 * 시트를 닫으려 할 때(끌어내림, 바깥 누름, 뒤로 가기) "작성 중인 한줄평을 버릴까요?"를 물어야 하는지.
 *   새로 쓰기: 한 줄이나 키워드를 하나라도 적었거나 "내 정보도 함께 보이기"만 켰어도 물음. 비어 있으면(빈칸만 친 것 포함) 그냥 닫음
 *   고치기  : 고치기 전 값에서 달라졌을 때만 물음 (공개 체크를 끄거나 켠 것 포함). 열어만 보고 닫으면 그냥 닫음
 * 보내는 중에는 시트가 아예 닫히지 않으므로 묻지 않음
 */
internal val ReviewEditorState.needsDiscardConfirm: Boolean
    get() = !sending && draftChanged(initial, draft)

/** 닫기 확인 창의 제목 */
internal const val DISCARD_DRAFT_TITLE = "작성 중인 한줄평을 버릴까요?"

/** 한 줄 입력이 바뀜. 한 줄 후기라서 줄바꿈은 빈칸으로 바꿈. 고쳤으니 지난 오류는 지움 */
internal fun ReviewEditorState.withContent(text: String): ReviewEditorState =
    if (sending) this else copy(draft = draft.copy(content = text.replace('\n', ' ').replace('\r', ' ')), error = null)

/**
 * 키워드 칩을 누름. 고른 칩이면 빼고, 아니면 더함. 이미 maxTags개를 골랐으면 더하지 않고 안내(tagNotice)만 띄움.
 * 고쳤으니 지난 오류는 지움
 */
internal fun ReviewEditorState.toggledTag(code: String, maxTags: Int): ReviewEditorState = when {
    sending -> this
    code in draft.tags -> copy(draft = draft.copy(tags = draft.tags - code), tagNotice = null, error = null)
    draft.tags.size >= maxTags -> copy(tagNotice = tagLimitMessage(maxTags))
    else -> copy(draft = draft.copy(tags = draft.tags + code), tagNotice = null, error = null)
}

/**
 * "내 정보도 함께 보이기" 체크를 켜거나 끔. 보내는 중에는 바꾸지 않음.
 * 지난 오류는 그대로 둠: 금칙어나 빈 한줄평 같은 오류는 체크를 바꾼다고 풀리지 않음
 */
internal fun ReviewEditorState.withShareProfile(checked: Boolean): ReviewEditorState =
    if (sending) this else copy(draft = draft.copy(shareProfile = checked))

/**
 * 사진을 고르거나(photo) 뺌(null). 보내는 중에는 바꾸지 않음.
 * 고칠 때 붙어 있던 사진을 빼면 [고치기]를 누를 때 서버에서도 뗌 (removePhoto). 새 사진을 고르면 붙어 있던 사진은 그 사진으로 바뀜
 */
internal fun ReviewEditorState.withPhoto(photo: PickedPhoto?): ReviewEditorState =
    if (sending) this else copy(draft = draft.copy(photo = photo, removePhoto = photo == null && savedPhotoUrl != null))

/** 시트에 보여 줄 "붙어 있던 사진". 새 사진을 골랐거나 떼기로 했으면 null */
internal val ReviewEditorState.shownSavedPhotoUrl: String?
    get() = savedPhotoUrl.takeIf { draft.photo == null && !draft.removePhoto }

internal fun tagLimitMessage(maxTags: Int): String = "키워드는 ${maxTags}개까지 고를 수 있어요"

internal const val EMPTY_REVIEW_MESSAGE = "키워드나 한 줄 중 하나는 남겨 주세요"

/** 서버가 세는 글자 수: 앞뒤 공백을 지운 길이 (String.length, 이모지는 2칸) */
internal fun reviewContentLength(content: String): Int = content.trim().length

/** 입력 칸 아래 글자 수: "12/100" */
internal fun contentCounter(content: String, maxContentLength: Int): String = "${reviewContentLength(content)}/$maxContentLength"

/**
 * [남기기]를 눌렀을 때 보내기 전 검사 (서버 validate와 같은 규칙, 한도는 GET review-tags가 준 값).
 * 걸리면 그 이유, 보내도 되면 null
 */
internal fun reviewDraftProblem(draft: ReviewDraft, limits: ReviewTagListResponse): String? {
    val length = reviewContentLength(draft.content)
    return when {
        length == 0 && draft.tags.isEmpty() -> EMPTY_REVIEW_MESSAGE
        length > limits.maxContentLength -> "한 줄은 ${limits.maxContentLength}자까지 쓸 수 있어요"
        draft.tags.size > limits.maxTags -> tagLimitMessage(limits.maxTags)
        else -> null
    }
}

/**
 * 초안 → 서버 요청. 쓰기와 고치기가 같이 씀.
 * 고치기는 보낸 값으로 통째로 바꾸는 API라서 바꾸지 않은 칸도 지금 값 그대로 담음: tags는 늘 보내고(다 뺐으면 빈 배열),
 * content는 앞뒤 공백을 지워 보내되 비었으면 뺌 (서버가 "내용 없음"으로 비움).
 * shareProfile(내 정보 공개)도 지금 체크 그대로 담음: 꺼져 있으면 JSON에서 빠지고 서버는 빠진 칸을 "공개 안 함"으로 봄
 */
internal fun reviewRequestOf(draft: ReviewDraft): PlaceReviewRequest =
    PlaceReviewRequest(content = draft.content.trim().ifEmpty { null }, tags = draft.tags, shareProfile = draft.shareProfile)

/**
 * 서버로 보낼 쓰기·고치기 하나 (보내는 것은 ReviewEditorSheet.kt의 sendReview).
 * photo = 한줄평을 보낸 다음 올릴 사진, removePhoto = 붙어 있던 사진을 뗌. 둘 다 아니면 사진은 건드리지 않음
 */
internal data class ReviewSubmission(
    val target: EditorTarget,
    val request: PlaceReviewRequest,
    val photo: PickedPhoto? = null,
    val removePhoto: Boolean = false,
)

/** [남기기]를 누른 결과: 새 시트 상태와, 서버로 보낼 것(send). send가 null이면 보내지 않음 */
internal data class EditorSubmit(val editor: ReviewEditorState, val send: ReviewSubmission?)

/**
 * [남기기]를 누름. 이미 보내는 중이거나(연타) 키워드 목록(한도)을 못 받았으면 아무것도 안 함.
 * 보내기 전 검사(reviewDraftProblem)에 걸리면 시트에 이유를 적고 보내지 않음. 통과하면 보내는 중으로 바꾸고 초안 전체를 담은 요청을 돌려줌
 */
internal fun ReviewEditorState.beginSubmit(limits: ReviewTagListResponse?): EditorSubmit {
    if (sending || limits == null) return EditorSubmit(this, null)
    val problem = reviewDraftProblem(draft, limits)
    if (problem != null) return EditorSubmit(copy(error = problem), null)
    return EditorSubmit(copy(sending = true, error = null, tagNotice = null), ReviewSubmission(target, reviewRequestOf(draft), draft.photo, draft.removePhoto))
}

// ---------------- 쓰기 시트의 "내 정보도 함께 보이기" ----------------

/** 쓰기 시트의 체크 줄에 적는 글 */
internal const val SHARE_PROFILE_LABEL = "내 정보도 함께 보이기"

/** 미리보기에서 관심사 이름 사이에 넣는 점: "카페·유적지" (연령대·성별과의 사이는 REVIEW_INFO_SEPARATOR) */
private const val INTEREST_SEPARATOR = "·"

/**
 * 체크하면 남에게 보일 내 정보: "20대 · 남성 · 카페·유적지". 내 온보딩 값(mine)으로 만듦.
 * 남의 화면에는 관심사가 하나만 보이지만(writerLine) 서버 응답에는 전부 실려 나가므로, 동의를 받는 이 글에는 공개될 관심사를 모두 적음.
 * 온보딩에서 비공개로 고른 연령대·성별은 체크해도 공개되지 않아서 뺌.
 * 이름을 모르는 관심사(카테고리 이름을 못 받음)는 빼지 않고 개수로 적음: "카페 외 1개", 하나도 모르면 "관심사 2개"
 * (빼 버리면 실제로 공개되는 것보다 적게 적힌 글에 동의하게 됨).
 * 공개될 것이 하나도 없으면(온보딩 전이거나 모두 비공개) null → 체크 줄을 숨김 (shareProfileRow)
 *   categoryNames = 카테고리 코드 → 이름 (MyPageCommon.kt의 fetchCategoryNames)
 */
internal fun sharePreviewText(mine: OnboardingInfo, categoryNames: Map<String, String>): String? {
    val names = mine.interests.mapNotNull { categoryNames[it] }
    val unnamed = mine.interests.size - names.size
    val interests = when {
        mine.interests.isEmpty() -> null
        unnamed == 0 -> names.joinToString(INTEREST_SEPARATOR)
        names.isEmpty() -> "관심사 ${unnamed}개"
        else -> "${names.joinToString(INTEREST_SEPARATOR)} 외 ${unnamed}개"
    }
    return listOfNotNull(publicAgeText(mine.ageGroup), publicGenderText(mine.gender), interests)
        .joinToString(REVIEW_INFO_SEPARATOR)
        .ifEmpty { null }
}

/** 쓰기 시트의 "내 정보도 함께 보이기" 줄을 어떻게 그릴지 */
internal sealed interface ShareProfileRow {
    /** 줄을 그리지 않음 */
    data object Hidden : ShareProfileRow

    /** 체크 줄을 그림. preview = 체크 옆에 적는 "남에게 보일 내 정보"(sharePreviewText). 아직 모르면 null → 체크만 그림 */
    data class Shown(val preview: String?) : ShareProfileRow
}

/**
 * 체크 줄을 보일지와 그 옆의 미리보기 글.
 *   serverSupports = 서버가 쓴 사람 정보 공개를 앎 (목록 응답에 similarItems 칸이 있음).
 *                    모르는 옛 서버에서는 체크해도 아무 일이 없으므로 줄을 숨김
 *   mine           = 내 온보딩 값 (GET users/me/onboarding). 아직 못 받았거나 받지 못했으면 null → 미리보기 없이 체크만 그림
 *                    (받기에 실패했다고 공개할 길을 막지 않음)
 * 내 온보딩 값을 받았는데 공개될 것이 하나도 없으면 줄을 숨김
 */
internal fun shareProfileRow(serverSupports: Boolean, mine: OnboardingInfo?, categoryNames: Map<String, String>): ShareProfileRow = when {
    !serverSupports -> ShareProfileRow.Hidden
    mine == null -> ShareProfileRow.Shown(preview = null)
    else -> sharePreviewText(mine, categoryNames)?.let { ShareProfileRow.Shown(it) } ?: ShareProfileRow.Hidden
}

/**
 * 새로 쓰는 시트에서 체크 줄이 숨겨졌으면(내 온보딩을 받아 보니 공개할 정보가 없음, 옛 서버) 체크를 끔.
 * 받는 중에 체크만 보고 켰다가 줄이 사라지면, 미리보기를 못 본 채 공개에 동의한 셈이 되고(나중에 연령대를 공개하면 그대로 보임)
 * 아무것도 안 보이는 시트를 닫을 때 "버릴까요?"를 묻게 되므로. 고치기는 그대로 둠: 통째로 바꾸는 API라 지금 값을 지켜야 함
 */
internal fun ReviewEditorState.fitShareRow(row: ShareProfileRow): ReviewEditorState =
    if (target is EditorTarget.Write && row == ShareProfileRow.Hidden && draft.shareProfile) copy(draft = draft.copy(shareProfile = false)) else this

// ---------------- 방문 고르기 ----------------

/** [한줄평 쓰기]를 눌렀을 때 어디로 갈지 */
internal sealed interface WriteStart {
    /** 쓸 수 있는 방문이 없음 */
    data object Unavailable : WriteStart

    /** 쓸 수 있는 방문이 1개: 방문 고르기 없이 바로 쓰기 시트 */
    data class Direct(val visit: WritableVisit) : WriteStart

    /** 2개 이상: 방문 고르기 시트 */
    data class Pick(val visits: List<WritableVisit>) : WriteStart
}

internal fun writeStartOf(visits: List<WritableVisit>): WriteStart = when (visits.size) {
    0 -> WriteStart.Unavailable
    1 -> WriteStart.Direct(visits.single())
    else -> WriteStart.Pick(visits)
}

// ---------------- 신고 사유 ----------------

/** 신고 대화창의 사유 (서버 값, 화면 문구). 서버 ReviewReportRequest가 받는 다섯 가지 */
internal val REVIEW_REPORT_REASONS = listOf(
    ReviewReportReason.SPAM to "광고·도배",
    ReviewReportReason.ABUSE to "욕설·혐오 표현",
    ReviewReportReason.INAPPROPRIATE to "부적절한 내용이나 사진",
    ReviewReportReason.MISLEADING to "장소와 상관없거나 사실과 다름",
    ReviewReportReason.OTHER to "기타",
)

// ---------------- 에러 문구 ----------------

/** PLACE404: 없거나 닫힌(숨겨진) 장소. [다시 시도] 없이 이 문구만 보임 */
internal const val PLACE_GONE_MESSAGE = "지금은 볼 수 없는 장소예요"

/** REVIEW409, 그리고 쓰기로 바로 열려던 방문이 "안 쓴 방문"에 없을 때(PlaceReviewState.kt의 withFirstPage) */
internal const val ALREADY_WRITTEN_MESSAGE = "이 방문에는 이미 한줄평을 남겼어요"

/** REVIEW404, REVIEW4041: 그 사이 지워졌거나 신고가 쌓여 숨겨진 한줄평 */
internal const val REVIEW_GONE_MESSAGE = "이미 지워졌거나 볼 수 없는 한줄평이에요"

/** REVIEW403: 내 것이 아닌 한줄평을 고치거나 지우려 함 */
internal const val NOT_MINE_MESSAGE = "내 한줄평만 고치거나 지울 수 있어요"

private const val RETRY_LATER_MESSAGE = "잠시 후 다시 시도해 주세요."

/**
 * 한줄평 요청이 실패했을 때 화면에 보여줄 문구.
 * 금칙어, 이미 쓴 방문, 이미 신고함, 사라진 한줄평, 내 것이 아닌 한줄평, 볼 수 없는 장소는 앱 문구(해요체)로 바꾸고,
 * 입력값 오류(COMMON400)는 서버 문구가 "입력값을 다시 확인해 주세요."뿐이라 data.errors의 첫 이유를 보여 줌.
 * 그 밖은 서버(또는 apiCall)가 준 문구 그대로
 */
internal fun reviewErrorMessage(e: Throwable): String {
    val message = (e as? ApiException)?.message?.takeIf { it.isNotBlank() } ?: RETRY_LATER_MESSAGE
    return when ((e as? ApiException)?.code) {
        ReviewCodes.FORBIDDEN_WORD -> "쓸 수 없는 단어가 들어 있어요"
        ReviewCodes.ALREADY_WRITTEN -> ALREADY_WRITTEN_MESSAGE
        ReviewCodes.ALREADY_REPORTED -> "이미 신고한 한줄평이에요"
        ReviewCodes.NOT_FOUND, ReviewCodes.REPORT_TARGET_GONE -> REVIEW_GONE_MESSAGE
        ReviewCodes.NOT_MINE -> NOT_MINE_MESSAGE
        ReviewCodes.PLACE_NOT_FOUND -> PLACE_GONE_MESSAGE
        ReviewCodes.INVALID_INPUT -> fieldErrorsOf(e).values.firstOrNull() ?: message
        else -> message
    }
}
