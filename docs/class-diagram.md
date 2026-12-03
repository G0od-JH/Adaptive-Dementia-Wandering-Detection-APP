# 클래스 다이어그램 (12/3 기준 main, PR #1~#11, 민규)

> 구조: 판단은 **C++ 엔진**(레포 루트 `src/`, namespace `wander`), 화면은 **Kotlin 안드로이드 앱**(`app/`). 둘은 **JNI**로 연결.
> 그림 1 = C++ 엔진, 그림 2 = JNI 다리 + Kotlin 앱. 노션에 붙일 땐 `/code` 블록 언어를 **Mermaid**로.
> `<<abstract>>` = 순수 가상 함수(`= 0`)가 있는 C++ 클래스, `<<interface>>` = Kotlin 인터페이스.
> 코드가 바뀌면 이 문서도 같이 고쳐야 함 (헤더·인터페이스 바꾸면 민규에게 알려주기).

## 그림 1. C++ 판단 엔진 (`src/`)

```mermaid
classDiagram
direction LR

%% ===== 기본 데이터 (src/model, 민규) =====
class SimTime {
  -int64 secs_
  +of(y, mo, d, h, mi, s) SimTime$
  +parse(string) SimTime$
  +hour() int
  +plus(Seconds) SimTime
  +toString() string
}
class LocationPoint {
  -SimTime time_
  -double x_
  -double y_
  +distanceTo(LocationPoint) double
  +distanceFromHome() double
  +hour() int
  +fromCsv(string) LocationPoint$
  +toCsv() string
}
class Trajectory {
  -vector~LocationPoint~ points_
  +add(LocationPoint)
  +clear()
  +latest() optional~LocationPoint~
  +since(SimTime) Trajectory
  +duration() Seconds
  +totalDistance() double
}
class AlertLevel {
  <<enumeration>>
  Normal
  Caution
  Warning
  Emergency
}
LocationPoint *-- SimTime
Trajectory "1" *-- "*" LocationPoint

%% ===== 패턴 학습 (코드B) =====
class PatternProfile {
  -int learnedDays_
  -unordered_set~CellKey~ usualCells_
  -array~bool,24~ usualOutingHours_
  -Seconds typicalOutingDuration_
  -vector~KnownPlace~ knownPlaces_
  +coldStart() PatternProfile$
  +withKnownPlaces(vector~KnownPlace~) PatternProfile
  +distanceToNearestKnownPlace(LocationPoint) double
  +isReliable() bool
  +isUsualOutingHour(int) bool
  +distanceToUsualRoute(LocationPoint) double
  +cellKey(double, double) CellKey$
}
class KnownPlace {
  <<struct>>
  +string name
  +double x
  +double y
}
PatternProfile o-- KnownPlace
class PatternLearner {
  <<abstract>>
  +learn(vector~Trajectory~) PatternProfile*
}
class FrequencyPatternLearner {
  +learn(vector~Trajectory~) PatternProfile
  +learnFromCsv(vector~string~) PatternProfile
}
PatternLearner <|-- FrequencyPatternLearner
PatternLearner ..> PatternProfile : creates

%% ===== 규칙: 상속·다형성 (코드B) =====
class Rule {
  <<abstract>>
  -string name_
  +evaluate(Trajectory, PatternProfile) RuleResult*
  #ok() RuleResult
  #abnormal(string) RuleResult
}
class RuleResult {
  <<struct>>
  +string ruleName
  +bool abnormal
  +string reason
}
class RouteDeviationRule
class UnusualTimeRule
class RepetitiveLoopRule
class LongOutingRule
class HomeRadiusRule
Rule <|-- RouteDeviationRule
Rule <|-- UnusualTimeRule
Rule <|-- RepetitiveLoopRule
Rule <|-- LongOutingRule
Rule <|-- HomeRadiusRule
Rule ..> RuleResult : returns

%% ===== Strategy: 콜드 스타트 전환 (코드B) =====
class DetectionStrategy {
  <<abstract>>
  -vector~unique_ptr~Rule~~ rules_
  +name() string*
  +evaluate(Trajectory, PatternProfile) vector~RuleResult~
  +forProfile(PatternProfile) unique_ptr~DetectionStrategy~$
  #addRule(unique_ptr~Rule~)
}
class ColdStartStrategy
class LearnedPatternStrategy
DetectionStrategy <|-- ColdStartStrategy
DetectionStrategy <|-- LearnedPatternStrategy
DetectionStrategy "1" *-- "*" Rule

%% ===== State: 경보 단계 (코드B) =====
class AlertState {
  <<abstract>>
  +level() AlertLevel*
  +next(bool abnormal, Seconds abnormalFor) unique_ptr~AlertState~*
}
class NormalState
class CautionState
class WarningState
class EmergencyState
AlertState <|-- NormalState
AlertState <|-- CautionState
AlertState <|-- WarningState
AlertState <|-- EmergencyState

%% ===== 엔진 + Observer (코드B) =====
class AlertEngine {
  -PatternProfile profile_
  -unique_ptr~DetectionStrategy~ strategy_
  -unique_ptr~AlertState~ state_
  -Trajectory outing_
  -optional~SimTime~ abnormalSince_
  -vector~KnownPlace~ knownPlaces_
  -optional~SimTime~ mutedUntil_
  -vector~AlertListener*~ listeners_
  +update(LocationPoint) Judgement
  +resolve(LocationPoint)
  +isMuted(SimTime) bool
  +setKnownPlaces(vector~KnownPlace~)
  +setProfile(PatternProfile)
  +setStrategy(unique_ptr~DetectionStrategy~)
  +addListener(AlertListener*)
  +removeListener(AlertListener*)
  +currentOuting() Trajectory
}
class Judgement {
  <<struct>>
  +AlertLevel level
  +vector~RuleResult~ results
  +bool muted
  +isAbnormal() bool
  +reasons() vector~string~
}
class AlertListener {
  <<abstract>>
  +onAlertChanged(AlertEvent)*
}
class AlertEvent {
  <<struct>>
  +SimTime time
  +AlertLevel from
  +AlertLevel to
  +vector~string~ reasons
  +LocationPoint location
}
AlertEngine *-- PatternProfile
AlertEngine *-- DetectionStrategy
AlertEngine *-- AlertState
AlertEngine *-- Trajectory
AlertEngine "1" o-- "*" AlertListener
AlertEngine ..> Judgement : returns
AlertEngine ..> AlertEvent : fires
AlertListener ..> AlertEvent

%% ===== 실종 신고 정보 (src/sim/, 금진) =====
class MissingReportGenerator {
  -optional~SimTime~ emergencyAt_
  -vector~string~ reasons_
  +onAlertChanged(AlertEvent)
  +isActive() bool
  +build(Trajectory) optional~MissingReport~
}
class MissingReport {
  <<struct>>
  +SimTime emergencyAt
  +vector~string~ reasons
  +SimTime outingStart
  +LocationPoint lastSeen
  +vector~LocationPoint~ recent
  +double walkedM
  +outingDuration() Seconds
  +toText() string
}
AlertListener <|-- MissingReportGenerator
MissingReportGenerator ..> MissingReport : creates
MissingReportGenerator ..> Trajectory : 이번 외출 기록
```

