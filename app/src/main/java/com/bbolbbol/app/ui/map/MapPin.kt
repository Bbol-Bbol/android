package com.bbolbbol.app.ui.map

import androidx.compose.ui.graphics.toArgb
import com.bbolbbol.app.data.CompletionLogItem
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.mission.PhotoUpload
import com.bbolbbol.app.ui.mission.missionStamped
import com.bbolbbol.app.ui.theme.QuestDoneGray
import java.time.LocalDate

// ======================================================================
// 지도 핀의 모양 규칙. 그리기는 MapScreen.kt(showMarkers, pinBitmap)가 하고, 여기는 화면 없이 테스트함 (MapPinTest)
//
//   진행 전      카테고리 색 + 흰 동그라미 안 발바닥
//   진행 중      속까지 칠한 1.3배 핀 + 핀 위 "!" 말풍선 (흰 바탕, 핀 색 테두리)
//   오늘 완료    회색(QuestDoneGray) + 체크. 사진 임무까지 해냈으면 오른쪽 위에 보라 점
//   뽈뽈 추천    오른쪽 위에 노란 점 (오늘 완료한 곳에는 안 붙임)
//
// "사진 임무까지 해냈는지"는 서버의 장소 목록(GET /places)에 없어서 앱이 아는 만큼만 표시함 (MissionDonePlaces):
//   - 이 앱에서 방금 올린 임무 사진 (의뢰서에 "임무 완료" 도장이 찍히는 것과 같은 규칙)
//   - 오늘 활동 일지(GET users/me/completions)의 임무 결과 (다른 기기에서 했거나 앱을 껐다 켠 뒤)
// ======================================================================

/** 진행 중인 핀을 키우는 배율 */
private const val IN_PROGRESS_SCALE = 1.3f

/**
 * 지도 핀 하나의 모양.
 *   color       = 핀 색(ARGB). 오늘 완료한 곳은 회색, 아니면 카테고리 색
 *   inProgress  = 진행 중인 퀘스트: 속까지 칠한 큰 핀 + "!" 말풍선
 *   completed   = 오늘 인증 완료: 발바닥 대신 체크
 *   hot         = 뽈뽈 추천: 오른쪽 위 노란 점
 *   missionDone = 오늘 사진 임무까지 해냄: 오른쪽 위 보라 점
 */
internal data class PinLook(
    val color: Int,
    val inProgress: Boolean = false,
    val completed: Boolean = false,
    val hot: Boolean = false,
    val missionDone: Boolean = false,
) {
    /** 그릴 때 화면 밀도에 곱하는 배율 */
    val scale: Float get() = if (inProgress) IN_PROGRESS_SCALE else 1f

    /**
     * 카카오맵에 등록하는 핀 스타일의 이름. 같은 이름이면 만들어 둔 그림을 다시 쓰므로(markerStyle),
     * 그림이 달라지는 값은 모두 이름에 넣음 (하나라도 빠지면 다른 상태의 핀이 같은 그림으로 나옴)
     */
    val styleId: String get() = "pin-$color-$inProgress-$completed-$hot-$missionDone"

    /** 장소 이름끼리 겹칠 때 남길 순서(클수록 남음): 진행 중인 퀘스트 > 추천 장소 > 그 밖의 장소 > 오늘 인증한 장소 */
    val nameRank: Long
        get() = when {
            inProgress -> 3
            completed -> 0
            hot -> 2
            else -> 1
        }
}

/**
 * 장소의 핀 모양을 정함.
 *   accepted      = 수락해서 진행 중인 퀘스트의 장소인지 (QuestStore). 오늘 이미 인증했으면 진행 중으로 그리지 않음
 *   missionDone   = 오늘 사진 임무까지 해낸 장소인지 (MissionDonePlaces). 오늘 완료한(회색) 핀에만 점을 붙임
 *   categoryColor = 그 장소 카테고리의 색(ARGB)
 */
