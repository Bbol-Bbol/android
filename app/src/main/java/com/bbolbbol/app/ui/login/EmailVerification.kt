package com.bbolbbol.app.ui.login

import android.util.Patterns
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.bbolbbol.app.data.ApiException
import com.bbolbbol.app.data.EmailConfirmRequest
import com.bbolbbol.app.data.EmailSendRequest
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.apiCall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.seconds

// 회원가입(SignUpScreen)과 비밀번호 재설정(ResetPasswordScreen)이 같이 쓰는 이메일 인증 코드.
//   1. 이메일 입력 → [인증 코드 받기]   POST /auth/email-verifications
//   2. 인증 코드 입력 → [확인]          POST /auth/email-verifications/confirm → verificationToken (30분, 1회용)
// 화면마다 다른 부분(안내 문구, 발송 에러 문구, 발송 전 확인)은 각 화면에 남겨 둠

const val EMAIL_CODE_LENGTH = 6

/** 서버 재발송 쿨다운 기본값. EMAIL429 응답에는 남은 시간이 없어서, 그때는 누른 시점부터 이 값으로 잼 */
const val DEFAULT_RESEND_SECONDS = 60

internal fun isValidEmail(email: String) = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()

/** 인증 코드 입력창에는 숫자만, 6자리까지 */
internal fun sanitizeEmailCode(value: String) = value.filter(Char::isDigit).take(EMAIL_CODE_LENGTH)

/**
 * 코드 확인(POST /auth/email-verifications/confirm) 실패 문구.
 * 틀리면 EMAIL4001, 5번 틀리거나 10분이 지나면 EMAIL4002(코드를 다시 받아야 함).
 * EMAIL429는 발송에서도 오지만 응답만으로는 구분이 안 돼서, 발송 쪽 문구는 각 화면에서 따로 바꿈
 */
private fun confirmCodeErrorMessage(e: Throwable): String? = when ((e as? ApiException)?.code) {
    "EMAIL4001" -> {
        val remaining = (e.data as? JsonObject)
            ?.get("remainingAttempts")?.jsonPrimitive?.intOrNull
        if (remaining != null) "인증 코드가 일치하지 않아요. (남은 횟수 ${remaining}번)" else "인증 코드가 일치하지 않아요."
    }
    "EMAIL4002" -> "인증 코드가 만료됐거나 입력 횟수를 넘었어요. 코드를 다시 받아 주세요."
    "EMAIL429" -> "인증 시도가 너무 많아요. 잠시 후 다시 시도해 주세요."
    else -> e.message
}

/**
 * [sendEmailCode]의 결과. 상태 모양이 화면마다 달라서 상태 갱신은 각 화면이 함
 * @property sent 새 코드를 보냄 → 코드 입력창을 열고 입력한 코드는 비움
 * @property openCodeInput 못 보냈어도 코드 입력창은 열어 둠 (EMAIL429)
 * @property error 화면에 보여 줄 문구. 보냈으면 null
 */
internal data class SendCodeResult(val sent: Boolean, val openCodeInput: Boolean, val error: String?)

/**
 * 인증 코드 발송(POST /auth/email-verifications). 처음 보낼 때와 [코드 다시 받기] 둘 다 이걸 부름.
 * 1분에 1번, 하루 5번 넘으면 EMAIL429. 성공·EMAIL429 모두 resendTimer를 다시 시작함
 *
 * EMAIL429 = 같은 이메일로 1분 안에 또 보냈거나 하루 5번을 넘음.
 * 먼저 받은 코드는 서버에 10분 동안 남아 있을 수 있으니, 새로 못 보내더라도 코드 입력창은 열어 준다.
 * 그 코드가 이미 만료됐거나 없으면 코드 확인 때 서버가 EMAIL4002를 주고,
 * 화면에는 "코드를 다시 받아 주세요"가 나온다. 10분인지 1분인지는 앱이 아니라 서버가 판단한다.
 *
 * @param errorMessage 발송 실패 문구. 화면마다 문구가 달라서 각 화면이 넘김
 */
