#include "sim/MissingReport.h"

#include <cmath>
#include <sstream>

namespace wander {

namespace {

std::string hhmm(SimTime t) { return t.toString().substr(11, 5); }

// "집에서 동쪽 350m · 북쪽 600m" (모의 좌표 설명)
std::string place(const LocationPoint& p) {
    std::ostringstream out;
    out << "집에서 " << (p.x() >= 0 ? "동쪽 " : "서쪽 ") << std::lround(std::abs(p.x())) << "m · "
        << (p.y() >= 0 ? "북쪽 " : "남쪽 ") << std::lround(std::abs(p.y())) << "m";
    return out.str();
}

}  // namespace

std::string MissingReport::toText() const {
    std::ostringstream out;
    out << "[ADWD 실종 신고 정보]\n";
    out << "긴급 판단 " << hhmm(emergencyAt);
    for (const auto& r : reasons) out << " · " << r;
    out << "\n";
    out << "외출 시작 " << hhmm(outingStart) << " (" << outingDuration() / minutes(1) << "분째, 약 "
        << std::lround(walkedM) << "m 이동)\n";
    out << "마지막 확인 위치 " << hhmm(lastSeen.time()) << ": " << place(lastSeen)
        << " (집에서 직선 약 " << std::lround(lastSeen.distanceFromHome()) << "m, 모의 좌표)\n";
    out << "최근 위치 기록\n";
    for (const auto& p : recent) out << "  " << hhmm(p.time()) << " " << place(p) << "\n";
    return out.str();
}

}  // namespace wander
