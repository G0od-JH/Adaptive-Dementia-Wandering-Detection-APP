package com.adwd.app.sim

import android.content.res.AssetManager

/**
 * 저장소 루트 `data/` 폴더의 모의데이터를 앱 assets에서 읽는다 (코드A · 금진).
 * `app/build.gradle.kts`에서 `data/`를 assets 폴더로 잡아 두었다. 폴더 구조는 `data/README.md`.
 */
class MockDataRepository(private val assets: AssetManager) {

    /** 파일 하나(하루치) 읽기. 예: "scenario/route_deviation_2026-10-31.csv" */
    fun readDay(path: String): List<TrackPoint> =
        assets.open(path).bufferedReader(Charsets.UTF_8).useLines { MockTrackParser.parse(it) }

    /** 정상 생활 30일. 날짜순, 하루 = 위치 1440개 */
    fun normalDays(): List<List<TrackPoint>> =
        (assets.list(NORMAL_DIR) ?: emptyArray())
            .filter { it.endsWith(".csv") }
            .sorted()
            .map { readDay("$NORMAL_DIR/$it") }

    /** 지도에 그릴 평소 동선: 최근 [days]일의 외출들 */
    fun usualRoutes(days: Int = USUAL_ROUTE_DAYS): List<List<TrackPoint>> =
        normalDays().takeLast(days).flatMap { splitOutings(it) }

    companion object {
        const val NORMAL_DIR = "normal"
        const val USUAL_ROUTE_DAYS = 14
    }
}
