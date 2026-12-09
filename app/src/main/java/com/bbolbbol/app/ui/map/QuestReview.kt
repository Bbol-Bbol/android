package com.bbolbbol.app.ui.map

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.CompletionResponse
import com.bbolbbol.app.data.OnboardingInfo
import com.bbolbbol.app.data.PlaceReviewItem
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.PlaceReviewRequest
import com.bbolbbol.app.data.ReviewCodes
import com.bbolbbol.app.data.ReviewNetwork
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.ReviewTagListResponse
import com.bbolbbol.app.data.reviewCall
import com.bbolbbol.app.ui.mypage.PickedPhoto
import com.bbolbbol.app.ui.review.EditorTarget
import com.bbolbbol.app.ui.review.ReviewEditorState
import com.bbolbbol.app.ui.review.ReviewSubmission
import com.bbolbbol.app.ui.review.ShareProfileRow
import com.bbolbbol.app.ui.review.beginSubmit
import com.bbolbbol.app.ui.review.fetchShareInfo
import com.bbolbbol.app.ui.review.fitShareRow
import com.bbolbbol.app.ui.review.reviewErrorMessage
import com.bbolbbol.app.ui.review.sendReview
import com.bbolbbol.app.ui.review.shareProfileRow
import com.bbolbbol.app.ui.review.toggledTag
import com.bbolbbol.app.ui.review.withContent
import com.bbolbbol.app.ui.review.withPhoto
import com.bbolbbol.app.ui.review.withShareProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

// ======================================================================
// 퀘스트 의뢰서(QuestScroll.kt)에 붙는 장소 한줄평. 한줄평 전체 화면과 쓰기 시트는 ui/review/에 있고, 여기는 의뢰서에 끼우는 두 가지:
//
//   한줄평 띠          보상 칸 아래, 큰 버튼 위의 연보라 칸. "한줄평 12" + 많이 고른 키워드 2개 + 최신 한 줄 + "보기 ›".
//                      띠 어디를 눌러도 그 장소의 한줄평 화면(PlaceReviewRoute)으로 감
//   [한줄평 남기기]    이 시트에서 방금 도착 인증했을 때만, [사진 올리기] 아래 한 줄. 화면을 옮기지 않고 지도 위에 쓰기 시트를 띄움
//                      (화면을 옮기면 돌아올 때 두루마리 펼침과 CLEAR 도장이 다시 재생됨). 남긴 뒤에는 "한줄평을 남겼어요" 한 줄
//
// 띠는 장소를 열 때 GET places/{placeId}/reviews?size=3을 장소 상세와 따로 받아서 그림 (상세 표시를 기다리게 하지 않음).
// 인증 직후, 한줄평을 남긴 뒤, 한줄평 화면에서 돌아왔을 때는 보이던 띠를 둔 채 다시 받음.
//
// 이 파일: 상태(QuestReviewUi, MapUiState.review), 띠 문구와 버튼 규칙(화면 없이 테스트함: QuestReviewTest),
//          서버 요청(QuestReviewController, MapViewModel이 들고 있음). 그리는 것은 QuestReviewStrip.kt
// ======================================================================

/** 띠가 받아 오는 한줄평 수. 최신 것이 신고로 숨겨진 내 한줄평이면 건너뛰고 그다음 것을 보여 주려고 1개보다 넉넉히 받음 */
internal const val REVIEW_STRIP_SIZE = 3

/** 띠에 보여 줄 키워드 수 (많이 고른 순) */
private const val REVIEW_STRIP_CHIPS = 2

