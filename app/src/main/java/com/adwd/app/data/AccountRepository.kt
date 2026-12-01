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

/** 메모리 저장 구현 (앱이 켜져 있는 동안만 남음) */
class InMemoryAccountRepository : AccountRepository {

    private val accounts = mutableMapOf<String, UserAccount>()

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
                SignUpResult.Success(acc)
            }
        }
    }

    override fun login(id: String, password: String): UserAccount? =
        accounts[id.trim()]?.takeIf { it.checkPassword(password) }

    override fun chooseRole(id: String, role: UserRole, agreedAt: LocalDateTime): UserAccount {
        val acc = requireNotNull(accounts[id]) { "없는 계정: $id" }
        return acc.withRole(role, agreedAt).also { accounts[id] = it }
    }

    override fun find(id: String): UserAccount? = accounts[id]

    companion object {
        const val ID_MIN = 3
        const val ID_MAX = 20
        const val PW_MIN = 4

        /** 아이디 규칙에 어긋나면 화면 문구, 맞으면 null */
        fun idError(id: String): String? {
            val t = id.trim()
            return if (t.length in ID_MIN..ID_MAX && t.none { it.isWhitespace() }) null
            else "아이디는 공백 없이 $ID_MIN~${ID_MAX}자로 만들어 주세요"
        }
    }
}
