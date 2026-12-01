package com.adwd.app.data

import java.time.LocalDateTime

/** 02 로그인 결과. 실패하면 화면에 그대로 보여줄 문구 */
sealed class LoginResult {
    data class Success(val account: UserAccount) : LoginResult()
    data class Failure(val message: String) : LoginResult()
}

/**
 * 지금 로그인한 사람 기준으로 저장소 4개를 묶어 화면에 주는 창구 (ViewModel이 하나 들고 있음).
 * 화면은 저장소 인터페이스만 알고, 어디에 저장되는지(지금은 메모리)는 모른다.
 *
 * 범위 (12/1 팀 결정): 서버를 띄우지 않는다. 계정·연동은 한 기기 안에서 화면 흐름만 보여주고,
 * 앱을 끄면 처음 상태(데모 계정)로 돌아간다. 실제 서비스라면 Firebase 같은 서버에서
 * 어르신 폰 위치 → 보호자 폰 푸시로 연결한다 (확장 가능성, 보고서 9장).
 */
class AccountSession(
    val accounts: AccountRepository,
    val links: LinkRepository,
    val places: PlaceRepository,
    val settings: SettingsRepository,
    private val clock: () -> LocalDateTime = LocalDateTime::now,
) {
    var current: UserAccount? = null
        private set

    val isLoggedIn: Boolean get() = current != null

    fun login(id: String, password: String): LoginResult {
        val acc = accounts.login(id, password) ?: return LoginResult.Failure("아이디나 비밀번호가 달라요")
        current = acc
        return LoginResult.Success(acc)
    }

    /** 08 로그아웃: 로그인 정보만 지운다 (계정·연결·장소는 그대로) */
    fun logout() {
        current = null
    }

    /** 03 "시작하기" */
    fun chooseRole(role: UserRole): UserAccount {
        val acc = requireLoggedIn()
        return accounts.chooseRole(acc.id, role, clock()).also { current = it }
    }

    /** 09 어르신 홈에 보여줄 내 연결 코드. 어르신이 아니면 null */
    fun myLinkCode(): LinkCode? = current?.takeIf { it.role == UserRole.ELDER }?.let { links.codeFor(it.id) }

    /** 보호자: 연결된 어르신 id / 어르신: 보호자가 한 명이라도 연결됐으면 자기 id */
    fun linkedElderId(): String? {
        val acc = current ?: return null
        return when (acc.role) {
            UserRole.GUARDIAN -> links.linkOfGuardian(acc.id)?.elderId
            UserRole.ELDER -> acc.id.takeIf { links.guardiansOf(it).isNotEmpty() }
            null -> null
        }
    }

    val isLinked: Boolean get() = linkedElderId() != null

    /** 04 화면: 입력한 코드로 어르신 찾기. 6자리가 아니거나 없으면 null */
    fun findElder(code: String): String? = LinkCode.parse(code)?.let { links.findElderId(it) }

    /** 04 "연결하기". 코드가 틀리면 null */
    fun link(code: String): Link? {
        val acc = requireLoggedIn()
        val c = LinkCode.parse(code) ?: return null
        if (links.findElderId(c) == null) return null
        return links.link(c, acc.id, clock())
    }

    fun alertSettings(): AlertSettings = current?.let { settings.alertSettings(it.id) } ?: AlertSettings()

    fun saveAlertSettings(s: AlertSettings) {
        settings.saveAlertSettings(requireLoggedIn().id, s)
    }

    private fun requireLoggedIn(): UserAccount = checkNotNull(current) { "로그인하지 않음" }

    companion object {
        /** 메모리 저장소 + 데모 계정으로 시작 ([DemoSeed]) */
        fun demo(clock: () -> LocalDateTime = LocalDateTime::now): AccountSession {
            val accounts = InMemoryAccountRepository()
            val links = InMemoryLinkRepository(fixedCodes = mapOf(DemoSeed.ELDER_ID to LinkCode(DemoSeed.LINK_CODE)))
            val now = clock()
            DemoSeed.accounts.forEach { (id, role) ->
                accounts.signUp(id, DemoSeed.PASSWORD, DemoSeed.PASSWORD)
                accounts.chooseRole(id, role, now)
            }
            links.link(LinkCode(DemoSeed.LINK_CODE), DemoSeed.GUARDIAN_ID, now)
            return AccountSession(accounts, links, InMemoryPlaceRepository(DemoSeed.places), InMemorySettingsRepository(), clock)
        }
    }
}

/**
 * 발표·테스트용으로 처음부터 들어 있는 데이터. 장소 좌표는 모의 동네(data/README.md)와 같다.
 * 새로 가입한 계정은 03 → 04 연동(코드 482173) → 04-1 장소 순서로 흐름을 볼 수 있다.
 */
object DemoSeed {
    const val GUARDIAN_ID = "guardian01"
    const val ELDER_ID = "elder_kim"
    const val PASSWORD = "1234"
    const val LINK_CODE = "482173"

    val accounts = listOf(GUARDIAN_ID to UserRole.GUARDIAN, ELDER_ID to UserRole.ELDER)

    val places = listOf(
        Place(Place.NEW_ID, "집", PlaceType.HOME, 0.0, 0.0),
        Place(Place.NEW_ID, "○○경로당", PlaceType.SENIOR_CENTER, -350.0, 600.0, setOf(VisitTime.MORNING)),
    )
}
