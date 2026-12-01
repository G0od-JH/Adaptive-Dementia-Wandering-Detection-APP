package com.adwd.app.ui.state

import com.adwd.app.sim.TrackPoint
import com.adwd.app.ui.model.AlertLevel
import com.adwd.app.ui.model.FakeData.AlertDetail
import com.adwd.app.ui.model.FakeData.AlertRecord
import com.adwd.app.ui.model.FakeData.Reason
import com.adwd.app.ui.model.FakeData.ReasonKind
import com.adwd.app.ui.model.FakeData.TimelineItem

/**
 * C++ 엔진이 보낸 단계 변화 1건 (AlertListener → JNI → AlertCallback).
 * time = "2026-10-31T07:31:00", from/to = 경보 단계 숫자, reasons = 엔진이 만든 판단 이유 문장.
 */
data class EngineAlertEvent(val time: String, val from: Int, val to: Int, val reasons: List<String>) {
    val hhmm: String get() = time.substring(11, 16)
}

/**
 * 경보 기록 1건 = 정상에서 올라간 순간부터 다시 정상으로 내려올 때까지.
 * 05-1 알림 목록의 한 줄, 06 경보 상세의 한 화면이 된다.
 */
data class EngineAlert(
    val id: Int,
    /** 데모 패널에서 재생 중이던 시나리오 이름 */
    val scenario: String,
    /** 이번 외출을 시작한 시각 "HH:MM" (집 반경을 벗어난 첫 점) */
    val outingStart: String?,
    val events: List<EngineAlertEvent>,
    /** 마지막 이벤트 때까지의 이번 외출 경로 (끝난 기록의 지도용) */
    val track: List<TrackPoint>,
    /** 엔진 밖의 이유로 닫힌 경우 (데모 재생을 새로 시작함) */
    val closedBy: String? = null,
) {
    private val topStep: Int get() = events.maxOf { it.to }

    /** 아직 진행 중인 경보인지 */
    val isOpen: Boolean get() = closedBy == null && events.last().to != AlertLevel.NORMAL.step

    /** 상세 화면 머리 단계: 진행 중이면 지금 단계, 끝났으면 올라갔던 가장 높은 단계 */
    val level: AlertLevel get() = AlertLevel.fromStep(if (isOpen) events.last().to else topStep)

    /** 판단 이유 = 가장 높은 단계로 올라간 순간에 엔진이 준 이유 */
    val reasons: List<String>
        get() = events.lastOrNull { it.to == topStep && it.to > it.from }?.reasons ?: events.first().reasons
}

/** 엔진 이벤트 → 경보 기록 → 화면 데이터(05-1, 06) 변환 */
object AlertHistory {
    /** 목록에 남기는 최대 기록 수 */
    const val MAX_RECORDS = 30

    // src/config/Thresholds.h 와 같은 값 (화면에 "기준"으로 보여주기만 함, 판단은 C++ 엔진이 한다)
    private const val ROUTE_DEVIATION_M = 300
    private const val ROUTE_DEVIATION_MIN = 10
    private const val COLD_START_RADIUS_M = 1000
    private const val LOOP_REVISIT_COUNT = 3
    private const val NIGHT_START_HOUR = 22
    private const val NIGHT_END_HOUR = 5

    /** 엔진 이벤트 1건을 기록 목록에 반영한다. 최신 기록이 맨 앞. */
    fun add(
        list: List<EngineAlert>,
        e: EngineAlertEvent,
        scenario: String,
        outingStart: String?,
        track: List<TrackPoint>,
    ): List<EngineAlert> {
        val open = list.firstOrNull { it.isOpen }
        if (open != null) {
            return list.map {
                if (it.id != open.id) it
                else it.copy(events = it.events + e, track = track.ifEmpty { it.track })
            }
        }
        if (e.to <= AlertLevel.NORMAL.step) return list  // 이미 정상인데 정상으로: 기록할 것 없음
        val id = (list.maxOfOrNull { it.id } ?: 0) + 1
        return (listOf(EngineAlert(id, scenario, outingStart, listOf(e), track)) + list).take(MAX_RECORDS)
    }

    /** 진행 중인 기록을 닫는다 (데모 재생을 새로 시작할 때) */
    fun closeOpen(list: List<EngineAlert>, why: String): List<EngineAlert> =
        list.map { if (it.isOpen) it.copy(closedBy = why) else it }

    /** 05-1 알림 목록 한 줄 */
    fun toRecord(a: EngineAlert): AlertRecord {
        val first = a.events.first()
        val status = when {
            a.isOpen -> "지금 ${a.level.title} 진행 중"
            a.closedBy != null -> a.closedBy
            else -> "${a.events.last().hhmm} ${endText(a.events.last())}"
        }
        return AlertRecord(a.id, a.level, parse(a.reasons).title, "${first.hhmm} 시작 · $status", dateLabel(first.time, a.scenario))
    }

