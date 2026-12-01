package com.adwd.app.data

/**
 * 저장소들이 실제로 글자를 써 두는 곳. 키 하나 = 문자열 하나.
 * - 앱: [PrefsStore] (안드로이드 SharedPreferences, 기기 안 저장 → 앱을 껐다 켜도 남음)
 * - 테스트: [MemoryStore] (메모리, JVM에서 바로 돎)
 * 서버를 쓰게 되면(예: Firebase) 같은 저장소 인터페이스를 서버용으로 새로 구현하면 된다 (화면 코드는 그대로).
 */
interface KeyValueStore {
    /** 저장된 적 없으면 null */
    fun get(key: String): String?

    /** value가 null이면 지움 */
    fun put(key: String, value: String?)
}

/** 메모리 저장 (테스트용). 같은 MemoryStore를 다시 넘기면 "앱을 다시 켠 것"처럼 쓸 수 있다 */
class MemoryStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()

    override fun get(key: String): String? = map[key]

    override fun put(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

/**
 * 표 모양 데이터(행 여러 개, 행마다 칸 여러 개) ↔ 문자열 하나.
 * 행 구분 = U+001E, 칸 구분 = U+001F (키보드로 칠 수 없는 제어 문자라 사용자 입력과 안 섞임. 혹시 들어오면 지움).
 */
object Rows {
    private const val ROW = '\u001E'
    private const val COL = '\u001F'

    fun encode(rows: List<List<String>>): String =
        rows.joinToString(ROW.toString()) { row -> row.joinToString(COL.toString()) { clean(it) } }

    fun decode(text: String?): List<List<String>> =
        if (text.isNullOrEmpty()) emptyList() else text.split(ROW).map { it.split(COL) }

    /** 저장 문자열에 구분 문자가 섞이지 않게 */
    fun clean(s: String): String = s.filter { it != ROW && it != COL }
}
