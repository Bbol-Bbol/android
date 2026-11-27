package com.bbolbbol.app.ui.login

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.EmailConfirmRequest
import com.bbolbbol.app.data.EmailSendRequest
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.SignupRequest
import com.bbolbbol.app.data.TokenStore
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

//   1. 이메일 입력 → [인증 코드 받기]
//        GET /auth/email-availability (카카오 가입 여부까지 알려주려고 먼저 확인)
//        POST /auth/email-verifications (purpose=SIGNUP)
//   2. (codeSent) 인증 코드 입력 → [확인]   POST /auth/email-verifications/confirm → verificationToken (30분, 1회용)
//   3. (verified) 비밀번호 + 닉네임 [중복 확인] → [가입하기]
//        GET /auth/nickname-availability
//        POST /auth/signup → 토큰 저장 → 온보딩 (가입 응답의 isNewUser는 항상 true)

private const val SIGNUP_PURPOSE = "SIGNUP"

/** api-docs 규칙: 2~10자 한글·영문·숫자 */
private val NICKNAME_REGEX = Regex("^[가-힣a-zA-Z0-9]{2,10}$")

data class SignupUiState(
    val email: String = "",
    val code: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val nickname: String = "",
    val codeSent: Boolean = false, // true면 이메일 아래에 인증 코드 입력창이 보임
    val verified: Boolean = false, // true면 그 아래에 비밀번호·닉네임 입력창이 보임
    val verificationToken: String? = null, // 코드 확인에 성공하면 받음. 30분 동안 한 번만 쓸 수 있음
    val resendIn: Int = 0, // 코드를 다시 보낼 수 있을 때까지 남은 초 (서버 기본 60초)
    val checkedNickname: String? = null, // 중복 확인을 통과한 닉네임. 입력이 이것과 다르면 다시 확인해야 함
    val nicknameError: String? = null,
    val checkingNickname: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val isEmailValid get() = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val passwordRules get() = PasswordRules.of(password) // ResetPasswordScreen.kt에 있는 것 재사용
    val passwordsMatch get() = password == confirmPassword
    val isNicknameFormatValid get() = NICKNAME_REGEX.matches(nickname)
    val isNicknameChecked get() = checkedNickname != null && checkedNickname == nickname
    val canSubmit
        get() = verificationToken != null &&
                passwordRules.allPassed && confirmPassword.isNotEmpty() && passwordsMatch &&
                isNicknameChecked
}

class SignupViewModel : ViewModel() {
    private val _ui = MutableStateFlow(SignupUiState())
    val ui = _ui.asStateFlow()

    private var resendTimer: Job? = null

    fun onEmailChange(value: String) =
        _ui.update { it.copy(email = value, error = null) }

    fun onCodeChange(value: String) =
        _ui.update { it.copy(code = value.filter(Char::isDigit).take(6), error = null) }

    fun onPasswordChange(value: String) = _ui.update { it.copy(password = value, error = null) }

    fun onConfirmPasswordChange(value: String) = _ui.update { it.copy(confirmPassword = value, error = null) }

    fun onNicknameChange(value: String) =
        _ui.update { it.copy(nickname = value, nicknameError = null, error = null) }