/**
 * 의뢰서에 붙는 한줄평의 상태 (MapUiState.review). 장소 시트를 닫거나 다른 장소를 열면 비움 (cleared).
 *   placeId       = 띠가 가리키는 장소. 늦게 온 응답이 다른 장소의 띠를 덮지 않게 견주는 값. 시트가 없으면 null
 *   page          = 그 장소 한줄평의 첫 쪽(최신 REVIEW_STRIP_SIZE개). 아직 못 받았으면 null
 *   failed        = 받기에 실패함. page가 없으면 띠가 "한줄평을 불러오지 못했어요"를 보이고, 있으면(다시 받다가 실패) 보이던 띠를 그대로 둠
 *   writableKnown = page의 "한줄평을 안 쓴 방문"(writableVisits)이 지금 서버 상태 그대로인지.
 *                   인증 직후 다시 받는 동안(옛 값이라 방금 한 인증이 빠져 있음), 한줄평을 남긴 뒤 새로 받기 전(남긴 방문이 아직 들어 있음),
 *                   그리고 그 다시 받기에 실패했으면 false
 *   writtenFor    = 이 시트에서 한줄평을 남긴 방문(completionId). 다시 받는 동안에도 [한줄평 남기기]가 도로 나오지 않게 함
 *   photoFailed   = 그 한줄평은 남았는데 같이 고른 사진을 올리지 못함 → "한줄평을 남겼어요" 대신 그 사실을 알림
 *   editor        = [한줄평 남기기]로 연 쓰기 시트 (ui/review/ReviewEditorSheet.kt). null이면 닫힘
 *   tagList       = 쓰기 시트의 키워드 목록과 한도 (GET review-tags). 장소와 상관없어서 한 번 받으면 시트를 닫아도 그대로 둠
 *   shareSupported = 서버가 쓴 사람 정보 공개를 앎 (가장 최근에 받은 띠 응답에 similarItems 칸이 있었음).
 *                    모르는 옛 서버면 쓰기 시트의 "내 정보도 함께 보이기" 줄을 숨김. 장소와 상관없어서 시트를 닫아도 그대로 둠
 *   categoryNames, myProfile = 그 줄의 미리보기 재료: 카테고리 코드 → 이름, 내 온보딩 값 (아직 못 받았거나 받지 못했으면 null).
 *                    쓰기 시트가 열릴 때마다 받음. 장소와 상관없어서 키워드 목록처럼 시트를 닫아도 그대로 둠
 */
data class QuestReviewUi(
    val placeId: Long? = null,
    val page: PlaceReviewPage? = null,
    val failed: Boolean = false,
    val writableKnown: Boolean = false,
    val writtenFor: Long? = null,
    val photoFailed: Boolean = false,
    val editor: ReviewEditorState? = null,
    val tagList: ReviewTagListResponse? = null,
    val tagListLoading: Boolean = false,
    val tagListError: String? = null,
    val shareSupported: Boolean = false,
    val categoryNames: Map<String, String> = emptyMap(),
    val myProfile: OnboardingInfo? = null,
)

// ---------------- 띠 받기 ----------------

/**
 * 장소 시트를 닫거나 다른 장소를 열 때: 띠와 쓰기 시트를 비움.
 * 장소와 상관없는 것만 남김: 받아 둔(받는 중인) 키워드 목록, 서버가 쓴 사람 정보 공개를 아는지, 내 정보 미리보기 재료
 */
internal fun QuestReviewUi.cleared(): QuestReviewUi = QuestReviewUi(
    tagList = tagList,
    tagListLoading = tagListLoading,
    shareSupported = shareSupported,
    categoryNames = categoryNames,
    myProfile = myProfile,
)

/** 장소를 열어 그 장소의 띠를 처음 받기 시작함. 띠는 "한줄평을 불러오는 중…" */
internal fun QuestReviewUi.loadingFor(placeId: Long): QuestReviewUi = cleared().copy(placeId = placeId)

/**
 * 보이던 띠를 둔 채 다시 받기 시작함 (인증 직후, 한줄평을 남긴 뒤, 한줄평 화면에서 돌아옴).
 * 그동안 "한줄평을 안 쓴 방문"은 옛 값이라 믿지 않음 (writableKnown = false). 그 장소의 시트가 아니면 아무것도 안 함
 */
internal fun QuestReviewUi.reloadingFor(placeId: Long): QuestReviewUi =
    if (this.placeId != placeId) this else copy(failed = false, writableKnown = false)