## 그림 2. JNI 다리 + Kotlin 앱 (`app/`)

```mermaid
classDiagram
direction LR

%% ===== C++ 엔진 쪽 (자세한 건 그림 1) =====
class AlertEngine {
  <<C++>>
  +update(LocationPoint) Judgement
  +resolve(LocationPoint)
  +setKnownPlaces(vector~KnownPlace~)
  +addListener(AlertListener*)
}
class AlertListener {
  <<C++ abstract>>
  +onAlertChanged(AlertEvent)*
}

%% ===== JNI 다리 (app/src/main/cpp/wander_jni.cpp, 지후) =====
class JniAlertListener {
  <<C++ JNI>>
  -jobject callback_
  -jmethodID method_
  +onAlertChanged(AlertEvent)
}
class MissingReportGenerator {
  <<C++>>
  +build(Trajectory) optional~MissingReport~
}
class Session {
  <<C++ JNI>>
  +AlertEngine engine
  +MissingReportGenerator report
  +JniAlertListener listener
  +optional~LocationPoint~ last
  +vector~string~ lastReasons
}
AlertListener <|-- JniAlertListener
AlertListener <|-- MissingReportGenerator
Session *-- AlertEngine
Session *-- MissingReportGenerator
Session *-- JniAlertListener

%% ===== Kotlin 엔진 창구 (engine/, 지후) =====
class WanderEngine {
  <<Kotlin>>
  -handle: Long
  +update(TrackPoint) Int
  +resolve()
  +setKnownPlaces(List~KnownPlace~)
  +learn(List~String~) String
  +missingReport() MissingReport?
  +lastReasons() List~String~
  +strategyName: String
  +level: Int
  +close()
}
class AlertCallback {
  <<Kotlin fun interface>>
  +onAlertChanged(from, to, reasons, x, y, time)
}
class KnownPlace {
  <<Kotlin data class>>
  +name: String
  +x: Double
  +y: Double
}
WanderEngine ..> Session : JNI handle
JniAlertListener ..> AlertCallback : JNI 호출
WanderEngine ..> KnownPlace

%% ===== 모의데이터 · 지도 (sim/, components/, 금진) =====
class TrackPoint {
  <<Kotlin data class>>
  +time: String
  +x: Double
  +y: Double
  +minuteOfDay: Int
  +hhmm: String
  +dateTime: LocalDateTime
  +distanceFromHome: Double
  +toCsvLine() String
}
class MissingReport {
  <<Kotlin data class>>
  +text: String
  +emergencyAt: String
  +outingStart: String
  +reasons: List~String~
  +recent: List~TrackPoint~
  +lastSeen: TrackPoint
  +outingMinutes: Int
}
WanderEngine ..> MissingReport : JNI 결과
MissingReport *-- TrackPoint
class MockTrackParser {
  <<Kotlin object>>
  +parse(lines) List~TrackPoint~
  +parseLine(line) TrackPoint
}
class MockDataRepository {
  <<Kotlin>>
  +readDay(path) List~TrackPoint~
  +normalDays() List~List~TrackPoint~~
  +normalDayTexts() List~String~
  +usualRoutes(days) List~List~TrackPoint~~
}
class MockLandmarks {
  <<Kotlin object>>
  +park: Landmark
  +seniorCenter: Landmark
  +mart: Landmark
}
class MapPanel {
  <<Kotlin Composable>>
  +MapPanel(mode, track, current, usualRoutes, accent)
}
class MapViewport {
  <<Kotlin>>
  +sx(x) Float
  +sy(y) Float
  +fit(...) MapViewport$
}
MockDataRepository ..> MockTrackParser
MockTrackParser ..> TrackPoint : creates
MapPanel ..> MapViewport
MapPanel ..> TrackPoint
MapPanel ..> MockLandmarks

%% ===== 화면 상태 (ui/state, 지후) =====
class AdwdViewModel {
  <<Kotlin>>
  -engine: WanderEngine?
  -session: AccountSession
  +state: StateFlow~AdwdUiState~
  +login(id, pw) LoginResult
  +signUp(id, pw, pw2) SignUpResult
  +chooseRole(UserRole)
  +link(code) Boolean
  +logout()
  +upsertPlace(Place)
  +removePlace(id)
  +setScenario(SimScenario)
  +togglePlay()
  +dismissAlert()
}
class AdwdUiState {
  <<Kotlin data class>>
  +userId: String?
  +needsOnboarding: Boolean
  +role: UserRole
  +isLinked: Boolean
  +level: AlertLevel
  +track: List~TrackPoint~
  +places: List~Place~
  +alertSettings: AlertSettings
  +alertHistory: List~EngineAlert~
  +missingReport: MissingReport?
  +simNow: LocalDateTime?
}
class EngineAlert {
  <<Kotlin data class>>
  +id: Int
  +events: List~EngineAlertEvent~
  +track: List~TrackPoint~
  +isOpen: Boolean
  +level: AlertLevel
}
class EngineAlertEvent {
  <<Kotlin data class>>
  +time: String
  +from: Int
  +to: Int
  +reasons: List~String~
}
class AlertHistory {
  <<Kotlin object>>
  +add(list, event, ...) List~EngineAlert~
  +toRecord(EngineAlert) AlertRecord
  +toDetail(EngineAlert) AlertDetail
  +parse(reasons) Parsed
}
AdwdUiState o-- EngineAlert
EngineAlert *-- EngineAlertEvent
AlertHistory ..> EngineAlert
AdwdViewModel ..> AlertHistory : 엔진 콜백마다 기록
class Screens {
  <<Kotlin Compose 화면 14개>>
}
AdwdViewModel *-- WanderEngine
AdwdViewModel *-- AlertCallback : engineCallback
AdwdViewModel *-- AccountSession
AdwdViewModel ..> MockDataRepository : data/*.csv 재생
AdwdViewModel ..> AdwdUiState
Screens ..> AdwdViewModel
Screens ..> MapPanel

%% ===== 데이터 모델 (data/, 민규) =====
class AccountSession {
  <<Kotlin>>
  +current: UserAccount?
  +login(id, pw) LoginResult
  +signUpAndLogin(id, pw, pw2) SignUpResult
  +logout()
  +chooseRole(UserRole) UserAccount
  +myLinkCode() LinkCode?
  +linkedElderId() String?
  +findElder(code) String?
  +link(code) Link?
  +alertSettings() AlertSettings
  +open(KeyValueStore)$ AccountSession
}
class UserAccount {
  <<Kotlin>>
  +id: String
  -passwordHash: String
  +role: UserRole?
  +locationAgreedAt: LocalDateTime?
  +isFirstLogin: Boolean
  +checkPassword(raw) Boolean
}
class UserRole {
  <<enumeration>>
  GUARDIAN
  ELDER
}
class Place {
  <<Kotlin data class>>
  +id: Int
  +name: String
  +type: PlaceType
  +x: Double
  +y: Double
  +visitTimes: Set~VisitTime~
  +radiusM: Double
  +isHome: Boolean
  +contains(px, py) Boolean
  +isUsualVisitHour(hour) Boolean
  +toKnownPlace() KnownPlace
}
class PlaceType {
  <<enumeration>>
  HOME
  SENIOR_CENTER
  HOSPITAL
  MARKET
  PARK
  ETC
}
class VisitTime {
  <<enumeration>>
  MORNING
  AFTERNOON
  EVENING
}
class LinkCode {
  <<Kotlin value class>>
  +value: String
  +spaced: String
  +parse(s)$ LinkCode?
}
class Link {
  <<Kotlin data class>>
  +elderId: String
  +guardianId: String
  +linkedAt: LocalDateTime
}
class AlertSettings {
  <<Kotlin data class>>
  +notifyCaution: Boolean
  +notifyWarning: Boolean
  +notifyEmergency: Boolean
}
class AccountRepository {
  <<interface>>
  +isIdAvailable(id) Boolean
  +signUp(id, pw, pw2) SignUpResult
  +login(id, pw) UserAccount?
  +chooseRole(id, role, at) UserAccount
}
class LinkRepository {
  <<interface>>
  +codeFor(elderId) LinkCode
  +findElderId(code) String?
  +link(code, guardianId, at) Link
  +linkOfGuardian(guardianId) Link?
  +guardiansOf(elderId) List~Link~
}
class PlaceRepository {
  <<interface>>
  +all() List~Place~
  +home() Place?
  +upsert(place) Place
  +remove(id) Boolean
}
class SettingsRepository {
  <<interface>>
  +alertSettings(guardianId) AlertSettings
  +saveAlertSettings(guardianId, s)
}
class SignUpResult {
  <<sealed class>>
}
class LoginResult {
  <<sealed class>>
}
class LocalAccountRepository
class LocalLinkRepository
class LocalPlaceRepository
class LocalSettingsRepository
class KeyValueStore {
  <<interface>>
  +get(key) String?
  +put(key, value)
}
class PrefsStore {
  <<Kotlin>>
  -prefs: SharedPreferences
}
class MemoryStore {
  <<Kotlin 테스트용>>
}
AccountRepository <|.. LocalAccountRepository
LinkRepository <|.. LocalLinkRepository
PlaceRepository <|.. LocalPlaceRepository
SettingsRepository <|.. LocalSettingsRepository
KeyValueStore <|.. PrefsStore
KeyValueStore <|.. MemoryStore
LocalAccountRepository ..> KeyValueStore
LocalLinkRepository ..> KeyValueStore
LocalPlaceRepository ..> KeyValueStore
LocalSettingsRepository ..> KeyValueStore
AccountSession ..> KeyValueStore : 로그인 유지
AccountSession o-- AccountRepository
AccountSession o-- LinkRepository
AccountSession o-- PlaceRepository
AccountSession o-- SettingsRepository
AccountSession ..> LoginResult
AccountRepository ..> SignUpResult
AccountRepository ..> UserAccount
UserAccount --> UserRole
LinkRepository ..> Link
Link ..> LinkCode
PlaceRepository ..> Place
Place --> PlaceType
Place --> VisitTime
Place ..> KnownPlace : toKnownPlace()
SettingsRepository ..> AlertSettings
```

