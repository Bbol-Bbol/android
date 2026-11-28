package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bbolbbol.app.R

/*
 * 뽈뽈 디자인 ("구름 파스텔"): 하늘색 바탕 + 흰 카드 + 라벤더, 포인트는 젤리 핑크.
 * 화면에서는 색·글꼴·모서리를 직접 적지 말고 MaterialTheme.colorScheme / typography / shapes 에서 꺼내 씀.
 * 그래야 여기 한 곳만 고쳐도 모든 화면이 같이 바뀜
 */

/** 시작 화면의 하늘색. 그 밖의 화면 바탕은 colorScheme.background */
val BbolSky = Color(0xFFCFE2FF)

/** 프로필 동그라미 등에 번갈아 쓰는 파스텔 색 */
val BbolPastels = listOf(Color(0xFFDCEAFF), Color(0xFFFFE9A8), Color(0xFFFFE6ED), Color(0xFFDDF3E2))

private val Ink = Color(0xFF2A2550)
private val Jelly = Color(0xFFFF9DB5)

private val BbolColors = lightColorScheme(
    primary = Color(0xFF6753E0), // 흰 글자와 하늘색 바탕 위 보라 글자 모두 대비 4.5:1 이상
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E3FF),
    onPrimaryContainer = Color(0xFF3A2A9B),
    // secondary는 primary와 같게 둠. 아래 탭의 고른 칸, FilledTonalButton이 secondaryContainer를 씀
    secondary = Color(0xFF6753E0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E3FF),
    onSecondaryContainer = Color(0xFF3A2A9B),
    // tertiary = 젤리 핑크 (뽈뽈 추천, 사진 보너스)
    tertiary = Color(0xFFA12B55),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE6ED),
    onTertiaryContainer = Color(0xFFA12B55),
    background = Color(0xFFEEF3FF),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF0EDFF),
    onSurfaceVariant = Color(0xFF66628C),
    // 바텀시트, 아래 탭, 떠 있는 버튼은 흰색. 카드 안에서 한 번 더 구분할 때만 연보라
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF7F5FF),
    surfaceContainerHighest = Color(0xFFF0EDFF),
    outline = Color(0xFF8E8AB5),
    outlineVariant = Color(0xFFDAD6F0),
)

// 제목 글꼴 Jua (res/font/jua.ttf). SIL Open Font License 1.1, 출처: github.com/google/fonts/tree/main/ofl/jua
private val TitleFont = FontFamily(Font(R.font.jua))

// Jua는 굵기가 하나뿐이라 Normal로 고정 (다른 굵기를 주면 기기가 억지로 굵게 그려서 뭉개짐)
private fun TextStyle.title() = copy(fontFamily = TitleFont, fontWeight = FontWeight.Normal)

private val BbolTypography = Typography().run {
    copy(
        displayLarge = displayLarge.title(),
        displayMedium = displayMedium.title(),
        displaySmall = displaySmall.title(),
        headlineLarge = headlineLarge.title(),
        headlineMedium = headlineMedium.title(),
        headlineSmall = headlineSmall.title(),
        titleLarge = titleLarge.title(),
        titleMedium = titleMedium.title(),
    )
}

// 버튼은 Material 기본이 이미 알약 모양이라 따로 안 건드림
private val BbolShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp), // 입력창
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp), // 카드
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp), // 바텀시트, 다이얼로그
)

@Composable
fun BbolTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BbolColors, typography = BbolTypography, shapes = BbolShapes, content = content)
}

/** 발바닥 모양 (24x24 기준 path). 아이콘(PawIcon)과 지도 핀(MapScreen)이 같이 씀 */
const val PawPath =
    "M3.4 10.2a2.1 2.7 0 1 0 4.2 0a2.1 2.7 0 1 0 -4.2 0z" +
        "M7.5 6a2.1 2.8 0 1 0 4.2 0a2.1 2.8 0 1 0 -4.2 0z" +
        "M12.3 6a2.1 2.8 0 1 0 4.2 0a2.1 2.8 0 1 0 -4.2 0z" +
        "M16.4 10.2a2.1 2.7 0 1 0 4.2 0a2.1 2.7 0 1 0 -4.2 0z" +
        "M12 11.4c-3 0 -5.4 2.8 -5.4 5.3c0 1.8 1.4 2.7 3 2.7c0.9 0 1.5 -0.4 2.4 -0.4s1.5 0.4 2.4 0.4" +
        "c1.6 0 3 -0.9 3 -2.7c0 -2.5 -2.4 -5.3 -5.4 -5.3z"

/** 발바닥 아이콘. Icon(PawIcon, ...)으로 씀 */
val PawIcon: ImageVector = ImageVector.Builder("Paw", 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(PawPath).toNodes(), fill = SolidColor(Color.Black))
    .build()

/** 파스텔 동그라미 안의 발바닥. 프로필 사진 자리에 씀 */
@Composable
fun PawAvatar(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Icon(PawIcon, contentDescription = null, Modifier.size(size * 0.55f), tint = MaterialTheme.colorScheme.primary)
    }
}

/** 마스코트(흰 발바닥). 발표 자료의 캐릭터를 단순하게 그림 */
@Composable
fun PawMascot(modifier: Modifier = Modifier) {
    val toes = listOf(Offset(50f, 86f), Offset(82f, 58f), Offset(118f, 58f), Offset(150f, 86f))
    val pad = PathParser().parsePathString(
        "M100 104c-23 0 -42 17 -42 36c0 13 10 21 22 21c8 0 13 -3 20 -3s12 3 20 3c12 0 22 -8 22 -21c0 -19 -19 -36 -42 -36z",
    ).toPath()
    Canvas(modifier) {
        // 아래 좌표는 200x200 기준
        scale(size.minDimension / 200f, pivot = Offset.Zero) {
            drawOval(Color(0xFFB7CDF3), Offset(36f, 177f), Size(128f, 18f)) // 그림자
            toes.forEach { drawCircle(Color.White, 27f, it) }
            drawRoundRect(Color.White, Offset(34f, 70f), Size(132f, 116f), CornerRadius(58f))
            toes.forEach { drawOval(Color(0xFFFFB3C7), it - Offset(11f, 11f), Size(22f, 28f)) }
            drawPath(pad, Jelly)
        }
    }
}