/**
 * 띠 응답을 받음. 그 사이 시트를 닫았거나 다른 장소를 열었으면(placeId가 다름) 버림.
 * 응답에 similarItems 칸이 있으면(비어 있어도) 쓴 사람 정보 공개를 아는 서버 → 쓰기 시트에 체크 줄을 보임. 그 칸의 한줄평은 띠에 쓰지 않음
 */
internal fun QuestReviewUi.withPage(placeId: Long, page: PlaceReviewPage): QuestReviewUi =
    if (this.placeId != placeId) this else copy(page = page, failed = false, writableKnown = true, shareSupported = page.similarItems != null)

/** 띠를 못 받음. 보이던 띠가 있으면(다시 받다가 실패) 그대로 두고, "한줄평을 안 쓴 방문"은 계속 모르는 채로 둠 */
internal fun QuestReviewUi.withLoadFailure(placeId: Long): QuestReviewUi =
    if (this.placeId != placeId) this else copy(failed = true)

/**
 * 지도 화면이 다시 보일 때(ON_RESUME) 띠를 다시 받을지: 장소 시트가 떠 있고(sheetPlaceId) 띠를 받는 중이 아닐 때.
 * 한줄평 화면([보기 ›])뿐 아니라 마이페이지 > 활동 일지 > [한줄평]에서 같은 장소에 쓰고 지도 탭으로 돌아올 수도 있어서,
 * 어디에 다녀왔는지 따지지 않고 다시 받음. 받는 중이면(장소를 막 열어 지도 화면이 처음 그려질 때 등) 그 응답을 기다림
 */
internal fun shouldReloadStripOnResume(sheetPlaceId: Long?, fetching: Boolean): Boolean =
    sheetPlaceId != null && !fetching

// ---------------- 띠 문구 ----------------

internal const val REVIEW_STRIP_LOADING = "한줄평을 불러오는 중…"
internal const val REVIEW_STRIP_FAILED = "한줄평을 불러오지 못했어요"
internal const val REVIEW_STRIP_EMPTY_TITLE = "아직 한줄평이 없어요"
internal const val REVIEW_STRIP_EMPTY_LINE = "다녀오면 첫 한줄평을 남길 수 있어요"

/** 보여 줄 한줄평이 모두 키워드만 고른 것일 때의 둘째 줄 (키워드는 첫 줄의 칩에 이미 있음) */
internal const val REVIEW_STRIP_KEYWORDS_ONLY = "다녀온 사람들이 키워드를 남겼어요"

/** 받아 온 최신 몇 개가 모두 숨겨진 내 한줄평일 때의 둘째 줄 (남들 눈에 보이는 한줄평은 그 뒤에 있음) */
internal const val REVIEW_STRIP_SEE_ALL = "다녀온 사람들의 한줄평을 볼 수 있어요"

/** 띠의 최신 한 줄이 내가 쓴 것일 때 닉네임 대신 붙이는 말 */
internal const val REVIEW_STRIP_AUTHOR_ME = "나"

/**
 * 띠에 그릴 것. 어느 상태든 띠 높이는 같음 (QuestReviewStrip.kt).
 *   title = 첫 줄 글: "한줄평"(뒤에 count가 붙음) 또는 "아직 한줄평이 없어요". 받는 중·실패는 null → 둘째 줄만 띠 가운데에 보임
 *   count = "한줄평 12"의 "12" (보라색으로 따로 그림). 한줄평이 없으면 null
 *   chips = 첫 줄의 키워드 칩: 많이 고른 순 2개, "조용해요 5"처럼 고른 수를 붙임
 *   line  = 둘째 줄: 최신 한 줄, 또는 상태 안내
 *   author = 최신 한 줄을 쓴 사람 닉네임(내 것이면 "나"). 최신 한 줄이 아니면 null
 */
