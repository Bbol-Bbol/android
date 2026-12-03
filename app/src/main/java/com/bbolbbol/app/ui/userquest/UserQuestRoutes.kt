package com.bbolbbol.app.ui.userquest

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

// =====================================================================================
// 같이 퀘스트 화면들의 주소.
// 팀의 Route(AppNavHost.kt)와 따로 둠: 같이 퀘스트는 Notion 명세에 없는 기능이라, 팀 파일에는 연결하는 줄만 넣고 나머지는 여기 모음.
// 이 화면들은 아래 탭 바가 안 보이는 하위 화면이라 마이페이지의 하위 화면(Route.PointHistory 등)과 같이 뒤로 가기로 돌아감
// =====================================================================================

/** 공개 목록 ([근처] [전체], 코드로 참여, 만들기). 홈의 파티 퀘스트 카드가 엶 */
@Serializable data object UserQuestListRoute

/** 홈 파티 퀘스트 카드의 버튼으로 목록을 열 때, 목록이 열리자마자 이어서 할 일 */
internal enum class ListEntryAction {
    JOIN_BY_CODE, // [코드로 참여]: 초대 코드 창을 바로 엶
    CREATE, // [파티 만들기]: 만들기 화면으로 바로 넘어감 (뒤로 가면 목록)
}

/**
 * 홈 카드가 남겨 두고 목록 화면이 처음 그려질 때 한 번 꺼내 쓰는 "이어서 할 일".
 * 홈은 팀 파일(HomeScreen.kt·AppNavHost.kt)이라 목록으로 가는 콜백 하나(onOpenUserQuests)만 받음:
 * 주소(UserQuestListRoute)에 값을 실으려면 팀 파일의 이동 줄을 고쳐야 해서, 같은 화면 흐름 안에서만 쓰는 이 값으로 넘김.
 * 꺼내면 비워서 회전·다시 그리기·뒤로 와서 다시 열기에는 다시 하지 않음. 앱이 죽었다 살아나면 비어 있어서 그냥 목록만 보임
 */
internal object UserQuestListEntry {
    private var pending: ListEntryAction? = null

    fun request(action: ListEntryAction) {
        pending = action
    }

    /** 남겨 둔 할 일을 꺼내고 비움. 없으면 null */
    fun take(): ListEntryAction? = pending.also { pending = null }
}

/** 내가 만들었거나 참여한 퀘스트. 마이페이지의 [내 파티 퀘스트] 줄과 목록의 [내 파티]가 엶 */
@Serializable data object UserQuestMineRoute

/** 퀘스트 상세 */
@Serializable data class UserQuestDetailRoute(val id: Long)

/**
 * 만들기와 수정.
 *   editId  : 있으면 그 퀘스트를 고침 (상세의 [수정])
 *   placeId : 있으면 그 장소로 만들기를 시작함 (지도 장소 시트의 [이 장소로 같이 퀘스트 만들기])
 */
@Serializable data class UserQuestFormRoute(val editId: Long? = null, val placeId: Long? = null)

/** 같이 퀘스트 화면들의 경로 */
private val USER_QUEST_ROUTES = listOf(UserQuestListRoute::class, UserQuestMineRoute::class, UserQuestDetailRoute::class, UserQuestFormRoute::class)

private fun NavDestination.isUserQuestScreen(): Boolean = USER_QUEST_ROUTES.any { hasRoute(it) }

/** 같이 퀘스트 화면이 이만큼 넘게 쌓이는 일은 없음. 걷어내는 반복이 끝나지 않는 일을 막으려고 둔 상한 */
private const val MAX_USER_QUEST_SCREENS = 20

/**
 * 같이 퀘스트 화면들(목록, 내 퀘스트, 상세, 만들기·수정)을 맨 위에서부터 모두 걷어냄. 화면 상태는 저장하지 않음.
 * 지도 탭으로 넘어가기 전에 부름: 팀의 탭 이동(AppNavHost의 openTab)은 위에 쌓인 화면을 탭 상태로 저장했다가 되살려서,
 * 걷어내지 않으면 지도·홈·마이 탭 위에 같이 퀘스트 화면이 그대로 남음.
 * pop은 바로 반영되어 currentBackStackEntry가 곧 새 맨 위라서, 맨 위가 같이 퀘스트 화면인 동안 하나씩 걷어냄
 */
