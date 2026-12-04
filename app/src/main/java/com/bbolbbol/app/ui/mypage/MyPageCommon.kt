package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.bbolbbol.app.data.Network
import com.bbolbbol.app.data.apiCall
import com.bbolbbol.app.ui.theme.FloatingNoticeBanner
import com.bbolbbol.app.ui.theme.PillChip

// =====================================================================================
// 마이페이지 묶음(마이페이지, 개인정보 관리, 내 프로필 수정, 포인트 내역, 활동 일지)이
// 같이 쓰는 부품과 문구를 모아 둔 파일.
//
// ★ 박스 안 글자 위치 규칙 (이번에 새로 만들면서 가장 신경 쓴 부분)
//   글자 길이가 바뀌어도 줄 안의 글자 위치가 움직이지 않아야 함. 그래서 모든 줄을
//   "칸(column)"으로 나눠서 그림:
//     1) 폭이 정해진 칸       : Modifier.width(고정 dp) → 내용 길이와 상관없이 항상 같은 폭
//     2) 남는 폭을 다 쓰는 칸 : Modifier.weight(1f)     → 다른 칸이 고정이라 시작/끝 위치가 항상 같음
//     3) 모든 글자는 maxLines = 1 + TextOverflow.Ellipsis → 길면 줄바꿈 대신 "..."으로 줄어서
//        줄 높이와 다음 칸 위치가 절대 밀리지 않음
//   weight(1f, fill = false)는 쓰지 않음. fill = false면 글자 길이만큼만 차지해서 뒤 칸이 따라 움직임.
// =====================================================================================

// ---------------- 카드 안 여백/크기 (모든 카드가 같은 값을 써서 좌우 선이 맞음) ----------------
//
// 마이페이지의 모든 카드(MyPageCard)는 안쪽 여백을 아래 세 값으로만 씀. 카드마다 숫자를 직접 적지 않음.
//   좌우: 모든 카드 CARD_H_PADDING(20dp) → 화면이 달라도 글자가 같은 세로선에서 시작하고 끝남
//   위아래:
//     - 제목 줄(CardHeader)이 있는 카드의 내용 부분 : CARD_BODY_V_PADDING(12dp)
//       (제목 줄 위는 CardHeader가 CARD_V_PADDING을 줌)
//     - 제목 줄 없는 카드 (포인트 내역 요약, 목록 한 줄, 마이페이지 기간 카드·카테고리 카드) : CARD_V_PADDING(16dp)
//   → 쓰는 법: Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING 또는 CARD_BODY_V_PADDING)

/** 카드 안쪽 좌우 여백. 제목, 구분선, 내용 줄이 모두 이 선에서 시작하고 끝남 */
internal val CARD_H_PADDING = 20.dp

/** 카드 안쪽 위아래 여백. 제목 줄 위, 그리고 제목 줄이 없는 카드의 위아래 */
internal val CARD_V_PADDING = 16.dp

/** 제목 줄(CardHeader) 아래 내용 부분의 위아래 여백. 구분선과 내용 사이가 너무 벌어지지 않게 조금 좁게 */
internal val CARD_BODY_V_PADDING = 12.dp

/** "이름 | 값" 줄에서 이름 칸의 고정 폭. 이름이 길어도 값 칸 위치가 같음 */
internal val LABEL_COLUMN_WIDTH = 96.dp

/** 오른쪽 화살표(>) 아이콘 크기. 화살표가 있는 줄은 모두 같은 크기라 오른쪽 끝선이 맞음 */
internal val CHEVRON_SIZE = 20.dp

/**
 * 큰 제목 글자를 아이콘과 눈으로 가운데 맞추려고 아래로 내리는 양.
 * titleLarge 같은 큰 글자는 폰트 위쪽 여백 때문에 아이콘보다 살짝 위로 떠 보임 → 3dp 내려서 맞춤.
 * (centeredText처럼 여백을 잘라내는 대신 위치만 옮기는 간단한 방법. 줄 높이는 그대로라 Row 높이가 안 바뀜)
 * 쓰는 곳: BackTopBar의 제목 (← 화살표와 가운데 맞춤) → 개인정보 관리, 포인트 내역, 활동 기록 화면 위쪽
 */
