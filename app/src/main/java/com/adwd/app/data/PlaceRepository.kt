package com.adwd.app.data

/**
 * 집·자주 가는 장소 저장소 (04-1, 04-2, 08-1).
 * 규칙: 집은 하나만 (새 집을 넣으면 예전 집을 대체), 집은 삭제할 수 없다.
 */
interface PlaceRepository {
    /** 집이 맨 앞 */
    fun all(): List<Place>
    fun home(): Place?

    /** id가 [Place.NEW_ID]면 새 id를 붙여 추가, 아니면 그 자리에서 교체. 저장된 장소를 돌려준다 */
    fun upsert(place: Place): Place

    /** 집이 아니면 삭제. 지웠으면 true */
    fun remove(id: Int): Boolean
}

/**
 * 메모리 저장 구현. 서버·파일 저장 없이 앱이 켜져 있는 동안만 남는다 (과제 범위).
 * 앱을 껐다 켜도 남기려면 같은 인터페이스로 SharedPreferences 구현만 추가하면 된다 (화면 코드는 그대로).
 */
class InMemoryPlaceRepository(initial: List<Place> = emptyList()) : PlaceRepository {

    private val places = mutableListOf<Place>()

    init {
        initial.forEach { upsert(it) }
    }

    override fun all(): List<Place> = places.sortedByDescending { it.isHome }

    override fun home(): Place? = places.firstOrNull { it.isHome }

    override fun upsert(place: Place): Place {
        require(place.name.isNotBlank()) { "장소 이름이 비어 있음" }
        require(place.radiusM > 0) { "반경은 0보다 커야 함" }
        require(!place.x.isNaN() && !place.y.isNaN()) { "장소 좌표가 NaN: ${place.name}" }
        val id = if (place.id == Place.NEW_ID) (places.maxOfOrNull { it.id } ?: 0) + 1 else place.id
        val saved = place.copy(id = id, name = place.name.trim())
        if (saved.isHome) places.removeAll { it.isHome && it.id != id }
        val idx = places.indexOfFirst { it.id == id }
        if (idx >= 0) places[idx] = saved else places.add(saved)
        return saved
    }

    override fun remove(id: Int): Boolean = places.removeAll { it.id == id && !it.isHome }
}