private fun NavHostController.popUserQuestScreens() {
    repeat(MAX_USER_QUEST_SCREENS) {
        if (currentBackStackEntry?.destination?.isUserQuestScreen() != true) return
        if (!popBackStack()) return
    }
}

/**
 * 지금 이 화면(entry)이 맨 위일 때만 action을 함.
 * 화면은 이동 중에도 사라지기 전까지 입력을 받아서, 뒤로 화살표나 카드를 연타하면 두 번째 입력이 이미 지나간 화면에서 들어옴:
 * 뒤로는 시작 화면(Home)까지 꺼내 빈 화면이 되고, 카드·버튼은 같은 화면을 두 겹 쌓음. 비동기 결과로 하는 이동
 * (코드로 찾음, 저장 뒤, 삭제·참여 취소 뒤)도 그 사이 다른 화면으로 옮겨 갔으면 하지 않음
 */
private inline fun NavHostController.ifTop(entry: NavBackStackEntry, action: NavHostController.() -> Unit) {
    if (currentBackStackEntry?.id == entry.id) action()
}

/**
 * 같이 퀘스트 화면들을 NavHost에 등록함 (AppNavHost의 NavHost 안에서 한 줄로 부름).
 *   openOnMap: 상세의 [지도에서 보기] → 지도 탭에서 그 장소를 엶 (AppNavHost의 openOnMap).
 *              그 전에 같이 퀘스트 화면들을 걷어냄 (popUserQuestScreens)
 *
 * 화면 사이의 이동은 모두 여기서 정함 (모든 이동은 그 화면이 맨 위일 때만 함: ifTop):
 *   목록 → 상세(카드, 코드로 참여), 만들기, 내 퀘스트        내 퀘스트 → 상세
 *   상세 → 수정(만들기·수정 화면)                           만들기 → 저장하면 방금 만든 퀘스트의 상세
 */
fun NavGraphBuilder.userQuestGraph(nav: NavHostController, openOnMap: (placeId: Long) -> Unit) {
    composable<UserQuestListRoute> { entry ->
        UserQuestListScreen(
            onBack = { nav.ifTop(entry) { popBackStack() } },
            onOpenDetail = { id -> nav.ifTop(entry) { navigate(UserQuestDetailRoute(id)) } },
            onCreate = { nav.ifTop(entry) { navigate(UserQuestFormRoute()) } },
            onOpenMine = { nav.ifTop(entry) { navigate(UserQuestMineRoute) } },
        )
    }
    composable<UserQuestMineRoute> { entry ->
        UserQuestMineScreen(
            onBack = { nav.ifTop(entry) { popBackStack() } },
            onOpenDetail = { id -> nav.ifTop(entry) { navigate(UserQuestDetailRoute(id)) } },
        )
    }
    composable<UserQuestDetailRoute> { entry ->
        UserQuestDetailScreen(
            onBack = { nav.ifTop(entry) { popBackStack() } },
            onEdit = { id -> nav.ifTop(entry) { navigate(UserQuestFormRoute(editId = id)) } },
            onShowOnMap = { placeId ->
                nav.ifTop(entry) {
                    popUserQuestScreens()
                    openOnMap(placeId)
                }
            },
        )
    }
    composable<UserQuestFormRoute> { entry ->
        UserQuestFormScreen(
            onBack = { nav.ifTop(entry) { popBackStack() } },
            onSaved = { id, created ->
                nav.ifTop(entry) {
                    if (created) {
                        // 방금 만든 퀘스트의 상세로. 만들기 화면은 지워서 뒤로 가기가 목록(또는 지도)으로 감
                        navigate(UserQuestDetailRoute(id)) { popUpTo<UserQuestFormRoute> { inclusive = true } }
                    } else {
                        popBackStack() // 수정은 상세로 돌아감. 상세가 다시 보이면서 바뀐 값을 새로 받음
                    }
                }
            },
        )
    }
}
