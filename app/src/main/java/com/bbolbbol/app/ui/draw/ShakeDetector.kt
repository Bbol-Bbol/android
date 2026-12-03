package com.bbolbbol.app.ui.draw

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

// =====================================================================================
// 흔들어 뽑기의 센서 부분. 판정 규칙은 QuestDraw.kt의 ShakeJudge (단위 테스트함).
// 뽑기 시트가 열려 있고 화면이 보이는 동안에만 가속도 센서를 켬. 시트 밖에서는 켜지 않아서
// 주머니 속 오작동과 배터리 걱정이 없음. 가속도 센서는 권한이 필요 없음
// =====================================================================================

/** 이 폰에 가속도 센서가 있는지. 없으면 "휴대폰을 흔들어도 돼요" 안내를 숨김 */
internal fun hasAccelerometer(context: Context): Boolean =
    context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

/**
 * 이 함수가 화면에 있는 동안(뽑기 시트가 열려 있음) 흔들면 onShake를 부름.
 * 화면이 다시 보일 때(resume) 센서를 켜고, 안 보이거나(pause) 시트가 닫히면 끔.
 * busy = 연출 중. 이때 흔든 것은 무시함 (흔들기는 시작만 하고 멈춤은 시간으로)
 */
@Composable
internal fun ShakeDetector(busy: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    // 센서 콜백은 한 번 등록해 두고 계속 쓰므로, 바뀐 값을 콜백 안에서 읽게 함
    val currentBusy by rememberUpdatedState(busy)
    val currentOnShake by rememberUpdatedState(onShake)
    LifecycleResumeEffect(Unit) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = if (manager != null && sensor != null) {
            // 화면이 다시 보일 때마다 새로 판정 (안 보이는 동안의 값과 섞이지 않게)
            val judge = ShakeJudge(shakeThresholdFor(sensor.maximumRange))
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val v = event.values
                    // event.timestamp는 나노초(부팅 뒤 계속 늘어남) → ms
                    if (judge.onSample(v[0], v[1], v[2], event.timestamp / 1_000_000, currentBusy)) currentOnShake()
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }.also { manager.registerListener(it, sensor, SensorManager.SENSOR_DELAY_GAME) }
        } else {
            null
        }
        onPauseOrDispose { listener?.let { manager?.unregisterListener(it) } }
    }
}
