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

/** 메모리 저장 구현. [fixedCodes]: 데모용으로 미리 정해 둔 코드 (어르신 id → 코드) */
class InMemoryLinkRepository(
    private val random: Random = Random.Default,
    fixedCodes: Map<String, LinkCode> = emptyMap(),
) : LinkRepository {

    private val codes = fixedCodes.toMutableMap()   // elderId → code
    private val links = mutableMapOf<String, Link>()  // guardianId → link

    init {
        require(codes.values.toSet().size == codes.size) { "어르신마다 코드가 달라야 함" }
    }

    override fun codeFor(elderId: String): LinkCode =
        codes.getOrPut(elderId) {
            var c: LinkCode
            do {
                c = LinkCode(random.nextInt(0, 1_000_000).toString().padStart(6, '0'))
            } while (c in codes.values)
            c
        }

    override fun findElderId(code: LinkCode): String? = codes.entries.firstOrNull { it.value == code }?.key

    override fun link(code: LinkCode, guardianId: String, at: LocalDateTime): Link {
        val elderId = requireNotNull(findElderId(code)) { "이 코드의 계정을 찾지 못했어요" }
        return Link(elderId, guardianId, at).also { links[guardianId] = it }
    }

    override fun linkOfGuardian(guardianId: String): Link? = links[guardianId]

    override fun guardiansOf(elderId: String): List<Link> = links.values.filter { it.elderId == elderId }

    override fun unlink(guardianId: String): Boolean = links.remove(guardianId) != null
}
