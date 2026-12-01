package com.adwd.app.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.adwd.app.data.DemoSeed
import com.adwd.app.data.LinkCode
import com.adwd.app.data.UserRole
import com.adwd.app.sim.currentOuting
import com.adwd.app.ui.components.GuardianTab
import com.adwd.app.ui.components.MapPanel
import com.adwd.app.ui.components.MapPanelMode
import com.adwd.app.ui.model.AlertLevel
import com.adwd.app.ui.model.FakeData
import com.adwd.app.ui.model.coordLabel
import com.adwd.app.ui.screens.demo.SimControlScreen
import com.adwd.app.ui.screens.elder.ElderGuideScreen
import com.adwd.app.ui.screens.elder.ElderHomeScreen
import com.adwd.app.ui.screens.guardian.AlertDetailScreen
import com.adwd.app.ui.screens.guardian.AlertListScreen
import com.adwd.app.ui.screens.guardian.GuardianHomeScreen
import com.adwd.app.ui.screens.guardian.MissingReportScreen
import com.adwd.app.ui.screens.guardian.PlaceEditScreen
import com.adwd.app.ui.screens.guardian.PlacesMode
import com.adwd.app.ui.screens.guardian.PlacesScreen
import com.adwd.app.ui.screens.guardian.SettingsScreen
import com.adwd.app.ui.screens.start.GuardianLinkScreen
import com.adwd.app.ui.screens.start.LoginScreen
import com.adwd.app.ui.screens.start.OnboardingScreen
import com.adwd.app.ui.screens.start.SignupScreen
import com.adwd.app.ui.screens.start.SplashScreen
import com.adwd.app.ui.state.AdwdViewModel
import com.adwd.app.ui.state.AlertHistory

/** 화면 번호는 피그마 Screen 페이지와 같다. */
object Routes {
    const val SPLASH = "splash"            // 01
    const val LOGIN = "login"              // 02
    const val SIGNUP = "signup"            // 02-1
    const val ONBOARDING = "onboarding"    // 03
    const val LINK = "link"                // 04
    const val PLACES_SETUP = "places/setup" // 04-1 (연동 직후)
    const val G_PLACES = "guardian/places" // 04-1 (설정에서 관리)
    const val G_PLACE = "guardian/place"   // 04-2 (guardian/place/{id}, -1 = 새 장소)
    const val G_HOME = "guardian/home"     // 05
    const val G_ALERTS = "guardian/alerts" // 05-1
    const val G_DETAIL = "guardian/alert"  // 06 (guardian/alert/{id})
    const val G_MISSING = "guardian/missing" // 07
    const val G_SETTINGS = "guardian/settings" // 08
    const val G_HOME_LOC = "guardian/home-location" // 08-1
    const val ELDER = "elder"              // 09, 10, 10-2, 10-3 (경보 단계에 따라 화면이 바뀜)
    const val SIM = "sim"                  // 11
}