## 소유 관계

| 누가 | 무엇을 | 방법 |
|---|---|---|
| AlertEngine | 현재 Strategy, 현재 State | `unique_ptr` (교체하면 이전 것 자동 해제) |
| DetectionStrategy | 규칙들 | `vector<unique_ptr<Rule>>` |
| AlertEngine | 리스너 | `AlertListener*` **소유 X** → 리스너가 먼저 사라지면 `removeListener` 먼저 (JNI `nativeDestroy`가 지킴) |
| AlertEngine | 등록 장소 | `vector<KnownPlace>` 값으로 보관, `setProfile` 때 새 프로필에 다시 붙임 |
| JNI Session | AlertEngine, JniAlertListener, MissingReportGenerator | 값으로 가짐. 리스너 둘 다 엔진에 등록. Kotlin `WanderEngine`은 Session 주소(`handle`)만 들고 `close()`에서 지움 |
| AdwdViewModel | WanderEngine, AccountSession | 시나리오 바꿀 때마다 엔진 새로 만들고 정상 30일로 학습(`learn`), 등록 장소 다시 넘김 |
| AccountSession | 저장소 4개 | 인터페이스로만 앎. 지금은 `Local…` 구현 + `PrefsStore`(기기 안 SharedPreferences) |
| 그 외 (LocationPoint, Trajectory, PatternProfile, 결과 struct, Kotlin data class) | | 값으로 복사 / `const&`로 전달 / 불변 |