internal data class ReviewStripContent(
    val title: String?,
    val count: String? = null,
    val chips: List<String> = emptyList(),
    val line: String,
    val author: String? = null,
)

/**
 * 한줄평 상태 → 띠에 그릴 것.
 *   아직 못 받음            "한줄평을 불러오는 중…"
 *   못 받음                 "한줄평을 불러오지 못했어요" (띠를 숨기지 않음: 칸이 사라지면 의뢰서 길이가 바뀜)
 *   0개                     "아직 한줄평이 없어요" / "다녀오면 첫 한줄평을 남길 수 있어요"
 *   있음                    "한줄평 12" + 키워드 칩 2개 / 최신 한 줄
 * 다시 받다가 실패했으면 보이던 내용을 그대로 둠 (page가 남아 있음)
 */
internal fun reviewStripOf(review: QuestReviewUi): ReviewStripContent {
    val page = review.page
    return when {
        page != null -> loadedStrip(page)
        review.failed -> ReviewStripContent(title = null, line = REVIEW_STRIP_FAILED)
        else -> ReviewStripContent(title = null, line = REVIEW_STRIP_LOADING)
    }
}

/** 받아 온 첫 쪽으로 띠를 만듦. 한줄평 수(totalCount)와 키워드 집계는 숨겨진 한줄평을 세지 않은 값 (서버) */
private fun loadedStrip(page: PlaceReviewPage): ReviewStripContent =
    if (page.totalCount <= 0) {
        ReviewStripContent(title = REVIEW_STRIP_EMPTY_TITLE, line = REVIEW_STRIP_EMPTY_LINE)
    } else {
        ReviewStripContent(
            title = "한줄평",
            count = "%,d".format(Locale.KOREA, page.totalCount),
            chips = reviewStripChips(page.tagCounts),
            line = reviewStripLine(page.items),
            author = reviewStripAuthor(page.items),
        )
    }

/** 띠의 키워드 칩 글: 서버가 준 순서(많이 고른 순) 그대로 앞에서 2개, "조용해요 5". 키워드를 고른 한줄평이 없으면 빈 목록 */
internal fun reviewStripChips(tagCounts: List<ReviewTagCount>): List<String> =
    tagCounts.filter { it.count > 0 }.take(REVIEW_STRIP_CHIPS).map { "${it.name} ${"%,d".format(Locale.KOREA, it.count)}" }

/**
 * 띠의 둘째 줄("최신 한 줄")을 고름. items는 최신순.
 *   - 신고가 쌓여 숨겨진 한줄평(쓴 사람의 목록에만 hidden으로 옴)은 건너뜀: 남들에게 안 보이는 글이고 한줄평 수에도 안 들어 있음
 *   - 남은 것 중 한 줄을 적은 가장 최신 한줄평의 글을 “ ” 안에 보여 줌 (키워드만 고른 한줄평은 건너뜀)
 *   - 한 줄을 적은 것이 없으면(모두 키워드만 고름) "다녀온 사람들이 키워드를 남겼어요"
 *   - 받아 온 것이 모두 숨겨진 것이면 "다녀온 사람들의 한줄평을 볼 수 있어요"
 */
internal fun reviewStripLine(items: List<PlaceReviewItem>): String {
    val latest = latestWrittenReview(items)
    return when {
        latest != null -> "“${latest.second}”"
        items.any { !it.hidden } -> REVIEW_STRIP_KEYWORDS_ONLY
        else -> REVIEW_STRIP_SEE_ALL
    }
}

/**
 * 띠의 최신 한 줄 뒤에 붙는 쓴 사람: 그 한 줄을 고른 한줄평(reviewStripLine과 같은 것)의 닉네임, 내가 쓴 것이면 "나".
 * 최신 한 줄이 없으면(키워드만, 모두 숨김) null → 아무것도 안 붙임
 */
internal fun reviewStripAuthor(items: List<PlaceReviewItem>): String? =
    latestWrittenReview(items)?.first?.let { if (it.isMine) REVIEW_STRIP_AUTHOR_ME else it.nickname.trim().takeIf(String::isNotEmpty) }

