package com.bbolbbol.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/*
 * 뽈뽈 테마. 디자인 ("구름 파스텔"): 하늘색 바탕 + 흰 카드 + 라벤더, 포인트는 젤리 핑크.
 *
 * theme 폴더 파일 나눔:
 *   Color.kt    : 색 (BbolColors, BbolSky, BbolPastels)
 *   Type.kt     : 글꼴 (BbolTypography)
 *   Shape.kt    : 모서리 둥글기 (BbolShapes)
 *   Theme.kt    : 위 셋을 MaterialTheme에 묶는 BbolTheme (이 파일)
 *   Paw.kt      : 발바닥 그림 (PawIcon, PawAvatar, PawMascot, PlaceIcon)
 *   PillTabs.kt : 알약 모양 탭
 *   PillTextField.kt : 알약 모양 입력칸
 *   PillChip.kt : 알약 모양 칩 (PillChip, 카테고리 버튼 줄 CategoryChips)
 *   FloatingBanner.kt : 화면 위에 떠 있는 알림 (FloatingErrorBanner, FloatingNoticeBanner)
 *   Celebration.kt : 축하 창과 폭죽 (Celebration, Confetti)
 *
 * 화면에서는 색·글꼴·모서리를 직접 적지 말고 MaterialTheme.colorScheme / typography / shapes 에서 꺼내 씀.
 * 그래야 Color/Type/Shape.kt만 고쳐도 모든 화면이 같이 바뀜
 */

/** 앱 전체를 감싸는 테마. 색, 글꼴, 모양을 한 번에 적용 (MainActivity에서 씀) */
@Composable
fun BbolTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BbolColors, typography = BbolTypography, shapes = BbolShapes, content = content)
}
