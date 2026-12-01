package com.adwd.app.ui.model

import androidx.compose.ui.graphics.vector.ImageVector
import com.adwd.app.data.Place
import com.adwd.app.data.PlaceType
import com.adwd.app.ui.components.AdwdIcons
import kotlin.math.abs
import kotlin.math.roundToInt

/** 장소 종류 → 아이콘 (데이터 모델 [Place]는 화면 라이브러리를 모르게 화면 쪽에서 바꾼다) */
val PlaceType.icon: ImageVector
    get() = when (this) {
        PlaceType.HOME -> AdwdIcons.Home
        PlaceType.SENIOR_CENTER -> AdwdIcons.Person
        PlaceType.HOSPITAL -> AdwdIcons.Hospital
        PlaceType.MARKET -> AdwdIcons.Market
        PlaceType.PARK -> AdwdIcons.Tree
        PlaceType.ETC -> AdwdIcons.Pin
    }

/**
 * 04-1·04-2 장소 지도(비율 0~1) ↔ 장소 좌표(m, 집 = 0,0) 변환.
 * 지도 한가운데가 집이고, 가로로 집에서 ±[HALF_WIDTH_M]까지 보인다 (모의 동네 공원·경로당·마트가 다 들어옴).
 * 세로 범위는 지도 가로세로 비율로 정해진다. 위쪽 = 북쪽.
 */
object PlaceMapCoords {
    const val HALF_WIDTH_M = 900.0

    /** 찍은 위치를 이 단위(m)로 반올림 (모의데이터 길이 50m 격자, 너무 잘게 안 찍히게) */
    const val SNAP_M = 10.0

    private fun halfHeightM(aspect: Float): Double = HALF_WIDTH_M / aspect

    /** 미터 → 지도 비율. [aspect] = 지도 가로/세로 */
    fun toRatio(x: Double, y: Double, aspect: Float): Pair<Float, Float> {
        val hh = halfHeightM(aspect)
        return ((x + HALF_WIDTH_M) / (2 * HALF_WIDTH_M)).toFloat() to ((hh - y) / (2 * hh)).toFloat()
    }

    /** 지도 비율 → 미터 ([SNAP_M] 단위로 반올림) */
    fun toMeters(rx: Float, ry: Float, aspect: Float): Pair<Double, Double> {
        val hh = halfHeightM(aspect)
        val x = rx * 2 * HALF_WIDTH_M - HALF_WIDTH_M
        val y = hh - ry * 2 * hh
        return snap(x) to snap(y)
    }

    private fun snap(v: Double): Double = (v / SNAP_M).roundToInt() * SNAP_M
}

/** 모의 좌표(m, 집 = 0,0)를 "집에서 동쪽 350m · 북쪽 600m" 처럼 읽기 쉽게 */
fun coordLabel(x: Double, y: Double): String {
    if (abs(x) < 1 && abs(y) < 1) return "집 (기준점)"
    val ew = if (x >= 0) "동쪽" else "서쪽"
    val ns = if (y >= 0) "북쪽" else "남쪽"
    return "집에서 $ew ${abs(x).toInt()}m · $ns ${abs(y).toInt()}m"
}

/** 장소 카드·편집 화면의 위치 표기 */
val Place.positionLabel: String get() = coordLabel(x, y)