    /** 처음 보낼 때와 [코드 다시 받기] 둘 다 이걸 부름. 1분에 1번, 하루 5번 넘으면 EMAIL429 */
    fun sendCode() {
        val email = _ui.value.email.trim()
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            // 가입된 이메일이면 발송 API도 USER409를 주지만, 카카오로 가입한 건지까지는 알 수 없어서 먼저 확인.
            // 이 확인이 실패해도(네트워크 등) 그냥 발송을 시도함 → 발송 API가 USER409로 막아 줌
            val taken = apiCall { Network.api.emailAvailability(email) }.getOrNull()?.takeIf { !it.available }
            if (taken != null) {
                _ui.update { it.copy(loading = false, error = emailTakenMessage(taken.reason)) }
                return@launch
            }

            apiCall { Network.api.sendEmailCode(EmailSendRequest(email, SIGNUP_PURPOSE)) }
                .onSuccess { res ->
                    _ui.update { it.copy(codeSent = true, code = "") }
                    startResendTimer(res.resendAvailableIn.toInt())
                }
                .onFailure { e ->
                    _ui.update {
                        it.copy(error = sendErrorMessage(e))
                    }
                }
            _ui.update { it.copy(loading = false) }
        }
    }

    /** 틀리면 EMAIL4001, 5번 틀리거나 10분이 지나면 EMAIL4002(코드를 다시 받아야 함) */
    fun confirmCode() {
        val state = _ui.value
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            apiCall { Network.api.confirmEmailCode(EmailConfirmRequest(state.email.trim(), SIGNUP_PURPOSE, state.code)) }
                .onSuccess { res ->
                    resendTimer?.cancel()
                    _ui.update { it.copy(verified = true, verificationToken = res.verificationToken, resendIn = 0) }
                }
                .onFailure { e -> _ui.update { it.copy(code = "", error = confirmErrorMessage(e)) } }
            _ui.update { it.copy(loading = false) }
        }
    }

    /** 가입 전에 닉네임을 쓸 수 있는지 확인. 확인한 닉네임을 checkedNickname에 기억함 */
    fun checkNickname() {
        val nickname = _ui.value.nickname
        _ui.update { it.copy(checkingNickname = true, nicknameError = null) }
        viewModelScope.launch {
            apiCall { Network.api.nicknameAvailability(nickname) }
                .onSuccess { res ->
                    _ui.update {
                        when {
                            it.nickname != nickname -> it // 확인하는 사이 입력이 바뀜. 결과는 버림
                            res.available -> it.copy(checkedNickname = nickname)
                            else -> it.copy(nicknameError = nicknameReasonMessage(res.reason))
                        }
                    }
                }
                .onFailure { e -> _ui.update { it.copy(nicknameError = e.message) } }
            _ui.update { it.copy(checkingNickname = false) }
        }
    }

    /** 성공하면 바로 로그인된 상태(토큰 저장)가 되고, 다음 단계는 온보딩 */
    fun signup(onSuccess: () -> Unit) {
        val state = _ui.value
        val token = state.verificationToken ?: return
        if (!state.canSubmit) return

        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            apiCall { Network.api.signup(SignupRequest(token, state.password, state.nickname)) }
                .onSuccess {
                    TokenStore.save(it.accessToken, it.refreshToken)
                    onSuccess()
                }
                .onFailure(::handleSignupError)
            _ui.update { it.copy(loading = false) }
        }
    }

    private fun handleSignupError(e: Throwable) {
        when ((e as? ApiException)?.code) {
            // 인증 후 30분이 지났거나 이미 쓴 토큰 → 이메일 인증부터 다시. 입력한 비밀번호·닉네임은 남겨 둠
            "EMAIL4003" -> backToEmailStep("인증 시간이 지났어요. 이메일 인증을 다시 해 주세요.")
            // 인증하는 사이 같은 이메일로 누가 먼저 가입함 (드묾)
            "USER409" -> backToEmailStep("이미 가입된 이메일이에요. 로그인해 주세요.")
            // 중복 확인 뒤에 누가 먼저 그 닉네임을 씀
            "USER4092" -> _ui.update { it.copy(checkedNickname = null, nicknameError = "이미 사용 중인 닉네임이에요.") }
            "USER4001" -> _ui.update { it.copy(checkedNickname = null, nicknameError = "쓸 수 없는 단어가 들어 있어요.") }
            else -> _ui.update { it.copy(error = e.message) }
        }
    }

    private fun backToEmailStep(message: String) {
        resendTimer?.cancel()
        _ui.update {
            it.copy(
                code = "",
                codeSent = false,
                verified = false,
                verificationToken = null,
                resendIn = 0,
                error = message,
            )
        }
    }

    /** 이메일을 잘못 적었을 때. 코드 입력창을 닫고 이메일부터 다시 */
    fun changeEmail() {
        resendTimer?.cancel()
        _ui.update { SignupUiState(email = it.email) }
    }

    // 서버 문구는 명세서 말투라 자주 나오는 코드만 화면용 문구로 바꿈. 나머지는 서버 문구 그대로
    private fun emailTakenMessage(reason: String?) = when (reason) {
        "REGISTERED_WITH_KAKAO" -> "카카오로 가입한 이메일이에요. 카카오 로그인을 이용해 주세요."
        else -> "이미 가입된 이메일이에요. 로그인해 주세요."
    }

    // EMAIL429는 발송과 코드 확인 둘 다에서 오고 응답만으로는 구분이 안 돼서, 호출하는 곳마다 따로 바꿈
    private fun sendErrorMessage(e: Throwable): String? = when ((e as? ApiException)?.code) {
        "USER409" -> "이미 가입된 이메일이에요. 로그인해 주세요."
        "EMAIL429" -> "조금 전에 보낸 코드가 있을 수 있어요. 1분 뒤에 다시 받아 주세요."
        "EMAIL502" -> "메일을 보내지 못했어요. 잠시 후 다시 시도해 주세요."
        else -> e.message
    }

    private fun confirmErrorMessage(e: Throwable): String? = when ((e as? ApiException)?.code) {
        "EMAIL4001" -> {
            val remaining = ((e as ApiException).data as? JsonObject)
                ?.get("remainingAttempts")?.jsonPrimitive?.intOrNull
            if (remaining != null) "인증 코드가 일치하지 않아요. (남은 횟수 ${remaining}번)" else "인증 코드가 일치하지 않아요."
        }
        "EMAIL4002" -> "인증 코드가 만료됐거나 입력 횟수를 넘었어요. 코드를 다시 받아 주세요."
        "EMAIL429" -> "인증 시도가 너무 많아요. 잠시 후 다시 시도해 주세요."
        else -> e.message
    }

    private fun nicknameReasonMessage(reason: String?) = when (reason) {
        "INVALID_FORMAT" -> "2~10자 한글·영문·숫자만 쓸 수 있어요."
        "FORBIDDEN_WORD" -> "쓸 수 없는 단어가 들어 있어요."
        "DUPLICATED" -> "이미 사용 중인 닉네임이에요."
        else -> "쓸 수 없는 닉네임이에요."
    }

    private fun startResendTimer(seconds: Int) {
        resendTimer?.cancel()
        resendTimer = viewModelScope.launch {
            for (left in seconds downTo 0) {
                _ui.update { it.copy(resendIn = left) }
                if (left > 0) delay(1_000)
            }
        }
    }
}

