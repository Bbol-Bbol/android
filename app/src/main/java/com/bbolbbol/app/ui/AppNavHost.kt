package com.bbolbbol.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bbolbbol.app.data.TokenStore
import com.bbolbbol.app.ui.guide.PlaceOpen
import com.bbolbbol.app.ui.home.HomeScreen
import com.bbolbbol.app.ui.login.StartScreen
import com.bbolbbol.app.ui.login.LoginScreen
import com.bbolbbol.app.ui.login.ResetPasswordScreen
import com.bbolbbol.app.ui.login.SignUpScreen
import com.bbolbbol.app.ui.map.MapScreen
import com.bbolbbol.app.ui.mypage.MyPageScreen
import com.bbolbbol.app.ui.mypage.ActivityLogScreen
import com.bbolbbol.app.ui.mypage.SettingScreen
import com.bbolbbol.app.ui.mypage.PointHistoryScreen
import com.bbolbbol.app.ui.onboarding.OnboardingScreen
import com.bbolbbol.app.ui.ranking.RankingScreen
import com.bbolbbol.app.ui.review.PlaceReviewRoute
import com.bbolbbol.app.ui.review.reviewGraph
import com.bbolbbol.app.ui.theme.BbolSky
import com.bbolbbol.app.ui.userquest.UserQuestDetailRoute
import com.bbolbbol.app.ui.userquest.UserQuestFormRoute
import com.bbolbbol.app.ui.userquest.UserQuestListRoute
import com.bbolbbol.app.ui.userquest.UserQuestMineRoute
import com.bbolbbol.app.ui.userquest.userQuestGraph
import kotlinx.serialization.Serializable

/**
 * 앱의 모든 화면 주소.
 * 화면을 추가할 때: 1) 여기에 하나 추가  2) 아래 NavHost에 composable<Route.Xxx> 등록
 */
@Serializable
sealed interface Route {
    @Serializable data object Start : Route
    @Serializable data object Login : Route
    @Serializable data object SignUp : Route
    @Serializable data object ResetPassword : Route
    @Serializable data class Onboarding(val suggestedNickname: String? = null) : Route
    @Serializable data object Home : Route
    @Serializable data object Map : Route
    @Serializable data object Ranking : Route
    @Serializable data object MyPage : Route
    @Serializable data object Setting : Route
    @Serializable data object PointHistory : Route
    @Serializable data object ActivityLog : Route
}

private data class Tab(val route: Route, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Route.Home, "홈", Icons.Default.Home),
    Tab(Route.Map, "지도", Icons.Default.Place),
    Tab(Route.Ranking, "랭킹", Icons.Default.Star),
    Tab(Route.MyPage, "마이", Icons.Default.Person),
)

