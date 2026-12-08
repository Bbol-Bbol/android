package com.bbolbbol.app.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.OnboardingInfo
import com.bbolbbol.app.data.ReviewTagGroupItem
import com.bbolbbol.app.data.ReviewTagListResponse
import com.bbolbbol.app.data.reviewCall
import com.bbolbbol.app.ui.mypage.fetchCategoryNames
import com.bbolbbol.app.ui.theme.PillChip
import com.bbolbbol.app.ui.userquest.QuestTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

// =====================================================================================
// 한줄평 쓰기·고치기 시트 (한 시트가 둘 다 함. 고치기는 지금 값을 채워서 열림)
//
//   ┌────────────────────────────────────┐
//   │ 한줄평 남기기                        │  ← 고치기면 "한줄평 고치기"
//   │ 12월 7일 (월) 오후 2:10 방문          │
//   │ ┄┄┄┄┄┄┄┄ 여기부터 스크롤 ┄┄┄┄┄┄┄┄┄┄ │
//   │ 키워드 2/3                           │
//   │ 분위기                               │  ← 분류 이름과 칩은 GET review-tags가 준 그대로 (앱에 박지 않음)
//   │ (아늑해요) (조용해요) ...             │     고른 칩은 연보라. maxTags개를 넘게 누르면 아래에 안내
//   │ 즐길거리 ...                         │
//   │ 한 줄                                │
//   │ [ 어땠는지 한 줄로 남겨 주세요      ] │
//   │                             12/100  │
//   │ ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄ │
//   │ (오류나 안내 한 줄)                   │
//   │ ☐ 내 정보도 함께 보이기  20대 · 남성 · 카페·유적지 │  ← 체크하면 이 한줄평에 내 정보가 함께 보임. 옆 글은 남에게 보일 내용 그대로
//   │ [            남기기              ]   │  ← 늘 보임. 키보드가 올라오면 키보드 바로 위
//   └────────────────────────────────────┘
// 키워드가 38개·6분류라 길어서 가운데만 스크롤하고, 제목과 체크 줄, [남기기]는 고정.
// 체크 줄: 한줄평마다 고르고 새로 쓸 때는 꺼져 있음. 서버가 이 기능을 모르거나(옛 서버) 공개할 내 정보가 없으면 줄을 그리지 않음
//          (ReviewLogic.kt의 shareProfileRow). 미리보기 재료(내 온보딩 값, 카테고리 이름)는 시트를 띄운 화면이 받아서 넘김 (fetchShareInfo)
// 닫기: [취소] 버튼 없이 끌어내림·바깥 누름·뒤로 가기로 닫음. 적던 것이 있으면(ReviewLogic.kt의 needsDiscardConfirm)
//       닫지 않고 "작성 중인 한줄평을 버릴까요?"를 먼저 물음. 보내는 중에는 닫히지 않음
// 시트 상태(ReviewEditorState)와 규칙(키워드 고르기, 보내기 전 검사, 요청 만들기)은 ReviewLogic.kt에 있어서
// 이 시트는 한줄평 화면 말고 다른 화면(도착 인증 직후 등)에서도 그대로 띄울 수 있음
// =====================================================================================

/**
 * 쓰기·고치기 시트.
 *   editor          시트 상태 (대상 방문, 초안, 보내는 중, 오류)
 *   tagList         키워드 목록과 한도 (GET review-tags). 아직 못 받았으면 null → 받는 중 동그라미나 실패 문구
 *   tagListError    키워드 목록을 못 받은 이유. 있으면 [다시 시도]를 보임
 *   shareRow        "내 정보도 함께 보이기" 줄을 그릴지와 미리보기 글 (ReviewLogic.kt의 shareProfileRow)
 *   today           방문 날짜에 연도를 붙일지 정하는 기준 날짜
 *   onLoadTags      키워드 목록을 받음 (시트가 열릴 때 한 번, [다시 시도]). 이미 받았으면 부른 쪽이 아무것도 안 함
 *   onLoadShareInfo 체크 줄의 미리보기 재료를 받음 (시트가 열릴 때 한 번). 열 때마다 다시 받아서 그 사이 고친 온보딩 값이 반영됨
 *   onToggleTag     키워드 칩을 누름 (코드)
 *   onContentChange 한 줄 입력이 바뀜
 *   onShareProfileChange 체크 줄을 눌러 켜거나 끔
 *   onSubmit        [남기기] / [고치기]
 *   onDismiss       시트를 닫음: 끌어내림, 바깥 누름, 뒤로 가기 (적던 것이 있으면 확인 창에서 [버리기]를 누른 뒤). 보내는 중에는 닫히지 않음
 */
