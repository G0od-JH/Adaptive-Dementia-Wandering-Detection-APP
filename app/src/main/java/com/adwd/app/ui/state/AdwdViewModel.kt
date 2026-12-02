package com.adwd.app.ui.state

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adwd.app.data.AccountSession
import com.adwd.app.data.AlertSettings
import com.adwd.app.data.LoginResult
import com.adwd.app.data.Place
import com.adwd.app.data.PrefsStore
import com.adwd.app.data.SignUpResult
import com.adwd.app.data.UserRole
import com.adwd.app.engine.AlertCallback
import com.adwd.app.engine.MissingReport
import com.adwd.app.engine.WanderEngine
import com.adwd.app.sim.HOME_RADIUS_M
import com.adwd.app.sim.MockDataRepository
import com.adwd.app.sim.TrackPoint
import com.adwd.app.sim.currentOuting
import com.adwd.app.ui.model.AlertLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 화면이 경보를 받는 입구 (Observer 구독자 쪽).
 * C++ 엔진의 AlertListener → JNI → [AlertCallback] → 여기 onAlertChanged 순서로 들어온다.
 */
interface AlertUiListener {
    fun onAlertChanged(level: AlertLevel, reason: String)
}

/** 재생 속도. pointsPerSec = 1초에 넣는 모의데이터 줄 수 (1줄 = 1분) */
enum class SimSpeed(val label: String, val pointsPerSec: Int) { X1("1x", 1), X10("10x", 10), X60("60x", 60) }

/**
 * 데모 시나리오. file = assets(레포의 data/ 폴더) 안의 CSV 경로. 시나리오 설명은 data/README.md
 * 파일을 못 읽으면 샘플 1일치로 대신 재생한다.
 */
enum class SimScenario(val label: String, val file: String) {
    NORMAL_WALK("정상 산책(먼 길)", "scenario/normal_long_walk_2026-10-31.csv"),
    ROUTE_DEVIATION("경로 이탈", "scenario/route_deviation_2026-10-31.csv"),
    NIGHT_OUTING("심야 외출", "scenario/night_outing_2026-10-31.csv"),
    REPEATED_AREA("같은 구역 반복", "scenario/repetitive_loop_2026-10-31.csv"),
    /** 집에서 1km 안쪽이지만 평소 안 다니는 길. 학습 전 기준(1km)으로는 못 잡고, 학습 후 경로 이탈로 잡힘 */
    UNFAMILIAR_NEARBY("가까운 낯선 길", "scenario/unfamiliar_nearby_2026-10-31.csv"),
}

const val FALLBACK_DATA_FILE = "sample/2026-11-24.csv"

private const val TAG = "AdwdViewModel"

/** 계정·연결·장소·설정·로그인 상태를 저장하는 SharedPreferences 파일 이름 */
private const val PREFS_NAME = "adwd_data"

data class AdwdUiState(
    // 로그인·연동 (민규 데이터 모델 AccountSession에서 채움. 서버 없이 기기 안 저장)
    /** 로그인한 아이디. 로그아웃 상태면 null (앱을 다시 켜도 직접 로그아웃하기 전엔 유지) */
    val userId: String? = null,
    /** 로그인은 했지만 03 역할 선택·동의를 아직 안 했으면 true */
    val needsOnboarding: Boolean = false,
    val role: UserRole = UserRole.GUARDIAN,
    val isLinked: Boolean = false,
    /** 보호자: 연결된 어르신 아이디 */
    val linkedElderId: String? = null,
    /** 어르신: 09 홈에 보여줄 연결 코드 ("482 173") */
    val myLinkCode: String? = null,
    /** 08 설정: 단계별 알림 */
    val alertSettings: AlertSettings = AlertSettings(),
    val level: AlertLevel = AlertLevel.NORMAL,
    val reason: String = "경로 이탈",
    // 11 시뮬레이션 데모 패널
    val scenario: SimScenario = SimScenario.NORMAL_WALK,
    val speed: SimSpeed = SimSpeed.X10,
    val isPlaying: Boolean = true,
    val simDay: Int = 1,
    val simTime: String = "00:00",
    /** 시뮬레이션 시계: 재생 중인 모의데이터의 날짜·시각 (1점 = 1분). 데이터를 읽기 전에는 null → 화면은 기기 시각 */
    val simNow: java.time.LocalDateTime? = null,
    // 지도 패널: 오늘 지나온 위치 + 현재 위치 (모의데이터 좌표, m, 집 = 0,0)
    val track: List<TrackPoint> = emptyList(),
    val current: TrackPoint? = null,
    /** 지도에 깔아 둘 평소 동선 (data/normal 정상 생활의 외출들). 엔진 학습과는 별개 */
    val usualRoutes: List<List<TrackPoint>> = emptyList(),
    /** 07 실종 신고 정보 (C++ MissingReportGenerator). 3단계 긴급일 때만 있고, 위치가 들어올 때마다 최신으로 갱신 */
    val missingReport: MissingReport? = null,
    /** 데모 패널 판단 로그 (최근 것이 위). 숫자 = 경보 단계 */
    val log: List<Pair<String, Int>> = emptyList(),
    /** "C++ 엔진 · 콜드 스타트" 같은 연결 상태 표시 */
    val engineStatus: String = "",
    /** 시나리오 CSV가 없어서 샘플 1일치로 대신 재생 중이면 true */
    val usingFallbackData: Boolean = false,
    // 04-1 자주 가는 장소 (콜드 스타트 대비, 보호자가 입력). 좌표: m, 집 = 0,0
    val places: List<Place> = emptyList(),
    /** 05-1 알림 목록 / 06 경보 상세: C++ 엔진이 낸 경보 기록 (최신이 맨 앞) */
    val alertHistory: List<EngineAlert> = emptyList(),
) {
    /** 지금 울리고 있는 경보 기록 (없으면 null) */
    val openAlert: EngineAlert? get() = alertHistory.firstOrNull { it.isOpen }

    val home: Place? get() = places.firstOrNull { it.isHome }
}

