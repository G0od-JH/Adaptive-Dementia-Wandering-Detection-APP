#pragma once

#include <optional>
#include <string>
#include <vector>

#include "alert/AlertListener.h"
#include "model/SimTime.h"
#include "model/Trajectory.h"
#include "sim/MissingReport.h"

namespace wander {

// 실종 신고 정보 생성기 (Observer: AlertListener 구현). 담당: 코드A(금진)
// - 긴급(Emergency)이 되는 순간의 시각·판단 이유를 기억해 둔다
// - 정상으로 돌아오면 잊는다 (긴급은 귀가해도 안 풀리고 보호자 해제로만 정상이 됨)
// - 신고 정보 자체는 build()를 부를 때 그 시점의 최신 외출 기록으로 만든다
//   (긴급 뒤에도 위치는 계속 바뀌니까, 보호자가 화면을 여는 순간의 마지막 위치가 필요)
// 사용: engine.addListener(&generator); ... if (generator.isActive()) generator.build(engine.currentOuting());
class MissingReportGenerator : public AlertListener {
public:
    void onAlertChanged(const AlertEvent& event) override;

    // 지금 긴급 상태라 신고 정보를 만들 수 있는지
    bool isActive() const { return emergencyAt_.has_value(); }

    // 이번 외출 기록으로 신고 정보 생성. 긴급이 아니거나 외출 기록이 비어 있으면 std::nullopt
    std::optional<MissingReport> build(const Trajectory& outing) const;

private:
    std::optional<SimTime> emergencyAt_;
    std::vector<std::string> reasons_;
};

}  // namespace wander
