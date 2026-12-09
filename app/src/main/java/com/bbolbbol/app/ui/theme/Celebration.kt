package com.bbolbbol.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.random.Random

// ======================================================================
// 축하: 폭죽(색종이) + 가운데 카드
//   Celebration : 화면 전체를 덮는 축하 창. 퀘스트 달성(지도), 업적 달성(홈)에서 씀
//   Confetti    : 색종이가 터져 나와 떨어지는 효과만
// ======================================================================

/** 색종이 색. 파스텔(BbolPastels)은 흰 카드 위에서 잘 안 보여서 조금 더 진한 색을 씀 */
private val ConfettiColors = listOf(Color(0xFF6753E0), Jelly, Color(0xFFFFC94D), Color(0xFF6FCF97), Color(0xFF7FB2FF))

/** 색종이 한 장. vx, vy = 터져 나가는 속도(화면 크기에 대한 비율), spin = 도는 바퀴 수 */
private class Piece(val vx: Float, val vy: Float, val spin: Float, val color: Color)

/**
 * 폭죽. 화면에 나타날 때 한 번 터짐. 덮을 영역은 modifier로 정함 (보통 fillMaxSize).
 * 기기에서 애니메이션을 꺼 두면 아무것도 안 그림
 */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val pieces = remember {
        List(120) {
            Piece(Random.nextFloat() * 1.6f - 0.8f, -(0.2f + Random.nextFloat()), Random.nextFloat() * 4 - 2, ConfettiColors.random())
        }
    }
    val time = remember { Animatable(0f) } // 0 → 1
    LaunchedEffect(Unit) { time.animateTo(1f, tween(2400, easing = LinearEasing)) }

    Canvas(modifier) {
        val t = time.value
        val paper = Size(10.dp.toPx(), 6.dp.toPx())
        pieces.forEach { p ->
            // 가운데 조금 위에서 사방으로 튀어 나갔다가 중력(t * t)으로 떨어짐
            val center = Offset(size.width * (0.5f + p.vx * t), size.height * (0.4f + p.vy * t + 1.8f * t * t))
            rotate(p.spin * 360 * t, center) {
                // 끝날 때쯤 서서히 사라짐
                drawRect(p.color, center - Offset(paper.width / 2, paper.height / 2), paper, alpha = ((1 - t) * 4).coerceIn(0f, 1f))
            }
        }
    }
}

/**
 * 축하 창: 폭죽 + 제목과 내용. [좋아요]나 아무 곳을 누르면 닫힘.
 *   extra = 내용 아래에 더 넣을 것 (퀘스트 달성 창의 한줄평 키워드 고르기, ui/review/ReviewWrite.kt의 QuickReviewPick).
 *           있으면 [좋아요] 대신 extra가 자기 버튼을 그리고, 고르다가 실수로 닫히지 않게 카드 안을 눌러서는 닫히지 않음 (카드 밖은 닫힘).
 *           칩이 여러 줄이라 카드를 넓히고 마스코트를 줄이며, 작은 화면에서는 카드 안이 스크롤됨
 */
@Composable
fun Celebration(title: String, lines: List<String>, onDismiss: () -> Unit, extra: (@Composable ColumnScope.() -> Unit)? = null) {
    // usePlatformDefaultWidth = false: 폭죽이 화면 전체에 터지게 창을 화면만큼 키움
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            val cardModifier = if (extra == null) Modifier.padding(40.dp) else Modifier
                .padding(horizontal = 24.dp, vertical = 40.dp)
                .pointerInput(Unit) { detectTapGestures() } // 카드 안 빈 곳을 눌러도 닫히지 않게 누름을 여기서 받음
            Surface(shape = MaterialTheme.shapes.large, modifier = cardModifier) {
                Column(
                    (if (extra == null) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 마스코트가 흰색이라 하늘색 동그라미 위에 그림
                    val mascot = if (extra == null) 112.dp else 80.dp
                    Box(Modifier.size(mascot).background(BbolSky, CircleShape), contentAlignment = Alignment.Center) {
                        PawMascot(Modifier.size(mascot * 5 / 7))
                    }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    lines.forEach { Text(it, textAlign = TextAlign.Center) }
                    if (extra == null) Button(onClick = onDismiss, Modifier.padding(top = 8.dp)) { Text("좋아요") } else extra()
                }
            }
            Confetti(Modifier.fillMaxSize())
        }
    }
}