class AdwdViewModel(app: Application) : AndroidViewModel(app), AlertUiListener {
    private val _state = MutableStateFlow(AdwdUiState())
    val state: StateFlow<AdwdUiState> = _state.asStateFlow()

    /** C++ 엔진이 단계를 바꿀 때 불리는 콜백 (JNI에서 호출, 재생 스레드) */
    private val engineCallback = object : AlertCallback {
        override fun onAlertChanged(from: Int, to: Int, reasons: Array<String>, x: Double, y: Double, time: String) {
            val level = AlertLevel.fromStep(to)
            val event = EngineAlertEvent(time, from, to, reasons.toList())
            // 콜백은 이 점이 화면 경로에 붙기 전에 오므로, 이 점까지 넣어서 이번 외출 경로를 만든다
            val outing = currentOuting(_state.value.track + TrackPoint(time, x, y))
            _state.update { st ->
                st.copy(
                    alertHistory = AlertHistory.add(
                        st.alertHistory, event, st.scenario.label, outing.firstOrNull()?.hhmm, outing,
                    ),
                )
            }
            // 상태 카드 문구: 정상으로 내려가면 직전 제목 유지, 올라가면 엔진 이유의 짧은 제목
            val reason = if (reasons.isEmpty() || to == 0) _state.value.reason else AlertHistory.parse(reasons.toList()).title
            this@AdwdViewModel.onAlertChanged(level, reason)
            val hhmm = time.substring(11, 16)
            addLog("$hhmm ${AlertLevel.fromStep(from).label} → ${level.label}" + (reasons.joinToString(prefix = " · ").takeIf { reasons.isNotEmpty() } ?: ""), to)
        }
    }

    private var engine: WanderEngine? = null
    private var points: List<TrackPoint> = emptyList()
    private var index = 0
    private var playJob: Job? = null

    private val mockData = MockDataRepository(app.assets)

    /**
     * 엔진 학습용 정상 생활 30일 CSV (data/normal). 처음 한 번만 읽어 두고,
     * 시나리오를 바꿔 엔진을 새로 만들 때마다 이걸로 다시 학습시킨다 (안 그러면 새 엔진은 콜드 스타트).
     */
    @Volatile private var learnDays: List<String>? = null