internal val FONT_CENTER_FIX = 3.dp

// ---------------- 누르는 영역 넓히기 ----------------

/**
 * 글자 링크(TextLink, CardHeader의 "수정하기 >" / "전체 보기 >") 둘레에 더하는 누르는 여백.
 * 글자 높이(약 20dp) + 위아래 14dp씩 = 약 48dp → Material 권장 최소 터치 크기(48dp)와 맞춤
 */
internal val TOUCH_EXTRA_H = 12.dp
internal val TOUCH_EXTRA_V = 14.dp

/**
 * 눈에 보이는 위치와 줄 높이는 그대로 두고 "누르는 영역만" 바깥으로 넓힘.
 *
 * 쓰는 법 (순서가 중요):
 *   Modifier
 *       .expandTouchArea(h, v)   ① 바깥에는 원래 크기라고 알려 줌 → 줄 높이, 옆 칸 위치가 안 바뀜
 *       .clip(...)               ② 눌렀을 때 물결(ripple)을 둥근 네모 안에만
 *       .clickable(...)          ③ 이 안쪽(= 여백까지 포함한 큰 상자)이 전부 눌림
 *       .padding(h, v)           ④ 글자 둘레에 여백 → 큰 상자를 만듦
 *
 * 그냥 padding + clickable만 쓰면 상자가 커진 만큼 줄 높이가 늘어나고 글자 위치가 밀려서
 * 카드 높이·오른쪽 끝선이 바뀜. 그래서 ①에서 "큰 상자를 h, v만큼 왼쪽 위로 당겨 그리고,
 * 바깥에는 여백을 뺀 원래 크기만 보고"함. 결과: 글자는 원래 자리, 누르는 상자만 사방으로 h, v씩 큼.
 *
 * 주의: 넓힌 영역이 카드(MyPageCard, 모서리를 clip함) 밖으로 나가면 그 부분은 안 눌림.
 * 지금 쓰는 곳은 카드 가장자리에서 16dp 이상 떨어져 있어서 괜찮음
 */
internal fun Modifier.expandTouchArea(horizontal: Dp, vertical: Dp): Modifier = layout { measurable, constraints ->
    val h = horizontal.roundToPx()
    val v = vertical.roundToPx()
    // 안쪽(④ padding까지 포함)은 여백만큼 더 크게 측정될 수 있게 한도를 늘려 줌
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * h, vertical = 2 * v))
    // 바깥(부모 Row/Column)에는 여백을 뺀 원래 크기만 알려 줌
    val width = (placeable.width - 2 * h).coerceAtLeast(0)
    val height = (placeable.height - 2 * v).coerceAtLeast(0)
    layout(width, height) {
        // 큰 상자를 왼쪽 위로 h, v만큼 당겨 놓음 → 안의 글자는 원래 자리에 그려짐
        placeable.place(-h, -v)
    }
}

// ---------------- 글자 ----------------

/**
 * 글자 위아래 여백을 잘라낸 스타일. 아이콘·사진 옆에 큰 글자를 둘 때 "눈에 보이는 글자"가 가운데 선에 오게 함.
 *
 * Text는 기본으로 두 가지 여백이 붙어서 글자가 상자 가운데보다 위나 아래로 치우쳐 보임:
 *   1) includeFontPadding: 폰트 파일에 들어 있는 위아래 여백 → false로 끔
 *   2) 줄 높이(lineHeight) 여백: 글자 크기보다 줄 높이가 크면 남는 공간이 생김
 *      → LineHeightStyle로 글자를 줄 가운데에 두고(Center), 첫 줄 위·마지막 줄 아래 남는 공간을 잘라냄(Trim.Both)
 *
 * 쓰는 법: val style = centeredText(MaterialTheme.typography.headlineMedium)
 * 쓰는 곳: MyPageScreen.kt의 닉네임 (사진, 톱니바퀴와 가운데 맞춤)
 */
internal fun centeredText(style: TextStyle): TextStyle = style.copy(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
)

// ---------------- 카드 ----------------

