package com.adwd.app.data

import java.security.MessageDigest
import java.time.LocalDateTime

/** 03 사용자 선택 화면의 역할 */
enum class UserRole(val label: String) { GUARDIAN("보호자"), ELDER("어르신") }

/**
 * 앱 안 계정 (02 로그인, 02-1 회원가입, 03 사용자 선택·동의).
 * 비밀번호는 원문을 두지 않고 해시만 둔다. 해시는 밖에서 못 읽고 [checkPassword]로만 확인한다 (캡슐화).
 * 서버가 없어서 계정은 이 기기 안에서만 쓰인다 (Firebase 등 서버 연동은 확장 과제).
 */
class UserAccount private constructor(
    val id: String,
    private val passwordHash: String,
    /** 처음 로그인한 뒤 03에서 고르기 전까지 null */
    val role: UserRole? = null,
    /** 위치정보 수집·이용 동의 시각. 동의 전이면 null */
    val locationAgreedAt: LocalDateTime? = null,
) {
    /** 처음 로그인한 계정이면 true → 03 사용자 선택·동의 화면으로 */
    val isFirstLogin: Boolean get() = role == null || locationAgreedAt == null

    fun checkPassword(raw: String): Boolean = passwordHash == hash(id, raw)

    fun withRole(role: UserRole, agreedAt: LocalDateTime): UserAccount =
        UserAccount(id, passwordHash, role, agreedAt)

    override fun toString(): String = "UserAccount(id=$id, role=$role)"

    companion object {
        fun create(id: String, rawPassword: String): UserAccount = UserAccount(id, hash(id, rawPassword))

        /** 아이디를 섞은(salt) SHA-256 */
        private fun hash(id: String, raw: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest("$id:$raw".toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}

/** 08 설정: 경보 단계별로 알릴지 (주의 · 경고 · 긴급). 판단 기준 수치는 여기 없다 (C++ Thresholds.h) */
data class AlertSettings(
    val notifyCaution: Boolean = true,
    val notifyWarning: Boolean = true,
    val notifyEmergency: Boolean = true,
)
