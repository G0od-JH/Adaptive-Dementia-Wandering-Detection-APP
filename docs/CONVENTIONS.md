# 저장소 · 코딩 규칙 (12/1 갱신, 민규) — C++17 엔진 + Kotlin 앱

## 1. 환경 · 빌드

### 앱 (Android, 발표·데모용)
- Android Studio에서 레포 폴더 열기 → Gradle 동기화 → `app` 실행. 자세한 건 README "실행 방법"
- JDK 17 또는 21, minSdk 26, compileSdk 35, Kotlin 2.0, Jetpack Compose
- **NDK + CMake 3.22.1 필요** (앱 빌드 때 루트 `src/` C++ 엔진을 JNI 라이브러리로 같이 컴파일)
- 레포 경로에 한글이 있으면 윈도우에서 빌드가 멈춤 → 영어 경로에 두기

### C++ 엔진만 (테스트·검증용)
- C++17, CMake 3.16+
  - macOS: `xcode-select --install` 후 `brew install cmake`
  - Windows: Visual Studio 2022 (C++ 데스크톱 개발) 또는 CLion
- 인코딩 UTF-8 (MSVC는 CMake에서 `/utf-8` 켜둠)
  ```
  cmake -S . -B build
  cmake --build build
  ./build/wander                                  # 콘솔 실행
  ctest --test-dir build --output-on-failure      # C++ 테스트
  ```
  `src/` 아래 `.cpp`는 자동으로 빌드에 포함 (새 파일 만들면 `cmake -S . -B build` 한 번 다시). 앱 쪽 CMake도 자동으로 따라감

## 2. 저장소
- GitHub: `G0od-JH/Adaptive-Dementia-Wandering-Detection-APP`, 팀원 전원 Collaborator
- 폴더 구조
  ```
  CMakeLists.txt     C++ 엔진 단독 빌드
  src/               C++ 판단 엔진 (namespace wander)
    model/           SimTime, LocationPoint, Trajectory, AlertLevel          (민규)
    config/          Thresholds.h 판단 수치                                    (건영)
    pattern/         PatternProfile, KnownPlace, PatternLearner, FrequencyPatternLearner (건영)
    rule/            Rule + 규칙 5개                                           (건영)
    strategy/        DetectionStrategy, ColdStart / LearnedPattern            (건영)
    alert/           AlertState 4개, AlertEngine, AlertListener, Judgement    (건영)
    sim/             MissingReport, MissingReportGenerator (실종 신고 정보)    (금진)
    main.cpp         콘솔 진입점
  tests/             C++ 테스트 *_test.cpp (자동 등록)
  app/src/main/
    cpp/             wander_jni.cpp: C++ 엔진 ↔ Kotlin 다리                    (지후)
    java/com/adwd/app/
      engine/        WanderEngine, AlertCallback, KnownPlace (JNI 창구)        (지후)
      sim/           TrackPoint, MockTrackParser, MockDataRepository, MockLandmarks (금진)
                     (engine/MissingReport.kt: C++ 실종 신고 정보의 Kotlin 결과    (금진))
      data/          계정·연동·장소·설정 모델 + 저장소                          (민규)
      ui/            화면 14개, AdwdViewModel, 경보 기록(AlertHistory), 지도 패널(MapPanel = 금진) (지후)
  app/src/test/      Kotlin 단위 테스트 (data 모델)                             (민규)
  data/              모의데이터 CSV: normal/ 30일, scenario/ 5종, sample/       (금진)
  tools/gen_mock.py  모의데이터 생성기                                          (금진)
  docs/              클래스 다이어그램, 이 문서                                  (민규)
  README.md          실행 방법·구조                                             (현서)
  ```

## 3. 브랜치 · 커밋
- `main` = 항상 빌드·실행되는 상태. **main에 직접 push 금지**
- 작업 브랜치: `이름/기능` 예) `Keonyeong/tuning`, `keumjin/map-panel`, `minkyu/data-model`
- PR 올리고 **1명 이상 확인 후 merge** (엔진 헤더(.h)·JNI 바꾸는 PR은 건영·지후 확인, 클래스 다이어그램은 민규에게 알려주기)
- 커밋 메시지: `[태그] 한 줄 요약`
  - 태그: `feat` 기능, `fix` 버그, `refactor`, `test`, `docs`, `data`
  - 예) `[feat] 경로 이탈 규칙 구현`, `[fix] 자정 넘는 외출 시간 계산 오류`
- 작업 시작 전 `git pull origin main`
- **12/2 코드 프리즈** 이후엔 `fix`만 merge