/**
 * 와이어프레임의 둥근 테두리 박스.
 * - 모양: 테마의 medium(20dp) 둥근 모서리 = ui/theme/Shape.kt에서 "카드"로 정한 값.
 *   (예전에는 shapes.large(24dp)를 써서 Shape.kt의 카드 값과 달랐고, 같은 화면의 OutlinedCard
 *    (Material 기본이 shapes.medium)와도 모서리가 달라 보였음 → medium으로 통일.
 *    이제 Shape.kt의 medium만 고치면 마이페이지 카드와 다른 화면 카드가 같이 바뀜)
 * - 색: 테마의 surfaceContainerLowest(흰색). 테두리 없음 (예전에는 outline 색 1dp 테두리가 있었음)
 * onClick을 주면 카드 전체가 눌림 (눌림 효과가 둥근 모서리 밖으로 안 나가게 clip 먼저)
 */
@Composable
internal fun MyPageCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // RoundedCornerShape(..)를 직접 적지 않고 테마에서 꺼냄 (Shape.kt 규칙)
    val shape = MaterialTheme.shapes.medium
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        // 테두리 없음: 알약 탭(PillTabs)처럼 흰 바탕만으로 구분함 (화면 바탕이 연하늘 background라 흰 카드가 잘 보임)
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { content() }
}

/**
 * 카드 맨 위 제목 줄 + 아래 구분선.
 *
 *   [제목 ..................... (weight 1f)][액션 글자][>]
 *   ───────────────────────────────────────────────
 *
 * - 제목 칸이 남는 폭을 다 써서, 제목이 길어도 오른쪽 액션은 항상 오른쪽 끝에 붙어 있음 (길면 ...)
 * - 화살표는 고정 크기(CHEVRON_SIZE)라 카드마다 오른쪽 끝선이 같음
 * - 액션 글자와 화살표를 한 덩어리로 눌리게 함
 */
@Composable
internal fun CardHeader(
    title: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING)
                .padding(top = CARD_V_PADDING, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (action != null) {
                Row(
                    modifier = Modifier
                        .expandTouchArea(TOUCH_EXTRA_H, TOUCH_EXTRA_V)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onAction)
                        .padding(horizontal = TOUCH_EXTRA_H, vertical = TOUCH_EXTRA_V),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OneLineText(
                        action,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Chevron(tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // 구분선도 카드 좌우 여백만큼 안쪽에서 시작하고 끝남 → 아래 내용 줄과 같은 선
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = CARD_H_PADDING),
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

/** 오른쪽 화살표(>). 크기가 항상 CHEVRON_SIZE라서 화살표가 있는 줄들의 오른쪽 끝선이 같음 */
@Composable
internal fun Chevron(tint: Color = MaterialTheme.colorScheme.onSurface) {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null, // 옆 글자가 이미 뜻을 설명함
        tint = tint,
        modifier = Modifier.size(CHEVRON_SIZE),
    )
}

/**
 * "이름 | 값" 한 줄. 개인정보 관리 계정 카드에서 씀.
 *
 *   [이름 (고정 96dp)][값 ......................... (weight 1f, 오른쪽 정렬)][액션]
 *
 * - 이름 칸이 고정 폭(width, widthIn 아님)이라 이름이 길어도 칸이 안 늘어나고 줄마다 값 칸이 같은 x에서 시작
 * - 값 칸은 남는 폭을 다 쓰고 오른쪽 정렬 → 값의 오른쪽 끝이 줄마다 같음
 * - 둘 다 한 줄 고정 + ... 처리. 값이 아무리 길어도 줄 높이와 이름 위치가 그대로
 * - action을 주면 값 뒤에 작은 글자 링크를 붙임 (예: 닉네임 [변경])
 */
@Composable
internal fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelWidth: Dp = LABEL_COLUMN_WIDTH,
    action: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneLineText(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(labelWidth),
        )
        OneLineText(
            value,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp), // 이름과 값이 붙지 않게 최소 간격
        )
        if (action != null) {
            TextLink(action, enabled = actionEnabled, onClick = onAction, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/**
 * 작은 글자 링크 (예: [변경]). TextButton은 최소 높이 48dp와 좌우 여백이 있어서
 * 글자만 있는 줄 옆에 두면 그 줄만 높아짐. 그래서 글자에 눌림만 붙임.
 * enabled가 false면 흐리게 보이고 눌리지 않음
 */
@Composable
internal fun TextLink(text: String, enabled: Boolean = true, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        color = if (enabled) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f), // Material 비활성 글자 투명도
        modifier = modifier
            .expandTouchArea(TOUCH_EXTRA_H, TOUCH_EXTRA_V)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = TOUCH_EXTRA_H, vertical = TOUCH_EXTRA_V),
    )
}

