package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.OnboardingInfo
import com.bbolbbol.app.data.PlaceReviewItem
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.ReviewCodes
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.ReviewTagListResponse
import com.bbolbbol.app.data.WritableVisit
import com.bbolbbol.app.ui.mypage.Paged
import com.bbolbbol.app.ui.mypage.PickedPhoto

// =====================================================================================
// 장소 한줄평 화면의 상태와, 상태를 바꾸는 규칙 (화면 없이 테스트함: PlaceReviewStateTest).
// 이 앱에는 코루틴 테스트 도구가 없어서 ViewModel(PlaceReviewScreen.kt)은 요청을 보내고 결과를 아래 함수에 넘기기만 함.
//
//   목록      첫 쪽(withFirstPage)은 통째로 바꾸고, 다음 쪽(withMorePage)은 이어 붙임.
//             쓰기·고치기·지우기 뒤에는 응답을 목록에 끼우지 않고 첫 쪽부터 다시 받음 (응답에 닉네임·isMine이 없음)
//   비슷한 사람  첫 쪽이 준 "나와 취향이 비슷한 사람"의 한줄평 3개까지를 목록 위 칸에 따로 보임. 다음 쪽을 받아도 그대로
//   쓰기      [한줄평 쓰기] → 방문 1개면 바로 쓰기 시트, 2개 이상이면 방문 고르기 → 쓰기 시트 → 보내기
//   고치기    내 한줄평의 [수정] → 지금 값을 채운 쓰기 시트 → 보내기
//   지우기    [삭제] → 확인 창 → 보내기
//   신고      ⋮ → [신고하기] → 사유 고르기 창 → 보내기
//
// 보내는 동안(sending)에는 같은 동작을 다시 시작하지 않고 시트·창도 닫지 않음 (두 번 눌림 방지).
// 서버가 "목록이 어긋났다"는 코드(ReviewCodes.STALE_LIST)를 주면 시트·창을 닫고 이유를 알린 뒤 목록을 다시 받음
// =====================================================================================

/** 방문 고르기 시트: 쓸 수 있는 방문들(최신순)과 지금 고른 방문 */
internal data class VisitPickerState(val visits: List<WritableVisit>, val selectedId: Long)

/** 신고 대화창. reason은 고른 사유(ReviewReportReason), 아직 안 골랐으면 null */
internal data class ReviewReportState(
    val reviewId: Long,
    val reason: String? = null,
    val sending: Boolean = false,
    val error: String? = null,
)

/** 삭제 확인 창 */
internal data class ReviewDeleteState(val reviewId: Long, val sending: Boolean = false, val error: String? = null)

