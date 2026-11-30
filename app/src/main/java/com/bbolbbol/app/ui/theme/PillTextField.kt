package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation

/**
 * 앱 전체에서 같이 쓸 수 있는 알약 모양 입력창 (theme 폴더: PillTabs.kt처럼 여러 화면이 쓰는 공통 부품).
 * 지금 쓰는 곳: 로그인·회원가입 화면 (LoginScreen.kt, SignUpScreen.kt, EmailVerification.kt)
 * 시작 화면의 [이메일로 회원가입] 버튼(FilledTonalButton)과 같은 모양으로 맞춤:
 *   - 모양: CircleShape → 양 끝이 둥근 알약 모양 (버튼과 같음)
 *   - 바탕: secondaryContainer(연보라 0xFFE8E3FF) → FilledTonalButton이 쓰는 색과 같음 (theme/Color.kt)
 *   - 테두리·밑줄 없음: 버튼처럼 색 덩어리만 보이게 indicator(밑줄) 색을 전부 투명으로
 *   - 높이: TextField 기본 최소 56dp → 시작 화면 버튼 높이(56dp)와 같음
 *
 * 쓰는 법: 기존 OutlinedTextField( 를 PillTextField( 로 이름만 바꾸면 됨. 자주 쓰는 인자는 이름이 같음
 * (value, onValueChange, label, singleLine, enabled, isError, supportingText, visualTransformation, keyboardOptions, modifier)
 *
 * 상태별 색:
 *   - 평소/입력 중: 연보라 바탕. 입력 중일 때는 라벨과 커서가 보라(primary)라서 어디에 쓰고 있는지 보임
 *   - 에러(isError = true): 바탕을 연한 빨강(errorContainer)으로 바꿔서 틀린 칸이 바로 보임. 라벨·아래 문구는 빨강
 *   - 잠김(enabled = false, 예: 인증 코드를 보낸 뒤 이메일 칸): 연보라를 반투명하게 해서 흐리게
 */
@Composable
fun PillTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true, // 이 앱의 입력창은 모두 한 줄이라 기본값을 true로 둠
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: @Composable (() -> Unit)? = null, // 입력창 아래 작은 안내/에러 문구
    visualTransformation: VisualTransformation = VisualTransformation.None, // 비밀번호면 PasswordVisualTransformation()
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        singleLine = singleLine,
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        shape = CircleShape, // 알약 모양 ([이메일로 회원가입] 버튼과 같음)
        colors = TextFieldDefaults.colors(
            // 바탕색: [이메일로 회원가입] 버튼과 같은 연보라
            focusedContainerColor = colors.surfaceContainer,
            unfocusedContainerColor = colors.surfaceContainer,
            disabledContainerColor = colors.surfaceContainer.copy(alpha = 0.5f), // 잠긴 칸은 흐리게
            errorContainerColor = colors.errorContainer, // 에러면 연한 빨강
            // 글자색: 버튼 글자와 같은 계열(onSecondaryContainer)
            focusedTextColor = colors.onSecondaryContainer,
            unfocusedTextColor = colors.onSecondaryContainer,
            // 밑줄 없앰: TextField는 기본으로 아래에 선이 있는데, 버튼처럼 보이게 전부 투명
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}
