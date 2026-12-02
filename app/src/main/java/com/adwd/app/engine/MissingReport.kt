package com.adwd.app.engine

import com.adwd.app.sim.MockTrackParser
import com.adwd.app.sim.TrackPoint

/**
 * 실종 신고 정보 (07 화면). C++ MissingReportGenerator가 만든 것을 JNI로 받은 결과 (코드A · 금진).
 * 긴급 판단 시각·이유는 긴급이 된 순간 것, 위치·기록은 [WanderEngine.missingReport]를 부른 시점의 최신 것.
 */
data class MissingReport(
    /** 신고·공유용 문장 ("정보 복사"에 그대로 사용) */
    val text: String,
    /** 긴급으로 판단된 시각 "2026-10-31T07:55:00" */
    val emergencyAt: String,
    /** 이번 외출 시작 시각 */
    val outingStart: String,
    /** 긴급이 된 판단 이유 */
    val reasons: List<String>,
    /** 최근 위치 기록. 최신순, 10분 간격 (첫 번째 = 마지막 확인 위치) */
    val recent: List<TrackPoint>,
) {
    val lastSeen: TrackPoint get() = recent.first()

    /** 외출한 지 몇 분째인지 (외출 시작 ~ 마지막 확인 위치) */
    val outingMinutes: Int get() = (lastSeen.minuteOfDay - TrackPoint(outingStart, 0.0, 0.0).minuteOfDay + 1440) % 1440

    companion object {
        /** JNI 배열 [문장, 긴급 시각, 외출 시작, 이유(줄바꿈), 위치 CSV 줄...] → 객체. 형식이 틀리면 IllegalArgumentException */
        fun fromNative(items: Array<String>): MissingReport {
            require(items.size >= 5) { "실종 신고 정보 형식 오류: 항목 ${items.size}개" }
            return MissingReport(
                text = items[0],
                emergencyAt = items[1],
                outingStart = items[2],
                reasons = items[3].split('\n').filter { it.isNotBlank() },
                recent = items.drop(4).map(MockTrackParser::parseLine),
            )
        }
    }
}
