package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.Category

// ======================================================================
// 알약 모양 칩 (여러 화면에서 같이 씀)
//
// Material 기본 FilterChip은 모서리가 살짝 둥근 네모 + 테두리라서 앱의 알약 탭(PillTabs)과 달라 보임.
// 그래서 PillTabs의 작은 탭(strong = false)과 같은 색 규칙으로 칩 하나를 따로 만들어 둠.
// 모양을 바꾸고 싶으면 이 파일만 고치면 쓰는 화면이 같이 바뀜.
//
// 쓰는 곳:
//   - OnboardingScreen : 성별, 연령대 (compact = false)
//   - SettingScreen    : 성별, 나이대, 관심 카테고리 (compact = true)
//   - CategoryChips    : 카테고리 버튼 줄 (색 점 + 고르면 카테고리 색 테두리). MapScreen 지도 위, ActivityLogScreen 목록 위
// ======================================================================

/**
 * 알약 모양 칩 하나.
 *
 * label   : 칩에 보일 글자
 * selected: 지금 골라져 있는지
 *           true  = 연보라(primaryContainer)로 칠함, 테두리 없음 (PillTabs의 고른 칸과 같은 색)
 *           false = 흰 바탕(surface) + 연한 회색 테두리(outlineVariant)
 * onClick : 칩을 누르면 불림. 이미 고른 칩을 다시 눌러도 불리니, 해제할지 말지는 ViewModel에서 정함
 *           (성별·연령대는 ViewModel에서 같은 값으로 다시 넣기만 해서 해제되지 않음)
 * modifier: 칩 바깥에 붙음
 * enabled : false면 누를 수 없고 38% 흐리게 보임 (관심 카테고리 3개가 다 찼을 때 안 고른 칩)
 * compact : true  = 높이 32dp + 작은 글자(labelMedium). 설정 화면 카드 안처럼 좁은 곳에서 씀
 *           false = 높이 36dp + 보통 글자(labelLarge). 온보딩처럼 넓은 화면에서 씀
 */
@Composable
fun PillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    // selected/onClick이 있는 Surface라서 누르면 물결 효과와 접근성(선택됨) 정보가 같이 붙음
    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape, // 양끝이 완전히 둥근 알약 모양
        // 고른 칩은 연보라, 안 고른 칩은 흰 바탕
        color = if (selected) colors.primaryContainer else colors.surface,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        // 안 고른 칩은 흰 배경 위에서도 보이도록 얇은 회색 테두리
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
        // 못 누르는 칩은 흐리게
        modifier = modifier.alpha(if (enabled) 1f else 0.38f),
    ) {
        // 칩 높이(32 또는 36dp), 글자 양옆 여백 16dp
        Box(
            Modifier.height(if (compact) 32.dp else 36.dp).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * 지도 위 카테고리 버튼 줄: [전체] [유적지] [카페] ... 옆으로 밀어서 봄.
 * 버튼의 색 점은 그 카테고리의 마커 색. selected = 고른 카테고리 코드(null = 전체)
 * 지지도(MapScreen)와 활동 일지(ActivityLogScreen) 두 파일이 써서 internal.
 * 쓰는 곳:
 *  - MapScreen        : 지도 위에 떠 있는 버튼 (elevated = true, 그림자 있음)
 *  - ActivityLogScreen: 활동 일지 목록 위 (elevated = false, 그림자 없음)
 * 활동 일지가 빠져도 elevated / contentPadding 옵션만 지워도 됨
 * (지도는 두 옵션 모두 기본값을 씀)
 */
@Composable
internal fun CategoryChips(
    categories: List<Category>,
    selected: String?,
    onSelect: (code: String?) -> Unit,
    modifier: Modifier = Modifier,
    elevated: Boolean = true,
    contentPadding: Dp = 0.dp,
) {
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val all = listOf<Pair<String?, String>>(null to "전체") + categories.map { it.code to it.name }
        all.forEach { (code, name) ->
            val on = code == selected
            val color = code?.let(::categoryColor) ?: MaterialTheme.colorScheme.primary
            Surface(
                selected = on,
                onClick = { onSelect(code) },
                shape = CircleShape,
                // 고른 버튼은 그 카테고리 색을 옅게 칠하고 테두리를 두름
                color = if (on) color.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.surface) else MaterialTheme.colorScheme.surface,
                border = if (on) BorderStroke(1.5.dp, color) else null,
                shadowElevation = if (elevated) 2.dp else 0.dp, // 그림자는 elevated일 때만
            ) {
                Row(
                    Modifier.height(36.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(10.dp).background(color, CircleShape))
                    Text(name, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
