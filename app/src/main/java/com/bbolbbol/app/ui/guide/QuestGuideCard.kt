package com.bbolbbol.app.ui.guide

import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.ui.draw.QuestCompassContent
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.map.QuestProgress

// =====================================================================================
// 퀘스트 길잡이 카드 (지도 탭 아래쪽, 진행 중 띠가 있던 자리). 진행 중인 퀘스트를 누르면 뜸:
// 홈의 진행 중인 퀘스트 줄, 퀘스트 뽑기의 [퀘스트 수락], 지도의 진행 중 띠
//   - 내용은 퀘스트 뽑기 결과 카드와 같음 (ui/draw/QuestCompassContent.kt를 같이 씀): 꼬리표, 이름, 나침반 화살표와 거리, 받을 점수
//   - [자세히 보기] → 장소 상세 시트 (닫으면 길잡이로 돌아옴), [닫기] → 진행 중 띠로 돌아감
//   - 도착하면(인증 반경 안) 보라색으로 바뀌고 [도착 완료]가 생김
// 값은 기기에 저장된 진행 중인 퀘스트(AcceptedQuest)와 지도 탭이 받는 내 위치로 채움 (서버 요청 없음).
// 여는 방식, 닫는 규칙, 지도 맞추기는 QuestGuide.kt
// =====================================================================================

/**
 * 지도 아래쪽의 길잡이 카드. 진행 중 띠(QuestPager)와 같은 자리, 같은 폭으로 놓임.
 *   progress    = 길잡이 중인 퀘스트와 지금 거리·도착 여부 (지도 탭이 5초마다 받는 내 위치로 셈)
 *   canLocate   = 위치 권한이 있는지 (대략적인 위치 이상). 내 위치를 모를 때 보여줄 안내를 고름
 *   canComplete = 정확한 위치 권한이 있는지. 없으면 도착해도 [도착 완료] 대신 안내를 보여줌 (진행 중 띠와 같음)
 *   onDetail    = [자세히 보기] → 장소 상세 시트
 *   onComplete  = [도착 완료] → 장소를 열면서 도착 인증까지 함 (진행 중 띠의 [도착 완료]와 같음)
 *   onClose     = [닫기] → 진행 중 띠로 돌아감
 *   onGiveUp    = 카드 바탕을 꾹 누름 → 포기 확인 창 (QuestGiveUp.kt)
 */
@Composable
internal fun QuestGuideCard(
    progress: QuestProgress,
    categoryName: String?,
    here: Location?,
    canLocate: Boolean,
    canComplete: Boolean,
    onDetail: () -> Unit,
    onComplete: () -> Unit,
    onClose: () -> Unit,
    onGiveUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val quest = progress.quest
    val arrived = progress.arrived
    val colors = MaterialTheme.colorScheme
    Surface(
        // 바깥 여백은 진행 중 띠와 같음 (위아래는 그림자가 잘리지 않게)
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (arrived) colors.primary else colors.surface,
        shadowElevation = 4.dp,
    ) {
        val onCard = LocalContentColor.current // 보라색 카드면 흰색
        Column(
            Modifier.onLongPress(onGiveUp).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuestCompassContent(
                name = quest.name,
                category = quest.category,
                categoryName = categoryName,
                firstVisit = null,
                target = GeoPoint(quest.lat, quest.lng),
                meters = progress.distance?.toDouble(),
                here = here,
                expectedPoint = quest.expectedPoint,
                pointNote = "도착을 인증하면 받아요",
                arrived = arrived,
                noDistanceNote = if (canLocate) "내 위치를 찾고 있어요" else "위치를 허용하면 방향과 거리를 알려 드려요",
            )
            if (arrived && !canComplete) {
                Text("정확한 위치를 허용해야 도착을 인증할 수 있어요.", style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (arrived && canComplete) {
                    // 보라색 바탕 위라서 흰 버튼 (진행 중 띠의 [도착 완료]와 같은 색)
                    Button(
                        onClick = onComplete,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.surface, contentColor = colors.primary),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("도착 완료")
                    }
                    TextButton(onClick = onDetail, colors = ButtonDefaults.textButtonColors(contentColor = onCard)) { Text("자세히 보기") }
                    TextButton(onClick = onClose, colors = ButtonDefaults.textButtonColors(contentColor = onCard)) { Text("닫기") }
                } else {
                    OutlinedButton(
                        onClick = onDetail,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (arrived) onCard else colors.primary),
                        border = BorderStroke(1.dp, if (arrived) onCard else colors.outline),
                    ) { Text("자세히 보기") }
                    TextButton(
                        onClick = onClose,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColors(contentColor = if (arrived) onCard else colors.primary),
                    ) { Text("닫기") }
                }
            }
        }
    }
}