/**
 * 한 줄짜리 글자. 박스 안 글자는 전부 이걸 써서 "한 줄 + 길면 ..."으로 통일함
 * (줄바꿈이 생기면 줄 높이가 바뀌고 아래 글자들이 밀리기 때문)
 */
@Composable
internal fun OneLineText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    Text(
        text,
        style = style,
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * 하위 화면(개인정보 관리, 포인트 내역, 활동 일지) 맨 위 줄: 뒤로 화살표 + 제목.
 * 이 화면들은 아래 탭 바가 안 보여서 이 화살표로 마이페이지에 돌아감
 */
@Composable
internal fun BackTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
        }
        OneLineText(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.offset(y = FONT_CENTER_FIX),
        )
    }
}

/**
 * 카드 안에 넣는 에러 문구 한 줄 (빨간 글자만, [다시 시도] 버튼 없음).
 * 쓰는 곳: MyPageDayActivitySheet.kt, PointHistoryScreen.kt 요약 카드 (화면 전체가 아니라 카드 하나만 실패했을 때)
 */
@Composable
internal fun ErrorLine(message: String) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyLarge, // 빈 화면·에러 문구 16sp로 통일
        modifier = Modifier.fillMaxWidth(),
    )
}

// ---------------- 목록(포인트 내역, 활동 일지)에서 같이 쓰는 것 ----------------

/**
 * 커서로 이어 받는 목록 (포인트 내역, 활동 일지에서 같이 씀).
 * 서버가 준 nextCursor를 다음 요청의 cursor로 보내고, hasNext가 false면 끝.
 */
data class Paged<T>(
    val items: List<T> = emptyList(),
    val nextCursor: Long? = null,
    val hasNext: Boolean = false,
    val loaded: Boolean = false, // 첫 페이지를 한 번이라도 받았는지. false면 화면을 열 때 첫 페이지를 받음
    val loading: Boolean = false,
    val error: String? = null, // 페이지 받기 실패. 첫 페이지면 화면 가운데, 중간 페이지면 목록 끝에 문구
)

/**
 * 가운데 정렬된 에러 문구 (빨간 글자만).
 * [다시 시도] 버튼은 없음: 하위 화면은 뒤로 갔다가 다시 열면 ViewModel이 새로 만들어져서 처음부터 다시 받음
 * 마이페이지 하위 화면이 모두 같은 모양의 에러를 보여주려고 한곳에 둠.
 * 화면 전체 에러는 SubPageLayout의 centerMessage = CenterMessage.Error(..)로 넘기면 정가운데에 나옴.
 * 목록 중간(다음 페이지 실패)에서는 pagingFooter가 목록 끝에 직접 그림
 */