internal data class PlaceReviewUiState(
    val placeName: String = "",
    // 한줄평 목록 (최신순). 처음에는 첫 쪽을 받는 중
    val list: Paged<PlaceReviewItem> = Paged(loading = true),
    val gone: Boolean = false, // 없거나 닫힌 장소(PLACE404). [다시 시도] 없이 안내만 보임
    // 보이는 목록을 둔 채 첫 쪽부터 다시 받는 중 (쓰기·고치기·지우기 뒤, 목록이 어긋났을 때).
    // 그동안 "한줄평을 안 쓴 방문"은 옛 값이라(방금 쓴 방문이 남아 있음) 쓰기를 시작하지 않음
    val refreshing: Boolean = false,
    // 아래 일곱은 첫 쪽 응답의 값
    val canWrite: Boolean = false,
    val writableVisits: List<WritableVisit> = emptyList(), // 한줄평을 안 쓴 내 방문 (최신순)
    val totalCount: Long = 0, // 장소 전체의 한줄평 수 (숨긴 것 제외)
    val tagCounts: List<ReviewTagCount> = emptyList(), // 키워드별 한줄평 수 (많은 순)
    val writtenVisits: List<String> = emptyList(), // 첫 쪽 안에 있는 내 한줄평들의 방문 시각 (방문 고르기의 "이미 쓴 방문" 안내)
    // "나와 취향이 비슷한 사람" 칸의 한줄평 (비슷한 순, 3개까지). 같은 한줄평이 아래 목록(list)에도 있을 수 있음
    val similarItems: List<PlaceReviewItem> = emptyList(),
    // 서버가 쓴 사람 정보 공개를 앎 (첫 쪽 응답에 similarItems 칸이 있었음). 모르는 옛 서버면 쓰기 시트의 체크 줄을 숨김.
    // 서버가 어떤 것인지는 쪽마다 달라지지 않으므로 첫 쪽 받기에 실패해도 지우지 않음
    val shareSupported: Boolean = false,
    // 카테고리 코드 → 이름 (GET place-categories). 쓴 사람의 관심사 글자와 쓰기 시트의 미리보기에 씀. 못 받았으면 빈 맵
    val categoryNames: Map<String, String> = emptyMap(),
    // 내 온보딩 값 (GET users/me/onboarding). 쓰기 시트의 "내 정보도 함께 보이기" 미리보기에 씀. 아직 못 받았거나 받지 못했으면 null
    val myProfile: OnboardingInfo? = null,
    // 키워드 목록과 한도 (GET review-tags). 쓰기 시트가 이걸로 칩을 그림. 못 받았으면 시트에서 다시 받음
    val tagList: ReviewTagListResponse? = null,
    val tagListLoading: Boolean = false,
    val tagListError: String? = null,
    val picker: VisitPickerState? = null, // 방문 고르기 시트. null이면 닫힘
    val editor: ReviewEditorState? = null, // 쓰기·고치기 시트. null이면 닫힘
    val report: ReviewReportState? = null, // 신고 대화창. null이면 닫힘
    val delete: ReviewDeleteState? = null, // 삭제 확인 창. null이면 닫힘
    val notice: String? = null, // 화면 위에 잠깐 떠 있는 안내 ("한줄평을 남겼어요", 어긋난 이유 등)
    // 화면이 열리자마자 이 방문의 쓰기 시트를 엶 (PlaceReviewRoute.writeCompletionId). 첫 쪽을 받으면 한 번 쓰고 비움
    val pendingWriteCompletionId: Long? = null,
) {
    /** 키워드 집계 카드를 보일지: 한줄평이 없으면 숨김 */
    val showTagCard: Boolean
        get() = list.loaded && totalCount > 0 && tagCounts.isNotEmpty()

    /** "한줄평을 안 쓴 방문이 N번 있어요" 배너를 보일지 */
    val showWriteBanner: Boolean
        get() = list.loaded && canWrite && writableVisits.isNotEmpty()

    /** "나와 취향이 비슷한 사람" 칸을 보일지: 서버가 준 것이 있을 때만 (옛 서버이거나 겹치는 사람이 없으면 숨김) */
    val showSimilar: Boolean
        get() = list.loaded && similarItems.isNotEmpty()

    /** 쓰기 시트의 "내 정보도 함께 보이기" 줄을 보일지와 미리보기 글 (ReviewLogic.kt의 shareProfileRow) */
    val shareRow: ShareProfileRow
        get() = shareProfileRow(shareSupported, myProfile, categoryNames)
}

// ---------------- 목록 ----------------

/** 첫 쪽에서 온 값들을 비움 (첫 쪽 받기에 실패했을 때: 옛 배너와 집계가 남지 않게) */
private fun PlaceReviewUiState.withoutFirstPage(): PlaceReviewUiState =
    copy(
        canWrite = false,
        writableVisits = emptyList(),
        totalCount = 0,
        tagCounts = emptyList(),
        writtenVisits = emptyList(),
        similarItems = emptyList(),
    )

/** 첫 쪽을 처음부터 받기 시작 (화면을 열 때, [다시 시도]). 화면은 가운데 동그라미만 보임 */
internal fun PlaceReviewUiState.loadingFirstPage(): PlaceReviewUiState =
    withoutFirstPage().copy(list = Paged(loading = true), gone = false, refreshing = false)

/**
 * 보이는 목록을 둔 채 첫 쪽부터 다시 받기 시작 (쓰기·고치기·지우기 뒤, 목록이 어긋났을 때).
 * loading이라서 그동안 다음 쪽 받기(startLoadingMore)는 나가지 않고, refreshing이라서 쓰기(startWrite)도 시작하지 않음
 */
internal fun PlaceReviewUiState.refreshingFirstPage(): PlaceReviewUiState =
    copy(list = list.copy(loading = true, error = null), gone = false, refreshing = true)

/**
 * 첫 쪽을 받음: 목록과 집계, 쓸 수 있는 방문, "나와 취향이 비슷한 사람" 칸을 통째로 바꿈.
 * 화면을 열 때 쓰기로 바로 가 달라는 방문(pendingWriteCompletionId)이 있으면 이때 한 번 쓰고 비움:
 *   - 받아 온 writableVisits에 그 방문이 있으면 쓰기 시트를 엶
 *   - 없으면(이미 한줄평을 쓴 방문) 열지 않고 "이 방문에는 이미 한줄평을 남겼어요"를 알림. 시트 없이 목록만 열리는 이유를 알려 주려고.
 *     활동 일지 줄의 [한줄평]은 이미 쓴 방문에서도 눌리므로 이 경우가 생김. 한 번 쓰고 비우므로 안내도 한 번만 뜸
 */