/** 숨겨지지 않았고 한 줄을 적은 가장 최신 한줄평과 그 글(줄바꿈은 빈칸으로). 없으면 null */
private fun latestWrittenReview(items: List<PlaceReviewItem>): Pair<PlaceReviewItem, String>? =
    items.asSequence().filter { !it.hidden }.firstNotNullOfOrNull { item ->
        item.content?.replace("\r\n", " ")?.replace('\n', ' ')?.replace('\r', ' ')?.trim()?.takeIf { it.isNotEmpty() }?.let { item to it }
    }

// ---------------- 인증 뒤 [한줄평 남기기] ----------------

/** 인증 뒤 버튼 줄에 그릴 것 */
internal enum class WriteReviewRow {
    HIDDEN, // 아무것도 안 그림 (이 시트에서 인증하지 않음)
    BUTTON, // [한줄평 남기기]
    WRITTEN, // 버튼 대신 "한줄평을 남겼어요" 한 줄
}

/**
 * 인증 뒤 [한줄평 남기기]를 보일지.
 *   checkIn = 이 시트에서 방금 성공한 도착 인증 (MapUiState.checkIn). 없으면 숨김: 예전 방문에는 활동 일지나 한줄평 화면에서 씀
 * "한줄평을 안 쓴 방문"을 아는 동안(writableKnown)에는 서버 값을 따름: 방금 한 인증이 거기 있으면 버튼, 없으면 이미 남긴 것.
 * 모르는 동안(띠를 아직 못 받음, 다시 받는 중, 받기 실패)에는 버튼을 보임: 응답을 기다렸다가 버튼이 뒤늦게 생기면 의뢰서가 밀리고,
 * 실패했다고 숨기면 쓸 길이 없어짐. 이미 쓴 방문이었으면 시트가 서버의 거절(REVIEW409)을 알려 줌.
 * 다만 이 시트에서 이미 남겼으면(writtenFor) 모르는 동안에도 버튼을 도로 내놓지 않음
 */
internal fun writeReviewRow(checkIn: CompletionResponse?, review: QuestReviewUi): WriteReviewRow {
    val completionId = checkIn?.completionId ?: return WriteReviewRow.HIDDEN
    val page = review.page
    val writable = when {
        page != null && review.writableKnown -> page.writableVisits.any { it.completionId == completionId }
        else -> review.writtenFor != completionId
    }
    return if (writable) WriteReviewRow.BUTTON else WriteReviewRow.WRITTEN
}

// ---------------- 쓰기 시트 ----------------

/**
 * [한줄평 남기기]를 누름: 방금 인증한 방문(checkIn)의 쓰기 시트를 엶. 방문 고르기는 건너뜀 (어느 방문인지 이미 앎).
 * 버튼이 보이는 상태가 아니거나 시트가 이미 떠 있으면(연타) 아무것도 안 함.
 * 시트 위쪽의 방문 시각은 띠 응답의 "한줄평을 안 쓴 방문"에서 찾고, 아직 없으면(인증 직후 다시 받는 중) 비워 둠 → 시트가 그 줄을 안 그림
 */
internal fun QuestReviewUi.startWrite(checkIn: CompletionResponse?): QuestReviewUi {
    if (checkIn == null || editor != null || writeReviewRow(checkIn, this) != WriteReviewRow.BUTTON) return this
    val visitedAt = page?.writableVisits?.firstOrNull { it.completionId == checkIn.completionId }?.visitedAt.orEmpty()
    return copy(editor = ReviewEditorState(EditorTarget.Write(checkIn.completionId, visitedAt)))
}

/** 쓰기 시트의 한 줄 입력이 바뀜 */
internal fun QuestReviewUi.editContent(text: String): QuestReviewUi = copy(editor = editor?.withContent(text))

