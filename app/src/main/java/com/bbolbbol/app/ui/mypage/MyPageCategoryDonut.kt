package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.StatsCategory
import com.bbolbbol.app.ui.theme.categoryColor

// =====================================================================================
// 마이페이지 "카테고리 카드" (카테고리 도넛 + 범례)
//
// MyPageScreen.kt가 너무 길어서 도넛 그리는 부분만 이 파일로 옮김. 코드 내용은 그대로고 자리만 바뀜.
// - 부르는 곳: MyPageScreen.kt의 MyPageScreen → CategoryCard(ui)
// - 쓰는 값: MyPageUiState.periodStats.categories (기간 카드와 같은 GET /users/me/stats 응답을 같이 씀)
//            MyPageUiState.categoryNames (GET /place-categories, 코드 → 이름)
// - 카드 제목 함수(categoryTitle)는 MyPageScreen.kt에 있음
// =====================================================================================

// ---------------- 4) 카테고리 카드 = 기간 카테고리 도넛 ----------------

/** 도넛 지름. 오른쪽에 범례가 붙어서 예전(168dp)보다 작게 */
private val DONUT_SIZE = 136.dp

/** 도넛 두께. 지름이 168dp → 136dp로 줄어서, 직접 정한 비율(60/168)을 그대로 맞춤 */
private val DONUT_STROKE = 48.dp

/** 조각 사이 흰 틈 (각도). 조각이 하나뿐이면 틈 없이 한 바퀴 */
private const val DONUT_GAP_DEGREES = 2f

/** 도넛·범례 색의 진하기. 포인트 내역(PointHistoryScreen.kt VisitRow)의 아이콘 바탕과 같은 18%. 너무 흐리면 이 값만 올리면 됨 */
private const val CATEGORY_TINT_ALPHA = 0.18f

/** 범례의 색 네모 크기 */
private val DONUT_LEGEND_SWATCH = 12.dp

/**
 *   12월 카테고리
 *   ( 도넛 )   ■ 고궁·문화재   40%
 *              ■ 카페         25%
 *              ■ 시장         20%
 *              ■ 공원         15%
 *
 * - 기간 카드와 같은 기간 통계(ui.periodStats)의 categories를 씀 → 탭과 < > 에 따라 같이 바뀜
 * - 비율: 방문 횟수(count) 기준. count가 0인 카테고리는 뺌
 *   (api-docs: 적립 시각 기준이라 사진 보너스만 이 기간에 적립된 카테고리는 count 0으로 올 수 있음)
 * - 색: 지도 마커와 같은 카테고리 색(ui/theme/Color.kt의 categoryColor)을 18%로 연하게 (포인트 내역 아이콘 바탕과 같음)
 * - 이름: GET /place-categories 로 받은 이름 (못 받았으면 코드 그대로)
 * - 서버가 이미 "횟수 많은 순"으로 줘서 도넛도 12시 방향부터 많은 순, 범례도 위에서부터 많은 순
 * internal: MyPageScreen.kt에서 불러 써야 해서 private 대신 internal
 */
@Composable
internal fun CategoryCard(ui: MyPageUiState) {
    // 지금 탭의 응답만 씀 (탭을 막 바꿔서 이전 탭 응답이 남아 있으면 안 그림)
    val stats = ui.periodStats?.takeIf { it.period == ui.period.name }
    val categories = stats?.categories.orEmpty().filter { it.count > 0 }
    val total = categories.sumOf { it.count }

    MyPageCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 제목 줄(CardHeader)이 없는 카드라서 MyPageCommon.kt 규칙대로 위아래 CARD_V_PADDING(16dp)
                .padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING),
        ) {
            OneLineText(categoryTitle(ui.period, ui.anchor), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(16.dp))
            when {
                total > 0 -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CategoryDonut(
                        slices = categories.map { categoryColor(it.category).copy(alpha = CATEGORY_TINT_ALPHA) to it.count.toFloat() / total },
                        modifier = Modifier.size(DONUT_SIZE),
                    )
                    Spacer(Modifier.width(20.dp))
                    // 범례는 도넛 오른쪽에 세로로. 남는 폭을 다 써서 퍼센트가 카드 오른쪽 끝선에 맞음
                    CategoryLegend(categories, total, ui.categoryNames, Modifier.weight(1f))
                }
                // 받아 봤는데 이 기간에 방문이 없음 (받는 중이거나 실패면 아무것도 안 그림 → "없어요"가 깜빡이지 않게)
                stats != null -> EmptyText(
                    "이 기간에는 방문 기록이 없어요",
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        }
    }
}

/**
 * 도넛 차트. slices = (색, 비율 0~1) 목록이고 비율 합은 1.
 * 12시 방향(-90도)에서 시작해서 시계 방향으로 조각을 그림. 조각 사이에 DONUT_GAP_DEGREES만큼 틈을 둬서
 * 카드 흰 바탕이 보이게 함 (참고 이미지의 흰 줄)
 */
@Composable
private fun CategoryDonut(slices: List<Pair<Color, Float>>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = DONUT_STROKE.toPx()
        // 선은 가운데 기준으로 두께가 생겨서, 두께의 절반만큼 안쪽에 원을 그려야 바깥이 잘리지 않음
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val gap = if (slices.size > 1) DONUT_GAP_DEGREES else 0f
        var start = -90f
        slices.forEach { (color, fraction) ->
            val sweep = 360f * fraction
            drawArc(
                color = color,
                startAngle = start + gap / 2,
                sweepAngle = (sweep - gap).coerceAtLeast(0.5f), // 아주 작은 조각도 살짝은 보이게
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke),
            )
            start += sweep
        }
    }
}

/**
 * 범례: 도넛 오른쪽에 한 줄에 하나씩 세로로.  [■ 이름 ........ 40%]
 * 줄마다 이름은 남는 폭(weight 1f), 퍼센트는 오른쪽 끝 → 퍼센트 끝선이 같음
 */
@Composable
private fun CategoryLegend(
    categories: List<StatsCategory>,
    total: Int,
    names: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        categories.forEach { c ->
            LegendEntry(
                color = categoryColor(c.category).copy(alpha = CATEGORY_TINT_ALPHA), // 도넛 조각과 같은 연한 색
                name = names[c.category] ?: c.category,
                percent = "${Math.round(c.count * 100f / total)}%", // 반올림이라 합이 99~101%가 될 수 있음
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 범례 한 칸: [■][8dp][이름 (weight 1f)][퍼센트] */
@Composable
private fun LegendEntry(color: Color, name: String, percent: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(DONUT_LEGEND_SWATCH)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        OneLineText(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        OneLineText(
            percent,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
        )
    }
}
