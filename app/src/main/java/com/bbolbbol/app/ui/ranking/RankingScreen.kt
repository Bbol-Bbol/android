package com.bbolbbol.app.ui.ranking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// TODO(강성준): 유저 포인트 랭킹(일간/주간/월간), 인기 장소 랭킹
@Composable
fun RankingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("랭킹")
    }
}
