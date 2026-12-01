package com.adwd.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

/** 민규 데이터 모델 단위 테스트 (Android 없이 JVM에서 돎: ./gradlew :app:testDebugUnitTest) */
class DataModelTest {

    private val now = LocalDateTime.of(2026, 12, 1, 10, 0)

    @Test
    fun 회원가입_중복확인_로그인() {
        val repo = LocalAccountRepository()
        assertTrue(repo.isIdAvailable("guardian02"))
        assertTrue(repo.signUp("guardian02", "pass1", "pass1") is SignUpResult.Success)
        assertFalse(repo.isIdAvailable("guardian02"))
        assertEquals(SignUpResult.Failure("이미 있는 아이디예요"), repo.signUp("guardian02", "pass1", "pass1"))
        assertEquals(SignUpResult.Failure("비밀번호가 달라요"), repo.signUp("other", "pass1", "pass2"))
        assertEquals(SignUpResult.Failure("비밀번호는 4자 이상이어야 해요"), repo.signUp("other", "123", "123"))
        assertTrue(repo.signUp("a b", "pass1", "pass1") is SignUpResult.Failure)   // 공백
        assertFalse(repo.isIdAvailable("ab"))                                       // 3자 미만

        assertNull(repo.login("guardian02", "wrong"))
        val acc = repo.login("guardian02", "pass1")
        assertNotNull(acc)
        assertTrue(acc!!.isFirstLogin)                                              // → 03 화면
        val chosen = repo.chooseRole("guardian02", UserRole.GUARDIAN, now)
        assertFalse(chosen.isFirstLogin)
        assertEquals(UserRole.GUARDIAN, repo.login("guardian02", "pass1")?.role)
        assertFalse(chosen.toString().contains("pass1"))                            // 비밀번호는 밖에 안 보임
    }

    @Test
    fun 연결코드로_어르신과_보호자를_잇는다() {
        val repo = LocalLinkRepository(random = Random(42))
        val code = repo.codeFor("elder_lee")
        assertEquals(code, repo.codeFor("elder_lee"))                               // 같은 어르신은 같은 코드
        assertEquals(6, code.value.length)
        assertEquals("elder_lee", repo.findElderId(code))

        val link = repo.link(code, "guardian02", now)
        assertEquals("elder_lee", link.elderId)
        assertEquals(link, repo.linkOfGuardian("guardian02"))
        assertEquals(1, repo.guardiansOf("elder_lee").size)
        val wrong = if (code.value == "000000") LinkCode("111111") else LinkCode("000000")
        assertThrows(IllegalArgumentException::class.java) { repo.link(wrong, "g2", now) }
        assertThrows(IllegalArgumentException::class.java) { LinkCode("12345") }
        assertNull(LinkCode.parse("12a456"))
        assertEquals("482 173", LinkCode("482173").spaced)
        assertTrue(repo.unlink("guardian02"))
        assertNull(repo.linkOfGuardian("guardian02"))
    }

    @Test
    fun 집은_하나만_있고_삭제할_수_없다() {
        val repo = LocalPlaceRepository()
        val home = repo.upsert(Place(Place.NEW_ID, "집", PlaceType.HOME, 0.0, 0.0))
        val center = repo.upsert(Place(Place.NEW_ID, "○○경로당", PlaceType.SENIOR_CENTER, -350.0, 600.0, setOf(VisitTime.MORNING)))
        assertEquals(2, repo.all().size)
        assertFalse(repo.remove(home.id))
        assertTrue(repo.remove(center.id))

        repo.upsert(Place(Place.NEW_ID, "새 집", PlaceType.HOME, 10.0, 10.0))       // 새 집을 넣으면 예전 집 대체
        assertEquals(1, repo.all().count { it.isHome })
        assertEquals("새 집", repo.home()?.name)
        assertTrue(repo.all().first().isHome)                                       // 집이 맨 앞
        assertThrows(IllegalArgumentException::class.java) {                         // 이름 빈 칸
            repo.upsert(Place(Place.NEW_ID, " ", PlaceType.ETC, 1.0, 1.0))
        }
    }

    @Test
    fun 장소_방문시간대_반경_엔진전달() {
        val center = Place(2, "○○경로당", PlaceType.SENIOR_CENTER, -350.0, 600.0, setOf(VisitTime.MORNING))
        assertTrue(center.isUsualVisitHour(10))
        assertFalse(center.isUsualVisitHour(15))
        assertTrue(center.contains(-350.0, 550.0))
        assertEquals(50.0, center.distanceTo(-350.0, 550.0), 1e-9)
        val known = center.toKnownPlace()                                           // C++ KnownPlace 모양
        assertEquals("○○경로당", known.name)
        assertEquals(-350.0, known.x, 0.0)
        assertEquals(600.0, known.y, 0.0)
    }

