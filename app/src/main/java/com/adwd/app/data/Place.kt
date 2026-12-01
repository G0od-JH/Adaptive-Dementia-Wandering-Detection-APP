package com.adwd.app.data

import com.adwd.app.engine.KnownPlace
import kotlin.math.hypot

/**
 * 보호자가 적는 어르신의 집·자주 가는 장소 (04-1, 04-2, 08-1 화면). 담당: 민규.
 *
 * 좌표는 모의데이터·C++ 엔진과 같은 평면 좌표: 미터, 원점(0, 0) = 집, x = 동쪽(+), y = 북쪽(+).
 * 화면의 지도 비율(0~1) 좌표로 바꾸는 건 화면 쪽(ui/model/PlaceUi.kt) 몫이다.
 * 아이콘도 화면 쪽에서 type → 아이콘으로 바꿔 쓴다 (데이터 모델이 화면 라이브러리에 의존하지 않게).
 */
data class Place(
    val id: Int,
    val name: String,
    val type: PlaceType,
    /** 동쪽(+) 거리, 미터 */
    val x: Double,
    /** 북쪽(+) 거리, 미터 */
    val y: Double,
    /** 주로 가는 시간대 (안 고르면 언제든) */
    val visitTimes: Set<VisitTime> = emptySet(),
    /** 이 장소 안으로 보는 반경(m). 화면 표시용, 엔진은 이름·좌표만 쓴다 */
    val radiusM: Double = DEFAULT_RADIUS_M,
) {
    val isHome: Boolean get() = type == PlaceType.HOME

    /** (px, py)에서 이 장소 중심까지 거리(m) */
    fun distanceTo(px: Double, py: Double): Double = hypot(px - x, py - y)

    /** (px, py)가 이 장소 반경 안인지 */
    fun contains(px: Double, py: Double): Boolean = distanceTo(px, py) <= radiusM

    /** 그 시각(시)이 평소 방문 시간대인지. 시간대를 안 골랐으면 항상 true */
    fun isUsualVisitHour(hour: Int): Boolean = visitTimes.isEmpty() || visitTimes.any { it.contains(hour) }

    /** C++ 엔진 AlertEngine::setKnownPlaces 에 넘길 모양 (이름·좌표만) */
    fun toKnownPlace(): KnownPlace = KnownPlace(name, x, y)

    companion object {
        const val DEFAULT_RADIUS_M = 100.0

        /** 아직 저장 안 된 새 장소. 저장소가 id를 붙여 준다 */
        const val NEW_ID = -1
    }
}

enum class PlaceType(val label: String) {
    HOME("집"),
    SENIOR_CENTER("경로당"),
    HOSPITAL("병원"),
    MARKET("시장"),
    PARK("공원"),
    ETC("기타"),
}

/** 장소에 주로 가는 시간대 (04-2 화면 선택지와 같음) */
enum class VisitTime(val label: String, private val hours: IntRange) {
    MORNING("오전", 6..11),
    AFTERNOON("오후", 12..17),
    EVENING("저녁", 18..21);

    fun contains(hour: Int): Boolean = hour in hours
}
