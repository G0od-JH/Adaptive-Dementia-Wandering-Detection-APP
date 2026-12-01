package com.adwd.app.data

import java.time.LocalDateTime

/** 회원가입 결과. 실패하면 화면에 그대로 보여줄 문구가 들어 있다 */
sealed class SignUpResult {
    data class Success(val account: UserAccount) : SignUpResult()
    data class Failure(val message: String) : SignUpResult()
}

/** 계정 저장소 (02, 02-1, 03 화면) */
interface AccountRepository {
    /** 02-1 "중복 확인" */
    fun isIdAvailable(id: String): Boolean

    /** 02-1 "가입하기" */
    fun signUp(id: String, password: String, passwordConfirm: String): SignUpResult

    /** 02 "로그인". 아이디·비밀번호가 맞으면 계정, 아니면 null */
    fun login(id: String, password: String): UserAccount?

    /** 03 "시작하기": 역할 + 위치정보 동의 시각 저장 */
    fun chooseRole(id: String, role: UserRole, agreedAt: LocalDateTime): UserAccount

    fun find(id: String): UserAccount?
}

/**
 * 기기 안 저장 구현. [store]가 [PrefsStore]면 앱을 껐다 켜도 남고, [MemoryStore]면 메모리에만 있다.
 * 바뀔 때마다 계정 목록 전체를 다시 쓴다 (계정 수가 적어서 충분).
 */
class LocalAccountRepository(private val store: KeyValueStore = MemoryStore()) : AccountRepository {

    private val accounts: MutableMap<String, UserAccount> =
        Rows.decode(store.get(KEY)).mapNotNull(UserAccount::fromRow).associateBy { it.id }.toMutableMap()

    override fun isIdAvailable(id: String): Boolean = idError(id) == null && id.trim() !in accounts

    override fun signUp(id: String, password: String, passwordConfirm: String): SignUpResult {
        val key = id.trim()
        idError(key)?.let { return SignUpResult.Failure(it) }
        return when {
            key in accounts -> SignUpResult.Failure("이미 있는 아이디예요")
            password.length < PW_MIN -> SignUpResult.Failure("비밀번호는 ${PW_MIN}자 이상이어야 해요")
            password != passwordConfirm -> SignUpResult.Failure("비밀번호가 달라요")
            else -> {
                val acc = UserAccount.create(key, password)
                accounts[key] = acc
                save()
                SignUpResult.Success(acc)
            }
        }
    }

    override fun login(id: String, password: String): UserAccount? =
        accounts[id.trim()]?.takeIf { it.checkPassword(password) }

    override fun chooseRole(id: String, role: UserRole, agreedAt: LocalDateTime): UserAccount {
        val acc = requireNotNull(accounts[id]) { "없는 계정: $id" }
        return acc.withRole(role, agreedAt).also {
            accounts[id] = it
            save()
        }
    }

    override fun find(id: String): UserAccount? = accounts[id]

    private fun save() = store.put(KEY, Rows.encode(accounts.values.map { it.toRow() }))

    companion object {
        private const val KEY = "accounts"
        const val ID_MIN = 3
        const val ID_MAX = 20
        const val PW_MIN = 4

        /** 아이디 규칙에 어긋나면 화면 문구, 맞으면 null */
        fun idError(id: String): String? {
            val t = id.trim()
            return if (t.length in ID_MIN..ID_MAX && t.none { it.isWhitespace() || it.isISOControl() }) null
            else "아이디는 공백 없이 $ID_MIN~${ID_MAX}자로 만들어 주세요"
        }
    }
}