@Composable
fun AdwdNavHost(
    nav: NavHostController = rememberNavController(),
    vm: AdwdViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    fun goHomeOf(role: UserRole) {
        nav.navigate(if (role == UserRole.GUARDIAN) Routes.G_HOME else Routes.ELDER) {
            popUpTo(0) { inclusive = true }
        }
    }

    fun onTab(tab: GuardianTab) {
        val route = when (tab) {
            GuardianTab.HOME -> Routes.G_HOME
            GuardianTab.ALERTS -> Routes.G_ALERTS
            GuardianTab.SETTINGS -> Routes.G_SETTINGS
        }
        nav.navigate(route) {
            popUpTo(Routes.G_HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(navController = nav, startDestination = Routes.SPLASH) {
        // ── 시작 · 로그인 · 연동 ──
        composable(Routes.SPLASH) {
            SplashScreen(onFinished = {
                // 서버·파일 저장이 없어서 앱을 새로 켜면 늘 로그아웃 상태 (이미 로그인돼 있으면 바로 홈)
                if (state.userId != null) goHomeOf(state.role)
                else nav.navigate(Routes.LOGIN) { popUpTo(Routes.SPLASH) { inclusive = true } }
            })
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onLogin = vm::login,
                onLoggedIn = { firstLogin ->
                    // login() 직후라 state.role 이 아직 안 바뀌었을 수 있어서 vm.state.value 로 읽는다
                    if (firstLogin) nav.navigate(Routes.ONBOARDING) else goHomeOf(vm.state.value.role)
                },
                onSignup = { nav.navigate(Routes.SIGNUP) },
            )
        }
        composable(Routes.SIGNUP) {
            SignupScreen(
                onBack = { nav.popBackStack() },
                isIdAvailable = vm::isIdAvailable,
                onSignUp = vm::signUp,
                onDone = { nav.popBackStack() },
            )
        }
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onStart = { role ->
                vm.chooseRole(role)
                if (role == UserRole.GUARDIAN) nav.navigate(Routes.LINK) else goHomeOf(UserRole.ELDER)
            })
        }
        composable(Routes.LINK) {
            GuardianLinkScreen(
                onBack = { nav.popBackStack() },
                findElder = vm::findElder,
                onLink = vm::link,
                onLinked = { nav.navigate(Routes.PLACES_SETUP) },
            )
        }

        // ── 보호자 ──
        composable(Routes.G_HOME) {
            GuardianHomeScreen(
                level = state.level,
                reason = state.reason,
                onOpenAlert = { level ->
                    when (level) {
                        AlertLevel.EMERGENCY -> nav.navigate(Routes.G_MISSING)
                        AlertLevel.WARNING -> nav.navigate("${Routes.G_DETAIL}/0")
                        else -> onTab(GuardianTab.ALERTS)
                    }
                },
                onBell = { onTab(GuardianTab.ALERTS) },
                onTab = ::onTab,
                onOpenDemo = { nav.navigate(Routes.SIM) },
                mapContent = {
                    MapPanel(
                        MapPanelMode.HOME, state.track, Modifier.fillMaxSize(),
                        current = state.current, usualRoutes = state.usualRoutes, accent = state.level.color,
                    )
                },
                elderName = state.linkedElderId ?: DemoSeed.ELDER_ID,
            )
        }
        composable(Routes.G_ALERTS) {
            AlertListScreen(
                currentLevel = state.level,
                records = state.alertHistory.map(AlertHistory::toRecord),
                onOpen = { id -> nav.navigate("${Routes.G_DETAIL}/$id") },
                onTab = ::onTab,
            )
        }
        composable(
            "${Routes.G_DETAIL}/{id}",
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            val id = entry.arguments?.getInt("id") ?: 0
            // id 0 = 지금 울리는 경보 (보호자 홈에서 들어올 때). 엔진 기록이 없으면(데모 패널 수동 전환) 예시 화면
            val record = if (id == 0) state.openAlert else state.alertHistory.firstOrNull { it.id == id }
            val recordTrack = record?.let { if (it.isOpen) currentOuting(state.track) else it.track }
                ?: currentOuting(state.track)
            AlertDetailScreen(
                detail = record?.let(AlertHistory::toDetail) ?: FakeData.alertDetails.getValue(0),
                onBack = { nav.popBackStack() },
                onMissingReport = { nav.navigate(Routes.G_MISSING) },
                onDismiss = { vm.dismissAlert(); nav.popBackStack() },
                mapContent = { accent ->
                    MapPanel(
                        MapPanelMode.DEVIATION, recordTrack, Modifier.fillMaxSize(),
                        current = if (record == null || record.isOpen) state.current else recordTrack.lastOrNull(),
                        usualRoutes = state.usualRoutes, accent = accent,
                    )
                },
            )
        }
        composable(Routes.G_MISSING) {
            val cur = state.current
            // 최근 위치 기록: 오늘 경로에서 10분 간격으로 최근 4개
            val recent = state.track.filter { it.time.substring(15, 16) == "0" }.takeLast(4).reversed()
                .map { it.hhmm to coordLabel(it.x, it.y) }
            MissingReportScreen(
                onBack = { nav.popBackStack() },
                onResolve = { vm.dismissAlert(); nav.popBackStack() },
                lastSeenTime = cur?.hhmm ?: "-",
                lastSeenPlace = cur?.let { coordLabel(it.x, it.y) + " (모의 좌표)" } ?: "위치 기록 없음",
                recent = recent,
                mapContent = {
                    MapPanel(MapPanelMode.LAST_SEEN, currentOuting(state.track), Modifier.fillMaxSize(), current = cur)
                },
            )
        }
        composable(Routes.G_SETTINGS) {
            SettingsScreen(
                onTab = ::onTab,
                placeCount = state.places.count { !it.isHome },
                onHomeLocation = { nav.navigate(Routes.G_HOME_LOC) },
                onPlaces = { nav.navigate(Routes.G_PLACES) },
                onLogout = { vm.logout(); nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                linkedElderLabel = state.linkedElderId ?: "연결 안 됨",
                settings = state.alertSettings,
                onSettingsChange = vm::saveAlertSettings,
            )
        }

        // ── 장소 (콜드 스타트 대비) ── 04-1, 04-2, 08-1
        listOf(Routes.PLACES_SETUP to PlacesMode.SETUP, Routes.G_PLACES to PlacesMode.MANAGE).forEach { (route, mode) ->
            composable(route) {
                PlacesScreen(
                    mode = mode,
                    places = state.places,
                    onBack = { nav.popBackStack() },
                    onAdd = { nav.navigate("${Routes.G_PLACE}/-1") },
                    onEdit = { nav.navigate("${Routes.G_PLACE}/${it.id}") },
                    onRemove = { vm.removePlace(it.id) },
                    onDone = { goHomeOf(UserRole.GUARDIAN) },
                )
            }
        }
        composable(
            "${Routes.G_PLACE}/{id}",
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { entry ->
            val id = entry.arguments?.getInt("id") ?: -1
            PlaceEditScreen(
                initial = state.places.firstOrNull { it.id == id },
                homeOnly = false,
                others = state.places,
                onBack = { nav.popBackStack() },
                onSave = { vm.upsertPlace(it); nav.popBackStack() },
                onDelete = { vm.removePlace(it.id); nav.popBackStack() },
            )
        }
        composable(Routes.G_HOME_LOC) {
            PlaceEditScreen(
                initial = state.home,
                homeOnly = true,
                others = state.places,
                onBack = { nav.popBackStack() },
                onSave = { vm.upsertPlace(it); nav.popBackStack() },
                onDelete = {},
            )
        }

        // ── 어르신 ── 경보 단계가 바뀌면 이 자리에서 화면 전체가 바뀐다 (09 ↔ 10 / 10-2 / 10-3)
        composable(Routes.ELDER) {
            if (state.level == AlertLevel.NORMAL) {
                ElderHomeScreen(
                    isLinked = state.isLinked,
                    onOpenDemo = { nav.navigate(Routes.SIM) },
                    linkCode = state.myLinkCode ?: LinkCode(DemoSeed.LINK_CODE).spaced,
                )
            } else {
                ElderGuideScreen(level = state.level)
            }
        }

        // ── 데모 ──
        composable(Routes.SIM) {
            SimControlScreen(
                state = state,
                onScenario = vm::setScenario,
                onSpeed = vm::setSpeed,
                onTogglePlay = vm::togglePlay,
                onLevel = vm::forceLevel,
                onBack = { nav.popBackStack() },
            )
        }
    }
}