@Composable
fun SignUpScreen(
    onBack: () -> Unit,
    onSignedUp: () -> Unit,
    vm: SignupViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // 뒤로가기는 스크롤 영역 밖에 고정
        IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("회원가입", style = MaterialTheme.typography.headlineMedium)

            EmailSection(ui, vm)
            if (ui.codeSent) CodeSection(ui, vm)
            if (ui.verified) AccountSection(ui, vm, onSignedUp)
        }
    }
}

@Composable
private fun EmailSection(ui: SignupUiState, vm: SignupViewModel) {
    Text(
        "가입할 이메일을 입력하면 인증 코드를 보내 드려요.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = ui.email,
        onValueChange = vm::onEmailChange,
        label = { Text("이메일") },
        singleLine = true,
        enabled = !ui.codeSent, // 코드를 보낸 뒤에는 잠금. 바꾸려면 [이메일 변경]
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    if (!ui.codeSent) {
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = vm::sendCode,
            enabled = !ui.loading && ui.isEmailValid,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (ui.loading) "보내는 중..." else "인증 코드 받기")
        }
    } else if (!ui.verified) {
        TextButton(onClick = vm::changeEmail, enabled = !ui.loading) {
            Text("이메일 변경")
        }
    }
}

@Composable
private fun CodeSection(ui: SignupUiState, vm: SignupViewModel) {
    Text(
        if (ui.verified) "✓ 이메일 인증이 완료됐어요."
        else "6자리 인증 코드를 보냈어요. 10분 안에 입력해 주세요.",
        style = MaterialTheme.typography.bodyMedium,
        color = if (ui.verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (ui.verified) return

    OutlinedTextField(
        value = ui.code,
        onValueChange = vm::onCodeChange,
        label = { Text("인증 코드 6자리") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
    ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = vm::confirmCode,
        enabled = !ui.loading && ui.code.length == 6,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (ui.loading) "확인 중..." else "확인")
    }
    TextButton(
        onClick = vm::sendCode,
        enabled = !ui.loading && ui.resendIn == 0,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (ui.resendIn > 0) "코드 다시 받기 (${ui.resendIn}초)" else "코드 다시 받기")
    }
}

@Composable
private fun AccountSection(ui: SignupUiState, vm: SignupViewModel, onSignedUp: () -> Unit) {
    val rules = ui.passwordRules
    val mismatch = ui.confirmPassword.isNotEmpty() && !ui.passwordsMatch

    // 비밀번호
    OutlinedTextField(
        value = ui.password,
        onValueChange = vm::onPasswordChange,
        label = { Text("비밀번호") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SignupRuleRow("8~20자", rules.length)
        SignupRuleRow("영문 포함", rules.letter)
        SignupRuleRow("숫자 포함", rules.digit)
        SignupRuleRow("특수문자 포함", rules.special)
        SignupRuleRow("공백·한글 없이", rules.allowedChars)
    }
    OutlinedTextField(
        value = ui.confirmPassword,
        onValueChange = vm::onConfirmPasswordChange,
        label = { Text("비밀번호 확인") },
        singleLine = true,
        isError = mismatch,
        supportingText = if (mismatch) {
            { Text("비밀번호가 일치하지 않아요.") }
        } else {
            null
        },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )

    // 닉네임 + [중복 확인]
    val formatInvalid = ui.nickname.isNotEmpty() && !ui.isNicknameFormatValid
    val (nicknameHint, hintIsError, hintIsOk) = when {
        ui.nicknameError != null -> Triple(ui.nicknameError, true, false)
        formatInvalid -> Triple("2~10자 한글·영문·숫자만 쓸 수 있어요.", true, false)
        ui.isNicknameChecked -> Triple("사용할 수 있는 닉네임이에요.", false, true)
        ui.isNicknameFormatValid -> Triple("중복 확인을 해 주세요.", false, false)
        else -> Triple("2~10자 한글·영문·숫자", false, false)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        OutlinedTextField(
            value = ui.nickname,
            onValueChange = vm::onNicknameChange,
            label = { Text("닉네임") },
            singleLine = true,
            isError = hintIsError,
            supportingText = {
                Text(
                    nicknameHint,
                    color = if (hintIsOk) MaterialTheme.colorScheme.primary else Color.Unspecified,
                )
            },
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = vm::checkNickname,
            enabled = !ui.checkingNickname && ui.isNicknameFormatValid && !ui.isNicknameChecked,
            modifier = Modifier
                .padding(top = 8.dp) // 텍스트 필드 라벨 자리만큼 내려서 입력칸과 높이를 맞춤
                .height(56.dp),
        ) {
            Text(if (ui.checkingNickname) "확인 중" else "중복 확인")
        }
    }

    ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = { vm.signup(onSignedUp) },
        enabled = !ui.loading && ui.canSubmit,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (ui.loading) "가입 중..." else "가입하기")
    }
}

// ResetPasswordScreen.kt의 RuleRow와 같음. 거기 것이 private이라 따로 둠 (internal로 바꾸면 합쳐도 됨)
@Composable
private fun SignupRuleRow(label: String, passed: Boolean) {
    Text(
        text = (if (passed) "✓ " else "· ") + label,
        style = MaterialTheme.typography.bodySmall,
        color = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}