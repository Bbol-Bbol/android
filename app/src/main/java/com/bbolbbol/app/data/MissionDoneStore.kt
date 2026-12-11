package com.bbolbbol.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/**
 * 오늘 사진 임무까지 해낸 장소들. 지도의 회색(오늘 완료) 핀에 보라 점을 붙이는 데 씀 (ui/map/MapPin.kt).
 * 서버의 장소 목록(GET /places)에는 임무 결과가 없어서, 앱이 아는 만큼만 모음.
 *   date   = 어느 날의 목록인지 (한국 시간). 자정이 지나면 어제 것은 쓰지 않음: 인증과 임무는 날마다 새로 함
 *   server = 마지막으로 받은 오늘 활동 일지(GET users/me/completions)에서 임무를 통과한 장소. 받을 때마다 통째로 바꿔 끼움
 *   here   = 이번 실행에서 이 앱이 직접 안 장소: 방금 올린 임무 사진, 포인트 내역으로 확인한 임무 보너스.
 *            서버 목록을 바꿔 끼워도 남김 (사진을 올리기 전에 보낸 요청의 응답이 늦게 와도 방금 붙인 점이 지워지지 않게)
 */
data class MissionDonePlaces(val date: LocalDate? = null, val server: Set<Long> = emptySet(), val here: Set<Long> = emptySet()) {
    /** today에 사진 임무까지 해낸 장소. 날짜가 바뀌었으면 빈 목록 */
    fun on(today: LocalDate): Set<Long> = if (date == today) server + here else emptySet()

    /**
     * today의 활동 일지로 서버 목록을 바꿔 끼움. 같은 날이면 이 앱이 직접 안 장소(here)는 그대로 두고, 날이 바뀌었으면 어제 것을 모두 버림.
     * 이미 다음 날로 넘어간 뒤에 도착한 어제 응답이면 아무것도 바꾸지 않음
     */
    fun withServer(today: LocalDate, placeIds: Collection<Long>): MissionDonePlaces = when {
        alreadyPast(today) -> this
        date == today -> copy(server = placeIds.toSet())
        else -> MissionDonePlaces(today, server = placeIds.toSet())
    }

    /**
     * 이 앱이 직접 안 장소를 today 목록에 더함. 한번 넣은 장소는 로그아웃(MissionDoneStore.clear)이나 날이 바뀌기 전까지 빼지 않음.
     * 이미 다음 날로 넘어간 뒤에 끝난 어제 일이면 아무것도 바꾸지 않음 (오늘 목록을 지우지 않게)
     */
    fun adding(today: LocalDate, placeIds: Collection<Long>): MissionDonePlaces = when {
        placeIds.isEmpty() || alreadyPast(today) -> this
        date == today -> copy(here = here + placeIds)
        else -> MissionDonePlaces(today, here = placeIds.toSet())
    }

    /** day가 이 목록의 날짜보다 앞선 날인지 (목록은 이미 그다음 날의 것) */
    private fun alreadyPast(day: LocalDate): Boolean = date != null && day.isBefore(date)
}

/**
 * 오늘 사진 임무까지 해낸 장소 저장소. 지도 화면이 핀을 그릴 때 봄 (MapScreen.kt).
 * 앱이 켜져 있는 동안만 들고 있음 (다시 켜면 지도에 들어올 때 오늘 활동 일지로 다시 채움).
 * 지도 화면의 ViewModel이 아니라 여기에 두는 까닭: 로그아웃할 때 비워야 다음에 로그인한 계정의 지도에 앞 사람의 점이 남지 않음
 * (탭 상태가 저장돼 있으면 지도 ViewModel은 로그아웃 뒤에도 살아 있을 수 있음. QuestStore.clear와 같은 자리에서 비움)
 */
object MissionDoneStore {
    private val _places = MutableStateFlow(MissionDonePlaces())
    val places = _places.asStateFlow()

    /** 오늘(today) 활동 일지에서 임무를 통과한 장소로 서버 목록을 바꿔 끼움. 지도에 들어올 때마다 부름 */
    fun replaceServer(today: LocalDate, placeIds: Collection<Long>) = _places.update { it.withServer(today, placeIds) }

    /** 이 앱이 방금 안 장소를 더함: 임무를 해낸 사진을 올렸거나, 포인트 내역에서 그 인증의 임무 보너스를 확인함 */
    fun add(today: LocalDate, placeId: Long) = _places.update { it.adding(today, listOf(placeId)) }

    /** 로그아웃·탈퇴 시 (TokenStore.clear). 다음에 로그인한 계정의 지도에 앞 사람의 점이 남지 않게 */
    fun clear() {
        _places.value = MissionDonePlaces()
    }
}
