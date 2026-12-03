# ADWD · Adaptive Dementia Wandering Detection

객체지향프로그래밍 4차 팀 프로젝트 · Android 기반 치매 배회 감지 프로토타입.

## 프로젝트 개요 및 주요 기능

ADWD는 치매 어르신의 평소 이동 경로와 외출 시간대를 활용하여 이상 행동을 감지하고, 어르신과 보호자에게 단계별 대응 정보를 제공하는 프로토타입입니다. 고정된 거리 기준만 사용하는 방식과 달리 개인별 이동 패턴을 활용하는 것을 목표로 합니다.

- C++ 엔진의 정상 생활 기록 기반 패턴 학습 및 이상 행동 판단
- 경로 이탈, 비정상 시간대 외출, 반복 이동 등의 판단 규칙
- 어르신 귀가 안내, 보호자 경보, 실종 신고용 정보 제공 화면
- 모의 위치 데이터 기반 시뮬레이션

| 단계 | 대응 목적 |
|---|---|
| 0 정상 | 정상 모니터링 |
| 1 주의 | 어르신 귀가 안내 |
| 2 경고 | 보호자 경보 및 상세 정보 제공 |
| 3 긴급 | 실종 신고에 활용할 정보 제공 및 경보 해제 기능 |

## 객체지향 설계

| 설계 | 관련 클래스 | 역할 |
|---|---|---|
| 상속·다형성 | `Rule`, `RouteDeviationRule`, `UnusualTimeRule`, `RepetitiveLoopRule` | 공통 규칙 인터페이스를 통해 서로 다른 이상 행동 판단 규칙을 적용 |
| Strategy | `DetectionStrategy`, `ColdStartStrategy`, `LearnedPatternStrategy` | 학습 여부에 따라 판단 전략을 구분 |
| State | `AlertState`, `AlertStates.h` | 경보 단계별 상태 전이 처리 |
| Observer | `AlertListener`, `AlertEngine` | 경보 상태 변경을 구독자에게 전달 |
| 패턴 학습 | `PatternLearner`, `FrequencyPatternLearner`, `PatternProfile` | 정상 이동 기록으로 개인별 패턴 프로필 구성 |

## 실행 방법

0. **프로젝트 폴더는 영어로만 된 경로에 두세요** (예: `D:\dev\Adaptive-Dementia-Wandering-Detection-APP`). 경로에 한글이 있으면 윈도우에서 `Your project path contains non-ASCII characters` 에러로 빌드가 멈춥니다.
1. Android Studio에서 이 폴더를 엽니다 (File → Open).
2. Gradle 동기화가 끝나면 `app`을 에뮬레이터나 기기에서 실행합니다.
   - JDK 17, minSdk 26 (Android 8.0), compileSdk 35
   - 프로젝트에 설정된 AGP 8.7.3, Gradle 8.11.1, Kotlin 2.0.21을 기준으로 실행합니다. 제출용 실행 환경의 재현성을 위해 별도 업데이트 없이 먼저 빌드하세요.
   - **처음 한 번 NDK 설치 필요** (C++ 엔진을 같이 빌드하기 때문): Settings → Languages & Frameworks → Android SDK → SDK Tools 탭 → **NDK (Side by side)** 와 **CMake 3.22.1** 체크 → Apply. 설치 안 하고 Sync하면 "NDK not configured" 같은 에러가 납니다.
   - `Incompatible Gradle JVM version` 에러가 나면: Settings → Build, Execution, Deployment → Build Tools → Gradle → **Gradle JDK를 21(또는 17)** 으로 바꾸고 다시 Sync. (Gradle 8.11은 JDK 25에서 못 돈다)

### 데모 계정

| 항목 | 값 |
|---|---|
| 보호자 계정 | `guardian01` |
| 어르신 계정 | `elder_kim` |
| 데모 비밀번호 | `1234` |
| 연결 코드 | `482173` |

## 사용자 인터페이스