@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet
@Composable
internal fun ReviewEditorSheet(
    editor: ReviewEditorState,
    tagList: ReviewTagListResponse?,
    tagListError: String?,
    shareRow: ShareProfileRow,
    today: LocalDate,
    onLoadTags: () -> Unit,
    onLoadShareInfo: () -> Unit,
    onToggleTag: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onShareProfileChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 보내는 중에는 끌어내리기·바깥 누름·뒤로 가기로 닫히지 않게 함. 람다는 처음 한 번만 기억되므로 최신 값을 State로 읽음
    val sending by rememberUpdatedState(editor.sending)
    // 적던 것이 있으면 닫지 않고 버릴지 먼저 물음 (새로 쓰기는 무언가 적었을 때, 고치기는 고치기 전 값에서 달라졌을 때)
    val unsaved by rememberUpdatedState(editor.needsDiscardConfirm)
    var confirmingDiscard by rememberSaveable { mutableStateOf(false) } // 화면을 돌려도 남게. "작성 중인 한줄평을 버릴까요?" 창이 떠 있는지
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true, // 반만 열린 상태 없이 [남기기]까지 한 번에 보이게
        // 시트가 닫히려 할 때(끌어내리고 손을 뗌, 바깥 누름) 불림. false를 돌려주면 닫히지 않고 제자리로 돌아옴
        confirmValueChange = { value ->
            when {
                value != SheetValue.Hidden -> true
                sending -> false
                unsaved -> {
                    confirmingDiscard = true
                    false
                }
                else -> true
            }
        },
    )
    // 화면을 열 때 키워드 목록을 못 받았으면 시트가 열릴 때 다시 받음. 체크 줄의 미리보기 재료는 열 때마다 새로 받음
    LaunchedEffect(Unit) {
        onLoadTags()
        onLoadShareInfo()
    }

    ModalBottomSheet(
        // 시트가 다 내려간 뒤에 불림. 뒤로 가기는 시트가 닫히지 않았어도(confirmValueChange가 막았어도) 부르므로,
        // 적던 것이 있으면 여기서도 닫지 않고 확인 창을 띄움. 보내는 중인 것은 부른 쪽(closeEditor)이 닫지 않음
        onDismissRequest = { if (unsaved) confirmingDiscard = true else onDismiss() },
        sheetState = sheetState,
    ) {
        // 뒤로 가기: 보내는 중이면 아무것도 안 하고, 적던 것이 있으면 닫지 않고 확인 창을 띄움.
        // 그 밖에는 이 처리를 꺼 둬서 시트가 원래대로 내려가며 닫힘 (onDismissRequest)
        BackHandler(enabled = editor.sending || editor.needsDiscardConfirm) {
            if (!editor.sending) confirmingDiscard = true
        }
        val colors = MaterialTheme.colorScheme
        val editing = editor.target is EditorTarget.Edit
        Column(
            Modifier
                .fillMaxWidth()
                // 순서: imePadding이 먼저여야 키보드가 올라올 때 스크롤 칸이 줄고 [남기기]가 키보드 위로 올라옴
                .imePadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 16.dp), // 다른 바텀시트와 같은 안쪽 여백
        ) {
            Text(if (editing) "한줄평 고치기" else "한줄평 남기기", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            val visit = visitDateTimeLine(editor.target.visitedAt, today)
            if (visit.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text("$visit 방문", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))

            // 가운데(키워드와 한 줄)만 스크롤. fill = false: 내용이 짧으면 시트도 그만큼만 높아짐
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (tagList == null) {
                    TagListPending(tagListError, onRetry = onLoadTags)
                } else {
                    EditorFields(editor, tagList, onToggleTag, onContentChange)
                }
            }

            // 오류(빨강)나 키워드 한도 안내(회색) 한 줄. 스크롤 칸 밖이라 [남기기] 바로 위에 늘 보임
            val error = editor.error
            val message = error ?: editor.tagNotice
            if (message != null) {
                Spacer(Modifier.height(12.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = if (error != null) colors.error else colors.onSurfaceVariant)
            }
            if (shareRow is ShareProfileRow.Shown) {
                // 체크 줄 안의 위아래 빈칸이 간격 노릇을 해서 바깥 간격은 좁게 둠
                Spacer(Modifier.height(4.dp))
                ShareProfileCheck(
                    checked = editor.draft.shareProfile,
                    preview = shareRow.preview,
                    enabled = !editor.sending,
                    onCheckedChange = onShareProfileChange,
                )
                Spacer(Modifier.height(4.dp))
            } else {
                Spacer(Modifier.height(12.dp))
            }
            Button(
                onClick = onSubmit,
                // 키워드 목록(한도)을 받아야 보낼 수 있음. 보내는 동안은 꺼서 두 번 보내지 않음
                enabled = tagList != null && !editor.sending,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when {
                        editor.sending -> if (editing) "고치는 중..." else "남기는 중..."
                        editing -> "고치기"
                        else -> "남기기"
                    },
                )
            }
        }
    }

    if (confirmingDiscard) {
        DiscardDraftDialog(
            onDiscard = {
                confirmingDiscard = false
                onDismiss()
            },
            onKeep = { confirmingDiscard = false },
        )
    }
}