    @Test
    fun 데모_세션_로그인_연동_설정_로그아웃() {
        val s = AccountSession.open(MemoryStore()) { now }
        assertTrue(s.login(DemoSeed.GUARDIAN_ID, "틀림") is LoginResult.Failure)
        assertFalse(s.isLoggedIn)

        assertTrue(s.login(DemoSeed.GUARDIAN_ID, DemoSeed.PASSWORD) is LoginResult.Success)
        assertEquals(DemoSeed.ELDER_ID, s.linkedElderId())                          // 데모 보호자는 연결돼 있음
        assertNull(s.myLinkCode())                                                  // 보호자는 코드 없음
        assertEquals(AlertSettings(), s.alertSettings())                            // 기본: 모두 켜짐
        s.saveAlertSettings(AlertSettings(notifyCaution = false))
        assertFalse(s.alertSettings().notifyCaution)
        assertEquals(2, s.places.all().size)                                        // 집 + 경로당
        s.logout()
        assertFalse(s.isLoggedIn)

        s.login(DemoSeed.ELDER_ID, DemoSeed.PASSWORD)
        assertEquals("482 173", s.myLinkCode()?.spaced)
        assertTrue(s.isLinked)

        // 새 보호자: 가입 → 첫 로그인 → 03 역할 → 04 연동
        assertTrue(s.accounts.signUp("newbie", "abcd", "abcd") is SignUpResult.Success)
        val r = s.login("newbie", "abcd") as LoginResult.Success
        assertTrue(r.account.isFirstLogin)
        assertFalse(s.chooseRole(UserRole.GUARDIAN).isFirstLogin)
        assertFalse(s.isLinked)
        assertNull(s.findElder("000000"))
        assertNull(s.link("12"))
        assertEquals(DemoSeed.ELDER_ID, s.findElder(DemoSeed.LINK_CODE))
        assertNotNull(s.link(DemoSeed.LINK_CODE))
        assertEquals(DemoSeed.ELDER_ID, s.linkedElderId())
    }

    /** 지후 12/1 피드백: 앱을 껐다 켜면 로그아웃·중복 가입·연결 코드 무효 → 기기 안 저장으로 해결 */
    @Test
    fun 앱을_다시_켜도_계정_연결_로그인이_남는다() {
        val store = MemoryStore()                                                   // 기기 저장소 (앱에선 SharedPreferences)
        val first = AccountSession.open(store) { now }
        assertTrue(first.signUpAndLogin("elder_lee", "abcd", "abcd") is SignUpResult.Success)
        assertTrue(first.isLoggedIn)                                                // 가입하면 바로 로그인
        assertTrue(first.current!!.isFirstLogin)                                    // → 03 역할 선택
        first.chooseRole(UserRole.ELDER)
        val code = first.myLinkCode()!!.value
        first.places.upsert(Place(Place.NEW_ID, "공원", PlaceType.PARK, 400.0, 250.0, setOf(VisitTime.AFTERNOON)))
        first.saveAlertSettings(AlertSettings(notifyWarning = false))

        // 앱 종료 후 다시 켬
        val again = AccountSession.open(store) { now }
        assertEquals("elder_lee", again.current?.id)                                // 로그아웃 안 했으면 로그인 유지
        assertEquals(UserRole.ELDER, again.current?.role)
        assertFalse(again.current!!.isFirstLogin)
        assertEquals(code, again.myLinkCode()?.value)                               // 같은 연결 코드
        assertFalse(again.accounts.isIdAvailable("elder_lee"))                      // 중복 가입 막힘
        assertEquals(SignUpResult.Failure("이미 있는 아이디예요"), again.accounts.signUp("elder_lee", "abcd", "abcd"))
        assertEquals(3, again.places.all().size)                                    // 집 + 경로당 + 공원
        assertEquals(setOf(VisitTime.AFTERNOON), again.places.all().first { it.name == "공원" }.visitTimes)
        assertFalse(again.alertSettings().notifyWarning)
        assertEquals(DemoSeed.ELDER_ID, again.links.linkOfGuardian(DemoSeed.GUARDIAN_ID)?.elderId) // 데모 연결 그대로

        // 보호자로 바꿔서 그 코드로 연결
        again.logout()
        assertNull(AccountSession.open(store) { now }.current)                     // 로그아웃은 저장됨
        again.login(DemoSeed.GUARDIAN_ID, DemoSeed.PASSWORD)
        assertEquals("elder_lee", again.findElder(code))
        assertNotNull(again.link(code))

        val third = AccountSession.open(store) { now }
        assertEquals("elder_lee", third.linkedElderId())                           // 연결도 남음
        assertTrue(third.login("elder_lee", "abcd") is LoginResult.Success)
        assertTrue(third.isLinked)                                                  // 어르신 쪽에서도 연결됨
    }
}