/** 쓰기 시트의 키워드 칩을 누름. 키워드 목록(한도)을 아직 못 받았으면 아무것도 안 함 */
internal fun QuestReviewUi.toggleTag(code: String): QuestReviewUi {
    val limits = tagList ?: return this
    return copy(editor = editor?.toggledTag(code, limits.maxTags))
}

/** 쓰기 시트에서 사진을 고르거나(photo) 뺌(null) */
internal fun QuestReviewUi.editPhoto(photo: PickedPhoto?): QuestReviewUi = copy(editor = editor?.withPhoto(photo))

/** 쓰기 시트의 "내 정보도 함께 보이기" 체크를 켜거나 끔 */
internal fun QuestReviewUi.editShareProfile(checked: Boolean): QuestReviewUi = copy(editor = editor?.withShareProfile(checked))

/**
 * 쓰기 시트의 "내 정보도 함께 보이기" 줄을 보일지와 미리보기 글 (ui/review/ReviewLogic.kt의 shareProfileRow).
 * 서버가 그 기능을 아는지는 띠 응답으로 정함 (shareSupported)
 */
internal val QuestReviewUi.shareRow: ShareProfileRow
    get() = shareProfileRow(shareSupported, myProfile, categoryNames)

/** 미리보기 재료(내 온보딩 값, 카테고리 이름)를 받음. 받지 못한 쪽(null)은 지금 값을 그대로 둠 */
internal fun QuestReviewUi.withShareInfo(mine: OnboardingInfo?, categoryNames: Map<String, String>?): QuestReviewUi =
    copy(myProfile = mine ?: myProfile, categoryNames = categoryNames ?: this.categoryNames).let { it.copy(editor = it.editor?.fitShareRow(it.shareRow)) }

/** 쓰기 시트를 닫음. 보내는 중에는 닫지 않음 */
internal fun QuestReviewUi.closeEditor(): QuestReviewUi = if (editor?.sending == true) this else copy(editor = null)

/** 서버로 보낼 쓰기 하나: 어느 방문에(completionId) 무엇을(request). photo = 한줄평을 보낸 다음 올릴 사진 (안 골랐으면 null) */
internal data class WriteSend(val completionId: Long, val request: PlaceReviewRequest, val photo: PickedPhoto? = null)

/** [남기기]를 누른 결과: 새 상태와, 서버로 보낼 것(send). send가 null이면 보내지 않음 */
internal data class WriteStarted(val state: QuestReviewUi, val send: WriteSend?)

/** [남기기]를 누름. 시트의 규칙 그대로 (ui/review/ReviewLogic.kt의 beginSubmit): 연타·빈 초안·한도 넘김은 보내지 않음 */
internal fun QuestReviewUi.beginSubmit(): WriteStarted {
    val current = editor ?: return WriteStarted(this, null)
    val target = current.target as? EditorTarget.Write ?: return WriteStarted(this, null) // 의뢰서에서는 새로 쓰기만 엶 (startWrite)
    val step = current.fitShareRow(shareRow).beginSubmit(tagList)
    return WriteStarted(copy(editor = step.editor), step.send?.let { WriteSend(target.completionId, it.request, it.photo) })
}

/** 지금 떠 있는 시트가 그 방문(completionId)에 쓰는 시트인지. 응답이 오기 전에 장소 시트를 닫았으면 false */
private fun QuestReviewUi.isWritingFor(completionId: Long): Boolean =
    (editor?.target as? EditorTarget.Write)?.completionId == completionId

/**
 * 쓰기가 서버에서 잘 끝남: 시트를 닫고 그 방문에 남겼다고 적어 둠 → 버튼 자리에 "한줄평을 남겼어요".
 * 받아 둔 "한줄평을 안 쓴 방문"에는 그 방문이 아직 들어 있어서, 띠를 다시 받을 때까지 믿지 않음 (writableKnown = false).
 *   photoDone = 같이 고른 사진까지 올라감 (sendReview). false면 한줄평만 남은 것이라 버튼 자리에 그 사실을 알림
 */
