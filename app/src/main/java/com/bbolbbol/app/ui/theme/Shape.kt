package com.bbolbbol.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// ======================================================================
// 모서리 둥글기 (Theme.kt에서 분리)
//
// 화면에서는 RoundedCornerShape(..)를 직접 적지 말고 MaterialTheme.shapes.medium 등에서 꺼내 씀.
// BbolShapes는 Theme.kt의 BbolTheme이 MaterialTheme에 넣어 줌
// 버튼은 Material 기본이 이미 알약 모양이라 따로 안 건드림
// ======================================================================

internal val BbolShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp), // 입력창
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp), // 카드
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp), // 바텀시트, 다이얼로그
)