    /** 계정·연동·장소·설정·로그인 상태 (민규 데이터 모델). 기기 안(SharedPreferences)에 저장 */
    private val session = AccountSession.open(PrefsStore(app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)))

    init {
        _state.update { it.copy(places = session.places.all()) }
        refreshAccount()  // 저장된 로그인이 있으면 그대로 이어서
        loadUsualRoutes()
        loadScenario(_state.value.scenario)
    }

    private fun loadUsualRoutes() {
        viewModelScope.launch {
            val routes = withContext(Dispatchers.IO) {
                try {
                    mockData.usualRoutes()
                } catch (e: IOException) {
                    Log.e(TAG, "평소 동선(data/normal)을 못 읽음", e)
                    emptyList()
                } catch (e: IllegalArgumentException) {
                    Log.e(TAG, "평소 동선 CSV 형식 오류", e)
                    emptyList()
                }
            }
            _state.update { it.copy(usualRoutes = routes) }
        }
    }

    override fun onAlertChanged(level: AlertLevel, reason: String) {
        _state.update { it.copy(level = level, reason = reason) }
    }

    /** 3단계 긴급에서 보호자가 "괜찮아요"를 눌렀을 때 (보호자 수동 해제 → 엔진 resolve) */
    fun dismissAlert() {
        if (engine != null) {
            // 그 사이 시나리오를 바꿔 엔진이 새로 만들어졌을 수 있으니, 잠금 안에서 지금 엔진을 다시 읽는다
            viewModelScope.launch(Dispatchers.Default) { synchronized(this@AdwdViewModel) { engine?.resolve() } }
            _state.update { it.copy(missingReport = null) }
        } else {
            onAlertChanged(AlertLevel.NORMAL, _state.value.reason)
        }
    }

    // ── 02 로그인 · 02-1 회원가입 · 03 사용자 선택 · 04 연동 · 08 설정 (AccountSession) ──

    /** 02 "로그인". 성공하면 state에 로그인 정보를 채운다 */
    fun login(id: String, password: String): LoginResult =
        session.login(id, password).also { if (it is LoginResult.Success) refreshAccount() }

    /** 02-1 "중복 확인" */
    fun isIdAvailable(id: String): Boolean = session.accounts.isIdAvailable(id)

    /** 02-1 "가입하기": 가입되면 바로 로그인 → 03 역할 선택·동의로 */
    fun signUp(id: String, password: String, passwordConfirm: String): SignUpResult =
        session.signUpAndLogin(id, password, passwordConfirm).also { if (it is SignUpResult.Success) refreshAccount() }

    /** 03 "시작하기": 역할 + 위치정보 동의 저장 */
    fun chooseRole(role: UserRole) {
        session.chooseRole(role)
        refreshAccount()
    }

    /** 04: 입력한 코드의 어르신 아이디. 없으면 null */
    fun findElder(code: String): String? = session.findElder(code)

    /** 04 "연결하기". 성공하면 true */
    fun link(code: String): Boolean = (session.link(code) != null).also { refreshAccount() }

    fun saveAlertSettings(s: AlertSettings) {
        session.saveAlertSettings(s)
        refreshAccount()
    }

    /** 08 로그아웃: 로그인 정보만 지운다 */
    fun logout() {
        session.logout()
        refreshAccount()
    }

    private fun refreshAccount() {
        val acc = session.current
        _state.update {
            it.copy(
                userId = acc?.id,
                needsOnboarding = acc?.isFirstLogin ?: false,
                role = acc?.role ?: UserRole.GUARDIAN,
                isLinked = session.isLinked,
                linkedElderId = session.linkedElderId(),
                myLinkCode = session.myLinkCode()?.spaced,
                alertSettings = session.alertSettings(),
            )
        }
    }

    // 데모 패널 조작
    fun setScenario(s: SimScenario) {
        _state.update { it.copy(scenario = s, reason = s.label.substringBefore("(")) }
        loadScenario(s)
    }

    fun setSpeed(s: SimSpeed) = _state.update { it.copy(speed = s) }

    fun togglePlay() {
        _state.update { it.copy(isPlaying = !it.isPlaying) }
        when {
            !_state.value.isPlaying -> playJob?.cancel()
            index >= points.size -> loadScenario(_state.value.scenario)  // 하루가 끝났으면 처음부터
            else -> startPlayback()
        }
    }

    /** 데모 패널에서 단계 버튼을 직접 눌렀을 때 (발표용 수동 전환, 엔진 판단과 따로) */
    fun forceLevel(level: AlertLevel) {
        onAlertChanged(level, _state.value.reason)
        addLog("${_state.value.simTime} 수동 전환 → ${level.label}", level.step)
    }

    // ── 모의데이터 재생 → C++ 엔진 → 화면 ──

    private fun loadScenario(s: SimScenario) {
        playJob?.cancel()
        viewModelScope.launch {
            val (loaded, fallback) = withContext(Dispatchers.IO) {
                try {
                    mockData.readDay(s.file) to false
                } catch (e: IOException) {
                    Log.w(TAG, "시나리오 파일 없음: ${s.file} → 샘플로 대신 재생", e)
                    mockData.readDay(FALLBACK_DATA_FILE) to true
                }
            }
            // 새 엔진을 만들고 정상 30일로 학습 (C++ 계산이라 화면 스레드 밖에서)
            val days = withContext(Dispatchers.IO) { loadLearnDays() }
            val newEngine = withContext(Dispatchers.Default) { createLearnedEngine(days) }
            _state.update { it.copy(alertHistory = AlertHistory.closeOpen(it.alertHistory, "데모 재생을 다시 시작해서 끝남")) }
            synchronized(this@AdwdViewModel) {
                engine?.close()
                engine = newEngine
                engine?.setKnownPlaces(knownPlaces())
                points = loaded
                index = 0
            }
            val learned = if (days.isEmpty()) "" else " · 정상 ${days.size}일 학습"
            val status = engine?.let { "C++ 엔진 연결됨 · ${it.strategyName}$learned" } ?: "C++ 엔진 없음 (NDK 빌드 확인) · 지도만 재생"
            _state.update {
                it.copy(
                    level = AlertLevel.NORMAL, track = emptyList(), current = null, log = emptyList(), missingReport = null,
                    simTime = loaded.firstOrNull()?.hhmm ?: "00:00", simNow = loaded.firstOrNull()?.dateTime,
                    engineStatus = status, usingFallbackData = fallback,
                )
            }
            if (_state.value.isPlaying) startPlayback()
        }
    }

    /** 학습용 정상 30일 CSV. 한 번 읽으면 보관. 못 읽으면 빈 목록 (엔진은 콜드 스타트로 동작) */
    private fun loadLearnDays(): List<String> {
        learnDays?.let { return it }
        val days = try {
            mockData.normalDayTexts()
        } catch (e: IOException) {
            Log.e(TAG, "학습용 정상 생활 기록(data/normal)을 못 읽음 → 콜드 스타트로 동작", e)
            emptyList()
        }
        learnDays = days
        return days
    }

    /** 엔진을 만들고 정상 생활 기록으로 학습. NDK 라이브러리가 없으면 null */
    private fun createLearnedEngine(days: List<String>): WanderEngine? {
        if (!WanderEngine.isAvailable) return null
        val e = WanderEngine(engineCallback)
        if (days.isNotEmpty()) {
            try {
                val strategy = e.learn(days)
                Log.i(TAG, "정상 ${days.size}일 학습 → $strategy")
            } catch (ex: IllegalArgumentException) {
                Log.e(TAG, "학습 데이터 형식 오류 → 콜드 스타트로 동작", ex)
            }
        }
        return e
    }

    private fun startPlayback() {
        playJob?.cancel()
        playJob = viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                val (step, report) = synchronized(this@AdwdViewModel) {
                    if (index >= points.size) null else {
                        val p = points[index++]
                        val level = engine?.update(p)
                        // 긴급이면 지금까지의 외출 기록으로 실종 신고 정보 갱신 (C++ MissingReportGenerator)
                        p to (if (level == AlertLevel.EMERGENCY.step) engine?.missingReport() else null)
                    }
                } ?: break
                val prev = _state.value.current
                if (prev != null && (prev.distanceFromHome <= HOME_RADIUS_M) != (step.distanceFromHome <= HOME_RADIUS_M)) {
                    addLog(if (step.distanceFromHome > HOME_RADIUS_M) "${step.hhmm} 외출 시작" else "${step.hhmm} 귀가 · 외출 기록 초기화", 0)
                }
                _state.update { st ->
                    st.copy(track = st.track + step, current = step, simTime = step.hhmm, simNow = step.dateTime, missingReport = report)
                }
                delay(1000L / _state.value.speed.pointsPerSec)
            }
            _state.update { it.copy(isPlaying = false) }
        }
    }

    private fun addLog(line: String, level: Int) =
        _state.update { it.copy(log = (listOf(line to level) + it.log).take(30)) }

    override fun onCleared() {
        playJob?.cancel()
        synchronized(this) { engine?.close(); engine = null }
    }

    // ── 04-1 / 04-2 / 08-1 장소 관리 → PlaceRepository 저장 + C++ 엔진 setKnownPlaces ──
    // 규칙(집은 하나만, 집은 삭제 불가)은 PlaceRepository가 지킨다

    fun upsertPlace(place: Place) {
        session.places.upsert(place)
        placesChanged()
    }

    fun removePlace(id: Int) {
        if (session.places.remove(id)) placesChanged()
    }

    private fun placesChanged() {
        _state.update { it.copy(places = session.places.all()) }
        val known = knownPlaces()  // 저장소는 화면 스레드에서만 읽는다
        viewModelScope.launch(Dispatchers.Default) { synchronized(this@AdwdViewModel) { engine?.setKnownPlaces(known) } }
    }

    /**
     * C++ 엔진에 넘길 등록 장소 (AlertEngine::setKnownPlaces). 집은 엔진에서 늘 원점(0,0)이라 뺀다.
     * 엔진을 새로 만들 때와 장소가 바뀔 때 넘긴다.
     */
    private fun knownPlaces() = session.places.all().filterNot { it.isHome }.map { it.toKnownPlace() }
}
