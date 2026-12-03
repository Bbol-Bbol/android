package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.StatsBar
import com.bbolbbol.app.data.StatsResponse
import com.bbolbbol.app.ui.theme.PawIcon
import java.time.LocalDate
import java.time.YearMonth

// =====================================================================================
// 마이페이지 "기간 카드" (발바닥 달력)
//
// - 부르는 곳: MyPageScreen.kt의 MyPageScreen → PeriodActivityCard(...)
// - 그리는 것: < 기간 > 이동, 점수 + "지난달보다" 배지, 인증·장소·일수 한 줄 요약,
//              주간 = 월~일 한 줄 도장(WeekRow), 월간 = 발바닥 달력(MonthGrid), 연간 = 12달 히트맵(YearHeatmap), 범례
// - 쓰는 값: MyPageUiState.periodStats (GET /users/me/stats?period=WEEK|MONTH|YEAR&date=...)
//            timeline(하루하루 또는 한 달씩의 점수) → 도장/히트맵, totalPoint + previous.totalPoint → 배지
// - 기간 계산 함수(periodStart, canGoNext, periodTitle)는 ViewModel(날짜 이동)과 categoryTitle(도넛 제목)에서도 써서 MyPageScreen.kt에 있음
// - 도장을 누르면 뜨는 하루 바텀시트(DayActivitySheet)는 MyPageDayActivitySheet.kt에 있음
// =====================================================================================

/**
 * 발바닥 도장 색이 진해지는 하루 점수 기준.
 * 그날 받은 점수(사진 보너스 포함)가 이 값 이상이면 진한 보라, 미만이면 연보라
 */
private const val STAMP_DARK_THRESHOLD = 300L

// ---------------- 3) 기간 카드 = 발바닥 달력 ----------------

/** 요일 머리글. 달력은 월요일부터 시작 (참고 이미지 1과 같음) */
private val WEEKDAY_LABELS = listOf("월", "화", "수", "목", "금", "토", "일")

/** 날짜 칸 사이 간격. 칸은 정사각형(aspectRatio 1f)이고 이 여백만큼 안쪽에 도장을 그림 */
private val DAY_CELL_GAP = 2.dp

/** 날짜 칸 가로:세로 비율. 1f = 정사각형 (도장도 정사각형). 달력을 더 낮추고 싶으면 키우면 됨 (1.4f = 높이가 폭의 약 70%) */
private val DAY_CELL_RATIO = 1f

/** 도장 안 발바닥 크기 */
private val STAMP_PAW_SIZE = 18.dp

/** 범례의 작은 색 네모 크기 */
private val LEGEND_SWATCH_SIZE = 12.dp

/** 연간 히트맵 칸 가로:세로 비율. 조금 납작해서 4x3이 달력보다 낮게 들어감 */
private const val HEATMAP_CELL_RATIO = 1.3f

/** 히트맵 칸 사이 간격 */
private val HEATMAP_GAP = 8.dp

/**
 *   <            11/30 ~ 12/6            >       ← 주간. 월간 "2026년 11월", 연간 "2026년"
 *          2,450점 [▼600 지난달보다]
 *     인증 14회 · 장소 9곳 · 12일 다녀왔어요
 *    월   화   수   목   금   토   일
 *   [🐾]  2  [🐾] ...                            ← 주간 = 한 줄, 월간 = 달력, 연간 = 12달 히트맵
 *        ■ 300점 미만   ■ 300점 이상            ← 연간은 "적게 ■■■■ 많이"
 *
 * 도장이 있는 날을 누르면 그날 바텀시트(DayActivitySheet), 히트맵의 달을 누르면 그 달 월간 탭
 * internal: MyPageScreen.kt에서 불러 써야 해서 private 대신 internal
 */
