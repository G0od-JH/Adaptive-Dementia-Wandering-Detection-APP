#pragma once

#include <string>
#include <vector>

#include "model/LocationPoint.h"
#include "model/SimTime.h"

namespace wander {

// 실종 신고 정보 (3단계 긴급일 때 보호자 화면 07에 보여주는 내용). 만드는 곳: MissingReportGenerator
// 개인정보(사진·인상착의)는 넣지 않는다. 좌표는 모의 좌표(m, 집 = 0,0).
struct MissingReport {
    SimTime emergencyAt;                   // 긴급으로 판단된 시각
    std::vector<std::string> reasons;      // 긴급이 된 판단 이유 (규칙 문장)
    SimTime outingStart;                   // 이번 외출 시작 시각 (집 반경을 벗어난 시각)
    LocationPoint lastSeen;                // 마지막 확인 위치 (가장 최근 점)
    std::vector<LocationPoint> recent;     // 최근 위치 기록. 최신순, 일정 간격으로 몇 개 (lastSeen 포함)
    double walkedM = 0;                    // 외출 후 누적 이동 거리(m)

    // 외출한 지 얼마나 됐는지 (outingStart ~ lastSeen)
    Seconds outingDuration() const { return lastSeen.time() - outingStart; }

    // 신고·공유용 문장 (화면의 "정보 복사"에 그대로 사용)
    std::string toText() const;
};

}  // namespace wander
