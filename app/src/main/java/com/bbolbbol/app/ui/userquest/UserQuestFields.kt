package com.bbolbbol.app.ui.userquest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// =====================================================================================
// 같이 퀘스트 화면들이 같이 쓰는 입력 부품 (만들기·수정 화면, 목록의 [코드로 참여] 창).
//
// 홈 화면처럼 귀여운 톤: 테두리 없는 색 덩어리 + 알약 모양.
// 팀의 PillTextField(ui/theme)는 로그인 화면용(하늘색 바탕 위 흰 알약)이라 그대로 두고 여기서는 쓰지 않음.
// 같이 퀘스트 하위 화면은 바탕이 아주 연한 하늘색(background)이라 흰 칸은 바탕과 구분되지 않아서,
// 입력은 흰 카드(MyPageCard) 안에 두고 칸은 카드보다 한 단계 진한 연보라 덩어리로 그림.
//
//   글자 칸      알약(CircleShape). 여러 줄 칸(설명)은 shapes.medium
//   칸 바탕      surfaceContainerHighest (연보라. Color.kt에 "카드 안에서 한 번 더 구분할 때만 연보라"라고 적힌 색)
//   테두리       평소 없음, 입력 중 2dp primary, 오류는 errorContainer 바탕 + error 테두리.
//                흰 바탕 위에 놓는 칸([코드로 참여] 창)만 평소에도 1dp outlineVariant 테두리 (restingBorder)
//   라벨         카드의 질문 제목이 라벨 노릇을 해서 칸 위 라벨은 보통 없음. 화면 낭독용 이름은 따로 줌 (accessibleName)
//   고칠 수 없음  바탕을 반투명하게 (수정 화면의 장소)
//
// 색은 MaterialTheme.colorScheme에서, 모서리는 MaterialTheme.shapes(알약은 CircleShape)에서 꺼냄 (ui/theme/Color.kt, Shape.kt의 규칙)
// =====================================================================================

/** 글자를 치지 않는 칸(고른 장소)의 최소 높이. 글자 입력칸(OutlinedTextField 기본 56dp)과 같음 */
internal val QUEST_FIELD_MIN_HEIGHT = 56.dp

/** 칸 위 라벨과 칸 사이의 간격 */
internal val FIELD_LABEL_GAP = 6.dp

/** 칸 안 아이콘의 크기 */
private val FIELD_ICON_SIZE = 20.dp

/**
 * (라벨 +) 글자 입력칸 + 칸 아래 문구.
 *   label          칸 위에 보일 라벨. null이면 라벨 줄을 안 그림 (카드의 질문 제목이 라벨 노릇을 하는 만들기 화면)
 *   accessibleName 화면 낭독이 칸을 부를 이름. 없으면 label, 그것도 없으면 placeholder
 *   placeholder    비어 있을 때 보이는 예시 문구
 *   error          칸 아래에 빨갛게 보일 오류 문구. 있으면 칸도 오류 모양
 *   isError        문구 없이 칸만 오류 모양으로 하고 싶을 때 (기본은 error가 있으면 true)
 *   hint           오류가 없을 때 칸 아래에 보일 안내
 *   counter        칸 아래 오른쪽 끝에 보일 글자 수 ("3/30자"). counterOver가 true면 오류 색 (글자 수가 넘음)
 *   shape          칸 모양. 기본은 알약, 여러 줄 칸은 shapes.medium을 줌
 *   restingBorder  평소에도 1dp outlineVariant 테두리를 그림 (흰 바탕 위에 놓을 때 칸이 보이게)
 *   trailingContent 칸 오른쪽 끝에 넣을 것 (장소 검색칸의 동그란 검색 버튼)
 *   containerColor 칸의 바탕. 흰 카드 안에서는 기본(연보라), 이미 연보라인 창(AlertDialog) 안에서는 흰색을 줌
 *
 * 칸 아래 문구 줄은 error, hint, counter가 모두 없으면 그리지 않음.
 * Material의 label은 쓰지 않음: 라벨을 칸 안에 두면 칸 위쪽에 여백이 생기고 알약 모양에서 라벨이 테두리에 걸림.
 * 그래서 화면 낭독이 알 수 있게 칸에 이름(accessibleName)을 줌
 */
