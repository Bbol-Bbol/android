package com.bbolbbol.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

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
)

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

    /** BbolApp.onCreate에서 한 번 호출 */
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("quests", Context.MODE_PRIVATE)
        // 저장된 값을 못 읽으면(모양이 바뀜 등) 빈 목록으로 시작
        _accepted.value = runCatching {
            Network.json.decodeFromString<List<AcceptedQuest>>(prefs.getString(KEY, null) ?: "[]")
        }.getOrDefault(emptyList())
    }

    /** 이미 수락한 장소면 새 값으로 바꿈 */
    fun accept(quest: AcceptedQuest) = save(_accepted.value.filterNot { it.placeId == quest.placeId } + quest)

    /** 완료했거나 포기했을 때 */
    fun remove(placeId: Long) = save(_accepted.value.filterNot { it.placeId == placeId })

    /** 로그아웃·탈퇴 시 (TokenStore.clear). 다음에 로그인한 계정에 앞 사람의 퀘스트가 보이지 않게 */
    fun clear() = save(emptyList())

    private fun save(quests: List<AcceptedQuest>) {
        if (quests == _accepted.value) return
        _accepted.value = quests
        prefs.edit().putString(KEY, Network.json.encodeToString(quests)).apply()
    }
}