- Kotlin + Jetpack Compose 기반 화면 14개(피그마 프레임 19개) 및 화면 이동
- Figma 디자인 시스템을 기반으로 색상 및 타이포그래피를 구성합니다.
- 일부 화면은 모의 표시 데이터(`ui/model/FakeData.kt`)를 사용하며, 위치 시뮬레이션은 CSV 데이터를 재생합니다.

### 시뮬레이션 실행 방법

- 보호자 홈(05)에서 왼쪽 위 어르신 아바타를 **길게 누르기**
- 어르신 홈(09)에서 시각 글자를 **길게 누르기**

데모 패널에서 시나리오를 선택하고 CSV를 재생하면 판단 로그와 경보 단계 변화를 확인할 수 있습니다. 재생 속도는 1x/10x/60x입니다.

데모 패널에서 경보 단계를 수동으로 선택하면, 어르신 화면이 09 → 10 / 10-2 / 10-3으로 바뀌고 보호자 홈 상태 카드도 같이 바뀝니다.

## 시스템 아키텍처 및 C++ 엔진 연동 (JNI)

자동 이상 판단은 저장소 루트의 C++ 엔진(`src/`)이 담당하며, Android 앱은 JNI를 통해 결과를 받아 화면에 반영합니다. 엔진 소스는 앱과 독립적으로 관리합니다.

```
data/scenario/*.csv (모의 위치 데이터, 설명은 data/README.md)
  → AdwdViewModel: 1줄씩 재생 (데모 패널의 1x/10x/60x)
  → WanderEngine.kt → JNI(app/src/main/cpp/wander_jni.cpp) → wander::AlertEngine::update()
  → 단계가 바뀌면 C++ AlertListener(Observer) → Kotlin AlertCallback → 화면 단계 전환
```

- 앱 빌드 때 `app/src/main/cpp/CMakeLists.txt`가 루트 `src/`의 엔진 소스를 그대로 같이 컴파일합니다. 엔진에 `.cpp`를 새로 추가해도 앱 쪽은 고칠 필요 없습니다.
- `data/` 폴더는 앱 assets로 그대로 들어갑니다 (`app/build.gradle.kts`). 데모 시나리오 경로는 `ui/state/AdwdViewModel.kt`의 `SimScenario` (`scenario/...csv`)이고, 파일을 못 읽으면 `sample/2026-11-24.csv`로 대신 재생합니다. 폴더 구조와 시나리오별 경보 시각은 `data/README.md`.
- 지도는 이 좌표(m, 집 = 0,0, 위쪽 = 북쪽)로 그립니다 (`components/MapPanel.kt`). 경로는 엔진에 넣은 것과 같은 `state.track`, 바탕의 평소 동선은 `data/normal/` 정상 생활 기록.
- 3단계 긴급의 "괜찮아요"(보호자) → `AlertEngine::resolve()`.
- 판단 규칙은 `src/rule/`에서 관리합니다. Android 앱은 엔진 초기화 시 `data/normal/`의 정상 생활 30일 기록을 `WanderEngine.learn()`으로 학습합니다. 학습 데이터가 없거나 읽기·형식 오류가 발생하면 콜드 스타트로 동작합니다.

## 데모 시나리오

모의 데이터는 `data/normal/`의 정상 생활 30일 기록과 `data/scenario/`의 다섯 가지 시나리오로 구성됩니다. 상세 데이터 형식과 엔진 검증 결과는 [모의 위치 데이터 설명](data/README.md)을 참고하세요.

| 시나리오 | 시연 목표 |
|---|---|
| 정상 산책(먼 길) | 익숙한 경로의 장거리 이동에서 정상 상태 유지 |
| 경로 이탈 | 이상 행동 감지 및 단계별 경보 |
| 심야 외출 | 비정상 시간대 외출 감지 |
| 같은 구역 반복 | 반복 이동 감지 |
| 가까운 낯선 길 | 집에서 1km 이내라도 평소 경로에서 벗어난 행동 감지 |