@Composable
internal fun CenteredError(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyLarge, // 빈 화면·에러 문구 16sp로 통일
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/**
 * 목록 끝.
 * - 다음 페이지가 있으면 끝까지 스크롤해서 이 줄이 보이는 순간 자동으로 다음 페이지를 받음
 * - 받는 중이면 동그라미
 * - 몇 페이지 받은 뒤 다음 페이지에서 실패하면 목록 끝에 문구 (버튼 없음. 실패하면 자동으로 더 받지 않음)
 * - 첫 페이지부터 실패해서 목록이 텅 비었으면 여기서는 아무것도 안 그림.
 *   그때 문구는 화면이 SubPageLayout의 centerMessage로 화면 정가운데에 띄움
 *   (빈 목록 문구, 다른 하위 화면의 에러 문구와 같은 자리에 나오게 하려고)
 *
 * onLoadMore: 목록 끝이 보일 때 다음 페이지를 받는 함수 (ViewModel의 loadMore 같은 것)
 */
internal fun <T> LazyListScope.pagingFooter(list: Paged<T>, onLoadMore: () -> Unit) {
    val error = list.error
    when {
        error != null && list.items.isEmpty() -> Unit // 화면 가운데 문구(centerMessage)가 대신 보여줌
        error != null -> item { CenteredError(error, Modifier.fillMaxWidth().padding(16.dp)) }
        list.loading -> item { CenteredProgress() }
        list.hasNext -> item {
            LaunchedEffect(list.nextCursor) { onLoadMore() }
            CenteredProgress()
        }
    }
}

/**
 * 첫 페이지부터 실패했는지 (목록이 텅 빈 채로 에러). 이때는 목록 끝이 아니라 화면 가운데에 문구를 띄움
 */
internal val Paged<*>.firstPageError: String?
    get() = error?.takeIf { items.isEmpty() }

/** 받아 봤는데 한 줄도 없는지 (받는 중에 "없어요"가 잠깐 깜빡이지 않게 loaded도 봄) */
internal val Paged<*>.isEmptyLoaded: Boolean
    get() = loaded && items.isEmpty() && error == null
/**
 * 목록이 비었을 때 흐린 안내 문구 (예: "아직 받은 포인트가 없어요").
 * 위치는 정하지 않음. 보통 직접 부르지 않고 SubPageLayout의 centerMessage = CenterMessage.Empty(..)로 넘겨서
 * 에러 문구와 같은 자리(상단 바 아래 영역의 정가운데)에 나오게 함
 */
@Composable
internal fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge, // 빈 화면·에러 문구 16sp로 통일
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/** 가운데 작은 로딩 동그라미 */
@Composable
internal fun CenteredProgress() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) { CircularProgressIndicator(Modifier.size(28.dp)) }
}

// ---------------- 하위 화면 공통 틀 (문구 위치 통일) ----------------

/**
 * 하위 화면 가운데에 띄우는 문구 두 종류.
 *   Error: 불러오기 실패 (인터넷 끊김 등). 빨간 글자
 *   Empty: 받아 봤는데 보여줄 게 없음. 흐린 글자
 */
internal sealed interface CenterMessage {
    data class Error(val text: String) : CenterMessage
    data class Empty(val text: String) : CenterMessage
}

/**
 * 마이페이지 하위 화면(개인정보 관리, 포인트 내역, 활동 일지)이 같이 쓰는 틀.
 *
 *   [← 제목]                      ← BackTopBar
 *   ┌───────────────────────────┐
 *   │ content (각 화면 내용)       │  ← 상단 바 아래 남는 영역 전체
 *   │                           │
 *   │     centerMessage         │  ← 있으면 이 영역의 "정가운데"에 겹쳐 그림
 *   │  (notice는 영역 맨 위 가운데) │
 *   │                           │
 *   └───────────────────────────┘
 *
 * 왜 이렇게 했나:
 *   세 화면 모두 "상단 바 아래 영역의 정가운데" 한 곳에만 문구를 둠.
 *   위에 카드나 탭이 있어도 문구는 내용 흐름과 상관없이 겹쳐서 그려지므로 위치가 항상 같고,
 *   문구가 생기고 사라져도 위의 카드·탭이 밀리지 않음.
 *
 * content는 Box 안에서 그려지니까 보통 fillMaxSize()로 영역을 꽉 채우면 됨
 */
@Composable
internal fun SubPageLayout(
    title: String,
    onBack: () -> Unit,
    centerMessage: CenterMessage? = null,
    notice: String? = null, // 있으면 상단 바 바로 아래 가운데에 떠 있는 안내 알림 (FloatingNoticeBanner)
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BackTopBar(title, onBack)
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f), // 상단 바를 뺀 나머지 높이 전부
        ) {
            content()
            // 문구는 내용 위에 겹쳐서 영역 정가운데에 (좌우 20dp는 다른 카드와 같은 화면 여백)
            val messageModifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 20.dp)
            when (centerMessage) {
                is CenterMessage.Error -> CenteredError(centerMessage.text, messageModifier)
                is CenterMessage.Empty -> EmptyText(centerMessage.text, messageModifier)
                null -> Unit
            }
            // 안내 알림: 내용 위에 겹쳐서 위쪽 가운데에 → 알림이 생기고 사라져도 아래 카드가 밀리지 않음.
            // 바깥 여백 12dp는 마이페이지·지도 화면 에러 알림과 같음
            notice?.let {
                FloatingNoticeBanner(
                    it,
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp),
                )
            }
        }
    }
}

