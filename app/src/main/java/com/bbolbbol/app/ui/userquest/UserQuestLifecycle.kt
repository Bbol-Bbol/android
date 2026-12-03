package com.bbolbbol.app.ui.userquest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

// 같이 퀘스트 목록·내 퀘스트·상세가 "돌아왔을 때 조용히 새로 받기"(shouldRefreshOnResume)에 같이 쓰는 수명주기 관찰자.

/**
 * 화면이 보이기 시작할 때(ON_START)와 다시 보일 때(ON_RESUME)를 알려 줌.
 * LifecycleEventEffect를 두 개 쓰지 않고 관찰자 하나로 두 이벤트를 받음: 이미 RESUMED인 화면에 관찰자를 붙이면 지나간 이벤트
 * (ON_START, ON_RESUME)가 붙이는 순간 한꺼번에 재생되는데, 관찰자를 따로 붙이면 이벤트의 순서가 붙인 순서에 달려 있음.
 * 하나로 받으면 늘 ON_START가 먼저 옴 (ViewModel의 onStart가 onResume보다 먼저 불려야 shouldRefreshOnResume이 맞게 판단함)
 */
@Composable
internal fun StartAndResumeEffect(onStart: () -> Unit, onResume: () -> Unit) {
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnResume by rememberUpdatedState(onResume)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> currentOnStart()
                Lifecycle.Event.ON_RESUME -> currentOnResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