학습 전에는 집 기준 거리, 고정 심야 시간대, 반복 이동 규칙을 적용하고, 학습 후에는 개인별 경로 이탈, 비정상 외출 시간대, 반복 이동, 긴 외출 규칙을 적용합니다.

아래는 `data/README.md`에 기록된 C++ 엔진 검증 결과입니다. Android 앱의 실제 실행 결과와는 구분합니다.

| 시나리오 | 학습 전 | 학습 후 |
|---|---|---|
| 정상 산책(먼 길) | 경보 없음 | 경보 없음 |
| 경로 이탈 | 주의 07:33 | 주의 07:31 |
| 심야 외출 | 주의 02:11 | 주의 02:11 |
| 같은 구역 반복 | 주의 10:53 | 주의 10:53 |
| 가까운 낯선 길 | 경보 없음 | 주의 10:29 |

특히 가까운 낯선 길은 고정 거리 기준만으로 감지하기 어려운 행동을 개인별 이동 패턴 학습으로 감지하는 사례입니다.

수동 경보 단계 선택은 화면 확인용이며, 자동 감지 시연은 CSV 재생과 판단 로그를 통해 확인합니다.

## 폴더 구조

```
app/src/main/cpp/   CMakeLists.txt, wander_jni.cpp (C++ 엔진 ↔ Kotlin 다리)
app/src/main/java/com/adwd/app/
├─ MainActivity.kt
├─ engine/          WanderEngine (JNI 창구), KnownPlace
├─ sim/             TrackPoint (CSV 한 줄), MockDataRepository, MockLandmarks
├─ data/            계정·연동·장소·설정 모델 + 저장소 (AccountSession, Place, LinkCode …)
└─ ui/
   ├─ theme/        AdwdColors, AdwdType(Pretendard), AdwdTheme
   ├─ components/   아이콘, 로고, 버튼, 경보 배지, 탭바, 입력칸, 모의 지도
   ├─ model/        AlertLevel(경보 단계 표시용), PlaceUi(장소 아이콘·지도 좌표), FakeData
   ├─ state/        AdwdViewModel (화면 상태, 경보 수신 입구)
   ├─ navigation/   AdwdNavHost (화면 이동)
   └─ screens/
      ├─ start/     01 스플래시, 02 로그인, 02-1 회원가입, 03 사용자 선택·동의, 04 어르신 연동
      ├─ guardian/  04-1 자주 가는 장소, 04-2 장소 추가·수정, 05 보호자 홈, 05-1 알림 목록,
      │             06 경보 상세(2단계) / 06-1 경보 상세(1단계), 07 실종 신고 정보, 08 설정, 08-1 어르신 집 위치
      ├─ elder/     09 어르신 홈, 10·10-2·10-3 귀가 안내(한 화면이 단계별로 바뀜)
      └─ demo/      11 시뮬레이션 데모 패널
```

## 구현 및 연동 현황

다음 표는 제출용 소스의 구현 및 연동 현황입니다.

