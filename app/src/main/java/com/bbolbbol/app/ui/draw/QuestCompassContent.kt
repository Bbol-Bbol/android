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
 *   here       : 지금 내 위치. 나침반 화살표는 센서가 있고 정확할 때만 보임 (QuestCompass.kt).
 *                화살표를 믿기 어려우면 숨기거나 흐리게 하고 안내를 바꿈 (compassHint: 거의 다 옴, 위치가 부정확함, 주변에 자석, 나침반 보정).
 *                센서가 없는 폰에서도 위치로 아는 안내(거의 다 옴, 위치가 부정확함)는 나옴
 *   arrived    : 도착함 (길잡이만). 보라색 바탕 위에 놓이므로 글자를 바탕에 맞는 색으로 그리고, 화살표 대신 "도착했어요!"
 * 디버그 빌드에서 COMPASS_DEBUG=true(local.properties)면 맨 아래에 나침반 센서 값 한 줄을 더 보여줌 (compassDebugText)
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
    val herePoint = here?.let { GeoPoint(it.latitude, it.longitude) }
    val arrow = compass?.let { arrowTo(herePoint, target, it.heading) }
    val gpsAccuracy = here?.takeIf { it.hasAccuracy() }?.accuracy // 위치의 오차(m). 모르면 null
    // 화살표 옆의 안내와 화살표를 보일지·흐리게 할지. 내 위치를 알 때만.
    // 나침반 센서가 없는 폰은 위치로 아는 안내(거의 다 옴, 위치가 부정확함)만 나오고, 그 밖에는 null (거리만 보여줌)
    val hint = if (compass != null && here != null && meters != null) {
        compassHint(meters, gpsAccuracy, compass.hasSensor, compass.sensorStuckLow, compass.fieldDisturbed, hasArrow = arrow != null)
    } else {
        null
    }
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
                // 센서가 있고 내 위치를 알면 동그라미 자리를 늘 둠. 방향을 잡는 동안이나 거의 다 왔을 때는 화살표만 숨겨서 글자가 옆으로 튀지 않게.
                // 센서가 없는 폰은 동그라미 없이 글만
                if (compass?.hasSensor == true && hint != null) {
                    CompassArrow(arrow?.takeIf { hint.arrow != ArrowLook.HIDDEN }?.toFloat(), dimmed = hint.arrow == ArrowLook.DIMMED)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "여기서 ${distanceText(meters.toFloat())} · 걸어서 약 ${walkMinutes(meters)}분",
                        style = MaterialTheme.typography.bodyLarge,
                        color = subColor,
                    )
                    // 가라는 안내(화살표 쪽으로, 거의 다 왔어요)는 강조색, 화살표를 믿기 어렵다는 안내는 옅은 색
                    if (hint != null) Text(
                        hint.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hint == CompassHint.FOLLOW || hint == CompassHint.NEAR) accentColor else subColor,
                    )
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
        // 디버그 줄을 켰을 때만(COMPASS_DEBUG): 나침반 센서 값 한 줄 (지도 앱의 방향과 견주어 화살표가 틀린 원인을 가름)
        compass?.debug?.let { debug ->
            Text(
                compassDebugText(debug, gpsAccuracy, herePoint?.let { bearingDegrees(it, target) }),
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
            )
        }
    }
}
