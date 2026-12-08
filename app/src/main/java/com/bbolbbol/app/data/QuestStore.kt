package com.bbolbbol.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId

/** 수락해서 진행 중인 퀘스트 하나. 도착했는지 볼 때 쓰려고 장소의 위치와 인증 반경도 같이 저장함 */
@Serializable
data class AcceptedQuest(
    val placeId: Long,
    val name: String,
    val lat: Double,
    val lng: Double,
    val radius: Int, // 인증 반경(m). 이 안에 들어오면 "도착"
    val expectedPoint: Int, // 수락할 때 본 예상 점수
    val category: String = "", // 카테고리 코드. 지도 마커 색과, 홈·지도의 진행 중인 퀘스트 장소 아이콘(PlaceIcon) 색에 씀
    // 기간 한정 행사 장소의 종료일 "2026-12-25" (이 날까지 열림). 일반 장소와 이 값이 생기기 전에 저장한 퀘스트는 null.
    // 이 날이 지나면 서버에서 장소가 내려가므로(상세·도착 인증이 PLACE404) 진행 중에서도 뺌 (withoutExpired)
    val availableUntil: String? = null,
)

/** 서버의 "오늘"은 한국 시간 기준이라, 기기 시각을 한국 시간으로 본 날짜를 씀 */
internal fun seoulToday(): LocalDate = LocalDate.now(ZoneId.of("Asia/Seoul"))

/**
 * 저장해 둔 글자(JSON)를 진행 중인 퀘스트 목록으로 읽음. 저장한 적이 없으면(null) 빈 목록, 못 읽으면(모양이 바뀜 등)도 빈 목록.
 * 예전에 저장한 값에는 나중에 생긴 필드(category, availableUntil)가 없는데, 기본값이 있어서 그대로 읽힘
 */
internal fun readAccepted(saved: String?): List<AcceptedQuest> = runCatching {
    Network.json.decodeFromString<List<AcceptedQuest>>(saved ?: "[]")
}.getOrDefault(emptyList())

/**
 * 기간이 끝난 행사 퀘스트를 뺀 목록. 종료일(availableUntil)이 today보다 앞이면 뺌.
 *   - 종료일 당일은 남김 (서버 규칙: 종료일 >= 오늘이면 열려 있음)
 *   - 종료일이 없거나(null: 일반 장소, 옛 저장값) 날짜로 읽을 수 없는 글자면 건드리지 않음
 *   today = 한국 시간의 오늘. 테스트에서 날짜를 고정하려고 인자로 받음
 */
internal fun withoutExpired(quests: List<AcceptedQuest>, today: LocalDate): List<AcceptedQuest> = quests.filterNot { quest ->
    val until = quest.availableUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    until != null && until.isBefore(today)
}

/**
 * 진행 중인 퀘스트 저장소. [퀘스트 수락]을 누르면 들어오고, 완료하거나 포기하면 빠짐.
 * 홈 화면(진행 중인 퀘스트 카드)과 지도 화면(마커, 도착 안내)이 같이 봄. 앱을 껐다 켜도 남아 있음.
 *
 * ponytail: 서버에는 "수락/진행 중" 상태가 없어서 이 기기에만 저장함 (다른 기기에서는 안 보이고, 로그아웃하면 지워짐).
 * 서버에 퀘스트 수락 API가 생기면 거기로 옮기기
 */
object QuestStore {
    private const val KEY = "accepted"
    private lateinit var prefs: SharedPreferences

    private val _accepted = MutableStateFlow<List<AcceptedQuest>>(emptyList())
    val accepted = _accepted.asStateFlow()

    /** BbolApp.onCreate에서 한 번 호출. 앱을 꺼 둔 사이 기간이 끝난 행사 퀘스트는 여기서 빠짐 */
    fun init(context: Context, today: LocalDate = seoulToday()) {
        prefs = context.applicationContext.getSharedPreferences("quests", Context.MODE_PRIVATE)
        // 저장된 값을 못 읽으면(모양이 바뀜 등) 빈 목록으로 시작
        _accepted.value = readAccepted(prefs.getString(KEY, null))
        dropExpired(today)
    }

    /** 이미 수락한 장소면 새 값으로 바꿈 */
    fun accept(quest: AcceptedQuest) = save(_accepted.value.filterNot { it.placeId == quest.placeId } + quest)

    /** 완료했거나 포기했을 때 */
    fun remove(placeId: Long) = save(_accepted.value.filterNot { it.placeId == placeId })

    /**
     * 기간이 끝난 행사 퀘스트를 진행 중에서 빼고 저장함 (withoutExpired). 뺄 것이 없으면 아무 일도 안 함.
     * 앱을 켤 때(init)와 앱 화면이 다시 보일 때(MainActivity.onStart) 부름 → 앱을 켜 둔 채 날짜가 바뀌어도 다음에 열면 빠져 있음
     */
    fun dropExpired(today: LocalDate = seoulToday()) = save(withoutExpired(_accepted.value, today))

    /** 로그아웃·탈퇴 시 (TokenStore.clear). 다음에 로그인한 계정에 앞 사람의 퀘스트가 보이지 않게 */
    fun clear() = save(emptyList())

    private fun save(quests: List<AcceptedQuest>) {
        if (quests == _accepted.value) return
        _accepted.value = quests
        prefs.edit().putString(KEY, Network.json.encodeToString(quests)).apply()
    }
}