| 기능 | 관련 파일 | 연동 현황 및 개선 사항 |
|---|---|---|
| 경보 판단 → 화면 | `src/rule/*.cpp` | JNI 경보 연동 완료; 규칙 변경은 앱에 반영 |
| 판단 이유 | `ui/state/AlertHistory.kt` | **완료.** 엔진 경보 이벤트를 기록으로 쌓아 05-1 알림 목록·06 경보 상세에 실제 판단 이유·시간순 기록을 표시 |
| 초기 장소 기반 판단 | `data/Place.kt`, `AdwdViewModel` | **완료.** 보호자가 넣은 장소(집 제외)를 `WanderEngine.setKnownPlaces` → `AlertEngine::setKnownPlaces`로 넘김 |
| 장소 모델 | `data/Place.kt`, `data/PlaceRepository.kt` | **완료.** 좌표는 엔진과 같은 미터(집 = 0,0). 지도 비율 변환은 `ui/model/PlaceUi.kt` |
| 모의 위치 데이터 | `data/` | **완료.** 정상 30일 + 시나리오 5종 (`data/README.md`). 앱은 엔진을 만들 때마다 정상 30일로 학습 (`WanderEngine.learn`). "가까운 낯선 길"은 학습 후에만 잡힘 |
| 실종 신고 정보 | `src/sim/MissingReportGenerator`, `engine/MissingReport.kt` | **완료.** 긴급이 되면 C++ 생성기(Observer)가 긴급 시각·이유를 기억하고, 최신 외출 기록으로 마지막 위치·최근 기록·신고 문장을 만들어 07 화면과 "정보 복사"에 사용 |
| 시뮬레이션 시계 | `screens/elder/ElderHomeScreen.kt` | **완료.** 데모 재생 중에는 재생 중인 모의데이터의 날짜·시각(`state.simNow`), 재생 전에는 기기 시각 |
| 길 안내 | `screens/elder/ElderGuideScreen.kt` | 귀가 안내 화면 구현. `GuideStep`의 방향·남은 거리·힌트는 기본 표시값을 사용하며 실제 경로 계산 연동은 미구현 |
| 사용자 및 연결 모델 | `data/AccountSession.kt` 외, `LoginScreen`, `SignupScreen`, `GuardianLinkScreen`, `SettingsScreen` | **완료.** 서버 없이 기기 안 저장(SharedPreferences): 앱을 껐다 켜도 계정·연결·장소·설정이 남고, 직접 로그아웃하기 전엔 로그인 유지. 가입하면 바로 역할 선택·동의(03)로. 데모 계정 `guardian01` / `elder_kim` (비밀번호 `1234`), 연결 코드 `482173` |

거리·시간·심야 시간대 같은 판단 기준은 보호자가 바꾸지 않습니다. `src/config/Thresholds.h`의 상수로 관리합니다.

| 판단 기준 | 설정값 |
|---|---|
| 평소 경로 이탈 | 300m 이상, 10분 이상 지속 |
| 콜드 스타트 거리 기준 | 1,000m |
| 콜드 스타트 심야 시간대 | 22:00~05:00 |
| 반복 이동 | 동일 격자 3회 이상 재방문 (최소 우회 거리 100m) |
| 긴 외출 | 평소 외출 시간의 1.5배 초과 |
| 최소 학습 기간 | 7일 |
| 경고 단계 상승 | 최초 이상 감지 후 10분 |
| 긴급 단계 상승 | 최초 이상 감지 후 30분 |
| 긴급 경보 해제 | 보호자 수동 해제 |

위 수치는 수업용 프로토타입의 설정값이며 임상적으로 검증된 기준이 아닙니다.

## 프로젝트 범위 및 한계

본 프로젝트는 실제 GPS 대신 모의 위치 데이터를 사용하는 수업용 프로토타입입니다. 서버를 띄우지 않아 계정·연동은 한 기기 안에 저장되며, 실제 서비스라면 Firebase 같은 서버로 어르신 폰 위치 → 보호자 폰 푸시 알림을 연결할 수 있습니다 (저장소 인터페이스만 새로 구현). 귀가 안내 화면은 실제 위치 기반 경로 계산과 연동되지 않았습니다. 계정 및 연결 정보의 기기 내부 저장은 구현되어 있으나, 서버 기반의 기기 간 실시간 위치 공유와 원격 알림은 지원하지 않습니다. 실제 경찰 신고를 자동으로 수행하거나 임상적 안전성을 검증한 서비스가 아닙니다.

## 팀 구성

| 팀원 | 담당 역할 |
|---|---|
| 금진 | 지도·시뮬레이션 및 모의 데이터 |
| 건영 | 패턴 학습·이상 감지·경보 엔진 |
| 지후 | Android UI·PPT·발표 |
| 현서 | UX·README·데모 영상 |
| 민규 | 데이터 구조·UML·보고서 |

## 사용 폰트 및 라이선스

Pretendard (SIL Open Font License 1.1). 라이선스: `licenses/Pretendard-OFL.txt`
