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

    /**
     * 로그인된 상태에서 갈 곳: 역할·동의 전이면 03, 연결 안 된 보호자면 04, 아니면 각자 홈.
     * 로그인·가입 직후엔 state 가 아직 안 바뀌었을 수 있어서 vm.state.value 로 읽는다.
     */
    fun goAfterLogin() {
        val st = vm.state.value
        when {
            st.needsOnboarding -> nav.navigate(Routes.ONBOARDING) { popUpTo(0) { inclusive = true } }
            st.role == UserRole.GUARDIAN && !st.isLinked -> nav.navigate(Routes.LINK) { popUpTo(0) { inclusive = true } }
            else -> goHomeOf(st.role)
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
                // 로그인 상태는 기기 안에 저장됨 → 직접 로그아웃하기 전엔 앱을 다시 켜도 바로 이어서
                if (vm.state.value.userId != null) goAfterLogin()
                else nav.navigate(Routes.LOGIN) { popUpTo(Routes.SPLASH) { inclusive = true } }
            })
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onLogin = vm::login,
                // 역할 선택·동의(03)는 가입할 때 한다. 가입만 하고 03을 안 끝낸 계정만 여기서 03으로
                onLoggedIn = { goAfterLogin() },
                onSignup = { nav.navigate(Routes.SIGNUP) },
            )
        }
        composable(Routes.SIGNUP) {
            SignupScreen(
                onBack = { nav.popBackStack() },
                isIdAvailable = vm::isIdAvailable,
                onSignUp = vm::signUp,
                // 가입되면 바로 로그인된 상태 → 03 역할 선택·동의
                onDone = { nav.navigate(Routes.ONBOARDING) { popUpTo(0) { inclusive = true } } },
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
            // 실종 신고 정보: C++ MissingReportGenerator 결과 (긴급일 때). 없으면(데모 수동 전환 등) 재생 중인 기록으로 대신
            val report = state.missingReport
            val cur = report?.lastSeen ?: state.current
            val recent = (report?.recent ?: state.track.filter { it.time.substring(15, 16) == "0" }.takeLast(4).reversed())
                .map { it.hhmm to coordLabel(it.x, it.y) }
            MissingReportScreen(
                onBack = { nav.popBackStack() },
                onResolve = { vm.dismissAlert(); nav.popBackStack() },
                lastSeenTime = cur?.hhmm ?: "-",
                lastSeenPlace = cur?.let { coordLabel(it.x, it.y) + " (모의 좌표)" } ?: "위치 기록 없음",
                recent = recent,
                summary = report?.let {
                    "긴급 판단 ${it.emergencyAt.substring(11, 16)} · 외출 시작 ${it.outingStart.substring(11, 16)} (${it.outingMinutes}분째)"
                },
                reasons = report?.reasons.orEmpty(),
                copyText = report?.text,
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
                    onLogout = { vm.logout(); nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
                    simNow = state.simNow,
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
                onLogout = { vm.logout(); nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } },
            )
        }
    }
}