internal fun PlaceReviewUiState.withFirstPage(page: PlaceReviewPage): PlaceReviewUiState {
    val base = copy(
        list = Paged(items = page.items.distinctBy { it.reviewId }, nextCursor = page.nextCursor, hasNext = page.hasNext, loaded = true),
        gone = false,
        refreshing = false,
        canWrite = page.canWrite,
        writableVisits = page.writableVisits,
        totalCount = page.totalCount,
        tagCounts = page.tagCounts,
        writtenVisits = page.items.filter { it.isMine }.map { it.visitedAt },
        similarItems = similarReviewsOf(page),
        shareSupported = page.similarItems != null,
        pendingWriteCompletionId = null,
    )
    val requested = pendingWriteCompletionId ?: return base
    val visit = page.writableVisits.firstOrNull { it.completionId == requested }
    return when {
        visit == null -> base.copy(notice = ALREADY_WRITTEN_MESSAGE)
        base.overlayOpen -> base // 이미 다른 시트나 창이 떠 있으면 덮지 않음
        else -> base.copy(editor = editorForWrite(visit))
    }
}

/**
 * 첫 쪽을 못 받음. 목록을 비우고 화면 가운데에 이유와 [다시 시도]를 보임 (다시 받다가 실패한 것도 같음: 보이던 목록은 이미 낡았음).
 * 없거나 닫힌 장소(PLACE404)면 다시 시도해도 같으니 gone으로 두고 안내만 보임
 */
internal fun PlaceReviewUiState.withFirstPageError(e: Throwable): PlaceReviewUiState =
    withoutFirstPage().copy(
        list = Paged(error = reviewErrorMessage(e)),
        gone = (e as? ApiException)?.code == ReviewCodes.PLACE_NOT_FOUND,
        refreshing = false,
    )

/**
 * 다음 쪽을 받기 시작함. 이미 받는 중이거나, 첫 쪽을 아직 못 받았거나, 끝까지 받았으면 null.
 * 다음 쪽이 있다는데 cursor가 없어도 null (cursor 없이 부르면 첫 쪽이 다시 와서 끝없이 되풀이됨)
 */
internal fun PlaceReviewUiState.startLoadingMore(): PlaceReviewUiState? =
    if (list.loading || !list.loaded || !list.hasNext || list.nextCursor == null) null
    else copy(list = list.copy(loading = true, error = null))

/**
 * 다음 쪽을 받음: 목록 끝에 이어 붙임 (같은 한줄평이 또 오면 한 번만).
 * 집계와 쓸 수 있는 방문, "나와 취향이 비슷한 사람" 칸은 첫 쪽의 값을 그대로 둠 (다음 쪽의 similarItems는 늘 빈 목록이라 쓰지 않음)
 */
internal fun PlaceReviewUiState.withMorePage(page: PlaceReviewPage): PlaceReviewUiState =
    copy(
        list = list.copy(
            items = (list.items + page.items).distinctBy { it.reviewId },
            nextCursor = page.nextCursor,
            hasNext = page.hasNext,
            loading = false,
            error = null,
        ),
    )

/** 다음 쪽을 못 받음: 받은 목록은 그대로 두고 목록 끝에 이유를 보임 */
internal fun PlaceReviewUiState.withMorePageError(e: Throwable): PlaceReviewUiState =
    copy(list = list.copy(loading = false, error = reviewErrorMessage(e)))

// ---------------- 나와 취향이 비슷한 사람, 목록 줄의 key ----------------

/** "나와 취향이 비슷한 사람" 칸에 보일 한줄평 수 */
internal const val SIMILAR_REVIEW_LIMIT = 3

/**
 * 첫 쪽 응답 → "나와 취향이 비슷한 사람" 칸의 한줄평. 서버가 준 순서(비슷한 순) 그대로 3개까지 (더 와도 3개, 같은 한줄평은 한 번만).
 * 그 칸이 없는 옛 서버(null)이거나 관심사가 겹치는 사람이 없으면(빈 목록) 빈 목록 → 칸을 그리지 않음
 */
