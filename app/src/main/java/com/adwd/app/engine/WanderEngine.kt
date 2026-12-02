package com.adwd.app.engine

import com.adwd.app.sim.TrackPoint

/**
 * C++ 판단 엔진(wander::AlertEngine)의 Kotlin 창구. 실제 판단은 전부 C++ 쪽에서 한다.
 * 연결 코드: app/src/main/cpp/wander_jni.cpp
 *
 * 엔진이 경보 단계를 바꾸면 C++의 AlertListener(Observer)가 [AlertCallback]을 부른다.
 * 단계 숫자는 C++ AlertLevel과 같다: 0 정상, 1 주의, 2 경고, 3 긴급.
 */
fun interface AlertCallback {
    fun onAlertChanged(from: Int, to: Int, reasons: Array<String>, x: Double, y: Double, time: String)
}

/** 보호자가 등록한 자주 가는 장소. C++ wander::KnownPlace 와 같은 모양 (좌표: m, 집 = 0,0) */
data class KnownPlace(val name: String, val x: Double, val y: Double)

class WanderEngine(callback: AlertCallback) : AutoCloseable {
    private var handle: Long = nativeCreate(callback)

    /** 위치 1개 넣고 현재 단계(0~3)를 받는다. 단계가 바뀌면 콜백이 먼저 불린다. */
    fun update(point: TrackPoint): Int {
        check(handle != 0L) { "이미 닫힌 엔진" }
        return nativeUpdate(handle, point.toCsvLine())
    }

    /** 마지막 update()에서 이상으로 판단된 규칙들의 이유 문장 */
    fun lastReasons(): List<String> = nativeLastReasons(handle).toList()

    /** 3단계 긴급에서 보호자가 "괜찮아요"를 누름 → 정상으로 해제 */
    fun resolve() = nativeResolve(handle)

    /**
     * 보호자 등록 장소(집 제외)를 엔진에 넘긴다 → AlertEngine::setKnownPlaces.
     * 학습 전엔 집·등록 장소 중 가장 가까운 곳 기준 1km, 학습 후에도 "익숙한 곳"으로 본다. 부를 때마다 목록 전체를 바꾼다.
     */
    fun setKnownPlaces(places: List<KnownPlace>) {
        check(handle != 0L) { "이미 닫힌 엔진" }
        nativeSetKnownPlaces(
            handle,
            places.map { it.name }.toTypedArray(),
            places.map { it.x }.toDoubleArray(),
            places.map { it.y }.toDoubleArray(),
        )
    }

    /**
     * 정상 생활 기록으로 평소 패턴을 학습시킨다 → C++ FrequencyPatternLearner → AlertEngine::setProfile.
     * [dayCsvTexts]: 하루치 CSV 파일 내용 그대로 (예: assets의 data/normal 폴더 csv 30개를 readText 한 것, 헤더 줄 있어도 됨).
     * 7일 이상이면 "학습 패턴", 그보다 적으면 "콜드 스타트(기본 기준)" 그대로. 바뀐 전략 이름을 돌려준다.
     * CSV 형식이 틀리면 몇 번째 날·줄인지 담은 IllegalArgumentException.
     */
    fun learn(dayCsvTexts: List<String>): String {
        check(handle != 0L) { "이미 닫힌 엔진" }
        return nativeLearn(handle, dayCsvTexts.toTypedArray())
    }

    /** 지금 쓰는 판단 방식 이름 (콜드 스타트 / 학습 패턴) */
    val strategyName: String get() = nativeStrategyName(handle)

    val level: Int get() = nativeLevel(handle)

    override fun close() {
        if (handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    private external fun nativeCreate(callback: AlertCallback): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeUpdate(handle: Long, csvLine: String): Int
    private external fun nativeLastReasons(handle: Long): Array<String>
    private external fun nativeResolve(handle: Long)
    private external fun nativeSetKnownPlaces(handle: Long, names: Array<String>, xs: DoubleArray, ys: DoubleArray)
    /**
     * 실종 신고 정보 (C++ MissingReportGenerator). 3단계 긴급일 때만 있고, 아니면 null.
     * 부를 때마다 그 시점의 최신 외출 기록으로 만든다.
     */
    fun missingReport(): MissingReport? {
        check(handle != 0L) { "이미 닫힌 엔진" }
        return nativeMissingReport(handle)?.let(MissingReport::fromNative)
    }

    private external fun nativeMissingReport(handle: Long): Array<String>?

    private external fun nativeLearn(handle: Long, dayCsvTexts: Array<String>): String
    private external fun nativeStrategyName(handle: Long): String
    private external fun nativeLevel(handle: Long): Int

    companion object {
        /** NDK 빌드가 안 돼서 라이브러리가 없으면 false. 그래도 지도·재생은 돌아간다. */
        val isAvailable: Boolean by lazy {
            try {
                System.loadLibrary("wander_jni")
                true
            } catch (e: UnsatisfiedLinkError) {
                false
            }
        }
    }
}
