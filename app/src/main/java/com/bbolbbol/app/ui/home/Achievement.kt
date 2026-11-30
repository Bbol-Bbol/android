package com.bbolbbol.app.ui.home

import com.bbolbbol.app.ui.mypage.formatPoint

/**
 * 업적. goals는 쉬운 것부터이고, 값이 goal에 닿을 때마다 한 단계씩 오름.
 * 서버에는 업적이 없어서 홈에서 받은 값으로 앱이 직접 따짐 (HomeScreen.kt의 HomeViewModel).
 * 단계가 오르면 홈에서 폭죽과 함께 축하함. 퀘스트 하나를 끝낼 때의 축하는 지도 화면(MapScreen.kt)
 */
internal enum class Achievement(private val goals: List<Long>, private val text: (goal: Long) -> String) {
    QUEST(listOf(1, 5, 10, 30, 50, 100), { "퀘스트 ${it}곳 달성" }), // 도착 인증한 횟수
    POINT(listOf(1_000, 3_000, 5_000, 10_000, 30_000), { "누적 ${formatPoint(it)} 달성" }),
    RANK(listOf(10, 3, 1), { if (it == 1L) "주간 랭킹 1위 달성" else "주간 랭킹 ${it}위 안에 진입" }); // 등수는 낮을수록 좋음

    /** value로 달성한 단계 수. 0이면 아직 없음 */
    fun level(value: Long): Int = goals.count { if (this == RANK) value <= it else value >= it }

    /** level 단계의 축하 문구. level은 1부터 */
    fun title(level: Int): String = text(goals[level - 1])
}
