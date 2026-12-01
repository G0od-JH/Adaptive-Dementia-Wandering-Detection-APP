package com.adwd.app.ui.screens.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adwd.app.data.DemoSeed
import com.adwd.app.data.LoginResult
import com.adwd.app.ui.components.AdwdLogo
import com.adwd.app.ui.components.AdwdTextField
import com.adwd.app.ui.components.PrimaryButton
import com.adwd.app.ui.theme.AdwdColors
import com.adwd.app.ui.theme.AdwdType

/**
 * 02 로그인. 보호자와 어르신 모두 각자 계정으로 로그인한다.
 * 서버 없이 계정은 이 기기 안에 저장된다 (민규 AccountSession). 그래서 아이디·비밀번호 찾기는 없다.
 * 로그인 상태는 항상 유지된다 (직접 로그아웃하기 전엔 앱을 다시 켜도 그대로) → 따로 "로그인 상태 유지" 체크는 없음.
 * @param onLogin 아이디·비밀번호 확인 (ViewModel.login)
 * @param onLoggedIn 성공 후 이동. firstLogin = 역할·동의를 아직 안 했으면 true (가입 후 03을 안 끝낸 계정)
 */
@Composable
fun LoginScreen(
    onLogin: (id: String, password: String) -> LoginResult,
    onLoggedIn: (firstLogin: Boolean) -> Unit,
    onSignup: () -> Unit,
) {
    var id by rememberSaveable { mutableStateOf(DemoSeed.GUARDIAN_ID) }
    var pw by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(AdwdColors.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 24.dp, end = 24.dp, top = 44.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AdwdLogo(size = 52.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("ADWD", style = AdwdType.TitleLarge.copy(letterSpacing = 1.sp), color = AdwdColors.Purple)
                Text("로그인", style = AdwdType.BodySmall.copy(fontSize = 14.sp), color = AdwdColors.Slate)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AdwdTextField(id, { id = it; error = null }, Modifier.fillMaxWidth(), label = "아이디")
            AdwdTextField(pw, { pw = it; error = null }, Modifier.fillMaxWidth(), label = "비밀번호", isPassword = true)
            error?.let { Text(it, style = AdwdType.BodySmallStrong, color = AdwdColors.Level3) }
            // 발표 시연용 안내 (서버가 없어서 데모 계정이 앱 안에 들어 있음)
            Text(
                "데모 계정: 보호자 ${DemoSeed.GUARDIAN_ID} · 어르신 ${DemoSeed.ELDER_ID} (비밀번호 ${DemoSeed.PASSWORD})",
                style = AdwdType.Caption, color = AdwdColors.Slate,
            )
        }

        PrimaryButton(
            "로그인",
            onClick = {
                when (val r = onLogin(id, pw)) {
                    is LoginResult.Success -> onLoggedIn(r.account.isFirstLogin)
                    is LoginResult.Failure -> error = r.message
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = id.isNotBlank() && pw.isNotEmpty(),
        )

        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Text("아직 계정이 없나요?", style = AdwdType.BodySmall.copy(fontSize = 14.sp), color = AdwdColors.Slate)
            Spacer(Modifier.width(16.dp))
            Text(
                "회원가입",
                style = AdwdType.BodySmallStrong.copy(fontSize = 14.sp, textDecoration = TextDecoration.Underline),
                color = AdwdColors.Purple,
                modifier = Modifier.clickable(onClick = onSignup),
            )
        }
        Spacer(Modifier.height(0.dp))
    }
}