// ---------------- 포인트 글자 ----------------
//
// 마이페이지의 포인트는 모든 화면에서 "1,300점" 한 가지 모양으로 씀
// (천 단위 쉼표 + 숫자 바로 뒤에 "점", 띄어쓰기 없음. 지도·랭킹 화면의 "~점"과 같은 단위).
// 모양을 바꾸고 싶으면 아래 두 함수만 고치면 마이페이지 전체가 같이 바뀜.
// Number를 받아서 Int(earnedPoint, point)와 Long(totalPoint) 둘 다 그대로 넣을 수 있음

/** 1300 → "1,300점" (누적 포인트, 기간 카드 점수 등) */
internal fun formatPoint(point: Number): String = "%,d점".format(point.toLong())

/** 15 → "+15점" (적립 한 줄, 오늘 받은 포인트처럼 "받은" 점수) */
internal fun formatPointGain(point: Number): String = "+" + formatPoint(point)

// ---------------- 카테고리 이름 ----------------

/**
 * GET /place-categories 를 받아서 (코드 → 이름) 표로 바꿈. 예: {"CAFE" to "카페", "PARK" to "공원"}
 *
 * 마이페이지(도넛), 활동 일지(칩), 개인정보 관리(관심 카테고리 칩), 홈(추천 꼬리표), 파티 퀘스트(ui/userquest/)가
 * 모두 "카테고리 코드를 글자로 보여주려고" 같은 요청을 보내서 한곳에 둠.
 * - 순서: 서버가 준 순서 그대로 (associate는 LinkedHashMap이라 순서가 유지됨) → 개인정보 관리의 칩 순서도 그대로
 * - 실패하면 Result.failure. 대부분 화면은 실패해도 코드 그대로 보여주면 돼서 onSuccess만 씀
 */
internal suspend fun fetchCategoryNames(): Result<Map<String, String>> =
    apiCall { Network.api.placeCategories() }
        .map { data -> data.categories.associate { it.code to it.name } }

// ---------------- 날짜/문구 변환 ----------------

/** 서버 시각 "2026-11-25T14:30:00" → "2026.11.25 14:30" (서버가 이미 한국 시간으로 줌) */
internal fun formatDateTime(s: String): String {
    val date = s.substringBefore('T').replace('-', '.')
    val time = s.substringAfter('T', "").take(5)
    return if (time.isEmpty()) date else "$date $time"
}

/**
 * 연령대 (서버 값, 화면 문구). 서버 값은 api-docs "온보딩 저장"의 ageGroup 값.
 * 문구는 온보딩 화면(OnboardingScreen.kt의 AGE_GROUPS)과 같게 맞춤
 */
internal val AGE_GROUP_OPTIONS = listOf(
    "TEENS" to "10대",
    "TWENTIES" to "20대",
    "THIRTIES" to "30대",
    "FORTIES" to "40대",
    "FIFTIES_PLUS" to "50대 이상",
    "UNDISCLOSED" to "선택 안 함",
)

/** 성별 (서버 값, 화면 문구). */
internal val GENDER_OPTIONS = listOf("MALE" to "남성", "FEMALE" to "여성", "UNDISCLOSED" to "선택 안 함")

/** 로그인 방식 화면 문구 (MeResponse.loginType = EMAIL 또는 KAKAO). 아직 모르면 빈 문자열 */
internal fun loginTypeLabel(value: String): String = when (value) {
    "KAKAO" -> "카카오 로그인"
    "EMAIL" -> "이메일 로그인"
    else -> ""
}

// ---------------- 작은 카드 (개인정보 관리 화면 · 온보딩 1단계 공용) ----------------
// 원래 SettingScreen.kt 안에 있던 것을 온보딩도 같이 쓰게 되면서 공용 파일인 여기로 옮김 (코드 내용은 그대로)

