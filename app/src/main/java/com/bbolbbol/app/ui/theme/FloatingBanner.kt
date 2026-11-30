package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// 화면 위에 떠 있는 알약 모양 알림. 여러 화면(마이페이지, 시작 화면 등)이 같이 써서 theme에 둠

/**
 * 화면 위에 떠 있는 에러 알림 (예: "인터넷 연결을 확인해 주세요.").
 *   - 모양: Shape.kt의 PillShape (알약 탭과 같은 알약 모양. 지도 화면 알림은 shapes.small 둥근 네모)
 *   - 바탕: 테마의 errorContainer(연한 빨강) - 지도 화면과 같음
 *   - 글자: style을 따로 주지 않음 → 지도 화면과 같은 기본 글자 크기(MaterialTheme 기본 = typography.bodyLarge)
 *   - 글자 여백: 좌우 16dp, 위아래 8dp (알약 양 끝이 둥글어서 지도 화면의 좌우 12dp보다 조금 넓힘)
 *   - 지도와 달리 아래에 카드가 겹치니까 그림자(shadowElevation)만 살짝 줘서 떠 있는 게 보이게 함
 *
 * 다른 내용 사이에 끼우지 말고 Box 안에서 align(Alignment.TopCenter)로 겹쳐 놓고 씀.
 * 그래야 알림이 생기고 사라져도 아래 카드들이 밀리지 않음 (쓰는 곳: MyPageScreen.kt)
 */
@Composable
internal fun FloatingErrorBanner(message: String, modifier: Modifier = Modifier) {
    FloatingPillBanner(
        message,
        containerColor = MaterialTheme.colorScheme.errorContainer, // 연한 빨강
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier,
    )
}

/**
 * 화면 위에 떠 있는 안내 알림 (예: "닉네임을 바꿨어요."). FloatingErrorBanner와 모양·글자 크기·여백이 똑같고 색만 다름:
 *   - 바탕: 테마의 primaryContainer(연보라), 글자: onPrimaryContainer → 에러(빨강)가 아니라 "잘 됐어요" 느낌
 * 쓰는 곳: SubPageLayout의 notice (지금은 SettingScreen.kt 닉네임 변경 성공)
 */
@Composable
internal fun FloatingNoticeBanner(message: String, modifier: Modifier = Modifier) {
    FloatingPillBanner(
        message,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier,
    )
}

/**
 * 에러 알림과 안내 알림이 같이 쓰는 알약 모양 틀. 모양·그림자·여백은 여기 한 곳에서만 정함 → 두 알림이 항상 같은 모양.
 * 글자가 길어 두 줄이 돼도 가운데 정렬이라 알약 안에 보기 좋게 들어감
 */
@Composable
private fun FloatingPillBanner(
    message: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = CircleShape, // Shape.kt의 알약 모양 (알약 탭과 같은 모양)
        shadowElevation = 2.dp, // 아래 카드와 겹쳐도 떠 보이게
        modifier = modifier,
    ) {
        // style 없음 → 지도 화면 알림과 같은 기본 글자 크기(bodyLarge). 여백은 좌우 16dp, 위아래 8dp
        Text(message, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}