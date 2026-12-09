package com.bbolbbol.app.ui.review

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

// =====================================================================================
// 장소 한줄평 화면의 주소.
// 팀의 Route(AppNavHost.kt)와 따로 둠: 한줄평은 Notion 명세에 없는 기능이라, 팀 파일에는 연결하는 한 줄(reviewGraph)만 넣고
// 나머지는 여기 모음 (같이 퀘스트 UserQuestRoutes.kt와 같은 방식).
// 아래 탭 바가 안 보이는 하위 화면이라 뒤로 가기로 돌아감
// =====================================================================================

/**
 * 장소 한줄평 화면.
 *   placeId           한줄평을 볼 장소
 *   placeName         화면 제목("{장소 이름} 한줄평")에 씀. 장소를 다시 받지 않으려고 여는 쪽이 넘김
 *   writeCompletionId 있으면 화면이 열리자마자 그 방문(도착 인증)의 쓰기 시트를 엶. 그 방문이 받아 온
 *                     "한줄평을 안 쓴 방문"에 없으면(이미 썼음) 열지 않고 목록만 보이며 이유를 한 번 알림. 한 번만 엶
 */
@Serializable
data class PlaceReviewRoute(val placeId: Long, val placeName: String, val writeCompletionId: Long? = null)

/**
 * 지금 이 화면(entry)이 맨 위일 때만 action을 함.
 * 화면은 이동 중에도 사라지기 전까지 입력을 받아서, 뒤로 화살표를 연타하면 두 번째 입력이 이미 지나간 화면에서 들어와
 * 그 아래 화면까지 꺼냄 (UserQuestRoutes.kt의 ifTop과 같은 것. 그쪽이 private이라 여기 따로 둠)
 */
private inline fun NavHostController.ifTop(entry: NavBackStackEntry, action: NavHostController.() -> Unit) {
    if (currentBackStackEntry?.id == entry.id) action()
}

/** 한줄평 화면을 NavHost에 등록함 (AppNavHost의 NavHost 안에서 한 줄로 부름) */
fun NavGraphBuilder.reviewGraph(nav: NavHostController) {
    composable<PlaceReviewRoute> { entry ->
        PlaceReviewScreen(onBack = { nav.ifTop(entry) { popBackStack() } })
    }
}
