package com.bbolbbol.app.ui.review

import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.OnboardingInfo
import com.bbolbbol.app.data.PlaceReviewItem
import com.bbolbbol.app.data.PlaceReviewPage
import com.bbolbbol.app.data.ReviewTagCount
import com.bbolbbol.app.data.ReviewTagGroupItem
import com.bbolbbol.app.data.ReviewTagItem
import com.bbolbbol.app.data.ReviewTagListResponse
import com.bbolbbol.app.data.ReviewWriter
import com.bbolbbol.app.data.WritableVisit

// 한줄평 테스트(ReviewLogicTest, PlaceReviewStateTest)가 같이 쓰는 값 만들기

/** 키워드 목록과 한도 (서버 기본값: 키워드 3개, 한 줄 100자) */
internal fun reviewTagList(maxTags: Int = 3, maxContentLength: Int = 100) = ReviewTagListResponse(
    maxTags = maxTags,
    maxContentLength = maxContentLength,
    groups = listOf(
        ReviewTagGroupItem("MOOD", "분위기", listOf(ReviewTagItem("COZY", "아늑해요"), ReviewTagItem("QUIET", "조용해요"))),
        ReviewTagGroupItem("ACTIVITY", "즐길거리", listOf(ReviewTagItem("PHOTO_SPOT", "사진 명소"))),
        ReviewTagGroupItem("TIP", "방문 팁", listOf(ReviewTagItem("MORNING", "아침 추천"))),
    ),
)

/** 카테고리 코드 → 이름 (GET place-categories로 받는 표의 일부) */
internal val reviewCategoryNames = mapOf("CAFE" to "카페", "HERITAGE" to "유적지", "PARK" to "공원", "SHOPPING" to "쇼핑센터")

/** 내 온보딩 값 (GET users/me/onboarding) */
internal fun myOnboarding(ageGroup: String? = "TWENTIES", gender: String? = "MALE", interests: List<String> = listOf("CAFE", "HERITAGE")) =
    OnboardingInfo(ageGroup = ageGroup, gender = gender, interests = interests, onboardingCompleted = true)

/**
 * 목록의 한 줄. tags는 (코드, 문구).
 * writer를 주면 쓴 사람이 정보를 공개한 한줄평(shareProfile = true), matched는 그중 나와 겹치는 관심사
 */
internal fun reviewItem(
    reviewId: Long,
    isMine: Boolean = false,
    content: String? = "좋아요",
    tags: List<Pair<String, String>> = emptyList(),
    visitedAt: String = "2026-12-01T09:05:00",
    hidden: Boolean = false,
    nickname: String = if (isMine) "북촌산책러" else "뽈뽈이",
    writer: ReviewWriter? = null,
    matched: List<String> = emptyList(),
    shareProfile: Boolean = writer != null,
) = PlaceReviewItem(
    reviewId = reviewId,
    nickname = nickname,
    content = content,
    tags = tags.map { (code, name) -> ReviewTagItem(code, name) },
    visitedAt = visitedAt,
    createdAt = visitedAt,
    updatedAt = visitedAt,
    isMine = isMine,
    hidden = hidden,
    shareProfile = shareProfile,
    writer = writer,
    matchedInterests = matched,
)

/**
 * 목록 한 쪽. 따로 주지 않으면 한줄평 수는 items 수, 쓸 수 있는 방문이 있으면 canWrite.
 * similarItems를 주지 않으면 그 칸이 없는 옛 서버의 응답(null)
 */
internal fun reviewPage(
    items: List<PlaceReviewItem> = emptyList(),
    writableVisits: List<WritableVisit> = emptyList(),
    tagCounts: List<ReviewTagCount> = emptyList(),
    totalCount: Long = items.size.toLong(),
    nextCursor: Long? = null,
    hasNext: Boolean = false,
    similarItems: List<PlaceReviewItem>? = null,
) = PlaceReviewPage(
    canWrite = writableVisits.isNotEmpty(),
    writableVisits = writableVisits,
    totalCount = totalCount,
    tagCounts = tagCounts,
    items = items,
    nextCursor = nextCursor,
    hasNext = hasNext,
    similarItems = similarItems,
)

/** 서버가 거절한 요청 (code, message, data) */
internal fun apiFailure(code: String, message: String = "서버 문구", data: String? = null) =
    ApiException(code, message, data?.let { Network.json.parseToJsonElement(it) })
