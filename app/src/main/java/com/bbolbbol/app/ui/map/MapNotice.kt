package com.bbolbbol.app.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.ui.theme.PawPath

// ======================================================================
// 지도 위 안내 카드
//
// 장소 검색 결과가 없거나 불러오기에 실패했을 때 카테고리 버튼 줄 아래에 띄우는 카드.
//   MapNotice        : 카드 종류 (없음 / 고른 카테고리만 없음 / 불러오기 실패)
//   mapNotice()      : 지금 상태(MapUiState)에서 어떤 카드를 띄울지 정함 (MapNoticeTest로 확인)
//   mapNoticeText()  : 카드 제목·설명 문구
//   MapNoticeCard    : 카드 화면. MapScreen.kt의 위쪽 Column에서 부름
//   StoppedFootprints: 카드 왼쪽 그림 (발자국이 표지판 발치에서 멈춤)
// 카드에 쓰는 상태(placesError, searched)와 [다시 시도](retryPlaces)는 MapScreen.kt의 MapUiState·MapViewModel에 있음
// ======================================================================

/**
 * 지도 위 안내 카드(MapNoticeCard)의 종류
 *   EMPTY          : 검색은 됐는데 지금 화면 안에 장소가 하나도 없음
 *   EMPTY_CATEGORY : 장소는 있는데 고른 카테고리의 장소만 없음 → [카테고리 해제]
 *   LOAD_FAILED    : 장소 목록을 못 받음(인터넷 끊김, 서버 오류) → [다시 시도]
 */
internal enum class MapNotice { EMPTY, EMPTY_CATEGORY, LOAD_FAILED }

/**
 * 지금 상태에서 띄울 안내 카드. null이면 안 띄움. (화면과 떼어 놔서 MapNoticeTest로 확인함)
 *   - 불러오는 중이거나, "지도를 조금 더 확대한 뒤…" 안내(researchNotice)가 떠 있으면 안 띄움
 *   - 상세 시트·길잡이·목록에서 연 장소가 떠 있으면 안 띄움 (그쪽 화면이 우선)
 *   - 실패했으면 LOAD_FAILED. 예전 결과가 남아 있어도 띄움 (지금 보는 결과가 새로 받은 게 아님을 알려야 해서)
 *   - 첫 검색에 성공하기 전이면 아직 "없다"고 말하지 않음
 *   - 지도를 옮겨서 [이 지역 재검색]이 떠 있으면 "없음" 카드는 안 띄움 (예전 자리의 결과라서)
 *   - 전체가 0개면 EMPTY, 전체는 있는데 고른 카테고리만 0개면 EMPTY_CATEGORY
 */
internal fun mapNotice(ui: MapUiState): MapNotice? = when {
    ui.loading || ui.researchNotice != null -> null
    ui.selected != null || ui.guiding != null || ui.focus != null -> null
    ui.placesError != null -> MapNotice.LOAD_FAILED
    !ui.searched || ui.showResearch -> null
    ui.places.isEmpty() -> MapNotice.EMPTY
    ui.category != null && ui.places.none { it.category == ui.category } -> MapNotice.EMPTY_CATEGORY
    else -> null
}

/**
 * 안내 카드의 (제목, 설명) 문구.
 * categoryName: 고른 카테고리 이름(예: "카페"). 모르면 "이 카테고리"
 * message: 실패 문구(apiCall이 정함). 없으면 "잠시 후 다시 시도해 주세요."
 */
internal fun mapNoticeText(notice: MapNotice, categoryName: String?, message: String?): Pair<String, String> = when (notice) {
    MapNotice.EMPTY -> "이 근처엔 아직 퀘스트가 없어요" to "지도를 옮기거나 넓혀서 다른 곳을 찾아보세요."
    MapNotice.EMPTY_CATEGORY -> "이 근처엔 '${categoryName ?: "이 카테고리"}' 퀘스트가 없어요" to "다른 카테고리도 둘러볼까요?"
    MapNotice.LOAD_FAILED -> "서버와 연결되지 않았어요" to (message ?: "잠시 후 다시 시도해 주세요.")
}

/**
 * 지도 위 안내 카드: 결과 없음·불러오기 실패를 알려줌. 카테고리 버튼 줄 아래(재검색 버튼·알림 자리)에 뜸.
 *   왼쪽: 발자국이 표지판 발치에서 멈춘 그림(StoppedFootprints, 72dp). 실패일 때는 회색
 *   오른쪽: 제목(굵게) + 설명(회색 작은 글자) + 버튼([카테고리 해제] 또는 [다시 시도], EMPTY는 버튼 없음)
 * 모양은 카드와 같은 MaterialTheme.shapes.medium(20dp) + 살짝 그림자(지도 위에 떠 보이게)
 */