## 폴더 / 담당

| 폴더 | 클래스 | 담당 |
|---|---|---|
| `src/model` | SimTime, LocationPoint, Trajectory, AlertLevel | 민규 |
| `src/config` | Thresholds.h (판단 수치) | 건영 확정 |
| `src/pattern` | PatternProfile, KnownPlace, PatternLearner, FrequencyPatternLearner | 인터페이스 민규, 학습기 건영 |
| `src/rule` | Rule + 규칙 5개 | 뼈대 민규, 구현 건영 |
| `src/strategy` | DetectionStrategy, ColdStart / LearnedPattern | 민규 → 규칙 구성 건영 |
| `src/alert` | AlertState 4개, AlertEngine, AlertListener, AlertEvent, Judgement | 초안 민규 → 건영 (보호자 해제 `resolve`) |
| `src/sim` | MissingReportGenerator, MissingReport (실종 신고 정보) | 금진 |
| `app/src/main/cpp` | wander_jni.cpp (Session, JniAlertListener) | 지후 (`setKnownPlaces` 다리는 민규) |
| `app/.../engine` | WanderEngine, AlertCallback, KnownPlace, MissingReport | 지후 (`learn` 건영, `MissingReport` 금진) |
| `app/.../sim`, `ui/components/MapPanel` | TrackPoint, MockTrackParser, MockDataRepository, MockLandmarks, MapPanel, MapViewport | 금진 |
| `app/.../data` | AccountSession, UserAccount, Place, LinkCode, AlertSettings, 저장소 4개 | 민규 |
| `app/.../ui` | AdwdViewModel, Compose 화면 14개(피그마 19프레임), AlertHistory, PlaceUi(장소 아이콘·지도 좌표) | 지후 (PlaceUi 민규) |
| `data/`, `tools/gen_mock.py` | 모의데이터 CSV (정상 30일 + 시나리오 5종) | 금진 |

