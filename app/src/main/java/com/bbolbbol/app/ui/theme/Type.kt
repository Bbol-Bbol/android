package com.bbolbbol.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.bbolbbol.app.R

/**
 * 로고 글꼴 Jua (res/font/jua.ttf). SIL Open Font License 1.1, 출처: github.com/google/fonts/tree/main/ofl/jua
 * 앱 기본 글꼴은 아래 Pretendard이고, Jua는 시작 화면(StartScreen.kt)의 "뽈뽈"과 소개 문구에만 직접 지정해서 씀
 * Jua는 굵기 파일이 하나(Normal)뿐이라 fontWeight는 주지 않거나 Normal로 둘 것
 * (SemiBold 이상을 주면 기기가 억지로 굵게 그려서 뭉개짐)
 *   예) Text("뽈뽈", fontFamily = Jua)
 */
internal val Jua = FontFamily(Font(R.font.jua))

/**
 * 본문 글꼴 Pretendard (res/font/pretendard*.ttf). SIL Open Font License 1.1, 출처: github.com/orioncactus/pretendard
 *
 * 굵기 파일 네 개를 한 묶음으로 등록함 → fontWeight만 바꾸면 그 굵기의 진짜 파일로 그림 (억지로 굵게 그리지 않음)
 *   FontWeight.Normal   (400) → pretendardregular.ttf
 *   FontWeight.Medium   (500) → pretendardmedium.ttf
 *   FontWeight.SemiBold (600) → pretendardsemibold.ttf
 *   FontWeight.Bold     (700) → pretendardbold.ttf
 * 이 네 개 말고 다른 굵기(예: ExtraBold 800)를 주면 가장 가까운 파일(Bold)로 그림
 *
 * internal: 화면 파일에서 바로 쓸 수 있게 열어 둠
 *   예) Text("뽈뽈", fontFamily = Pretendard, fontWeight = FontWeight.SemiBold)
 *   예) style = MaterialTheme.typography.bodyLarge.pretendard()
 */
internal val Pretendard = FontFamily(
    Font(R.font.pretendardregular, FontWeight.Normal),
    Font(R.font.pretendardmedium, FontWeight.Medium),
    Font(R.font.pretendardsemibold, FontWeight.SemiBold),
    Font(R.font.pretendardbold, FontWeight.Bold),
)

/**
 * 글꼴만 Pretendard로 바꿈. 크기·줄높이·굵기는 원래 스타일 것을 그대로 씀
 * (Material 기본 굵기를 그대로 따름)
 *   Normal(Regular): display, headline, titleLarge, body
 *   Medium         : titleMedium, titleSmall, label
 */
internal fun TextStyle.pretendard() = copy(fontFamily = Pretendard)

// 앱 전체 글자 스타일 15개 = 모두 Pretendard. 크기·줄높이·굵기는 Material 기본값
internal val BbolTypography = Typography().run {
    copy(
        // 주석 = 글자 크기 / 줄높이 · 굵기 (Material 기본값)
        displayLarge = displayLarge.pretendard(),     // 57sp / 64sp · Regular
        displayMedium = displayMedium.pretendard(),   // 45sp / 52sp · Regular
        displaySmall = displaySmall.pretendard(),     // 36sp / 44sp · Regular
        headlineLarge = headlineLarge.pretendard(),   // 32sp / 40sp · Regular
        headlineMedium = headlineMedium.pretendard(), // 28sp / 36sp · Regular
        headlineSmall = headlineSmall.pretendard(),   // 24sp / 32sp · Regular
        titleLarge = titleLarge.pretendard(),         // 22sp / 28sp · Regular
        titleMedium = titleMedium.pretendard(),       // 16sp / 24sp · Medium
        titleSmall = titleSmall.pretendard(),         // 14sp / 20sp · Medium
        bodyLarge = bodyLarge.pretendard(),           // 16sp / 24sp · Regular
        bodyMedium = bodyMedium.pretendard(),         // 14sp / 20sp · Regular
        bodySmall = bodySmall.pretendard(),           // 12sp / 16sp · Regular
        labelLarge = labelLarge.pretendard(),         // 14sp / 20sp · Medium
        labelMedium = labelMedium.pretendard(),       // 12sp / 16sp · Medium
        labelSmall = labelSmall.pretendard(),         // 11sp / 16sp · Medium
    )
}
