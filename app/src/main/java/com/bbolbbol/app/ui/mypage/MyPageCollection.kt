package com.bbolbbol.app.ui.mypage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.data.Place
import com.bbolbbol.app.ui.theme.categoryColor

// =====================================================================================
// 마이페이지 "내 주변 도감" 카드 (20단계): 내 위치에서 2km 안의 장소 중 가 본 곳을 카테고리별로 셈
//
//   내 주변 2km 도감                    가 본 곳 18/143
//   ● 카페        ▓▓▓░░░░░░░░░    3/12
//   ● 유적지      ▓▓▓▓▓░░░░░░░    5/18
//   ...                                  (전체가 많은 순으로 최대 6줄)
//   그 밖 9곳                        가까운 200곳 기준
//
// - 데이터: GET /places?lat=&lng=&radius=2000&size=200 (카테고리 전부). 장소마다 오는 visitedBefore(한 번이라도 인증)로 셈
// - 기간 한정 행사(EVENT)는 넣지 않음: 기간이 끝나면 사라지는 곳이라 "모으는" 도감의 분모가 될 수 없음
// - 서버는 가까운 순으로 200곳까지만 줌 → 200곳이 왔으면 "가까운 200곳 기준"이라고 적음
// - 위치: 권한을 새로 요청하지 않고 이미 허용된 위치만 씀 (ui/map/의 rememberMyLocation, 균형 정확도로 30초마다). 위치를 모르면 그 까닭을 안내함
// - 쓰는 값: MyPageUiState.collection / collectionLoading / collectionFailed (MyPageViewModel.locationUpdated)
// 서버에 도감 API는 없음 (명세에 없는 앱 화면 기능). 구별 도감은 서버 API가 필요해서 하지 않음
// =====================================================================================

/** 도감이 장소를 받는 반경(m) */
const val COLLECTION_RADIUS_M = 2000

/** 도감이 한 번에 받는 장소 수 (서버 최대). 이만큼 왔으면 더 있을 수 있어서 "가까운 200곳 기준"이라고 적음 */
const val COLLECTION_SIZE = 200

/** 도감이 내 위치를 받는 주기(ms). 2km 범위만 알면 돼서 홈·지도(5초)보다 길게 */
const val COLLECTION_LOCATION_INTERVAL_MS = 30_000L

/** 도감에 줄로 보여 주는 카테고리 수. 넘는 카테고리는 "그 밖 N곳"으로 묶음 */
const val COLLECTION_MAX_ROWS = 6

/** 도감에 넣지 않는 카테고리: 기간 한정 행사 (ui/map/QuestEvent.kt의 EVENT_CATEGORY와 같은 코드) */
private const val COLLECTION_EXCLUDED = "EVENT"

/** 도감 한 줄. category = 카테고리 코드(색), name = 화면에 쓰는 이름, visited / total = 가 본 곳 / 전체 */
data class CollectionRow(val category: String, val name: String, val visited: Int, val total: Int)

/**
 * 주변 도감.
 *   visited / total = 가 본 곳 / 전체 (행사 장소 제외)
 *   rows       = 카테고리별 줄. 전체가 많은 순(같으면 이름 순)으로 최대 COLLECTION_MAX_ROWS줄
 *   otherCount = 줄에 못 든 카테고리의 장소 수 ("그 밖 N곳"). 없으면 0
 *   capped     = 서버가 줄 수 있는 만큼(COLLECTION_SIZE) 꽉 채워 옴 → "가까운 200곳 기준"
 */
data class CollectionStats(
    val visited: Int,
    val total: Int,
    val rows: List<CollectionRow>,
    val otherCount: Int,
    val capped: Boolean,
)

/**
 * 주변 장소 목록으로 도감을 만듦.
 *   places        = GET /places 응답 (내 위치에서 2km, 가까운 순 최대 200곳)
 *   categoryNames = 카테고리 코드 → 이름 (GET /place-categories). 표에 없는 코드는 코드 그대로 보여 줌
 */
fun collectionStats(places: List<Place>, categoryNames: Map<String, String>): CollectionStats {
    val counted = places.filter { it.category != COLLECTION_EXCLUDED }
    val rows = counted.groupBy { it.category }
        .map { (code, group) -> CollectionRow(code, categoryNames[code] ?: code, group.count { it.visitedBefore }, group.size) }
        .sortedWith(compareByDescending<CollectionRow> { it.total }.thenBy { it.name })
    return CollectionStats(
        visited = counted.count { it.visitedBefore },
        total = counted.size,
        rows = rows.take(COLLECTION_MAX_ROWS),
        otherCount = rows.drop(COLLECTION_MAX_ROWS).sumOf { it.total },
        capped = places.size >= COLLECTION_SIZE, // 행사 장소를 빼기 전의 응답 크기로 봄 (서버가 자른 기준)
    )
}

/**
 * 도감을 아직 못 보여 줄 때의 안내. 내 위치를 알면 null (도감이나 불러오는 중 표시를 보임).
 *   locationKnown = 도감을 받을 내 위치를 앎 (기기가 기억하는 마지막 위치 포함)
 *   coarse = 대략적인 위치 이상 허용, gpsOn = 기기 위치(GPS)가 켜짐, timedOut = 시간 안에 위치를 못 받음
 */
