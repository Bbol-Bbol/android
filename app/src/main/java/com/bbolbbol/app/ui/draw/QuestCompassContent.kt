package com.bbolbbol.app.ui.draw

import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.ui.home.GeoPoint
import com.bbolbbol.app.ui.map.distanceText
import com.bbolbbol.app.ui.theme.PawAvatar
import com.bbolbbol.app.ui.theme.categoryColor

/**
 * 퀘스트 카드의 내용: 카테고리·첫 방문 꼬리표, 이름, 나침반 화살표와 거리·걸어서 걸리는 시간, 받을 점수.
 * 퀘스트 뽑기 결과 카드(QuestDrawSheet.kt)와 지도의 길잡이 카드(ui/guide/QuestGuideCard.kt)가 같이 씀. 바탕과 바깥 여백은 쓰는 쪽이 정함.
 *   category, categoryName: 카테고리 코드(꼬리표 색)와 이름. 이름을 모르면(null) 카테고리 꼬리표를 안 그림
 *   firstVisit : "첫 방문" 꼬리표를 붙일지. 방문 여부를 모르면 null (길잡이: 기기에 저장한 퀘스트에는 방문 여부가 없음)
 *   meters     : 내 위치에서 장소까지 거리. 모르면 null이고 화살표 줄 대신 noDistanceNote(있으면)를 보여줌
 *   here       : 지금 내 위치. 나침반 화살표는 센서가 있고 정확할 때만 보임 (QuestCompass.kt)
 *   arrived    : 도착함 (길잡이만). 보라색 바탕 위에 놓이므로 글자를 바탕에 맞는 색으로 그리고, 화살표 대신 "도착했어요!"
 */
@OptIn(ExperimentalLayoutApi::class) // FlowRow
@Composable
internal fun QuestCompassContent(
    name: String,
    category: String,
    categoryName: String?,
    firstVisit: Boolean?,
    target: GeoPoint,
    meters: Double?,
    here: Location?,
    expectedPoint: Int,
    pointNote: String,
    modifier: Modifier = Modifier,
    arrived: Boolean = false,
    noDistanceNote: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val subColor = if (arrived) LocalContentColor.current else colors.onSurfaceVariant
    val accentColor = if (arrived) LocalContentColor.current else colors.primary
    val pointColor = if (arrived) LocalContentColor.current else colors.onPrimaryContainer
    // 이 내용이 보이는 동안만 나침반 센서를 켬. 도착한 뒤에는 화살표를 안 보여주므로 켜지 않음
    val compass = if (arrived) null else rememberCompass(here)
    val arrow = compass?.let { arrowTo(here?.let { at -> GeoPoint(at.latitude, at.longitude) }, target, it.heading) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            categoryName?.let { label ->
                val color = categoryColor(category)
                // 글자색을 적어 둠: 옅게 섞은 색은 테마 색이 아니라서, 안 적으면 카드 바탕의 글자색(보라색 카드면 흰색)을 따라감
                Surface(color = color.copy(alpha = 0.22f).compositeOver(colors.surface), contentColor = colors.onSurface, shape = CircleShape) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(8.dp).background(color, CircleShape))
                        Text(label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (firstVisit == true) Surface(color = colors.tertiaryContainer, shape = CircleShape) {
                Text("첫 방문", Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(name, style = MaterialTheme.typography.headlineMedium)
        when {
            arrived -> Text("도착했어요!", style = MaterialTheme.typography.titleLarge)
            meters != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // 센서가 있고 내 위치를 알면 동그라미 자리를 늘 둠. 방향을 잡는 동안에는 화살표만 숨겨서 글자가 옆으로 튀지 않게
                if (compass?.hasSensor == true && here != null) CompassArrow(arrow?.toFloat())
                Column(Modifier.weight(1f)) {
                    Text(
                        "여기서 ${distanceText(meters.toFloat())} · 걸어서 약 ${walkMinutes(meters)}분",
                        style = MaterialTheme.typography.bodyLarge,
                        color = subColor,
                    )
                    when {
                        arrow != null -> Text("화살표 쪽으로 가면 돼요", style = MaterialTheme.typography.bodySmall, color = accentColor)
                        // 센서는 있는데 정확도가 낮거나 아직 방향을 모름 → 화살표 없이 거리만
                        compass?.hasSensor == true && here != null -> Text(
                            "방향을 잡는 중이에요",
                            style = MaterialTheme.typography.bodySmall,
                            color = subColor,
                        )
                    }
                }
            }
            noDistanceNote != null -> Text(noDistanceNote, style = MaterialTheme.typography.bodyLarge, color = subColor)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PawAvatar(colors.surface, 40.dp)
            Column {
                Text("${expectedPoint}점", style = MaterialTheme.typography.titleLarge, color = pointColor)
                Text(pointNote, style = MaterialTheme.typography.bodySmall, color = subColor)
            }
        }
    }
}
