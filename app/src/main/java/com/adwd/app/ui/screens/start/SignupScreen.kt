package com.adwd.app.ui.screens.start

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adwd.app.data.InMemoryAccountRepository
import com.adwd.app.data.SignUpResult
import com.adwd.app.ui.components.AdwdTextField
import com.adwd.app.ui.components.BackHeader
import com.adwd.app.ui.components.PrimaryButton
import com.adwd.app.ui.components.SecondaryButton
import com.adwd.app.ui.theme.AdwdColors
import com.adwd.app.ui.theme.AdwdType

/**
 * 02-1 회원가입. 아이디 중복 확인 + 비밀번호 확인. 서버가 없어서 이메일 인증은 없다.
 * 규칙: 아이디 공백 없이 3~20자, 비밀번호 4자 이상 (민규 InMemoryAccountRepository).
 * @param isIdAvailable "중복 확인" (ViewModel.isIdAvailable)
 * @param onSignUp "가입하기" (ViewModel.signUp). 실패하면 문구를 화면에 보여준다
 */
@Composable
fun SignupScreen(
    onBack: () -> Unit,
    isIdAvailable: (String) -> Boolean,
    onSignUp: (id: String, password: String, passwordConfirm: String) -> SignUpResult,
    onDone: () -> Unit,
) {
    var id by rememberSaveable { mutableStateOf("") }
    var pw by rememberSaveable { mutableStateOf("") }
    var pw2 by rememberSaveable { mutableStateOf("") }
    var idChecked by rememberSaveable { mutableStateOf(false) }
    /** 중복 확인·가입 실패 문구 */
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val pwMatch = pw.isNotEmpty() && pw == pw2
    val okStyle = AdwdType.Label.copy(fontSize = 12.5.sp)

    Column(
        Modifier
            .fillMaxSize()
            .background(AdwdColors.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(top = 4.dp, bottom = 36.dp),
    ) {
        BackHeader("회원가입", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Text("ADWD에서 사용할\n아이디를 만들어요", style = AdwdType.TitleLarge, color = AdwdColors.Purple)
            Spacer(Modifier.height(16.dp))

            Text("아이디", style = AdwdType.BodySmallStrong, color = AdwdColors.Slate)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdwdTextField(id, { id = it; idChecked = false; error = null }, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                SecondaryButton(
                    "중복 확인",
                    onClick = {
                        idChecked = isIdAvailable(id)
                        error = if (idChecked) null else InMemoryAccountRepository.idError(id) ?: "이미 있는 아이디예요"
                    },
                    modifier = Modifier.width(82.dp), height = 52.dp, textStyle = AdwdType.BodySmallStrong.copy(fontSize = 14.sp),
                )
            }
            if (idChecked) Text("사용할 수 있는 아이디예요", style = okStyle, color = AdwdColors.Slate)

            Spacer(Modifier.height(8.dp))
            AdwdTextField(pw, { pw = it; error = null }, Modifier.fillMaxWidth(), label = "비밀번호 (4자 이상)", isPassword = true)
            Spacer(Modifier.height(8.dp))
            AdwdTextField(pw2, { pw2 = it; error = null }, Modifier.fillMaxWidth(), label = "비밀번호 확인", isPassword = true)
            if (pw2.isNotEmpty()) {
                Text(if (pwMatch) "비밀번호가 같아요" else "비밀번호가 달라요", style = okStyle, color = if (pwMatch) AdwdColors.Slate else AdwdColors.Level3)
            }
        }
        error?.let {
            Text(it, style = okStyle, color = AdwdColors.Level3)
            Spacer(Modifier.height(8.dp))
        }
        PrimaryButton(
            "가입하기",
            onClick = {
                when (val r = onSignUp(id, pw, pw2)) {
                    is SignUpResult.Success -> onDone()
                    is SignUpResult.Failure -> error = r.message
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = idChecked && pwMatch,
        )
    }
}