## 4. 코드 스타일 — C++ (`src/`)
- 클래스 1개 = `클래스명.h` + `클래스명.cpp`, 헤더 맨 위 `#pragma once`
- include: `"폴더/파일.h"` (예: `#include "model/LocationPoint.h"`), 모든 코드는 `namespace wander { }` 안에
- 이름: 클래스·struct·enum `PascalCase` / 함수·변수 `camelCase` / private 멤버 끝에 `_` / 상수 `k` + PascalCase
- 들여쓰기 스페이스 4칸
- **`new` / `delete` 직접 쓰지 말 것** → `std::make_unique`, `std::vector` (JNI 핸들 `Session`만 예외: Kotlin `close()`가 지움)
- 가상 함수 재정의엔 `override`, 상속받을 클래스엔 `virtual ~클래스() = default;`
- 큰 객체는 `const 타입&`, 안 바꾸는 멤버 함수엔 `const`
- **숫자 직접 쓰지 말 것** → `config/Thresholds.h` 상수 (보호자가 바꾸는 설정 아님)
- 단위: 거리 **미터(double)**, 시각 `SimTime`, 기간 `Seconds`
- 잘못된 입력은 `std::invalid_argument` + 원인 메시지. JNI에서는 받아서 Kotlin `IllegalArgumentException`으로 넘김
- 컴파일 경고 0개 (`-Wall -Wextra -Wpedantic`)

## 5. 코드 스타일 — Kotlin (`app/`)
- 공식 Kotlin 스타일 (Android Studio 기본 포맷), 들여쓰기 4칸
- 이름: 클래스 `PascalCase`, 함수·변수 `camelCase`, 상수 `UPPER_SNAKE` (`const val`)
- 값 묶음은 `data class` (불변, 바꿀 땐 `copy`). 정해진 선택지는 `enum class`
- 화면(Composable)은 상태를 직접 저장하지 않고 `AdwdViewModel`의 `state`를 읽고 콜백으로 알림
- 데이터 모델(`data/`)은 화면 라이브러리(Compose)를 import 하지 않음 → 아이콘·지도 좌표 변환은 `ui/model/PlaceUi.kt`
- 저장은 저장소 **인터페이스**로만 (`PlaceRepository` 등). 구현은 `Local…Repository` + `KeyValueStore` (앱 = `PrefsStore` 기기 안 저장, 테스트 = `MemoryStore`). 서버 없음 (12/1 결정)
- 좌표는 엔진과 같은 **미터, 집 = (0, 0), x 동쪽 · y 북쪽**. 화면 비율(0~1)로 바꾸는 건 화면 쪽에서만
- 엔진 호출(`WanderEngine`)은 `synchronized(viewModel)` 안에서 (재생 스레드와 겹치지 않게)
- 주석·화면 문구 한국어 OK. 남은 일은 `// TODO(담당자): 내용`

## 6. 모듈 간 약속 (인터페이스)
- 위치 1개 → 판단: C++ `Judgement j = engine.update(point);` / Kotlin `engine.update(trackPoint)`
- 단계 바뀔 때 알림: C++ `AlertListener` 상속 → `engine.addListener(&리스너)` / 앱은 JNI가 `AlertCallback`으로 넘겨줌
  - 엔진은 리스너를 **소유하지 않음** → 리스너가 먼저 없어지면 `removeListener` 먼저
- 경보 끄기: `resolve`(보호자 해제, 30분 조용히, 귀가하면 바로 다시 감시) 하나만
- 패턴 학습: Kotlin `engine.learn(하루치 CSV 문자열 목록)` → C++ `FrequencyPatternLearner::learnFromCsv` → `setProfile` (7일 이상이면 학습 패턴 전략)
- 보호자 등록 장소: `engine.setKnownPlaces(목록)` (집 제외, 미터 좌표) → Kotlin `Place.toKnownPlace()`
- 규칙 추가: `Rule` 상속 → Strategy 생성자에서 `addRule(std::make_unique<새규칙>())` (엔진 수정 X)
- 엔진 헤더(.h)나 JNI 함수 바꿀 땐 **단톡에 먼저 공유** → `docs/class-diagram.md`도 같이 갱신

## 7. 테스트
- C++: `tests/*_test.cpp` (assert 기반, 추가 라이브러리 없음). 규칙마다 최소 2개 (정상 1, 이상 1). PR 전 `ctest --test-dir build` 통과
- Kotlin 데이터 모델: `app/src/test/.../DataModelTest.kt` (JUnit 4, 안드로이드 없이 JVM에서 돎)
  - Android Studio: 테스트 파일 열고 ▶ / 터미널: `./gradlew :app:testDebugUnitTest`
- 시나리오 경보 시각이 바뀌는 수정이면 `data/README.md` 표도 다시 확인