internal fun similarReviewsOf(page: PlaceReviewPage): List<PlaceReviewItem> =
    page.similarItems.orEmpty().distinctBy { it.reviewId }.take(SIMILAR_REVIEW_LIMIT)

/** 목록(LazyColumn)에서 "나와 취향이 비슷한 사람" 칸 제목 줄의 key */
internal const val SIMILAR_TITLE_KEY = "similar-title"

/** 아래 최신순 목록에서 한줄평 한 줄의 key: 한줄평 id (다음 쪽이 오거나 목록을 다시 받아도 같은 줄로 알아봄) */
internal fun reviewRowKey(reviewId: Long): Any = reviewId

/**
 * 위 "나와 취향이 비슷한 사람" 칸에서 한줄평 한 줄의 key: "similar-57".
 * 같은 한줄평이 아래 목록에도 나오므로 id만 key로 쓰면 한 목록에 같은 key가 둘이 되어 앱이 죽음 (LazyColumn은 key가 겹치면 예외를 던짐)
 */
internal fun similarRowKey(reviewId: Long): String = "similar-$reviewId"

// ---------------- 쓴 사람 정보에 쓰는 값 ----------------

/**
 * 내 온보딩 값(쓰기 시트의 미리보기)과 카테고리 이름(관심사 글자)을 받음.
 * 받지 못한 쪽(null)은 지금 값을 그대로 둠: 받아 둔 미리보기가 다시 받다가 실패했다고 사라지지 않음
 */
internal fun PlaceReviewUiState.withShareInfo(mine: OnboardingInfo?, categoryNames: Map<String, String>?): PlaceReviewUiState =
    copy(myProfile = mine ?: myProfile, categoryNames = categoryNames ?: this.categoryNames).let { it.copy(editor = it.editor?.fitShareRow(it.shareRow)) }

// ---------------- 쓰기, 고치기 ----------------

/** 다른 시트나 창이 떠 있는지. 떠 있으면 새 동작을 시작하지 않음 (두 번 눌림으로 시트가 겹치지 않게) */
private val PlaceReviewUiState.overlayOpen: Boolean
    get() = picker != null || editor != null || report != null || delete != null

/**
 * [한줄평 쓰기]: 쓸 수 있는 방문이 1개면 바로 쓰기 시트, 2개 이상이면 방문 고르기 시트(가장 최근 방문을 골라 둠).
 * 첫 쪽을 다시 받는 중(refreshing)에는 시작하지 않음: 배너의 방문이 옛 값이라 방금 쓴 방문으로 또 쓰게 되고 서버가 REVIEW409로 거절함
 */
internal fun PlaceReviewUiState.startWrite(): PlaceReviewUiState {
    if (overlayOpen || refreshing) return this
    return when (val start = writeStartOf(writableVisits)) {
        WriteStart.Unavailable -> this
        is WriteStart.Direct -> copy(editor = editorForWrite(start.visit))
        is WriteStart.Pick -> copy(picker = VisitPickerState(start.visits, start.visits.first().completionId))
    }
}

/** 방문 고르기에서 방문 하나를 누름 */
internal fun PlaceReviewUiState.pickVisit(completionId: Long): PlaceReviewUiState {
    val p = picker ?: return this
    return if (p.visits.any { it.completionId == completionId }) copy(picker = p.copy(selectedId = completionId)) else this
}

/** [이 방문으로 쓰기]: 방문 고르기를 닫고 고른 방문의 쓰기 시트를 엶 */
internal fun PlaceReviewUiState.writeForPickedVisit(): PlaceReviewUiState {
    val p = picker ?: return this
    val visit = p.visits.firstOrNull { it.completionId == p.selectedId } ?: return copy(picker = null)
    return copy(picker = null, editor = editorForWrite(visit))
}

internal fun PlaceReviewUiState.closePicker(): PlaceReviewUiState = copy(picker = null)

/** 내 한줄평의 [수정]: 지금 값(내용, 키워드, 내 정보 공개 여부)을 채운 쓰기 시트를 엶. 남의 한줄평이면 아무것도 안 함 */
internal fun PlaceReviewUiState.startEdit(item: PlaceReviewItem): PlaceReviewUiState =
    if (overlayOpen || !item.isMine) this else copy(editor = editorForEdit(item))

/** 쓰기 시트의 한 줄 입력이 바뀜 */
internal fun PlaceReviewUiState.editContent(text: String): PlaceReviewUiState =
    copy(editor = editor?.withContent(text))