## 패턴 대응 (보고서·발표용)

| 패턴 | 어디 | 왜 |
|---|---|---|
| 상속·다형성 | `Rule` ← 규칙 5개 (`virtual evaluate`) | 새 규칙을 추가해도 엔진 코드는 안 바뀜 |
| Strategy | `DetectionStrategy` ← ColdStart / LearnedPattern | 학습 7일 미만이면 집·등록 장소 1km + 심야 + 반복 배회, 이후 학습 기준으로 자동 전환 |
| State | `AlertState` ← 4단계 | 단계별 전이 규칙을 각 클래스가 가짐 (if문 덩어리 제거) |
| Observer | `AlertEngine` → `AlertListener` ← `JniAlertListener` → Kotlin `AlertCallback`, ← `MissingReportGenerator` | 엔진은 화면도 신고 정보도 모름. 구독자만 늘리면 기능 추가 (실종 신고 정보를 넣을 때 엔진 코드 0줄 수정) |
| 인터페이스 분리 | `AccountRepository` 등 ← `Local…`, `KeyValueStore` ← `PrefsStore` / `MemoryStore` | 화면은 저장 방식을 모름. 테스트는 메모리, 앱은 기기 저장, 나중에 서버 저장으로 바꿔도 화면 코드는 그대로 |
| 캡슐화·불변 | `UserAccount.passwordHash`(private), `LocationPoint`·`PatternProfile`·Kotlin data class | 비밀번호 원문 없음, 값이 생긴 뒤 안 바뀜 |

