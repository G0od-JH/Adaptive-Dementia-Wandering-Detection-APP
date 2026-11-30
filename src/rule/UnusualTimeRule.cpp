#include "rule/UnusualTimeRule.h"

#include <string>

namespace wander {

namespace {
int previousHour(int h) { return (h + 23) % 24; }
}  // namespace

RuleResult UnusualTimeRule::evaluate(const Trajectory& outing, const PatternProfile& profile) const {
    const auto start = outing.first();
    const auto now = outing.latest();
    if (!start || !now) return ok();

    // 1) 나간 시각 자체가 평소 외출 안 하는 시간 (예: 새벽 2시 외출)
    const int startHour = start->hour();
    if (!profile.isUsualOutingHour(startHour)) {
        return abnormal("평소 외출하지 않는 " + std::to_string(startHour) + "시에 외출 시작");
    }

    // 2) 평소 시간에 나갔어도, 평소 외출 시간대가 끝나고 1시간 넘게 지났는데 아직 밖
    //    (15시 마트 -> 16시 넘어 귀가 같은 정상 외출은 1시간 여유로 통과)
    const int nowHour = now->hour();
    if (!profile.isUsualOutingHour(nowHour) && !profile.isUsualOutingHour(previousHour(nowHour))) {
        return abnormal("평소 외출 시간이 지났는데 " + std::to_string(nowHour) + "시까지 외출 중");
    }
    return ok();
}

}  // namespace wander