/** 쓰기 시트의 키워드 칩을 누름. 키워드 목록(한도)을 아직 못 받았으면 아무것도 안 함 */
internal fun PlaceReviewUiState.toggleTag(code: String): PlaceReviewUiState {
    val limits = tagList ?: return this
    return copy(editor = editor?.toggledTag(code, limits.maxTags))
}

/** 쓰기 시트의 "내 정보도 함께 보이기" 체크를 켜거나 끔 */
internal fun PlaceReviewUiState.editShareProfile(checked: Boolean): PlaceReviewUiState =
    copy(editor = editor?.withShareProfile(checked))

/** 쓰기 시트에서 사진을 고르거나(photo) 뺌(null) */
internal fun PlaceReviewUiState.editPhoto(photo: PickedPhoto?): PlaceReviewUiState =
    copy(editor = editor?.withPhoto(photo))

/** 쓰기 시트를 닫음. 보내는 중에는 닫지 않음 */
internal fun PlaceReviewUiState.closeEditor(): PlaceReviewUiState =
    if (editor?.sending == true) this else copy(editor = null)

/** 동작을 시작한 결과: 새 화면 상태와, 서버로 보낼 것(send). send가 null이면 보내지 않음 */
internal data class Started<T>(val state: PlaceReviewUiState, val send: T?)

/** 동작이 끝난 결과: 새 화면 상태와, 목록을 첫 쪽부터 다시 받아야 하는지 */
internal data class Outcome(val state: PlaceReviewUiState, val reload: Boolean)

/**
 * [남기기]를 누름. 시트가 없으면 아무것도 안 함. 나머지는 시트의 규칙 그대로 (ReviewLogic.kt의 beginSubmit):
 * 보내는 중이거나 한도를 못 받았으면 안 보내고, 보내기 전 검사에 걸리면 이유를 적고, 통과하면 초안 전체를 담은 요청을 보냄
 */
internal fun PlaceReviewUiState.beginSubmit(): Started<ReviewSubmission> {
    val step = editor?.fitShareRow(shareRow)?.beginSubmit(tagList) ?: return Started(this, null)
    return Started(copy(editor = step.editor), step.send)
}

internal const val WRITTEN_NOTICE = "한줄평을 남겼어요"
internal const val EDITED_NOTICE = "한줄평을 고쳤어요"

/**
 * 쓰기·고치기가 서버에서 잘 끝남: 시트를 닫고 알린 뒤 목록을 첫 쪽부터 다시 받음.
 *   photoDone = 사진까지 됨 (sendReview). 한줄평은 남았는데 사진만 못 올렸으면(못 뗐으면) false → 그 사실을 알림. 사진은 [수정]에서 다시 붙임
 */
internal fun PlaceReviewUiState.afterSubmitSuccess(photoDone: Boolean = true): Outcome {
    val notice = when {
        !photoDone -> PHOTO_FAILED_NOTICE
        editor?.target is EditorTarget.Edit -> EDITED_NOTICE
        else -> WRITTEN_NOTICE
    }
    return Outcome(copy(editor = null, notice = notice), reload = true)
}

/**
 * 쓰기·고치기가 실패함.
 *   - 목록이 어긋나 있었으면(이미 쓴 방문 REVIEW409, 지워진 한줄평 REVIEW404, 내 것이 아님 REVIEW403, 없는 방문):
 *     시트를 닫고 이유를 알린 뒤 목록을 다시 받음
 *   - 그 밖(금칙어, 입력값 오류, 인터넷 끊김 등): 시트를 둔 채 이유를 적음. 고쳐서 다시 보낼 수 있음
 */
internal fun PlaceReviewUiState.afterSubmitFailure(e: Throwable): Outcome =
    if (isStale(e)) {
        Outcome(copy(editor = null, notice = reviewErrorMessage(e)), reload = true)
    } else {
        Outcome(copy(editor = editor?.copy(sending = false, error = reviewErrorMessage(e))), reload = false)
    }

private fun isStale(e: Throwable): Boolean = (e as? ApiException)?.code in ReviewCodes.STALE_LIST

// ---------------- 지우기 ----------------

/** 내 한줄평의 [삭제]: 확인 창을 엶. 남의 한줄평이면 아무것도 안 함 */
internal fun PlaceReviewUiState.startDelete(item: PlaceReviewItem): PlaceReviewUiState =
    if (overlayOpen || !item.isMine) this else copy(delete = ReviewDeleteState(item.reviewId))