@Composable
internal fun MapNoticeCard(
    notice: MapNotice,
    categoryName: String?,
    message: String?,
    onClearCategory: () -> Unit,
    onRetry: () -> Unit,
) {
    val (title, body) = mapNoticeText(notice, categoryName, message)
    Surface(shape = MaterialTheme.shapes.medium, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StoppedFootprints(failed = notice == MapNotice.LOAD_FAILED, modifier = Modifier.size(72.dp))
            // 버튼(TextButton)은 누르기 쉽게 최소 48dp라 글자 아래가 14dp 빔 → 같은 만큼 위에도 줘서 글씨 묶음을 가운데로.
            // 버튼이 없는 EMPTY 카드는 아래가 비지 않으니 위 여백도 없음
            Column(Modifier.padding(top = if (notice == MapNotice.EMPTY) 0.dp else 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    body,
                    Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 버튼 글자가 제목·설명과 왼쪽 줄이 맞게 안쪽 여백을 0으로 둠 (누르는 자리 48dp는 그대로)
                when (notice) {
                    MapNotice.EMPTY_CATEGORY -> TextButton(onClick = onClearCategory, contentPadding = PaddingValues(0.dp)) {
                        Text("카테고리 해제", fontWeight = FontWeight.Bold)
                    }
                    MapNotice.LOAD_FAILED -> TextButton(onClick = onRetry, contentPadding = PaddingValues(0.dp)) {
                        Text("다시 시도", fontWeight = FontWeight.Bold)
                    }
                    MapNotice.EMPTY -> Unit // 누를 게 없음: 지도를 옮기면 [이 지역 재검색]이 뜸
                }
            }
        }
    }
}

/**
 * 안내 카드의 그림: 작은 나무 표지판(뒤, 오른쪽)과, 앞(왼쪽 아래)에서 걸어와 표지판 발치에서 멈춘 발자국 3개.
 * 이미지 파일 없이 그림. 좌표는 72x72 칸 기준이고, 실제 크기에 맞춰 늘림 (미리보기 preview-cards.png와 같은 값)
 *   - 발자국: 발바닥 모양(PawPath)을 줄여서 찍음. 멀수록(표지판 쪽) 작게, 최근 발자국일수록 진하게
 *   - 표지판: 기둥 + 둥근 판자(가운데 X) + 바닥 그림자. 원래 그림보다 1.12배 키우고 10칸 내림
 * failed = true(불러오기 실패)면 발자국·표지판 모두 회색 톤
 */
@Composable
private fun StoppedFootprints(failed: Boolean, modifier: Modifier = Modifier) {
    val paw = remember { PathParser().parsePathString(PawPath).toPath() } // 24x24 기준 발바닥 모양
    val tint = if (failed) Color(0xFF9B97B8) else MaterialTheme.colorScheme.primary // 발자국 색
    val wood = if (failed) Color(0xFFA6A2BF) else Color(0xFFB07A56) // 기둥·판자 테두리 (카페 색과 같은 나무색)
    val board = if (failed) Color(0xFFEEECF5) else Color(0xFFFFE9C7) // 판자 바탕
    Canvas(modifier) {
        val unit = size.width / 72f // 72칸 기준 좌표를 실제 픽셀로
        withTransform({ scale(unit, unit, pivot = Offset.Zero) }) {
            // 표지판: (51, 26)을 기준으로 1.12배 키운 뒤 아래로 10칸 내림 → 기둥 밑동이 마지막 발자국 바로 뒤에 옴
            withTransform({
                translate(51f, 36f)
                scale(1.12f, 1.12f, pivot = Offset.Zero)
                translate(-51f, -26f)
            }) { drawSign(wood, board) }
            // 발자국 3개: (x, y, 크기 배율, 진하기, 기울기°). 앞(왼쪽 아래) → 뒤(표지판 발치) 순서
            listOf(
                FootprintMark(4f, 55f, 0.74f, 0.3f, 40f),
                FootprintMark(20f, 50f, 0.62f, 0.55f, 48f),
                FootprintMark(35f, 45f, 0.5f, 0.9f, 55f), // 마지막 발자국: 표지판 기둥 바로 앞에서 멈춤
            ).forEach { m ->
                withTransform({
                    translate(m.x, m.y)
                    rotate(m.degrees, pivot = Offset(6f * m.scale, 6f * m.scale))
                    scale(m.scale, m.scale, pivot = Offset.Zero)
                }) { drawPath(paw, tint.copy(alpha = m.alpha)) }
            }
        }
    }
}

/** 안내 그림의 발자국 하나. (x, y) = 72칸 기준 왼쪽 위, scale = 24칸 발바닥을 줄이는 배율, alpha = 진하기, degrees = 기울기 */
private data class FootprintMark(val x: Float, val y: Float, val scale: Float, val alpha: Float, val degrees: Float)

/** 안내 그림의 표지판 (72칸 기준 좌표): 바닥 그림자 → 기둥 → 판자 → 판자 위 X 순서로 그림 */
private fun DrawScope.drawSign(wood: Color, board: Color) {
    drawOval(wood.copy(alpha = 0.25f), topLeft = Offset(44f, 38f), size = Size(14f, 4f)) // 바닥 그림자
    drawRoundRect(wood, topLeft = Offset(49.5f, 20f), size = Size(3.5f, 20f), cornerRadius = CornerRadius(1.5f)) // 기둥
    drawRoundRect(board, topLeft = Offset(40f, 11f), size = Size(22f, 12f), cornerRadius = CornerRadius(3f)) // 판자 바탕
    drawRoundRect(wood, topLeft = Offset(40f, 11f), size = Size(22f, 12f), cornerRadius = CornerRadius(3f), style = Stroke(1.6f)) // 판자 테두리
    // 판자 위 X: "더 갈 곳이 없어요"
    drawLine(wood, Offset(47.5f, 14.5f), Offset(54.5f, 19.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
    drawLine(wood, Offset(54.5f, 14.5f), Offset(47.5f, 19.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
}
