package com.adwd.app.sim

import java.time.LocalDateTime
import kotlin.math.hypot

/**
 * 모의데이터 CSV 한 줄 = 위치 1개 (코드A · 금진).
 *
 * 좌표는 m 단위 격자, 원점(0, 0) = 어르신 집, x = 동쪽(+), y = 북쪽(+).
 * 포맷 자세한 설명은 저장소 루트의 `data/README.md`.
 */
data class TrackPoint(
    /** "2026-10-31T07:05:00" */
    val time: String,
    val x: Double,
    val y: Double,
) {
    /** 하루 중 몇 번째 분인지 (00:00 = 0, 23:59 = 1439) */
    val minuteOfDay: Int get() = time.substring(11, 13).toInt() * 60 + time.substring(14, 16).toInt()

    /** "07:05" */
    val hhmm: String get() = time.substring(11, 16)

    /** 시뮬레이션 시계용 날짜·시각 (데모 재생 시각 = 지금 재생 중인 점의 시각) */
    val dateTime: LocalDateTime get() = LocalDateTime.parse(time)

    val distanceFromHome: Double get() = hypot(x, y)

    /** C++ 엔진(LocationPoint::fromCsv)에 넘기는 CSV 한 줄: "시각,x,y" */
    fun toCsvLine(): String = "$time,$x,$y"
}

object MockTrackParser {
    const val HEADER = "time,x,y"

    /** CSV 전체(헤더 포함 가능) → 위치 목록. 빈 줄은 건너뛴다. */
    fun parse(lines: Sequence<String>): List<TrackPoint> =
        lines.map { it.trim() }
            .filter { it.isNotEmpty() && it != HEADER }
            .map(::parseLine)
            .toList()

    /** 데이터 한 줄 → 위치. 형식이 틀리면 IllegalArgumentException (원인 포함). */
    fun parseLine(line: String): TrackPoint {
        val parts = line.split(',')
        require(parts.size == 3) { "모의데이터 형식 오류(열 3개 아님): $line" }
        val time = parts[0]
        require(time.length >= 16 && time[10] == 'T' && time[13] == ':') { "모의데이터 시각 형식 오류: $line" }
        val x = parts[1].toDoubleOrNull() ?: throw IllegalArgumentException("모의데이터 x 오류: $line")
        val y = parts[2].toDoubleOrNull() ?: throw IllegalArgumentException("모의데이터 y 오류: $line")
        return TrackPoint(time, x, y)
    }
}

/**
 * 하루 기록을 외출 단위로 자른다.
 *
 * 집 반경 밖으로 나간 연속 구간 하나 = 외출 하나. 지도에 선이 집에서 시작해서 집에서 끝나도록
 * 구간 앞뒤로 집 안쪽 점을 하나씩 붙인다. 반경은 C++ `thresholds::kHomeRadiusM`(50m)과 같은 값.
 */
fun splitOutings(day: List<TrackPoint>, homeRadiusM: Double = HOME_RADIUS_M): List<List<TrackPoint>> {
    val outings = mutableListOf<List<TrackPoint>>()
    var start = -1
    for (i in day.indices) {
        val outside = day[i].distanceFromHome > homeRadiusM
        if (outside && start < 0) start = i
        if (!outside && start >= 0) {
            outings += day.subList(maxOf(0, start - 1), i + 1).toList()
            start = -1
        }
    }
    if (start >= 0) outings += day.subList(maxOf(0, start - 1), day.size).toList()
    return outings
}

/**
 * 지금 진행 중인 외출: 마지막으로 집을 나선 뒤의 점들 (집 안쪽 출발점 1개 포함).
 * 지금 집 반경 안이면 빈 목록. C++ 엔진도 집 반경에 들어오면 외출 기록을 초기화한다.
 */
fun currentOuting(track: List<TrackPoint>, homeRadiusM: Double = HOME_RADIUS_M): List<TrackPoint> {
    if (track.isEmpty() || track.last().distanceFromHome <= homeRadiusM) return emptyList()
    val lastHome = track.indexOfLast { it.distanceFromHome <= homeRadiusM }
    return track.subList(maxOf(0, lastHome), track.size).toList()
}

/** 집 반경(m). C++ `thresholds::kHomeRadiusM`과 같은 값 */
const val HOME_RADIUS_M = 50.0
