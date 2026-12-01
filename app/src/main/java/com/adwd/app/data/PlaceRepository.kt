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
 * 기기 안 저장 구현. [store]에 저장된 장소가 없을 때(처음 실행)만 [initial]로 시작한다.
 * 화면은 [PlaceRepository]만 알기 때문에 저장 방식을 바꿔도 화면 코드는 그대로다.
 */
class LocalPlaceRepository(
    private val store: KeyValueStore = MemoryStore(),
    initial: List<Place> = emptyList(),
) : PlaceRepository {

    private val places = mutableListOf<Place>()

    init {
        val saved = store.get(KEY)
        if (saved != null) places += Rows.decode(saved).mapNotNull(::fromRow)
        else initial.forEach { upsert(it) }
    }

    override fun all(): List<Place> = places.sortedByDescending { it.isHome }

    override fun home(): Place? = places.firstOrNull { it.isHome }

    override fun upsert(place: Place): Place {
        require(place.name.isNotBlank()) { "장소 이름이 비어 있음" }
        require(place.radiusM > 0) { "반경은 0보다 커야 함" }
        require(!place.x.isNaN() && !place.y.isNaN()) { "장소 좌표가 NaN: ${place.name}" }
        val id = if (place.id == Place.NEW_ID) (places.maxOfOrNull { it.id } ?: 0) + 1 else place.id
        val saved = place.copy(id = id, name = Rows.clean(place.name.trim()))
        if (saved.isHome) places.removeAll { it.isHome && it.id != id }
        val idx = places.indexOfFirst { it.id == id }
        if (idx >= 0) places[idx] = saved else places.add(saved)
        save()
        return saved
    }

    override fun remove(id: Int): Boolean = places.removeAll { it.id == id && !it.isHome }.also { if (it) save() }

    private fun save() = store.put(KEY, Rows.encode(places.map(::toRow)))

    private companion object {
        const val KEY = "places"

        fun toRow(p: Place): List<String> = listOf(
            p.id.toString(), p.name, p.type.name, p.x.toString(), p.y.toString(),
            p.visitTimes.joinToString(",") { it.name }, p.radiusM.toString(),
        )

        fun fromRow(r: List<String>): Place? = runCatching {
            Place(
                id = r[0].toInt(), name = r[1], type = PlaceType.valueOf(r[2]),
                x = r[3].toDouble(), y = r[4].toDouble(),
                visitTimes = r[5].split(",").filter { it.isNotEmpty() }.map { VisitTime.valueOf(it) }.toSet(),
                radiusM = r[6].toDouble(),
            )
        }.getOrNull()
    }
}