/**
 * 적던 한줄평을 버릴지 묻는 창. 시트 위에 뜸.
 *   onDiscard [버리기]: 시트를 닫음 (적던 것은 사라짐)
 *   onKeep    [계속 쓰기], 바깥 누름, 뒤로 가기: 창만 닫고 시트로 돌아감
 */
@Composable
private fun DiscardDraftDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(DISCARD_DRAFT_TITLE) },
        text = { Text("지금 닫으면 적던 내용이 사라져요.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            // 적던 것을 지우는 버튼이라 빨간 글자 (삭제 확인 창과 같음)
            TextButton(onClick = onDiscard, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("버리기") }
        },
        dismissButton = { TextButton(onClick = onKeep) { Text("계속 쓰기") } },
    )
}

/**
 * 체크 줄의 높이. 미리보기 글이 있든 없든(늦게 오든) 같아서, 미리보기가 나타나며 [남기기]가 밀려 잘못 눌리는 일이 없음.
 * 라벨 한 줄(20dp) 아래 미리보기가 두 줄로 접혀도(작은 글자 두 줄 32dp) 이 안에 들어감
 */
private val SHARE_ROW_HEIGHT = 56.dp

/**
 * "☐ 내 정보도 함께 보이기  20대 · 남성 · 카페·유적지". 줄 어디를 눌러도 체크가 바뀜 (체크 상자만 누르게 하면 너무 작음).
 *   preview = 체크하면 이 한줄평에 함께 보일 내 정보 (ReviewLogic.kt의 sharePreviewText). 아직 모르면 null → 체크와 글만 그림.
 *             남는 폭에 한 줄로 적고, 모자라면 두 줄까지 접힘 (무엇이 공개되는지 알리는 글이라 되도록 자르지 않음)
 *   enabled = 보내는 중에는 false (눌러도 바뀌지 않음)
 */