@Composable
internal fun PeriodActivityCard(
    ui: MyPageUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
    onMonthClick: (YearMonth) -> Unit,
) {
    // 지금 탭의 응답만 씀 (탭을 막 바꿔서 이전 탭 응답이 남아 있으면 안 그림)
    val stats = ui.periodStats?.takeIf { it.period == ui.period.name }
    val timeline = stats?.timeline.orEmpty()

    MyPageCard {
        Column(
            // 제목 줄(CardHeader)이 없는 카드라서 MyPageCommon.kt 규칙대로 위아래 CARD_V_PADDING(16dp)
            modifier = Modifier.padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // "오늘" 버튼은 주간·월간에서 이번 기간이 아닐 때만
            val showToday = ui.period != StatsPeriod.YEAR &&
                    periodStart(ui.period, ui.anchor) != periodStart(ui.period, LocalDate.now())
            PeriodNavigator(periodTitle(ui.period, ui.anchor), canGoNext(ui.period, ui.anchor), showToday, onPrev, onNext, onToday)
            PointWithChange(stats, ui.period)
            Spacer(Modifier.height(4.dp))
            ActivitySummaryLine(stats, ui.period)
            Spacer(Modifier.height(8.dp))
            when (ui.period) {
                StatsPeriod.WEEK -> {
                    WeekdayHeader()
                    Spacer(Modifier.height(4.dp))
                    WeekRow(periodStart(StatsPeriod.WEEK, ui.anchor), timeline, onDayClick)
                }
                StatsPeriod.MONTH -> {
                    WeekdayHeader()
                    Spacer(Modifier.height(4.dp))
                    MonthGrid(YearMonth.from(ui.anchor), timeline, onDayClick)
                }
                StatsPeriod.YEAR -> YearHeatmap(ui.anchor.year, timeline, onMonthClick)
            }
            Spacer(Modifier.height(8.dp))
            if (ui.period == StatsPeriod.YEAR) YearLegend() else StampLegend()
        }
    }
}

/**
 *   [<]        2026년 11월        [>]
 *
 * 화살표는 양 끝 고정, 가운데 제목은 weight(1f) + 가운데 정렬 → 글자 길이가 바뀌어도 제목 위치가 그대로.
 * 이번 주/달/해면 > 를 흐리게 하고 못 누르게 함 (서버가 미래 날짜를 거절함)
 * showToday면 제목 칸 오른쪽 끝(> 바로 왼쪽)에 작은 연보라 "오늘" 알약 → 누르면 오늘이 들어 있는 주/달로
 */
@Composable
private fun PeriodNavigator(
    title: String,
    canGoNext: Boolean,
    showToday: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "이전",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 제목 칸: 제목은 가운데, "오늘" 알약은 칸 오른쪽 끝에 겹쳐 그림 → 알약이 생겨도 제목이 안 밀림
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            OneLineText(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
            )
            if (showToday) {
                Surface(
                    onClick = onToday,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer, // 탭에서 고른 칸과 같은 연보라
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    OneLineText(
                        "오늘",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "다음",
                // 못 누를 때는 Material 비활성 투명도(0.38)로 흐리게
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (canGoNext) 1f else 0.38f),
            )
        }
    }
}

/**
 *   2,450점 [▼600 지난달보다]
 *
 * - 점수: 이 기간 합계 (stats의 totalPoint, 사진 보너스 포함). formatPoint(MyPageCommon.kt)로 "2,450점"
 * - 배지: 바로 앞 기간(stats.previous.totalPoint)과의 차이. 서버가 준 앞 기간 값을 그대로 씀
 * - 아직 못 받았으면 점수 자리에 "-"이고 배지는 없음
 */
@Composable
private fun PointWithChange(stats: StatsResponse?, period: StatsPeriod) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OneLineText(
            stats?.let { formatPoint(it.totalPoint) } ?: "-",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary, // 큰 보라 숫자
        )
        if (stats != null) {
            Spacer(Modifier.width(8.dp))
            ChangeBadge(stats.totalPoint - stats.previous.totalPoint, period)
        }
    }
}

/**
 * 앞 기간과 비교한 작은 알약.
 *   늘었으면  "▲600 지난달보다" 보라 글자 + 연보라 바탕
 *   줄었으면  "▼600 지난달보다" 회색 글자 + 연회색 바탕 (빨간색은 안 씀)
 *   같으면    "지난달과 같아요"  회색
 * "지난주/지난달/작년", "지난달과" 같은 말은 StatsPeriod(MyPageScreen.kt)의 previousWord, previousWith를 씀
 */