/** 삭제 확인 창을 닫음. 보내는 중에는 닫지 않음 */
internal fun PlaceReviewUiState.closeDelete(): PlaceReviewUiState =
    if (delete?.sending == true) this else copy(delete = null)

/** 확인 창의 [삭제]를 누름. 창이 없거나 이미 보내는 중이면 보내지 않음. send = 지울 한줄평 id */
internal fun PlaceReviewUiState.beginDelete(): Started<Long> {
    val d = delete
    if (d == null || d.sending) return Started(this, null)
    return Started(copy(delete = d.copy(sending = true, error = null)), d.reviewId)
}

internal const val DELETED_NOTICE = "한줄평을 지웠어요. 지운 방문에는 다시 쓸 수 있어요"

/** 지우기가 잘 끝남: 창을 닫고 알린 뒤 목록을 다시 받음 (지운 방문이 다시 "안 쓴 방문"이 됨) */
internal fun PlaceReviewUiState.afterDeleteSuccess(): Outcome =
    Outcome(copy(delete = null, notice = DELETED_NOTICE), reload = true)

/**
 * 지우기가 실패함. 이미 지워졌거나(REVIEW404) 내 것이 아니면(REVIEW403) 창을 닫고 이유를 알린 뒤 목록을 다시 받고,
 * 그 밖(인터넷 끊김 등)은 창을 둔 채 이유를 적음
 */
internal fun PlaceReviewUiState.afterDeleteFailure(e: Throwable): Outcome =
    if (isStale(e)) {
        Outcome(copy(delete = null, notice = reviewErrorMessage(e)), reload = true)
    } else {
        Outcome(copy(delete = delete?.copy(sending = false, error = reviewErrorMessage(e))), reload = false)
    }

// ---------------- 신고 ----------------

/** 남의 한줄평의 ⋮ → [신고하기]: 사유 고르기 창을 엶. 내 한줄평이면 아무것도 안 함 */
internal fun PlaceReviewUiState.startReport(item: PlaceReviewItem): PlaceReviewUiState =
    if (overlayOpen || item.isMine) this else copy(report = ReviewReportState(item.reviewId))

/** 신고 사유를 고름 */
internal fun PlaceReviewUiState.pickReportReason(reason: String): PlaceReviewUiState {
    val r = report ?: return this
    return if (r.sending) this else copy(report = r.copy(reason = reason, error = null))
}

/** 신고 창을 닫음. 보내는 중에는 닫지 않음 */
internal fun PlaceReviewUiState.closeReport(): PlaceReviewUiState =
    if (report?.sending == true) this else copy(report = null)

/** 신고 하나: 어느 한줄평을 어떤 사유로 */
internal data class ReportSubmission(val reviewId: Long, val reason: String)

/** 창의 [신고하기]를 누름. 창이 없거나, 사유를 안 골랐거나, 이미 보내는 중이면 보내지 않음 */
internal fun PlaceReviewUiState.beginReport(): Started<ReportSubmission> {
    val r = report
    val reason = r?.reason
    if (r == null || reason == null || r.sending) return Started(this, null)
    return Started(copy(report = r.copy(sending = true, error = null)), ReportSubmission(r.reviewId, reason))
}

internal const val REPORTED_NOTICE = "신고했어요"

/** 신고가 잘 끝남: 창을 닫고 알림. 목록은 그대로 둠 (보던 자리를 지킴) */
internal fun PlaceReviewUiState.afterReportSuccess(): PlaceReviewUiState = copy(report = null, notice = REPORTED_NOTICE)

/**
 * 신고가 실패함.
 *   - 없거나 이미 숨겨진 한줄평(REVIEW4041): 창을 닫고 이유를 알린 뒤 목록을 다시 받음
 *   - 이미 신고함(REVIEW4091), 내 한줄평(REVIEW4002): 다시 해도 같으니 창을 닫고 이유만 알림
 *   - 그 밖(인터넷 끊김 등): 창을 둔 채 이유를 적음
 */
internal fun PlaceReviewUiState.afterReportFailure(e: Throwable): Outcome {
    val code = (e as? ApiException)?.code
    return when {
        isStale(e) -> Outcome(copy(report = null, notice = reviewErrorMessage(e)), reload = true)
        code == ReviewCodes.ALREADY_REPORTED || code == ReviewCodes.SELF_REPORT ->
            Outcome(copy(report = null, notice = reviewErrorMessage(e)), reload = false)
        else -> Outcome(copy(report = report?.copy(sending = false, error = reviewErrorMessage(e))), reload = false)
    }
}