@Composable
private fun ShareProfileCheck(checked: Boolean, preview: String?, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // 휴대폰의 글자 크기 설정을 키웠으면 글자가 잘리지 않게 높이도 같은 비율로 늘림 (미리보기와 상관없는 값이라 높이는 여전히 늘 같음)
    val height = SHARE_ROW_HEIGHT * maxOf(1f, LocalDensity.current.fontScale)
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(MaterialTheme.shapes.small)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // onCheckedChange = null: 상자는 그림만 그리고 누르는 것은 줄 전체가 받음 (화면 낭독도 줄을 체크 상자 하나로 읽음)
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(8.dp))
        // 글은 라벨 아래 줄에 전체 폭으로 둠: 라벨 옆 남는 폭(360dp 화면에서 약 120dp)에 두면 관심사 3개가 글자 크기를 키웠을 때 잘려
        // 동의 글이 실제 공개 범위보다 짧아짐. 이 배치면 같은 글이 기본 크기에서 한 줄, 크게 해도 두 줄 안에 들어감
        Column(Modifier.weight(1f)) {
            Text(SHARE_PROFILE_LABEL, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (preview != null) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 받아 온 체크 줄의 미리보기 재료. 받지 못한 쪽은 null */
internal data class ShareInfo(val mine: OnboardingInfo?, val categoryNames: Map<String, String>?)

/**
 * 체크 줄의 미리보기 재료를 서버에서 받음: 내 온보딩 값(GET users/me/onboarding)과 카테고리 이름(GET place-categories).
 * 시트를 띄우는 화면(한줄평 화면, 지도 화면)의 상태 보관자가 불러서 자기 상태에 넣고 shareProfileRow로 시트에 넘김.
 * 둘을 함께 받아 한 번에 돌려줌: 하나씩 화면에 넣으면 미리보기가 "관심사 2개"였다가 "카페·유적지"로 바뀌어 보임.
 *   withCategoryNames = 카테고리 이름도 받을지. 이미 받아 둔 화면은 false (이름은 바뀌지 않음)
 */
internal suspend fun fetchShareInfo(withCategoryNames: Boolean): ShareInfo = coroutineScope {
    // fetchCategoryNames는 응답 본문이 깨졌을 때의 예외를 그대로 올리므로(apiCall) 여기서 막음: 미리보기 재료라 못 받아도 그만이고,
    // 새면 coroutineScope가 viewModelScope까지 올려 앱이 죽음
    val names = if (withCategoryNames) async {
        try {
            fetchCategoryNames().getOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    } else null
    val mine = async { reviewCall { Network.api.onboarding() }.getOrNull() }
    ShareInfo(mine.await(), names?.await())
}

/** 키워드 목록을 아직 못 받음: 받는 중이면 동그라미, 실패했으면 이유와 [다시 시도] */
@Composable
private fun TagListPending(error: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        if (error == null) {
            CircularProgressIndicator(Modifier.size(28.dp))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text("다시 시도") }
            }
        }
    }
}

/** 키워드(분류별 칩)와 한 줄 입력 칸 */
@Composable
private fun EditorFields(
    editor: ReviewEditorState,
    tagList: ReviewTagListResponse,
    onToggleTag: (String) -> Unit,
    onContentChange: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val draft = editor.draft
    val sectionTitle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("키워드", style = sectionTitle)
            // "2/3": 고른 수 / 고를 수 있는 수
            Text("${draft.tags.size}/${tagList.maxTags}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        tagList.groups.forEach { group ->
            Spacer(Modifier.height(12.dp))
            TagGroup(group, selected = draft.tags, onToggle = onToggleTag)
        }

        Spacer(Modifier.height(20.dp))
        Text("한 줄", style = sectionTitle)
        Spacer(Modifier.height(8.dp))
        val over = reviewContentLength(draft.content) > tagList.maxContentLength
        QuestTextField(
            value = draft.content,
            onValueChange = onContentChange,
            label = null,
            modifier = Modifier.fillMaxWidth(),
            accessibleName = "한 줄 후기",
            placeholder = "어땠는지 한 줄로 남겨 주세요 (선택)",
            // 넘긴 글자를 자르지 않고 그대로 두고 빨갛게 알림 ([남기기]를 누르면 보내기 전 검사가 막음)
            isError = over,
            counter = contentCounter(draft.content, tagList.maxContentLength),
            counterOver = over,
            singleLine = false,
            minLines = 2,
            shape = MaterialTheme.shapes.medium, // 여러 줄 칸은 알약이 어색해서 둥근 네모
            // 한 줄 후기라 줄바꿈이 없음: 키보드의 줄바꿈 자리를 [완료]로 두고 누르면 키보드를 내림
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}

/**
 * 분류 하나: 분류 이름 + 그 분류의 키워드 칩들 (줄이 차면 다음 줄로).
 * 칩은 앱 공용 알약 칩(ui/theme/PillChip.kt, compact). 이미 한도만큼 골랐어도 칩을 끄지 않음: 누르면 안내 문구가 뜸.
 * 보내는 동안에도 흐리게 하지 않음 (잠깐이라 깜빡여 보임). 그동안 누른 것은 상태 쪽(toggledTag)이 무시함.
 * LocalMinimumInteractiveComponentSize = 0: Material이 칩의 누르는 영역을 48dp 높이로 잡아 줄 사이가 벌어지는 것을 끔
 * (MyPageCommon.kt의 ChipGroup과 같은 방식. 그쪽은 카드 여백이 붙어 있어서 여기 따로 둠)
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
private fun TagGroup(group: ReviewTagGroupItem, selected: List<String>, onToggle: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(group.groupName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                group.tags.forEach { tag ->
                    PillChip(label = tag.name, selected = tag.code in selected, onClick = { onToggle(tag.code) }, compact = true)
                }
            }
        }
    }
}
