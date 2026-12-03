package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// ======================================================================
// 알약 모양 탭 (여러 화면에서 같이 씀)
//
// 원래 RankingScreen.kt 안에 private으로 있던 것을 그대로 옮겨 온 것.
// 랭킹 화면, 마이페이지 화면, 포인트 내역 화면이 같은 모양의 탭을 쓰도록 여기 한 곳에 둠.
// 모양을 바꾸고 싶으면 이 파일만 고치면 세 화면이 같이 바뀜.
//
// 쓰는 곳:
//   - RankingScreen      : [일간][주간][월간] (strong = false), [유저][인기 장소][연속 참여] (strong = true)
//   - MyPageScreen        : [주간][월간][연간] (strong = false)
//   - PointHistoryScreen : [전체][퀘스트][사진 보너스] (strong = false)
// ======================================================================

/**
 * 알약 모양 탭. 바깥 흰 알약 안에 칸들이 있고, 고른 칸만 색이 칠해짐.
 *
 * labels  : 칸에 보일 글자들 (왼쪽부터)
 * selected: 지금 고른 칸의 번호 (0부터)
 * strong  : true  = 고른 칸을 진한 보라(primary)로 칠하고, 칸들을 같은 너비로 나눔 (화면 폭을 꽉 채우는 큰 탭)
 *           false = 고른 칸을 연보라(primaryContainer)로 칠하고, 칸은 글자 길이만큼만 차지 (작은 기간 탭)
 * modifier: 바깥 알약에 붙음. strong = true일 때는 보통 Modifier.fillMaxWidth()를 같이 넘김
 * onSelect: 칸을 누르면 그 칸의 번호를 넘겨줌. 같은 칸을 다시 눌러도 불리니, 무시할지는 ViewModel에서 정함
 */
@Composable
fun PillTabs(
    labels: List<String>,
    selected: Int,
    strong: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // 바깥 알약 (기본 Surface 색 = 흰색 카드 색)
    Surface(shape = CircleShape, modifier = modifier) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEachIndexed { index, label ->
                val on = index == selected
                // 칸 하나. selected/onClick이 있는 Surface라서 누르면 물결 효과와 접근성(선택됨) 정보가 같이 붙음
                Surface(
                    selected = on,
                    onClick = { onSelect(index) },
                    shape = CircleShape,
                    // 안 고른 칸은 투명(바깥 흰색이 보임), 고른 칸은 strong에 따라 진한/연한 보라
                    color = if (!on) Color.Transparent else if (strong) colors.primary else colors.primaryContainer,
                    contentColor = if (!on) colors.onSurfaceVariant else if (strong) colors.onPrimary else colors.onPrimaryContainer,
                    // strong이면 칸들이 남은 폭을 똑같이 나눠 가짐
                    modifier = if (strong) Modifier.weight(1f) else Modifier,
                ) {
                    // 칸 높이 40dp, 글자 양옆 여백 14dp
                    Box(Modifier.height(40.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
