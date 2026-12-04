package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ======================================================================
// 발바닥 그림 (Theme.kt에서 분리)
//
// 뽈뽈의 상징인 발바닥을 여러 화면에서 같이 쓰려고 한곳에 모음.
//   PawPath   : 발바닥 모양 경로. PawIcon과 지도 핀(MapScreen)이 같이 씀
//   PawIcon   : 아이콘 (Icon(PawIcon, ...))
//   PlaceIcon : 카테고리 색 둥근 네모 안의 발바닥. 장소 아이콘 (홈·지도 퀘스트 줄, 포인트 내역, 하루 시트·활동 일지)
//   PawAvatar : 파스텔 동그라미 안의 발바닥. 프로필 사진 자리 (마이페이지, 랭킹, 지도)
//   PawMascot : 큰 흰 발바닥 마스코트 (시작 화면)
// 같은 패키지(ui.theme)라서 이 파일로 옮겨도 다른 화면의 import는 바꿀 필요 없음
// ======================================================================

/** 발바닥 모양 (24x24 기준 path). 아이콘(PawIcon)과 지도 핀(MapScreen)이 같이 씀 */
const val PawPath =
    "M3.4 10.2a2.1 2.7 0 1 0 4.2 0a2.1 2.7 0 1 0 -4.2 0z" + // 왼쪽 발가락
            "M7.5 6a2.1 2.8 0 1 0 4.2 0a2.1 2.8 0 1 0 -4.2 0z" + // 가운데 왼쪽 발가락
            "M12.3 6a2.1 2.8 0 1 0 4.2 0a2.1 2.8 0 1 0 -4.2 0z" + // 가운데 오른쪽 발가락
            "M16.4 10.2a2.1 2.7 0 1 0 4.2 0a2.1 2.7 0 1 0 -4.2 0z" + // 오른쪽 발가락
            "M12 11.4c-3 0 -5.4 2.8 -5.4 5.3c0 1.8 1.4 2.7 3 2.7c0.9 0 1.5 -0.4 2.4 -0.4s1.5 0.4 2.4 0.4" + // 가운데 큰 젤리
            "c1.6 0 3 -0.9 3 -2.7c0 -2.5 -2.4 -5.3 -5.4 -5.3z"

/** 발바닥 아이콘. Icon(PawIcon, ...)으로 씀. 색은 Icon의 tint로 정함 (여기 검정은 기본값일 뿐) */
val PawIcon: ImageVector = ImageVector.Builder("Paw", 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(PawPath).toNodes(), fill = SolidColor(Color.Black))
    .build()

/**
 * 파스텔 동그라미 안의 발바닥. 프로필 사진 자리에 씀.
 * color: 동그라미 바탕색 (보통 BbolPastels 중 하나), size: 동그라미 지름. 발바닥은 지름의 55% 크기
 */
@Composable
fun PawAvatar(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Icon(PawIcon, contentDescription = null, Modifier.size(size * 0.55f), tint = MaterialTheme.colorScheme.primary)
    }
}

/**
 * 장소 아이콘. 카테고리 색을 연하게(18%) 깐 둥근 네모 + 같은 색 발바닥.
 * 장소가 나오는 곳은 모두 이걸 써서 같은 모양으로 보임 (사람 프로필은 동그라미 PawAvatar)
 *   쓰는 곳: 홈·지도 퀘스트 줄(MapHomeCommon.kt의 QuestRow, 48dp), 포인트 내역(48dp),
 *           하루 시트·활동 일지에서 사진이 없을 때(MyPageDayActivitySheet.kt, 64dp)
 * category: 카테고리 코드 (Color.kt의 categoryColor로 색을 정함. 모르는 코드면 기본 보라)
 * size: 네모 한 변. 발바닥은 그 50% 크기
 * 모양: 카드와 같은 MaterialTheme.shapes.medium (Shape.kt, 20dp)
 */
@Composable
fun PlaceIcon(category: String, size: Dp, modifier: Modifier = Modifier) {
    val color = categoryColor(category)
    Box(
        modifier
            .size(size)
            .clip(MaterialTheme.shapes.medium)
            .background(color.copy(alpha = 0.18f)), // 카테고리 색을 연하게 깔기
        contentAlignment = Alignment.Center,
    ) {
        Icon(PawIcon, contentDescription = null, Modifier.size(size * 0.5f), tint = color)
    }
}

/** 마스코트(흰 발바닥). 발표 자료의 캐릭터를 단순하게 그림. 크기는 modifier로 정함(정사각형 권장) */
@Composable
fun PawMascot(modifier: Modifier = Modifier) {
    // 발가락 4개의 가운데 좌표 (200x200 기준)
    val toes = listOf(Offset(50f, 86f), Offset(82f, 58f), Offset(118f, 58f), Offset(150f, 86f))
    // 가운데 큰 젤리 모양
    val pad = PathParser().parsePathString(
        "M100 104c-23 0 -42 17 -42 36c0 13 10 21 22 21c8 0 13 -3 20 -3s12 3 20 3c12 0 22 -8 22 -21c0 -19 -19 -36 -42 -36z",
    ).toPath()
    Canvas(modifier) {
        // 아래 좌표는 200x200 기준. 실제 크기에 맞게 늘이거나 줄임
        scale(size.minDimension / 200f, pivot = Offset.Zero) {
            drawOval(Color(0xFFB7CDF3), Offset(36f, 177f), Size(128f, 18f)) // 그림자
            toes.forEach { drawCircle(Color.White, 27f, it) } // 흰 발가락
            drawRoundRect(Color.White, Offset(34f, 70f), Size(132f, 116f), CornerRadius(58f)) // 흰 발바닥 몸통
            toes.forEach { drawOval(Color(0xFFFFB3C7), it - Offset(11f, 11f), Size(22f, 28f)) } // 발가락 젤리 (연분홍)
            drawPath(pad, Jelly) // 가운데 큰 젤리 (Color.kt의 Jelly)
        }
    }
}
