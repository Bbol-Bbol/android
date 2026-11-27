package com.bbolbbol.app.ui.login

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.bbolbbol.app.data.PasswordResetRequest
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

//   1. 이메일 입력 → [인증 코드 받기]        POST /auth/email-verifications (purpose=PASSWORD_RESET)
//   2. (codeSent)  인증 코드 입력창이 아래에 나옴 → [확인]   POST /auth/email-verifications/confirm → verificationToken
//   3. (verified)  새 비밀번호 입력창이 아래에 나옴 → [비밀번호 변경]   POST /auth/password-reset
//   4. (done)      완료 안내 → 로그인 화면으로

private const val PURPOSE = "PASSWORD_RESET"

/** api-docs 규칙: 8~20자, 영문·숫자·특수문자를 각각 1개 이상, 공백 없는 ASCII 문자만 */
data class PasswordRules(
    val length: Boolean,
    val letter: Boolean,
    val digit: Boolean,
    val special: Boolean,
    val allowedChars: Boolean,
) {
    val allPassed get() = length && letter && digit && special && allowedChars

    companion object {
        // 서버 정규식: ^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[!-/:-@\[-`{-~])[!-~]{8,20}$
        fun of(pw: String) = PasswordRules(
            length = pw.length in 8..20,
            letter = pw.any { it in 'A'..'Z' || it in 'a'..'z' },
            digit = pw.any { it in '0'..'9' },
            special = pw.any { it in '!'..'~' && !it.isLetterOrDigit() },
            allowedChars = pw.isNotEmpty() && pw.all { it in '!'..'~' },
        )
    }
}

data class ResetPasswordUiState(
    val email: String = "",
    val code: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val codeSent: Boolean = false, // true면 이메일 아래에 인증 코드 입력창이 보임
    val verified: Boolean = false, // true면 그 아래에 새 비밀번호 입력창이 보임
    val done: Boolean = false, // 비밀번호 변경 완료
    val verificationToken: String? = null, // 코드 확인에 성공하면 받음. 30분 동안 한 번만 쓸 수 있음
    val resendIn: Int = 0, // 코드를 다시 보낼 수 있을 때까지 남은 초 (서버 기본 60초)
    val loading: Boolean = false,
    val error: String? = null,
) {
    val isEmailValid get() = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val passwordRules get() = PasswordRules.of(newPassword)
    val passwordsMatch get() = newPassword == confirmPassword
}

class ResetPasswordViewModel : ViewModel() {
    private val _ui = MutableStateFlow(ResetPasswordUiState())
    val ui = _ui.asStateFlow()

    private var resendTimer: Job? = null

    fun onEmailChange(value: String) =
        _ui.update { it.copy(email = value, error = null) }

    fun onCodeChange(value: String) =
        _ui.update { it.copy(code = value.filter(Char::isDigit).take(6), error = null) }

    fun onNewPasswordChange(value: String) = _ui.update { it.copy(newPassword = value, error = null) }

    fun onConfirmPasswordChange(value: String) = _ui.update { it.copy(confirmPassword = value, error = null) }

    /** 처음 보낼 때와 [코드 다시 받기] 둘 다 이걸 부름. 1분에 1번, 하루 5번 넘으면 EMAIL429 */
    fun sendCode() {
        val email = _ui.value.email.trim()
        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            apiCall { Network.api.sendEmailCode(EmailSendRequest(email, PURPOSE)) }
                .onSuccess { res ->
                    _ui.update { it.copy(codeSent = true, code = "") }
                    startResendTimer(res.resendAvailableIn.toInt())
                }
                .onFailure { e ->
                    val limited = (e as? ApiException)?.code == "EMAIL429"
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
            apiCall { Network.api.confirmEmailCode(EmailConfirmRequest(state.email.trim(), PURPOSE, state.code)) }
                .onSuccess { res ->
                    resendTimer?.cancel()
                    _ui.update { it.copy(verified = true, verificationToken = res.verificationToken, resendIn = 0) }
                }
                .onFailure { e -> _ui.update { it.copy(code = "", error = confirmErrorMessage(e)) } }
            _ui.update { it.copy(loading = false) }
        }
    }

