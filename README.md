# ADWD · Adaptive Dementia Wandering Detection

**개인별 이동 패턴 기반 치매 배회 이상 감지 앱**

객체지향프로그래밍 4차 팀 프로젝트 | 개발 중 (2026-11-29 기준)

## 1. 프로젝트 소개

ADWD는 어르신의 평소 이동 경로와 외출 시간대를 기반으로 이상 행동을 판단하고, 위험 수준에 따라 어르신과 보호자에게 단계별 대응 정보를 제공하는 Android 앱 프로토타입입니다.

단순히 집에서 멀어졌다는 이유만으로 경보를 발생시키는 방식과 달리, 충분한 학습 데이터가 확보되면 개인의 평소 이동 패턴을 기준으로 판단하는 것을 목표로 합니다. 익숙한 장거리 이동과 낯선 경로 이탈을 구분하여 불필요한 경보를 줄이고자 합니다.

현재 실제 GPS 대신 CSV 모의 이동 데이터를 사용합니다. 의료적 유효성이 검증된 제품이나 실제 안전 보장 서비스는 아닙니다.

## 2. 주요 기능

| 기능 | 설명 |
|---|---|
| 이동 패턴 학습 | 방문 격자, 외출 시간대, 외출 지속 시간 기반 프로필 생성 (C++ 구현) |
| 이상 행동 감지 | 경로 이탈, 심야·비정상 시간대 외출, 반복 이동, 장시간 외출 및 초기 반경 기준 |
| 단계별 경보 | 정상 → 주의 → 경고 → 긴급 상태 관리 |
| 어르신 화면 | 정상 상태, 큰 글씨의 귀가 안내, 전화 앱 연결 UI |
| 보호자 화면 | 모의 이동 지도, 상태 카드, 경보 상세, 신고용 정보, 장소 관리 UI |
| 시뮬레이션 | CSV 재생, 속도 조절, 판단 로그, 발표용 수동 단계 전환 |