// ---- 작은 카드 여백 (개인정보 관리 화면 성별·나이대·관심 카테고리 카드, 온보딩 1단계 카드. 다른 카드는 위 CARD_* 값 그대로) ----
// 카드 3개 + 계정 카드 + 버튼이 스크롤 없이 한 화면에 들어가도록 위아래 여백만 줄임. 좌우 여백(CARD_H_PADDING)은 그대로라
// 글자 시작선은 다른 카드와 같음. 더 줄이거나 늘리고 싶으면 이 세 값만 고치면 됨

/** 작은 카드 제목 줄 위 여백 (보통 카드는 CARD_V_PADDING = 16dp) */
private val COMPACT_HEADER_TOP: Dp = 10.dp

/** 작은 카드 제목 줄 아래(구분선 위) 여백 (보통 카드는 12dp) */
private val COMPACT_HEADER_BOTTOM: Dp = 8.dp

/** 작은 카드 칩 줄의 위아래 여백 (보통 카드는 CARD_BODY_V_PADDING = 12dp) */
private val COMPACT_BODY_V: Dp = 8.dp

/**
 * 작은 카드용 제목 줄 + 구분선. MyPageCommon.kt의 CardHeader와 모양은 같고 위아래 여백만 작음
 * (CardHeader는 다른 화면도 같이 써서 직접 고치지 않고 여기에 작은 버전을 따로 둠)
 *
 *   [제목 ..................... (weight 1f)][trailing (예: "2/3")]
 *   ───────────────────────────────────────────────
 *
 * trailing은 관심 카테고리의 "고른 수/최대"처럼 오른쪽 끝에 붙는 흐린 글자. 제목 칸이 weight(1f)라
 * 숫자가 바뀌어도 제목과 숫자 위치가 그대로
 * 쓰는 곳: 개인정보 관리 화면(SettingScreen.kt), 온보딩 1단계(OnboardingScreen.kt)
 * trailingStyle: 오른쪽 흐린 글자의 크기. 기본은 labelLarge(개인정보 관리 화면 "2/3"),
 *                온보딩의 "필수"처럼 더 작게 보이고 싶으면 labelSmall 등을 넘김
 */
@Composable
internal fun CompactCardHeader(
    title: String,
    trailing: String? = null,
    trailingStyle: TextStyle = MaterialTheme.typography.labelLarge, // 오른쪽 흐린 글자 크기
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING)
                .padding(top = COMPACT_HEADER_TOP, bottom = COMPACT_HEADER_BOTTOM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OneLineText(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                OneLineText(
                    trailing,
                    style = trailingStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = CARD_H_PADDING),
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

/**
 * (서버 값, 화면 문구) 목록을 칩으로 줄바꿈해서 늘어놓음.
 * - 위아래 여백은 COMPACT_BODY_V(8dp)로 보통 카드(12dp)보다 작게
 * - LocalMinimumInteractiveComponentSize = 0: Material 칩은 기본으로 누르는 영역을 48dp 높이로 잡아서
 *   칩(32dp) 위아래에 8dp씩 빈칸이 생김. 이걸 꺼서 줄 높이를 32dp로 줄이고, 줄 사이는 verticalArrangement 6dp로 띄움
 *   (칩 사이가 6~8dp 떨어져 있어서 손가락으로 눌러도 옆 칩이 잘못 눌리지 않음)
 */
// 쓰는 곳: 개인정보 관리 화면(성별·나이대·관심 카테고리), 온보딩 1단계(성별·연령대)
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipGroup(
    options: List<Pair<String, String>>,
    isSelected: (String) -> Boolean,
    onClick: (String) -> Unit,
    isEnabled: (String) -> Boolean = { true },
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), // 칩 줄이 넘어갈 때 줄 사이 간격
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CARD_H_PADDING, vertical = COMPACT_BODY_V),
        ) {
            options.forEach { (value, label) ->
                // 앱 공용 알약 칩 (ui/theme/PillChip.kt). compact = true라서 높이 32dp + 작은 글자
                PillChip(
                    label = label,
                    selected = isSelected(value),
                    onClick = { onClick(value) },
                    enabled = isEnabled(value),
                    compact = true,
                )
            }
        }
    }
}