// 보호자 해제 후 조용히 + 등록 장소 + 콜드 스타트 반복 배회 테스트. 작성: 건영
#undef NDEBUG
#include <cassert>
#include <iostream>
#include <memory>
#include <vector>

#include "alert/AlertEngine.h"
#include "pattern/PatternProfile.h"

using namespace wander;

namespace {

class Recorder : public AlertListener {
public:
    std::vector<AlertEvent> events;
    void onAlertChanged(const AlertEvent& e) override { events.push_back(e); }
};

const SimTime t0 = SimTime::of(2026, 11, 24, 10, 0);

// 콜드 스타트에서 집 1.2km 지점에 계속 서 있음 -> 매 분 이상
LocationPoint farAt(int minute) { return LocationPoint(t0.plus(minutes(minute)), 1200, 0); }
LocationPoint homeAt(int minute) { return LocationPoint(t0.plus(minutes(minute)), 0, 0); }

void testResolveQuietThenHome() {
    AlertEngine engine(PatternProfile::coldStart());
    engine.update(farAt(0));
    engine.update(farAt(10));
    engine.update(farAt(40));
    assert(engine.level() == AlertLevel::Emergency);

    engine.resolve(farAt(41));                        // 보호자 해제 -> 30분 조용히
    assert(engine.level() == AlertLevel::Normal);
    engine.update(farAt(42));
    engine.update(farAt(70));
    assert(engine.level() == AlertLevel::Normal);
    engine.update(farAt(71));                         // 30분 지나면 다시 주의
    assert(engine.level() == AlertLevel::Caution);

    // 해제 후 30분 안에 집에 오면 바로 다시 감시
    engine.resolve(farAt(72));
    engine.update(homeAt(80));
    engine.update(farAt(85));
    assert(engine.level() == AlertLevel::Caution);
}

void testKnownPlacesSurviveSetProfile() {
    AlertEngine engine(PatternProfile::coldStart());
    engine.setKnownPlaces({{"경로당", 1200, 0}});
    engine.update(farAt(0));                          // 경로당 바로 앞 -> 정상
    assert(engine.level() == AlertLevel::Normal);

    engine.setProfile(PatternProfile::coldStart());   // 학습 결과가 바뀌어도 등록 장소 유지
    engine.update(farAt(1));
    assert(engine.level() == AlertLevel::Normal && engine.profile().knownPlaces().size() == 1);
}

// 콜드 스타트(학습 전)에서도 같은 블록을 빙빙 돌면 주의 -> 경고 -> 긴급
void testColdStartCatchesLoop() {
    AlertEngine engine(PatternProfile::coldStart());
    Recorder rec;
    engine.addListener(&rec);
    const double block[4][2] = {{400, 250}, {500, 250}, {500, 350}, {400, 350}};
    int minute = 0;
    for (int lap = 0; lap < 10; ++lap) {
        for (const auto& corner : block) {
            for (int step = 0; step < 2; ++step) {  // 모서리 사이 100m를 2분에
                engine.update(LocationPoint(t0.plus(minutes(minute++)), corner[0], corner[1]));
            }
        }
    }
    assert(rec.events.size() == 3);
    assert(rec.events[0].to == AlertLevel::Caution);
    assert(rec.events[1].to == AlertLevel::Warning);
    assert(rec.events[2].to == AlertLevel::Emergency);
}

}  // namespace

int main() {
    testColdStartCatchesLoop();
    testResolveQuietThenHome();
    testKnownPlacesSurviveSetProfile();
    std::cout << "보호자 해제·등록 장소 테스트 통과\n";
    return 0;
}
