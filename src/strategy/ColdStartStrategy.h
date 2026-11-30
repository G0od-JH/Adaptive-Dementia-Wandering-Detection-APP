#pragma once

#include "strategy/DetectionStrategy.h"

namespace wander {

// 학습 전(설치 초기) 판단: 집 반경 1km + 기본 심야 시간대 + 반복 배회 (반복은 평소 패턴 없이도 판단 가능)
class ColdStartStrategy : public DetectionStrategy {
public:
    ColdStartStrategy();
    std::string name() const override { return "콜드 스타트(기본 기준)"; }
};

}  // namespace wander
