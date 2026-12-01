package com.adwd.app.data

import java.time.LocalDateTime
import kotlin.random.Random

/** 어르신 앱 첫 화면의 연결 코드 6자리 (09 어르신 홈 → 04 보호자 연동) */
@JvmInline
value class LinkCode(val value: String) {
    init {
        require(isValid(value)) { "연결 코드는 숫자 6자리: $value" }
    }

    /** "482 173" 처럼 3자리씩 띄운 표기 */
    val spaced: String get() = value.chunked(3).joinToString(" ")

    override fun toString(): String = value

    companion object {
        fun isValid(value: String): Boolean = value.length == 6 && value.all { it in '0'..'9' }

        /** 화면 입력값 → 코드. 6자리 숫자가 아니면 null */
        fun parse(value: String): LinkCode? = if (isValid(value)) LinkCode(value) else null
    }
}

/** 어르신 ↔ 보호자 연결 */
data class Link(val elderId: String, val guardianId: String, val linkedAt: LocalDateTime)

/**
 * 연결 저장소 (04 어르신 연동, 08 설정 "연결된 어르신", 09 어르신 홈 코드).
 * 규칙: 어르신 1명당 코드 1개, 보호자 1명은 어르신 1명과 연결 (어르신은 보호자 여러 명 가능).
 */
interface LinkRepository {
    /** 어르신 코드. 처음이면 새로 만들고, 있으면 그 코드를 그대로 */
    fun codeFor(elderId: String): LinkCode

    /** 04 화면: 코드로 어르신 찾기. 없으면 null */
    fun findElderId(code: LinkCode): String?

    /** 04 "연결하기". 코드가 틀리면 IllegalArgumentException */
    fun link(code: LinkCode, guardianId: String, at: LocalDateTime): Link

    fun linkOfGuardian(guardianId: String): Link?
    fun guardiansOf(elderId: String): List<Link>
    fun unlink(guardianId: String): Boolean
}

/**
 * 기기 안 저장 구현 (코드와 연결을 [store]에 저장 → 앱을 껐다 켜도 같은 코드).
 * [fixedCodes]: 데모용으로 미리 정해 둔 코드 (어르신 id → 코드). 이미 저장된 코드가 있으면 그쪽이 우선.
 */
class LocalLinkRepository(
    private val store: KeyValueStore = MemoryStore(),
    private val random: Random = Random.Default,
    fixedCodes: Map<String, LinkCode> = emptyMap(),
) : LinkRepository {

    private val codes = mutableMapOf<String, LinkCode>()   // elderId → code
    private val links = mutableMapOf<String, Link>()       // guardianId → link

    init {
        Rows.decode(store.get(KEY_CODES)).forEach { r ->
            if (r.size >= 2) LinkCode.parse(r[1])?.let { codes[r[0]] = it }
        }
        Rows.decode(store.get(KEY_LINKS)).forEach { r ->
            val at = r.getOrNull(2)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            if (r.size >= 3 && at != null) links[r[0]] = Link(r[1], r[0], at)
        }
        fixedCodes.forEach { (elder, code) ->
            if (elder !in codes && code !in codes.values) codes[elder] = code
        }
        require(codes.values.toSet().size == codes.size) { "어르신마다 코드가 달라야 함" }
        save()
    }

    override fun codeFor(elderId: String): LinkCode =
        codes[elderId] ?: run {
            var c: LinkCode
            do {
                c = LinkCode(random.nextInt(0, 1_000_000).toString().padStart(6, '0'))
            } while (c in codes.values)
            codes[elderId] = c
            save()
            c
        }

    override fun findElderId(code: LinkCode): String? = codes.entries.firstOrNull { it.value == code }?.key

    override fun link(code: LinkCode, guardianId: String, at: LocalDateTime): Link {
        val elderId = requireNotNull(findElderId(code)) { "이 코드의 계정을 찾지 못했어요" }
        return Link(elderId, guardianId, at).also {
            links[guardianId] = it
            save()
        }
    }

    override fun linkOfGuardian(guardianId: String): Link? = links[guardianId]

    override fun guardiansOf(elderId: String): List<Link> = links.values.filter { it.elderId == elderId }

    override fun unlink(guardianId: String): Boolean = (links.remove(guardianId) != null).also { if (it) save() }

    private fun save() {
        store.put(KEY_CODES, Rows.encode(codes.map { (elder, code) -> listOf(elder, code.value) }))
        store.put(KEY_LINKS, Rows.encode(links.values.map { listOf(it.guardianId, it.elderId, it.linkedAt.toString()) }))
    }

    private companion object {
        const val KEY_CODES = "link.codes"
        const val KEY_LINKS = "link.links"
    }
}