> C++ 엔진의 구현 범위와 Android 앱에서 실제 연동된 범위는 다릅니다. 현재 상태는 [개발 현황](#8-개발-현황-및-한계)을 참고하세요.

## 3. 시스템 구조

```mermaid
flowchart TD
    A[CSV 모의 이동 데이터] --> B[AdwdViewModel]
    B --> C[WanderEngine.kt]
    C --> D[JNI: wander_jni.cpp]
    D --> E[AlertEngine - C++17]
    P[PatternProfile] --> E
    E --> F[DetectionStrategy / Rule]
    F --> G[AlertState]
    G --> H[AlertListener / JNI callback]
    H --> B
    B --> I[어르신 화면]
    B --> J[보호자 화면]
    B --> K[시뮬레이션 패널]
```

Android 앱은 Kotlin과 Jetpack Compose로 구성되며, 핵심 판단 로직은 C++ 엔진에서 처리합니다. JNI를 통해 위치 데이터를 전달하고 경보 상태 변경 이벤트를 받아 UI에 반영합니다. 루트의 C++ 소스를 Android NDK 빌드에서도 재사용합니다.

`FrequencyPatternLearner`는 C++에 구현되어 있으나 현재 JNI는 `PatternProfile::coldStart()`로 엔진을 생성하며, 학습 프로필을 앱에서 전달하는 연결은 아직 확인되지 않습니다.

## 4. 이상 감지 및 경보 기준

### 감지 규칙

| 클래스 | 현재 코드 기준 |
|---|---|
| `HomeRadiusRule` | 초기 학습 부족 시 집 또는 등록 장소에서 1,000m 초과 |
| `RouteDeviationRule` | 평소 경로에서 300m 초과 이탈이 10분 이상 지속 |
| `UnusualTimeRule` | 평소 외출 시간대 이탈 (초기 기본값 22:00~05:00) |
| `RepetitiveLoopRule` | 동일 격자 재방문 기준 3회, 최소 우회 거리 100m |
| `LongOutingRule` | 평소 외출 지속 시간의 1.5배 초과 |

학습 최소 기준은 7일, 격자 크기는 50m, 집 판정 반경은 50m입니다. 기준값은 `src/config/Thresholds.h`에서 관리하며 개발 중 변경될 수 있습니다.

### 경보 단계

| 단계 | 판단 조건 | 사용자 대응 목표 |
|---|---|---|
| 0 정상 | 이상 규칙 미충족 | 이동 상태 확인 |
| 1 주의 | 이상 규칙 충족 | 어르신 귀가 안내 |
| 2 경고 | 최초 이상 감지 이후 연속 10분 이상 | 보호자 경보 |
| 3 긴급 | 최초 이상 감지 이후 연속 30분 이상 | 실종 신고용 정보 확인 |

주의·경고는 이상 조건이 해소되면 정상으로 복귀합니다. 긴급 상태는 `EmergencyState`에서 자동 전이하지 않으며 보호자의 `resolve()` 호출로 해제합니다. 해제 후 30분간 알림 억제 기능이 엔진에 구현되어 있습니다.

경로 이탈 규칙 자체의 10분 조건과 경보 단계 상승의 10분 조건은 별개입니다. 위 기준은 현재 소스의 동작을 설명한 것이며 임상적 기준이 아닙니다.

## 5. 객체지향 설계

| 설계 원칙 / 패턴 | 적용 클래스 및 역할 |
|---|---|
| 상속 및 다형성 | `Rule` 인터페이스와 5개 규칙 클래스. `evaluate()` 가상 함수로 공통 평가 |
| 캡슐화 | `AlertEngine`, `Trajectory`, `PatternProfile` 내부 상태와 연산을 공개 인터페이스로 관리 |
| Strategy | `DetectionStrategy`, `ColdStartStrategy`, `LearnedPatternStrategy`: 프로필 신뢰도에 따라 규칙 집합 선택 |
| State | `AlertState`, `NormalState`, `CautionState`, `WarningState`, `EmergencyState`: 단계별 전이 조건 분리 |
| Observer | `AlertListener`, `AlertEvent`: 경보 상태 변경을 구독자에게 전달하고 JNI 콜백으로 UI 갱신 |
| 추상화 | `PatternLearner` 인터페이스와 `FrequencyPatternLearner` 구현 분리 |

상세 클래스 구조는 [클래스 다이어그램](docs/class-diagram.md)을 참고하세요.

## 6. 기술 스택 및 실행 환경

| 구분 | 환경 |
|---|---|
| Android UI | Kotlin 2.0.21, Jetpack Compose, Material 3 |
| 핵심 엔진 | C++17 |
| 연동 | JNI, Android NDK |
| Android 빌드 | AGP 8.7.3, Gradle Wrapper 8.11.1, CMake 3.22.1 |
| SDK | minSdk 26 (Android 8.0), compileSdk / targetSdk 35 |
| JDK | 17 권장 |
| 지원 ABI | arm64-v8a, x86_64 |
| 독립 엔진 빌드 | CMake 3.16 이상, C++17 컴파일러 |

### Android 앱 실행

1. 저장소를 다운로드하거나 clone합니다.
2. Windows에서는 한글이 없는 경로에 프로젝트를 둡니다 (예: `D:\dev\ADWD`).
3. Android Studio에서 저장소 루트 폴더를 엽니다.
4. SDK Manager에서 Android SDK 35, NDK (Side by side), CMake 3.22.1을 설치합니다.
5. Gradle JDK를 17로 설정하고 Gradle Sync를 진행합니다.
6. `app` 실행 구성을 선택하고 Android 8.0 이상 에뮬레이터 또는 지원 ABI 기기에서 실행합니다.

명령줄에서 디버그 APK를 빌드하는 경우 (SDK/NDK 설정 필요):

```bash
# macOS / Linux
./gradlew assembleDebug
```

```powershell
# Windows
.\gradlew.bat assembleDebug
```

예상 APK 경로: `app/build/outputs/apk/debug/app-debug.apk`.

### C++ 엔진 독립 빌드 및 테스트

저장소 루트에서 실행합니다.

```bash
cmake -S . -B build
cmake --build build
ctest --test-dir build --output-on-failure
./build/wander
```

Visual Studio 등 다중 구성 생성기에서는 `cmake --build build --config Debug`, `ctest --test-dir build -C Debug --output-on-failure`, `build\Debug\wander.exe`를 사용합니다.

현재 `wander` 실행 파일은 초기 전략과 경보 단계를 출력하는 엔진 진입점이며 전체 Android 앱을 실행하지 않습니다.

### 테스트 결과

2026-11-29 제공된 ZIP 기준 Linux 환경에서 CMake 빌드 및 CTest 실행 성공 (3/3 통과).

- `alert_dismiss_test`
- `engine_smoke_test`
- `rules_test`

Android APK 빌드 및 기기 실행은 이번 README 검토에서 수행하지 않았습니다.

## 7. 프로젝트 구조

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── cpp/                 # JNI 및 Android CMake 설정
│       ├── java/com/adwd/app/
│       │   ├── MainActivity.kt
│       │   ├── engine/          # WanderEngine, TrackPoint
│       │   └── ui/
│       │       ├── components/  # 공통 UI, 지도
│       │       ├── model/       # AlertLevel, Place, FakeData
│       │       ├── navigation/  # 화면 이동
│       │       ├── screens/     # start, elder, guardian, demo
│       │       ├── state/       # AdwdViewModel
│       │       └── theme/
│       └── res/
├── src/                        # C++ 판단 엔진
│   ├── alert/                  # 상태 전이 및 이벤트
│   ├── config/                 # 판단 기준 상수
│   ├── model/                  # 위치, 시간, 이동 기록
│   ├── pattern/                # 패턴 학습 및 프로필
│   ├── rule/                   # 이상 감지 규칙
│   ├── strategy/               # 감지 전략
│   └── main.cpp
├── data/                       # 모의 이동 CSV
├── tests/                      # C++ 테스트
├── docs/                       # 클래스 다이어그램, 코딩 규칙
├── gradle/                     # Gradle Wrapper 및 버전 설정
├── licenses/
├── CMakeLists.txt
└── README.md
```

## 8. 개발 현황 및 한계

| 항목 | 현재 상태 |
|---|---|
| C++ 감지 규칙, 패턴 학습, 상태 전이 | 소스 구현 및 C++ 테스트 통과 |
| Android UI 및 JNI | 소스 구현, Android 실행 검증 필요 |
| 앱 내 학습 프로필 연동 | JNI 초기화는 콜드 스타트; 학습 데이터 연결 필요 |
| 장소 관리 | UI 상태에서 추가·수정 가능, 영구 저장 및 엔진 전달 미완료 |
| 계정 및 보호자 연결 | 샘플 데이터 기반 UI, 실제 인증·저장 미완료 |
| 경보 기록 및 상세 이유 | 일부 FakeData 사용, 엔진 기록 연결 필요 |
| 귀가 안내 | 안내 화면 구현, 실제 경로 계산 및 음성 안내 연동 미확인 |
| 실종 신고 정보 | 재생 경로 기반 표시 및 복사, 전용 생성기 연동 미완료 |
| 전화 기능 | 전화 앱 열기, 보호자 실제 번호 연결 미완료; 112 자동 신고 아님 |
| 시나리오 데이터 | 정상 샘플 CSV 1개 존재, 이상 시나리오 3개 파일 미포함 |

실제 GPS 수집, 원격 기기 간 실시간 알림 전달, 의료적 성능 검증은 현재 확인된 구현 범위에 포함되지 않습니다.

## 9. 데모 및 시연

### 데모 패널 열기

- 보호자 홈: 왼쪽 위 어르신 아바타 길게 누르기
- 어르신 홈: 시각 글자 길게 누르기

시나리오 선택, 일시정지/재생, 1x·10x·60x 속도 조절 및 경보 단계 변경 로그를 제공합니다. 속도는 코드상 초당 입력하는 CSV 행 수이며, 샘플 데이터는 1분 간격입니다. 수동 단계 버튼은 엔진 판단과 별개로 UI 상태를 변경하는 발표용 기능입니다.

### 시연 계획

| 시나리오 | 예상 시연 결과 | 데이터 현황 |
|---|---|---|
| 정상 산책(먼 길) | 학습된 익숙한 경로에서는 정상 유지 | `sample_day_2026-11-24.csv` 존재; 학습 연동 후 검증 필요 |
| 경로 이탈 | 이상 감지 및 귀가 안내, 지속 시 단계 상승 | `scenario_route_deviation.csv` 미포함 |
| 심야 외출 | 비정상 시간대 외출 감지 | `scenario_night_outing.csv` 미포함 |
| 같은 구역 반복 | 반복 이동 규칙에 따른 이상 감지 | `scenario_repeated_area.csv` 미포함 |

누락된 시나리오를 선택하면 현재 앱은 정상 샘플 CSV를 대신 재생합니다. 따라서 수동 UI 시연과 실제 감지 로직 검증을 구분해야 합니다.

CSV 형식 (`time,x,y`, 좌표 단위 m, 집 원점):

```csv
time,x,y
2026-11-24T00:00:00,-3.5,3.1
2026-11-24T00:01:00,1.9,-1.1
```

## 10. 팀 구성

| 팀원 | 담당 |
|---|---|
| 금진 | 모의 이동 데이터, 지도 및 시뮬레이션 |
| 건영 | 이상 감지 규칙, 패턴 학습, 경보 판단 |
| 지후 | Android UI, 엔진 연동, 발표 자료 및 발표 |
| 현서 | UX 설계·검토, README, 시연 시나리오 및 영상 |
| 민규 | 핵심 모델·인터페이스, UML, 보고서 |

## 11. 협업 및 라이선스

협업 규칙은 [CONVENTIONS.md](docs/CONVENTIONS.md)를 참고하세요. `main`에 직접 push하지 않고 작업 브랜치에서 PR을 생성하여 리뷰 후 병합합니다.

Pretendard 폰트는 SIL Open Font License 1.1에 따라 사용합니다. [폰트 라이선스](licenses/Pretendard-OFL.txt).

---

개발 중인 프로젝트로, 최종 제출 전 Android 실행 검증, 시나리오 데이터 및 학습 연동, 구현 현황과 실행 방법을 업데이트할 예정입니다.