    /** 성공하면 서버가 모든 기기의 refresh token을 지움 → 새 비밀번호로 다시 로그인해야 함 */
    fun resetPassword() {
        val state = _ui.value
        val token = state.verificationToken ?: return
        if (!state.passwordRules.allPassed || !state.passwordsMatch) return

        _ui.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            apiCall { Network.api.resetPassword(PasswordResetRequest(token, state.newPassword)) }
                .onSuccess { _ui.update { it.copy(done = true) } }
                .onFailure { e ->
                    if ((e as? ApiException)?.code == "EMAIL4003") {
                        // 인증 후 30분이 지났거나 이미 쓴 토큰 → 이메일 인증부터 다시
                        _ui.update {
                            ResetPasswordUiState(
                                email = it.email,
                                error = "인증 시간이 지났어요. 이메일 인증을 다시 해 주세요.",
                            )
                        }
                    } else {
                        _ui.update { it.copy(error = e.message) }
                    }
                }
            _ui.update { it.copy(loading = false) }
        }
    }

    /** EMAIL429(코드 발송) **/
    private fun sendErrorMessage(e: Throwable): String? = when ((e as? ApiException)?.code) {
        "EMAIL429" -> "조금 전에 보낸 코드가 있을 수 있어요. 1분 뒤에 다시 시도해 주세요."
        else -> e.message
    }

    /** EMAIL4001, EMAIL4002, EMAIL429(코드 확인) **/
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

    /** 이메일을 잘못 적었을 때. 코드·비밀번호 입력창을 닫고 이메일부터 다시 */
    fun changeEmail() {
        resendTimer?.cancel()
        _ui.update {
            ResetPasswordUiState(email = it.email)
        }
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
fun ResetPasswordScreen(
    onBack: () -> Unit,
    onDone: () -> Unit = onBack,
    vm: ResetPasswordViewModel = viewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // 뒤로가기는 스크롤 영역 밖에 고정. 내용은 이 아래에서만 스크롤돼서 겹치지 않음
        if (!ui.done) {
            IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
            }
        } else {
            Spacer(Modifier.height(64.dp)) // 버튼이 있을 때와 같은 높이로 맞춤
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("비밀번호 재설정", style = MaterialTheme.typography.headlineMedium)

            if (ui.done) {
                DoneSection(onDone)
            } else {
                EmailSection(ui, vm)
                if (ui.codeSent) CodeSection(ui, vm)
                if (ui.verified) PasswordSection(ui, vm)
            }
        }
    }
}

@Composable
private fun EmailSection(ui: ResetPasswordUiState, vm: ResetPasswordViewModel) {
    Text(
        "가입한 이메일을 입력하면 인증 코드를 보내 드려요.",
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
private fun CodeSection(ui: ResetPasswordUiState, vm: ResetPasswordViewModel) {
    // 가입 여부를 숨기려고 서버는 가입 안 된 이메일에도 성공을 줌(메일은 안 감). 그래서 "가입된 이메일이라면"이라고 씀
    Text(
        if (ui.verified) "✓ 이메일 인증이 완료됐어요."
        else "가입된 이메일이라면 6자리 인증 코드를 보냈어요. 10분 안에 입력해 주세요.",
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
private fun PasswordSection(ui: ResetPasswordUiState, vm: ResetPasswordViewModel) {
    val rules = ui.passwordRules
    val mismatch = ui.confirmPassword.isNotEmpty() && !ui.passwordsMatch

    Text(
        "새 비밀번호를 입력해 주세요.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = ui.newPassword,
        onValueChange = vm::onNewPasswordChange,
        label = { Text("새 비밀번호") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        RuleRow("8~20자", rules.length)
        RuleRow("영문 포함", rules.letter)
        RuleRow("숫자 포함", rules.digit)
        RuleRow("특수문자 포함", rules.special)
        RuleRow("공백·한글 없이", rules.allowedChars)
    }
    OutlinedTextField(
        value = ui.confirmPassword,
        onValueChange = vm::onConfirmPasswordChange,
        label = { Text("새 비밀번호 확인") },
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
    ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = vm::resetPassword,
        enabled = !ui.loading && rules.allPassed && ui.confirmPassword.isNotEmpty() && ui.passwordsMatch,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (ui.loading) "변경 중..." else "비밀번호 변경")
    }
}

@Composable
private fun RuleRow(label: String, passed: Boolean) {
    Text(
        text = (if (passed) "✓ " else "· ") + label,
        style = MaterialTheme.typography.bodySmall,
        color = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DoneSection(onDone: () -> Unit) {
    Text(
        "비밀번호를 바꿨어요.\n모든 기기에서 로그아웃되니 새 비밀번호로 다시 로그인해 주세요.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
        Text("로그인하러 가기")
    }
}