    /** 06 경보 상세 */
    fun toDetail(a: EngineAlert): AlertDetail {
        val parsed = parse(a.reasons)
        val timeline = buildList {
            a.outingStart?.let { add(TimelineItem(it, AlertLevel.NORMAL, "외출 시작")) }
            a.events.forEach { e ->
                val to = AlertLevel.fromStep(e.to)
                val text = when {
                    e.to == AlertLevel.NORMAL.step -> endText(e)
                    e.to < e.from -> "${to.label} 단계로 내려옴"
                    to == AlertLevel.CAUTION -> "어르신께 귀가 안내 보냄"
                    to == AlertLevel.WARNING -> "보호자 알림"
                    else -> "실종 신고 정보 준비"
                }
                add(TimelineItem(e.hhmm, to, text))
            }
        }
        val resolved = when {
            a.isOpen -> null
            a.closedBy != null -> a.closedBy
            else -> "${a.events.last().hhmm} ${endText(a.events.last())}"
        }
        return AlertDetail(a.level, parsed.title, parsed.reasons, timeline, resolved)
    }

    /** 경보가 정상으로 풀린 이유 (엔진이 준 문장을 짧게) */
    private fun endText(e: EngineAlertEvent): String {
        val r = e.reasons.firstOrNull().orEmpty()
        return when {
            "보호자 확인" in r -> "보호자가 확인해서 해제"
            "알고 있는 외출" in r -> "보호자가 알고 있는 외출로 처리"
            "괜찮아요" in r -> "어르신이 괜찮다고 응답"
            else -> "평소 동선으로 돌아와 자동 해제"
        }
    }

    /** "2026-10-31T07:31:00" → "10월 31일 · 경로 이탈" */
    private fun dateLabel(time: String, scenario: String): String {
        val month = time.substring(5, 7).toInt()
        val day = time.substring(8, 10).toInt()
        return "${month}월 ${day}일 · $scenario"
    }

    data class Parsed(val title: String, val reasons: List<Reason>)

    /**
     * 엔진 판단 이유 문장 → 화면용 (제목, 이유 줄들).
     * 문장 형식은 src/rule/ 각 규칙의 abnormal(...) 문구. 모르는 문장은 그대로 한 줄로 보여준다.
     */
    fun parse(sentences: List<String>): Parsed {
        val reasons = mutableListOf<Reason>()
        var title: String? = null
        fun setTitle(t: String) { if (title == null) title = t }

        for (s in sentences) {
            val route = ROUTE.find(s)
            val home = HOME.find(s)
            val unusual = UNUSUAL_START.find(s)
            val late = LATE.find(s)
            val loop = LOOP.find(s)
            val long = LONG.find(s)
            when {
                route != null -> {
                    val dist = route.groupValues[1].toInt()
                    val min = route.groupValues[2].toInt()
                    setTitle("경로 이탈")
                    reasons.add(Reason(ReasonKind.DISTANCE, "평소 경로에서 거리", "${meters(dist)} / 기준 ${meters(ROUTE_DEVIATION_M)}", true))
                    reasons.add(Reason(ReasonKind.DURATION, "벗어난 시간", "${min}분 / 기준 ${ROUTE_DEVIATION_MIN}분", min >= ROUTE_DEVIATION_MIN))
                }
                home != null -> {
                    setTitle("집에서 멀어짐")
                    reasons.add(
                        Reason(
                            ReasonKind.DISTANCE, "${home.groupValues[1]}에서 거리",
                            "${meters(home.groupValues[2].toInt())} / 기준 ${meters(COLD_START_RADIUS_M)}", true,
                        ),
                    )
                }
                unusual != null -> {
                    val h = unusual.groupValues[1].toInt()
                    setTitle(if (h >= NIGHT_START_HOUR || h < NIGHT_END_HOUR) "심야 외출" else "평소와 다른 시간 외출")
                    reasons.add(Reason(ReasonKind.TIME_OF_DAY, "외출 시작 시각", "${h}시 / 평소 안 나가는 시간", true))
                }
                late != null -> {
                    setTitle("평소 시간 넘은 외출")
                    reasons.add(Reason(ReasonKind.TIME_OF_DAY, "외출 시간대", "${late.groupValues[1]}시까지 / 평소 시간 지남", true))
                }
                loop != null -> {
                    setTitle("같은 구역 반복")
                    reasons.add(Reason(ReasonKind.REPEAT, "같은 구역 반복", "${loop.groupValues[1]}번 / 기준 ${LOOP_REVISIT_COUNT}번", true))
                }
                long != null -> {
                    setTitle("긴 외출")
                    reasons.add(Reason(ReasonKind.DURATION, "외출 시간", "${long.groupValues[1]}분 / 평소 ${long.groupValues[2]}분", true))
                }
                else -> {
                    setTitle("이상 이동")
                    val kind = if ("시" in s && "외출" in s) ReasonKind.TIME_OF_DAY else ReasonKind.DISTANCE
                    reasons.add(Reason(kind, s, "", true))
                }
            }
        }
        return Parsed(title ?: "이상 이동", reasons)
    }

    private val ROUTE = Regex("""평소 경로에서 약 (\d+)m, (\d+)분째 이탈""")
    private val HOME = Regex("""(집·등록 장소|집)에서 약 (\d+)m 떨어짐""")
    private val UNUSUAL_START = Regex("""평소 외출하지 않는 (\d+)시에 외출 시작""")
    private val LATE = Regex("""평소 외출 시간이 지났는데 (\d+)시까지 외출 중""")
    private val LOOP = Regex("""같은 구역을 (\d+)번 반복""")
    private val LONG = Regex("""평소보다 긴 외출 \((\d+)분째, 평소 약 (\d+)분\)""")

    /** 1026 → "1,026m" */
    private fun meters(m: Int): String = "%,dm".format(m)
}