internal fun QuestReviewUi.afterWriteSuccess(completionId: Long, photoDone: Boolean = true): QuestReviewUi =
    if (!isWritingFor(completionId)) this else copy(editor = null, writtenFor = completionId, writableKnown = false, photoFailed = !photoDone)

/**
 * 쓰기가 실패함: 시트를 둔 채 이유를 적음 (고쳐서 다시 보낼 수 있음. 문구는 ui/review/ReviewLogic.kt의 reviewErrorMessage).
 * 이미 한줄평을 남긴 방문(REVIEW409)이었으면 그 방문에 남겼다고도 적어 둠 → 시트를 닫으면 버튼 대신 "한줄평을 남겼어요"
 */
internal fun QuestReviewUi.afterWriteFailure(completionId: Long, e: Throwable): QuestReviewUi {
    if (!isWritingFor(completionId)) return this
    val alreadyWritten = (e as? ApiException)?.code == ReviewCodes.ALREADY_WRITTEN
    return copy(
        editor = editor?.copy(sending = false, error = reviewErrorMessage(e)),
        writtenFor = if (alreadyWritten) completionId else writtenFor,
        writableKnown = if (alreadyWritten) false else writableKnown, // 받아 둔 "안 쓴 방문"이 틀렸던 것이라 다시 받을 때까지 믿지 않음
    )
}

// ---------------- 서버 요청 ----------------

/**
 * 의뢰서 한줄평의 서버 요청을 맡음. MapViewModel이 하나 들고(reviewActions) 지도 화면 상태(MapUiState.review)를 고쳐 씀.
 * 지도 화면 파일(MapScreen.kt)에는 부르는 줄만 두려고 따로 뺌. 상태를 바꾸는 규칙은 위의 함수들이고 여기서는 요청을 보내고 결과를 넘기기만 함.
 *   ui    = MapViewModel의 화면 상태
 *   scope = MapViewModel의 viewModelScope (지도 탭을 떠나도 요청이 이어짐)
 */