internal fun pinLook(place: Place, accepted: Boolean, missionDone: Boolean, categoryColor: Int): PinLook = PinLook(
    color = if (place.isCompleted) QuestDoneGray.toArgb() else categoryColor,
    inProgress = accepted && !place.isCompleted,
    completed = place.isCompleted,
    hot = place.isHot && !place.isCompleted,
    missionDone = place.isCompleted && missionDone,
)

/** "!" 말풍선의 바깥 반지름 (핀 머리 반지름 r에 대한 비율) */
internal const val ALERT_RADIUS = 0.52f

/** 말풍선 동그라미 아래로 꼬리가 더 내려오는 길이 (r에 대한 비율). 꼬리 끝이 핀 머리 맨 위에 닿음 */
internal const val ALERT_TAIL = 0.2f

/**
 * 핀 그림의 크기(px).
 *   r       = 머리(동그란 부분)의 반지름. 그림 폭은 2r
 *   headTop = 머리가 그림 맨 위에서 내려온 거리. 말풍선이 없으면 0, 있으면 말풍선이 차지하는 높이
 *   height  = 그림 높이 = headTop + 핀 높이
 */
internal data class PinSize(val r: Float, val headTop: Float, val height: Float) {
    val width: Float get() = 2 * r
}

/**
 * 핀 그림의 크기. density = 화면 밀도 × 핀 배율(PinLook.scale), alert = "!" 말풍선을 핀 위에 붙이는지.
 * 말풍선은 핀 위쪽에 가운데로 붙어서 그림이 위로만 길어짐 → 핀의 뾰족한 끝은 늘 그림 맨 아래 가운데라서,
 * 마커의 기준점(markerStyle의 anchor 0.5, 1)을 바꾸지 않아도 끝이 장소 좌표를 가리킴
 */
internal fun pinSize(density: Float, alert: Boolean): PinSize {
    val r = 15 * density
    val headTop = if (alert) r * (2 * ALERT_RADIUS + ALERT_TAIL) else 0f
    return PinSize(r, headTop, headTop + 38 * density)
}

/**
 * 오늘 사진 임무까지 해낸 장소들 (MapUiState.missionDone). 시트를 닫아도 지도에 남음.
 *   date = 이 목록이 어느 날의 것인지 (한국 시간). 자정이 지나면 어제 것은 쓰지 않음: 인증과 임무는 날마다 새로 함
 */
data class MissionDonePlaces(val date: LocalDate? = null, val placeIds: Set<Long> = emptySet()) {
    /** today에 사진 임무까지 해낸 장소. 날짜가 바뀌었으면 빈 목록 */
    fun on(today: LocalDate): Set<Long> = if (date == today) placeIds else emptySet()

    /**
     * today에 해낸 장소를 더함. 한번 넣은 장소는 빼지 않음 (늦게 도착한 옛 응답이 방금 올린 것을 지우지 않게).
     * 바뀌는 것이 없으면 this를 그대로 돌려줌 (지도 핀을 괜히 다시 그리지 않게)
     */
    fun adding(today: LocalDate, more: Collection<Long>): MissionDonePlaces {
        val merged = on(today) + more
        val same = merged == placeIds && (date == today || merged.isEmpty())
        return if (same) this else MissionDonePlaces(today, merged)
    }
}

/**
 * 활동 일지(오늘 줄)에서 사진 임무까지 해낸 장소를 고름: 임무를 통과했다고 올렸거나(missionPassed) 임무 보너스를 받은 줄.
 * 임무를 모르는 옛 서버는 두 칸이 없어서(null) 아무 장소도 안 나옴
 */
internal fun missionPassedPlaces(todays: List<CompletionLogItem>): Set<Long> =
    todays.filter { it.missionPassed == true || (it.missionBonusPoint ?: 0) > 0 }.map { it.placeId }.toSet()

/** 방금 올린 사진이 임무를 해낸 사진인지. 의뢰서에 "임무 완료" 도장을 찍는 규칙(missionStamped)과 같아서 도장과 핀의 점이 어긋나지 않음 */
internal fun PhotoUpload.missionDone(): Boolean = missionStamped(response, reported)