fun collectionLocationNotice(locationKnown: Boolean, coarse: Boolean, gpsOn: Boolean, timedOut: Boolean): String? = when {
    locationKnown -> null
    !coarse -> "위치를 허용하면 내 주변 도감을 보여줘요. 지도 탭에서 허용할 수 있어요."
    !gpsOn -> "휴대폰 위치(GPS)를 켜면 내 주변 도감을 보여줘요."
    timedOut -> "내 위치를 찾지 못했어요. 잠시 뒤 마이 탭에 다시 들어와 주세요."
    else -> "내 위치를 찾는 중이에요…"
}

/**
 * 도감 줄 대신 보여 줄 안내 (도감에 장소가 하나도 없거나 아직 못 받았을 때).
 *   받았는데 비었음 → 주변에 장소가 없음
 *   위치를 모름(notice) → 그 까닭. 지난번 요청의 실패(failed)보다 먼저 봄: 위치를 모르면 다시 받을 수도 없어서, 지금 할 일(허용, GPS 켜기)을 알려 줌
 *   요청이 실패함 → 불러오지 못함
 *   그 밖(위치는 알고 응답을 기다림) → 불러오는 중
 */
internal fun collectionMessage(stats: CollectionStats?, failed: Boolean, notice: String?): String = when {
    stats != null -> "${COLLECTION_RADIUS_M / 1000}km 안에 모을 장소가 아직 없어요"
    notice != null -> notice
    failed -> "불러오지 못했어요. 잠시 뒤 마이 탭에 다시 들어와 주세요."
    else -> "주변 장소를 불러오는 중…"
}

/** 가로 막대 높이 */
private val COLLECTION_BAR_HEIGHT = 8.dp

/** 줄 앞 카테고리 색 점 크기 */
private val COLLECTION_DOT = 10.dp

/** 카테고리 이름 칸 폭. 가장 긴 이름("스터디카페")이 한 줄에 들어가고, 줄마다 막대가 같은 x에서 시작함 */
private val COLLECTION_NAME_WIDTH = 76.dp

/** "12/143" 칸 폭. 줄마다 막대가 같은 x에서 끝남 */
private val COLLECTION_COUNT_WIDTH = 52.dp

/**
 * 주변 도감 카드.
 *   stats   = 받은 도감. 아직 못 받았으면 null
 *   failed  = 요청이 실패함
 *   notice  = 내 위치를 몰라 받지 못할 때의 안내 (collectionLocationNotice). 도감을 받았으면 쓰지 않음
 */
@Composable
internal fun CollectionCard(stats: CollectionStats?, failed: Boolean, notice: String?) {
    val colors = MaterialTheme.colorScheme
    MyPageCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = CARD_H_PADDING, vertical = CARD_V_PADDING)) {
            // 제목 줄: 내 주변 2km 도감 ........ 가 본 곳 18/143
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OneLineText(
                    "내 주변 ${COLLECTION_RADIUS_M / 1000}km 도감",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                if (stats != null && stats.total > 0) {
                    OneLineText("가 본 곳 ${stats.visited}/${stats.total}", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                }
            }
            Spacer(Modifier.height(16.dp))
            when {
                // 받은 도감이 있으면 다시 받는 중에도 그대로 보여 줌 (깜빡임 방지)
                stats != null && stats.total > 0 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        stats.rows.forEach { CollectionRowLine(it) }
                    }
                    // 아래 작은 글: 왼쪽 "그 밖 N곳", 오른쪽 "가까운 200곳 기준". 둘 다 없으면 줄도 없음
                    if (stats.otherCount > 0 || stats.capped) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth()) {
                            OneLineText(
                                if (stats.otherCount > 0) "그 밖 ${stats.otherCount}곳" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (stats.capped) {
                                OneLineText("가까운 ${COLLECTION_SIZE}곳 기준", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                // 그 밖에는 안내 한두 줄: 주변에 장소 없음 / 위치를 모름 / 실패 / 불러오는 중 (collectionMessage)
                else -> CollectionMessage(collectionMessage(stats, failed, notice))
            }
        }
    }
}

/** 도감 대신 보여 주는 안내 한두 줄 (가운데, 흐린 글씨) */
@Composable
private fun CollectionMessage(text: String) = EmptyText(text, Modifier.fillMaxWidth().padding(vertical = 12.dp))

/** 도감 한 줄: [●] 이름 [가로 막대 ......] 3/12. 막대는 카테고리 색(지도 핀과 같음), 바탕은 같은 색을 옅게 */
@Composable
private fun CollectionRowLine(row: CollectionRow) {
    val color = categoryColor(row.category)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(COLLECTION_DOT).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        OneLineText(row.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(COLLECTION_NAME_WIDTH))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(COLLECTION_BAR_HEIGHT).clip(CircleShape).background(color.copy(alpha = 0.18f))) {
            // 한 곳이라도 가 봤으면 막대가 보이게 최소 길이를 둠
            val fraction = collectionBarFraction(row.visited, row.total)
            if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(color, CircleShape))
        }
        OneLineText(
            "${row.visited}/${row.total}",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.width(COLLECTION_COUNT_WIDTH),
        )
    }
}

/** 가로 막대를 채울 비율(0~1). 가 본 곳이 없으면 0, 한 곳이라도 있으면 너무 짧아 안 보이지 않게 최소 6% */
internal fun collectionBarFraction(visited: Int, total: Int): Float =
    if (visited <= 0 || total <= 0) 0f else (visited.toFloat() / total).coerceIn(0.06f, 1f)
