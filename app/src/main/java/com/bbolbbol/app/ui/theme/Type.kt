package com.bbolbbol.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.bbolbbol.app.R

// 제목 글꼴 Jua (res/font/jua.ttf). SIL Open Font License 1.1, 출처: github.com/google/fonts/tree/main/ofl/jua
private val TitleFont = FontFamily(Font(R.font.jua))

// Jua는 굵기가 하나뿐이라 Normal로 고정 (다른 굵기를 주면 기기가 억지로 굵게 그려서 뭉개짐)
private fun TextStyle.title() = copy(fontFamily = TitleFont, fontWeight = FontWeight.Normal)

internal val BbolTypography = Typography().run {
    copy(
        displayLarge = displayLarge.title(),
        displayMedium = displayMedium.title(),
        displaySmall = displaySmall.title(),
        headlineLarge = headlineLarge.title(),
        headlineMedium = headlineMedium.title(),
        headlineSmall = headlineSmall.title(),
        titleLarge = titleLarge.title(),
        titleMedium = titleMedium.title(),
        titleSmall = titleSmall.title(),
    )
}