@Composable
fun AppNavHost() {
    // null = 저장된 토큰을 아직 읽는 중 (아주 잠깐). 그동안은 빈 화면
    val loggedIn by TokenStore.isLoggedIn.collectAsStateWithLifecycle(initialValue = null)
    val isLoggedIn = loggedIn ?: return
    val pending by TokenStore.onboardingPending.collectAsStateWithLifecycle(initialValue = null)
    val onboardingPending = pending ?: return

    val nav = rememberNavController()

    val start: Route = remember {
        when {
            !isLoggedIn -> Route.Start            // 로그인 안 함
            onboardingPending -> Route.Onboarding() // 로그인은 했지만 온보딩을 끝내지 않음
            else -> Route.Home                    // 로그인 + 온보딩 완료
        }
    }
    // 로그아웃하거나 refresh token이 만료돼서 토큰이 지워지면 시작 화면으로.
    // 로그아웃 상태에서 볼 수 있는 화면(시작, 로그인, 회원가입, 비밀번호 재설정)에 있으면 그대로 둠
    val loggedOutScreens = listOf(Route.Start::class, Route.Login::class, Route.SignUp::class, Route.ResetPassword::class)
    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn && loggedOutScreens.none { nav.currentDestination?.hasRoute(it) == true }) {
            nav.navigateClearingBackStack(Route.Start)
        }
    }

    val entry by nav.currentBackStackEntryAsState()
    fun isCurrent(route: Route) = entry?.destination?.hasRoute(route::class) == true

    /** 아래 탭 이동. 탭마다 보던 상태를 저장해 두었다가 돌아오면 되살림 */
    fun openTab(route: Route) {
        // 이미 그 탭 화면을 보고 있으면 아무것도 하지 않음.
        if (nav.currentDestination?.hasRoute(route::class) == true) return
        nav.navigate(route) {
            popUpTo(Route.Home) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // 홈·랭킹·파티 상세에서 고른 장소. 지도 탭이 받아서 그 장소를 열고 나면 null로 되돌림
    var placeToOpen by remember { mutableStateOf<Long?>(null) }
    // 지도 탭이 그 장소를 여는 방식: 상세 시트(DETAIL), 길잡이 카드(GUIDE, 진행 중인 퀘스트),
    // 상세 시트를 열면서 도착 인증까지(COMPLETE, 홈의 [도착 완료])
    var placeOpenHow by remember { mutableStateOf(PlaceOpen.DETAIL) }
    fun openOnMap(placeId: Long, how: PlaceOpen = PlaceOpen.DETAIL) {
        placeToOpen = placeId
        placeOpenHow = how
        openTab(Route.Map)
    }

    Scaffold(
        // 시작 화면만 하늘색. 상태 바 뒤까지 같은 색이 되도록 여기서 정함
        containerColor = if (isCurrent(Route.Start)) BbolSky else MaterialTheme.colorScheme.background,
        bottomBar = {
            if (tabs.any { isCurrent(it.route) }) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = isCurrent(tab.route),
                            onClick = { openTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = start, modifier = Modifier.padding(padding)) {
            composable<Route.Start> {
                StartScreen(
                    onKakaoLogin = { isNewUser, suggestedNickname ->
                        nav.navigateClearingBackStack(
                            if (isNewUser) Route.Onboarding(suggestedNickname) else Route.Home,
                        )
                    },
                    onSignUp = { nav.navigate(Route.SignUp) },
                    onLogin = { nav.navigate(Route.Login) },
                )
            }
            composable<Route.Login> {
                LoginScreen(onLoggedIn = { isNewUser ->
                    nav.navigateClearingBackStack(if (isNewUser) Route.Onboarding() else Route.Home)
                },
                    onForgotPassword = {nav.navigate(Route.ResetPassword)},
                    )
            }
            composable<Route.ResetPassword> {
                ResetPasswordScreen(onBack = { nav.popBackStack() })
            }
            composable<Route.Onboarding> { backStackEntry ->
                val args = backStackEntry.toRoute<Route.Onboarding>()
                OnboardingScreen(
                    onDone = { nav.navigateClearingBackStack(Route.Home) },
                    suggestedNickname = args.suggestedNickname,
                )
            }
            composable<Route.SignUp>{
                SignUpScreen(
                    onBack = { nav.popBackStack() },
                    onSignedUp = { nav.navigateClearingBackStack(Route.Onboarding()) },
                )
            }
            composable<Route.Home> {
                HomeScreen(
                    onOpenMap = { openTab(Route.Map) },
                    onPlaceClick = { placeId -> openOnMap(placeId) },
                    onPlaceGuide = { placeId -> openOnMap(placeId, PlaceOpen.GUIDE) },
                    onPlaceComplete = { placeId -> openOnMap(placeId, PlaceOpen.COMPLETE) },
                    onOpenUserQuests = { nav.navigate(UserQuestListRoute) },
                    onOpenUserQuest = { nav.navigate(UserQuestDetailRoute(it)) },
                )
            }
            composable<Route.Map> {
                MapScreen(
                    placeToOpen = placeToOpen,
                    openHow = placeOpenHow,
                    onPlaceOpened = { placeToOpen = null },
                    onCreateUserQuest = { placeId -> nav.navigate(UserQuestFormRoute(placeId = placeId)) },
                    // 의뢰서의 한줄평 띠 → 그 장소의 한줄평 화면 (ui/review/)
                    onOpenReviews = { placeId, placeName -> nav.navigate(PlaceReviewRoute(placeId, placeName)) },
                )
            }
            composable<Route.Ranking> {
                RankingScreen(onPlaceClick = { placeId -> openOnMap(placeId) })
            }
            // 같이 퀘스트 화면들 (목록, 내 퀘스트, 상세, 만들기·수정). 화면 사이의 이동은 그쪽에서 정함
            userQuestGraph(nav, openOnMap = { placeId -> openOnMap(placeId) })
            // 장소 한줄평 화면 (ui/review/ReviewRoutes.kt)
            reviewGraph(nav)
            composable<Route.MyPage> {
                MyPageScreen(
                    onOpenUserQuests = { nav.navigate(UserQuestMineRoute) },
                    onOpenPersonalInfo = { nav.navigate(Route.Setting) },
                    onOpenPointHistory = { nav.navigate(Route.PointHistory) },
                    onOpenActivityLog = { nav.navigate(Route.ActivityLog) },
                    // 연작 퀘스트 카드: 도장 칸 → 그 장소의 의뢰서, [다음 목적지 길잡이] → 길잡이 (홈의 진행 중인 퀘스트 줄과 같은 길)
                    onPlaceClick = { placeId -> openOnMap(placeId) },
                    onPlaceGuide = { placeId -> openOnMap(placeId, PlaceOpen.GUIDE) },
                )
            }
            composable<Route.Setting> {
                SettingScreen(onBack = { nav.popBackStack() })
            }
            composable<Route.PointHistory> {
                PointHistoryScreen(onBack = { nav.popBackStack() })
            }
            composable<Route.ActivityLog> { backStackEntry ->
                ActivityLogScreen(
                    onBack = { nav.popBackStack() },
                    // 활동 일지 줄의 [한줄평] → 그 장소의 한줄평 화면 (그 방문의 쓰기 시트를 바로 엶).
                    // 예전 방문에 한줄평을 남기는 가장 짧은 길. 이 화면이 맨 위일 때만 열어서 연타해도 한 번만 열림
                    onOpenReview = { placeId, placeName, completionId ->
                        if (nav.currentBackStackEntry?.id == backStackEntry.id) {
                            nav.navigate(PlaceReviewRoute(placeId, placeName, writeCompletionId = completionId))
                        }
                    },
                )
            }
        }
    }
}

/** 이동하면서 이전 화면들을 모두 지움 (뒤로가기로 로그인 화면에 돌아가지 않게) */
private fun NavHostController.navigateClearingBackStack(route: Route) {
    navigate(route) { popUpTo(graph.id) { inclusive = true } }
}
