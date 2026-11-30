package com.adwd.app.sim

/** 모의 동네의 자주 가는 곳 (tools/gen_mock.py 좌표와 같음) */
data class Landmark(val name: String, val x: Double, val y: Double)

object MockLandmarks {
    val park = Landmark("공원", 400.0, 250.0)
    val seniorCenter = Landmark("경로당", -350.0, 600.0)
    val mart = Landmark("마트", 200.0, -300.0)
    val all = listOf(park, seniorCenter, mart)

    /** 공원 영역 (m). 같은 구역 반복 시나리오가 이 블록을 돈다 */
    const val PARK_W = 100.0
    const val PARK_H = 100.0
}