@Composable
private fun ChangeBadge(diff: Long, period: StatsPeriod) {
    val up = diff > 0
    val text = when {
        diff > 0 -> "▲%,d %s보다".format(diff, period.previousWord)
        diff < 0 -> "▼%,d %s보다".format(-diff, period.previousWord)
        else -> "${period.previousWith} 같아요"
    }
    Surface(
        shape = CircleShape,
        color = if (up) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        OneLineText(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (up) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 *   인증 14회 · 장소 9곳 · 12일 다녀왔어요
 *
 * - 인증 = completionCount, 장소 = placeCount (서로 다른 장소 수)
 * - 다녀온 날: 주간·월간은 timeline(하루하루)에서 방문이 1 이상인 날 수.
 *   연간 timeline은 한 달씩만 와서 날 수를 알 수 없음 → 연간은 "N달 다녀왔어요"(방문이 있던 달 수)
 * - 아직 못 받았으면 빈 줄 (높이는 그대로라 아래 칸이 들썩이지 않음)
 */
@Composable
private fun ActivitySummaryLine(stats: StatsResponse?, period: StatsPeriod) {
    val text = stats?.let {
        val active = it.timeline.count { bar -> bar.count > 0 }
        val visited = if (period == StatsPeriod.YEAR) "${active}달" else "${active}일"
        "인증 %,d회 · 장소 %,d곳 · %s 다녀왔어요".format(it.completionCount, it.placeCount, visited)
    } ?: " "
    OneLineText(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/**
 * 주간: 월~일 한 줄 (weekStart = 그 주 월요일).
 * 칸 모양은 월간 달력(MonthGrid)과 같음 → 탭을 바꿔도 도장 크기가 같음
 */
@Composable
private fun WeekRow(weekStart: LocalDate, days: List<StatsBar>, onDayClick: (LocalDate) -> Unit) {
    // "2026-11-30" → 그날 기록 (MonthGrid와 같은 방식)
    val byDate = days.mapNotNull { bar -> runCatching { LocalDate.parse(bar.label) }.getOrNull()?.let { it to bar } }.toMap()
    Row(Modifier.fillMaxWidth()) {
        for (i in 0..6) {
            val date = weekStart.plusDays(i.toLong())
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(DAY_CELL_RATIO)
                    .padding(DAY_CELL_GAP),
                contentAlignment = Alignment.Center,
            ) {
                DayCell(date, byDate[date], onDayClick)
            }
        }
    }
}

/**
 * 연간: 12달 히트맵 (4칸 x 3줄 둥근 네모).
 * - 색: 보라(primary)를 그해 가장 많이 받은 달 대비 비율만큼 진하게 (투명도 0.2 ~ 1.0). 0점인 달은 연회색
 * - 글자: 진한 칸(비율 50% 이상)은 흰 글자, 나머지는 회색 글자
 * - 누르면 그 달 월간 탭으로. 아직 안 온 달(미래)은 흐리고 못 누름
 * - timeline label이 "2026-03" 모양 (YEAR)
 */
@Composable
private fun YearHeatmap(year: Int, months: List<StatsBar>, onMonthClick: (YearMonth) -> Unit) {
    val byMonth = months.mapNotNull { bar -> runCatching { YearMonth.parse(bar.label) }.getOrNull()?.let { it to bar } }.toMap()
    val maxPoint = byMonth.values.maxOfOrNull { it.point }?.coerceAtLeast(1L) ?: 1L
    val thisMonth = YearMonth.now()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(HEATMAP_GAP)) {
        (1..12).chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(HEATMAP_GAP)) {
                row.forEach { m ->
                    val ym = YearMonth.of(year, m)
                    val point = byMonth[ym]?.point ?: 0L
                    val future = ym.isAfter(thisMonth)
                    val level = point.toFloat() / maxPoint // 0 ~ 1
                    val bg = if (point > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f + 0.8f * level)
                    else MaterialTheme.colorScheme.surfaceVariant
                    val textColor = if (point > 0 && level >= 0.5f) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(HEATMAP_CELL_RATIO)
                            .clip(MaterialTheme.shapes.small) // 12dp 둥근 네모 (Shape.kt)
                            .background(bg)
                            .clickable(enabled = !future) { onMonthClick(ym) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${m}월",
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor.copy(alpha = if (future) 0.38f else 1f),
                        )
                    }
                }
            }
        }
    }
}