## 경보 단계 전이

| 현재 | 조건 | 다음 | 대응 |
|---|---|---|---|
| 정상 | 이상 규칙 1개 이상 | 주의 | 어르신 화면 큰 글씨 귀가 안내 |
| 주의 | 최초 이상부터 10분 지속 | 경고 | 보호자 알림 |
| 경고 | 최초 이상부터 30분 지속 | 긴급 | 실종 신고 정보 화면 |
| 주의·경고 | 정상 복귀 | 정상 | 자동 해제 |
| 긴급 | 보호자 해제(`resolve`)만 | 정상 | 집에 와도 자동 해제 X |

경보 끄기: 보호자 해제 `resolve` 하나만 (긴급은 이것만 가능). 해제 후 30분은 다시 안 울림(`Judgement.muted = true`), 그 전에 집 50m 안에 들어오면 바로 다시 감시. (어르신 "괜찮아요"·"알고 있는 외출"은 앱에서 안 써서 12/2 삭제, 건영)
앱 연결 현황: `resolve`, `setKnownPlaces`, 학습(`learn` → `FrequencyPatternLearner::learnFromCsv` → `setProfile`) 모두 JNI 연결됨.

## 범위 (12/1 팀 결정)

- 서버를 띄우지 않는다. 계정·연결·장소·설정·로그인 상태는 기기 안(SharedPreferences)에 저장 → 앱을 껐다 켜도 남고, 직접 로그아웃하기 전엔 로그인 유지. 어르신·보호자 계정은 같은 기기 안에서 연결.
- 실제 서비스라면 Firebase 같은 서버로 어르신 폰 GPS → 보호자 폰 푸시 알림. `AccountRepository` 등 인터페이스만 새로 구현하면 됨 (확장 가능성).