@Composable
internal fun QuestTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String?,
    modifier: Modifier = Modifier,
    accessibleName: String? = null,
    placeholder: String? = null,
    error: String? = null,
    isError: Boolean = error != null,
    hint: String? = null,
    counter: String? = null,
    counterOver: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    shape: Shape = CircleShape,
    restingBorder: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val scheme = MaterialTheme.colorScheme
    val name = accessibleName ?: label ?: placeholder
    val message = error ?: hint
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FIELD_LABEL_GAP)) {
        if (label != null) FieldLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (name != null) Modifier.semantics { contentDescription = name } else Modifier),
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = placeholder?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            trailingIcon = trailingContent,
            supportingText = if (message != null || counter != null) {
                { SupportingLine(message, messageIsError = error != null, counter = counter, counterOver = counterOver) }
            } else {
                null
            },
            isError = isError,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            minLines = minLines,
            shape = shape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = scheme.onSurface,
                unfocusedTextColor = scheme.onSurface,
                errorTextColor = scheme.onSurface,
                // 입력 중이어도 바탕은 그대로 (테두리만 굵은 보라로 바뀜). 오류면 연한 빨강
                focusedContainerColor = containerColor,
                unfocusedContainerColor = containerColor,
                errorContainerColor = scheme.errorContainer,
                cursorColor = scheme.primary,
                errorCursorColor = scheme.error,
                // 테두리 굵기는 Material 기본 그대로 (입력 중 2dp). 평소에는 테두리 없이 색 덩어리로만 보임
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = if (restingBorder) scheme.outlineVariant else Color.Transparent,
                errorBorderColor = scheme.error,
                focusedPlaceholderColor = scheme.onSurfaceVariant,
                unfocusedPlaceholderColor = scheme.onSurfaceVariant,
                errorPlaceholderColor = scheme.onSurfaceVariant,
            ),
        )
    }
}

/** 칸 아래 한 줄: 왼쪽에 오류(빨강) 또는 안내(회색), 오른쪽 끝에 글자 수 */
@Composable
private fun SupportingLine(message: String?, messageIsError: Boolean, counter: String?, counterOver: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(message.orEmpty(), Modifier.weight(1f), color = if (messageIsError) scheme.error else scheme.onSurfaceVariant, style = style)
        if (counter != null) Text(counter, color = if (counterOver) scheme.error else scheme.onSurfaceVariant, style = style)
    }
}

/**
 * 글자를 치지 않는 칸(고른 장소)을 글자 입력칸과 같은 색 덩어리로 그리는 틀. 모양은 shapes.medium(두 줄이 들어가서 알약은 어색함), 평소 테두리 없음.
 *   enabled  false면 고칠 수 없는 칸 모양(바탕을 반투명하게). 안의 글자색은 쓰는 쪽이 정함
 *   isError  오류 모양: errorContainer 바탕 + 2dp error 테두리 (이 칸은 "입력 중" 상태가 없어서 오류를 굵게 보임)
 */
@Composable
internal fun QuestFieldBox(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val background = when {
        isError -> scheme.errorContainer
        !enabled -> scheme.surfaceContainerHighest.copy(alpha = 0.5f)
        else -> scheme.surfaceContainerHighest
    }
    Row(
        modifier = modifier
            .heightIn(min = QUEST_FIELD_MIN_HEIGHT)
            .background(background, shape)
            .then(if (isError) Modifier.border(BorderStroke(2.dp, scheme.error), shape) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** 칸 위의 라벨 한 줄 ([코드로 참여] 창의 "초대 코드") */
@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
}

/** 칸 안의 아이콘 (20dp, 회색). 고른 장소 칸이 씀 */
@Composable
internal fun FieldIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, modifier = modifier.size(FIELD_ICON_SIZE), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
