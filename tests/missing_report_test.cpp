// 실종 신고 정보 생성기(MissingReportGenerator) 테스트. 작성: 금진
#undef NDEBUG
#include <cassert>
#include <iostream>
#include <string>

#include "alert/AlertEngine.h"
#include "pattern/PatternProfile.h"
#include "sim/MissingReportGenerator.h"

using namespace wander;

namespace {

const SimTime t0 = SimTime::of(2026, 11, 24, 10, 0);

// 콜드 스타트에서 집을 나와 동쪽으로 분당 50m씩 걸어감 (20분 뒤 1km를 넘어 이상)
LocationPoint walkAt(int minute) { return LocationPoint(t0.plus(minutes(minute)), 50.0 * minute, 0); }
LocationPoint homeAt(int minute) { return LocationPoint(t0.plus(minutes(minute)), 0, 0); }

// 정상: 긴급이 아니면 신고 정보 없음
void testNoReportBeforeEmergency() {
    AlertEngine engine(PatternProfile::coldStart());
    MissingReportGenerator gen;
    engine.addListener(&gen);
    for (int m = 0; m <= 30; ++m) engine.update(walkAt(m));  // 주의·경고까지만
    assert(engine.level() != AlertLevel::Emergency);
    assert(!gen.isActive());
    assert(!gen.build(engine.currentOuting()).has_value());
    engine.removeListener(&gen);
}

// 긴급: 긴급 시각·이유는 그때 것, 위치는 build()를 부른 시점의 최신 것
void testReportUsesLatestPosition() {
    AlertEngine engine(PatternProfile::coldStart());
    MissingReportGenerator gen;
    engine.addListener(&gen);
    int emergencyMinute = -1;
    for (int m = 0; m <= 70; ++m) {
        engine.update(walkAt(m));
        if (emergencyMinute < 0 && engine.level() == AlertLevel::Emergency) emergencyMinute = m;
    }
    assert(emergencyMinute > 0);
    assert(gen.isActive());

    auto r = gen.build(engine.currentOuting());
    assert(r.has_value());
    assert(r->emergencyAt == walkAt(emergencyMinute).time());
    assert(!r->reasons.empty());
    assert(r->lastSeen.time() == walkAt(70).time());   // 긴급 뒤에도 계속 걸은 마지막 위치
    assert(r->outingStart == walkAt(2).time());         // 집 반경 밖 첫 점 (50m 지점까지는 집으로 봄)
    assert(r->outingDuration() == minutes(68));

    // 최근 위치 기록: 최신순, 10분 간격, 4개
    assert(r->recent.size() == 4);
    assert(r->recent[0].time() == walkAt(70).time());
    assert(r->recent[1].time() == walkAt(60).time());
    assert(r->recent[3].time() == walkAt(40).time());

    const std::string text = r->toText();
    assert(text.find("실종 신고 정보") != std::string::npos);
    assert(text.find("11:10") != std::string::npos);      // 마지막 확인 10:70 = 11:10
    assert(text.find("집에서 동쪽 3500m") != std::string::npos);
    engine.removeListener(&gen);
}

// 긴급은 집에 와도 안 풀리고 보호자 해제로만 풀림 -> 해제되면 신고 정보를 잊음
void testClearedWhenResolved() {
    AlertEngine engine(PatternProfile::coldStart());
    MissingReportGenerator gen;
    engine.addListener(&gen);
    for (int m = 0; m <= 70; ++m) engine.update(walkAt(m));
    engine.update(homeAt(71));
    assert(engine.level() == AlertLevel::Emergency);  // 집에 와도 긴급 유지
    assert(gen.isActive());
    engine.resolve(homeAt(72));                        // 보호자 "찾았어요"
    assert(engine.level() == AlertLevel::Normal);
    assert(!gen.isActive());
    assert(!gen.build(engine.currentOuting()).has_value());
    engine.removeListener(&gen);
}

}  // namespace

int main() {
    testNoReportBeforeEmergency();
    testReportUsesLatestPosition();
    testClearedWhenResolved();
    std::cout << "missing_report_test: 모두 통과\n";
    return 0;
}
