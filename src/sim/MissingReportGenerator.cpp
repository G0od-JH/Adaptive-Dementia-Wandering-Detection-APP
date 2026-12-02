#include "sim/MissingReportGenerator.h"

#include "config/Thresholds.h"

namespace wander {

void MissingReportGenerator::onAlertChanged(const AlertEvent& event) {
    if (event.to == AlertLevel::Emergency) {
        emergencyAt_ = event.time;
        reasons_ = event.reasons;
    } else if (event.to == AlertLevel::Normal) {
        emergencyAt_.reset();  // 보호자가 해제함
        reasons_.clear();
    }
}

std::optional<MissingReport> MissingReportGenerator::build(const Trajectory& outing) const {
    if (!emergencyAt_ || outing.empty()) return std::nullopt;
    const auto& points = outing.points();

    MissingReport r{*emergencyAt_, reasons_, points.front().time(), points.back(), {}, outing.totalDistance()};

    // 최근 위치 기록: 마지막 점부터 거꾸로, 일정 간격마다 하나씩 (최신순)
    for (auto it = points.rbegin(); it != points.rend(); ++it) {
        if (r.recent.size() >= static_cast<std::size_t>(thresholds::kReportRecentCount)) break;
        if (r.recent.empty() || r.recent.back().time() - it->time() >= thresholds::kReportRecentInterval) {
            r.recent.push_back(*it);
        }
    }
    return r;
}

}  // namespace wander