internal suspend fun sendEmailCode(
    email: String,
    purpose: String,
    resendTimer: ResendTimer,
    errorMessage: (Throwable) -> String?,
): SendCodeResult =
    apiCall { Network.api.sendEmailCode(EmailSendRequest(email, purpose)) }.fold(
        onSuccess = { res ->
            resendTimer.start(res.resendAvailableIn.toInt())
            SendCodeResult(sent = true, openCodeInput = true, error = null)
        },
        onFailure = { e ->
            val limited = (e as? ApiException)?.code == "EMAIL429"
            // EMAIL429 응답에는 남은 시간이 없어서, 누른 시점부터 기본 쿨다운으로 다시 잼
            if (limited) resendTimer.start(DEFAULT_RESEND_SECONDS)
            SendCodeResult(sent = false, openCodeInput = limited, error = errorMessage(e))
        },
    )

/**
 * [confirmEmailCode]의 결과. 상태 갱신은 [SendCodeResult]처럼 각 화면이 함
 * @property verificationToken 확인에 성공하면 받는 토큰(30분, 1회용). 실패하면 null
 * @property error 화면에 보여 줄 문구. 성공하면 null
 */
internal data class ConfirmCodeResult(val verificationToken: String?, val error: String?)

/**
 * 인증 코드 확인(POST /auth/email-verifications/confirm).
 * 틀리면 EMAIL4001, 5번 틀리거나 10분이 지나면 EMAIL4002(코드를 다시 받아야 함).
 * 성공하면 더 이상 다시 받을 일이 없으니 resendTimer를 멈춤.
 * 실패 문구는 두 화면이 같아서 [confirmCodeErrorMessage]를 그대로 씀
 */
internal suspend fun confirmEmailCode(
    email: String,
    purpose: String,
    code: String,
    resendTimer: ResendTimer,
): ConfirmCodeResult =
    apiCall { Network.api.confirmEmailCode(EmailConfirmRequest(email, purpose, code)) }.fold(
        onSuccess = { res ->
            resendTimer.cancel()
            ConfirmCodeResult(verificationToken = res.verificationToken, error = null)
        },
        onFailure = { e -> ConfirmCodeResult(verificationToken = null, error = confirmCodeErrorMessage(e)) },
    )

/** [코드 다시 받기]까지 남은 초를 1초마다 onTick으로 알려 줌. 새로 start하면 이전 타이머는 취소 */
internal class ResendTimer(
    private val scope: CoroutineScope,
    private val onTick: (secondsLeft: Int) -> Unit,
) {
    private var job: Job? = null

    fun start(seconds: Int) {
        job?.cancel()
        job = scope.launch {
            for (left in seconds downTo 0) {
                onTick(left)
                if (left > 0) delay(1.seconds)
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }
}

/** 이메일 입력 + [인증 코드 받기] / [이메일 변경] */
@Composable
internal fun EmailInputSection(
    intro: String,
    email: String,
    codeSent: Boolean,
    verified: Boolean,
    loading: Boolean,
    error: String?,
    onEmailChange: (String) -> Unit,
    onSendCode: () -> Unit,
    onChangeEmail: () -> Unit,
) {
    Text(
        intro,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = email,
        onValueChange = onEmailChange,
        label = { Text("이메일") },
        singleLine = true,
        enabled = !codeSent, // 코드를 보낸 뒤에는 잠금. 바꾸려면 [이메일 변경]
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    if (!codeSent) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = onSendCode,
            enabled = !loading && isValidEmail(email),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (loading) "보내는 중..." else "인증 코드 받기")
        }
    } else if (!verified) {
        TextButton(onClick = onChangeEmail, enabled = !loading) {
            Text("이메일 변경")
        }
    }
}

/** 인증 코드 입력 + 확인 + [코드 다시 받기]. 인증이 끝나면 완료 문구만 남음 */
@Composable
internal fun EmailCodeSection(
    sentMessage: String,
    code: String,
    verified: Boolean,
    resendIn: Int,
    loading: Boolean,
    error: String?,
    onCodeChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onResend: () -> Unit,
) {
    Text(
        if (verified) "✓ 이메일 인증이 완료됐어요." else sentMessage,
        style = MaterialTheme.typography.bodyMedium,
        color = if (verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (verified) return

    OutlinedTextField(
        value = code,
        onValueChange = onCodeChange,
        label = { Text("인증 코드 ${EMAIL_CODE_LENGTH}자리") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(
        onClick = onConfirm,
        enabled = !loading && code.length == EMAIL_CODE_LENGTH,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (loading) "확인 중..." else "확인")
    }
    TextButton(
        onClick = onResend,
        enabled = !loading && resendIn == 0,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (resendIn > 0) "코드 다시 받기 (${resendIn}초)" else "코드 다시 받기")
    }
}