internal class QuestReviewController(
    private val ui: MutableStateFlow<MapUiState>,
    private val scope: CoroutineScope,
) {
    // 띠 요청은 한 번에 하나만 (장소 상세의 detailJob과 같은 방식). 다른 장소를 열거나 다시 받을 때 앞 요청을 취소함
    private var stripJob: Job? = null

    // 쓰기 시트의 미리보기 재료 요청. 받는 중이면 또 보내지 않으려고 들고 있음
    private var shareInfoJob: Job? = null

    private inline fun updateReview(change: (QuestReviewUi) -> QuestReviewUi) = ui.update { it.copy(review = change(it.review)) }

    /** 장소 시트를 열 때 부름 (MapViewModel.selectPlace, openPlace). 장소 상세와 따로 받아서 상세 표시를 기다리게 하지 않음 */
    fun open(placeId: Long) {
        stripJob?.cancel() // 먼저 연 장소의 응답이 늦게 도착해서 지금 장소의 띠를 덮어쓰지 않게
        updateReview { it.loadingFor(placeId) }
        fetch(placeId)
    }

    /** 장소 시트를 닫을 때 부름. 상태는 MapUiState.withoutSheet()가 비움 */
    fun close() {
        stripJob?.cancel()
    }

    /** 보이던 띠를 둔 채 다시 받음 (인증 직후, 한줄평을 남긴 뒤, 한줄평 화면에서 돌아옴). 그 장소의 시트가 떠 있을 때만 */
    fun reload(placeId: Long) {
        if (ui.value.review.placeId != placeId) return
        stripJob?.cancel()
        updateReview { it.reloadingFor(placeId) }
        fetch(placeId)
    }

    private fun fetch(placeId: Long) {
        stripJob = scope.launch {
            reviewCall { ReviewNetwork.api.list(placeId, size = REVIEW_STRIP_SIZE) }
                .onSuccess { page -> updateReview { it.withPage(placeId, page) } }
                .onFailure { updateReview { it.withLoadFailure(placeId) } }
        }
    }

    /** 지도 화면이 다시 보일 때(ON_RESUME) 부름. 장소 시트가 떠 있으면 띠를 다시 받음 (shouldReloadStripOnResume) */
    fun mapResumed() {
        val placeId = ui.value.review.placeId ?: return
        if (shouldReloadStripOnResume(placeId, fetching = stripJob?.isActive == true)) reload(placeId)
    }

    // ---- 쓰기 시트

    /** 의뢰서의 [한줄평 남기기] */
    fun startWrite() = ui.update { it.copy(review = it.review.startWrite(it.checkIn)) }

    fun editContent(text: String) = updateReview { it.editContent(text) }
    fun toggleTag(code: String) = updateReview { it.toggleTag(code) }
    fun setShareProfile(checked: Boolean) = updateReview { it.editShareProfile(checked) }
    fun setPhoto(photo: PickedPhoto?) = updateReview { it.editPhoto(photo) }
    fun closeEditor() = updateReview { it.closeEditor() }

    /**
     * 키워드 목록과 한도 (한줄평 화면과 같은 방식). 이미 받았거나 받는 중이면 아무것도 안 함.
     * 쓰기 시트가 열릴 때와 시트의 [다시 시도]에서 부름
     */
    fun loadTags() {
        val current = ui.value.review
        if (current.tagList != null || current.tagListLoading) return
        updateReview { it.copy(tagListLoading = true, tagListError = null) }
        scope.launch {
            reviewCall { ReviewNetwork.api.tags() }
                .onSuccess { list -> updateReview { it.copy(tagList = list, tagListLoading = false) } }
                .onFailure { e -> updateReview { it.copy(tagListLoading = false, tagListError = reviewErrorMessage(e)) } }
        }
    }

    /**
     * 쓰기 시트의 "내 정보도 함께 보이기" 미리보기 재료(내 온보딩 값, 카테고리 이름)를 받음 (한줄평 화면과 같은 방식).
     * 쓰기 시트가 열릴 때마다 부름: 그 사이 개인정보 관리에서 온보딩을 고쳤으면 미리보기도 새 값이어야 함.
     * 받는 중이면 또 받지 않고, 카테고리 이름은 받아 둔 것이 있으면 다시 받지 않음. 못 받은 것은 지금 값을 그대로 둠
     */
    fun loadShareInfo() {
        if (shareInfoJob?.isActive == true) return
        shareInfoJob = scope.launch {
            val info = fetchShareInfo(withCategoryNames = ui.value.review.categoryNames.isEmpty())
            updateReview { it.withShareInfo(info.mine, info.categoryNames) }
        }
    }

    /**
     * 쓰기 시트와 축하 창(QuestReviewQuickPick.kt)의 [남기기]. 보내기 전 검사에 걸리거나 이미 보내는 중이면 보내지 않음.
     * 한줄평을 보내고 사진을 골랐으면 이어서 올림 (ui/review/ReviewEditorSheet.kt의 sendReview). 남겼으면 띠를 다시 받음
     */
    fun submit() {
        val started = ui.value.review.beginSubmit()
        updateReview { started.state }
        val send = started.send ?: return
        val completionId = send.completionId
        scope.launch {
            val result = sendReview(ReviewSubmission(EditorTarget.Write(completionId, visitedAt = ""), send.request, send.photo))
            updateReview { review ->
                result.fold(
                    onSuccess = { photoDone -> review.afterWriteSuccess(completionId, photoDone) },
                    onFailure = { e -> review.afterWriteFailure(completionId, e) },
                )
            }
            // 남겼으면(이미 남긴 방문이었던 것도) 띠의 한줄평 수와 최신 한 줄, "한줄평을 안 쓴 방문"을 새로 받음
            val now = ui.value.review
            if (now.writtenFor == completionId) {
                ui.update { it.copy(celebrate = false) } // 축하 창의 빠른 키워드로 남긴 것이면 축하 창도 닫음
                now.placeId?.let(::reload)
            }
        }
    }
}
