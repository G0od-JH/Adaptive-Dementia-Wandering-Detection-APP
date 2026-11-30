#include "strategy/ColdStartStrategy.h"

#include "rule/HomeRadiusRule.h"
#include "rule/RepetitiveLoopRule.h"
#include "rule/UnusualTimeRule.h"

namespace wander {

ColdStartStrategy::ColdStartStrategy() {
    addRule(std::make_unique<HomeRadiusRule>());
    addRule(std::make_unique<UnusualTimeRule>());
    addRule(std::make_unique<RepetitiveLoopRule>());  // 같은 곳 빙빙 도는 건 학습 없이도 이상
}

}  // namespace wander