/** 연간 범례: 적게 ■■■■ 많이 (히트맵 진하기 설명) */
@Composable
private fun YearLegend() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OneLineText("적게", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        listOf(0.2f, 0.47f, 0.73f, 1f).forEach { alpha ->
            Box(
                Modifier
                    .padding(horizontal = 1.5.dp)
                    .size(LEGEND_SWATCH_SIZE)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha)),
            )
        }
        Spacer(Modifier.width(6.dp))
        OneLineText("많이", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 월 화 수 목 금 토 일. 칸마다 weight(1f)라 아래 날짜 칸과 세로줄이 정확히 맞음 */
@Composable
private fun WeekdayHeader() {
    Row(Modifier.fillMaxWidth()) {
        WEEKDAY_LABELS.forEach { label ->
            OneLineText(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 한 달 날짜 칸.
 * - 1일의 요일만큼 앞을 빈 칸으로 채움 (월요일=1 → 빈 칸 0개, 일요일=7 → 빈 칸 6개)
 * - 마지막 줄도 7칸이 되게 뒤를 빈 칸으로 채움 → 모든 줄의 칸 폭이 같음
 * - 날짜마다 timeline에서 같은 날(label = "2026-11-05")을 찾아 도장을 찍을지 정함
 */
@Composable
private fun MonthGrid(month: YearMonth, days: List<StatsBar>, onDayClick: (LocalDate) -> Unit) {
    // "2026-11-05" → 그날 기록. 서버 label 모양이 달라 읽지 못하면 그 줄은 건너뜀
    val byDate = days.mapNotNull { bar -> runCatching { LocalDate.parse(bar.label) }.getOrNull()?.let { it to bar } }.toMap()
    val leadingBlanks = month.atDay(1).dayOfWeek.value - 1 // DayOfWeek: 월=1 ... 일=7
    val cells: List<LocalDate?> = List(leadingBlanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val padded = cells + List((7 - cells.size % 7) % 7) { null }

    Column(Modifier.fillMaxWidth()) {
        padded.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(DAY_CELL_RATIO) // 정사각형 칸
                            .padding(DAY_CELL_GAP),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (date != null) DayCell(date, byDate[date], onDayClick)
                    }
                }
            }
        }
    }
}

/**
 * 날짜 한 칸.
 * - 그날 방문(count)이 있으면 둥근 네모 도장 + 발바닥(Paw.kt의 PawIcon). 누르면 바텀시트
 *     그날 점수(point, 사진 보너스 포함) ≥ 300 → 진한 보라(primary) 바탕 + 흰 발바닥
 *     그날 점수 < 300             → 연보라(primaryContainer) 바탕 + 보라 발바닥
 * - 방문이 없으면 날짜 숫자만 흐리게 (안 눌림)
 */
@Composable
private fun DayCell(date: LocalDate, bar: StatsBar?, onDayClick: (LocalDate) -> Unit) {
    if (bar != null && bar.count > 0) {
        val dark = bar.point >= STAMP_DARK_THRESHOLD
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.small) // 12dp 둥근 네모 (Shape.kt)
                .background(if (dark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer)
                .clickable { onDayClick(date) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                PawIcon,
                contentDescription = "${date.dayOfMonth}일 활동 보기",
                tint = if (dark) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(STAMP_PAW_SIZE),
            )
        }
    } else {
        Text(
            "${date.dayOfMonth}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** ■ 300점 미만   ■ 300점 이상 (도장 색 설명) */
@Composable
private fun StampLegend() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LegendItem(MaterialTheme.colorScheme.primaryContainer, "${STAMP_DARK_THRESHOLD}점 미만")
        Spacer(Modifier.width(16.dp))
        LegendItem(MaterialTheme.colorScheme.primary, "${STAMP_DARK_THRESHOLD}점 이상")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(LEGEND_SWATCH_SIZE)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        OneLineText(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
